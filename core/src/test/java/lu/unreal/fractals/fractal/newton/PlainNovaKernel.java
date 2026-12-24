package lu.unreal.fractals.fractal.newton;

import lu.unreal.fractals.engine.Cancellation;
import lu.unreal.fractals.engine.Channel;
import lu.unreal.fractals.engine.TileData;
import lu.unreal.fractals.engine.TileKernel;
import lu.unreal.fractals.engine.TileRegion;

import java.util.List;

/**
 * The same arithmetic as {@link NewtonStepKernel} without looking for cycles, so all results must be the same to the last bit. Only
 * for normal numbers, and for an A whose real part is the larger one.
 */
final class PlainNovaKernel implements TileKernel {

    private final NovaFormula formula;
    private final int limit;

    PlainNovaKernel(NovaFormula formula, int limit) {
        this.formula = formula;
        this.limit = limit;
    }

    @Override
    public List<Channel> channels() {
        return NewtonFractal.INSTANCE.createKernel(formula.newton(), 1).channels();
    }

    @Override
    public boolean compute(TileRegion region, TileData out, Cancellation cancel) {
        for (int i = 0; i < region.width() * region.height(); i++) {
            iterate(region.grid().re(region.x() + i % region.width()), region.grid().im(region.y() + i / region.width()), out, i);
        }
        return true;
    }

    private void iterate(double zRe, double zIm, TileData out, int index) {
        NewtonFormula newton = formula.newton();
        double aRe = newton.aRe();
        double aIm = newton.aIm();
        double restRe = (formula.cRe() + formula.cIm() * (aIm / aRe)) / (aRe + aIm * (aIm / aRe)); // c / A
        double restIm = (formula.cIm() - formula.cRe() * (aIm / aRe)) / (aRe + aIm * (aIm / aRe));
        double maxSquare = 0;
        int root = NewtonKernel.NOT_CONVERGED;
        int n = 0;
        for (; ; n++) {
            double sumRe = 0;
            double sumIm = 0;
            boolean onRoot = false;
            for (Root each : newton.roots()) {
                double uRe = zRe - each.re();
                double uIm = zIm - each.im();
                double square = uRe * uRe + uIm * uIm;
                onRoot |= square == 0;
                sumRe += uRe * (1 / square);
                sumIm -= uIm * (1 / square);
            }
            double sumSquare = sumRe * sumRe + sumIm * sumIm;
            double qRe = onRoot ? 0 : sumRe * (1 / sumSquare);
            double qIm = onRoot ? 0 : -sumIm * (1 / sumSquare);
            double leftRe = qRe - restRe;
            double leftIm = qIm - restIm;
            if (leftRe * leftRe + leftIm * leftIm <= newton.epsilon() * newton.epsilon()) {
                root = nearest(zRe, zIm);
                break;
            }
            if (n == limit) {
                break;
            }
            zRe = zRe - (aRe * qRe - aIm * qIm) + formula.cRe();
            zIm = zIm - (aRe * qIm + aIm * qRe) + formula.cIm();
            maxSquare = Math.max(maxSquare, zRe * zRe + zIm * zIm);
        }
        out.bytes(NewtonKernel.ROOT)[index] = (byte) root;
        out.shorts(NewtonKernel.ITERATIONS)[index] = (short) n;
        out.floats(NewtonKernel.Z_RE)[index] = (float) zRe;
        out.floats(NewtonKernel.Z_IM)[index] = (float) zIm;
        out.floats(NewtonKernel.MAX_ABS)[index] = (float) Math.sqrt(maxSquare);
    }

    private int nearest(double re, double im) {
        int nearest = 0;
        for (int k = 1; k < formula.newton().roots().size(); k++) {
            if (distance(k, re, im) < distance(nearest, re, im)) {
                nearest = k;
            }
        }
        return nearest;
    }

    private double distance(int k, double re, double im) {
        Root root = formula.newton().roots().get(k);
        return Math.hypot(root.re() - re, root.im() - im);
    }
}
