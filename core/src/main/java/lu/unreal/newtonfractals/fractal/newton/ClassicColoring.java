package lu.unreal.newtonfractals.fractal.newton;

import lu.unreal.newtonfractals.coloring.SettingValues;
import lu.unreal.newtonfractals.engine.TileColoring;
import lu.unreal.newtonfractals.engine.TileData;

/**
 * The formulas of the old project: the hue is the angle of the final z, the saturation a wave over the iterations, and the
 * brightness a wave over the largest distance from 0. Tables replace all slow functions; the result differs from the exact
 * formulas by at most 1 of 255 per color channel.
 */
final class ClassicColoring implements TileColoring {

    private static final int HUES = 6 * 1024;
    /** How much each hue lacks of red, green and blue, from 0 to 1. Goes around twice, so that a hue can be shifted. */
    private static final float[] MISSING_RED = createMissing(5);
    private static final float[] MISSING_GREEN = createMissing(3);
    private static final float[] MISSING_BLUE = createMissing(1);

    private static final int ANGLES = 4096;
    /** The angle whose tangent is i / ANGLES, as a part of the full circle. */
    private static final float[] ANGLE = new float[ANGLES + 1];

    static {
        for (int i = 0; i <= ANGLES; i++) {
            ANGLE[i] = (float) (Math.atan(i / (double) ANGLES) / (2 * Math.PI));
        }
    }

    /**
     * A root on the positive real axis is reached with an angle just above 0 or just below a full circle, at random. Both
     * count as 0, as in the old project.
     */
    private static final float ALMOST_FULL_CIRCLE = (float) (1 - 0.001 / (2 * Math.PI));

    /** Around a root at 0 the angle is random too. So close to 0 it counts as 0. */
    private static final float ALMOST_ZERO = 1e-4f;

    private final int hueShift;
    /** By the number of iterations; the last one is for all higher numbers. */
    private final float[] saturations;
    private final double waveFrequency;
    /** From 0 to 255, by {@link OrbitWave#index}. */
    private final float[] brightnesses;
    private final int unconverged;
    private final int undefined;

    /**
     * @param hueShift         in degrees, 0 to 360
     * @param saturationPeriod iterations until the color has become gray
     * @param maxIterations    from here on, the saturation no longer changes; at most 65535
     * @param waveSpeed        see {@link OrbitWave}
     * @param brightness       multiplies the brightness, up to the brightest possible color
     * @param values           for the settings in {@link NewtonColors}
     */
    ClassicColoring(double hueShift, double saturationPeriod, int maxIterations, double waveSpeed, double brightness,
                    SettingValues values) {
        this.hueShift = (int) Math.round(hueShift / 360 * HUES) % HUES;
        saturations = new float[maxIterations + 1];
        for (int n = 0; n <= maxIterations; n++) {
            saturations[n] = (float) ((Math.cos(n / saturationPeriod * Math.PI) + 1) / 2);
        }
        waveFrequency = OrbitWave.frequency(waveSpeed);
        brightnesses = OrbitWave.table(wave -> 255 * Math.min(1, brightness * wave));
        unconverged = NewtonColors.unconverged(values);
        undefined = NewtonColors.undefined(values);
    }

    @Override
    public void color(TileData data, int[] argb) {
        final byte[] roots = data.bytes(NewtonKernel.ROOT);
        final short[] iterations = data.shorts(NewtonKernel.ITERATIONS);
        final float[] zRe = data.floats(NewtonKernel.Z_RE);
        final float[] zIm = data.floats(NewtonKernel.Z_IM);
        final float[] maxAbs = data.floats(NewtonKernel.MAX_ABS);
        final float[] saturations = this.saturations;
        final float[] brightnesses = this.brightnesses;
        final int maxIterations = saturations.length - 1;
        for (int i = 0; i < roots.length; i++) {
            int root = roots[i];
            if (root < 0) {
                argb[i] = root == NewtonKernel.UNDEFINED ? undefined : unconverged;
                continue;
            }
            int hue = (int) (angle(zRe[i], zIm[i]) * HUES + 0.5f) + hueShift;
            float saturation = saturations[Math.min(iterations[i] & 0xFFFF, maxIterations)];
            float brightness = brightnesses[OrbitWave.index(maxAbs[i], waveFrequency)];
            argb[i] = NewtonColors.OPAQUE
                    | (int) (brightness * (1 - saturation * MISSING_RED[hue]) + 0.5f) << 16
                    | (int) (brightness * (1 - saturation * MISSING_GREEN[hue]) + 0.5f) << 8
                    | (int) (brightness * (1 - saturation * MISSING_BLUE[hue]) + 0.5f);
        }
    }

    /** The angle of a complex number as a part of the full circle, from 0 to below 1. */
    static float angle(float re, float im) {
        float x = Math.abs(re);
        float y = Math.abs(im);
        boolean steep = y > x; // Math.min and max would be slower, because they care about -0 and NaN
        float larger = steep ? y : x;
        float smaller = steep ? x : y;
        if (!(larger >= ALMOST_ZERO)) {
            return 0;
        }
        float angle = ANGLE[(int) (smaller / larger * ANGLES + 0.5f)];
        if (steep) {
            angle = 0.25f - angle;
        }
        if (re < 0) {
            angle = 0.5f - angle;
        }
        if (im < 0) {
            angle = 1 - angle;
        }
        return angle > ALMOST_FULL_CIRCLE ? 0 : angle;
    }

    private static float[] createMissing(int offset) {
        float[] missing = new float[2 * HUES + 1];
        for (int i = 0; i < missing.length; i++) {
            double k = (offset + i * 6.0 / HUES) % 6;
            missing[i] = (float) Math.clamp(Math.min(k, 4 - k), 0, 1);
        }
        return missing;
    }
}
