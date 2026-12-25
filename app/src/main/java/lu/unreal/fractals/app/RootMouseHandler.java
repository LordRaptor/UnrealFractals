package lu.unreal.fractals.app;

import javafx.event.EventHandler;
import javafx.event.EventType;
import javafx.geometry.Point2D;
import javafx.scene.Cursor;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import lu.unreal.fractals.fractal.newton.Root;

import java.util.Optional;
import java.util.function.Supplier;
import java.util.stream.Stream;

/**
 * Adds, selects and drags roots in the preview. Sees the mouse events before {@link NavigationHandler}, and consumes those
 * that belong to a root. During a drag there is a grid, and while Shift is held down, the root is always on one of its crossings.
 */
final class RootMouseHandler implements EventHandler<MouseEvent> {

    private final PreviewPane pane;
    private final RootHandles handles;
    private final RootsModel rootsModel;
    private final Supplier<Notation> notation;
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
    /** Where the dragged root was in the beginning. */
    private Root start;
    /**
     * Where the dragged root would be on the canvas without snapping, or null as long as only a movement of the mouse can tell: before
     * the first one, and after {@link #windowLeft}.
     */
    private Point2D wanted;
    private boolean isSnapping;
    /** The view for which the crossing was looked for. */
    private CanvasGeometry snappedIn;
    /** Whether the dragged root is on a crossing of the grid because of that. */
    private boolean isOnCrossing;
    private int hovered = RootList.NONE;

    /**
     * @param notation that of the grid
     * @param covered  tells whether something else is above the roots at a place of the canvas
     */
    RootMouseHandler(PreviewPane pane, RootHandles handles, RootsModel rootsModel, Supplier<Notation> notation, PlaceTest covered) {
        this.pane = pane;
        this.handles = handles;
        this.rootsModel = rootsModel;
        this.notation = notation;
        this.covered = covered;
        model = rootsModel.explorer();
        model.gestureProperty().subscribe((before, active) -> {
            if (!active && dragged != RootList.NONE) {
                dragged = RootList.NONE;
                updateHover();
            }
        });
        model.stateProperty().subscribe(state -> {
            if (dragged != RootList.NONE && rootsModel.roots().find(dragged).isEmpty()) {
                pane.hideDragGrid(); // it was deleted meanwhile
            }
        });
        pane.addEventFilter(KeyEvent.ANY, this::keyChanged);
        // This changes last, so everything else already fits the new view. Moving the root changes it again, but not the view.
        model.previewRequestProperty().subscribe(request -> {
            if (dragged != RootList.NONE && wanted != null && isSnapping && !model.geometry().equals(snappedIn)) {
                moveDragged();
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
        start = rootsModel.roots().find(dragged).orElseThrow().position();
        offsetX = model.geometry().x(start.re()) - event.getX();
        offsetY = model.geometry().y(start.im()) - event.getY();
        wanted = null;
        isOnCrossing = false;
        showHovered(dragged);
    }

    private void dragged(MouseEvent event) {
        if (dragged == RootList.NONE) {
            return;
        }
        event.consume();
        if (!event.isStillSincePress()) { // otherwise a click with a slightly unsteady hand
            wanted = new Point2D(event.getX() + offsetX, event.getY() + offsetY);
            isSnapping = event.isShiftDown();
            moveDragged();
        }
    }

    /** Shift has an effect at once, and not only with the next movement. The key repeats while it is held down. */
    private void keyChanged(KeyEvent event) {
        if (event.getCode() != KeyCode.SHIFT || event.getEventType() == KeyEvent.KEY_TYPED) {
            return;
        }
        boolean isDown = event.getEventType() == KeyEvent.KEY_PRESSED;
        if (dragged != RootList.NONE && wanted != null && isDown != isSnapping) {
            isSnapping = isDown;
            moveDragged();
        }
    }

    /**
     * From now on, the button may be released without this being told. The next movement of the mouse says whether it was, and until then
     * nothing else moves the root. The drag does not end here, because the button can still be down.
     */
    void windowLeft() {
        wanted = null;
    }

    private void moveDragged() {
        snappedIn = model.geometry();
        Root free = rootsModel.rootAt(wanted.getX(), wanted.getY());
        Optional<Root> crossing = isSnapping ? crossingNear(free) : Optional.empty();
        Root target = crossing.orElse(free);
        if (rootsModel.moveRoot(dragged, target.re(), target.im())) {
            isOnCrossing = crossing.isPresent();
        }
        rootsModel.roots().find(dragged).map(RootEntry::position)
                .ifPresent(now -> pane.showDragGrid(now.re(), now.im(), isOnCrossing, notation.get()));
    }

    /**
     * With the same distance and angle as another root, it has to be exactly there. The two could differ in the last digit otherwise,
     * which nobody can see. The same is true for the place where the drag began.
     */
    private Optional<Root> crossingNear(Root place) {
        Optional<Root> crossing = new DragGrid(model.geometry(), notation.get()).nearest(place.re(), place.im())
                .map(nearest -> new Root(nearest.x(), nearest.y()));
        if (notation.get() != Notation.POLAR) {
            return crossing;
        }
        return crossing.map(calculated -> {
            PolarPoint numbers = PolarPoint.of(calculated.re(), calculated.im());
            Stream<Root> others = rootsModel.roots().entries().stream().filter(root -> root.id() != dragged)
                    .map(RootEntry::position);
            return Stream.concat(others, Stream.of(start))
                    .filter(known -> PolarPoint.of(known.re(), known.im()).equals(numbers)).findFirst().orElse(calculated);
        });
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
