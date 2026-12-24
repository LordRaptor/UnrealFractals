package lu.unreal.fractals.fractal.newton;

import lu.unreal.fractals.engine.SampleGrid;
import lu.unreal.fractals.engine.TileRegion;

/** Every sample is where z begins, and c is always the same. Where the map begins, the result is that of the map at c. */
public final class NovaKernel extends NewtonStepKernel {

    private final double cRe;
    private final double cIm;

    public NovaKernel(NovaFormula formula, int iterationLimit) {
        super(formula.newton(), iterationLimit);
        cRe = formula.cRe();
        cIm = formula.cIm();
    }

    @Override
    void row(TileRegion region, double im, int index, Output out) {
        final SampleGrid grid = region.grid();
        for (int column = 0; column < region.width(); column++) {
            iterate(grid.re(region.x() + column), im, cRe, cIm, out, index + column);
        }
    }
}
