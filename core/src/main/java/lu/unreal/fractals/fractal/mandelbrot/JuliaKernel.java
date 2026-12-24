package lu.unreal.fractals.fractal.mandelbrot;

import lu.unreal.fractals.engine.SampleGrid;
import lu.unreal.fractals.engine.TileRegion;

/** Every sample is where z begins, and c is always the same. At z = 0, the result is that of {@link MandelbrotKernel} at c. */
public final class JuliaKernel extends QuadraticKernel {

    private final double cRe;
    private final double cIm;

    public JuliaKernel(double cRe, double cIm, int iterationLimit) {
        super(iterationLimit);
        this.cRe = cRe;
        this.cIm = cIm;
    }

    @Override
    void row(TileRegion region, double im, int index, int limit, Values values) {
        final SampleGrid grid = region.grid();
        for (int column = 0; column < region.width(); column++) {
            iterate(grid.re(region.x() + column), im, cRe, cIm, limit, values, index + column);
        }
    }
}
