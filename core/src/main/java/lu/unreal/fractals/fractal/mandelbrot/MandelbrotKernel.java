package lu.unreal.fractals.fractal.mandelbrot;

import lu.unreal.fractals.engine.SampleGrid;
import lu.unreal.fractals.engine.TileRegion;

/**
 * Every sample is a c, and z begins at 0.
 *
 * <p>Besides finding cycles, there is a second shortcut: the two largest parts of the set have a simple formula. Close to their
 * edge, where rounding could make a difference, a point outside needs far more steps to escape than any iteration limit. So
 * neither changes a result.
 */
public final class MandelbrotKernel extends QuadraticKernel {

    public MandelbrotKernel(int iterationLimit) {
        super(iterationLimit);
    }

    @Override
    void row(TileRegion region, double im, int index, int limit, Values values) {
        final SampleGrid grid = region.grid();
        for (int column = 0; column < region.width(); column++) {
            double re = grid.re(region.x() + column);
            if (isInLargestParts(re, im)) {
                storeInside(values, index + column);
            } else {
                iterate(0, 0, re, im, limit, values, index + column);
            }
        }
    }

    /** Whether c is in the heart shape, where z settles at one value, or in the disc left of it, where it alternates. */
    private static boolean isInLargestParts(double re, double im) {
        double imSquared = im * im;
        double fromFocus = re - 0.25;
        double q = fromFocus * fromFocus + imSquared;
        // A difference, because squares of extreme values are infinite, and those would count as equal.
        return 0.25 * imSquared - q * (q + fromFocus) >= 0 || (re + 1) * (re + 1) + imSquared <= 0.0625;
    }
}
