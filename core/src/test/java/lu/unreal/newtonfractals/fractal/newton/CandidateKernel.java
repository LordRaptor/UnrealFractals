package lu.unreal.newtonfractals.fractal.newton;

import lu.unreal.newtonfractals.engine.Cancellation;
import lu.unreal.newtonfractals.engine.Channel;
import lu.unreal.newtonfractals.engine.TileData;
import lu.unreal.newtonfractals.engine.TileKernel;
import lu.unreal.newtonfractals.engine.TileRegion;

import java.util.List;

/**
 * Shared parts of the kernels that exist only to be compared with {@link NewtonKernel}. They support A = 1 and report
 * extreme values as undefined instead of evaluating them safely.
 */
abstract class CandidateKernel implements TileKernel {

    static final int CONVERGED = 0;
    static final double SMALLEST_SAFE_SQUARE = 1e-280;
    static final double LARGEST_SAFE_SQUARE = 1e280;

    final double[] rootsRe;
    final double[] rootsIm;
    final int limit;
    final double epsilonSquared;

    CandidateKernel(NewtonParameters parameters) {
        if (parameters.aRe() != 1 || parameters.aIm() != 0 || parameters.roots().isEmpty()) {
            throw new IllegalArgumentException("Only A = 1 and at least one root are supported");
        }
        rootsRe = parameters.roots().stream().mapToDouble(Root::re).toArray();
        rootsIm = parameters.roots().stream().mapToDouble(Root::im).toArray();
        limit = parameters.iterationLimit();
        epsilonSquared = parameters.epsilon() * parameters.epsilon();
    }

    @Override
    public List<Channel> channels() {
        return List.of(NewtonKernel.ROOT, NewtonKernel.ITERATIONS, NewtonKernel.Z_RE, NewtonKernel.Z_IM,
                NewtonKernel.MAX_ABS);
    }

    @Override
    public boolean compute(TileRegion region, TileData out, Cancellation cancel) {
        for (int row = 0; row < region.height(); row++) {
            if (cancel.isCancelled()) {
                return false;
            }
            row(region, region.grid().im(region.y() + row), row * region.width(), out);
        }
        return true;
    }

    abstract void row(TileRegion region, double startIm, int index, TileData out);

    void store(TileData out, int index, int result, int n, double zRe, double zIm, double maxSquare) {
        int root = result;
        if (result == CONVERGED) {
            double smallest = Double.POSITIVE_INFINITY;
            for (int k = 0; k < rootsRe.length; k++) {
                double square = (zRe - rootsRe[k]) * (zRe - rootsRe[k]) + (zIm - rootsIm[k]) * (zIm - rootsIm[k]);
                if (square < smallest) {
                    smallest = square;
                    root = k;
                }
            }
        }
        out.bytes(NewtonKernel.ROOT)[index] = (byte) root;
        out.shorts(NewtonKernel.ITERATIONS)[index] = (short) n;
        out.floats(NewtonKernel.Z_RE)[index] = (float) zRe;
        out.floats(NewtonKernel.Z_IM)[index] = (float) zIm;
        out.floats(NewtonKernel.MAX_ABS)[index] = (float) Math.sqrt(maxSquare);
    }
}
