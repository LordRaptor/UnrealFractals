package lu.unreal.newtonfractals.app;

import java.util.List;

/** Finds the root handle under the pointer. */
final class HandleHitTest {

    /** Size of a handle in JavaFX units, so independent of zoom and display scaling. */
    static final double VISIBLE_RADIUS = 9;
    /** How far from the center a handle can still be grabbed. */
    static final double GRAB_RADIUS = 15;

    private HandleHitTest() {
    }

    /**
     * Handles are drawn in the order of the list, with the selected one on top. Where several are visible the topmost
     * wins. Just outside of all of them the nearest one does, or the topmost if they are at the same place.
     *
     * @return the id of the root, or {@link RootList#NONE}
     */
    static int find(List<RootEntry> entries, int selected, CanvasGeometry geometry, double x, double y) {
        int visible = RootList.NONE;
        int nearest = RootList.NONE;
        double smallest = GRAB_RADIUS;
        for (RootEntry entry : entries) {
            double distance = Math.hypot(geometry.x(entry.position().re()) - x, geometry.y(entry.position().im()) - y);
            boolean onTop = entry.id() == selected;
            if (distance <= VISIBLE_RADIUS && (onTop || visible != selected || visible == RootList.NONE)) {
                visible = entry.id();
            }
            if (distance < smallest || distance == smallest && (onTop || nearest != selected)) {
                smallest = distance;
                nearest = entry.id();
            }
        }
        return visible != RootList.NONE ? visible : nearest;
    }
}
