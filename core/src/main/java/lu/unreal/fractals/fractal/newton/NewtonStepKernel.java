package lu.unreal.fractals.fractal.newton;

import lu.unreal.fractals.engine.Cancellation;
import lu.unreal.fractals.engine.Channel;
import lu.unreal.fractals.engine.TileData;
import lu.unreal.fractals.engine.TileKernel;
import lu.unreal.fractals.engine.TileRegion;

import java.util.List;

/**
 * Iterates {@code z - A * p(z) / p'(z) + c}, and stores the same values as {@link NewtonKernel}. What a pixel stands for is decided
 * by the subclasses, outside of the loop.
 *
 * <p>With c other than 0, z does not settle at a root any more. So this stops when a <b>step</b> is at most epsilon * |A|, which for
 * c = 0 is the rule of Newton's kernel, and takes the root that is nearest to that place. With A = 0 nothing ever settles.
 *
 * <p>Points that never settle would take the whole iteration limit. Most of them end in a cycle of exactly the same numbers, as
 * for the Mandelbrot set. Then only the rest that is left after whole rounds is calculated, so all values stay the same.
 *
 * <p>There is only one loop, for complex A, because it costs little here. See docs/benchmarks/nova.md.
 */
abstract sealed class NewtonStepKernel implements TileKernel permits NovaKernel, NovaMapKernel, NewtonMapKernel {

    /** Below this, the squared sum of reciprocals has underflowed or is about to. */
    private static final double SMALLEST_SAFE_SQUARE = 1e-280;
    /** When a value is remembered for the first time. Then again after twice as many steps, so that any cycle fits in between. */
    private static final int FIRST_CHECKPOINT = 8;

    private final double[] rootsRe;
    private final double[] rootsIm;
    private final double aRe;
    private final double aIm;
    private final int limit;
    private final double epsilonSquared;

    NewtonStepKernel(NewtonFormula formula, int iterationLimit) {
        NewtonParameters checked = formula.withIterationLimit(iterationLimit);
        rootsRe = checked.roots().stream().mapToDouble(Root::re).toArray();
        rootsIm = checked.roots().stream().mapToDouble(Root::im).toArray();
        aRe = checked.aRe();
        aIm = checked.aIm();
        limit = checked.iterationLimit();
        epsilonSquared = checked.epsilon() * checked.epsilon();
    }

    @Override
    public final List<Channel> channels() {
        return List.of(NewtonKernel.ROOT, NewtonKernel.ITERATIONS, NewtonKernel.Z_RE, NewtonKernel.Z_IM, NewtonKernel.MAX_ABS);
    }

    @Override
    public final boolean compute(TileRegion region, TileData out, Cancellation cancel) {
        if (out.width() != region.width() || out.height() != region.height()) {
            throw new IllegalArgumentException("Data is " + out.width() + "x" + out.height() + ", but the region is "
                    + region.width() + "x" + region.height());
        }
        Output output = new Output(out, rootsRe.clone(), rootsIm.clone());
        for (int row = 0; row < region.height(); row++) {
            if (cancel.isCancelled()) {
                return false;
            }
            row(region, region.grid().im(region.y() + row), row * region.width(), output);
        }
        return true;
    }

    /** Calls {@link #iterate} for one row, whose first sample has this index. */
    abstract void row(TileRegion region, double im, int index, Output out);

    /** Follows a single orbit from this z and stores what becomes of it. */
    final void iterate(double zRe, double zIm, double cRe, double cIm, Output out, int index) {
        final double[] rootsRe = out.rootsRe;
        final double[] rootsIm = out.rootsIm;
        final double aRe = this.aRe;
        final double aIm = this.aIm;
        final double epsilonSquared = this.epsilonSquared;
        final int limit = this.limit;
        if (rootsRe.length == 0) {
            out.store(index, NewtonKernel.UNDEFINED, 0, zRe, zIm, 0);
            return;
        }
        // A step is -A * (q - c / A) with q = p / p', so the rule becomes |q - c / A| <= epsilon.
        out.divide(cRe, cIm, aRe, aIm);
        final double restRe = out.qRe; // not finite for A = 0, which is never close to anything
        final double restIm = out.qIm;
        double maxSquare = 0;
        double oldRe = zRe;
        double oldIm = zIm;
        int checked = 0;
        int checkpoint = FIRST_CHECKPOINT;
        int n = 0;
        byte result;
        while (true) {
            double sumRe = 0;
            double sumIm = 0;
            for (int k = 0; k < rootsRe.length; k++) {
                double uRe = zRe - rootsRe[k];
                double uIm = zIm - rootsIm[k];
                double inverse = 1 / (uRe * uRe + uIm * uIm);
                sumRe += uRe * inverse;
                sumIm -= uIm * inverse;
            }
            double sumSquare = sumRe * sumRe + sumIm * sumIm;
            double qRe;
            double qIm;
            if (sumSquare > SMALLEST_SAFE_SQUARE && sumSquare <= Double.MAX_VALUE) {
                double inverse = 1 / sumSquare;
                qRe = sumRe * inverse;
                qIm = -sumIm * inverse;
            } else { // also for NaN, which is what a z exactly on a root gives
                if (!evaluateSafely(zRe, zIm, out)) {
                    result = NewtonKernel.UNDEFINED;
                    break;
                }
                qRe = out.qRe;
                qIm = out.qIm;
            }
            double leftRe = qRe - restRe;
            double leftIm = qIm - restIm;
            if (leftRe * leftRe + leftIm * leftIm <= epsilonSquared) {
                result = nearestRoot(rootsRe, rootsIm, zRe, zIm);
                break;
            }
            if (n == limit) {
                result = NewtonKernel.NOT_CONVERGED;
                break;
            }
            double nextRe = zRe - (aRe * qRe - aIm * qIm) + cRe;
            double nextIm = zIm - (aRe * qIm + aIm * qRe) + cIm;
            double square = nextRe * nextRe + nextIm * nextIm;
            if (!(square <= Double.MAX_VALUE) && !(Double.isFinite(nextRe) && Double.isFinite(nextIm))) {
                result = NewtonKernel.UNDEFINED;
                break;
            }
            zRe = nextRe;
            zIm = nextIm;
            n++;
            if (square > maxSquare) {
                maxSquare = square;
            }
            if (zRe == oldRe && zIm == oldIm) {
                n = limit - (limit - n) % (n - checked); // leaves out whole rounds, which change nothing
                oldRe = Double.NaN;
            } else if (n == checkpoint) {
                oldRe = zRe;
                oldIm = zIm;
                checked = n;
                checkpoint = 2 * n;
            }
        }
        out.store(index, result, n, zRe, zIm, maxSquare);
    }

