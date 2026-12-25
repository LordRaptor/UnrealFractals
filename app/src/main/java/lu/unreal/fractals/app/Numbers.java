package lu.unreal.fractals.app;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.Locale;
import java.util.OptionalDouble;
import java.util.OptionalInt;
import java.util.regex.Pattern;

/** Numbers as text. Always written with a decimal point, whatever the language of the computer. */
final class Numbers {

    private static final Pattern DECIMAL = Pattern.compile("[+-]?(\\d+\\.?\\d*|\\.\\d+)([eE][+-]?\\d+)?");

    /** Beyond this, a {@code double} near 1 has no more digits. */
    private static final int MAX_PLAIN_DECIMALS = 16;
    private static final BigDecimal SMALLEST_PLAIN = new BigDecimal("0.001");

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

    /** A complex number that reads back as exactly the same one. */
    static String exact(double re, double im) {
        return exact(re) + (im < 0 ? " - " : " + ") + exact(Math.abs(im)) + "i";
    }

    /** A complex number with at most six digits that count in each part, where there is little space. */
    static String brief(double re, double im) {
        return exact(brief(re), brief(im));
    }

    private static double brief(double value) {
        return BigDecimal.valueOf(value).round(new MathContext(6)).doubleValue();
    }

    /** Rounds to a power of ten that is at most a tenth of the resolution, which cannot be seen but is easier to read. */
    static double round(double value, double resolution) {
        int decimals = (int) Math.ceil(-Math.log10(resolution)) + 1;
        return BigDecimal.valueOf(value).setScale(decimals, RoundingMode.HALF_EVEN).doubleValue();
    }

    /** A complex number with just enough digits to tell points at this distance apart. */
    static String complex(double re, double im, double resolution) {
        return text(re, resolution) + (im < 0 ? " - " : " + ") + text(Math.abs(im), resolution) + "i";
    }

    /** A number with just enough digits to tell numbers at this distance apart. */
    static String text(double value, double resolution) {
        return withDecimals(value, decimals(resolution));
    }

    static int decimals(double resolution) {
        return (int) Math.max(0, Math.ceil(-Math.log10(resolution)));
    }

    /** Small numbers with many decimals are written like {@code 1.25e-21}, because the first digits would all be zeros. */
    private static String withDecimals(double value, int decimals) {
        BigDecimal rounded = BigDecimal.valueOf(value).setScale(decimals, RoundingMode.HALF_UP);
        if (decimals <= MAX_PLAIN_DECIMALS || rounded.abs().compareTo(SMALLEST_PLAIN) >= 0) {
            return rounded.setScale(Math.min(decimals, MAX_PLAIN_DECIMALS), RoundingMode.HALF_UP).toPlainString();
        }
        return rounded.signum() == 0 ? "0" : String.format(Locale.ROOT, "%." + (rounded.precision() - 1) + "e", rounded);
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
}
