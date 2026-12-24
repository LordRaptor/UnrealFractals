package lu.unreal.newtonfractals.fractal.newton;

import lu.unreal.newtonfractals.coloring.ChoiceSetting;
import lu.unreal.newtonfractals.coloring.SettingValues;
import lu.unreal.newtonfractals.engine.TileColoring;
import lu.unreal.newtonfractals.engine.TileData;

import java.util.List;

/**
 * The formulas of the old project: the hue is the angle of the final z, the saturation a wave over the iterations, and the
 * brightness a wave over the largest distance from 0. Tables replace all slow functions; the result differs from the exact
 * formulas by at most 1 of 255 per color channel.
 */
final class ClassicColoring implements TileColoring {

    static final ChoiceSetting.Option FROM_ANGLE = new ChoiceSetting.Option("angle", "Angle");
    static final ChoiceSetting.Option FROM_ROOTS = new ChoiceSetting.Option("roots", "Roots");
    static final ChoiceSetting COLORS_FROM = new ChoiceSetting("colorsFrom", "Colors from",
            "What gives a root its color: its angle as seen from 0, or the list of roots. Iterations and distance then make that "
                    + "color paler and darker.", List.of(FROM_ANGLE, FROM_ROOTS), FROM_ANGLE);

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

    /** Null if the colors come from the angle. */
    private final RootColors rootColors;
    private final int hueShift;
    /** By the number of iterations; the last one is for all higher numbers. */
    private final float[] saturations;
    private final double waveFrequency;
    /** From 0 to 255, by {@link OrbitWave#index}. */
    private final float[] brightnesses;
    private final int unconverged;
    private final int undefined;

    /**
     * @param hueShift         in degrees, 0 to 360; not used with the colors of the roots
     * @param saturationPeriod iterations until the color has become gray
     * @param maxIterations    from here on, the saturation no longer changes; at most 65535
     * @param waveSpeed        see {@link OrbitWave}
     * @param brightness       multiplies the brightness, up to the brightest possible color
     * @param values           for the settings in {@link NewtonColors} and {@link #COLORS_FROM}
     */
    ClassicColoring(double hueShift, double saturationPeriod, int maxIterations, double waveSpeed, double brightness,
                    SettingValues values) {
        rootColors = values.get(COLORS_FROM).equals(FROM_ROOTS) ? new RootColors(values) : null;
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

    /**
     * The colors of the roots for the formula {@code brightness * (1 - saturation * missing)}, which gives the color itself
     * if both are 1. In other words, the hue is that of the color, and its saturation and value are multiplied by those of the
     * formula.
     */
    private static final class RootColors {

        /** The largest part of each color, from 0 to 1. */
        final float[] value = new float[NewtonParameters.MAX_ROOTS];
        /** How much each color lacks of red, green and blue, compared with its largest part. */
        final float[] missingRed = new float[NewtonParameters.MAX_ROOTS];
        final float[] missingGreen = new float[NewtonParameters.MAX_ROOTS];
        final float[] missingBlue = new float[NewtonParameters.MAX_ROOTS];

        RootColors(SettingValues values) {
            for (int root = 0; root < NewtonParameters.MAX_ROOTS; root++) {
                int rgb = NewtonColors.root(values, root);
                int red = rgb >> 16 & 0xFF;
                int green = rgb >> 8 & 0xFF;
                int blue = rgb & 0xFF;
                float max = Math.max(red, Math.max(green, blue));
                if (max > 0) { // black stays black
                    value[root] = max / 255;
                    missingRed[root] = (max - red) / max;
                    missingGreen[root] = (max - green) / max;
                    missingBlue[root] = (max - blue) / max;
                }
            }
        }
    }

    @Override
    public void color(TileData data, int[] argb) {
        if (rootColors == null) {
            colorByAngle(data, argb);
        } else {
            colorByRoot(data, argb);
        }
    }

    private void colorByAngle(TileData data, int[] argb) {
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

    private void colorByRoot(TileData data, int[] argb) {
        final byte[] roots = data.bytes(NewtonKernel.ROOT);
        final short[] iterations = data.shorts(NewtonKernel.ITERATIONS);
        final float[] maxAbs = data.floats(NewtonKernel.MAX_ABS);
        final float[] saturations = this.saturations;
        final float[] brightnesses = this.brightnesses;
        final int maxIterations = saturations.length - 1;
        final float[] value = rootColors.value;
        final float[] missingRed = rootColors.missingRed;
        final float[] missingGreen = rootColors.missingGreen;
        final float[] missingBlue = rootColors.missingBlue;
        for (int i = 0; i < roots.length; i++) {
            int root = roots[i];
            if (root < 0) {
                argb[i] = root == NewtonKernel.UNDEFINED ? undefined : unconverged;
                continue;
            }
            float saturation = saturations[Math.min(iterations[i] & 0xFFFF, maxIterations)];
            float brightness = value[root] * brightnesses[OrbitWave.index(maxAbs[i], waveFrequency)];
            argb[i] = NewtonColors.OPAQUE
                    | (int) (brightness * (1 - saturation * missingRed[root]) + 0.5f) << 16
                    | (int) (brightness * (1 - saturation * missingGreen[root]) + 0.5f) << 8
                    | (int) (brightness * (1 - saturation * missingBlue[root]) + 0.5f);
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
