package lu.unreal.newtonfractals.engine;

import java.util.List;
import java.util.concurrent.CompletableFuture;

/** A render in progress. Several workers take tiles from it until none are left or it is stopped. */
public final class RenderJob {

    private final TileKernel kernel;
    private final TileSink sink;
    private final List<TileRegion> regions;
    private final CompletableFuture<RenderOutcome> completion = new CompletableFuture<>();

    private int next;
    private int running;
    /** Why the job was stopped early; the first reason counts. Written while holding the lock. */
    private volatile RenderOutcome stopped;

    RenderJob(TileKernel kernel, List<TileRegion> regions, TileSink sink) {
        this.kernel = kernel;
        this.regions = regions;
        this.sink = sink;
    }

    /**
     * Stops the render. It ends as soon as the running tiles have noticed, which is at once if there are none. Does
     * nothing if it has already ended.
     */
    public void cancel() {
        stop(RenderOutcome.CANCELLED);
    }

    /**
     * Completes normally, exactly once, with the way the render ended. By then every call to the {@link TileSink} has
     * returned, and no more will follow.
     */
    public CompletableFuture<RenderOutcome> completion() {
        return completion.copy(); // so that callers cannot complete the job
    }

    /** Calculates tiles until there is nothing left to do. Called by each worker. */
    void work() {
        TileRegion region;
        while ((region = takeTile()) != null) {
            try {
                render(region);
            } catch (Throwable e) {
                stop(RenderOutcome.failed(e));
            } finally {
                tileEnded();
            }
        }
    }

    private void render(TileRegion region) throws Exception {
        TileData data = new TileData(kernel.channels(), region.width(), region.height());
        boolean complete = kernel.compute(region, data, () -> stopped != null);
        if (stopped != null) {
            return;
        }
        if (!complete) {
            throw new IllegalStateException("The kernel gave up a tile without being cancelled: " + region);
        }
        sink.accept(new Tile(region, data));
    }

    private synchronized TileRegion takeTile() {
        if (stopped != null || next == regions.size()) {
            return null;
        }
        running++;
        return regions.get(next++);
    }

    private void stop(RenderOutcome reason) {
        synchronized (this) {
            if (stopped != null || (running == 0 && next == regions.size())) {
                return;
            }
            stopped = reason;
            if (running > 0) {
                return; // the last running tile ends the job
            }
        }
        completion.complete(reason);
    }

    private void tileEnded() {
        RenderOutcome outcome;
        synchronized (this) {
            running--;
            if (running > 0 || (stopped == null && next < regions.size())) {
                return;
            }
            outcome = stopped == null ? RenderOutcome.COMPLETED : stopped;
        }
        completion.complete(outcome);
    }
}
