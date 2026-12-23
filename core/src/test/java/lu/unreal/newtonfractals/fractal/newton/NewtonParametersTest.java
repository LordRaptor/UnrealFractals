package lu.unreal.newtonfractals.fractal.newton;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class NewtonParametersTest {

    private static final Root ONE = new Root(1, 0);
    private static final Root MINUS_ONE = new Root(-1, 0);
    private static final Root ZERO = new Root(0, 0);

    @Test
    void acceptsZeroTo64Roots() {
        assertEquals(0, withRoots(List.of()).roots().size());
        assertEquals(64, withRoots(Collections.nCopies(64, ONE)).roots().size());
        assertThrows(IllegalArgumentException.class, () -> withRoots(Collections.nCopies(65, ONE)));
    }

    @ParameterizedTest
    @CsvSource({"1, 0, 1, 1e-6", "1, 0, 65535, 1e-6", "0, 0, 10, 1e-15", "-2, 3, 10, 1"})
    void acceptsValuesWithinLimits(double aRe, double aIm, int limit, double epsilon) {
        assertEquals(limit, new NewtonParameters(List.of(ONE), aRe, aIm, limit, epsilon).iterationLimit());
    }

    @ParameterizedTest
    @CsvSource({
            "1, 0, 0, 1e-6",
            "1, 0, 65536, 1e-6",
            "1, 0, 10, 0",
            "1, 0, 10, 9e-16",
            "1, 0, 10, 1.1",
            "1, 0, 10, NaN",
            "NaN, 0, 10, 1e-6",
            "1, Infinity, 10, 1e-6"})
    void rejectsValuesOutsideLimits(double aRe, double aIm, int limit, double epsilon) {
        assertThrows(IllegalArgumentException.class,
                () -> new NewtonParameters(List.of(ONE), aRe, aIm, limit, epsilon));
    }

    @Test
    void rejectsNonFiniteRoots() {
        assertThrows(IllegalArgumentException.class, () -> new Root(Double.NaN, 0));
        assertThrows(IllegalArgumentException.class, () -> new Root(0, Double.POSITIVE_INFINITY));
    }

    @Test
    void doesNotChangeWithTheListPassedIn() {
        var roots = new ArrayList<>(List.of(ONE));
        var parameters = withRoots(roots);
        roots.add(MINUS_ONE);
        assertEquals(List.of(ONE), parameters.roots());
    }

    // The reference implementation, checked against results that can be worked out by hand.

    @Test
    void referenceFindsCriticalPoint() {
        var outcome = ReferenceNewton.iterate(withRoots(List.of(ONE, MINUS_ONE)), 0, 0);
        assertEquals(-2, outcome.root());
        assertEquals(0, outcome.iterations());
    }

    @Test
    void referenceNeedsNoStepsOnARoot() {
        var outcome = ReferenceNewton.iterate(withRoots(List.of(ONE, MINUS_ONE)), 1, 0);
        assertEquals(0, outcome.root());
        assertEquals(0, outcome.iterations());
    }

    @Test
    void referenceSolvesTripleRootInOneStep() {
        // p / p' = z / 3, so A = 3 lands on the root at once.
        var parameters = new NewtonParameters(List.of(ZERO, ZERO, ZERO), 3, 0, 100, 1e-6);
        var outcome = ReferenceNewton.iterate(parameters, 1, 0);
        assertEquals(0, outcome.root());
        assertEquals(1, outcome.iterations());
    }

    @Test
    void referenceHalvesDistanceForHalfA() {
        // p / p' = z, so every step halves z: 1, 0.5, 0.25, 0.125, 0.0625.
        var outcome = ReferenceNewton.iterate(new NewtonParameters(List.of(ZERO), 0.5, 0, 100, 0.1), 1, 0);
        assertEquals(0, outcome.root());
        assertEquals(4, outcome.iterations());
        assertEquals(0.0625, outcome.re(), 1e-15);
        assertEquals(0, outcome.im());
    }

    @Test
    void referenceStopsAtLimit() {
        var outcome = ReferenceNewton.iterate(new NewtonParameters(List.of(ZERO), 0.5, 0, 3, 0.1), 1, 0);
        assertEquals(-1, outcome.root());
        assertEquals(3, outcome.iterations());
    }

    private static NewtonParameters withRoots(List<Root> roots) {
        return new NewtonParameters(roots, 1, 0, 100, NewtonParameters.DEFAULT_EPSILON);
    }
}
