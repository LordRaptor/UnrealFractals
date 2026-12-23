package lu.unreal.newtonfractals.engine;

import java.util.List;

/** The trivial test fractal: stores the position of every sample. A hook can hold up, observe or break single tiles. */
final class PositionKernel implements TileKernel {

    static final Channel RE = new Channel("re", ChannelType.DOUBLE);
    static final Channel IM = new Channel("im", ChannelType.DOUBLE);

    @FunctionalInterface
    interface Hook {
        void beforeTile(TileRegion region, Cancellation cancel);
    }

    private final Hook hook;

    PositionKernel() {
        this((region, cancel) -> { });
    }

    PositionKernel(Hook hook) {
        this.hook = hook;
    }

    @Override
    public List<Channel> channels() {
        return List.of(RE, IM);
    }

    @Override
    public boolean compute(TileRegion region, TileData out, Cancellation cancel) {
        hook.beforeTile(region, cancel);
        double[] re = out.doubles(RE);
        double[] im = out.doubles(IM);
        for (int row = 0; row < region.height(); row++) {
            if (cancel.isCancelled()) {
                return false;
            }
            for (int column = 0; column < region.width(); column++) {
                int index = row * region.width() + column;
                re[index] = region.grid().re(region.x() + column);
                im[index] = region.grid().im(region.y() + row);
            }
        }
        return true;
    }
}
