package lu.unreal.newtonfractals.fractal.newton;

import lu.unreal.newtonfractals.engine.Cancellation;
import lu.unreal.newtonfractals.engine.Channel;
import lu.unreal.newtonfractals.engine.ChannelType;
import lu.unreal.newtonfractals.engine.SampleGrid;
import lu.unreal.newtonfractals.engine.TileData;
import lu.unreal.newtonfractals.engine.TileKernel;
import lu.unreal.newtonfractals.engine.TileRegion;

import java.util.List;

/**
 * Iterates {@code z - A * p(z) / p'(z)} for every sample, working directly from the roots of p.
 *
 * <p>There are three nearly identical loops, for A = 1, real A and complex A, so that a simple A costs nothing. They are
 * written out because sharing the evaluation of p and p' would need an object to return both. <b>Apply every change to
 * all three.</b>
 */
public final class NewtonKernel implements TileKernel {

    /** Index of the root reached, {@link #NOT_CONVERGED} or {@link #UNDEFINED}. Equal roots share the lowest index. */
    public static final Channel ROOT = new Channel("root", ChannelType.BYTE);
    /** Steps applied, as an unsigned value. */
    public static final Channel ITERATIONS = new Channel("iterations", ChannelType.SHORT);
    /** Final z, or the last finite one if undefined. */
    public static final Channel Z_RE = new Channel("zRe", ChannelType.FLOAT);
    public static final Channel Z_IM = new Channel("zIm", ChannelType.FLOAT);
    /** Largest {@code |z|} after the start point; 0 if no step was applied. */
    public static final Channel MAX_ABS = new Channel("maxAbs", ChannelType.FLOAT);

    public static final byte NOT_CONVERGED = -1;
    public static final byte UNDEFINED = -2;

    private static final List<Channel> CHANNELS = List.of(ROOT, ITERATIONS, Z_RE, Z_IM, MAX_ABS);

    /** Internal results of an evaluation; never stored. */
    private static final int CONVERGED = 0;
    private static final int CONTINUE = 1;

    /** Outside this range, squares and products of p and p' may overflow or lose all precision. */
    private static final double SMALLEST_SAFE_SQUARE = 1e-280;
    private static final double LARGEST_SAFE_SQUARE = 1e280;

    enum Loop {
        UNIT_A, REAL_A, COMPLEX_A;

        static Loop forA(double re, double im) {
            if (im != 0) {
                return COMPLEX_A;
            }
            return re == 1 ? UNIT_A : REAL_A;
        }
    }

    private final Loop loop;
    private final double[] rootsRe;
    private final double[] rootsIm;
    private final double aRe;
    private final double aIm;
    private final int limit;
    private final double epsilon;
    private final double epsilonSquared;

    public NewtonKernel(NewtonParameters parameters) {
        this(parameters, Loop.forA(parameters.aRe(), parameters.aIm()));
    }

    NewtonKernel(NewtonParameters parameters, Loop loop) {
        this.loop = loop;
        rootsRe = parameters.roots().stream().mapToDouble(Root::re).toArray();
        rootsIm = parameters.roots().stream().mapToDouble(Root::im).toArray();
        aRe = parameters.aRe();
        aIm = parameters.aIm();
        limit = parameters.iterationLimit();
        epsilon = parameters.epsilon();
        epsilonSquared = epsilon * epsilon;
    }

    Loop loop() {
        return loop;
    }

    @Override
    public List<Channel> channels() {
        return CHANNELS;
    }

