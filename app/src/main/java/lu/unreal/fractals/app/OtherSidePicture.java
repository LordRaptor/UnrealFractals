package lu.unreal.fractals.app;

import javafx.application.Platform;
import javafx.beans.value.ObservableValue;
import javafx.scene.Cursor;
import javafx.scene.Scene;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.ScrollEvent;
import javafx.scene.layout.Region;
import javafx.scene.shape.Rectangle;
import javafx.stage.Window;
import lu.unreal.fractals.engine.PreviewRequest;
import lu.unreal.fractals.engine.RenderEngine;
import lu.unreal.fractals.engine.TileKernel;
import lu.unreal.fractals.engine.Viewport;
import lu.unreal.fractals.fractal.FractalDefinition;
import lu.unreal.fractals.scene.FractalScene;

/**
 * A small picture of the side that is not shown, always up to date. A click opens it. If it is the map, dragging on it moves
 * the marked point, and the wheel zooms.
 *
 * <p>It has an own {@link LivePreview} at low priority, so that it never delays the large one. Nothing is calculated while it
 * cannot be seen.
 */
final class OtherSidePicture extends Region implements AutoCloseable {

    private static final double HEIGHT = 190;

    private final MarkedPoint point;
    private final ExplorerModel model;
    private final PictureView picture = new PictureView();
    private final PointHandle handle = new PointHandle("small-point-handle");
    private final Rectangle clip = new Rectangle();
    private final ObservableValue<Number> outputScale;

    private boolean active;
    private boolean closed;
    /** Null until this was seen for the first time, because its threads are not always needed. */
    private LivePreview preview;
    private PreviewRequest requested;
    private SceneColoring colored;
    // What the kernel was made for.
    private FractalDefinition<?> definition;
    private int iterationLimit;
    private TileKernel kernel;

    private boolean pressed;
    /** From the pointer to the middle of the handle, if that was grabbed. */
    private double offsetX;
    private double offsetY;

    /** @param unfolded whether the section that contains this is open */
    OtherSidePicture(MarkedPoint point, ObservableValue<Boolean> unfolded) {
        this.point = point;
        model = point.explorer();
        setId("other-side");
        getStyleClass().add("other-side");
        getChildren().addAll(picture, handle);
        setClip(clip);
        setMinHeight(HEIGHT);
        setPrefHeight(HEIGHT);
        outputScale = sceneProperty().flatMap(Scene::windowProperty).flatMap(Window::outputScaleXProperty).orElse(1.0);
        outputScale.subscribe(() -> requestLayout());
        model.stateProperty().subscribe(state -> requestLayout());
        // Without a scene, another fractal is shown.
        Runnable visibilityChanged = () -> setActive(getScene() != null && unfolded.getValue());
        sceneProperty().subscribe(visibilityChanged);
        unfolded.subscribe(visibilityChanged);

        addEventHandler(MouseEvent.MOUSE_PRESSED, this::pressed);
        addEventHandler(MouseEvent.MOUSE_DRAGGED, this::dragged);
        addEventHandler(MouseEvent.MOUSE_RELEASED, this::released);
        addEventHandler(ScrollEvent.SCROLL, this::scrolled);
        model.gestureProperty().subscribe((before, isActive) -> pressed &= isActive);
    }

    /** For tests: null if nothing was calculated yet. */
    LivePreview preview() {
        return preview;
    }

    /** For tests: whether the best picture of what is wanted now is shown. */
    boolean isFinal() {
        PaintedFrame frame = preview == null ? null : preview.frameProperty().get();
        return frame != null && frame.isFinal() && frame.request().equals(requested) && frame.coloring().equals(colored);
    }

    /** For tests: what is being calculated, or was last; null while this cannot be seen. */
    PreviewRequest requested() {
        return requested;
    }

    /** Stops calculating for good. */
    @Override
    public void close() {
        setActive(false);
        closed = true;
        if (preview != null) {
            preview.close();
        }
    }

    private void setActive(boolean nowActive) {
        if (active == nowActive || closed) {
            return;
        }
        active = nowActive;
        if (active) {
            requestLayout();
        } else if (preview != null) {
            preview.stop();
            requested = null;
        }
    }

