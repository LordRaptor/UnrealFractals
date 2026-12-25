package lu.unreal.fractals.app;

import lu.unreal.fractals.app.RootPattern.Field;
import lu.unreal.fractals.app.RootPattern.Kind;
import lu.unreal.fractals.fractal.newton.NewtonParameters;
import lu.unreal.fractals.fractal.newton.Root;
import lu.unreal.fractals.math.Complex;
import lu.unreal.fractals.math.ComplexPolynomial;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.util.List;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RootPatternTest {

    private static final int MAX = NewtonParameters.MAX_ROOTS;

    private static RootPattern pattern(Kind kind, Object... fieldsAndValues) {
        RootPattern pattern = RootPattern.of(kind);
        for (int i = 0; i < fieldsAndValues.length; i += 2) {
            pattern = pattern.with((Field) fieldsAndValues[i], ((Number) fieldsAndValues[i + 1]).doubleValue());
        }
        return pattern;
    }

    private static double distance(Root one, Root other) {
        return Math.hypot(one.re() - other.re(), one.im() - other.im());
    }

    private static double radius(Root place) {
        return Math.hypot(place.re(), place.im());
    }

    /** How many places are at each distance from 0, from the inside to the outside. */
    private static List<Integer> ringSizes(List<Root> places) {
        List<Long> radii = places.stream().map(place -> Math.round(radius(place) * 1e6)).toList();
        return radii.stream().distinct().sorted().map(radius -> (int) radii.stream().filter(radius::equals).count()).toList();
    }

    @ParameterizedTest
    @EnumSource
    void givesAsManyPlacesAsAskedAllOfThemDifferent(Kind kind) {
        for (int count = 0; count <= MAX; count++) {
            List<Root> places = RootPattern.of(kind).places(count);
            assertEquals(count, places.size());
            assertEquals(count, places.stream().distinct().count());
        }
    }

    @Test
    void aCircleBeginsAtTheFirstAngleAndGoesCounterclockwise() {
        assertEquals(List.of(new Root(1, 0), new Root(0, 1), new Root(-1, 0), new Root(0, -1)),
                pattern(Kind.CIRCLE).places(4));
        assertEquals(List.of(new Root(3, 6), new Root(-1, 6), new Root(-1, 2), new Root(3, 2)), pattern(Kind.CIRCLE,
                Field.CENTER_RE, 1, Field.CENTER_IM, 4, Field.RADIUS, Math.sqrt(8), Field.FIRST_ANGLE, 45).places(4));
        assertEquals(List.of(new Root(0, 2)),
                pattern(Kind.CIRCLE, Field.RADIUS, 2, Field.FIRST_ANGLE, 90).places(1));
    }

    @Test
    void neighborsOnACircleAreEquallyFarApart() {
        List<Root> places = pattern(Kind.CIRCLE).places(MAX);
        for (int i = 0; i < MAX; i++) {
            assertEquals(2 * Math.sin(Math.PI / MAX), distance(places.get(i), places.get((i + 1) % MAX)), 1e-11);
        }
    }

    @Test
    void ringsHaveRootsInProportionToTheirRadius() {
        List<Root> places = pattern(Kind.RINGS, Field.RADIUS, 3, Field.RINGS, 3).places(12);
        assertEquals(List.of(2, 4, 6), ringSizes(places));
        assertEquals(List.of(1.0, 2.0, 3.0), List.of(radius(places.get(0)), radius(places.get(2)), radius(places.get(6))));
        assertEquals(new Root(0, 2), places.get(3), "counterclockwise");
        assertEquals(List.of(2, 4), ringSizes(pattern(Kind.RINGS).places(6)));
        assertEquals(List.of(64), ringSizes(pattern(Kind.RINGS, Field.RINGS, 1).places(MAX)));
    }

    @Test
    void everyRingHasAtLeastOneRoot() {
        for (int rings = 1; rings <= MAX; rings++) {
            for (int count = rings; count <= MAX; count++) {
                List<Integer> sizes = ringSizes(pattern(Kind.RINGS, Field.RINGS, rings).places(count));
                assertEquals(rings, sizes.size());
                assertEquals(sizes.stream().sorted().toList(), sizes, "never fewer further outside");
            }
        }
    }

    @Test
    void withFewerRootsThanRingsThereAreFewerRingsOfTheSameOuterRadius() {
        assertEquals(List.of(new Root(0.5, 0), new Root(1, 0)), pattern(Kind.RINGS, Field.RINGS, 64).places(2));
        assertEquals(List.of(new Root(1, 0)), pattern(Kind.RINGS, Field.RINGS, 64).places(1));
    }

    @Test
    void aLineIncludesBothEnds() {
        assertEquals(List.of(new Root(-1, 0), new Root(-0.5, 0), new Root(0, 0), new Root(0.5, 0), new Root(1, 0)),
                pattern(Kind.LINE).places(5));
        assertEquals(List.of(new Root(1, 0), new Root(1, 4)),
                pattern(Kind.LINE, Field.CENTER_RE, 1, Field.CENTER_IM, 2, Field.LENGTH, 4, Field.ANGLE, 90).places(2));
        assertEquals(List.of(new Root(1, 2)),
                pattern(Kind.LINE, Field.CENTER_RE, 1, Field.CENTER_IM, 2, Field.ANGLE, 30).places(1));
    }

    @Test
    void aGridIsFilledRowByRowWithTheLastOneCentered() {
        assertEquals(List.of(new Root(-0.5, 0.5), new Root(0, 0.5), new Root(0.5, 0.5),
                        new Root(-0.5, 0), new Root(0, 0), new Root(0.5, 0),
                        new Root(-0.25, -0.5), new Root(0.25, -0.5)),
                pattern(Kind.GRID).places(8));
        assertEquals(List.of(new Root(0, 0)), pattern(Kind.GRID).places(1));
        assertEquals(List.of(new Root(-0.5, 0), new Root(0.5, 0)),
                pattern(Kind.GRID, Field.DISTANCE, 1, Field.COLUMNS, 64).places(2), "more columns than roots");
        assertEquals(List.of(new Root(0, 1), new Root(0, 0), new Root(0, -1)),
                pattern(Kind.GRID, Field.DISTANCE, 1, Field.COLUMNS, 1).places(3));
    }

    @Test
    void aGridTurnsCounterclockwise() {
        assertEquals(List.of(new Root(-0.5, -0.5), new Root(-0.5, 0.5), new Root(0.5, -0.5), new Root(0.5, 0.5)),
                pattern(Kind.GRID, Field.DISTANCE, 1, Field.COLUMNS, 2, Field.ANGLE, 90).places(4));
    }

    @Test
    void aSpiralGoesFromTheCenterToTheOuterRadius() {
        List<Root> places = pattern(Kind.SPIRAL, Field.RADIUS, 3).places(20);
        assertEquals(new Root(0, 0), places.getFirst());
        assertEquals(new Root(3, 0), places.getLast(), "after two whole turns");
        for (int i = 1; i < places.size(); i++) {
            assertTrue(radius(places.get(i)) > radius(places.get(i - 1)));
        }
        assertTrue(places.get(1).im() > 0, "counterclockwise");
        assertEquals(new Root(0, -1), pattern(Kind.SPIRAL, Field.TURNS, 0.5, Field.FIRST_ANGLE, 90).places(2).getLast());
        assertEquals(List.of(new Root(0, 0)), pattern(Kind.SPIRAL).places(1));
    }

    /** Measured along the curve, with many small straight pieces. */
    @Test
    void neighborsOnASpiralAreEquallyFarApartAlongIt() {
        for (double turns : new double[]{0.01, 1, 2.5, 20}) {
            List<Root> places = pattern(Kind.SPIRAL, Field.TURNS, turns).places(9);
            double end = 2 * Math.PI * turns;
            int pieces = 400_000;
            double[] reached = new double[places.size()];
            double length = 0;
            int next = 1;
            Root before = places.getFirst();
            for (int i = 1; i <= pieces; i++) {
                double part = (double) i / pieces;
                Root now = new Root(part * Math.cos(part * end), part * Math.sin(part * end));
                length += distance(before, now);
                before = now;
                if (next < places.size() - 1 && part >= radius(places.get(next))) {
                    assertEquals(0, distance(now, places.get(next)), 1e-3, "on the curve");
                    reached[next++] = length;
                }
            }
            reached[places.size() - 1] = length;
            for (int i = 1; i < reached.length; i++) {
                assertEquals(length / 8, reached[i] - reached[i - 1], 1e-3 * length, turns + " turns");
            }
        }
    }

    @Test
    void placesAreRoundedToWhatIsMeant() {
        for (int count : new int[]{4, 8, 12}) {
            for (Root place : pattern(Kind.CIRCLE).places(count)) {
                for (double value : new double[]{place.re(), place.im()}) {
                    assertTrue(value == 0 || Math.abs(value) > 0.1, "not almost 0: " + value);
                    assertFalse(Double.toString(value).equals("-0.0"));
                }
            }
        }
        assertEquals(0.5, pattern(Kind.CIRCLE).places(6).get(1).re());
        assertEquals(0.3, pattern(Kind.CIRCLE, Field.CENTER_RE, 0.1, Field.RADIUS, 0.2).places(1).getFirst().re());
    }

    /** Rounding more than the errors of the calculation would show in the polynomial. */
    @Test
    void rootsOnACircleGiveAPolynomialWithOnlyTwoTerms() {
        for (int count = 2; count <= MAX; count++) {
            for (double radius : new double[]{1, 0.3, 2, 7}) {
                for (double angle : new double[]{0, 10, 45, 90, 123.4}) {
                    RootPattern circle = pattern(Kind.CIRCLE, Field.RADIUS, radius, Field.FIRST_ANGLE, angle);
                    Complex[] coefficients = coefficients(circle.places(count));
                    for (int i = 1; i < count; i++) {
                        assertTrue(coefficients[i].getReal() == 0 && coefficients[i].getImaginary() == 0,
                                count + " roots, power " + i + ", " + circle);
                    }
                }
            }
            Complex last = coefficients(pattern(Kind.CIRCLE).places(count))[0];
            assertEquals(-1, last.getReal(), 1e-13);
            assertEquals(0, last.getImaginary());
        }
        assertEquals("z³ − 1", PolynomialSection.describe(RootList.of(pattern(Kind.CIRCLE).places(3))));
        assertEquals("z⁶⁴ − 1", PolynomialSection.describe(RootList.of(pattern(Kind.CIRCLE).places(MAX))));
    }

    private static Complex[] coefficients(List<Root> roots) {
        return ComplexPolynomial.createFromRoots(roots.stream().map(root -> new Complex(root.re(), root.im()))
                .toArray(Complex[]::new)).getCoefficients();
    }

    @Test
    void nothingIsAlmostZero() {
        for (Kind kind : Kind.values()) {
            for (double size : new double[]{0.1, 0.3, 1, Math.sqrt(2), 7, 1e6}) {
                for (double angle : new double[]{0, 15, 30, 45, 60, 82.8, 90, 135, 180, 270, 345, -45, 720}) {
                    for (double turns : new double[]{0.25, 2, 20.5, 1000}) {
                        RootPattern pattern = pattern(kind, kind.fields().getFirst(), size, Field.FIRST_ANGLE, angle, Field.ANGLE, angle,
                                Field.TURNS, turns, Field.RINGS, 3, Field.COLUMNS, 8);
                        for (int count = 1; count <= MAX; count++) {
                            for (Root place : pattern.places(count)) {
                                assertNotAlmostZero(place.re() / size, pattern);
                                assertNotAlmostZero(place.im() / size, pattern);
                            }
                            // The outermost root of a circle, moved back to 0.
                            Root shifted = pattern.with(Field.CENTER_RE, -size).places(count).getFirst();
                            if (kind == Kind.CIRCLE && angle % 360 == 0) {
                                assertEquals(new Root(0, 0), shifted);
                            }
                        }
                    }
                }
            }
        }
    }

    private static void assertNotAlmostZero(double value, RootPattern pattern) {
        assertTrue(value == 0 || Math.abs(value) > 1e-9, () -> value + " in " + pattern);
    }

    /** What was typed is not rounded, however large the pattern is. */
    @Test
    void theCenterStaysExact() {
        double center = 0.12345678901234567;
        assertEquals(new Root(center, center), pattern(Kind.LINE, Field.CENTER_RE, center, Field.CENTER_IM, center,
                Field.LENGTH, 1000).places(1).getFirst());
    }

    @ParameterizedTest
    @EnumSource
    void tinyAndHugeSizesKeepTheShape(Kind kind) {
        Field size = kind.fields().getFirst();
        List<Root> normal = RootPattern.of(kind).with(size, 1).places(7);
        for (double scale : new double[]{1e-300, 1e-12, 1e6}) {
            List<Root> scaled = RootPattern.of(kind).with(size, scale).places(7);
            for (int i = 0; i < normal.size(); i++) {
                assertEquals(normal.get(i).re(), scaled.get(i).re() / scale, 1e-11);
                assertEquals(normal.get(i).im(), scaled.get(i).im() / scale, 1e-11);
            }
        }
    }

    /** Whoever uses them has to refuse such places, so they have to be numbers. */
    @ParameterizedTest
    @EnumSource
    void theLargestNumbersGivePlacesOutsideTheRange(Kind kind) {
        for (int count : new int[]{2, 7, MAX}) {
            RootPattern huge = RootPattern.of(kind).with(kind.fields().getFirst(), Double.MAX_VALUE);
            assertTrue(huge.places(count).stream().anyMatch(place -> Math.hypot(place.re(), place.im()) > 2e9));
        }
        assertEquals(1, RootPattern.of(kind).with(kind.fields().getFirst(), Double.MIN_VALUE).places(1).size());
    }

    @Test
    void anyAngleIsAllowed() {
        assertEquals(pattern(Kind.CIRCLE, Field.FIRST_ANGLE, 90).places(5),
                pattern(Kind.CIRCLE, Field.FIRST_ANGLE, 360e6 + 90).places(5));
        assertEquals(new Root(0, -1), pattern(Kind.CIRCLE, Field.FIRST_ANGLE, -90).places(3).getFirst());
    }

    @Test
    void refusesValuesWithoutAMeaning() {
        IntStream.of(1, 64).forEach(count -> assertTrue(Field.COLUMNS.allows(count) && Field.RINGS.allows(count)));
        for (double count : new double[]{0, -1, 1.5, 65}) {
            assertFalse(Field.COLUMNS.allows(count) || Field.RINGS.allows(count));
        }
        for (Field size : List.of(Field.RADIUS, Field.LENGTH, Field.DISTANCE, Field.TURNS)) {
            assertFalse(size.allows(0) || size.allows(-1) || size.allows(Double.NaN));
            assertThrows(IllegalArgumentException.class, () -> pattern(Kind.CIRCLE, size, 0));
        }
    }
}
