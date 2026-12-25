package lu.unreal.fractals.app;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** A distance in the complex plane, as the two sides of a right triangle. */
record Offset(double x, double y) {

    /**
     * The largest error of what is calculated here, relative to the length. Nothing is rounded by more than that, because the
     * polynomial would show it.
     */
    static final double ERROR = 2e-15;
    /** If a coordinate is a number with at most this many digits, apart from an error of the calculation, that is meant. */
    static final int DIGITS = 12;

    /** Exact at right angles, however many turns there are. */
    static Offset polar(double radius, double degrees) {
        double withinTurn = degrees % 360;
        int quarters = (int) Math.round(withinTurn / 90);
        double rest = Math.toRadians(withinTurn - quarters * 90);
        double cos = radius * Math.cos(rest);
        double sin = radius * Math.sin(rest);
        return switch (Math.floorMod(quarters, 4)) {
            case 0 -> new Offset(cos, sin);
            case 1 -> new Offset(-sin, cos);
            case 2 -> new Offset(-cos, -sin);
            default -> new Offset(sin, -cos);
        };
    }

    Offset rotated(double degrees) {
        Offset direction = polar(1, degrees);
        return new Offset(x * direction.x - y * direction.y, x * direction.y + y * direction.x);
    }

    /** @param size greater than 0, the number that the digits are counted from */
    Offset withoutError(double size) {
        int decimals = decimals(size);
        double error = ERROR * Math.max(size, Math.hypot(x, y));
        return new Offset(withoutError(x, error, decimals), withoutError(y, error, decimals));
    }

    private static double withoutError(double value, double error, int decimals) {
        double rounded = round(value, decimals);
        return Math.abs(rounded - value) <= error ? rounded : value;
    }

    /** How many decimals a number of this size has if it has {@link #DIGITS} digits. Less than 0 for large ones. */
    static int decimals(double size) {
        return DIGITS - (int) Math.floor(Math.log10(size));
    }

    static double round(double value, int decimals) {
        return BigDecimal.valueOf(value).setScale(decimals, RoundingMode.HALF_EVEN).doubleValue();
    }
}
