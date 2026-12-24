package lu.unreal.newtonfractals.fractal.mandelbrot;

import lu.unreal.newtonfractals.engine.Cancellation;
import lu.unreal.newtonfractals.engine.Channel;
import lu.unreal.newtonfractals.engine.SampleGrid;
import lu.unreal.newtonfractals.engine.TileData;
import lu.unreal.newtonfractals.engine.TileKernel;
import lu.unreal.newtonfractals.engine.TileRegion;
import lu.unreal.newtonfractals.fractal.escape.EscapeTime;

import java.util.List;

/**
 * Iterates {@code z * z + c} from 0 for every sample c.
 *
 * <p>Points that never escape would take the whole iteration limit and make black areas the slowest part of a picture. Two
 * shortcuts find most of them early, without changing any result:
 * <ul>
 * <li>The two largest parts of the set have a simple formula. Close to their edge, where rounding could make a difference, a
 * point outside needs far more steps to escape than any iteration limit.
 * <li>If z has exactly the same value for a second time, everything repeats forever. Only exact equality counts, because an
 * orbit can come very close to an older value and still escape. Most orbits inside end in such a cycle, because there are
 * only so many numbers near the points that attract them.
 * </ul>
 * See docs/benchmarks/mandelbrot.md for what they bring.
 */
public final class MandelbrotKernel implements TileKernel {

    private static final double RADIUS_SQUARED = EscapeTime.RADIUS * EscapeTime.RADIUS;
    /** When a value is remembered for the first time. Then again after twice as many steps, so that any cycle fits in between. */
    private static final int FIRST_CHECKPOINT = 8;

    private final int limit;

    public MandelbrotKernel(int iterationLimit) {
        limit = iterationLimit;
    }

    @Override
    public List<Channel> channels() {
        return EscapeTime.CHANNELS;
    }

    @Override
    public boolean compute(TileRegion region, TileData out, Cancellation cancel) {
        if (out.width() != region.width() || out.height() != region.height()) {
            throw new IllegalArgumentException("Data is " + out.width() + "x" + out.height() + ", but the region is "
                    + region.width() + "x" + region.height());
        }
        short[] iterations = out.shorts(EscapeTime.ITERATIONS);
        float[] zRe = out.floats(EscapeTime.Z_RE);
        float[] zIm = out.floats(EscapeTime.Z_IM);
        for (int row = 0; row < region.height(); row++) {
            if (cancel.isCancelled()) {
                return false;
            }
            row(region, region.grid().im(region.y() + row), row * region.width(), iterations, zRe, zIm);
        }
        return true;
    }

    private void row(TileRegion region, double cIm, int index, short[] iterations, float[] zRes, float[] zIms) {
        final int limit = this.limit;
        final SampleGrid grid = region.grid();
        for (int column = 0; column < region.width(); column++) {
            double cRe = grid.re(region.x() + column);
            int n = EscapeTime.NEVER;
            double zRe = 0;
            double zIm = 0;
            if (!isInLargestParts(cRe, cIm)) {
                double reSquared = 0;
                double imSquared = 0;
                double oldRe = 0;
                double oldIm = 0;
                int checkpoint = Math.min(FIRST_CHECKPOINT, limit);
                while (true) {
                    zIm = 2 * zRe * zIm + cIm;
                    zRe = reSquared - imSquared + cRe;
                    n++;
                    reSquared = zRe * zRe;
                    imSquared = zIm * zIm;
                    if (reSquared + imSquared > RADIUS_SQUARED) {
                        break;
                    }
                    if (zRe == oldRe && zIm == oldIm || n == checkpoint) {
                        if (n != checkpoint || n == limit) {
                            n = EscapeTime.NEVER;
                            zRe = 0;
                            zIm = 0;
                            break;
                        }
                        oldRe = zRe;
                        oldIm = zIm;
                        checkpoint = Math.min(2 * checkpoint, limit);
                    }
                }
            }
            iterations[index + column] = (short) n;
            zRes[index + column] = toFloat(zRe);
            zIms[index + column] = toFloat(zIm);
        }
    }

    /** Whether c is in the heart shape, where z settles at one value, or in the disc left of it, where it alternates. */
    private static boolean isInLargestParts(double re, double im) {
        double imSquared = im * im;
        double fromFocus = re - 0.25;
        double q = fromFocus * fromFocus + imSquared;
        // A difference, because squares of extreme values are infinite, and those would count as equal.
        return 0.25 * imSquared - q * (q + fromFocus) >= 0 || (re + 1) * (re + 1) + imSquared <= 0.0625;
    }

    /** Converts to float, limiting the size instead of overflowing to infinity. */
    private static float toFloat(double value) {
        return (float) Math.clamp(value, -Float.MAX_VALUE, Float.MAX_VALUE);
    }
}
