package lu.unreal.newtonfractals.coloring;

import com.google.gson.JsonObject;
import lu.unreal.newtonfractals.coloring.ChoiceSetting.Option;
import lu.unreal.newtonfractals.coloring.NumberSetting.Slider;
import lu.unreal.newtonfractals.engine.Channel;
import lu.unreal.newtonfractals.engine.TileColoring;
import lu.unreal.newtonfractals.fractal.FractalDefinition;
import lu.unreal.newtonfractals.json.FileFormatException;
import lu.unreal.newtonfractals.json.JsonFields;
import lu.unreal.newtonfractals.storage.TestFractal;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Works with models made up here, which shows that nothing depends on those of a certain fractal. */
class ColoringTest {

    private static final NumberSetting SIZE =
            new NumberSetting("size", "Size", "", 0, 10, 0.25, 2.0, Slider.LINEAR);
    private static final Option RED = new Option("red", "Red");
    private static final Option BLUE = new Option("blue", "Blue");
    private static final ChoiceSetting TINT = new ChoiceSetting("tint", "Tint", "", List.of(RED, BLUE), RED);
    private static final FlagSetting BRIGHT = new FlagSetting("bright", "Bright", "", true);
    private static final ColorSetting EDGE = new ColorSetting("edge", "Edge", "", 0x102030);
    private static final PartColorsSetting PARTS = new PartColorsSetting("parts", "Parts", "");

    private static final ColorModel FIRST = new Model("first", SIZE, TINT, PARTS);
    private static final ColorModel SECOND = new Model("second", SIZE, BRIGHT, EDGE);
    private static final List<ColorModel> MODELS = List.of(FIRST, SECOND);
    private static final FractalDefinition<?> FRACTAL =
            new FractalDefinition<>(new TestFractal(1, region -> { }, MODELS), 0);

    private final Coloring defaults = Coloring.defaults(MODELS);

    private record Model(String id, List<Setting<?>> settings) implements ColorModel {

        Model(String id, Setting<?>... settings) {
            this(id, List.copyOf(Arrays.asList(settings)));
        }

        @Override
        public String displayName() {
            return id;
        }

        @Override
        public List<Channel> channels() {
            return List.of();
        }

        /** Colors everything with the size, to see that the right values arrive. */
        @Override
        public TileColoring createColoring(SettingValues values, FractalDefinition<?> definition) {
            int color = values.get(SIZE).intValue();
            return (data, argb) -> Arrays.fill(argb, color);
        }
    }

    @Test
    void startsWithTheFirstModelAndTheDefaults() {
        assertSame(FIRST, defaults.model());
        assertEquals(2, defaults.values().get(SIZE));
        assertEquals(RED, defaults.values().get(TINT));
        assertTrue(defaults.values(SECOND).get(BRIGHT));
        assertEquals(List.of(), defaults.partColors());
    }

    @Test
    void everyModelKeepsItsOwnSettingsWhileSwitching() {
        Coloring coloring = defaults.with(FIRST, SIZE, 5.0).withModel(SECOND);
        assertEquals(2, coloring.values().get(SIZE));
        coloring = coloring.with(SECOND, SIZE, 7.0).with(SECOND, BRIGHT, false);
        assertEquals(7, color(coloring));
        coloring = coloring.withModel(FIRST);
        assertEquals(5, color(coloring));
        assertEquals(7, coloring.values(SECOND).get(SIZE));
        coloring = coloring.withDefaults(SECOND);
        assertEquals(defaults.with(FIRST, SIZE, 5.0), coloring);
        assertEquals(defaults, coloring.with(FIRST, SIZE, 2.0), "equal, however the values were reached");
        assertNotEquals(defaults, defaults.withModel(SECOND));
    }

    @Test
    void refusesAFractalWithOtherModels() {
        var other = new FractalDefinition<>(new TestFractal(), 0);
        assertThrows(IllegalArgumentException.class, () -> defaults.createColoring(other));
        assertThrows(IllegalArgumentException.class, () -> defaults.checkBelongsTo(other));
        defaults.checkBelongsTo(FRACTAL);
    }

    private static int color(Coloring coloring) {
        int[] argb = new int[1];
        coloring.createColoring(FRACTAL).color(null, argb);
        return argb[0];
    }

    @Test
    void refusesWhatTheDescriptionDoesNotAllow() {
        assertThrows(IllegalArgumentException.class, () -> defaults.with(FIRST, SIZE, 10.1));
        assertThrows(IllegalArgumentException.class, () -> defaults.with(FIRST, SIZE, Double.NaN));
        assertThrows(IllegalArgumentException.class, () -> defaults.with(FIRST, TINT, new Option("green", "Green")));
        assertThrows(IllegalArgumentException.class, () -> defaults.with(SECOND, EDGE, 0xFF102030));
        assertThrows(IllegalArgumentException.class, () -> defaults.with(SECOND, TINT, BLUE));
        assertThrows(IllegalArgumentException.class, () -> defaults.withModel(new Model("other")));
        assertThrows(IllegalArgumentException.class, () -> new NumberSetting("x", "", "", 0, 1, 1, 2.0, Slider.NONE));
        assertThrows(IllegalArgumentException.class,
                () -> new NumberSetting("x", "", "", 0, 1, 1, 1.0, Slider.LOGARITHMIC));
    }