    @Override
    public boolean compute(TileRegion region, TileData out, Cancellation cancel) {
        if (out.width() != region.width() || out.height() != region.height()) {
            throw new IllegalArgumentException("Data is " + out.width() + "x" + out.height() + ", but the region is "
                    + region.width() + "x" + region.height());
        }
        Output output = new Output(out);
        for (int row = 0; row < region.height(); row++) {
            if (cancel.isCancelled()) {
                return false;
            }
            int index = row * region.width();
            double im = region.grid().im(region.y() + row);
            if (rootsRe.length == 0) {
                rowWithoutRoots(region, im, index, output);
                continue;
            }
            switch (loop) {
                case UNIT_A -> rowUnitA(region, im, index, output);
                case REAL_A -> rowRealA(region, im, index, output);
                case COMPLEX_A -> rowComplexA(region, im, index, output);
            }
        }
        return true;
    }

    private void rowUnitA(TileRegion region, double startIm, int index, Output out) {
        final double[] rootsRe = this.rootsRe;
        final double[] rootsIm = this.rootsIm;
        final SampleGrid grid = region.grid();
        for (int column = 0; column < region.width(); column++) {
            double zRe = grid.re(region.x() + column);
            double zIm = startIm;
            double maxSquare = 0;
            int n = 0;
            int result;
            while (true) {
                double pRe = zRe - rootsRe[0];
                double pIm = zIm - rootsIm[0];
                double dRe = 1;
                double dIm = 0;
                for (int k = 1; k < rootsRe.length; k++) {
                    double uRe = zRe - rootsRe[k];
                    double uIm = zIm - rootsIm[k];
                    double nextDRe = dRe * uRe - dIm * uIm + pRe;
                    dIm = dRe * uIm + dIm * uRe + pIm;
                    dRe = nextDRe;
                    double nextPRe = pRe * uRe - pIm * uIm;
                    pIm = pRe * uIm + pIm * uRe;
                    pRe = nextPRe;
                }
                double pSquare = pRe * pRe + pIm * pIm;
                double dSquare = dRe * dRe + dIm * dIm;
                double qRe;
                double qIm;
                if (dSquare > SMALLEST_SAFE_SQUARE && dSquare < LARGEST_SAFE_SQUARE && pSquare < LARGEST_SAFE_SQUARE) {
                    if (pSquare <= epsilonSquared * dSquare) {
                        result = CONVERGED;
                        break;
                    }
                    double inverse = 1 / dSquare;
                    qRe = (pRe * dRe + pIm * dIm) * inverse;
                    qIm = (pIm * dRe - pRe * dIm) * inverse;
                } else {
                    result = evaluateSafely(zRe, zIm, out);
                    if (result != CONTINUE) {
                        break;
                    }
                    qRe = out.qRe;
                    qIm = out.qIm;
                }
                if (n == limit) {
                    result = NOT_CONVERGED;
                    break;
                }
                double nextRe = zRe - qRe;
                double nextIm = zIm - qIm;
                double square = nextRe * nextRe + nextIm * nextIm;
                if (!(square <= Double.MAX_VALUE) && !(Double.isFinite(nextRe) && Double.isFinite(nextIm))) {
                    result = UNDEFINED;
                    break;
                }
                zRe = nextRe;
                zIm = nextIm;
                n++;
                if (square > maxSquare) {
                    maxSquare = square;
                }
            }
            store(out, index + column, result, n, zRe, zIm, maxSquare);
        }
    }

