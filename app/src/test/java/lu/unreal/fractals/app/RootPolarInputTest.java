package lu.unreal.fractals.app;

import lu.unreal.fractals.fractal.newton.Root;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Typing the distance and the angle of a root, without a window. */
class RootPolarInputTest {

    private final RootPolarInput input = new RootPolarInput();
    /** Where the model has the root. */
    private Root position;

    private void moveTo(double re, double im) {
        position = new Root(re, im);
        input.show(position);
    }

    /** The model tells its views during the change. */
    private boolean accept(Root moved) {
        moveTo(moved.re(), moved.im());
        return true;
    }

    private void typeDistance(double distance) {
        assertTrue(input.type(new PolarPoint(distance, input.shown().degrees()), List.of(), this::accept));
    }

    private void typeAngle(double degrees) {
        assertTrue(input.type(new PolarPoint(input.shown().distance(), degrees), List.of(), this::accept));
    }

    @Test
    void theOtherNumberStaysExactly() {
        moveTo(0.3, 0.123456789);
        double distance = input.shown().distance();
        for (int i = 0; i < 1000; i++) {
            typeAngle(i * 37.123);
            assertEquals(distance, input.shown().distance());
        }
        typeAngle(12.34567890123456);
        for (int i = 1; i < 1000; i++) {
            typeDistance(i / 7.0);
            assertEquals(12.34567890123456, input.shown().degrees());
        }
    }

    /** In the last digit too, or there would be something to undo. */
    @Test
    void typingTheOldValueAgainGivesTheOldPosition() {
        for (Root start : new Root[]{new Root(0.7071067811865475, 0.7071067811865476), new Root(-0.5, Math.sqrt(0.75)),
                new Root(0.123, -4.56)}) {
            moveTo(start.re(), start.im());
            PolarPoint shown = input.shown();
            typeAngle(1);
            typeAngle(12);
            typeAngle(shown.degrees());
            assertEquals(start, position);
            typeDistance(7);
            typeDistance(shown.distance());
            assertEquals(start, position);
        }
    }

    @Test
    void anAngleAtZeroIsRememberedUntilTheDistanceIsTyped() {
        moveTo(0, 0);
        typeAngle(30);
        assertEquals(new Root(0, 0), position);
        assertEquals(new PolarPoint(0, 30), input.shown());
        input.show(position);
        typeDistance(2);
        assertEquals(1.0, position.im());
        assertEquals(new PolarPoint(2, 30), input.shown());
    }

    /** As when typing 0.5, which begins with 0. */
    @Test
    void theAngleSurvivesADistanceOfZero() {
        moveTo(0, 3);
        typeDistance(0);
        assertEquals(new Root(0, 0), position);
        typeDistance(0.5);
        assertEquals(new Root(0, 0.5), position);
    }

    @Test
    void anAngleAtZeroIsForgottenWhenTheRootMovesInAnotherWay() {
        moveTo(0, 0);
        typeAngle(30);
        moveTo(1, 0);
        moveTo(0, 0);
        assertEquals(new PolarPoint(0, 0), input.shown());
    }

    /** Otherwise nobody could see why they are not at the same place. */
    @Test
    void theNumbersOfAnotherRootLeadToExactlyItsPosition() {
        Random random = new Random(3);
        for (int i = 0; i < 20_000; i++) {
            Root place = i % 2 == 0 ? new Root(random.nextInt(2000) / 1000.0 - 1, random.nextInt(2000) / 1000.0 - 1)
                    : new Root(random.nextDouble() - 0.5, random.nextDouble() - 0.5);
            RootPolarInput other = new RootPolarInput();
            other.show(place);
            moveTo(3, 4);
            PolarPoint wanted = other.shown();
            assertTrue(input.type(new PolarPoint(wanted.distance(), 7), List.of(other), this::accept));
            assertTrue(input.type(new PolarPoint(input.shown().distance(), wanted.degrees()), List.of(other), this::accept));
            assertEquals(place, position);
            assertEquals(wanted, input.shown());
            typeAngle(7);
            assertEquals(wanted.distance(), input.shown().distance());
        }
    }

    /** Or typing them again would leave something to undo. */
    @Test
    void itsOwnOldNumbersComeFirst() {
        RootPolarInput other = new RootPolarInput();
        other.show(new Root(1, 0));
        moveTo(Math.nextUp(1.0), 0);
        assertEquals(other.shown(), input.shown());
        typeAngle(5);
        assertTrue(input.type(new PolarPoint(1, 0), List.of(other), this::accept));
        assertEquals(Math.nextUp(1.0), position.re());
    }

    @Test
    void anAngleAtZeroNeverChangesThePosition() {
        moveTo(-0.0, -0.0);
        Root before = position;
        typeAngle(30);
        assertEquals(before, position);
        assertEquals(new PolarPoint(0, 30), input.shown());
    }

    @Test
    void whatWasTypedCanBeForgotten() {
        moveTo(0, 0);
        typeAngle(30);
        input.forget();
        assertEquals(new PolarPoint(0, 0), input.shown());
    }

    @Test
    void aRefusedValueChangesNothing() {
        moveTo(0, 2);
        assertFalse(input.type(new PolarPoint(1e300, 90), List.of(), moved -> false));
        assertEquals(new PolarPoint(2, 90), input.shown());
        typeAngle(0);
        assertEquals(new Root(2, 0), position);
    }
}
