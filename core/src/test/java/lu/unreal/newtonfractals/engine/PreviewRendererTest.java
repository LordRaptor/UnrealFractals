package lu.unreal.newtonfractals.engine;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.lang.ref.ReferenceQueue;
import java.lang.ref.WeakReference;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Time is under the control of the tests. With an image of 32x32, every pass without supersampling is a single tile. */
@Timeout(value = 20, threadMode = Timeout.ThreadMode.SEPARATE_THREAD)
class PreviewRendererTest {

    private static final Duration PAUSE = Duration.ofMillis(150);

    private record Failure(PreviewRequest request, Throwable cause) {
    }

    private static class Recorder implements PreviewListener {

        final BlockingQueue<PreviewFrame> frames = new LinkedBlockingQueue<>();
        final BlockingQueue<Failure> failures = new LinkedBlockingQueue<>();

        @Override
        public void frameReady(PreviewFrame frame) {
            frames.add(frame);
        }

        @Override
        public void failed(PreviewRequest request, Throwable cause) {
            failures.add(new Failure(request, cause));
        }
    }

    private final ManualTimer timer = new ManualTimer();
    private final Recorder recorder = new Recorder();
    private RenderEngine engine = new RenderEngine("test", 1, Thread.NORM_PRIORITY);
    private PreviewRenderer renderer = new PreviewRenderer(engine, recorder, timer);

    @AfterEach
    @Timeout(5) // a kernel that is wrongly never cancelled must not block the build
    void close() {
        renderer.close();
        engine.close();
    }

    @Test
    void refinesFromReducedToFullToSupersampled() throws InterruptedException {
        PreviewRequest request = new PreviewRequest(new PositionKernel(), Viewport.DEFAULT, 150, 101, 3);
        renderer.update(request);

        PreviewFrame reduced = nextFrame();
        assertSame(request, reduced.request());
        assertEquals(4, reduced.factor());
        assertEquals(new SampleGrid(0, 0, 4 / 101.0 * 4, 38, 26), reduced.grid());
        assertFalse(reduced.isFinal());
        settle();
        assertTrue(recorder.frames.isEmpty());

        timer.advance(PAUSE);
        PreviewFrame full = nextFrame();
        assertEquals(1, full.factor());
        assertEquals(1, full.supersampling());
        assertEquals(Viewport.DEFAULT.grid(150, 101), full.grid());
        assertFalse(full.isFinal());

        PreviewFrame supersampled = nextFrame();
        assertEquals(1, supersampled.factor());
        assertEquals(3, supersampled.supersampling());
        assertEquals(Viewport.DEFAULT.grid(450, 303), supersampled.grid());
        assertTrue(supersampled.isFinal());
        settle();
        assertTrue(recorder.frames.isEmpty());
    }

    @Test
    void framesCarryEverySampleInTilesOfWholePixels() throws InterruptedException {
        renderer.update(new PreviewRequest(new PositionKernel(), Viewport.DEFAULT, 150, 101, 3));
        timer.advance(PAUSE);
        PreviewFrame frame;
        do {
            frame = nextFrame();
            int samples = 0;
            for (Tile tile : frame.tiles()) {
                assertEquals(0, tile.region().x() % frame.supersampling());
                assertEquals(0, tile.region().y() % frame.supersampling());
                assertEquals(0, tile.region().width() % frame.supersampling());
                assertEquals(0, tile.region().height() % frame.supersampling());
                samples += tile.data().doubles(PositionKernel.RE).length;
            }
            assertEquals(frame.grid().width() * frame.grid().height(), samples);
        } while (!frame.isFinal());
    }

    @Test
    void waitsForAPauseSinceTheLastInput() throws InterruptedException {
        renderer.update(request(2));
        settle();
        timer.advance(Duration.ofMillis(149));
        renderer.update(request(2));
        settle();
        timer.advance(Duration.ofMillis(149));
        settle();
        assertTrue(recorder.frames.stream().allMatch(frame -> frame.supersampling() == 1));
        recorder.frames.clear();
        timer.advance(Duration.ofMillis(1));
        assertTrue(nextFrame().isFinal());
        assertEquals(0, timer.waiting());
    }

    @Test
    void continuousInputStillYieldsFrames() throws InterruptedException {
        Semaphore started = new Semaphore(0);
        Semaphore proceed = new Semaphore(0);
        TileKernel kernel = new PositionKernel((region, cancel) -> {
            started.release();
            proceed.acquireUninterruptibly();
        });
        PreviewRequest running = request(kernel);
        renderer.update(running);
        for (int i = 0; i < 30; i++) {
            assertTrue(started.tryAcquire(10, TimeUnit.SECONDS));
            PreviewRequest newest = null;
            for (int move = 0; move < 3; move++) {
                timer.advance(Duration.ofMillis(8));
                newest = request(kernel);
                renderer.update(newest);
            }
            proceed.release();
            assertSame(running, nextFrame().request());
            running = newest; // the requests in between are skipped
        }
        proceed.release(1000);
    }