    private void rowRealA(TileRegion region, double startIm, int index, Output out) {
        final double[] rootsRe = this.rootsRe;
        final double[] rootsIm = this.rootsIm;
        final double aRe = this.aRe;
        final SampleGrid grid = region.grid();
        for (int column = 0; column < region.width(); column++) {
            double zRe = grid.re(region.x() + column);
            double zIm = startIm;
            double maxSquare = 0;
            int n = 0;
            int result;
            while (true) {
                double pRe = zRe - rootsRe[0];
                double pIm = zIm - rootsIm[0];
                double dRe = 1;
                double dIm = 0;
                for (int k = 1; k < rootsRe.length; k++) {
                    double uRe = zRe - rootsRe[k];
                    double uIm = zIm - rootsIm[k];
                    double nextDRe = dRe * uRe - dIm * uIm + pRe;
                    dIm = dRe * uIm + dIm * uRe + pIm;
                    dRe = nextDRe;
                    double nextPRe = pRe * uRe - pIm * uIm;
                    pIm = pRe * uIm + pIm * uRe;
                    pRe = nextPRe;
                }
                double pSquare = pRe * pRe + pIm * pIm;
                double dSquare = dRe * dRe + dIm * dIm;
                double qRe;
                double qIm;
                if (dSquare > SMALLEST_SAFE_SQUARE && dSquare < LARGEST_SAFE_SQUARE && pSquare < LARGEST_SAFE_SQUARE) {
                    if (pSquare <= epsilonSquared * dSquare) {
                        result = CONVERGED;
                        break;
                    }
                    double inverse = 1 / dSquare;
                    qRe = (pRe * dRe + pIm * dIm) * inverse;
                    qIm = (pIm * dRe - pRe * dIm) * inverse;
                } else {
                    result = evaluateSafely(zRe, zIm, out);
                    if (result != CONTINUE) {
                        break;
                    }
                    qRe = out.qRe;
                    qIm = out.qIm;
                }
                if (n == limit) {
                    result = NOT_CONVERGED;
                    break;
                }
                double nextRe = zRe - aRe * qRe;
                double nextIm = zIm - aRe * qIm;
                double square = nextRe * nextRe + nextIm * nextIm;
                if (!(square <= Double.MAX_VALUE) && !(Double.isFinite(nextRe) && Double.isFinite(nextIm))) {
                    result = UNDEFINED;
                    break;
                }
                zRe = nextRe;
                zIm = nextIm;
                n++;
                if (square > maxSquare) {
                    maxSquare = square;
                }
            }
            store(out, index + column, result, n, zRe, zIm, maxSquare);
        }
    }

    private void rowComplexA(TileRegion region, double startIm, int index, Output out) {
        final double[] rootsRe = this.rootsRe;
        final double[] rootsIm = this.rootsIm;
        final double aRe = this.aRe;
        final double aIm = this.aIm;
        final SampleGrid grid = region.grid();
        for (int column = 0; column < region.width(); column++) {
            double zRe = grid.re(region.x() + column);
            double zIm = startIm;
            double maxSquare = 0;
            int n = 0;
            int result;
            while (true) {
                double pRe = zRe - rootsRe[0];
                double pIm = zIm - rootsIm[0];
                double dRe = 1;
                double dIm = 0;
                for (int k = 1; k < rootsRe.length; k++) {
                    double uRe = zRe - rootsRe[k];
                    double uIm = zIm - rootsIm[k];
                    double nextDRe = dRe * uRe - dIm * uIm + pRe;
                    dIm = dRe * uIm + dIm * uRe + pIm;
                    dRe = nextDRe;
                    double nextPRe = pRe * uRe - pIm * uIm;
                    pIm = pRe * uIm + pIm * uRe;
                    pRe = nextPRe;
                }
                double pSquare = pRe * pRe + pIm * pIm;
                double dSquare = dRe * dRe + dIm * dIm;
                double qRe;
                double qIm;
                if (dSquare > SMALLEST_SAFE_SQUARE && dSquare < LARGEST_SAFE_SQUARE && pSquare < LARGEST_SAFE_SQUARE) {
                    if (pSquare <= epsilonSquared * dSquare) {
                        result = CONVERGED;
                        break;
                    }
                    double inverse = 1 / dSquare;
                    qRe = (pRe * dRe + pIm * dIm) * inverse;
                    qIm = (pIm * dRe - pRe * dIm) * inverse;
                } else {
                    result = evaluateSafely(zRe, zIm, out);
                    if (result != CONTINUE) {
                        break;
                    }
                    qRe = out.qRe;
                    qIm = out.qIm;
                }
                if (n == limit) {
                    result = NOT_CONVERGED;
                    break;
                }
                double nextRe = zRe - (aRe * qRe - aIm * qIm);
                double nextIm = zIm - (aRe * qIm + aIm * qRe);
                double square = nextRe * nextRe + nextIm * nextIm;
                if (!(square <= Double.MAX_VALUE) && !(Double.isFinite(nextRe) && Double.isFinite(nextIm))) {
                    result = UNDEFINED;
                    break;
                }
                zRe = nextRe;
                zIm = nextIm;
                n++;
                if (square > maxSquare) {
                    maxSquare = square;
                }
            }
            store(out, index + column, result, n, zRe, zIm, maxSquare);
        }
    }

