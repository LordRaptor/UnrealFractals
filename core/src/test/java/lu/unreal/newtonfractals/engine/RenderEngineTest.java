package lu.unreal.newtonfractals.engine;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Queue;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Timeout(value = 20, threadMode = Timeout.ThreadMode.SEPARATE_THREAD)
class RenderEngineTest {

    private static final SampleGrid GRID = new Viewport(0.3, -0.2, 4).grid(50, 31);
    private static final TileSink IGNORE = tile -> { };

    @ParameterizedTest
    @CsvSource({"1, 50", "1, 7", "2, 1", "3, 16", "8, 5", "8, 1000"})
    void resultsDoNotDependOnThreadCountOrTileSize(int threads, int tileSize) {
        Queue<Tile> tiles = new ConcurrentLinkedQueue<>();
        try (RenderEngine engine = engine(threads)) {
            assertEquals(RenderOutcome.COMPLETED, await(engine.submit(new PositionKernel(), GRID, tileSize, tiles::add)));
        }
        int samples = 0;
        for (Tile tile : tiles) {
            TileRegion region = tile.region();
            for (int i = 0; i < region.width() * region.height(); i++) {
                assertEquals(GRID.re(region.x() + i % region.width()), tile.data().doubles(PositionKernel.RE)[i]);
                assertEquals(GRID.im(region.y() + i / region.width()), tile.data().doubles(PositionKernel.IM)[i]);
                samples++;
            }
        }
        assertEquals(50 * 31, samples);
        assertEquals(GRID.tiles(tileSize).size(), tiles.stream().map(Tile::region).distinct().count());
    }

    @Test
    void calculatesOnlyTheGivenTiles() {
        List<TileRegion> some = GRID.tiles(10).subList(3, 7);
        List<TileRegion> delivered = new ArrayList<>();
        try (RenderEngine engine = engine(1)) {
            assertEquals(RenderOutcome.COMPLETED,
                    await(engine.submit(new PositionKernel(), some, tile -> delivered.add(tile.region()))));
            assertThrows(IllegalArgumentException.class, () -> engine.submit(new PositionKernel(), List.of(), IGNORE));
        }
        assertEquals(some, delivered);
    }

    @Test
    void rendersAMandelbrotSet() {
        Queue<Tile> tiles = new ConcurrentLinkedQueue<>();
        SampleGrid grid = new Viewport(0, 0, 4).grid(5, 5); // samples at -1.6, -0.8, 0, 0.8 and 1.6
        try (RenderEngine engine = engine(2)) {
            await(engine.submit(new MandelbrotKernel(100, 2), grid, 5, tiles::add));
        }
        TileData data = tiles.element().data();
        int[] iterations = data.ints(MandelbrotKernel.ITERATIONS);
        assertEquals(100, iterations[2 * 5 + 2]);
        assertEquals(100, iterations[2 * 5 + 1]);
        assertEquals(1, iterations[0]);
        assertEquals(-1.6, data.doubles(MandelbrotKernel.Z_RE)[0], 1e-15);
        assertEquals(1.6, data.doubles(MandelbrotKernel.Z_IM)[0], 1e-15);
    }

    @Test
    void cancellingStopsRunningTilesAndSkipsTheRest() {
        AtomicInteger started = new AtomicInteger();
        AtomicInteger delivered = new AtomicInteger();
        CountDownLatch bothRunning = new CountDownLatch(2);
        PositionKernel kernel = new PositionKernel((region, cancel) -> {
            started.incrementAndGet();
            bothRunning.countDown();
            while (!cancel.isCancelled()) {
                Thread.onSpinWait();
            }
        });
        try (RenderEngine engine = engine(2)) {
            RenderJob job = engine.submit(kernel, GRID, 5, tile -> delivered.incrementAndGet());
            await(bothRunning);
            job.cancel();
            assertEquals(RenderOutcome.CANCELLED, await(job));
        }
        assertEquals(2, started.get());
        assertEquals(0, delivered.get());
    }

