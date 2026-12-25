package lu.unreal.fractals.app;

import java.math.BigDecimal;
import java.util.Locale;

/**
 * A point of the complex plane as it is shown and typed in polar coordinates.
 *
 * @param distance from 0, not negative
 * @param degrees  counterclockwise from the direction of the real axis. Every angle can be given, but this is the same one above
 *                 -180 and up to 180
 */
record PolarPoint(double distance, double degrees) {

    private static final BigDecimal TURN = BigDecimal.valueOf(360);
    /** The largest error of a distance, relative to it. Both coordinates can have the {@link Offset#ERROR}. */
    private static final double DISTANCE_ERROR = 2 * Offset.ERROR;
    /** The error of an angle that such a position has, in degrees. */
    private static final double ANGLE_ERROR = 3e-13;

    PolarPoint {
        if (!(distance >= 0)) {
            throw new IllegalArgumentException("Not a distance: " + distance);
        }
        distance += 0.0; // -0.0 becomes 0
        degrees = withinHalfATurn(degrees);
    }

    /** Calculates as on paper, so that 360.1 is 0.1. */
    private static double withinHalfATurn(double degrees) {
        if (degrees > -180 && degrees <= 180) {
            return degrees + 0.0;
        }
        BigDecimal rest = BigDecimal.valueOf(degrees).remainder(TURN);
        double value = rest.doubleValue();
        return (value > 180 ? rest.subtract(TURN) : value <= -180 ? rest.add(TURN) : rest).doubleValue();
    }

    /**
     * With as few digits as possible: apart from an error of the calculation, {@link #toOffset} leads back to this position. The
     * angle of 0 is 0.
     */
    static PolarPoint of(double re, double im) {
        double distance = Math.hypot(re, im);
        if (distance == 0) {
            return new PolarPoint(0, 0);
        }
        return new PolarPoint(shortened(distance, distance, distance * DISTANCE_ERROR),
                shortened(Math.toDegrees(Math.atan2(im, re)), 100, ANGLE_ERROR));
    }

    /** Takes one more digit after the other until the rest is only an error. */
    private static double shortened(double value, double size, double error) {
        int decimals = Offset.decimals(size);
        for (int more = 0; more < 5; more++) {
            double rounded = Offset.round(value, decimals + more);
            if (Math.abs(rounded - value) <= error) {
                return rounded;
            }
        }
        return value;
    }

    /** Where this is, seen from 0. */
    Offset toOffset() {
        return distance == 0 ? new Offset(0, 0) : Offset.polar(distance, degrees).withoutError(distance);
    }

    /** With all digits. */
    @Override
    public String toString() {
        return Numbers.exact(distance) + " ∠ " + Numbers.exact(degrees) + "°";
    }

    /** With just enough digits to tell points at this distance apart. */
    String text(double resolution) {
        double inDegrees = Math.min(1, Math.toDegrees(resolution / distance)); // at 0 all angles are the same
        PolarPoint rounded = new PolarPoint(distance, Offset.round(degrees, Numbers.decimals(inDegrees)));
        return Numbers.text(distance, resolution) + " ∠ " + Numbers.text(rounded.degrees, inDegrees) + "°";
    }

    /** Only to recognize it, where there is little space. */
    String brief() {
        double rounded = withinHalfATurn(Offset.round(degrees, 1)); // -179.98 is shown as 180.0
        return String.format(Locale.ROOT, "%.2f ∠ %.1f°", distance, rounded);
    }
}
