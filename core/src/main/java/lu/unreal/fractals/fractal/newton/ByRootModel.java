package lu.unreal.fractals.fractal.newton;

import lu.unreal.fractals.coloring.ChoiceSetting;
import lu.unreal.fractals.coloring.ColorModel;
import lu.unreal.fractals.coloring.FlagSetting;
import lu.unreal.fractals.coloring.NumberSetting;
import lu.unreal.fractals.coloring.NumberSetting.Slider;
import lu.unreal.fractals.coloring.Setting;
import lu.unreal.fractals.coloring.SettingValues;
import lu.unreal.fractals.engine.Channel;
import lu.unreal.fractals.engine.TileColoring;
import lu.unreal.fractals.engine.TileData;
import lu.unreal.fractals.fractal.FractalDefinition;

import java.util.List;
import java.util.Objects;
import java.util.stream.IntStream;
import java.util.stream.Stream;

/**
 * One color for each root, darker the more iterations it took to get there, or the further the orbit went away.
 *
 * <p>The shade of a value v is {@code x / (1 + x)} with {@code x = (v / half) ^ contrast}. It depends on ratios instead of
 * differences, so 5 and 10 iterations can be told apart as well as 50 and 100, and slow fractals do not become black.
 * Iterations that only A and multiple roots cause are left out, see {@link EvenedIterations}.
 *
 * <p>Of roots at the same position, only the color of the first one appears, because the kernel reports the lowest index for
 * all of them.
 */
public final class ByRootModel implements ColorModel {

    static final ChoiceSetting.Option BY_ITERATIONS = new ChoiceSetting.Option("iterations", "Iterations");
    static final ChoiceSetting.Option BY_DISTANCE = new ChoiceSetting.Option("distance", "Distance");
    static final ChoiceSetting.Option BY_BOTH = new ChoiceSetting.Option("both", "Both");
    static final ChoiceSetting SHADE_BY = new ChoiceSetting("shadeBy", "Shade by",
            "What makes a color darker: the number of iterations, the largest distance from 0 on the way to the root, or both",
            List.of(BY_ITERATIONS, BY_DISTANCE, BY_BOTH), BY_ITERATIONS);
    static final FlagSetting EVEN_OUT = new FlagSetting("evenOut", "Even out A",
            "Does not count the iterations that A and multiple roots only add at the end, so that they change the shape and "
                    + "hardly the brightness. Not used when shading by distance.", true);
    static final NumberSetting STRENGTH = new NumberSetting("strength", "Shading",
            "How dark the darkest shade is: 0 for plain colors, 1 for black", 0, 1, 0.01, 0.85, Slider.LINEAR);
    static final NumberSetting CONTRAST = new NumberSetting("contrast", "Contrast",
            "How quickly the shade changes around its middle", 0.2, 5, 0.05, 1.4, Slider.LOGARITHMIC);
    static final NumberSetting HALF_ITERATIONS = new NumberSetting("halfIterations", "Middle iterations",
            "The number of iterations with the middle shade. More makes the picture brighter. "
                    + "Not used when shading by distance.", 1, 1000, 1, 30.0,
            Slider.LOGARITHMIC);
    static final NumberSetting HALF_DISTANCE = new NumberSetting("halfDistance", "Middle distance",
            "The distance with the middle shade. More makes the picture brighter. "
                    + "Not used when shading by iterations.", 0.1, 1000, 0.1, 10.0,
            Slider.LOGARITHMIC);

    /** The hues follow the golden angle, which keeps any number of them well apart. */
    private static final double FIRST_HUE = 0.57;
    private static final double HUE_STEP = 0.381966;
    private static final double[] SATURATIONS = {0.68, 0.9, 0.42};

    public static final ByRootModel INSTANCE = new ByRootModel(true, STRENGTH, HALF_ITERATIONS);

    /**
     * For Nova fractals and their map. Has no {@link #EVEN_OUT}, because there the speed does not depend on A alone. It is brighter,
     * because z settles more slowly as soon as c is not 0. The darkest shade stays far from black, which is the color of what never
     * settles, so that the two differ in brightness and not only in hue.
     */
    public static final ByRootModel FOR_NOVA = new ByRootModel(false, withDefault(STRENGTH, 0.6),
            withDefault(HALF_ITERATIONS, 50));

    private final boolean canEvenOut;
    private final NumberSetting strength;
    private final NumberSetting halfIterations;

    private ByRootModel(boolean canEvenOut, NumberSetting strength, NumberSetting halfIterations) {
        this.canEvenOut = canEvenOut;
        this.strength = strength;
        this.halfIterations = halfIterations;
    }

    private static NumberSetting withDefault(NumberSetting setting, double value) {
        return new NumberSetting(setting.id(), setting.label(), setting.description(), setting.min(), setting.max(),
                setting.step(), value, setting.slider());
    }

