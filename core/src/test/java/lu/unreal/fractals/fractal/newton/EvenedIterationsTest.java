package lu.unreal.fractals.fractal.newton;

import lu.unreal.fractals.coloring.ChoiceSetting.Option;
import lu.unreal.fractals.coloring.SettingValues;
import lu.unreal.fractals.engine.Cancellation;
import lu.unreal.fractals.engine.TileData;
import lu.unreal.fractals.engine.TileRegion;
import lu.unreal.fractals.engine.Viewport;
import lu.unreal.fractals.fractal.FractalDefinition;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Whether A changes the shape of the picture and not its brightness, with real calculations. */
class EvenedIterationsTest {

    private static final int SIZE = 128;
    private static final ByRootModel MODEL = ByRootModel.INSTANCE;
    private static final SettingValues EVEN = SettingValues.defaults(MODEL);
    private static final SettingValues RAW = EVEN.with(ByRootModel.EVEN_OUT, false);

    private static List<Root> roots(int count) {
        double[][] others = {{1.9, 0.4}, {0.3, 1.2}, {-1.2, 0.9}, {-0.4, -0.5}, {0.9, -1.1}};
        List<Root> roots = new ArrayList<>(Samples.THREE_ROOTS);
        for (int i = 3; i < count; i++) {
            roots.add(new Root(others[i - 3][0], others[i - 3][1]));
        }
        return roots;
    }

    /** Mean and standard deviation of the brightness where a root was reached, from 0 to 1. */
    private record Look(double mean, double deviation) {
    }

    private static Look look(List<Root> roots, double aRe, double aIm, SettingValues values) {
        FractalDefinition<NewtonFormula> definition = Samples.definition(roots, aRe, aIm);
        return look(definition, Samples.calculate(definition.parameters().withIterationLimit(500), SIZE), values);
    }

    /** With white roots, so that only the shade counts. */
    private static Look look(FractalDefinition<NewtonFormula> definition, TileData data, SettingValues values) {
        int count = definition.parameters().roots().size();
        double[] shades = shades(definition, data, values.with(NewtonColors.ROOT_COLORS,
                Collections.nCopies(count, 0xFFFFFF)));
        double mean = Arrays.stream(shades).average().orElseThrow();
        return new Look(mean, Math.sqrt(Arrays.stream(shades).map(x -> (x - mean) * (x - mean)).average().orElseThrow()));
    }

    private static double[] shades(FractalDefinition<NewtonFormula> definition, TileData data, SettingValues values) {
        int[] argb = new int[data.width() * data.height()];
        MODEL.createColoring(values, definition).color(data, argb);
        byte[] root = data.bytes(NewtonKernel.ROOT);
        return IntStream.range(0, argb.length).filter(i -> root[i] >= 0)
                .mapToDouble(i -> (argb[i] & 0xFF) / 255.0).toArray();
    }

    @ParameterizedTest
    @CsvSource({"0.95, 0", "0.7, 0", "0.5, 0", "0.8, 0.45", "1.5, 0", "1.9, 0", "0.2, 0", "1.7, 0.5"})
    void aDoesNotChangeTheBrightness(double aRe, double aIm) {
        for (int count : new int[]{3, 8}) {
            Look plain = look(roots(count), 1, 0, EVEN);
            Look evened = look(roots(count), aRe, aIm, EVEN);
            assertEquals(plain.mean, evened.mean, 0.08, count + " roots");
            assertTrue(evened.deviation > 0.8 * plain.deviation, "the boundaries are still shaded: " + evened + plain);
        }
    }

    @Test
    void withoutEveningOutTheIterationsAreShownAsTheyAre() {
        assertTrue(look(roots(3), 0.5, 0, RAW).mean < look(roots(3), 1, 0, RAW).mean - 0.2);
        assertTrue(look(roots(3), 1.9, 0, RAW).mean < 0.3);
    }

    @ParameterizedTest
    @ValueSource(doubles = {0.5, 1, 1.9})
    void aMultipleRootIsAsBrightAsTheOthers(double a) {
        List<Root> roots = new ArrayList<>(Samples.THREE_ROOTS);
        roots.add(roots.getFirst());
        double plain = look(Samples.THREE_ROOTS, 1, 0, EVEN).mean;
        assertEquals(plain, look(roots, a, 0, EVEN).mean, 0.04);
        assertTrue(look(roots, a, 0, RAW).mean < plain - 0.1);
    }

