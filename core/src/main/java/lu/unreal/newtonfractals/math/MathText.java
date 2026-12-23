package lu.unreal.newtonfractals.math;

import java.math.BigDecimal;
import java.math.MathContext;

/**
 * Numbers and polynomials as people write them, such as {@code z² − (1 + 2i)z + 3i}, with five significant digits. The
 * same in every language.
 */
final class MathText {

    static final String MINUS = "\u2212";

    private static final MathContext PRECISION = new MathContext(5);
    private static final double SMALLEST_PLAIN = 1e-3;
    private static final double LARGEST_PLAIN = 1e6;
    private static final String SUPERSCRIPTS = "⁰¹²³⁴⁵⁶⁷⁸⁹";

    private MathText() {
    }

    /** @param coefficients the constant term first */
    static String polynomial(Complex[] coefficients) {
        StringBuilder text = new StringBuilder();
        for (int power = coefficients.length - 1; power >= 0; power--) {
            double re = coefficients[power].getReal();
            double im = coefficients[power].getImaginary();
            if (power == 0) {
                appendTerm(text, re, "");
                appendTerm(text, im, "i");
            } else if (im == 0) {
                appendTerm(text, re, power(power));
            } else if (re == 0) {
                appendTerm(text, im, "i" + power(power));
            } else {
                boolean negative = re < 0;
                appendSign(text, negative);
                text.append('(').append(negative ? sum(-re, -im) : sum(re, im)).append(')').append(power(power));
            }
        }
        return text.isEmpty() ? "0" : text.toString();
    }

    static String complex(double re, double im) {
        String text = sum(re, im);
        return re == 0 || im == 0 ? text : "(" + text + ")";
    }

    private static String sum(double re, double im) {
        StringBuilder text = new StringBuilder();
        appendTerm(text, re, "");
        appendTerm(text, im, "i");
        return text.isEmpty() ? "0" : text.toString();
    }

    /** Appends a real factor with something behind it; nothing if the factor is 0, and no factor if it is 1. */
    private static void appendTerm(StringBuilder text, double factor, String symbol) {
        if (factor == 0) {
            return;
        }
        appendSign(text, factor < 0);
        String number = magnitude(Math.abs(factor));
        text.append(number.equals("1") && !symbol.isEmpty() ? "" : number).append(symbol);
    }

    private static void appendSign(StringBuilder text, boolean negative) {
        if (!text.isEmpty()) {
            text.append(negative ? " " + MINUS + " " : " + ");
        } else if (negative) {
            text.append(MINUS);
        }
    }

    private static String power(int exponent) {
        return exponent == 1 ? "z" : "z" + superscript(exponent);
    }

    private static String magnitude(double value) {
        if (!Double.isFinite(value)) {
            return Double.isNaN(value) ? "?" : "∞";
        }
        BigDecimal exact = BigDecimal.valueOf(value);
        BigDecimal rounded = exact.round(PRECISION);
        if (value >= 1e5) {
            rounded = exact.setScale(0, PRECISION.getRoundingMode()); // never replaces digits before the point by zeros
        }
        rounded = rounded.stripTrailingZeros();
        double size = rounded.doubleValue();
        if (size >= SMALLEST_PLAIN && size < LARGEST_PLAIN) {
            return rounded.toPlainString();
        }
        rounded = exact.round(PRECISION).stripTrailingZeros();
        int exponent = rounded.precision() - rounded.scale() - 1;
        String mantissa = rounded.movePointLeft(exponent).stripTrailingZeros().toPlainString();
        return (mantissa.equals("1") ? "" : mantissa + "·") + "10" + superscript(exponent);
    }

    private static String superscript(int number) {
        StringBuilder text = new StringBuilder(number < 0 ? "⁻" : "");
        Integer.toString(Math.abs(number)).chars().forEach(digit -> text.append(SUPERSCRIPTS.charAt(digit - '0')));
        return text.toString();
    }
}
