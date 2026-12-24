package lu.unreal.fractals.engine;

import java.time.Duration;
import java.util.List;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;

/**
 * Keeps a preview up to date while its input changes. Each request is first calculated at a reduced resolution, chosen so
 * that updates stay fluid. Once input has paused, it is refined to full resolution and then to its supersampling.
 *
 * <p>A new request replaces the previous one and cancels its refinement. A reduced pass that is already running is
 * finished and shown first, because otherwise continuous input would never show anything. There are limits to this, since
 * a request can suddenly be much slower than those before it:
 * <ul>
 * <li>Above the lowest resolution, a pass that is overdue is given up when newer input is waiting, which then starts at
 * the lowest resolution.
 * <li>At the lowest resolution, a pass gets one second before it is given up for newer input. Every time that happens the
 * next one gets twice as long, until a frame has been shown. So an old request never blocks a new one for long, and
 * continuous input still shows frames, however slow they are.
 * </ul>
 * A request that is much cheaper than the one before replaces it at once, see {@link PreviewRequest#maxSteps}.
 *
 * <p>Supersampling is reduced if its values would take up too much memory. {@link PreviewFrame#supersampling} is then
 * lower than requested in the final frame.
 *
 * <p>The engine is not closed by this class. Close this before the engine.
 */
public final class PreviewRenderer implements AutoCloseable {

    /** How long input must pause before refining. */
    private static final Duration PAUSE = Duration.ofMillis(150);

    private static final long TARGET_NANOS = Duration.ofMillis(33).toNanos();
    /** The resolution is only raised if that is expected to stay below the target by this much, to avoid flickering. */
    private static final double RAISE_BELOW = 0.65 * TARGET_NANOS;
    /** When to give up a reduced pass for newer input. */
    private static final Duration OVERDUE = Duration.ofMillis(250);
    private static final Duration FIRST_PATIENCE_AT_MAX_FACTOR = Duration.ofSeconds(1);

    private static final int MAX_FACTOR = 8;
    private static final int FIRST_FACTOR = 4;

    /** Small, so that even a reduced image keeps all workers busy. */
    private static final int TILE_SIZE_IN_PIXELS = 32;

    /**
     * Share of the largest possible heap for one frame. The listener may keep the values of the latest frame: every request
     * starts with passes of one sample per pixel or less, so those have replaced a supersampled frame before the next one is
     * calculated. The rest is for them, for finished pictures, and for everything else in the app.
     */
    private static final int HEAP_SHARE = 4;

    private enum Stage {
        REDUCED, FULL, SUPERSAMPLED, DONE
    }

    private final RenderEngine engine;
    private final PreviewListener listener;
    private final PreviewTimer timer;
    private final long maxFrameBytes;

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
    private Duration patienceAtMaxFactor = FIRST_PATIENCE_AT_MAX_FACTOR;
    private Pass running;
    private boolean delivering;

    /** The listener is called on the threads of the engine. */
    public PreviewRenderer(RenderEngine engine, PreviewListener listener) {
        this(engine, listener, PreviewTimer.system());
    }

    PreviewRenderer(RenderEngine engine, PreviewListener listener, PreviewTimer timer) {
        this(engine, listener, timer, Runtime.getRuntime().maxMemory() / HEAP_SHARE);
    }

    /** @param maxFrameBytes supersampling is reduced until the values of a frame fit in this */
    PreviewRenderer(RenderEngine engine, PreviewListener listener, PreviewTimer timer, long maxFrameBytes) {
        this.engine = engine;
        this.listener = listener;
        this.timer = timer;
        this.maxFrameBytes = maxFrameBytes;
    }

    /** Shows this from now on. Call it for every change; it returns at once. */
    public synchronized void update(PreviewRequest request) {
        if (closed) {
            throw new IllegalStateException("The preview renderer is closed");
        }
        boolean muchCheaper = this.request != null && request.isMuchCheaperThan(this.request);
        this.request = request;
        long current = ++generation;
        next = Stage.REDUCED;
        paused = false;
        cancelPause.run();
        cancelPause = timer.schedule(() -> inputPaused(current), PAUSE);
        if (running != null && running.stage != Stage.REDUCED && !delivering) {
            cancelRunning();
        }
        if (muchCheaper) {
            forgetSlowRequests();
        }
        giveUpIfOverdue();
        startNext();
    }

