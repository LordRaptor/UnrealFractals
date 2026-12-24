package lu.unreal.fractals.fractal.mandelbrot;

import lu.unreal.fractals.engine.Cancellation;
import lu.unreal.fractals.engine.Channel;
import lu.unreal.fractals.engine.TileData;
import lu.unreal.fractals.engine.TileKernel;
import lu.unreal.fractals.engine.TileRegion;
import lu.unreal.fractals.fractal.escape.EscapeTime;

import java.util.List;

/**
 * The loop of {@link QuadraticKernel} without any shortcut, to compare the results and the speed.
 *
 * @param c the parameter of a Julia set, or null for the Mandelbrot set
 */
record PlainKernel(JuliaFractal.Parameter c, int limit) implements TileKernel {

    PlainKernel(int limit) {
        this(null, limit);
    }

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
        double im = region.grid().im(region.y() + row);
        double cIm = c == null ? im : c.im();
        for (int column = 0; column < region.width(); column++) {
            double re = region.grid().re(region.x() + column);
            double cRe = c == null ? re : c.re();
            double zRe = c == null ? 0 : re;
            double zIm = c == null ? 0 : im;
            double reSquared = zRe * zRe;
            double imSquared = zIm * zIm;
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
