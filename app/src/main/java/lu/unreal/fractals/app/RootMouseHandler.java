package lu.unreal.fractals.app;

import javafx.event.EventHandler;
import javafx.event.EventType;
import javafx.geometry.Point2D;
import javafx.scene.Cursor;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import lu.unreal.fractals.fractal.newton.Root;

/**
 * Adds, selects and drags roots in the preview. Sees the mouse events before {@link NavigationHandler}, and consumes those
 * that belong to a root.
 */
final class RootMouseHandler implements EventHandler<MouseEvent> {

    private final PreviewPane pane;
    private final RootHandles handles;
    private final RootsModel rootsModel;
    private final PlaceTest covered;
    private final ExplorerModel model;
    /** The root being dragged, or {@link RootList#NONE}. */
    private int dragged = RootList.NONE;
    /** Whether that was there before the button was pressed, and was not added with a double click. */
    private boolean wasThere;
    /** Whether the button was pressed here and not on something else, or before the picture with the roots was shown. */
    private boolean isPressed;
    /** From the pointer to the center of the handle, so that a handle does not jump when it is grabbed at its edge. */
    private double offsetX;
    private double offsetY;
    private int hovered = RootList.NONE;

    /** @param covered tells whether something else is above the roots at a place of the canvas */
    RootMouseHandler(PreviewPane pane, RootHandles handles, RootsModel rootsModel, PlaceTest covered) {
        this.pane = pane;
        this.handles = handles;
        this.rootsModel = rootsModel;
        this.covered = covered;
        model = rootsModel.explorer();
        model.gestureProperty().subscribe((before, active) -> {
            if (!active && dragged != RootList.NONE) {
                dragged = RootList.NONE;
                updateHover();
            }
        });
        // Handles can also come and go while the pointer rests.
        model.stateProperty().subscribe(this::updateHover);
        model.geometryProperty().subscribe(this::updateHover);
        model.handlesVisibleProperty().subscribe(this::updateHover);
    }

    boolean isDragging() {
        return dragged != RootList.NONE;
    }

    /** Null if there is no root under the pointer. */
    Cursor cursor() {
        return dragged != RootList.NONE ? Cursor.CLOSED_HAND : hovered != RootList.NONE ? Cursor.OPEN_HAND : null;
    }

    /** Looks again which root is under the pointer. */
    private void updateHover() {
        if (dragged == RootList.NONE) {
            Point2D pointer = pane.pointerProperty().get();
            int nowHovered = pointer == null ? RootList.NONE : find(pointer.getX(), pointer.getY());
            if (nowHovered != hovered) {
                showHovered(nowHovered);
            }
        }
    }

    @Override
    public void handle(MouseEvent event) {
        EventType<? extends MouseEvent> type = event.getEventType();
        if (type == MouseEvent.MOUSE_PRESSED) {
            pressed(event);
        } else if (type == MouseEvent.MOUSE_DRAGGED) {
            dragged(event);
        } else if (type == MouseEvent.MOUSE_RELEASED) {
            released(event);
        } else if (type == MouseEvent.MOUSE_MOVED) {
            showHovered(find(event.getX(), event.getY()));
        } else if (type == MouseEvent.MOUSE_EXITED) {
            showHovered(dragged);
        }
    }

    private void pressed(MouseEvent event) {
        if (event.getButton() != MouseButton.PRIMARY || event.isShiftDown() || !rootsModel.areRootsShown()) {
            return;
        }
        isPressed = true;
        int hit = find(event.getX(), event.getY());
        if (hit == RootList.NONE && event.getClickCount() != 2) {
            return;
        }
        event.consume();
        pane.requestFocus();
        model.beginGesture(); // moving a root that was just added belongs to the same step
        if (hit != RootList.NONE) {
            if (!rootsModel.isAboutSelectedRoot()) { // otherwise only when it is clear that this is no drag
                rootsModel.selectRoot(hit);
            }
        } else if (!rootsModel.addRoot(rootsModel.rootAt(event.getX(), event.getY()))) {
            model.endGesture();
            return;
        }
        wasThere = hit != RootList.NONE;
        dragged = wasThere ? hit : rootsModel.roots().entries().getLast().id();
        Root position = rootsModel.roots().find(dragged).orElseThrow().position();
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
            Root target = rootsModel.rootAt(event.getX() + offsetX, event.getY() + offsetY);
            rootsModel.moveRoot(dragged, target.re(), target.im());
        }
    }

    private void released(MouseEvent event) {
        if (event.getButton() != MouseButton.PRIMARY) {
            return;
        }
        boolean wasPressed = isPressed;
        isPressed = false;
        if (dragged != RootList.NONE) {
            event.consume();
            int clicked = wasThere && event.isStillSincePress() ? dragged : RootList.NONE;
            dragged = RootList.NONE;
            model.endGesture();
            if (rootsModel.isAboutSelectedRoot() && clicked != RootList.NONE) {
                rootsModel.selectRoot(clicked);
            }
            showHovered(find(event.getX(), event.getY()));
        } else if (wasPressed && event.isStillSincePress() && !event.isShiftDown()) {
            rootsModel.selectRoot(RootList.NONE); // a click on empty space
        }
    }

    private void showHovered(int root) {
        hovered = root;
        handles.setHovered(root, dragged == RootList.NONE);
        pane.updateCursor();
    }

    /** The root that can be grabbed at this place, or {@link RootList#NONE}. */
    int find(double x, double y) {
        return rootsModel.isShown() && rootsModel.areRootsShown() && model.handlesVisibleProperty().get()
                && !covered.isTrueAt(x, y)
                ? RootHitTest.find(rootsModel.roots().entries(), rootsModel.selectedRoot(), model.geometry(), x, y)
                : RootList.NONE;
    }
}
