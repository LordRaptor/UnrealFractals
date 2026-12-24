package lu.unreal.fractals.app;

import lu.unreal.fractals.engine.Cancellation;
import lu.unreal.fractals.engine.Channel;
import lu.unreal.fractals.engine.TileData;
import lu.unreal.fractals.engine.TileKernel;
import lu.unreal.fractals.engine.TileRegion;

import java.util.List;

/** Fails on every tile. */
record FailingKernel(List<Channel> channels) implements TileKernel {

    @Override
    public boolean compute(TileRegion region, TileData out, Cancellation cancel) {
        throw new IllegalStateException("cannot be calculated");
    }
}
