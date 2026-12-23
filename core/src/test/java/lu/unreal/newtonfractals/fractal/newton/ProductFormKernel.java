package lu.unreal.newtonfractals.fractal.newton;

import lu.unreal.newtonfractals.engine.SampleGrid;
import lu.unreal.newtonfractals.engine.TileData;
import lu.unreal.newtonfractals.engine.TileRegion;

/** Builds p and p' together by multiplying the factors z - r one by one. For comparison only. */
public final class ProductFormKernel extends CandidateKernel {

    public ProductFormKernel(NewtonParameters parameters) {
        super(parameters);
    }

    @Override
    void row(TileRegion region, double startIm, int index, TileData out) {
        final SampleGrid grid = region.grid();
        final double[] rootsRe = this.rootsRe;
        final double[] rootsIm = this.rootsIm;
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