    /** Stops calculating until the next {@link #update}. Does not wait, as {@link #close}. */
    public synchronized void stop() {
        generation++; // so that nothing follows a pass that is just being delivered
        request = null;
        next = Stage.DONE;
        cancelPause.run();
        if (running != null && !delivering) {
            cancelRunning();
        }
    }

    /** What was learned from more expensive requests must not delay cheaper ones. */
    private void forgetSlowRequests() {
        patienceAtMaxFactor = FIRST_PATIENCE_AT_MAX_FACTOR;
        if (running != null && !delivering) {
            cancelRunning();
        }
    }

    /**
     * Stops calculating. Does not wait: one call to the listener that is already in progress may still finish after this
     * has returned, but no other will follow.
     */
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
        pass.cancelOverdueCheck.run();
        pass.job.cancel();
    }

    private synchronized void becameOverdue(Pass pass) {
        if (running == pass && !closed) {
            giveUpIfOverdue();
            startNext();
        }
    }

    /** Cancels a reduced pass that has used up its time, if newer input is waiting. See the class comment. */
    private void giveUpIfOverdue() {
        if (running == null || delivering || running.stage != Stage.REDUCED || running.generation == generation
                || timer.nanoTime() - running.startTime < running.patience.toNanos()) {
            return;
        }
        if (running.factor == MAX_FACTOR) {
            patienceAtMaxFactor = running.patience.multipliedBy(2);
        }
        factor = MAX_FACTOR;
        cancelRunning();
    }

    private void startNext() {
        if (closed || running != null || next == Stage.DONE || (next != Stage.REDUCED && !paused)) {
            return;
        }
        Pass pass = new Pass(request, generation, next, next == Stage.REDUCED ? factor : 1,
                affordableSupersampling(request), factor == MAX_FACTOR ? patienceAtMaxFactor : OVERDUE,
                timer.nanoTime());
        if (pass.stage == Stage.REDUCED) {
            pass.cancelOverdueCheck = timer.schedule(() -> becameOverdue(pass), pass.patience);
        }
        pass.job = engine.submit(request.kernel(), pass.grid(), TILE_SIZE_IN_PIXELS * pass.supersampling(),
                pass.tiles::add, outcome -> ended(pass, outcome));
        running = pass;
    }

    private int affordableSupersampling(PreviewRequest request) {
        long bytesPerSample = request.kernel().channels().stream().mapToLong(channel -> channel.type().bytes()).sum();
        long bytesPerImage = bytesPerSample * request.width() * request.height();
        int supersampling = request.supersampling();
        while (supersampling > 1 && bytesPerImage * supersampling * supersampling > maxFrameBytes) {
            supersampling--;
        }
        return supersampling;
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
            pass.cancelOverdueCheck.run();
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
        } catch (Throwable e) { // would be lost otherwise, because the engine calls this through a future
            Thread thread = Thread.currentThread();
            thread.getUncaughtExceptionHandler().uncaughtException(thread, e);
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
            patienceAtMaxFactor = FIRST_PATIENCE_AT_MAX_FACTOR;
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
        /** The supersampling of the last pass for this request. */
        final int finalSupersampling;
        /** After this time, a reduced pass is given up for newer input. */
        final Duration patience;
        final long startTime;
        final Queue<Tile> tiles = new ConcurrentLinkedQueue<>();
        RenderJob job;
        Runnable cancelOverdueCheck = () -> { };

        Pass(PreviewRequest request, long generation, Stage stage, int factor, int finalSupersampling, Duration patience,
             long startTime) {
            this.request = request;
            this.generation = generation;
            this.stage = stage;
            this.factor = factor;
            this.finalSupersampling = finalSupersampling;
            this.patience = patience;
            this.startTime = startTime;
        }

        int supersampling() {
            return stage == Stage.SUPERSAMPLED ? finalSupersampling : 1;
        }

        SampleGrid grid() {
            return stage == Stage.SUPERSAMPLED ? request.supersampledGrid(finalSupersampling)
                    : request.reducedGrid(factor);
        }

        /** What is left to do afterwards. A reduced pass with factor 1 already has full resolution. */
        Stage following() {
            if (factor > 1) {
                return Stage.FULL;
            }
            return supersampling() < finalSupersampling ? Stage.SUPERSAMPLED : Stage.DONE;

        }

        PreviewFrame toFrame(Duration elapsed) {
            return new PreviewFrame(request, grid(), List.copyOf(tiles), factor, supersampling(), elapsed,
                    following() == Stage.DONE);
        }
    }
}
