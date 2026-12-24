package lu.unreal.fractals.app;

import javafx.geometry.Point2D;
import javafx.geometry.Rectangle2D;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.ScrollEvent;

/**
 * Turns the mouse and keyboard into zooming and panning.
 *
 * <p>Only sees the mouse events that the {@link FractalControls} have not consumed.
 */
final class NavigationHandler {

    /** Magnification for one step of a mouse wheel, and the distance JavaFX reports for it. */
    private static final double ZOOM_PER_STEP = 1.2;
    private static final double WHEEL_STEP = 40;
    /** Smaller zoom rectangles are taken for an accidental click. */
    private static final double SMALLEST_RECTANGLE = 5;

    private enum Drag {
        NONE, PAN, RECTANGLE
    }

    private final PreviewPane pane;
    private final ExplorerModel model;
    private Drag drag = Drag.NONE;
    /** Start of the zoom rectangle, or where the pointer was at the last pan event. */
    private Point2D from;

    private NavigationHandler(PreviewPane pane, ExplorerModel model) {
        this.pane = pane;
        this.model = model;
    }

    static void install(PreviewPane pane, ExplorerModel model) {
        NavigationHandler handler = new NavigationHandler(pane, model);
        pane.addEventHandler(ScrollEvent.SCROLL, handler::scrolled);
        pane.addEventHandler(MouseEvent.MOUSE_PRESSED, handler::pressed);
        pane.addEventHandler(MouseEvent.MOUSE_DRAGGED, handler::dragged);
        pane.addEventHandler(MouseEvent.MOUSE_RELEASED, handler::released);
        pane.addEventHandler(KeyEvent.KEY_PRESSED, handler::keyPressed);
        model.gestureProperty().subscribe((before, active) -> {
            if (!active) {
                handler.endDrag();
            }
        });
    }

    private void scrolled(ScrollEvent event) {
        pane.requestFocus();
        // With Shift held down, JavaFX reports the wheel as horizontal scrolling.
        double distance = event.getDeltaY() != 0 ? event.getDeltaY() : event.getDeltaX();
        if (distance != 0 && drag != Drag.RECTANGLE) {
            model.zoomAt(event.getX(), event.getY(), magnification(distance));
        }
        event.consume();
    }

    /** @param distance that JavaFX reports for the wheel */
    static double magnification(double distance) {
        return Math.pow(ZOOM_PER_STEP, distance / WHEEL_STEP);
    }

    private void pressed(MouseEvent event) {
        pane.requestFocus();
        if (event.getButton() != MouseButton.PRIMARY) {
            return;
        }
        drag = event.isShiftDown() ? Drag.RECTANGLE : Drag.PAN;
        from = new Point2D(event.getX(), event.getY());
        model.beginGesture();
    }

    private void dragged(MouseEvent event) {
        if (event.isStillSincePress()) {
            return; // a click with a slightly unsteady hand
        }
        Point2D to = new Point2D(event.getX(), event.getY());
        switch (drag) {
            case PAN -> {
                model.pan(to.getX() - from.getX(), to.getY() - from.getY());
                from = to;
            }
            case RECTANGLE -> {
                if (isLargeEnough(to)) {
                    CanvasGeometry geometry = model.geometry();
                    pane.showZoomRectangle(rectangleTo(to), geometry.place(
                            geometry.zoomTo(from.getX(), from.getY(), to.getX(), to.getY())));
                } else {
                    pane.hideZoomRectangle();
                }
            }
            case NONE -> { }
        }
    }

    private void released(MouseEvent event) {
        if (event.getButton() != MouseButton.PRIMARY) {
            return;
        }
        Point2D to = new Point2D(event.getX(), event.getY());
        if (drag == Drag.RECTANGLE && isLargeEnough(to)) {
            model.zoomToRectangle(from.getX(), from.getY(), to.getX(), to.getY());
        }
        endDrag();
    }

    private void keyPressed(KeyEvent event) {
        if (event.getCode() == KeyCode.ESCAPE && drag == Drag.RECTANGLE) {
            endDrag();
            event.consume();
        }
    }

    private void endDrag() {
        if (drag != Drag.NONE) {
            drag = Drag.NONE;
            model.endGesture();
        }
        pane.hideZoomRectangle();
    }

    private boolean isLargeEnough(Point2D to) {
        Rectangle2D rectangle = rectangleTo(to);
        return Math.max(rectangle.getWidth(), rectangle.getHeight()) >= SMALLEST_RECTANGLE;
    }

    private Rectangle2D rectangleTo(Point2D to) {
        return new Rectangle2D(Math.min(from.getX(), to.getX()), Math.min(from.getY(), to.getY()),
                Math.abs(to.getX() - from.getX()), Math.abs(to.getY() - from.getY()));
    }
}