    @Test
    void newInputCancelsRefinement() throws InterruptedException {
        CountDownLatch refining = new CountDownLatch(1);
        AtomicBoolean cancelled = new AtomicBoolean();
        PreviewRequest first = request(new PositionKernel((region, cancel) -> {
            if (region.grid().width() == 32) {
                refining.countDown();
                while (!cancel.isCancelled()) {
                    Thread.onSpinWait();
                }
                cancelled.set(true);
            }
        }));
        renderer.update(first);
        nextFrame();
        timer.advance(PAUSE);
        await(refining);
        PreviewRequest second = request(1);
        renderer.update(second);
        assertSame(second, nextFrame().request());
        assertTrue(cancelled.get());
    }

    @Test
    void discardsLateResults() throws InterruptedException {
        useEngineWithThreads(2);
        CountDownLatch refining = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        PositionKernel positions = new PositionKernel();
        TileKernel stubborn = new TileKernel() {
            @Override
            public List<Channel> channels() {
                return positions.channels();
            }

            @Override
            public boolean compute(TileRegion region, TileData out, Cancellation cancel) {
                if (region.grid().width() == 32) {
                    refining.countDown();
                    await(release);
                }
                return positions.compute(region, out, Cancellation.NEVER);
            }
        };
        renderer.update(request(stubborn));
        nextFrame();
        timer.advance(PAUSE);
        await(refining);
        PreviewRequest second = request(1);
        renderer.update(second);
        assertSame(second, nextFrame().request());
        release.countDown();
        engine.close();
        assertTrue(recorder.frames.isEmpty());
        assertTrue(recorder.failures.isEmpty());
    }

    /** The time per sample, and the factor that fits 160x100 of them into 33 ms. */
    @ParameterizedTest
    @CsvSource({"1000, 1", "5000, 2", "20000, 4", "40000, 8", "1000000, 8"})
    void adaptsTheFactorToTheSpeed(long nanosPerSample, int expected) throws InterruptedException {
        for (long before : new long[] {0, 1_000_000}) { // coming from factor 1, then from factor 8
            for (int i = 0; i < 3; i++) {
                interactiveFrame(before);
            }
            assertEquals(before == 0 ? 1 : 8, interactiveFrame(before).factor());
            for (int i = 0; i < 3; i++) {
                interactiveFrame(nanosPerSample);
            }
            PreviewFrame frame = interactiveFrame(nanosPerSample);
            assertEquals(expected, frame.factor());
            assertEquals(nanosPerSample * frame.grid().width() * frame.grid().height(), frame.elapsed().toNanos());
        }
    }

    @Test
    void fastInteractiveFrameIsNotCalculatedAgain() throws InterruptedException {
        renderer.update(request(1));
        nextFrame();
        settle();
        renderer.update(request(1));
        PreviewFrame frame = nextFrame();
        assertEquals(1, frame.factor());
        assertTrue(frame.isFinal());
        timer.advance(PAUSE);
        settle();
        assertTrue(recorder.frames.isEmpty());

        renderer.update(request(2));
        assertFalse(nextFrame().isFinal());
        timer.advance(PAUSE);
        assertEquals(2, nextFrame().supersampling());
    }

    @Test
    void aFailureIsReportedOnceAndTheNextRequestWorks() throws InterruptedException {
        RuntimeException error = new RuntimeException("broken");
        PreviewRequest broken = request(new PositionKernel((region, cancel) -> {
            throw error;
        }));
        renderer.update(broken);
        assertEquals(new Failure(broken, error), nextFailure());
        timer.advance(PAUSE);
        settle();
        assertTrue(recorder.failures.isEmpty());
        renderer.update(request(1));
        nextFrame();
    }

    @Test
    void aFailingListenerIsReportedAndTheNextRequestWorks() throws InterruptedException {
        RuntimeException error = new RuntimeException("cannot draw");
        AtomicInteger calls = new AtomicInteger();
        useListener(new Recorder() {
            @Override
            public void frameReady(PreviewFrame frame) {
                if (calls.getAndIncrement() == 0) {
                    throw error;
                }
                recorder.frameReady(frame);
            }

            @Override
            public void failed(PreviewRequest request, Throwable cause) {
                recorder.failed(request, cause);
            }
        });
        renderer.update(request(1));
        assertSame(error, nextFailure().cause());
        renderer.update(request(1));
        nextFrame();
    }

