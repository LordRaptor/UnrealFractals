package lu.unreal.newtonfractals.app;

import javafx.css.PseudoClass;
import javafx.scene.Group;
import javafx.scene.layout.Pane;
import javafx.scene.paint.Color;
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

    RootHandles() {
        setMouseTransparent(true);
    }

    /** @param id the root under the pointer, or {@link RootList#NONE} */
    void setHovered(int id) {
        hovered = id;
        handles.forEach((root, handle) -> handle.setHovered(root == id));
    }

    /** Puts all handles where their roots are now. */
    void update(RootList roots, int selected, CanvasGeometry geometry) {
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
            handle.setHovered(entry.id() == hovered);
            handle.setSelected(entry.id() == selected);
            handle.setViewOrder(entry.id() == selected ? -1 : 0); // the lowest is drawn on top
        }
    }

    static Color toColor(int rgb) {
        return Color.rgb(rgb >> 16 & 0xFF, rgb >> 8 & 0xFF, rgb & 0xFF);
    }

    static int toRgb(Color color) {
        return (int) Math.round(color.getRed() * 255) << 16 | (int) Math.round(color.getGreen() * 255) << 8
                | (int) Math.round(color.getBlue() * 255);
    }

    /** A disc in the color of the root. The white ring with a dark edge is visible on any background. */
    private static final class Handle extends Group {

        private static final double RADIUS = 5.5;
        private static final double HOVERED_RADIUS = 7;

        /** The rings of a selected handle, from below to the top. */
        private final Circle haloEdge = circle("halo-edge");
        private final Circle halo = circle("halo");
        private final Circle edge = circle("edge");
        private final Circle ring = circle("ring");
        private final Circle disc = circle("disc");

        Handle() {
            getStyleClass().add("root-handle");
            setManaged(false);
            getChildren().addAll(haloEdge, halo, edge, ring, disc);
        }

        void setSelected(boolean selected) {
            pseudoClassStateChanged(SELECTED, selected);
            haloEdge.setVisible(selected);
            halo.setVisible(selected);
        }

        void setHovered(boolean hovered) {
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
            double margin = 2 * HandleHitTest.GRAB_RADIUS;
            boolean near = x > -margin && y > -margin && x < geometry.width() + margin && y < geometry.height() + margin;
            setVisible(near); // positions far outside could be too large for the graphics card
            if (near) {
                setLayoutX(x);
                setLayoutY(y);
            }
            disc.setFill(toColor(entry.rgb()));
        }

        private static Circle circle(String styleClass) {
            Circle circle = new Circle();
            circle.getStyleClass().add(styleClass);
            return circle;
        }
    }
}