    @Override
    public String id() {
        return "by-root";
    }

    @Override
    public String displayName() {
        return "By root";
    }

    @Override
    public List<Channel> channels() {
        return List.of(NewtonKernel.ROOT, NewtonKernel.ITERATIONS, NewtonKernel.MAX_ABS);
    }

    @Override
    public List<Setting<?>> settings() {
        return Stream.<Setting<?>>of(NewtonColors.ROOT_COLORS, SHADE_BY, canEvenOut ? EVEN_OUT : null, strength, CONTRAST,
                halfIterations, HALF_DISTANCE, NewtonColors.UNCONVERGED, NewtonColors.UNDEFINED).filter(Objects::nonNull).toList();
    }

    @Override
    public TileColoring createColoring(SettingValues values, FractalDefinition<?> definition) {
        return new ByRoot(values, values.get(strength), values.get(halfIterations),
                canEvenOut && values.get(EVEN_OUT) ? evened(definition) : null);
    }

    private static EvenedIterations evened(FractalDefinition<?> definition) {
        return definition.parameters() instanceof NewtonMapFormula map ? new EvenedIterations(map)
                : new EvenedIterations((NewtonFormula) definition.parameters());
    }

    /** One of {@link NewtonParameters#MAX_ROOTS} distinct colors for new roots, and for all roots without a color. */
    public static int defaultColor(int index) {
        double hue = (FIRST_HUE + index * HUE_STEP) % 1;
        double saturation = SATURATIONS[index / 8 % SATURATIONS.length];
        return channel(5, hue, saturation) << 16 | channel(3, hue, saturation) << 8 | channel(1, hue, saturation);
    }

    /** One channel of the brightest color with this hue and saturation: 5 for red, 3 for green, 1 for blue. */
    private static int channel(int offset, double hue, double saturation) {
        double k = (offset + hue * 6) % 6;
        return (int) Math.round(255 * (1 - saturation * Math.clamp(Math.min(k, 4 - k), 0, 1)));
    }

    private static final class ByRoot implements TileColoring {

        /** Brightness is one of this many levels. */
        private static final int LEVELS = 256;

        /** Up to here, every number of iterations has its own entry in the table. */
        private static final int EXACT_ITERATIONS = 4096;

        /** Above that, this many share one, which are steps of less than 0.4%. */
        private static final int ITERATIONS_PER_ENTRY = 16;
        private static final int ITERATION_ENTRIES = EXACT_ITERATIONS
                + (0x10000 - EXACT_ITERATIONS) / ITERATIONS_PER_ENTRY;

        /**
         * Distances are looked up by the leading bits of the {@code float}: the exponent and 8 more, which are steps of less
         * than 0.4%. The table covers 2^-10 to 2^30; what is outside has the first or last shade.
         */
        private static final int DISTANCE_SHIFT = 15;
        private static final int FIRST_DISTANCE = Float.floatToRawIntBits(0x1p-10f) >> DISTANCE_SHIFT;
        private static final int DISTANCES = (Float.floatToRawIntBits(0x1p30f) >> DISTANCE_SHIFT) - FIRST_DISTANCE;

        /** The colors at root * LEVELS + level; the last level is the full color. */
        private final int[] shades = new int[NewtonParameters.MAX_ROOTS * LEVELS];
        /**
         * From 0 for the darkest to 1; null if not used. There is one table of ITERATION_ENTRIES for each multiplicity of a
         * root, or for all together.
         */
        private final float[] lightByIterations;
        /** Where the table of each root begins. */
        private final int[] iterationTables = new int[NewtonParameters.MAX_ROOTS];
        private final float[] lightByDistance;
        private final int unconverged;
        private final int undefined;

        /** @param evened null to use the plain number of iterations */
        ByRoot(SettingValues values, double strength, double halfIterations, EvenedIterations evened) {
            unconverged = NewtonColors.unconverged(values);
            undefined = NewtonColors.undefined(values);
            for (int root = 0; root < NewtonParameters.MAX_ROOTS; root++) {
                int rgb = NewtonColors.root(values, root);
                for (int level = 0; level < LEVELS; level++) {
                    double brightness = 1 - strength * (1 - level / (LEVELS - 1.0));
                    shades[root * LEVELS + level] = NewtonColors.OPAQUE | scale(rgb >> 16, brightness) << 16
                            | scale(rgb >> 8, brightness) << 8 | scale(rgb, brightness);
                }
            }
            ChoiceSetting.Option shadeBy = values.get(SHADE_BY);
            double contrast = values.get(CONTRAST);
            if (shadeBy.equals(BY_DISTANCE)) {
                lightByIterations = null;
            } else {
                lightByIterations = createLightByIterations(halfIterations, evened, contrast);
            }
            if (shadeBy.equals(BY_ITERATIONS)) {
                lightByDistance = null;
            } else {
                lightByDistance = new float[DISTANCES];
                for (int i = 0; i < DISTANCES; i++) {
                    float distance = Float.intBitsToFloat(FIRST_DISTANCE + i << DISTANCE_SHIFT);
                    lightByDistance[i] = light(distance, values.get(HALF_DISTANCE), contrast);
                }
            }
        }

