package lu.unreal.newtonfractals.math;

import org.junit.jupiter.api.Test;

import java.util.Locale;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PolynomialTextTest {

    private static final double HALF_ROOT_3 = Math.sqrt(0.75);

    @Test
    void keepsAConstantTermOfOne() {
        assertEquals("z² + 1", fromRoots(0, 1, 0, -1));
        assertEquals("1", coefficients(1, 0));
    }

    @Test
    void showsRootsAtZeroAsPlainPowers() {
        assertEquals("z", fromRoots(0, 0));
        assertEquals("z", fromRoots(-0.0, -0.0));
        assertEquals("z²", fromRoots(0, 0, 0, 0));
        assertEquals("z² − z", fromRoots(0, 0, 1, 0));
    }

    @Test
    void writesOneSignAndNoFactorOfOne() {
        assertEquals("z² − 3z + 2", fromRoots(1, 0, 2, 0));
        assertEquals("−z² − z − 1", coefficients(-1, 0, -1, 0, -1, 0));
        assertEquals("z − 1", fromRoots(1, 0));
    }

    @Test
    void writesComplexCoefficientsWithTheSignInFront() {
        assertEquals("z² − (1 + 2i)z + 3i", coefficients(0, 3, -1, -2, 1, 0));
        assertEquals("z² − (1 − 2i)z − 3i", coefficients(0, -3, -1, 2, 1, 0));
        assertEquals("z² + (1 − 2i)z + 1 + 2i", coefficients(1, 2, 1, -2, 1, 0));
        assertEquals("z² − iz + i", coefficients(0, 1, 0, -1, 1, 0));
        assertEquals("z − 2 − 3i", fromRoots(2, 3));
        assertEquals("(2 + i)z", coefficients(0, 0, 2, 1));
        assertEquals("−(2 + i)z", coefficients(0, 0, -2, -1));
    }

    @Test
    void leavesOutRoundingErrorsButKeepsSmallCoefficients() {
        assertEquals("z³ − 1", fromRoots(1, 0, -0.5, HALF_ROOT_3, -0.5, -HALF_ROOT_3));
        double[] unitRoots = IntStream.range(0, 64).boxed().flatMapToDouble(k -> java.util.stream.DoubleStream.of(
                Math.cos(2 * Math.PI * k / 64), Math.sin(2 * Math.PI * k / 64))).toArray();
        assertEquals("z⁶⁴ − 1", fromRoots(unitRoots));
        assertEquals("z − 1.5·10⁻⁸", fromRoots(1.5e-8, 0));
        assertEquals("z² − 10⁻¹²", fromRoots(1e-6, 0, -1e-6, 0));
        assertEquals("z − 1 + 10⁻⁹i", fromRoots(1, -1e-9));
    }

    @Test
    void showsFiveSignificantDigits() {
        assertEquals("z − 0.12346", fromRoots(0.123456789, 0));
        assertEquals("z − 12.346", fromRoots(12.3456789, 0));
        assertEquals("z − 123457", fromRoots(123456.789, 0));
        assertEquals("z − 1.2346·10⁷", fromRoots(12345678.9, 0));
        assertEquals("z − 1", fromRoots(0.9999999, 0));
        assertEquals("z² − z", coefficients(0, 0, -0.9999999, 0, 1, 0));
        assertEquals("z − 0.001", fromRoots(0.001, 0));
        assertEquals("z − 10⁶", fromRoots(999999.9, 0));
    }

    @Test
    void doesNotDependOnTheLanguageOfTheComputer() {
        Locale before = Locale.getDefault();
        try {
            Locale.setDefault(Locale.GERMANY);
            assertEquals("z − 0.5", fromRoots(0.5, 0));
            assertEquals("(0.5 + 1.25i)", new Complex(0.5, 1.25).toString());
            Locale.setDefault(Locale.forLanguageTag("ar-EG-u-nu-arab"));
            assertEquals("z² − 0.5z", fromRoots(0.5, 0, 0, 0));
        } finally {
            Locale.setDefault(before);
        }
    }

    @Test
    void neverFails() {
        assertEquals("0", coefficients(0, 0));
        assertEquals("0", coefficients());
        ComplexPolynomial huge = ComplexPolynomial.createFromRoots(IntStream.range(0, 64)
                .mapToObj(k -> new Complex(1e9, -1e9 * k)).toArray(Complex[]::new));
        assertFalse(huge.isFinite());
        assertFalse(huge.toString().isEmpty());
        assertTrue(ComplexPolynomial.createFromRoots(Complex.ONE).isFinite());
    }

    private static String fromRoots(double... parts) {
        return ComplexPolynomial.createFromRoots(complex(parts)).toString();
    }

    private static String coefficients(double... parts) {
        return new ComplexPolynomial(complex(parts)).toString();
    }

    private static Complex[] complex(double... parts) {
        return IntStream.range(0, parts.length / 2).mapToObj(i -> new Complex(parts[2 * i], parts[2 * i + 1]))
                .toArray(Complex[]::new);
    }
}
