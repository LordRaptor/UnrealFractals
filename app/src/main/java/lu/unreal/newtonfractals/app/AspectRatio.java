package lu.unreal.newtonfractals.app;

/**
 * Width divided by height of the viewport.
 *
 * @param value the ratio, or 0 to follow the window
 */
record AspectRatio(double value) {

    static final AspectRatio MATCH_WINDOW = new AspectRatio(0);

    AspectRatio {
        if (!(value >= 0) || !Double.isFinite(value)) {
            throw new IllegalArgumentException("Aspect ratio must be positive and finite: " + value);
        }
    }

    static AspectRatio of(int width, int height) {
        return new AspectRatio((double) width / height);
    }

    boolean isFixed() {
        return value > 0;
    }

    double orWindow(double windowRatio) {
        return isFixed() ? value : windowRatio;
    }
}
