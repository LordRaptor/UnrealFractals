package lu.unreal.fractals.app;

import javafx.event.EventHandler;
import javafx.event.EventType;
import javafx.scene.Cursor;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;

import java.util.function.Consumer;

/**
 * Drags the marked point on a map, and opens its picture with a double click. Sees the mouse events before
 * {@link NavigationHandler}, and consumes those that belong to the point.
 */
final class PointMouseHandler implements EventHandler<MouseEvent> {

    private final PreviewPane pane;
    private final MarkedPoint point;
    private final Consumer<Boolean> hovered;
    private final ExplorerModel model;
    private boolean dragging;
    /** From the pointer to the middle of the handle, so that it does not jump when it is grabbed at its edge. */
    private double offsetX;
    private double offsetY;

    /** @param hovered is told whether the handle can be grabbed at the place of the mouse */
    PointMouseHandler(PreviewPane pane, MarkedPoint point, Consumer<Boolean> hovered) {
        this.pane = pane;
        this.point = point;
        this.hovered = hovered;
        model = point.explorer();
        model.gestureProperty().subscribe((before, active) -> {
            if (!active && dragging) {
                dragging = false;
                showHovered(false);
            }
        });
    }

    @Override
    public void handle(MouseEvent event) {
        EventType<? extends MouseEvent> type = event.getEventType();
        if (type == MouseEvent.MOUSE_PRESSED) {
            pressed(event);
        } else if (type == MouseEvent.MOUSE_DRAGGED && dragging) {
            event.consume();
            if (!event.isStillSincePress()) { // otherwise a click with a slightly unsteady hand
                CanvasGeometry geometry = model.geometry();
                point.moveTo(geometry.roundedRe(event.getX() + offsetX), geometry.roundedIm(event.getY() + offsetY));
            }
        } else if (type == MouseEvent.MOUSE_RELEASED && dragging && event.getButton() == MouseButton.PRIMARY) {
            event.consume();
            model.endGesture();
            showHovered(isNear(event));
        } else if (type == MouseEvent.MOUSE_MOVED) {
            showHovered(isNear(event));
        } else if (type == MouseEvent.MOUSE_EXITED) {
            showHovered(dragging);
        }
    }

    private void pressed(MouseEvent event) {
        if (!point.isMapShown() || event.getButton() != MouseButton.PRIMARY || event.isShiftDown()) {
            return;
        }
        CanvasGeometry geometry = model.geometry();
        boolean near = isNear(event);
        if (event.getClickCount() == 2) {
            event.consume();
            pane.requestFocus();
            showHovered(false);
            if (near) {
                point.showOtherSide();
            } else {
                point.open(geometry.roundedRe(event.getX()), geometry.roundedIm(event.getY()));
            }
        } else if (near) {
            event.consume();
            pane.requestFocus();
            model.beginGesture();
            dragging = true;
            offsetX = geometry.x(point.re()) - event.getX();
            offsetY = geometry.y(point.im()) - event.getY();
            showHovered(true);
        }
    }

    private void showHovered(boolean near) {
        hovered.accept(near && !dragging);
        pane.setCursor(!near ? null : dragging ? Cursor.CLOSED_HAND : Cursor.OPEN_HAND);
    }

    private boolean isNear(MouseEvent event) {
        CanvasGeometry geometry = model.geometry();
        return point.isMapShown() && model.handlesVisibleProperty().get()
                && Math.hypot(geometry.x(point.re()) - event.getX(), geometry.y(point.im()) - event.getY())
                <= CanvasGeometry.GRAB_RADIUS;
    }
}