    @Test
    void theColorsOfThePartsReachEveryModelThatUsesThem() {
        Coloring coloring = defaults.withModel(SECOND).withPartColors(List.of(1, 2));
        assertEquals(List.of(1, 2), coloring.values(FIRST).get(PARTS));
        assertEquals(List.of(1, 2), coloring.partColors(), "also if another model is chosen");
    }

    @Test
    void survivesAsJson() throws Exception {
        Coloring coloring = defaults.withPartColors(List.of(0x000001, 0xFF8000)).with(FIRST, SIZE, 1.0 / 3)
                .with(FIRST, TINT, BLUE).withModel(SECOND).with(SECOND, BRIGHT, false).with(SECOND, EDGE, 0xABCDEF);
        assertEquals("{\"model\":\"second\",\"settings\":{\"size\":2.0,\"bright\":false,\"edge\":\"#abcdef\"},"
                + "\"otherSettings\":{\"first\":{\"size\":0.3333333333333333,\"tint\":\"blue\","
                + "\"parts\":[\"#000001\",\"#ff8000\"]}}}", coloring.toJson().toString());
        assertEquals(coloring, read(coloring.toJson().toString(), 2));
        assertEquals(defaults, read(defaults.toJson().toString(), 0));
    }

    @Test
    void whatIsMissingHasItsDefault() throws Exception {
        assertEquals(defaults.withModel(SECOND), read("{\"model\":\"second\",\"settings\":{}}", 3));
        assertEquals(defaults, read("""
                {"model":"first","settings":{"later":1},"otherSettings":{"third":{"size":-1}}}""", 3));
    }

    /** A model may have begun to use the colors of the parts after the file was written. */
    @Test
    void theColorsOfThePartsInAFileReachEveryModel() throws Exception {
        Model third = new Model("third", PARTS);
        Coloring read = Coloring.read(JsonFields.parse("""
                {"model":"third","settings":{},"otherSettings":{"first":{"parts":["#000001","#000002"]}}}"""),
                List.of(FIRST, SECOND, third), 2);
        assertEquals(List.of(1, 2), read.values().get(PARTS));
    }

    @Test
    void saysWhatIsWrong() {
        assertProblem("does not know the color model \"third\"", "{\"model\":\"third\",\"settings\":{}}");
        assertProblem("\"settings\" is missing", "{\"model\":\"first\"}");
        assertProblem("\"settings.size\" must be a number", "{\"model\":\"first\",\"settings\":{\"size\":11}}");
        assertProblem("\"settings.tint\" has the unknown value \"pink\"",
                "{\"model\":\"first\",\"settings\":{\"tint\":\"pink\"}}");
        assertProblem("\"#12345\" is not a color", "{\"model\":\"second\",\"settings\":{\"edge\":\"#12345\"}}");
        assertProblem("\"settings.parts\" has 1 colors, but 2 are needed",
                "{\"model\":\"first\",\"settings\":{\"parts\":[\"#123456\"]}}");
        assertProblem("\"otherSettings.second.bright\" must be true or false",
                "{\"model\":\"first\",\"settings\":{},\"otherSettings\":{\"second\":{\"bright\":\"yes\"}}}");
    }

    private static void assertProblem(String expected, String json) {
        String message = assertThrows(FileFormatException.class, () -> read(json, 2)).getMessage();
        assertTrue(message.contains(expected), message);
    }

    private static Coloring read(String json, int parts) throws FileFormatException {
        return Coloring.read(JsonFields.parse(json), MODELS, parts);
    }

    @Test
    void numbersFitOnASlider() {
        assertEquals(0.75, SIZE.round(0.8));
        assertEquals(10, SIZE.round(99));
        assertEquals(0.5, SIZE.toPosition(5));
        assertEquals(5, SIZE.fromPosition(0.51));
        NumberSetting factors = new NumberSetting("f", "", "", 0.1, 1000, 0.1, 10.0, Slider.LOGARITHMIC);
        assertEquals(0.5, factors.toPosition(10), 1e-12);
        assertEquals(10, factors.fromPosition(0.5));
        assertEquals(0.3, factors.round(0.32), "without the digits of 3 * 0.1");
        assertEquals(0.1, factors.fromPosition(0));
        assertEquals(1000, factors.fromPosition(1));
        assertEquals(1, factors.toPosition(1000));
    }

    @Test
    void jsonOfTheSettingsCannotChangeThem() {
        JsonObject json = defaults.toJson();
        json.getAsJsonObject("settings").addProperty("size", 9);
        assertEquals(2, defaults.values().get(SIZE));
    }
}
