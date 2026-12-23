package lu.unreal.newtonfractals.app;

import javafx.scene.Cursor;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import lu.unreal.newtonfractals.fractal.newton.Root;

/**
 * Adds, selects and drags roots in the preview. Sees the mouse events before {@link NavigationHandler}, and consumes those
 * that belong to a root.
 */
final class RootMouseHandler {

    private final PreviewPane pane;
    private final ExplorerModel model;
    /** The root being dragged, or {@link RootList#NONE}. */
    private int dragged = RootList.NONE;
    /** From the pointer to the center of the handle, so that a handle does not jump when it is grabbed at its edge. */
    private double offsetX;
    private double offsetY;

    private RootMouseHandler(PreviewPane pane, ExplorerModel model) {
        this.pane = pane;
        this.model = model;
    }

    static void install(PreviewPane pane, ExplorerModel model) {
        RootMouseHandler handler = new RootMouseHandler(pane, model);
        model.gestureProperty().subscribe((before, active) -> {
            if (!active) {
                handler.dragged = RootList.NONE;
                handler.showHovered(RootList.NONE);
            }
        });
        // Filters run before the handlers of the same node, which do not see what a filter consumes.
        pane.addEventFilter(MouseEvent.MOUSE_PRESSED, handler::pressed);
        pane.addEventFilter(MouseEvent.MOUSE_DRAGGED, handler::dragged);
        pane.addEventFilter(MouseEvent.MOUSE_RELEASED, handler::released);
        pane.addEventFilter(MouseEvent.MOUSE_MOVED, event -> handler.updateHover(event.getX(), event.getY()));
        pane.addEventFilter(MouseEvent.MOUSE_EXITED, event -> handler.showHovered(handler.dragged));
    }

    private void pressed(MouseEvent event) {
        if (event.getButton() != MouseButton.PRIMARY || event.isShiftDown()) {
            return;
        }
        int hit = find(event.getX(), event.getY());
        if (hit == RootList.NONE && event.getClickCount() != 2) {
            return;
        }
        event.consume();
        pane.requestFocus();
        model.beginGesture(); // moving a root that was just added belongs to the same step
        if (hit != RootList.NONE) {
            model.selectRoot(hit);
        } else if (!model.addRoot(model.geometry().point(event.getX(), event.getY()))) {
            model.endGesture();
            return;
        }
        dragged = model.selectedRoot();
        Root position = model.roots().find(dragged).orElseThrow().position();
        offsetX = model.geometry().x(position.re()) - event.getX();
        offsetY = model.geometry().y(position.im()) - event.getY();
        showHovered(dragged);
    }

    private void dragged(MouseEvent event) {
        if (dragged == RootList.NONE) {
            return;
        }
        event.consume();
        if (!event.isStillSincePress()) { // otherwise a click with a slightly unsteady hand
            Root target = model.geometry().point(event.getX() + offsetX, event.getY() + offsetY);
            model.moveRoot(dragged, target.re(), target.im());
        }
    }

    private void released(MouseEvent event) {
        if (event.getButton() != MouseButton.PRIMARY) {
            return;
        }
        if (dragged != RootList.NONE) {
            event.consume();
            dragged = RootList.NONE;
            model.endGesture();
            updateHover(event.getX(), event.getY());
        } else if (event.isStillSincePress() && !event.isShiftDown()) {
            model.selectRoot(RootList.NONE); // a click on empty space
        }
    }

    private void updateHover(double x, double y) {
        showHovered(find(x, y));
    }

    private void showHovered(int root) {
        pane.rootHandles().setHovered(root);
        pane.setCursor(root == RootList.NONE ? null : dragged == RootList.NONE ? Cursor.OPEN_HAND : Cursor.CLOSED_HAND);
    }

    private int find(double x, double y) {
        return model.handlesVisibleProperty().get()
                ? HandleHitTest.find(model.roots().entries(), model.selectedRoot(), model.geometry(), x, y)
                : RootList.NONE;
    }
}
