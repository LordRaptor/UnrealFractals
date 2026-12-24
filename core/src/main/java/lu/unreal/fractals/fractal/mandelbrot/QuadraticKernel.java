package lu.unreal.fractals.fractal.mandelbrot;

import lu.unreal.fractals.engine.Cancellation;
import lu.unreal.fractals.engine.Channel;
import lu.unreal.fractals.engine.TileData;
import lu.unreal.fractals.engine.TileKernel;
import lu.unreal.fractals.engine.TileRegion;
import lu.unreal.fractals.fractal.escape.EscapeTime;

import java.util.List;

/**
 * Iterates {@code z * z + c}. The two kinds only differ in whether a pixel is c or where z starts, which is decided outside of
 * the loop.
 *
 * <p>Points that never escape would take the whole iteration limit and make black areas the slowest part of a picture. If z
 * has exactly the same value for a second time, everything repeats forever, so the loop can stop. Only exact equality counts,
 * because an orbit can come very close to an older value and still escape. Most orbits inside end in such a cycle, because
 * there are only so many numbers near the points that attract them. See docs/benchmarks/mandelbrot.md for what this brings.
 */
abstract sealed class QuadraticKernel implements TileKernel permits MandelbrotKernel, JuliaKernel {

    private static final double RADIUS_SQUARED = EscapeTime.RADIUS * EscapeTime.RADIUS;
    /** When a value is remembered for the first time. Then again after twice as many steps, so that any cycle fits in between. */
    private static final int FIRST_CHECKPOINT = 8;

    private final int limit;

    QuadraticKernel(int iterationLimit) {
        limit = iterationLimit;
    }

    @Override
    public final List<Channel> channels() {
        return EscapeTime.CHANNELS;
    }

    @Override
    public final boolean compute(TileRegion region, TileData out, Cancellation cancel) {
        if (out.width() != region.width() || out.height() != region.height()) {
            throw new IllegalArgumentException("Data is " + out.width() + "x" + out.height() + ", but the region is "
                    + region.width() + "x" + region.height());
        }
        Values values = new Values(out.shorts(EscapeTime.ITERATIONS), out.floats(EscapeTime.Z_RE),
                out.floats(EscapeTime.Z_IM));
        for (int row = 0; row < region.height(); row++) {
            if (cancel.isCancelled()) {
                return false;
            }
            row(region, region.grid().im(region.y() + row), row * region.width(), limit, values);
        }
        return true;
    }

    /** Where the results go. */
    record Values(short[] iterations, float[] zRe, float[] zIm) {
    }

    /** Calculates one row, whose first sample has this index in the values. */
    abstract void row(TileRegion region, double im, int index, int limit, Values values);

    /** Follows a single orbit from this z and stores what becomes of it. */
    static void iterate(double zRe, double zIm, double cRe, double cIm, int limit, Values values, int index) {
        double reSquared = zRe * zRe;
        double imSquared = zIm * zIm;
        double oldRe = zRe;
        double oldIm = zIm;
        int checkpoint = Math.min(FIRST_CHECKPOINT, limit);
        int n = 0;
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
                    storeInside(values, index);
                    return;
                }
                oldRe = zRe;
                oldIm = zIm;
                checkpoint = Math.min(2 * checkpoint, limit);
            }
        }
        values.iterations[index] = (short) n;
        values.zRe[index] = toFloat(zRe);
        values.zIm[index] = toFloat(zIm);
    }

    static void storeInside(Values values, int index) {
        values.iterations[index] = EscapeTime.NEVER;
        values.zRe[index] = 0;
        values.zIm[index] = 0;
    }

    /** Converts to float, limiting the size instead of overflowing to infinity. */
    private static float toFloat(double value) {
        return (float) Math.clamp(value, -Float.MAX_VALUE, Float.MAX_VALUE);
    }
}
