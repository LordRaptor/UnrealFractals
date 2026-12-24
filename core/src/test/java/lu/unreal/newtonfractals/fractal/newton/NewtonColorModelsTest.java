package lu.unreal.newtonfractals.fractal.newton;

import lu.unreal.newtonfractals.coloring.ChoiceSetting;
import lu.unreal.newtonfractals.coloring.ColorModel;
import lu.unreal.newtonfractals.coloring.Coloring;
import lu.unreal.newtonfractals.coloring.NumberSetting;
import lu.unreal.newtonfractals.coloring.Setting;
import lu.unreal.newtonfractals.coloring.SettingValues;
import lu.unreal.newtonfractals.engine.Channel;
import lu.unreal.newtonfractals.engine.TileData;
import lu.unreal.newtonfractals.json.JsonFields;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** What must be true for every color model, including those added later. */
class NewtonColorModelsTest {

    private static final int[] ROOTS = {-2, -1, 0, 63};
    private static final int[] ITERATIONS = {0, 1, 100, 4095, 4096, 32_767, 32_768, 65_535};
    private static final float[] SIZES =
            {0, Float.MIN_VALUE, 1e-20f, 0.5f, 1, 12345.678f, 1e15f, 1e30f, Float.MAX_VALUE};

    static List<ColorModel> models() {
        return NewtonFractal.INSTANCE.colorModels();
    }

    @Test
    void theModelsOfTheFirstVersionAreThere() {
        assertEquals(List.of("by-root", "classic-periodic", "classic-smooth", "grayscale"), names(models(), ColorModel::id));
    }

    @Test
    void identifiersAreUnique() {
        assertUnique(names(models(), ColorModel::id));
        assertUnique(names(models(), ColorModel::displayName));
        for (ColorModel model : models()) {
            assertUnique(names(model.settings(), Setting::id));
            assertUnique(names(model.settings(), Setting::label));
        }
    }

    private static <T> List<String> names(List<? extends T> items, Function<T, String> name) {
        return items.stream().map(name::apply).toList();
    }

    private static void assertUnique(List<String> names) {
        assertEquals(names.size(), names.stream().distinct().count(), names.toString());
        assertFalse(names.contains(""));
    }

    @ParameterizedTest
    @MethodSource("models")
    void readsOnlyItsChannelsAndHasAnOpaqueColorForExtremeValues(ColorModel model) {
        var definition = Samples.PLAIN;
        TileData data = extremes(model.channels());
        for (SettingValues values : List.of(SettingValues.defaults(model), limits(model, false), limits(model, true))) {
            for (SettingValues variant : withEveryOption(model, values)) {
                int[] argb = new int[data.width() * data.height()];
                model.createColoring(variant, definition).color(data, argb);
                for (int color : argb) {
                    assertEquals(0xFF, color >>> 24);
                }
            }
        }
    }

    private static List<SettingValues> withEveryOption(ColorModel model, SettingValues values) {
        List<SettingValues> variants = new ArrayList<>(List.of(values));
        for (Setting<?> setting : model.settings()) {
            if (setting instanceof ChoiceSetting choice) {
                choice.options().forEach(option -> variants.add(values.with(choice, option)));
            }
        }
        return variants;
    }

    /** All numbers as small or as large as possible. */
    private static SettingValues limits(ColorModel model, boolean largest) {
        SettingValues values = SettingValues.defaults(model);
        for (Setting<?> setting : model.settings()) {
            if (setting instanceof NumberSetting number) {
                values = values.with(number, largest ? number.max() : number.min());
            }
        }
        return values.with(ofModel(model, "unconverged"), 0x010203);
    }

    @SuppressWarnings("unchecked")
    private static Setting<Integer> ofModel(ColorModel model, String id) {
        return (Setting<Integer>) model.settings().stream().filter(setting -> setting.id().equals(id)).findFirst()
                .orElseThrow();
    }

    private static TileData extremes(List<Channel> channels) {
        TileData data = new TileData(channels, ITERATIONS.length * SIZES.length, ROOTS.length * SIZES.length);
        for (int i = 0; i < data.width() * data.height(); i++) {
            float size = SIZES[i % SIZES.length];
            float other = SIZES[i / data.width() / ROOTS.length % SIZES.length];
            for (Channel channel : channels) {
                switch (channel.name()) {
                    case "root" -> data.bytes(channel)[i] = (byte) ROOTS[i / data.width() % ROOTS.length];
                    case "iterations" -> data.shorts(channel)[i] =
                            (short) ITERATIONS[i / SIZES.length % ITERATIONS.length];
                    case "zRe" -> data.floats(channel)[i] = -size;
                    case "zIm" -> data.floats(channel)[i] = other;
                    case "maxAbs" -> data.floats(channel)[i] = size;
                    default -> throw new AssertionError(channel);
                }
            }
        }
        return data;
    }

    @ParameterizedTest
    @MethodSource("models")
    void unconvergedAndUndefinedSamplesHaveTheirOwnColor(ColorModel model) {
        SettingValues values = SettingValues.defaults(model);
        assertEquals(0xFF000000, Samples.color(model, values, NewtonKernel.NOT_CONVERGED, 100, 1, 1, 1));
        assertEquals(0xFF000000, Samples.color(model, values, NewtonKernel.UNDEFINED, 100, 1, 1, 1));
        values = values.with(ofModel(model, "unconverged"), 0x123456).with(ofModel(model, "undefined"), 0xABCDEF);
        assertEquals(0xFF123456, Samples.color(model, values, NewtonKernel.NOT_CONVERGED, 100, 1, 1, 1));
        assertEquals(0xFFABCDEF, Samples.color(model, values, NewtonKernel.UNDEFINED, 100, 1, 1, 1));
    }

    /** Otherwise the final image would not look like the preview. */
    @ParameterizedTest
    @MethodSource("models")
    void convergedSamplesDoNotDependOnTheIterationLimit(ColorModel model) {
        SettingValues values = SettingValues.defaults(model).with(ofModel(model, "unconverged"), 0x123456);
        var definition = Samples.definition(Samples.THREE_ROOTS, 0.9, 0.1);
        NewtonFormula formula = definition.parameters();
        int[] low = new int[64 * 64];
        int[] high = new int[64 * 64];
        TileData data = Samples.calculate(formula.withIterationLimit(12), 64);
        model.createColoring(values, definition).color(data, low);
        model.createColoring(values, definition).color(Samples.calculate(formula.withIterationLimit(500), 64), high);
        int converged = 0;
        for (int i = 0; i < low.length; i++) {
            if (data.bytes(NewtonKernel.ROOT)[i] >= 0) {
                assertEquals(high[i], low[i]);
                converged++;
            }
        }
        assertTrue(converged > 0 && converged < low.length, converged + " converged");
    }

    @ParameterizedTest
    @MethodSource("models")
    void survivesAsJson(ColorModel model) throws Exception {
        Coloring coloring = Coloring.defaults(models()).withModel(model).withPartColors(List.of(1, 2, 3));
        for (Setting<?> setting : model.settings()) {
            if (setting instanceof NumberSetting number) {
                coloring = coloring.with(model, number, number.min() + (number.max() - number.min()) / 7);
            }
        }
        assertEquals(coloring, Coloring.read(JsonFields.parse(coloring.toJson().toString()), models(), 3));
    }
}
