package lu.unreal.fractals.engine;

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
import java.util.concurrent.CompletableFuture;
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
    void calculatesNothingFromStoppingUntilTheNextInput() throws InterruptedException {
        PreviewRequest request = new PreviewRequest(new PositionKernel(), Viewport.DEFAULT, 150, 101, 3);
        renderer.stop();
        renderer.update(request);
        nextFrame();
        settle();
        renderer.stop();
        assertEquals(0, timer.waiting(), "no refinement");
        timer.advance(PAUSE);
        settle();
        assertTrue(recorder.frames.isEmpty());
        renderer.update(request);
        assertSame(request, nextFrame().request());
        timer.advance(PAUSE);
        assertTrue(nextFrame().isFinal());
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
        settle(); // the time until the end of the delivery counts as calculation time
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

    /** Keeps a pass running until it is cancelled or released. */
    private static final class Held {

        final CountDownLatch started = new CountDownLatch(1);
        final AtomicBoolean released = new AtomicBoolean();
        final AtomicBoolean cancelled = new AtomicBoolean();
        final PreviewRequest request = request(new PositionKernel((region, cancel) -> {
            started.countDown();
            while (!released.get() && !cancel.isCancelled()) {
                Thread.onSpinWait();
            }
            cancelled.set(cancel.isCancelled());
        }));

        PreviewRequest withMaxSteps(int maxSteps) {
            return new PreviewRequest(request.kernel(), request.viewport(), 32, 32, 1, maxSteps);
        }
    }

    @Test
    void aReducedPassThatBecomesOverdueGivesWayToTheLastInput() throws InterruptedException {
        assertEquals(4, interactiveFrame(0).factor());
        Held slow = new Held(); // at factor 1
        renderer.update(slow.request);
        await(slow.started);
        timer.advance(Duration.ofMillis(100));
        PreviewRequest newest = request(1);
        renderer.update(newest);
        timer.advance(Duration.ofMillis(149));
        assertFalse(slow.cancelled.get());
        assertTrue(recorder.frames.isEmpty());

        timer.advance(Duration.ofMillis(1));
        PreviewFrame frame = nextFrame();
        assertTrue(slow.cancelled.get());
        assertSame(newest, frame.request());
        assertEquals(8, frame.factor());
    }

    @Test
    void anOverdueReducedPassGoesOnUntilThereIsNewInput() throws InterruptedException {
        interactiveFrame(0);
        Held slow = new Held();
        renderer.update(slow.request);
        await(slow.started);
        timer.advance(Duration.ofSeconds(10));
        assertFalse(slow.cancelled.get());

        PreviewRequest newest = request(1);
        renderer.update(newest);
        PreviewFrame frame = nextFrame();
        assertTrue(slow.cancelled.get());
        assertSame(newest, frame.request());
        assertEquals(8, frame.factor());
    }

    @Test
    void atTheLowestResolutionPatienceGrowsUntilAFrameIsShown() throws InterruptedException {
        interactiveFrame(1_000_000);
        Held[] passes = {new Held(), new Held(), new Held(), new Held()};
        renderer.update(passes[0].request);
        for (int i = 0; i < 2; i++) { // given up after one second, then after two
            await(passes[i].started);
            renderer.update(passes[i + 1].request);
            timer.advance(Duration.ofSeconds(i + 1).minusMillis(1));
            assertFalse(passes[i].cancelled.get());
            timer.advance(Duration.ofMillis(1));
            await(passes[i + 1].started);
            assertTrue(passes[i].cancelled.get());
        }
        renderer.update(passes[3].request);
        timer.advance(Duration.ofSeconds(3)); // the third may take four seconds
        passes[2].released.set(true);
        PreviewFrame shown = nextFrame();
        assertSame(passes[2].request, shown.request());
        assertEquals(8, shown.factor());

        await(passes[3].started);
        PreviewRequest newest = request(1);
        renderer.update(newest);
        timer.advance(Duration.ofSeconds(1)); // back to one second after a frame
        assertSame(newest, nextFrame().request());
        assertTrue(passes[3].cancelled.get());
    }


    @Test
    void aMuchCheaperRequestReplacesASlowOneAtOnceAndResetsThePatience() throws InterruptedException {
        interactiveFrame(1_000_000);
        Held[] passes = {new Held(), new Held(), new Held(), new Held()};
        renderer.update(passes[0].withMaxSteps(5000));
        await(passes[0].started);
        renderer.update(passes[1].withMaxSteps(5000));
        timer.advance(Duration.ofSeconds(1));
        await(passes[1].started);
        renderer.update(passes[2].withMaxSteps(3000)); // not much cheaper
        assertFalse(passes[1].cancelled.get());

        renderer.update(passes[2].withMaxSteps(1000));
        await(passes[2].started);
        assertTrue(passes[1].cancelled.get());
        renderer.update(passes[3].withMaxSteps(1000)); // like dragging a root
        assertFalse(passes[2].cancelled.get());
        timer.advance(Duration.ofSeconds(1)); // not two
        await(passes[3].started);
        assertTrue(passes[2].cancelled.get());
    }
    @Test
    void newInputWaitsForItsOwnPauseAfterARefinement() throws InterruptedException {
        renderer.update(request(1));
        nextFrame();
        settle(); // otherwise the pause could count as time spent in the listener
        timer.advance(PAUSE);
        assertTrue(nextFrame().isFinal());
        settle();


        renderer.update(request(2));
        assertFalse(nextFrame().isFinal());
        settle();
        assertTrue(recorder.frames.isEmpty(), "refined without waiting");
        timer.advance(PAUSE);
        assertEquals(2, nextFrame().supersampling());
    }

    @Test
    void aCancelledPassThatEndsLateDoesNotAffectItsSuccessor() throws InterruptedException {
        useEngineWithThreads(3);
        CountDownLatch refining = new CountDownLatch(1);
        CountDownLatch releaseOld = new CountDownLatch(1);
        renderer.update(request(new PositionKernel((region, cancel) -> {
            if (region.grid().width() == 32) {
                refining.countDown();
                await(releaseOld);
            }
        })));
        nextFrame();
        timer.advance(PAUSE);
        await(refining);

        AtomicInteger passes = new AtomicInteger();
        CountDownLatch successorRuns = new CountDownLatch(1);
        CountDownLatch releaseSuccessor = new CountDownLatch(1);
        PreviewRequest second = request(new PositionKernel((region, cancel) -> {
            passes.incrementAndGet();
            successorRuns.countDown();
            await(releaseSuccessor);
        }));
        renderer.update(second);
        await(successorRuns);
        releaseOld.countDown();
        waitForOtherThreads();
        PreviewRequest third = request(1);
        renderer.update(third); // would start at once if the successor was forgotten
        waitForOtherThreads();
        assertEquals(1, passes.get());
        assertTrue(recorder.frames.isEmpty());
        releaseSuccessor.countDown();
        assertSame(second, nextFrame().request());
        assertSame(third, nextFrame().request());
        assertTrue(recorder.failures.isEmpty());
    }

    /** At 30 ms per frame, the factor is good enough to keep but not to choose. */
    @Test
    void theFactorIsOnlyLoweredWithAMargin() throws InterruptedException {
        long nanosPerSample = Duration.ofMillis(30).toNanos() / (80 * 50);
        assertEquals(4, interactiveFrame(nanosPerSample).factor());
        assertEquals(4, interactiveFrame(nanosPerSample).factor(), "raised although 30 ms are expected");

        interactiveFrame(1000);
        interactiveFrame(5000);
        assertEquals(2, interactiveFrame(nanosPerSample).factor());
        assertEquals(2, interactiveFrame(nanosPerSample).factor(), "dropped although it stays below 33 ms");
    }

    @Test
    void timeInTheListenerCountsTowardsTheUpdateRate() throws InterruptedException {
        useListener(new Recorder() {
            @Override
            public void frameReady(PreviewFrame frame) {
                timer.spend(Duration.ofMillis(100).toNanos());
                recorder.frameReady(frame);
            }
        });
        assertEquals(4, interactiveFrame(0).factor());
        PreviewFrame frame = interactiveFrame(0);
        assertEquals(8, frame.factor());
        assertEquals(Duration.ZERO, frame.elapsed());
    }

    @Test
    void aFailureOfTheFailureReportReachesTheExceptionHandler() throws InterruptedException {
        RuntimeException error = new RuntimeException("cannot report");
        BlockingQueue<Throwable> uncaught = new LinkedBlockingQueue<>();
        AtomicBoolean broken = new AtomicBoolean(true);
        useListener(new Recorder() {
            @Override
            public void frameReady(PreviewFrame frame) {
                if (broken.get()) {
                    Thread.currentThread().setUncaughtExceptionHandler((thread, e) -> uncaught.add(e));
                    throw new IllegalStateException();
                }
                recorder.frameReady(frame);
            }

            @Override
            public void failed(PreviewRequest request, Throwable cause) {
                throw error;
            }
        });
        renderer.update(request(1));
        assertSame(error, uncaught.poll(10, TimeUnit.SECONDS));
        broken.set(false);
        renderer.update(request(1));
        nextFrame();
    }

    /** A sample takes 16 bytes, so the 32x32 image needs 16 KB for each sample per pixel. */
    @ParameterizedTest
    @CsvSource({"16, 4", "15, 3", "9, 3", "8, 2", "3, 1", "0, 1"})
    void supersamplingIsLimitedByMemory(int affordableSamples, int expected) throws InterruptedException {
        renderer.close();
        renderer = new PreviewRenderer(engine, recorder, timer, affordableSamples * 32L * 32 * 16);
        renderer.update(request(4));
        timer.advance(PAUSE);
        PreviewFrame frame;
        do {
            frame = nextFrame();
        } while (!frame.isFinal());
        assertEquals(expected, frame.supersampling());
        assertEquals(32 * expected, frame.grid().width());
        assertEquals(4, frame.request().supersampling());
        settle();
        assertTrue(recorder.frames.isEmpty());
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

    /** Without waiting for it, about one thread in a hundred was still there. */
    @Test
    void theTimerEndsWithItsThread() {
        for (int i = 0; i < 2000; i++) {
            PreviewTimer system = PreviewTimer.system();
            CompletableFuture<Thread> thread = new CompletableFuture<>();
            system.schedule(() -> thread.complete(Thread.currentThread()), Duration.ZERO);
            thread.join();
            system.close();
            assertFalse(thread.join().isAlive());
        }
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

    /** Anything that a free thread could have started before this call is very likely done afterwards. */
    private void waitForOtherThreads() {
        for (int i = 0; i < 100; i++) {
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
