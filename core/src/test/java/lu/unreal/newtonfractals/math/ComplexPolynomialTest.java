package lu.unreal.newtonfractals.math;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

public class ComplexPolynomialTest {

    @Test
    public void testCreateFromRoots() {
        ComplexPolynomial polynomial = ComplexPolynomial.createFromRoots(new Complex(1, 0), new Complex(-1, 0));

        System.out.println(polynomial);
        assertEquals(3, polynomial.getCoefficients().length);
        assertEquals(new Complex(-1, 0), polynomial.getCoefficients()[0]);
        assertEquals(new Complex(0, 0), polynomial.getCoefficients()[1]);
        assertEquals(new Complex(1, 0), polynomial.getCoefficients()[2]);
    }

    @Test
    public void testCreateFromRootsSingle() {
        ComplexPolynomial polynomial = ComplexPolynomial.createFromRoots(new Complex(2, 3));

        System.out.println(polynomial);
        assertEquals(2, polynomial.getCoefficients().length);
        assertEquals(new Complex(-2, -3), polynomial.getCoefficients()[0]);
        assertEquals(new Complex(1, 0), polynomial.getCoefficients()[1]);
    }

    @Test
    public void testDerivative() {
        ComplexPolynomial polynomial = new ComplexPolynomial(new Complex(1, 0), new Complex(2, 0), new Complex(3, 0));
        ComplexPolynomial derivative = polynomial.derivative();
        System.out.println(derivative);

        assertEquals(2, derivative.getCoefficients().length);
        assertEquals(new Complex(2, 0), derivative.getCoefficients()[0]);
        assertEquals(new Complex(6, 0), derivative.getCoefficients()[1]);
    }

    @Test
    public void createFromRootsRejectsEmptyInput() {
        var e = assertThrows(IllegalArgumentException.class, () -> ComplexPolynomial.createFromRoots());
        assertEquals("At least 1 root required", e.getMessage());
    }

    @Test
    public void evaluatesAtComplexPoint() {
        // (z - 1)(z - i) at z = 2 + i  ->  (1 + i) * 2 = 2 + 2i
        var p = ComplexPolynomial.createFromRoots(new Complex(1, 0), new Complex(0, 1));
        var out = new Complex(0, 0);
        p.evaluate(new Complex(2, 1), out);
        assertEquals(2.0, out.getReal(), 1e-12);
        assertEquals(2.0, out.getImaginary(), 1e-12);
    }
}