    /**
     * Calculates p / p' without squares that could overflow or underflow. Slower, and only needed exactly on a root, where
     * p' is 0, and for extreme values.
     *
     * @return whether it is defined, with the quotient in {@code out}
     */
    private static boolean evaluateSafely(double zRe, double zIm, Output out) {
        final double[] rootsRe = out.rootsRe;
        final double[] rootsIm = out.rootsIm;
        double sumRe = 0;
        double sumIm = 0;
        for (int k = 0; k < rootsRe.length; k++) {
            double uRe = zRe - rootsRe[k];
            double uIm = zIm - rootsIm[k];
            if (uRe == 0 && uIm == 0) {
                out.qRe = 0;
                out.qIm = 0;
                return true;
            }
            out.divide(1, 0, uRe, uIm);
            sumRe += out.qRe;
            sumIm += out.qIm;
        }
        if (sumRe == 0 && sumIm == 0 || Double.isNaN(sumRe) || Double.isNaN(sumIm)) {
            return false; // p' is 0, or even the distance to a root overflows
        }
        if (Double.isFinite(sumRe) && Double.isFinite(sumIm)) {
            out.divide(1, 0, sumRe, sumIm);
        } else { // the distance to a root is too small for its reciprocal
            out.qRe = 0;
            out.qIm = 0;
        }
        return Double.isFinite(out.qRe) && Double.isFinite(out.qIm);
    }

    /** Equal roots share the lowest index. */
    private static byte nearestRoot(double[] rootsRe, double[] rootsIm, double zRe, double zIm) {
        int nearest = 0;
        double smallest = Double.POSITIVE_INFINITY;
        for (int k = 0; k < rootsRe.length; k++) {
            double uRe = zRe - rootsRe[k];
            double uIm = zIm - rootsIm[k];
            double square = uRe * uRe + uIm * uIm;
            if (square < smallest) {
                smallest = square;
                nearest = k;
            }
        }
        return (byte) nearest;
    }

    /** The arrays of one tile, the roots, and room for a quotient. Belongs to a single call. */
    static final class Output {

        private final double[] rootsRe;
        private final double[] rootsIm;
        private final byte[] root;
        private final short[] iterations;
        private final float[] zRe;
        private final float[] zIm;
        private final float[] maxAbs;
        private double qRe;
        private double qIm;

        private Output(TileData data, double[] rootsRe, double[] rootsIm) {
            this.rootsRe = rootsRe;
            this.rootsIm = rootsIm;
            root = data.bytes(NewtonKernel.ROOT);
            iterations = data.shorts(NewtonKernel.ITERATIONS);
            zRe = data.floats(NewtonKernel.Z_RE);
            zIm = data.floats(NewtonKernel.Z_IM);
            maxAbs = data.floats(NewtonKernel.MAX_ABS);
        }

        /** Puts a root elsewhere for the samples that follow. */
        void moveRoot(int index, double re, double im) {
            rootsRe[index] = re;
            rootsIm[index] = im;
        }

        void store(int index, byte result, int n, double re, double im, double maxSquare) {
            root[index] = result;
            iterations[index] = (short) n;
            zRe[index] = toFloat(re);
            zIm[index] = toFloat(im);
            maxAbs[index] = toFloat(Math.sqrt(maxSquare));
        }

        /** Keeps the quotient of two complex numbers, scaled by the larger part so that no square can overflow. */
        private void divide(double re, double im, double byRe, double byIm) {
            if (Math.abs(byRe) >= Math.abs(byIm)) {
                double ratio = byIm / byRe;
                double denominator = byRe + byIm * ratio;
                qRe = (re + im * ratio) / denominator;
                qIm = (im - re * ratio) / denominator;
            } else {
                double ratio = byRe / byIm;
                double denominator = byRe * ratio + byIm;
                qRe = (re * ratio + im) / denominator;
                qIm = (im * ratio - re) / denominator;
            }
        }

        /** Converts to float, limiting the size instead of overflowing to infinity. */
        private static float toFloat(double value) {
            return (float) Math.clamp(value, -Float.MAX_VALUE, Float.MAX_VALUE);
        }
    }
}
