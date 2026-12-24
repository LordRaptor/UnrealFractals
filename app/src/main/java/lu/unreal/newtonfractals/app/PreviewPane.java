package lu.unreal.newtonfractals.app;

import javafx.beans.property.ReadOnlyObjectProperty;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.beans.value.ObservableValue;
import javafx.event.EventHandler;
import javafx.geometry.HPos;
import javafx.geometry.Point2D;
import javafx.geometry.Rectangle2D;
import javafx.geometry.VPos;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.image.ImageView;
import javafx.scene.image.PixelBuffer;
import javafx.scene.image.PixelFormat;
import javafx.scene.image.WritableImage;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;
import javafx.scene.shape.Rectangle;
import javafx.stage.Window;
import lu.unreal.newtonfractals.engine.PreviewRequest;

import java.nio.IntBuffer;
import java.util.HashMap;
import java.util.Map;

/**
 * Shows the fractal, and on top of it the frame of a fixed aspect ratio, the handles of the fractal and
 * the zoom rectangle.
 *
 * <p>JavaFX calls {@link #layoutChildren} at most once per screen update, after {@link #requestLayout}. That is where the
 * picture is put in its place and a new one is requested, so that any number of changes in between costs only one
 * calculation.
 */
final class PreviewPane extends Region {

    /** A picture magnified more than this is not worth showing until its replacement arrives. */
    private static final double LARGEST_PLACEHOLDER = 1e6;

    private final ExplorerModel model;
    private final LivePreview preview;
    /** Those of the fractal being shown. */
    private FractalControls controls;
    private final Map<FractalControls, EventHandler<MouseEvent>> mouseHandlers = new HashMap<>();
    private PreviewRequest requested;
    private SceneColoring colored;

    private final ImageView picture = new ImageView();
    /** Darkens what is left and right of the frame, or above and below it. */
    private final Rectangle dimBefore = createRectangle("frame-outside");
    private final Rectangle dimAfter = createRectangle("frame-outside");
    private final Rectangle frameOutline = createRectangle("frame-outline");
    private final Pane overlay = new Pane();
    private final Label emptyHint = new Label();
    private final Rectangle draggedRectangle = createRectangle("zoom-dragged");
    private final Rectangle zoomRectangle = createRectangle("zoom-target");
    private final Rectangle clip = new Rectangle();

    private final ReadOnlyObjectWrapper<Point2D> pointer = new ReadOnlyObjectWrapper<>();

    PreviewPane(ExplorerModel model, LivePreview preview, FractalControls controls) {
        this.model = model;
        this.preview = preview;
        getStyleClass().add("preview");
        setMinSize(0, 0);
        setFocusTraversable(true);

        picture.setManaged(false);
        overlay.setPickOnBounds(false); // only its contents receive the mouse
        overlay.getChildren().addAll(controls.handles(), draggedRectangle, zoomRectangle);
        emptyHint.setId("empty-hint");
        emptyHint.setMouseTransparent(true);
        emptyHint.visibleProperty().bind(emptyHint.textProperty().isNotEmpty());
        show(controls);
        model.stateProperty().subscribe(state -> emptyHint.setText(this.controls.hint()));
        hideZoomRectangle();
        getChildren().addAll(picture, dimBefore, dimAfter, frameOutline, overlay, emptyHint);
        setClip(clip);

        ObservableValue<Number> outputScale = sceneProperty().flatMap(Scene::windowProperty)
                .flatMap(Window::outputScaleXProperty).orElse(1.0);
        widthProperty().subscribe(() -> updateCanvas(outputScale));
        heightProperty().subscribe(() -> updateCanvas(outputScale));
        outputScale.subscribe(() -> updateCanvas(outputScale));

        model.geometryProperty().subscribe(this::requestLayout);
        model.previewRequestProperty().subscribe(this::requestLayout);
        model.sceneColoringProperty().subscribe(this::requestLayout);
        model.selectedPartProperty().subscribe(selected -> requestLayout());
        preview.frameProperty().subscribe(this::showPicture);

        addEventFilter(MouseEvent.ANY, event -> pointer.set(
                event.getEventType() == MouseEvent.MOUSE_EXITED ? null : sceneToLocal(event.getSceneX(), event.getSceneY())));
        // A filter runs before the handlers of the same node, which do not see what it consumes.
        addEventFilter(MouseEvent.ANY, event -> mouseHandlers.get(this.controls).handle(event));
    }

    /** From now on, the mouse, the handles and the hint are those of these controls. */
    void show(FractalControls ofFractal) {
        controls = ofFractal;
        mouseHandlers.computeIfAbsent(ofFractal, created -> created.mouseHandler(this));
        ofFractal.handles().visibleProperty().bind(model.handlesVisibleProperty());
        overlay.getChildren().set(0, ofFractal.handles());
        emptyHint.setText(ofFractal.hint());
        setCursor(null);
        requestLayout();
    }