        private float[] createLightByIterations(double half, EvenedIterations evened, double contrast) {
            if (evened == null) {
                float[] light = new float[ITERATION_ENTRIES];
                for (int i = 0; i < ITERATION_ENTRIES; i++) {
                    light[i] = light(iterations(i), half, contrast);
                }
                return light;
            }
            int[] multiplicities = IntStream.range(0, NewtonParameters.MAX_ROOTS).map(evened::multiplicity).toArray();
            int[] different = IntStream.of(multiplicities).distinct().toArray();
            float[] light = new float[different.length * ITERATION_ENTRIES];
            for (int table = 0; table < different.length; table++) {
                int start = table * ITERATION_ENTRIES;
                EvenedIterations.Correction correction = evened.correction(different[table]);
                for (int i = 0; i < ITERATION_ENTRIES; i++) {
                    light[start + i] = light(correction.apply(iterations(i)), half, contrast);
                }
                for (int root = 0; root < iterationTables.length; root++) {
                    if (multiplicities[root] == different[table]) {
                        iterationTables[root] = start;
                    }
                }
            }
            return light;
        }

        /** The first number of iterations that uses this entry of a table. */
        private static int iterations(int entry) {
            return entry < EXACT_ITERATIONS ? entry
                    : EXACT_ITERATIONS + (entry - EXACT_ITERATIONS) * ITERATIONS_PER_ENTRY;
        }

        private static int scale(int channel, double brightness) {
            return (int) Math.round((channel & 0xFF) * brightness);
        }

        private static float light(double value, double half, double contrast) {
            return (float) (1 / (1 + Math.pow(value / half, contrast)));
        }

        @Override
        public void color(TileData data, int[] argb) {
            if (lightByDistance == null) {
                colorByIterations(data, argb);
            } else if (lightByIterations == null) {
                colorByDistance(data, argb);
            } else {
                colorByBoth(data, argb);
            }
        }

        private void colorByIterations(TileData data, int[] argb) {
            final byte[] roots = data.bytes(NewtonKernel.ROOT);
            final short[] iterations = data.shorts(NewtonKernel.ITERATIONS);
            final int[] shades = this.shades;
            final float[] light = lightByIterations;
            final int[] tables = iterationTables;
            for (int i = 0; i < roots.length; i++) {
                int root = roots[i];
                argb[i] = root < 0 ? missing(root)
                        : shades[root * LEVELS + level(light[tables[root] + iterationIndex(iterations[i] & 0xFFFF)])];
            }
        }

        private void colorByDistance(TileData data, int[] argb) {
            final byte[] roots = data.bytes(NewtonKernel.ROOT);
            final float[] maxAbs = data.floats(NewtonKernel.MAX_ABS);
            final int[] shades = this.shades;
            final float[] light = lightByDistance;
            for (int i = 0; i < roots.length; i++) {
                int root = roots[i];
                argb[i] = root < 0 ? missing(root) : shades[root * LEVELS + level(light[distanceIndex(maxAbs[i])])];
            }
        }

        private void colorByBoth(TileData data, int[] argb) {
            final byte[] roots = data.bytes(NewtonKernel.ROOT);
            final short[] iterations = data.shorts(NewtonKernel.ITERATIONS);
            final float[] maxAbs = data.floats(NewtonKernel.MAX_ABS);
            final int[] shades = this.shades;
            final float[] light1 = lightByIterations;
            final int[] tables = iterationTables;
            final float[] light2 = lightByDistance;
            for (int i = 0; i < roots.length; i++) {
                int root = roots[i];
                argb[i] = root < 0 ? missing(root) : shades[root * LEVELS
                        + level(light1[tables[root] + iterationIndex(iterations[i] & 0xFFFF)]
                        * light2[distanceIndex(maxAbs[i])])];
            }
        }

        private int missing(int root) {
            return root == NewtonKernel.UNDEFINED ? undefined : unconverged;
        }

        private static int level(float light) {
            return (int) (light * (LEVELS - 1) + 0.5f);
        }

        private static int iterationIndex(int n) {
            return n < EXACT_ITERATIONS ? n : EXACT_ITERATIONS + (n - EXACT_ITERATIONS) / ITERATIONS_PER_ENTRY;
        }

        private static int distanceIndex(float distance) {
            int index = (Float.floatToRawIntBits(distance) >> DISTANCE_SHIFT) - FIRST_DISTANCE;
            return Math.clamp(index, 0, DISTANCES - 1);
        }
    }
}
