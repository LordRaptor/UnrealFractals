package lu.unreal.newtonfractals.engine;

import java.time.Duration;
import java.util.List;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;

/**
 * Keeps a preview up to date while its input changes. Each request is first calculated at a reduced resolution, chosen so
 * that updates stay fluid. Once input has paused, it is refined to full resolution and then to its supersampling.
 *
 * <p>A new request replaces the previous one and cancels its refinement. A reduced pass that is already running is
 * finished and shown first, because otherwise continuous input would never show anything.
 *
 * <p>The engine is not closed by this class. Close this before the engine.
 */
public final class PreviewRenderer implements AutoCloseable {

    /** How long input must pause before refining. */
    private static final Duration PAUSE = Duration.ofMillis(150);

    private static final long TARGET_NANOS = Duration.ofMillis(33).toNanos();
    /** The resolution is only raised if that is expected to stay below the target by this much, to avoid flickering. */
    private static final double RAISE_BELOW = 0.8 * TARGET_NANOS;
    private static final int MAX_FACTOR = 8;
    private static final int FIRST_FACTOR = 4;

    /** Small, so that even a reduced image keeps all workers busy. */
    private static final int TILE_SIZE_IN_PIXELS = 32;

    private enum Stage {
        REDUCED, FULL, SUPERSAMPLED, DONE
    }

    private final RenderEngine engine;
    private final PreviewListener listener;
    private final PreviewTimer timer;

    // All state below is guarded by this object's lock, which is never held while calling the listener.
    private boolean closed;
    private PreviewRequest request;
    /** Raised by every request, to recognize what belongs to an older one. */
    private long generation;
    /** What to calculate next for the current request. Everything after REDUCED waits for a pause. */
    private Stage next = Stage.DONE;
    private boolean paused;
    private Runnable cancelPause = () -> { };
    private int factor = FIRST_FACTOR;
    private Pass running;
    private boolean delivering;

    /** The listener is called on the threads of the engine. */
    public PreviewRenderer(RenderEngine engine, PreviewListener listener) {
        this(engine, listener, PreviewTimer.system());
    }

    PreviewRenderer(RenderEngine engine, PreviewListener listener, PreviewTimer timer) {
        this.engine = engine;
        this.listener = listener;
        this.timer = timer;
    }

    /** Shows this from now on. Call it for every change; it returns at once. */
    public synchronized void update(PreviewRequest request) {
        if (closed) {
            throw new IllegalStateException("The preview renderer is closed");
        }
        this.request = request;
        long current = ++generation;
        next = Stage.REDUCED;
        paused = false;
        cancelPause.run();
        cancelPause = timer.schedule(() -> inputPaused(current), PAUSE);
        if (running != null && running.stage != Stage.REDUCED && !delivering) {
            cancelRunning();
        }
        startNext();
    }

    /** Stops calculating. Apart from a call to the listener that is already in progress, none will follow. */
    @Override
    public void close() {
        synchronized (this) {
            closed = true;
            request = null;
            cancelPause.run();
            if (running != null && !delivering) {
                cancelRunning();
            }
        }
        timer.close(); // may wait for inputPaused, which needs the lock
    }

    private synchronized void inputPaused(long pausedGeneration) {
        if (pausedGeneration == generation && !closed) {
            paused = true;
            startNext();
        }
    }

    private void cancelRunning() {
        Pass pass = running;
        running = null; // first, because cancelling can report the end of the job right here
        pass.job.cancel();
    }

    private void startNext() {
        if (closed || running != null || next == Stage.DONE || (next != Stage.REDUCED && !paused)) {
            return;
        }
        Pass pass = new Pass(request, generation, next, next == Stage.REDUCED ? factor : 1, timer.nanoTime());
        pass.job = engine.submit(request.kernel(), pass.grid(), TILE_SIZE_IN_PIXELS * pass.supersampling(),
                pass.tiles::add, outcome -> ended(pass, outcome));
        running = pass;
    }

    private void ended(Pass pass, RenderOutcome outcome) {
        Duration elapsed = Duration.ofNanos(timer.nanoTime() - pass.startTime);
        synchronized (this) {
            if (running != pass) {
                return; // superseded
            }
            if (outcome.status() == RenderOutcome.Status.CANCELLED) {
                running = null; // the engine was closed
                return;
            }
            delivering = true;
        }
        Throwable failure = outcome.cause();
        try {
            if (failure == null) {
                failure = deliver(pass.toFrame(elapsed));
            }
            if (failure != null) {
                listener.failed(pass.request, failure);
            }
        } finally {
            delivered(pass, failure != null);
        }
    }

    private Throwable deliver(PreviewFrame frame) {
        try {
            listener.frameReady(frame);
            return null;
        } catch (Throwable e) {
            return e;
        }
    }

    private synchronized void delivered(Pass pass, boolean failed) {
        running = null;
        delivering = false;
        if (pass.generation == generation) {
            next = failed ? Stage.DONE : pass.following();
        }
        if (pass.stage == Stage.REDUCED && !failed) {
            adaptFactor(timer.nanoTime() - pass.startTime);
        }
        startNext();
    }

    /** Picks the best resolution that is expected to meet the target. Halving the factor means four times the work. */
    private void adaptFactor(long nanos) {
        double expected = nanos;
        while (expected > TARGET_NANOS && factor < MAX_FACTOR) {
            factor *= 2;
            expected /= 4;
        }
        while (expected * 4 <= RAISE_BELOW && factor > 1) {
            factor /= 2;
            expected *= 4;
        }
    }

    /** One calculation of a request at a certain quality. */
    private static final class Pass {

        final PreviewRequest request;
        final long generation;
        final Stage stage;
        final int factor;
        final long startTime;
        final Queue<Tile> tiles = new ConcurrentLinkedQueue<>();
        RenderJob job;

        Pass(PreviewRequest request, long generation, Stage stage, int factor, long startTime) {
            this.request = request;
            this.generation = generation;
            this.stage = stage;
            this.factor = factor;
            this.startTime = startTime;
        }

        int supersampling() {
            return stage == Stage.SUPERSAMPLED ? request.supersampling() : 1;
        }

        SampleGrid grid() {
            return stage == Stage.SUPERSAMPLED ? request.supersampledGrid() : request.reducedGrid(factor);
        }

        /** What is left to do afterwards. A reduced pass with factor 1 already has full resolution. */
        Stage following() {
            if (factor > 1) {
                return Stage.FULL;
            }
            return supersampling() < request.supersampling() ? Stage.SUPERSAMPLED : Stage.DONE;
        }

        PreviewFrame toFrame(Duration elapsed) {
            return new PreviewFrame(request, grid(), List.copyOf(tiles), factor, supersampling(), elapsed,
                    following() == Stage.DONE);
        }
    }
}
