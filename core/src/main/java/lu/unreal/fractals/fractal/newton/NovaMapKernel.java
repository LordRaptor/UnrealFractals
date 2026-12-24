package lu.unreal.fractals.fractal.newton;

import lu.unreal.fractals.engine.SampleGrid;
import lu.unreal.fractals.engine.TileRegion;

/** Every sample is a c, and z always begins at the same place. */
public final class NovaMapKernel extends NewtonStepKernel {

    private final CriticalPoint start;

    public NovaMapKernel(NovaMapFormula formula, int iterationLimit) {
        super(formula.newton(), iterationLimit);
        start = formula.startPoint();
    }

    @Override
    void row(TileRegion region, double im, int index, Output out) {
        final SampleGrid grid = region.grid();
        for (int column = 0; column < region.width(); column++) {
            iterate(start.re(), start.im(), grid.re(region.x() + column), im, out, index + column);
        }
    }
}
