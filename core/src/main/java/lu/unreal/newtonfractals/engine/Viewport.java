package lu.unreal.newtonfractals.engine;

/**
 * The part of the complex plane being looked at. The width follows from the aspect ratio of the image. Results that
 * are not finite, such as after zooming out too far, are rejected like any other invalid viewport.
 */
public record Viewport(double centerRe, double centerIm, double height) {

    public static final Viewport DEFAULT = new Viewport(0, 0, 4);

    /** Smallest distance between samples, in steps between adjacent doubles. Keeps positions within 1/16 of a sample. */
    private static final int MIN_STEPS_PER_SAMPLE = 16;

    public Viewport {
        if (!Double.isFinite(centerRe) || !Double.isFinite(centerIm)) {
            throw new IllegalArgumentException("Center must be finite: " + centerRe + ", " + centerIm);
        }
        if (!(height > 0) || !Double.isFinite(height)) {
            throw new IllegalArgumentException("Height must be positive and finite: " + height);
        }
    }

    /**
     * The smallest viewport with this aspect ratio (width / height) that contains and is centered on the rectangle
     * between two opposite corners.
     */
    public static Viewport zoomTo(double re1, double im1, double re2, double im2, double aspectRatio) {
        if (!(aspectRatio > 0) || !Double.isFinite(aspectRatio)) {
            throw new IllegalArgumentException("Aspect ratio must be positive and finite: " + aspectRatio);
        }
        double height = Math.max(Math.abs(im2 - im1), Math.abs(re2 - re1) / aspectRatio);
        return new Viewport((re1 + re2) / 2, (im1 + im2) / 2, height);
    }

    /** Magnifies by the factor (below 1 zooms out) while the given point keeps its place in the image. */
    public Viewport zoomAt(double re, double im, double factor) {
        return new Viewport(re + (centerRe - re) / factor, im + (centerIm - im) / factor, height / factor);
    }

    /** Moves the center by the given distance. */
    public Viewport pan(double re, double im) {
        return new Viewport(centerRe + re, centerIm + im, height);
    }

    /** The samples of an image of this viewport. For supersampling, pass the size in samples. */
    public SampleGrid grid(int width, int height) {
        return new SampleGrid(centerRe, centerIm, this.height / height, width, height);
    }

    /**
     * Whether neighbouring samples of an image of this size are safely distinct in {@code double} precision. If not, this
     * is zoomed in too far and should not be shown.
     */
    public boolean isPreciseFor(int width, int height) {
        double unitsPerSample = this.height / height;
        double farthest = Math.max(Math.abs(centerRe) + unitsPerSample * width / 2, Math.abs(centerIm) + this.height / 2);
        return unitsPerSample >= MIN_STEPS_PER_SAMPLE * Math.ulp(farthest);
    }
}