    @Test
    void theSameHoldsWhenShadingByBoth() {
        Option both = ByRootModel.BY_BOTH;
        double plain = look(roots(3), 1, 0, EVEN.with(ByRootModel.SHADE_BY, both)).mean;
        assertEquals(plain, look(roots(3), 0.5, 0, EVEN.with(ByRootModel.SHADE_BY, both)).mean, 0.04);
        assertTrue(look(roots(3), 0.5, 0, RAW.with(ByRootModel.SHADE_BY, both)).mean < plain - 0.1);
    }

    /** Next to 0, the distance does not darken anything, so that only the iterations are left. */
    @Test
    void bothCountsTheIterationsOfEachRootLikeShadingByIterations() {
        List<Root> roots = List.of(new Root(1, 0), new Root(-1, 0), new Root(-1, 0), new Root(0, 1));
        FractalDefinition<NewtonFormula> definition = Samples.definition(roots, 1, 0);
        TileData data = Samples.calculate(definition.parameters().withIterationLimit(500), SIZE);
        Arrays.fill(data.floats(NewtonKernel.MAX_ABS), 0);
        assertArrayEquals(shades(definition, data, EVEN),
                shades(definition, data, EVEN.with(ByRootModel.SHADE_BY, ByRootModel.BY_BOTH)));
    }

    @Test
    void simpleRootsWithAOfOneLookAsBefore() {
        for (Option shadeBy : ByRootModel.SHADE_BY.options()) {
            FractalDefinition<NewtonFormula> definition = Samples.definition(roots(8), 1, 0);
            TileData data = Samples.calculate(definition.parameters().withIterationLimit(500), SIZE);
            assertArrayEquals(shades(definition, data, RAW.with(ByRootModel.SHADE_BY, shadeBy)),
                    shades(definition, data, EVEN.with(ByRootModel.SHADE_BY, shadeBy)));
        }
        EvenedIterations evened = new EvenedIterations(Samples.definition(roots(8), 1, 0).parameters());
        for (int n : new int[]{0, 1, 7, 500, 65_535}) {
            assertEquals(n, evened.correction(1).apply(n));
        }
    }

    /** The root that is somewhere else in every sample is a simple one, and the others keep their multiplicity. */
    @Test
    void onAMapOnlyTheFixedRootsCanBeRepeated() {
        List<Root> fixed = List.of(new Root(1, 0), new Root(-1, 0), new Root(-1, 0), new Root(0, 1));
        for (int varied = 0; varied <= 4; varied++) {
            NewtonMapFormula map = new NewtonMapFormula(Samples.definition(fixed, 0.5, 0).parameters(), varied);
            EvenedIterations evened = new EvenedIterations(map);
            List<Integer> expected = new ArrayList<>(List.of(1, 2, 2, 1));
            expected.add(varied, 1);
            for (int root = 0; root < 5; root++) {
                assertEquals(expected.get(root), evened.multiplicity(root), varied + ", " + root);
            }
            assertEquals(1, evened.multiplicity(63));
            assertEquals(new EvenedIterations(map.fixed()).correction(2), evened.correction(2));
        }
    }

    @ParameterizedTest
    @CsvSource({"0.95, 0", "0.7, 0", "0.5, 0", "0.8, 0.45", "1.5, 0"})
    void aDoesNotChangeTheBrightnessOfAMap(double aRe, double aIm) {
        assertEquals(mapBrightness(1, 0), mapBrightness(aRe, aIm), 0.1);
    }

    private static double mapBrightness(double aRe, double aIm) {
        NewtonMapFormula map = NewtonMapFormula.of(Samples.definition(roots(3), aRe, aIm).parameters(), 0);
        FractalDefinition<NewtonMapFormula> definition = new FractalDefinition<>(NewtonMapFractal.INSTANCE, map);
        NewtonMapKernel kernel = new NewtonMapKernel(map, 500);
        TileData data = new TileData(kernel.channels(), SIZE, SIZE);
        kernel.compute(new TileRegion(NewtonMapFractal.INSTANCE.startViewport().grid(SIZE, SIZE), 0, 0, SIZE, SIZE), data,
                Cancellation.NEVER);
        int[] argb = new int[SIZE * SIZE];
        MODEL.createColoring(EVEN.with(NewtonColors.ROOT_COLORS, Collections.nCopies(3, 0xFFFFFF)), definition).color(data, argb);
        return Arrays.stream(argb).filter(color -> (color & 0xFF) > 0).mapToDouble(color -> (color & 0xFF) / 255.0).average().orElseThrow();
    }

