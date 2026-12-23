package lu.unreal.newtonfractals.fractal.newton;

import lu.unreal.newtonfractals.engine.SampleGrid;
import lu.unreal.newtonfractals.engine.TileData;
import lu.unreal.newtonfractals.engine.TileRegion;
import lu.unreal.newtonfractals.math.Complex;
import lu.unreal.newtonfractals.math.ComplexPolynomial;

/** Evaluates p and p' from expanded coefficients with a combined Horner scheme. For comparison only. */
public final class HornerKernel extends CandidateKernel {

    /** Highest power first, without the leading 1. */
    private final double[] coefficientsRe;
    private final double[] coefficientsIm;

    public HornerKernel(NewtonParameters parameters) {
        super(parameters);
        Complex[] ascending = ComplexPolynomial.createFromRoots(parameters.roots().stream()
                .map(r -> new Complex(r.re(), r.im())).toArray(Complex[]::new)).getCoefficients();
        int degree = ascending.length - 1;
        coefficientsRe = new double[degree];
        coefficientsIm = new double[degree];
        for (int k = 0; k < degree; k++) {
            coefficientsRe[k] = ascending[degree - 1 - k].getReal();
            coefficientsIm[k] = ascending[degree - 1 - k].getImaginary();
        }
    }

    @Override
    void row(TileRegion region, double startIm, int index, TileData out) {
        final SampleGrid grid = region.grid();
        final double[] coefficientsRe = this.coefficientsRe;
        final double[] coefficientsIm = this.coefficientsIm;
        for (int column = 0; column < region.width(); column++) {
            double zRe = grid.re(region.x() + column);
            double zIm = startIm;
            double maxSquare = 0;
            int n = 0;
            int result;
            while (true) {
                double pRe = zRe + coefficientsRe[0];
                double pIm = zIm + coefficientsIm[0];
                double dRe = 1;
                double dIm = 0;
                for (int k = 1; k < coefficientsRe.length; k++) {
                    double nextDRe = dRe * zRe - dIm * zIm + pRe;
                    dIm = dRe * zIm + dIm * zRe + pIm;
                    dRe = nextDRe;
                    double nextPRe = pRe * zRe - pIm * zIm + coefficientsRe[k];
                    pIm = pRe * zIm + pIm * zRe + coefficientsIm[k];
                    pRe = nextPRe;
                }
                double pSquare = pRe * pRe + pIm * pIm;
                double dSquare = dRe * dRe + dIm * dIm;
                if (!(dSquare > SMALLEST_SAFE_SQUARE && dSquare < LARGEST_SAFE_SQUARE && pSquare < LARGEST_SAFE_SQUARE)) {
                    result = NewtonKernel.UNDEFINED;
                    break;
                }
                if (pSquare <= epsilonSquared * dSquare) {
                    result = CONVERGED;
                    break;
                }
                double inverse = 1 / dSquare;
                double qRe = (pRe * dRe + pIm * dIm) * inverse;
                double qIm = (pIm * dRe - pRe * dIm) * inverse;
                if (n == limit) {
                    result = NewtonKernel.NOT_CONVERGED;
                    break;
                }
                zRe -= qRe;
                zIm -= qIm;
                n++;
                double square = zRe * zRe + zIm * zIm;
                if (square > maxSquare) {
                    maxSquare = square;
                }
            }
            store(out, index + column, result, n, zRe, zIm, maxSquare);
        }
    }
}