    @Test
    void discardsATileThatIsFinishedDespiteCancellation() {
        CountDownLatch running = new CountDownLatch(1);
        CountDownLatch cancelled = new CountDownLatch(1);
        AtomicInteger delivered = new AtomicInteger();
        TileKernel stubborn = new TileKernel() {
            @Override
            public List<Channel> channels() {
                return new PositionKernel().channels();
            }

            @Override
            public boolean compute(TileRegion region, TileData out, Cancellation cancel) {
                running.countDown();
                await(cancelled);
                return true;
            }
        };
        try (RenderEngine engine = engine(1)) {
            RenderJob job = engine.submit(stubborn, GRID, 50, tile -> delivered.incrementAndGet());
            await(running);
            job.cancel();
            cancelled.countDown();
            assertEquals(RenderOutcome.CANCELLED, await(job));
        }
        assertEquals(0, delivered.get());
    }

    @Test
    void reportsCancellationOnlyAfterARunningCallbackHasReturned() {
        CountDownLatch inCallback = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        try (RenderEngine engine = engine(1)) {
            RenderJob job = engine.submit(new PositionKernel(), GRID, 5, tile -> {
                inCallback.countDown();
                await(release);
            });
            await(inCallback);
            job.cancel();
            assertFalse(job.completion().isDone());
            release.countDown();
            assertEquals(RenderOutcome.CANCELLED, await(job));
        }
    }

    @Test
    void cancellingAWaitingJobTakesEffectAtOnce() {
        CountDownLatch release = new CountDownLatch(1);
        try (RenderEngine engine = engine(1)) {
            RenderJob busy = engine.submit(new PositionKernel((region, cancel) -> await(release)), GRID, 50, IGNORE);
            RenderJob waiting = engine.submit(new PositionKernel(), GRID, 50, IGNORE);
            waiting.cancel();
            assertEquals(RenderOutcome.CANCELLED, waiting.completion().getNow(null));
            release.countDown();
            assertEquals(RenderOutcome.COMPLETED, await(busy));
        }
    }

    @Test
    void cancellingAFinishedJobChangesNothing() {
        try (RenderEngine engine = engine(1)) {
            RenderJob job = engine.submit(new PositionKernel(), GRID, 50, IGNORE);
            await(job);
            job.cancel();
            assertEquals(RenderOutcome.COMPLETED, await(job));
        }
    }

    @Test
    void aFailingTileFailsTheJobOnceAndStopsTheRest() {
        Queue<Throwable> thrown = new ConcurrentLinkedQueue<>();
        Queue<RenderOutcome> reports = new ConcurrentLinkedQueue<>();
        CountDownLatch bothRunning = new CountDownLatch(2);
        PositionKernel kernel = new PositionKernel((region, cancel) -> {
            bothRunning.countDown();
            await(bothRunning);
            Error error = new StackOverflowError("tile " + region.x());
            thrown.add(error);
            throw error;
        });
        try (RenderEngine engine = engine(2)) {
            RenderJob job = engine.submit(kernel, GRID, 5, IGNORE, reports::add);
            RenderOutcome outcome = await(job);
            assertEquals(RenderOutcome.Status.FAILED, outcome.status());
            assertTrue(thrown.stream().anyMatch(t -> t == outcome.cause()));
            assertEquals(RenderOutcome.COMPLETED, await(engine.submit(new PositionKernel(), GRID, 5, IGNORE)));
        }
        assertEquals(2, thrown.size());
        assertEquals(1, reports.size());
    }

    @Test
    void aFailingCallbackFailsTheJob() {
        IOException failure = new IOException("disk full");
        AtomicInteger calls = new AtomicInteger();
        try (RenderEngine engine = engine(1)) {
            RenderOutcome outcome = await(engine.submit(new PositionKernel(), GRID, 5, tile -> {
                calls.incrementAndGet();
                throw failure;
            }));
            assertSame(failure, outcome.cause());
        }
        assertEquals(1, calls.get());
    }

