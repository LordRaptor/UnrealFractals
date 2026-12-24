package lu.unreal.fractals.fractal.newton;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import lu.unreal.fractals.coloring.ColorModel;
import lu.unreal.fractals.coloring.Coloring;
import lu.unreal.fractals.coloring.Setting;
import lu.unreal.fractals.coloring.SettingValues;
import lu.unreal.fractals.engine.Cancellation;
import lu.unreal.fractals.engine.TileData;
import lu.unreal.fractals.engine.TileKernel;
import lu.unreal.fractals.engine.TileRegion;
import lu.unreal.fractals.fractal.FractalDefinition;
import lu.unreal.fractals.json.FileFormatException;
import lu.unreal.fractals.json.JsonFields;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The two sides of a Nova fractal as seen by files, and their colors. */
class NovaFractalTest {

    private static final NewtonFormula NEWTON = new NewtonFormula(Samples.THREE_ROOTS, 0.1 + 0.2, -1.0 / 3, 1e-7);

    private static JsonFields fields(JsonObject json) throws FileFormatException {
        return JsonFields.parse(json.toString());
    }

    @Test
    void parametersAreReadAgainExactly() throws Exception {
        for (NovaFormula formula : List.of(new NovaFormula(NEWTON, 1.0 / 7, -1e-300),
                new NovaFormula(new NewtonFormula(List.of(), 1, 0, 1), 1e9, -1e9))) {
            assertEquals(formula, NovaFractal.INSTANCE.readParameters(fields(NovaFractal.INSTANCE.writeParameters(formula))));
        }
        for (NovaStart start : List.of(new NovaStart.AtRoot(0), new NovaStart.AtRoot(2), new NovaStart.At(1.0 / 7, -1e9))) {
            NovaMapFormula formula = new NovaMapFormula(NEWTON, start);
            assertEquals(formula, NovaMapFractal.INSTANCE.readParameters(fields(NovaMapFractal.INSTANCE.writeParameters(formula))));
        }
        NovaMapFormula empty = new NovaMapFormula(new NewtonFormula(List.of(), 1, 0, 1), new NovaStart.AtRoot(0));
        assertEquals(empty, NovaMapFractal.INSTANCE.readParameters(fields(NovaMapFractal.INSTANCE.writeParameters(empty))));
    }

