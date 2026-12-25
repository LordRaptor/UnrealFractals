package lu.unreal.fractals.fractal.newton;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import lu.unreal.fractals.coloring.ColorModel;
import lu.unreal.fractals.coloring.Coloring;
import lu.unreal.fractals.engine.Cancellation;
import lu.unreal.fractals.engine.TileData;
import lu.unreal.fractals.engine.TileKernel;
import lu.unreal.fractals.engine.TileRegion;
import lu.unreal.fractals.fractal.FractalDefinition;
import lu.unreal.fractals.json.FileFormatException;
import lu.unreal.fractals.json.JsonFields;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The parameters of the map of a root, and what it shares with Newton fractals. */
class NewtonMapFractalTest {

    private static final NewtonFormula PICTURE = new NewtonFormula(Samples.THREE_ROOTS, 0.1 + 0.2, -1.0 / 3, 1e-7);
    private static final NewtonFormula NO_ROOTS = new NewtonFormula(List.of(), 1, 0, 1);

    private static NewtonMapFormula read(JsonObject json) throws FileFormatException {
        return NewtonMapFractal.INSTANCE.readParameters(JsonFields.parse(json.toString()));
    }

    private static JsonObject write(NewtonMapFormula formula) {
        return NewtonMapFractal.INSTANCE.writeParameters(formula);
    }

    @Test
    void parametersAreReadAgainExactly() throws Exception {
        for (NewtonMapFormula formula : List.of(NewtonMapFormula.of(PICTURE, 0), NewtonMapFormula.of(PICTURE, 2),
                new NewtonMapFormula(NO_ROOTS, 0), new NewtonMapFormula(NO_ROOTS, NewtonMapFormula.NONE))) {
            assertEquals(formula, read(write(formula)));
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"3", "-1", "0.5", "\"a\"", "null"})
    void refusesARootThatDoesNotExist(String root) {
        JsonObject json = write(NewtonMapFormula.of(PICTURE, 0));
        json.add("varied", JsonParser.parseString(root));
        FileFormatException e = assertThrows(FileFormatException.class, () -> read(json));
        assertTrue(e.getMessage().contains("varied"), e.getMessage());
        json.remove("varied");
        assertThrows(FileFormatException.class, () -> read(json));
    }

    @Test
    void refusesTooManyRoots() {
        NewtonFormula full = new NewtonFormula(Collections.nCopies(64, new Root(1, 0)), 1, 0, 1e-6);
        assertEquals(64, NewtonMapFormula.of(full, 5).count());
        assertThrows(IllegalArgumentException.class, () -> new NewtonMapFormula(full, 0));
        JsonObject json = NewtonFractal.INSTANCE.writeParameters(full);
        json.addProperty("varied", 0);
        assertThrows(FileFormatException.class, () -> read(json));
        assertThrows(IllegalArgumentException.class, () -> new NewtonMapFormula(NO_ROOTS, 1));
        assertThrows(IllegalArgumentException.class, () -> new NewtonMapFormula(PICTURE, NewtonMapFormula.NONE));
    }

    /** Otherwise the map would be calculated again while the root is dragged. */
    @Test
    void whereTheRootIsNowIsNotAParameter() {
        List<Root> moved = List.of(Samples.THREE_ROOTS.get(0), new Root(7, 7), Samples.THREE_ROOTS.get(2));
        NewtonFormula other = new NewtonFormula(moved, PICTURE.aRe(), PICTURE.aIm(), PICTURE.epsilon());
        assertEquals(NewtonMapFormula.of(PICTURE, 1), NewtonMapFormula.of(other, 1));
        assertNotEquals(NewtonMapFormula.of(PICTURE, 0), NewtonMapFormula.of(other, 0));
        assertEquals(other, NewtonMapFormula.of(PICTURE, 1).at(new Root(7, 7)));
        assertEquals(new Root(2.5, 2), new NewtonMapFormula(new NewtonFormula(List.of(new Root(1, 0), new Root(2, 0)), 1, 0, 1e-6), 1)
                .start(4.5, 6));
    }

    @Test
    void onlyThreeRootsWithAOfOneFindEverything() {
        assertTrue(NewtonMapFormula.of(new NewtonFormula(Samples.THREE_ROOTS, 1, 0, 1e-6), 0).findsAllCycles());
        assertFalse(NewtonMapFormula.of(new NewtonFormula(Samples.THREE_ROOTS, 1, 0.1, 1e-6), 0).findsAllCycles());
        assertFalse(NewtonMapFormula.of(new NewtonFormula(Collections.nCopies(4, new Root(1, 0)), 1, 0, 1e-6), 0).findsAllCycles());
    }

    /**
     * What scene files leave out, as plain numbers. Files of users look like that, so if this test fails, the change is wrong and
     * not the test.
     */
    @Test
    void theStartViewsAndLimitsNeverChange() {
        assertEquals("Viewport[centerRe=-0.5, centerIm=0.0, height=6.0]", NewtonMapFractal.INSTANCE.startViewport().toString());
        assertEquals(300, NewtonMapFractal.INSTANCE.previewIterationLimit());
        assertEquals(1000, NewtonMapFractal.INSTANCE.finalIterationLimit());
        assertEquals("newton-map", NewtonMapFractal.INSTANCE.id());
        assertEquals("Viewport[centerRe=0.0, centerIm=0.0, height=4.0]", NewtonFractal.INSTANCE.startViewport().toString());
        assertEquals(100, NewtonFractal.INSTANCE.previewIterationLimit());
        assertEquals(500, NewtonFractal.INSTANCE.finalIterationLimit());
        assertEquals("newton", NewtonFractal.INSTANCE.id());
    }

    @Test
    void everyModelOfNewtonColorsTheMap() {
        assertSame(NewtonFractal.INSTANCE.colorModels(), NewtonMapFractal.INSTANCE.colorModels());
        for (int count = 0; count < 5; count++) {
            NewtonFormula roots = new NewtonFormula(Collections.nCopies(count, new Root(1, 0)), 0.8, 0, 1e-6);
            FractalDefinition<?> map = new FractalDefinition<>(NewtonMapFractal.INSTANCE, NewtonMapFormula.of(roots, count - 1));
            assertEquals(count, map.coloredParts());
            TileKernel kernel = map.createKernel(100);
            TileData data = new TileData(kernel.channels(), 16, 16);
            kernel.compute(new TileRegion(map.fractal().startViewport().grid(16, 16), 0, 0, 16, 16), data, Cancellation.NEVER);
            Coloring coloring = Coloring.defaults(map.fractal().colorModels());
            for (ColorModel model : coloring.models()) {
                int[] argb = new int[256];
                coloring.withModel(model).createColoring(map).color(data, argb);
                for (int color : argb) {
                    assertEquals(0xFF, color >>> 24);
                }
            }
        }
    }
}