    @Test
    void aKernelThatGivesUpWithoutBeingCancelledFailsTheJob() {
        TileKernel lazy = new TileKernel() {
            @Override
            public List<Channel> channels() {
                return new PositionKernel().channels();
            }

            @Override
            public boolean compute(TileRegion region, TileData out, Cancellation cancel) {
                return false;
            }
        };
        try (RenderEngine engine = engine(1)) {
            assertInstanceOf(IllegalStateException.class, await(engine.submit(lazy, GRID, 5, IGNORE)).cause());
        }
    }

    @Test
    void usesNamedDaemonThreadsWithTheGivenPriority() {
        Set<Thread> workers = ConcurrentHashMap.newKeySet();
        CountDownLatch allRunning = new CountDownLatch(3);
        PositionKernel kernel = new PositionKernel((region, cancel) -> {
            workers.add(Thread.currentThread());
            allRunning.countDown();
            await(allRunning);
        });
        try (RenderEngine engine = new RenderEngine("test", 3, Thread.MIN_PRIORITY)) {
            assertNull(await(engine.submit(kernel, GRID, 5, IGNORE)).cause());
            assertEquals(3, workers.size());
            for (Thread worker : workers) {
                assertTrue(worker.isDaemon());
                assertEquals(Thread.MIN_PRIORITY, worker.getPriority());
                assertTrue(worker.getName().startsWith("test-"), worker.getName());
            }
        }
    }

    @Test
    void closingCancelsJobsAndLeavesNoThreads() {
        Set<Thread> workers = ConcurrentHashMap.newKeySet();
        CountDownLatch allRunning = new CountDownLatch(3);
        AtomicBoolean checked = new AtomicBoolean();
        Thread closer = Thread.currentThread();
        RenderEngine engine = engine(3);
        RenderJob running = engine.submit(new PositionKernel((region, cancel) -> {
            workers.add(Thread.currentThread());
            allRunning.countDown();
            while (!cancel.isCancelled()) {
                Thread.onSpinWait();
            }
            // Holds on until close() waits for this thread, or has wrongly returned without doing so.
            while (closer.getState() != Thread.State.WAITING && !checked.get()) {
                Thread.onSpinWait();
            }
        }), GRID, 5, IGNORE);
        RenderJob waiting = engine.submit(new PositionKernel(), GRID, 5, IGNORE);
        await(allRunning);
        engine.close();
        assertEquals(3, workers.size());
        boolean anyAlive = workers.stream().anyMatch(Thread::isAlive);
        checked.set(true);
        assertFalse(anyAlive);
        assertEquals(RenderOutcome.CANCELLED, running.completion().getNow(null));
        assertEquals(RenderOutcome.CANCELLED, waiting.completion().getNow(null));
        assertThrows(IllegalStateException.class, () -> engine.submit(new PositionKernel(), GRID, 5, IGNORE));
        engine.close();
    }

    @Test
    void canBeClosedFromItsOwnThread() {
        RenderEngine engine = engine(2);
        CountDownLatch closed = new CountDownLatch(1);
        engine.submit(new PositionKernel(), GRID, 5, IGNORE, outcome -> {
            engine.close();
            closed.countDown();
        });
        await(closed);
    }

    @Test
    void rejectsInvalidThreadCounts() {
        assertThrows(IllegalArgumentException.class, () -> engine(0));
    }

    private static RenderEngine engine(int threads) {
        return new RenderEngine("test", threads, Thread.NORM_PRIORITY);
    }

    private static RenderOutcome await(RenderJob job) {
        return job.completion().orTimeout(10, TimeUnit.SECONDS).join();
    }

    private static void await(CountDownLatch latch) {
        try {
            assertTrue(latch.await(10, TimeUnit.SECONDS), "timed out");
        } catch (InterruptedException e) {
            throw new AssertionError(e);
        }
    }
}
