package lu.unreal.newtonfractals.app;

import java.util.List;

/**
 * Width divided by height of the viewport.
 *
 * @param label what the user sees
 * @param value the ratio, or 0 to follow the window
 */
record AspectRatio(String label, double value) {

    static final AspectRatio MATCH_WINDOW = new AspectRatio("Match window", 0);

    static final List<AspectRatio> CHOICES =
            List.of(MATCH_WINDOW, of("1:1", 1, 1), of("3:2", 3, 2), of("16:9", 16, 9));

    AspectRatio {
        if (!(value >= 0) || !Double.isFinite(value)) {
            throw new IllegalArgumentException("Aspect ratio must be positive and finite: " + value);
        }
    }

    static AspectRatio of(String label, int width, int height) {
        return new AspectRatio(label, (double) width / height);
    }

    boolean isFixed() {
        return value > 0;
    }

    double orWindow(double windowRatio) {
        return isFixed() ? value : windowRatio;
    }
}
