package lu.unreal.fractals.app;

import javafx.css.PseudoClass;
import javafx.scene.Group;
import javafx.scene.control.Label;
import javafx.scene.layout.Pane;
import javafx.scene.shape.Circle;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Draws a handle on each root. {@link RootMouseHandler} reacts to the mouse, because a handle can also be grabbed a little
 * outside of what is visible.
 */
final class RootHandles extends Pane {

    private static final PseudoClass SELECTED = PseudoClass.getPseudoClass("selected");

    /** By the id of the root. */
    private final Map<Integer, Handle> handles = new HashMap<>();
    private int hovered = RootList.NONE;
    private boolean isNamed;
    /** Of the canvas. This pane itself has no size. */
    private double width;

    RootHandles() {
        setMouseTransparent(true);
    }

    /** @param id the root under the pointer, or {@link RootList#NONE} */
    void setHovered(int id) {
        setHovered(id, true);
    }

    /** @param named whether its number is shown, too, which would be in the way while it is dragged */
    void setHovered(int id, boolean named) {
        hovered = id;
        isNamed = named;
        handles.forEach((root, handle) -> handle.setHovered(root == id, named, width));
    }

    /** Puts all handles where their roots are now. */
    void update(RootList roots, int selected, CanvasGeometry geometry) {
        width = geometry.width();
        List<RootEntry> entries = roots.entries();
        entries.forEach(entry -> handles.computeIfAbsent(entry.id(), id -> new Handle()));
        handles.keySet().removeIf(id -> roots.find(id).isEmpty());
        List<Handle> inOrder = entries.stream().map(entry -> handles.get(entry.id())).toList();
        if (!getChildren().equals(inOrder)) {
            getChildren().setAll(inOrder);
        }
        for (RootEntry entry : entries) {
            Handle handle = handles.get(entry.id());
            handle.show(entry, geometry);
            handle.setName("Root " + (entries.indexOf(entry) + 1) + "  " + ColorCodes.hex(entry.rgb()));
            handle.setHovered(entry.id() == hovered, isNamed, width);
            handle.setSelected(entry.id() == selected);
            // The lowest is drawn on top. The one under the pointer is that which would be grabbed.
            handle.setViewOrder(entry.id() == hovered ? -2 : entry.id() == selected ? -1 : 0);
        }
    }

    /** A disc in the color of the root. The white ring with a dark edge is visible on any background. */
    private static final class Handle extends Group {

        private static final double RADIUS = 5.5;
        private static final double HOVERED_RADIUS = 7;
        /** From the middle to the text. */
        private static final double NAME_DISTANCE = 18;

        /** The rings of a selected handle, from below to the top. */
        private final Circle haloEdge = circle("halo-edge");
        private final Circle halo = circle("halo");
        private final Circle edge = circle("edge");
        private final Circle ring = circle("ring");
        private final Circle disc = circle("disc");
        /** Says which root it is, because the color is not enough for everybody. */
        private final Label name = new Label();

        Handle() {
            getStyleClass().add("root-handle");
            setManaged(false);
            name.getStyleClass().add("root-hint");
            name.setManaged(false);
            name.setVisible(false);
            getChildren().addAll(haloEdge, halo, edge, ring, disc, name);
        }

        void setName(String text) {
            name.setText(text);
        }

        void setSelected(boolean selected) {
            pseudoClassStateChanged(SELECTED, selected);
            haloEdge.setVisible(selected);
            halo.setVisible(selected);
        }

        /** @param width that of the canvas, so that the name finds a place inside of it */
        void setHovered(boolean hovered, boolean named, double width) {
            name.setVisible(hovered && named);
            if (name.isVisible()) {
                name.applyCss();
                name.autosize();
                boolean fits = getLayoutX() + NAME_DISTANCE + name.getWidth() <= width;
                name.relocate(fits ? NAME_DISTANCE : -NAME_DISTANCE - name.getWidth(), -name.getHeight() / 2);
            }
            double radius = hovered ? HOVERED_RADIUS : RADIUS;
            disc.setRadius(radius);
            ring.setRadius(radius + 2);
            edge.setRadius(radius + 3.5);
            halo.setRadius(radius + 6);
            haloEdge.setRadius(radius + 6);
        }

        void show(RootEntry entry, CanvasGeometry geometry) {
            double x = geometry.x(entry.position().re());
            double y = geometry.y(entry.position().im());
            double margin = 2 * CanvasGeometry.GRAB_RADIUS;
            boolean near = x > -margin && y > -margin && x < geometry.width() + margin && y < geometry.height() + margin;
            setVisible(near); // positions far outside could be too large for the graphics card
            if (near) {
                setLayoutX(x);
                setLayoutY(y);
            }
            disc.setFill(ColorCodes.toColor(entry.rgb()));
        }

        private static Circle circle(String styleClass) {
            Circle circle = new Circle();
            circle.getStyleClass().add(styleClass);
            return circle;
        }
    }
}
