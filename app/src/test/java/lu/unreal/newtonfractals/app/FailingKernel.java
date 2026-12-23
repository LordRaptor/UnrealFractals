package lu.unreal.newtonfractals.app;

import lu.unreal.newtonfractals.engine.Cancellation;
import lu.unreal.newtonfractals.engine.Channel;
import lu.unreal.newtonfractals.engine.TileData;
import lu.unreal.newtonfractals.engine.TileKernel;
import lu.unreal.newtonfractals.engine.TileRegion;

import java.util.List;

/** Fails on every tile. */
record FailingKernel(List<Channel> channels) implements TileKernel {

    @Override
    public boolean compute(TileRegion region, TileData out, Cancellation cancel) {
        throw new IllegalStateException("cannot be calculated");
    }
}
