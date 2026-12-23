package lu.unreal.newtonfractals.scene;

/** Size of the final image in pixels. */
public record ImageSize(int width, int height) {

    /** About eight meters at 300 DPI. */
    public static final int MAX_SIDE = 100_000;

    public ImageSize {
        if (!isSide(width) || !isSide(height)) {
            throw new IllegalArgumentException("Image size is out of range: " + width + "x" + height);
        }
    }

    public static boolean isSide(int value) {
        return value >= 1 && value <= MAX_SIDE;
    }
}