    @Test
    void framesAreDeliveredOneAtATime() throws InterruptedException {
        useEngineWithThreads(2);
        CountDownLatch delivering = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        AtomicInteger active = new AtomicInteger();
        AtomicInteger most = new AtomicInteger();
        useListener(new Recorder() {
            @Override
            public void frameReady(PreviewFrame frame) {
                most.accumulateAndGet(active.incrementAndGet(), Math::max);
                if (frame.isFinal()) {
                    delivering.countDown();
                    await(release);
                }
                active.decrementAndGet();
                recorder.frameReady(frame);
            }
        });
        PreviewRequest first = request(1);
        renderer.update(first);
        nextFrame();
        timer.advance(PAUSE);
        await(delivering);
        PreviewRequest second = request(1);
        renderer.update(second);
        // Anything started too early would be done before these.
        for (int i = 0; i < 20; i++) {
            engine.submit(new PositionKernel(), Viewport.DEFAULT.grid(1, 1), 1, tile -> { }).completion().join();
        }
        release.countDown();
        assertSame(first, nextFrame().request());
        assertSame(second, nextFrame().request());
        assertEquals(1, most.get());
    }

    @Test
    void closingStopsTheRunningPass() throws InterruptedException {
        CountDownLatch running = new CountDownLatch(1);
        renderer.update(request(new PositionKernel((region, cancel) -> {
            running.countDown();
            while (!cancel.isCancelled()) {
                Thread.onSpinWait();
            }
        })));
        await(running);
        renderer.close();
        timer.advance(PAUSE);
        settle();
        assertTrue(recorder.frames.isEmpty());
        assertTrue(timer.closed);
        assertThrows(IllegalStateException.class, () -> renderer.update(request(1)));
    }

    @Test
    void doesNotKeepFramesAlive() throws InterruptedException {
        ReferenceQueue<TileData> collected = new ReferenceQueue<>();
        WeakReference<TileData> data = dataOfFinalFrame(collected);
        settle();
        do { // ended by the timeout of the class if the data is never collected
            System.gc();
        } while (collected.remove(100) != data);
    }

    /** A separate method, so that no local variable of the test refers to the data. */
    private WeakReference<TileData> dataOfFinalFrame(ReferenceQueue<TileData> queue)
            throws InterruptedException {
        renderer.update(request(2));
        timer.advance(PAUSE);
        PreviewFrame frame;
        do {
            frame = nextFrame();
        } while (!frame.isFinal());
        return new WeakReference<>(frame.tiles().getFirst().data(), queue);
    }

    @Test
    void worksInRealTimeAndLeavesNoThreads() throws InterruptedException {
        try (PreviewRenderer real = new PreviewRenderer(engine, recorder)) {
            real.update(request(2));
            assertEquals(4, nextFrame().factor());
            assertEquals(1, nextFrame().factor());
            assertTrue(nextFrame().isFinal());
        }
        assertTrue(Thread.getAllStackTraces().keySet().stream().noneMatch(t -> t.getName().equals("preview-timer")));
    }

    @ParameterizedTest
    @CsvSource({"0, 1, 1", "1, 0, 1", "1, 1, 0", "1, 1, 5"})
    void rejectsInvalidRequests(int width, int height, int supersampling) {
        assertThrows(IllegalArgumentException.class,
                () -> new PreviewRequest(new PositionKernel(), Viewport.DEFAULT, width, height, supersampling));
    }

    private static PreviewRequest request(int supersampling) {
        return new PreviewRequest(new PositionKernel(), Viewport.DEFAULT, 32, 32, supersampling);
    }

    private static PreviewRequest request(TileKernel kernel) {
        return new PreviewRequest(kernel, Viewport.DEFAULT, 32, 32, 1);
    }

    private PreviewFrame interactiveFrame(long nanosPerSample) throws InterruptedException {
        TileKernel kernel = new PositionKernel(
                (region, cancel) -> timer.spend(nanosPerSample * region.width() * region.height()));
        renderer.update(new PreviewRequest(kernel, Viewport.DEFAULT, 160, 100, 1));
        PreviewFrame frame = nextFrame();
        settle();
        return frame;
    }

    private PreviewFrame nextFrame() throws InterruptedException {
        PreviewFrame frame = recorder.frames.poll(10, TimeUnit.SECONDS);
        assertNotNull(frame, () -> "no frame; failures: " + recorder.failures);
        return frame;
    }

    private Failure nextFailure() throws InterruptedException {
        Failure failure = recorder.failures.poll(10, TimeUnit.SECONDS);
        assertNotNull(failure);
        return failure;
    }

    /**
     * Waits until a single-threaded engine has nothing left to do. A pass may start one more when it ends, which is then
     * in front of the second job.
     */
    private void settle() {
        for (int i = 0; i < 2; i++) {
            engine.submit(new PositionKernel(), Viewport.DEFAULT.grid(1, 1), 1, tile -> { }).completion().join();
        }
    }

    private void useEngineWithThreads(int threads) {
        close();
        engine = new RenderEngine("test", threads, Thread.NORM_PRIORITY);
        useListener(recorder);
    }

    private void useListener(PreviewListener listener) {
        renderer.close();
        renderer = new PreviewRenderer(engine, listener, timer);
    }

    private static void await(CountDownLatch latch) {
        try {
            assertTrue(latch.await(10, TimeUnit.SECONDS), "timed out");
        } catch (InterruptedException e) {
            throw new AssertionError(e);
        }
    }
}