    /** Otherwise a small or large scene would be darker or brighter than one of the usual size. */
    @ParameterizedTest
    @ValueSource(doubles = {0.01, 1000})
    void theSizeOfTheSceneMakesNoDifference(double factor) {
        List<Root> scaled = roots(8).stream().map(root -> new Root(root.re() * factor, root.im() * factor)).toList();
        FractalDefinition<NewtonFormula> definition = Samples.definition(scaled, 0.2, 0);
        NewtonKernel kernel = new NewtonKernel(definition.parameters().withIterationLimit(500));
        TileData data = new TileData(kernel.channels(), SIZE, SIZE);
        kernel.compute(new TileRegion(new Viewport(0, 0, 4 * factor).grid(SIZE, SIZE), 0, 0, SIZE, SIZE), data,
                Cancellation.NEVER);
        assertEquals(look(roots(8), 1, 0, EVEN).mean, look(definition, data, EVEN).mean, 0.03);
    }

    /** With all roots at one place, each step multiplies the distance by exactly q, so the kernel must agree. */
    @ParameterizedTest
    @CsvSource({"2, 1", "8, 1", "8, 3", "20, 1", "1, 0.3"})
    void countsTheIterationsOfTheKernel(int multiplicity, double a) {
        List<Root> roots = Collections.nCopies(multiplicity, new Root(0, 0));
        NewtonFormula formula = new NewtonFormula(roots, a, 0, 1e-6);
        NewtonKernel kernel = new NewtonKernel(formula.withIterationLimit(5000));
        TileData data = new TileData(kernel.channels(), 1, 1);
        kernel.compute(new TileRegion(new Viewport(0.25, 0, 1).grid(1, 1), 0, 0, 1, 1), data, Cancellation.NEVER);
        double simple = Math.log(Math.log(1e-6) / Math.log(0.25)) / Math.log(2); // squaring 0.25 until 1e-6
        double extra = new EvenedIterations(formula).correction(multiplicity).extra();
        assertEquals(data.shorts(NewtonKernel.ITERATIONS)[0], simple + extra, 1);
    }

    private static double extra(double aRe, double aIm, int multiplicity) {
        return new EvenedIterations(Samples.definition(Samples.THREE_ROOTS, aRe, aIm).parameters()).correction(multiplicity).extra();
    }

    /** Dragging A must not make the brightness jump. */
    @Test
    void changesContinuouslyWithA() {
        for (int multiplicity : new int[]{1, 2, 5}) {
            for (double angle = 0; angle < 6.3; angle += 0.1) {
                double previous = extra(multiplicity, 0, multiplicity);
                for (double distance = 1e-12; distance < 0.97; distance += Math.min(distance / 20, 0.0005)) {
                    double re = multiplicity * (1 + distance * Math.cos(angle));
                    double next = extra(re, multiplicity * distance * Math.sin(angle), multiplicity);
                    assertTrue(next >= 0);
                    assertEquals(previous, next, 0.1 + previous * 0.05, "at distance " + distance + ", angle " + angle);
                    previous = next;
                }
            }
        }
        assertEquals(0, extra(1, 0, 1));
        assertEquals(0, extra(1 + 1e-12, 0, 1), 1e-9);
    }

    /** Close to the border of convergence, the baseline exceeds every number of iterations, as it does beyond. */
    @Test
    void staysDefinedWhereNothingIsAttracted() {
        for (double epsilon : new double[]{NewtonParameters.MIN_EPSILON, 1e-6, 0.1, NewtonParameters.MAX_EPSILON}) {
            for (double a : new double[]{-1e9, -1, 0, 1e-15, 1 - 1e-16, 2 - 1e-12, 2, 3, 1e9}) {
                for (List<Root> roots : List.of(List.<Root>of(), List.of(new Root(1, 1)), roots(8),
                        List.of(new Root(0, 0), new Root(-0.0, 0)), List.of(new Root(0, 0), new Root(1e-300, 0)))) {
                    EvenedIterations evened = new EvenedIterations(new NewtonFormula(roots, a, 0, epsilon));
                    for (int n : new int[]{0, 1, 65_535}) {
                        double value = evened.correction(1).apply(n);
                        assertTrue(value >= 0 && value <= n, value + " for " + n + " with A = " + a);
                    }
                }
            }
        }
        for (double a : new double[]{0, 1e-9, 2 - 1e-9, 2, 2.5}) {
            assertEquals(0, new EvenedIterations(Samples.definition(roots(3), a, 0).parameters()).correction(1).apply(60_000));
        }
    }

    @Test
    void countsRootsAtTheSamePlace() {
        List<Root> roots = List.of(new Root(0, 1), new Root(2, 0), new Root(-0.0, 1), new Root(0, 1));
        EvenedIterations evened = new EvenedIterations(new NewtonFormula(roots, 1, 0, 1e-6));
        assertEquals(List.of(3, 1, 3, 3), IntStream.range(0, 4).mapToObj(evened::multiplicity).toList());
        assertEquals(1, evened.multiplicity(63), "for a root that is not there");
    }
}
