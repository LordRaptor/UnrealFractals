package lu.unreal.fractals.app;

import javafx.geometry.Rectangle2D;
import lu.unreal.fractals.engine.SampleGrid;
import lu.unreal.fractals.engine.Viewport;

/**
 * Where the viewport is on the screen, and how positions on the screen and in the complex plane belong together.
 *
 * <p>The <b>canvas</b> is the whole area for the picture. The <b>frame</b> is the part of it that shows the viewport: all
 * of it, or the largest centered rectangle with a fixed aspect ratio. The fractal is also calculated outside the frame,
 * where it is shown dimmed.
 *
 * <p>Positions are in JavaFX units, from the top left of the canvas. These differ from real screen pixels if Windows is
 * set to scale the display, for example to 150%.
 *
 * @param scale real screen pixels per JavaFX unit
 */
record CanvasGeometry(Viewport viewport, AspectRatio aspectRatio, double width, double height, double scale) {

    /** How far from its middle a handle can be grabbed. */
    static final double GRAB_RADIUS = 15;

    CanvasGeometry {
        if (!(width > 0) || !(height > 0) || !(scale > 0)) {
            throw new IllegalArgumentException("Not a visible canvas: " + width + "x" + height + " at " + scale);
        }
    }

    CanvasGeometry withViewport(Viewport newViewport) {
        return new CanvasGeometry(newViewport, aspectRatio, width, height, scale);
    }

    CanvasGeometry withAspectRatio(AspectRatio newAspectRatio) {
        return new CanvasGeometry(viewport, newAspectRatio, width, height, scale);
    }

    CanvasGeometry withCanvas(double newWidth, double newHeight, double newScale) {
        return new CanvasGeometry(viewport, aspectRatio, newWidth, newHeight, newScale);
    }

    /** The part of the canvas that shows the viewport. */
    Rectangle2D frame() {
        double ratio = ratio();
        double frameHeight = Math.min(height, width / ratio);
        double frameWidth = Math.min(width, height * ratio);
        return new Rectangle2D((width - frameWidth) / 2, (height - frameHeight) / 2, frameWidth, frameHeight);
    }

    double re(double x) {
        return viewport.centerRe() + (x - width / 2) * unitsPerPoint();
    }

    double im(double y) {
        return viewport.centerIm() - (y - height / 2) * unitsPerPoint();
    }

    /** Like {@link #re}, but rounded to what can be told apart there. */
    double roundedRe(double x) {
        return Numbers.round(re(x), unitsPerPixel());
    }

    double roundedIm(double y) {
        return Numbers.round(im(y), unitsPerPixel());
    }

    // Differences first in these two: far into a zoom, all positions are nearly the same number.

    /** The opposite of {@link #re}. Can be far outside the canvas. */
    double x(double re) {
        return width / 2 + (re - viewport.centerRe()) / unitsPerPoint();
    }

    double y(double im) {
        return height / 2 - (im - viewport.centerIm()) / unitsPerPoint();
    }

    /** Distance in the complex plane between neighbouring real screen pixels. */
    double unitsPerPixel() {
        return unitsPerPoint() / scale;
    }

    /** Width of the canvas in real screen pixels. */
    int pixelWidth() {
        return (int) Math.max(1, Math.round(width * scale));
    }

    int pixelHeight() {
        return (int) Math.max(1, Math.round(height * scale));
    }

    /** What the whole canvas shows, to be calculated at {@link #pixelWidth} x {@link #pixelHeight}. */
    Viewport canvasViewport() {
        return new Viewport(viewport.centerRe(), viewport.centerIm(), unitsPerPixel() * pixelHeight());
    }

    /** Where an image calculated for this grid belongs. It may be for another viewport or resolution than this one. */
    Rectangle2D place(SampleGrid grid) {
        return place(grid.centerRe(), grid.centerIm(),
                grid.unitsPerSample() * grid.width(), grid.unitsPerSample() * grid.height());
    }

    /** Where the frame of another viewport is. */
    Rectangle2D place(Viewport other) {
        return place(other.centerRe(), other.centerIm(), other.height() * ratio(), other.height());
    }

    /** The viewport to zoom to for a rectangle between two corners: it grows to the aspect ratio of the frame. */
    Viewport zoomTo(double x1, double y1, double x2, double y2) {
        return Viewport.zoomTo(re(x1), im(y1), re(x2), im(y2), ratio());
    }

    /** Whether the samples of the canvas are far enough apart for {@code double} precision. */
    boolean isPrecise(int supersampling) {
        return canvasViewport().isPreciseFor(pixelWidth() * supersampling, pixelHeight() * supersampling);
    }

    private Rectangle2D place(double centerRe, double centerIm, double unitsWide, double unitsHigh) {
        double x = x(centerRe);
        double y = y(centerIm);
        double w = unitsWide / unitsPerPoint();
        double h = unitsHigh / unitsPerPoint();
        return new Rectangle2D(x - w / 2, y - h / 2, w, h);
    }

    private double ratio() {
        return aspectRatio.orWindow(width / height);
    }

    private double unitsPerPoint() {
        return viewport.height() / frame().getHeight();
    }
}