    private void rowWithoutRoots(TileRegion region, double startIm, int index, Output out) {
        for (int column = 0; column < region.width(); column++) {
            store(out, index + column, UNDEFINED, 0, region.grid().re(region.x() + column), startIm, 0);
        }
    }

    /**
     * Calculates p / p' as {@code 1 / sum(1 / (z - r))}, which neither overflows nor underflows where p and p' do. Slower,
     * and only needed for extreme values and where p' is 0.
     *
     * @return CONTINUE with the quotient in {@code out}, CONVERGED or UNDEFINED
     */
    private int evaluateSafely(double zRe, double zIm, Output out) {
        double sumRe = 0;
        double sumIm = 0;
        for (int k = 0; k < rootsRe.length; k++) {
            double uRe = zRe - rootsRe[k];
            double uIm = zIm - rootsIm[k];
            if (uRe == 0 && uIm == 0) {
                return CONVERGED;
            }
            reciprocal(uRe, uIm, out);
            sumRe += out.qRe;
            sumIm += out.qIm;
        }
        if (sumRe == 0 && sumIm == 0) {
            return UNDEFINED;
        }
        if (!Double.isFinite(sumRe) || !Double.isFinite(sumIm)) {
            return CONVERGED; // the distance to a root is too small for its reciprocal
        }
        reciprocal(sumRe, sumIm, out);
        return Math.hypot(out.qRe, out.qIm) <= epsilon ? CONVERGED : CONTINUE;
    }

    /** Stores {@code 1 / (re + im * i)} in {@code out}, scaled by the larger part so that no square can overflow. */
    private static void reciprocal(double re, double im, Output out) {
        if (Math.abs(re) >= Math.abs(im)) {
            double ratio = im / re;
            double denominator = re + im * ratio;
            out.qRe = 1 / denominator;
            out.qIm = -ratio / denominator;
        } else {
            double ratio = re / im;
            double denominator = re * ratio + im;
            out.qRe = ratio / denominator;
            out.qIm = -1 / denominator;
        }
    }

    private void store(Output out, int index, int result, int n, double zRe, double zIm, double maxSquare) {
        out.root[index] = result == CONVERGED ? nearestRoot(zRe, zIm) : (byte) result;
        out.iterations[index] = (short) n;
        out.zRe[index] = toFloat(zRe);
        out.zIm[index] = toFloat(zIm);
        out.maxAbs[index] = toFloat(Math.sqrt(maxSquare));
    }

    private byte nearestRoot(double zRe, double zIm) {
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

    /** Converts to float, limiting the size instead of overflowing to infinity. */
    private static float toFloat(double value) {
        return (float) Math.clamp(value, -Float.MAX_VALUE, Float.MAX_VALUE);
    }

    /** The arrays of one tile, and room for the quotient of {@link #evaluateSafely}. Belongs to a single call. */
    private static final class Output {

        final byte[] root;
        final short[] iterations;
        final float[] zRe;
        final float[] zIm;
        final float[] maxAbs;
        double qRe;
        double qIm;

        Output(TileData data) {
            root = data.bytes(ROOT);
            iterations = data.shorts(ITERATIONS);
            zRe = data.floats(Z_RE);
            zIm = data.floats(Z_IM);
            maxAbs = data.floats(MAX_ABS);
        }
    }
}
