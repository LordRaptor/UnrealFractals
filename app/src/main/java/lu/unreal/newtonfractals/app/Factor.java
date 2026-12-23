package lu.unreal.newtonfractals.app;

import java.util.Locale;

/** The complex factor A in {@code z - A * p(z) / p'(z)}. */
record Factor(double re, double im) {

    static final Factor ONE = new Factor(1, 0);

    /** The factor by which a step shrinks the distance to a nearby root: it attracts if this is below 1. */
    double stepRatio(int multiplicity) {
        return Math.hypot(1 - re / multiplicity, im / multiplicity);
    }

    /** Tells whether the roots attract, for simple ones and for the highest multiplicity there is. */
    String attractionHint(int highestMultiplicity) {
        String text = hint(1);
        return highestMultiplicity > 1 ? text + "\n" + hint(highestMultiplicity) : text;
    }

    private String hint(int multiplicity) {
        double ratio = stepRatio(multiplicity);
        // Only the wording decides at the limit, so a rounded 1.00 must not look like a contradiction.
        String shown = String.format(Locale.ROOT, "%.2f", ratio);
        String relation = shown.equals("1.00") && ratio != 1 ? (ratio < 1 ? "just below 1" : "just above 1") : shown;
        String roots = multiplicity == 1 ? "Simple roots" : multiplicity + "-fold roots";
        String formula = multiplicity == 1 ? "|1 − A|" : "|1 − A/" + multiplicity + "|";
        return roots + (ratio < 1 ? " attract: " : " do not attract: ") + formula + " is " + relation + ".";
    }
}
