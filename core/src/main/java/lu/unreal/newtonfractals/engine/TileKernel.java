package lu.unreal.newtonfractals.engine;

import java.util.List;

/**
 * Calculates a fractal, one tile per call. Implementations are immutable and shared between threads, and check for
 * cancellation at least once per row.
 */
public interface TileKernel {

    List<Channel> channels();

    /**
     * Fills {@code out}, which must have this kernel's channels and the size of the region.
     *
     * @return false if cancelled before the tile was complete; the data is then unusable
     */
    boolean compute(TileRegion region, TileData out, Cancellation cancel);
}
