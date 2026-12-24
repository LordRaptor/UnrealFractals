package lu.unreal.fractals.fractal.newton;

import lu.unreal.fractals.math.Complex;
import lu.unreal.fractals.math.ComplexMath;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CriticalPointTest {

    private static CriticalPoint of(List<Root> roots, int index, double aRe, double aIm) {
        return new NovaMapFormula(new NewtonFormula(roots, aRe, aIm, 1e-6), new NovaStart.AtRoot(index)).startPoint();
    }

    private static void assertAtTheRoot(CriticalPoint point, Root root, boolean isFound) {
        assertEquals(new CriticalPoint(root.re(), root.im(), isFound), point);
    }

    @Test
    void withA1ItIsTheRoot() {
        for (int i = 0; i < 3; i++) {
            assertAtTheRoot(of(Samples.THREE_ROOTS, i, 1, 0), Samples.THREE_ROOTS.get(i), true);
        }
    }

    /** For z^3 - 1 it is where z^3 = 2 A / (3 - A). */
    @ParameterizedTest
    @CsvSource({"0.5, 0", "0.01, 0", "1.5, 0", "2.9, 0", "0.8, 0.45", "1, 3", "-2, 0.5", "-2, -0.5", "5, 0.1", "1000, 1000",
            "1.0000001, 0"})
    void followsTheKnownWayForThreeRootsOfUnity(double aRe, double aIm) {
        Complex expected = new Complex(0, 0);
        ComplexMath.divide(new Complex(2 * aRe, 2 * aIm), new Complex(3 - aRe, -aIm), expected);
        ComplexMath.pow(expected, 1.0 / 3, expected);
        CriticalPoint first = of(Samples.THREE_ROOTS, 0, aRe, aIm);
        assertTrue(first.isFound());
        assertEquals(expected.getReal(), first.re(), 1e-9 * expected.abs());
        assertEquals(expected.getImaginary(), first.im(), 1e-9 * expected.abs());
        CriticalPoint second = of(Samples.THREE_ROOTS, 1, aRe, aIm);
        assertEquals(-0.5 * first.re() - Math.sqrt(0.75) * first.im(), second.re(), 1e-9 * expected.abs());
        assertEquals(Math.sqrt(0.75) * first.re() - 0.5 * first.im(), second.im(), 1e-9 * expected.abs());
    }

    /** Against a simple way that goes in many tiny steps, and the derivative itself. */
    @Test
    void followsTheWayForAnyRoots() {
        Random random = new Random(7);
        int found = 0;
        for (int i = 0; i < 200; i++) {
            List<Root> roots = new ArrayList<>();
            for (int k = 0; k < 2 + i % 7; k++) {
                roots.add(new Root(random.nextDouble(-2, 2), random.nextDouble(-2, 2)));
            }
            double aRe = random.nextDouble(-0.5, 2.5);
            double aIm = random.nextDouble(-1.5, 1.5);
            CriticalPoint point = of(roots, 0, aRe, aIm);
            if (!point.isFound()) {
                continue;
            }
            found++;
            assertEquals(0, derivative(roots, aRe, aIm, point.re(), point.im()), 1e-6, "case " + i);
            double[] slow = slowly(roots, aRe, aIm);
            assertEquals(slow[0], point.re(), 1e-3 * (1 + Math.abs(slow[0])), "case " + i);
            assertEquals(slow[1], point.im(), 1e-3 * (1 + Math.abs(slow[1])), "case " + i);
        }
        assertTrue(found >= 195, "found " + found);
    }

    /** The size of the derivative of the step, from differences. */
    private static double derivative(List<Root> roots, double aRe, double aIm, double re, double im) {
        double h = 1e-5;
        double[] right = step(roots, aRe, aIm, re + h, im);
        double[] left = step(roots, aRe, aIm, re - h, im);
        return Math.hypot(right[0] - left[0], right[1] - left[1]) / (2 * h) < 1e-4 ? 0 : 1;
    }

    private static double[] step(List<Root> roots, double aRe, double aIm, double re, double im) {
        double[] s = sums(roots, re, im);
        double square = s[0] * s[0] + s[1] * s[1];
        double qRe = s[0] / square;
        double qIm = -s[1] / square;
        return new double[]{re - (aRe * qRe - aIm * qIm), im - (aRe * qIm + aIm * qRe)};
    }

    /** The sums of 1 / (z - r) and of its square. */
    private static double[] sums(List<Root> roots, double re, double im) {
        double[] sums = new double[4];
        for (Root root : roots) {
            double uRe = re - root.re();
            double uIm = im - root.im();
            double square = uRe * uRe + uIm * uIm;
            double wRe = uRe / square;
            double wIm = -uIm / square;
            sums[0] += wRe;
            sums[1] += wIm;
            sums[2] += wRe * wRe - wIm * wIm;
            sums[3] += 2 * wRe * wIm;
        }
        return sums;
    }

    /** A critical point is where A = S1^2 / S2. Follows that with Newton's method, whose derivative comes from differences. */
    private static double[] slowly(List<Root> roots, double aRe, double aIm) {
        int steps = 100_000;
        double[] t = sums(roots.subList(1, roots.size()), roots.getFirst().re(), roots.getFirst().im());
        // For a tiny change d of A, the point moves away from the root by d / (2 * T1).
        double square = 2 * (t[0] * t[0] + t[1] * t[1]);
        double dRe = (aRe - 1) / steps;
        double dIm = aIm / steps;
        double re = roots.getFirst().re() + (dRe * t[0] + dIm * t[1]) / square;
        double im = roots.getFirst().im() + (dIm * t[0] - dRe * t[1]) / square;
        for (int i = 1; i <= steps; i++) {
            double wantedRe = 1 + i * dRe;
            double wantedIm = i * dIm;
            for (int k = 0; k < 2; k++) {
                double h = 1e-7;
                double[] here = factor(roots, re, im);
                double[] right = factor(roots, re + h, im);
                double slopeRe = (right[0] - here[0]) / h;
                double slopeIm = (right[1] - here[1]) / h;
                double missingRe = wantedRe - here[0];
                double missingIm = wantedIm - here[1];
                double size = slopeRe * slopeRe + slopeIm * slopeIm;
                re += (missingRe * slopeRe + missingIm * slopeIm) / size;
                im += (missingIm * slopeRe - missingRe * slopeIm) / size;
            }
        }
        return new double[]{re, im};
    }

    private static double[] factor(List<Root> roots, double re, double im) {
        double[] s = sums(roots, re, im);
        double topRe = s[0] * s[0] - s[1] * s[1];
        double topIm = 2 * s[0] * s[1];
        double square = s[2] * s[2] + s[3] * s[3];
        return new double[]{(topRe * s[2] + topIm * s[3]) / square, (topIm * s[2] - topRe * s[3]) / square};
    }

    /** Dragging A moves the point, and never makes it jump unless it passes one of the few places where two points meet. */
    @Test
    void movesSmoothlyWithA() {
        CriticalPoint before = of(Samples.THREE_ROOTS, 0, 2, 0);
        for (int i = 1; i <= 400; i++) {
            double angle = i * Math.PI / 200;
            CriticalPoint now = of(Samples.THREE_ROOTS, 0, 1 + Math.cos(angle) * 0.99, Math.sin(angle) * 0.99);
            assertTrue(now.isFound());
            if (i > 1) {
                assertTrue(Math.hypot(now.re() - before.re(), now.im() - before.im()) < 0.12, "at " + i);
            }
            before = now;
        }
    }

    @Test
    void staysAtTheRootWhereThereIsNoWay() {
        List<Root> repeated = List.of(new Root(1, 0), new Root(1, 0), new Root(-1, 0.5));
        assertAtTheRoot(of(repeated, 0, 1, 0), repeated.getFirst(), false);
        assertAtTheRoot(of(repeated, 1, 0.8, 0.1), repeated.getFirst(), false);
        assertTrue(of(repeated, 2, 0.8, 0.1).isFound(), "the third is a simple one");
        List<Root> inARow = List.of(new Root(0, 0), new Root(1, 0), new Root(-1, 0));
        assertAtTheRoot(of(inARow, 0, 0.8, 0), inARow.getFirst(), false); // two points meet at the start
        assertTrue(of(inARow, 0, 1, 0).isFound());
        assertTrue(of(inARow, 1, 0.8, 0).isFound());
        List<Root> single = List.of(new Root(2, 1));
        assertAtTheRoot(of(single, 0, 0.8, 0), single.getFirst(), false); // the step is linear
        // On the way to A = 3 it moves to infinity, and at A = 0 all three meet.
        for (double a : new double[]{3, 4, 0, -1}) {
            assertAtTheRoot(of(Samples.THREE_ROOTS, 0, a, 0), Samples.THREE_ROOTS.getFirst(), false);
        }
    }

    @Test
    void isFastEnoughForDraggingWithManyRoots() {
        Random random = new Random(3);
        List<Root> roots = new ArrayList<>();
        for (int k = 0; k < NewtonParameters.MAX_ROOTS; k++) {
            roots.add(new Root(random.nextDouble(-2, 2), random.nextDouble(-2, 2)));
        }
        for (int i = 0; i < roots.size(); i++) {
            CriticalPoint.Path path = new CriticalPoint.Path(roots, i);
            path.follow(-1 - 1, 0.3);
            assertTrue(path.evaluations() <= 1000, "root " + i + ": " + path.evaluations());
        }
    }

    @Test
    void aChosenPlaceIsUsedAsItIs() {
        NewtonFormula newton = new NewtonFormula(Samples.THREE_ROOTS, 0.5, 0, 1e-6);
        assertEquals(new CriticalPoint(0.25, -3, true), new NovaMapFormula(newton, new NovaStart.At(0.25, -3)).startPoint());
        assertFalse(new NovaStart.At(0, 0).equals(new NovaStart.AtRoot(0)));
        assertEquals(new NovaStart.At(0, 0), new NovaStart.At(-0.0, -0.0));
    }
}
