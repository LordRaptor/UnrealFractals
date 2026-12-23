package lu.unreal.newtonfractals.fractal.newton;

import lu.unreal.newtonfractals.engine.SampleGrid;
import lu.unreal.newtonfractals.engine.TileData;
import lu.unreal.newtonfractals.engine.TileRegion;

/** The product form of {@link ProductFormKernel}, written out for exactly three roots. For comparison only. */
public final class UnrolledCubicKernel extends CandidateKernel {

    public UnrolledCubicKernel(NewtonParameters parameters) {
        super(parameters);
        if (parameters.roots().size() != 3) {
            throw new IllegalArgumentException("Exactly 3 roots required: " + parameters.roots().size());
        }
    }

    @Override
    void row(TileRegion region, double startIm, int index, TileData out) {
        final SampleGrid grid = region.grid();
        final double r0Re = rootsRe[0], r0Im = rootsIm[0];
        final double r1Re = rootsRe[1], r1Im = rootsIm[1];
        final double r2Re = rootsRe[2], r2Im = rootsIm[2];
        for (int column = 0; column < region.width(); column++) {
            double zRe = grid.re(region.x() + column);
            double zIm = startIm;
            double maxSquare = 0;
            int n = 0;
            int result;
            while (true) {
                double uRe = zRe - r0Re;
                double uIm = zIm - r0Im;
                double vRe = zRe - r1Re;
                double vIm = zIm - r1Im;
                double wRe = zRe - r2Re;
                double wIm = zIm - r2Im;
                double uvRe = uRe * vRe - uIm * vIm;
                double uvIm = uRe * vIm + uIm * vRe;
                double sumRe = uRe + vRe;
                double sumIm = uIm + vIm;
                double pRe = uvRe * wRe - uvIm * wIm;
                double pIm = uvRe * wIm + uvIm * wRe;
                double dRe = sumRe * wRe - sumIm * wIm + uvRe;
                double dIm = sumRe * wIm + sumIm * wRe + uvIm;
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