    @Test
    void minusZeroIsZero() {
        assertEquals(new NovaFormula(NEWTON, 0, 0), new NovaFormula(NEWTON, -0.0, -0.0));
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', quoteCharacter = '`', value = {
            "{\"root\": 3}       | start.root",
            "{\"root\": -1}      | start.root",
            "{\"re\": 1}         | start.im",
            "{\"re\": 1, \"im\": 2e9} | start.im",
            "5                   | start"})
    void refusesAStartThatCannotBe(String start, String problem) {
        JsonObject json = NovaMapFractal.INSTANCE.writeParameters(new NovaMapFormula(NEWTON, new NovaStart.AtRoot(0)));
        json.add("start", JsonParser.parseString(start));
        FileFormatException e = assertThrows(FileFormatException.class,
                () -> NovaMapFractal.INSTANCE.readParameters(fields(json)));
        assertTrue(e.getMessage().contains("\"" + problem + "\""), e.getMessage());
    }

    @Test
    void refusesValuesOutOfRange() {
        assertThrows(IllegalArgumentException.class, () -> new NovaFormula(NEWTON, 2e9, 0));
        assertThrows(IllegalArgumentException.class, () -> new NovaFormula(NEWTON, 0, Double.NaN));
        assertThrows(IllegalArgumentException.class, () -> new NovaMapFormula(NEWTON, new NovaStart.AtRoot(3)));
        assertThrows(IllegalArgumentException.class, () -> new NovaStart.At(Double.NaN, 0));
    }

    /**
     * What scene files leave out, as plain numbers. Files of users look like that, so if this test fails, the change is wrong and
     * not the test.
     */
    @Test
    void theStartViewsAndLimitsNeverChange() {
        assertEquals("Viewport[centerRe=1.0, centerIm=0.0, height=5.0]", NovaFractal.INSTANCE.startViewport().toString());
        assertEquals("Viewport[centerRe=-0.35, centerIm=0.0, height=2.0]", NovaMapFractal.INSTANCE.startViewport().toString());
        for (var side : List.of(NovaFractal.INSTANCE, NovaMapFractal.INSTANCE)) {
            assertEquals(500, side.previewIterationLimit());
            assertEquals(2000, side.finalIterationLimit());
        }
        assertEquals("nova", NovaFractal.INSTANCE.id());
        assertEquals("nova-map", NovaMapFractal.INSTANCE.id());
    }

    @Test
    void bothSidesHaveTheSameColorModels() {
        List<ColorModel> models = NovaFractal.INSTANCE.colorModels();
        assertSame(models, NovaMapFractal.INSTANCE.colorModels());
        assertEquals(List.of("by-root", "classic-periodic", "classic-smooth", "grayscale"),
                models.stream().map(ColorModel::id).toList());
        assertNotSame(NewtonFractal.INSTANCE.colorModels().getFirst(), models.getFirst());
        assertEquals(NewtonFractal.INSTANCE.colorModels().subList(1, 4), models.subList(1, 4));
        assertNotEquals(Coloring.defaults(NewtonFractal.INSTANCE.colorModels()), Coloring.defaults(models));
        assertEquals(List.of("rootColors", "shadeBy", "strength", "contrast", "halfIterations", "halfDistance", "unconverged",
                "undefined"), models.getFirst().settings().stream().map(Setting::id).toList(), "nothing about evening out A");
        assertTrue(NewtonFractal.INSTANCE.colorModels().getFirst().settings().stream()
                .anyMatch(setting -> setting.id().equals("evenOut")));
    }

    /** Whatever the hue is: what never settles is black, and everything else is at least 40% as bright as the color of its root. */
    @Test
    void whatNeverSettlesIsDarkerThanEverythingElse() {
        SettingValues defaults = SettingValues.defaults(ByRootModel.FOR_NOVA);
        for (int root = 0; root < NewtonParameters.MAX_ROOTS; root++) {
            int slowest = Samples.color(ByRootModel.FOR_NOVA, defaults, root, 65_535, 0, 0, 1);
            assertTrue(Samples.brightness(slowest) >= 100, "root " + root);
        }
        assertEquals(0xFF000000, Samples.color(ByRootModel.FOR_NOVA, defaults, NewtonKernel.NOT_CONVERGED, 200, 0, 0, 1));
        int nova = Samples.brightness(Samples.color(ByRootModel.FOR_NOVA, defaults, 0, 30, 0, 0, 1));
        SettingValues ofNewton = SettingValues.defaults(ByRootModel.INSTANCE);
        int newton = Samples.brightness(Samples.color(ByRootModel.INSTANCE, ofNewton, 0, 30, 0, 0, 1));
        assertTrue(nova > newton + 20, nova + " and " + newton);
    }

    @Test
    void everyModelColorsBothSides() {
        List<FractalDefinition<?>> sides = List.of(new FractalDefinition<>(NovaFractal.INSTANCE, new NovaFormula(NEWTON, 0.1, 0)),
                new FractalDefinition<>(NovaMapFractal.INSTANCE, new NovaMapFormula(NEWTON, new NovaStart.AtRoot(0))));
        for (FractalDefinition<?> side : sides) {
            assertEquals(3, side.coloredParts());
            TileKernel kernel = side.createKernel(100);
            TileData data = new TileData(kernel.channels(), 16, 16);
            kernel.compute(new TileRegion(side.fractal().startViewport().grid(16, 16), 0, 0, 16, 16), data, Cancellation.NEVER);
            Coloring coloring = Coloring.defaults(side.fractal().colorModels());
            for (ColorModel model : coloring.models()) {
                int[] argb = new int[256];
                coloring.withModel(model).createColoring(side).color(data, argb);
                for (int color : argb) {
                    assertEquals(0xFF, color >>> 24);
                }
            }
        }
    }
}