    /** Where the mouse is on the canvas; null if it is elsewhere. */
    ReadOnlyObjectProperty<Point2D> pointerProperty() {
        return pointer.getReadOnlyProperty();
    }

    /**
     * Shows what will be zoomed to.
     *
     * @param dragged the rectangle drawn with the mouse
     * @param target  the rectangle it grows to
     */
    void showZoomRectangle(Rectangle2D dragged, Rectangle2D target) {
        place(draggedRectangle, dragged);
        place(zoomRectangle, target);
        draggedRectangle.setVisible(true);
        zoomRectangle.setVisible(true);
    }

    void hideZoomRectangle() {
        draggedRectangle.setVisible(false);
        zoomRectangle.setVisible(false);
    }

    @Override
    protected void layoutChildren() {
        clip.setWidth(getWidth());
        clip.setHeight(getHeight());
        overlay.resize(getWidth(), getHeight());
        if (!hasCanvas()) {
            return;
        }
        placePicture();
        placeFrame();
        controls.placeHandles(model.geometry());
        layoutInArea(emptyHint, 0, 0, getWidth(), getHeight(), 0, HPos.CENTER, VPos.CENTER);
        if (model.sceneColoring() != colored) { // before calculating, so that the new picture has the new colors
            colored = model.sceneColoring();
            preview.recolor(colored);
        }
        PreviewRequest wanted = model.previewRequestProperty().get();
        if (!wanted.equals(requested)) {
            requested = wanted;
            preview.show(wanted, model.state().pictureSource());
        }
    }

    private boolean hasCanvas() {
        return getWidth() > 0 && getHeight() > 0;
    }

    private void updateCanvas(ObservableValue<Number> outputScale) {
        if (hasCanvas()) {
            model.setCanvas(getWidth(), getHeight(), outputScale.getValue().doubleValue());
        }
    }

    private void showPicture(PaintedFrame frame) {
        if (frame == null) {
            return;
        }
        // The image uses the array itself instead of a copy. All colors are opaque, so they count as premultiplied.
        picture.setImage(new WritableImage(new PixelBuffer<>(frame.width(), frame.height(),
                IntBuffer.wrap(frame.argb()), PixelFormat.getIntArgbPreInstance())));
        requestLayout();
    }

    /** Until a new picture arrives, the old one is moved and scaled to where it belongs now, unless it is of another fractal. */
    private void placePicture() {
        PaintedFrame frame = preview.frameProperty().get();
        if (frame == null) {
            return;
        }
        Rectangle2D place = model.geometry().place(frame.grid());
        boolean sameFractal = frame.source().definition().fractal().equals(model.state().definition().fractal());
        boolean usable = sameFractal && Math.max(place.getWidth(), place.getHeight()) < LARGEST_PLACEHOLDER;
        picture.setVisible(usable);
        if (usable) {
            picture.setX(place.getMinX());
            picture.setY(place.getMinY());
            picture.setFitWidth(place.getWidth());
            picture.setFitHeight(place.getHeight());
        }
    }

    private void placeFrame() {
        CanvasGeometry geometry = model.geometry();
        Rectangle2D frame = geometry.frame();
        if (frame.getMinX() > 0) {
            place(dimBefore, new Rectangle2D(0, 0, frame.getMinX(), getHeight()));
            place(dimAfter, new Rectangle2D(frame.getMaxX(), 0, getWidth() - frame.getMaxX(), getHeight()));
        } else {
            place(dimBefore, new Rectangle2D(0, 0, getWidth(), frame.getMinY()));
            place(dimAfter, new Rectangle2D(0, frame.getMaxY(), getWidth(), getHeight() - frame.getMaxY()));
        }
        place(frameOutline, frame);
        boolean fixed = geometry.aspectRatio().isFixed();
        dimBefore.setVisible(fixed);
        dimAfter.setVisible(fixed);
        frameOutline.setVisible(fixed);
    }

    private static Rectangle createRectangle(String styleClass) {
        Rectangle rectangle = new Rectangle();
        rectangle.getStyleClass().add(styleClass);
        rectangle.setManaged(false);
        rectangle.setMouseTransparent(true);
        return rectangle;
    }

    private static void place(Rectangle rectangle, Rectangle2D place) {
        rectangle.setX(place.getMinX());
        rectangle.setY(place.getMinY());
        rectangle.setWidth(place.getWidth());
        rectangle.setHeight(place.getHeight());
    }
}
