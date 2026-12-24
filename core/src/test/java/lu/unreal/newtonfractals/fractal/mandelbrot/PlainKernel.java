package lu.unreal.newtonfractals.fractal.mandelbrot;

import lu.unreal.newtonfractals.engine.Cancellation;
import lu.unreal.newtonfractals.engine.Channel;
import lu.unreal.newtonfractals.engine.TileData;
import lu.unreal.newtonfractals.engine.TileKernel;
import lu.unreal.newtonfractals.engine.TileRegion;
import lu.unreal.newtonfractals.fractal.escape.EscapeTime;

import java.util.List;

/** The loop of {@link MandelbrotKernel} without its shortcuts, to compare the results and the speed. */
record PlainKernel(int limit) implements TileKernel {

    @Override
    public List<Channel> channels() {
        return EscapeTime.CHANNELS;
    }

    @Override
    public boolean compute(TileRegion region, TileData out, Cancellation cancel) {
        for (int row = 0; row < region.height(); row++) {
            row(region, row, out.shorts(EscapeTime.ITERATIONS), out.floats(EscapeTime.Z_RE), out.floats(EscapeTime.Z_IM));
        }
        return true;
    }

    private void row(TileRegion region, int row, short[] iterations, float[] zRes, float[] zIms) {
        final int limit = this.limit;
        double cIm = region.grid().im(region.y() + row);
        for (int column = 0; column < region.width(); column++) {
            double cRe = region.grid().re(region.x() + column);
            double zRe = 0;
            double zIm = 0;
            double reSquared = 0;
            double imSquared = 0;
            int n = 0;
            while (true) {
                zIm = 2 * zRe * zIm + cIm;
                zRe = reSquared - imSquared + cRe;
                n++;
                reSquared = zRe * zRe;
                imSquared = zIm * zIm;
                if (reSquared + imSquared > EscapeTime.RADIUS * EscapeTime.RADIUS) {
                    break;
                }
                if (n == limit) {
                    n = 0;
                    zRe = 0;
                    zIm = 0;
                    break;
                }
            }
            int index = row * region.width() + column;
            iterations[index] = (short) n;
            zRes[index] = (float) zRe;
            zIms[index] = (float) zIm;
        }
    }
}
