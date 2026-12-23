package lu.unreal.newtonfractals.app;

import java.math.BigDecimal;
import java.util.Locale;
import java.util.OptionalDouble;
import java.util.OptionalInt;
import java.util.regex.Pattern;

/** Numbers as text. Always written with a decimal point, whatever the language of the computer. */
final class Numbers {

    private static final Pattern DECIMAL = Pattern.compile("[+-]?(\\d+\\.?\\d*|\\.\\d+)([eE][+-]?\\d+)?");

    private Numbers() {
    }

    /** Reads a finite number, also with a decimal comma. Empty for anything else, including unfinished input. */
    static OptionalDouble parseDecimal(String text) {
        String normalized = text.strip().replace(',', '.');
        if (!DECIMAL.matcher(normalized).matches()) {
            return OptionalDouble.empty();
        }
        double value = Double.parseDouble(normalized);
        return Double.isFinite(value) ? OptionalDouble.of(value) : OptionalDouble.empty();
    }

    static OptionalInt parseInteger(String text) {
        try {
            return OptionalInt.of(Integer.parseInt(text.strip()));
        } catch (NumberFormatException e) {
            return OptionalInt.empty();
        }
    }

    /** The shortest text that reads back as exactly the same number. */
    static String exact(double value) {
        if (value == 0) {
            return "0";
        }
        double size = Math.abs(value);
        if (size >= 1e-4 && size < 1e7) {
            return BigDecimal.valueOf(value).stripTrailingZeros().toPlainString();
        }
        return Double.toString(value).replace(".0E", "E").replace('E', 'e');
    }

    /** A complex number with just enough decimals to tell points at this distance apart. */
    static String complex(double re, double im, double resolution) {
        int decimals = (int) Math.clamp(Math.ceil(-Math.log10(resolution)), 0, 17);
        String format = "%." + decimals + "f";
        String imaginary = String.format(Locale.ROOT, format, Math.abs(im));
        return withoutNegativeZero(String.format(Locale.ROOT, format, re)) + (im < 0 ? " - " : " + ") + imaginary + "i";
    }

    /** A magnification such as {@code 1x}, {@code 0.25x}, {@code 12.5x} or {@code 3.20e+09x}. */
    static String zoom(double factor) {
        if (factor >= 1e6 || factor < 1e-3) {
            return String.format(Locale.ROOT, "%.2ex", factor);
        }
        double step = Math.pow(10, Math.floor(Math.log10(factor)) - 2);
        double rounded = Math.round(factor / step) * step;
        int decimals = (int) Math.max(0, Math.ceil(-Math.log10(step) - 1e-9));
        BigDecimal value = new BigDecimal(String.format(Locale.ROOT, "%." + decimals + "f", rounded));
        return value.stripTrailingZeros().toPlainString() + "x";
    }

    private static String withoutNegativeZero(String number) {
        return number.matches("-0(\\.0*)?") ? number.substring(1) : number;
    }
}
