package lu.unreal.fractals.app;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PolarPointTest {

    /** Relative to the distance. What is shown must lead back at least this close. */
    private static final double CLOSE = 1e-14;

    private static void assertPolar(double distance, double degrees, double re, double im) {
        assertEquals(new PolarPoint(distance, degrees), PolarPoint.of(re, im));
    }

    @Test
    void showsTheNumbersThatAreMeant() {
        double diagonal = Math.sqrt(0.5);
        assertPolar(1, 45, 0.7071067811865476, 0.7071067811865476);
        assertPolar(1, 45, 0.7071067811865475, 0.7071067811865476);
        assertPolar(1, 135, -diagonal, diagonal);
        assertPolar(1, -45, diagonal, -diagonal);
        assertPolar(1, 0, 1, 0);
        assertPolar(1, 90, 0, 1);
        assertPolar(1, 180, -1, 0);
        assertPolar(1, -90, 0, -1);
        assertPolar(1, 120, -0.5, Math.sqrt(0.75));
        assertPolar(5, 53.130102354156, 3, 4);
    }

    @Test
    void minusZeroIsZero() {
        assertPolar(1, 180, -1, -0.0);
        assertPolar(1, 0, 1, -0.0);
        assertPolar(0, 0, -0.0, -0.0);
    }

    @Test
    void theAngleAtZeroIsZero() {
        assertPolar(0, 0, 0, 0);
    }

    @Test
    void anglesAreWithinHalfATurn() {
        double[][] wantedAndTyped = {{180, 180}, {180, -180}, {-179, 181}, {-90, 270}, {0, 360}, {0.1, 360.1}, {-0.1, 359.9},
                {40, 400}, {-40, -400}, {90, 360e6 + 90}, {-60, -60}, {0, -0.0}, {0, -720}};
        for (double[] each : wantedAndTyped) {
            assertEquals(each[0], new PolarPoint(1, each[1]).degrees());
        }
        assertTrue(Math.abs(new PolarPoint(1, 1e300).degrees()) <= 180);
    }

    @Test
    void typedNumbersGiveCleanPositions() {
        assertEquals(new Offset(0, 1), new PolarPoint(1, 90).toOffset());
        assertEquals(new Offset(-2.5, 0), new PolarPoint(2.5, 180).toOffset());
        assertEquals(0.5, new PolarPoint(1, 60).toOffset().x());
        assertEquals(1.0, new PolarPoint(2, 150).toOffset().y());
        assertEquals(new Offset(0, 1.23456789012345), new PolarPoint(1.23456789012345, 90).toOffset());
        assertEquals(new Offset(0, 0), new PolarPoint(0, 77).toOffset());
    }

    @Test
    void whatWasTypedIsShownAgain() {
        Random random = new Random(1);
        for (int exponent : new int[]{-300, -12, -6, -3, 0, 5}) {
            for (int i = 0; i < 20_000; i++) {
                PolarPoint typed = new PolarPoint(Double.parseDouble(1 + random.nextInt(99_999) + "e" + exponent),
                        random.nextInt(360_000) / 1000.0);
                Offset offset = typed.toOffset();
                assertEquals(typed, PolarPoint.of(offset.x(), offset.y()));
            }
        }
    }

    /** Whatever the position is, the numbers shown lead back to it. */
    @Test
    void noRealDifferenceIsHidden() {
        Random random = new Random(2);
        for (int i = 0; i < 100_000; i++) {
            double scale = Math.pow(10, random.nextInt(20) - 11);
            double re = (random.nextDouble() - 0.5) * scale;
            double im = (random.nextDouble() - 0.5) * scale * (i % 3 == 0 ? 1e-9 : 1);
            assertLeadsBack(re, im);
        }
        for (double difference : new double[]{1e-10, 1e-12, 3e-13, 1e-13, 3e-14}) {
            assertLeadsBack(1 + difference, 0);
            assertLeadsBack(-1, -difference);
            assertLeadsBack(Math.sqrt(0.5) + difference, Math.sqrt(0.5));
            assertNotEquals(new PolarPoint(1, 0), PolarPoint.of(1, difference));
            assertNotEquals(new PolarPoint(1, 0), PolarPoint.of(1 + difference, 0));
        }
    }

    private static void assertLeadsBack(double re, double im) {
        Offset back = PolarPoint.of(re, im).toOffset();
        assertTrue(Math.hypot(back.x() - re, back.y() - im) <= CLOSE * Math.hypot(re, im), re + ", " + im + " -> " + back);
    }

    @Test
    void theTextHasTheDigitsThatMakeADifference() {
        assertEquals("1.235 ∠ 45.7°", new PolarPoint(1.23456, 45.678).text(0.005));
        assertEquals("1.2346 ∠ 45.678°", new PolarPoint(1.23456, 45.678).text(0.0001));
        assertEquals("1235 ∠ 46°", new PolarPoint(1234.56, 45.678).text(30));
        assertEquals("1.00 ∠ 180.0°", new PolarPoint(1, -179.99).text(0.01));
        assertEquals("0.00 ∠ 0°", new PolarPoint(0, 0).text(0.01));
    }

    @Test
    void theShortTextHasFewDigits() {
        assertEquals(List.of("1.00 ∠ 180.0°", "0.71 ∠ -45.0°", "0.00 ∠ 0.0°"), List.of(PolarPoint.of(-1, 0).brief(),
                PolarPoint.of(0.5, -0.5).brief(), PolarPoint.of(0, 0).brief()));
        assertEquals("1.00 ∠ 180.0°", new PolarPoint(1, -179.98).brief());
        assertEquals("1.00 ∠ 0.0°", new PolarPoint(1, -0.04).brief());
    }
}
