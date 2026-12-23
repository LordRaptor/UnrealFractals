package lu.unreal.newtonfractals.app;

import javafx.beans.property.ReadOnlyIntegerProperty;
import javafx.beans.property.ReadOnlyIntegerWrapper;
import javafx.beans.property.ReadOnlyObjectProperty;
import javafx.beans.property.ReadOnlyObjectWrapper;
import lu.unreal.newtonfractals.engine.Downsampler;
import lu.unreal.newtonfractals.engine.PreviewRequest;
import lu.unreal.newtonfractals.engine.Viewport;
import lu.unreal.newtonfractals.fractal.newton.NewtonKernel;
import lu.unreal.newtonfractals.fractal.newton.NewtonParameters;
import lu.unreal.newtonfractals.fractal.newton.Root;

import java.util.List;

/**
 * Everything the user can change, and the rules for changing it. The views show these properties and call these methods;
 * they never keep a state of their own.
 *
 * <p>Needs no window. Use it on one thread only, which is the JavaFX thread in the app.
 */
final class ExplorerModel {

    static final int DEFAULT_ITERATION_LIMIT = 100;

    /** The roots of z^3 - 1. */
    static final List<Root> START_ROOTS =
            List.of(new Root(1, 0), new Root(-0.5, Math.sqrt(0.75)), new Root(-0.5, -Math.sqrt(0.75)));

    /** Far beyond anything worth seeing, but small and large enough to keep every calculation in range. */
    private static final double SMALLEST_HEIGHT = 1e-100;
    private static final double LARGEST_VALUE = 1e9;

    /** Why the viewport could not be changed as asked, or is shown less precisely than it should be. */
    enum Limit {
        NONE, PRECISION, RANGE
    }

    private final List<Root> roots;
    private final ReadOnlyObjectWrapper<CanvasGeometry> geometry = new ReadOnlyObjectWrapper<>(
            new CanvasGeometry(Viewport.DEFAULT, AspectRatio.MATCH_WINDOW, 1200, 800, 1));
    private final ReadOnlyObjectWrapper<Limit> limit = new ReadOnlyObjectWrapper<>(Limit.NONE);
    private final ReadOnlyIntegerWrapper iterationLimit = new ReadOnlyIntegerWrapper(DEFAULT_ITERATION_LIMIT);
    private final ReadOnlyIntegerWrapper supersampling = new ReadOnlyIntegerWrapper(1);
    private final ReadOnlyObjectWrapper<PreviewRequest> previewRequest = new ReadOnlyObjectWrapper<>();
    private NewtonKernel kernel;

    ExplorerModel() {
        this(START_ROOTS);
    }

    ExplorerModel(List<Root> roots) {
        this.roots = List.copyOf(roots);
        updateKernel();
    }

    /** The viewport together with its place on the screen. */
    ReadOnlyObjectProperty<CanvasGeometry> geometryProperty() {
        return geometry.getReadOnlyProperty();
    }

    CanvasGeometry geometry() {
        return geometry.get();
    }

    Viewport viewport() {
        return geometry().viewport();
    }

    ReadOnlyObjectProperty<Limit> limitProperty() {
        return limit.getReadOnlyProperty();
    }

    ReadOnlyIntegerProperty iterationLimitProperty() {
        return iterationLimit.getReadOnlyProperty();
    }

    ReadOnlyIntegerProperty supersamplingProperty() {
        return supersampling.getReadOnlyProperty();
    }

    /** What the preview should show now. Changes with everything that affects the calculation. */
    ReadOnlyObjectProperty<PreviewRequest> previewRequestProperty() {
        return previewRequest.getReadOnlyProperty();
    }

    /** Magnifies by the factor (below 1 zooms out) while the point at this place on the canvas stays there. */
    boolean zoomAt(double x, double y, double factor) {
        Viewport old = viewport();
        double height = old.height() / factor;
        if (!(height >= SMALLEST_HEIGHT && height <= LARGEST_VALUE)) {
            return refuse(Limit.RANGE);
        }
        return setViewport(old.zoomAt(geometry().re(x), geometry().im(y), factor));
    }

    /** Moves the picture by a distance on the canvas. */
    boolean pan(double dx, double dy) {
        double units = geometry().unitsPerPixel() * geometry().scale();
        return setViewport(viewport().pan(-dx * units, dy * units));
    }

    /** Zooms to the rectangle between two opposite corners on the canvas. Ignores a rectangle without any size. */
    boolean zoomToRectangle(double x1, double y1, double x2, double y2) {
        return (x1 != x2 || y1 != y2) && setViewport(geometry().zoomTo(x1, y1, x2, y2));
    }

    void resetViewport() {
        setViewport(Viewport.DEFAULT);
    }

    /**
     * Shows this part of the plane, unless it is beyond a limit. The {@link #limitProperty} then says which.
     *
     * @return whether the viewport was accepted
     */
    boolean setViewport(Viewport viewport) {
        if (viewport.height() < SMALLEST_HEIGHT || viewport.height() > LARGEST_VALUE
                || Math.abs(viewport.centerRe()) > LARGEST_VALUE || Math.abs(viewport.centerIm()) > LARGEST_VALUE) {
            return refuse(Limit.RANGE);
        }
        CanvasGeometry changed = geometry().withViewport(viewport);
        // A larger window or more samples can leave the current viewport beyond the limit. Moving around and zooming out
        // must still work then.
        boolean deeper = viewport.height() < viewport().height();
        if (!isPrecise(changed) && (deeper || isPrecise(geometry()))) {
            return refuse(Limit.PRECISION);
        }
        geometry.set(changed);
        settingsChanged();
        return true;
    }

    /** Keeps the center and height of the viewport. */
    void setAspectRatio(AspectRatio aspectRatio) {
        geometry.set(geometry().withAspectRatio(aspectRatio));
        settingsChanged();
    }

    /** Tells the model the size of the canvas. Keeps the center and height of the viewport. */
    void setCanvas(double width, double height, double scale) {
        geometry.set(geometry().withCanvas(width, height, scale));
        settingsChanged();
    }

    /** @return whether the value was accepted; it must be from 1 to {@link NewtonParameters#MAX_ITERATION_LIMIT} */
    boolean setIterationLimit(int value) {
        if (value < 1 || value > NewtonParameters.MAX_ITERATION_LIMIT) {
            return false;
        }
        if (value != iterationLimit.get()) {
            iterationLimit.set(value);
            updateKernel();
        }
        return true;
    }

    /** @param samplesPerSide samples per pixel in each direction, 1 to 4 */
    void setSupersampling(int samplesPerSide) {
        if (samplesPerSide < 1 || samplesPerSide > Downsampler.MAX_SAMPLES_PER_SIDE) {
            throw new IllegalArgumentException("Supersampling must be 1 to 4: " + samplesPerSide);
        }
        supersampling.set(samplesPerSide);
        settingsChanged();
    }

    private boolean refuse(Limit reason) {
        limit.set(reason);
        return false;
    }

    private boolean isPrecise(CanvasGeometry candidate) {
        return candidate.isPrecise(supersampling.get());
    }

    private void updateKernel() {
        kernel = new NewtonKernel(
                new NewtonParameters(roots, 1, 0, iterationLimit.get(), NewtonParameters.DEFAULT_EPSILON));
        settingsChanged();
    }

    private void settingsChanged() {
        CanvasGeometry current = geometry();
        limit.set(isPrecise(current) ? Limit.NONE : Limit.PRECISION);
        previewRequest.set(new PreviewRequest(kernel, current.canvasViewport(), current.pixelWidth(),
                current.pixelHeight(), supersampling.get()));
    }
}
