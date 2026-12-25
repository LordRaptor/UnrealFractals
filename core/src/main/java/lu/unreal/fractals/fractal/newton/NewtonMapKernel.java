package lu.unreal.fractals.fractal.newton;

import lu.unreal.fractals.engine.SampleGrid;
import lu.unreal.fractals.engine.TileRegion;

/**
 * Every sample is the position of one root, and z begins at the average of all roots. With fewer than
 * {@link NewtonMapFormula#MIN_ROOTS} there is no result, because only rounding would decide what it is.
 */
public final class NewtonMapKernel extends NewtonStepKernel {

    private final int root;
    private final int count;
    /** The sum of the other roots. */
    private final double sumRe;
    private final double sumIm;

    public NewtonMapKernel(NewtonMapFormula formula, int iterationLimit) {
        super(formula.at(new Root(0, 0)), iterationLimit);
        root = formula.root();
        count = formula.count();
        sumRe = formula.fixed().roots().stream().mapToDouble(Root::re).reduce(0, Double::sum);
        sumIm = formula.fixed().roots().stream().mapToDouble(Root::im).reduce(0, Double::sum);
    }

    @Override
    void row(TileRegion region, double im, int index, Output out) {
        final SampleGrid grid = region.grid();
        for (int column = 0; column < region.width(); column++) {
            if (count < NewtonMapFormula.MIN_ROOTS) {
                out.store(index + column, NewtonKernel.UNDEFINED, 0, 0, 0, 0);
            } else {
                double re = grid.re(region.x() + column);
                out.moveRoot(root, re, im);
                iterate((sumRe + re) / count, (sumIm + im) / count, 0, 0, out, index + column);
            }
        }
    }
}
