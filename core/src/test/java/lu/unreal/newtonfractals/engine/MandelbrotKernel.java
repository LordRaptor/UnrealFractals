package lu.unreal.newtonfractals.engine;

import java.util.List;

/** The Mandelbrot check of the design: shows that a second fractal fits the engine without any change to it. */
record MandelbrotKernel(int limit, double escapeRadius) implements TileKernel {

    static final Channel ITERATIONS = new Channel("iterations", ChannelType.INT);
    static final Channel Z_RE = new Channel("zRe", ChannelType.DOUBLE);
    static final Channel Z_IM = new Channel("zIm", ChannelType.DOUBLE);

    @Override
    public List<Channel> channels() {
        return List.of(ITERATIONS, Z_RE, Z_IM);
    }

    @Override
    public boolean compute(TileRegion region, TileData out, Cancellation cancel) {
        int[] iterations = out.ints(ITERATIONS);
        double[] zRe = out.doubles(Z_RE);
        double[] zIm = out.doubles(Z_IM);
        double escapeSquare = escapeRadius * escapeRadius;
        for (int row = 0; row < region.height(); row++) {
            if (cancel.isCancelled()) {
                return false;
            }
            double cIm = region.grid().im(region.y() + row);
            for (int column = 0; column < region.width(); column++) {
                double cRe = region.grid().re(region.x() + column);
                double re = 0;
                double im = 0;
                int n = 0;
                while (n < limit && re * re + im * im <= escapeSquare) {
                    double nextRe = re * re - im * im + cRe;
                    im = 2 * re * im + cIm;
                    re = nextRe;
                    n++;
                }
                int index = row * region.width() + column;
                iterations[index] = n;
                zRe[index] = re;
                zIm[index] = im;
            }
        }
        return true;
    }
}