    @Override
    protected void layoutChildren() {
        clip.setWidth(getWidth());
        clip.setHeight(getHeight());
        if (!active || closed || !(getWidth() > 0) || !(getHeight() > 0)) {
            return;
        }
        SceneState state = model.stateOf(point.module());
        FractalContent.OtherSide side = point.otherSide();
        boolean isMap = !point.isMapShown();
        setCursor(isMap ? Cursor.CROSSHAIR : Cursor.HAND);
        CanvasGeometry geometry = geometry();
        picture.place(geometry, side.definition().fractal());
        if (isMap) {
            handle.show(geometry, point.re(), point.im());
        } else {
            handle.setVisible(false);
        }
        calculate(state, side, geometry);
    }

    private void calculate(SceneState state, FractalContent.OtherSide side, CanvasGeometry geometry) {
        SceneColoring coloring = state.sceneColoring();
        if (preview == null) {
            preview = new LivePreview(RenderEngine.forSmallPreview(), coloring, Platform::runLater);
            preview.frameProperty().subscribe(frame -> {
                if (frame != null) {
                    picture.show(frame);
                    requestLayout();
                }
            });
        } else if (!coloring.equals(colored)) {
            preview.recolor(coloring);
        }
        colored = coloring;
        int limit = state.otherSide().preview().iterationLimit();
        if (kernel == null || limit != iterationLimit || !side.definition().equals(definition)) {
            definition = side.definition();
            iterationLimit = limit;
            kernel = definition.createKernel(limit);
        }
        PreviewRequest wanted = new PreviewRequest(kernel, geometry.canvasViewport(), geometry.pixelWidth(),
                geometry.pixelHeight(), 1, limit);
        if (!wanted.equals(requested)) {
            requested = wanted;
            preview.show(wanted, new PictureSource(definition, state.design().content().parts()));
        }
    }

    /** The map is as it was left, because the point can be moved precisely there. A picture always is shown as a whole. */
    private Viewport viewport() {
        FractalContent.OtherSide side = point.otherSide();
        return point.isMapShown() ? side.definition().fractal().startViewport() : side.viewport();
    }

    private CanvasGeometry geometry() {
        return new CanvasGeometry(viewport(), AspectRatio.MATCH_WINDOW, getWidth(), getHeight(),
                outputScale.getValue().doubleValue());
    }

    private void pressed(MouseEvent event) {
        event.consume();
        if (event.getButton() != MouseButton.PRIMARY) {
            return;
        }
        requestFocus(); // ends input in a field
        model.beginGesture();
        pressed = true;
        CanvasGeometry geometry = geometry();
        offsetX = geometry.x(point.re()) - event.getX();
        offsetY = geometry.y(point.im()) - event.getY();
        if (Math.hypot(offsetX, offsetY) > CanvasGeometry.GRAB_RADIUS) { // the point comes to the pointer instead
            offsetX = 0;
            offsetY = 0;
        }
    }

    private void dragged(MouseEvent event) {
        event.consume();
        if (pressed && !event.isStillSincePress() && !point.isMapShown()) {
            CanvasGeometry geometry = geometry();
            point.moveTo(geometry.roundedRe(Math.clamp(event.getX() + offsetX, 0, getWidth())),
                    geometry.roundedIm(Math.clamp(event.getY() + offsetY, 0, getHeight())));
        }
    }

    private void released(MouseEvent event) {
        event.consume();
        if (pressed && event.getButton() == MouseButton.PRIMARY) {
            model.endGesture();
            if (event.isStillSincePress()) {
                point.showOtherSide();
            }
        }
    }

    /** Over a picture that cannot be zoomed, the wheel scrolls the sidebar. */
    private void scrolled(ScrollEvent event) {
        if (point.isMapShown()) {
            return;
        }
        event.consume();
        if (event.getDeltaY() != 0) {
            CanvasGeometry geometry = geometry();
            zoomTo(geometry.withViewport(geometry.viewport().zoomAt(geometry.re(event.getX()), geometry.im(event.getY()),
                    NavigationHandler.magnification(event.getDeltaY()))));
        }
    }

    private boolean zoomTo(CanvasGeometry next) {
        if (!FractalScene.isInRange(next.viewport())) {
            return model.refuse(ExplorerModel.Limit.RANGE);
        }
        if (!next.isPrecise(1) && next.viewport().height() < viewport().height()) {
            return model.refuse(ExplorerModel.Limit.PRECISION);
        }
        FractalContent content = model.stateOf(point.module()).design().content();
        FractalContent zoomed = content.withOtherSide(
                new FractalContent.OtherSide(content.otherSide().definition(), next.viewport()));
        return model.turnWheel(this, () -> {
            model.changeContent(zoomed);
            return true;
        });
    }
}
