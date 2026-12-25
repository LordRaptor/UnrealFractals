package lu.unreal.fractals.app;

import javafx.event.EventHandler;
import javafx.scene.Cursor;
import javafx.scene.control.MenuItem;
import javafx.scene.control.TitledPane;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Pane;
import lu.unreal.fractals.app.PointSection.Known;
import lu.unreal.fractals.fractal.newton.NewtonFormula;

import java.util.List;

/** The point c, the start of the map, the roots and A in the window. */
final class NovaControls implements FractalControls {

    /** Worth a look with the roots and the A of a new scene. */
    static final List<Known> KNOWN = List.of(new Known("Islands", -0.46, 0.03), new Known("Chain", -0.44, 0),
            new Known("Dragons", -0.43, 0.06), new Known("Spirals", -0.284, 0.307), new Known("Clover", -0.144, 0.407),
            new Known("Newton fractal", 0, 0));

    private static final PointSection.Texts TEXTS = new PointSection.Texts("nova-c", "Picture of c",
            "The Nova fractal of the marked point.", "c: double-click to open its picture", "Interesting values",
            "Chosen for the roots of a new scene and A = 1. With others, look for the black areas on the map.");

    private final NovaModel nova;
    private final UserSettings settings;
    private final PointSection c;
    private final RootsControls roots;
    private final RootHandles rootHandles = new RootHandles();
    private final Pane handles;
    /** Null until they are needed. */
    private PointMouseHandler pointMouse;
    private RootMouseHandler rootMouse;

    NovaControls(NovaModel nova, UserSettings settings) {
        this.nova = nova;
        this.settings = settings;
        c = new PointSection(nova, settings, NewtonFormula.MAX_COORDINATE, TEXTS, KNOWN);
        c.add(new NovaStartChoice(nova, settings));
        roots = new RootsControls(nova, settings, "nova-", "The calculation stops at a step of this length times |A|");
        handles = new Pane(rootHandles, c.handles());
        handles.setMouseTransparent(true);
    }

    @Override
    public List<TitledPane> sections() {
        return List.of(c.section(), roots.roots(), roots.factor());
    }

    @Override
    public List<TitledPane> lastSections() {
        return List.of(roots.polynomial());
    }

    @Override
    public Pane handles() {
        return handles;
    }

    @Override
    public void placeHandles(CanvasGeometry geometry) {
        rootHandles.setVisible(nova.areRootsShown());
        rootHandles.update(nova.roots(), nova.selectedRoot(), geometry);
        c.placeHandle(geometry);
        // Whatever can be grabbed is on top, see isPointNearest.
        c.handles().setViewOrder(isPointNearest(geometry.x(nova.re()), geometry.y(nova.im())) ? -1 : 1);
    }

    @Override
    public EventHandler<MouseEvent> mouseHandler(PreviewPane pane) {
        pointMouse = new PointMouseHandler(pane, nova, c::showHovered,
                (x, y) -> isDraggingRoot() || !isPointNearest(x, y));
        rootMouse = new RootMouseHandler(pane, rootHandles, nova, settings::notation,
                (x, y) -> pointMouse.isDragging() || isPointNearest(x, y));
        return event -> {
            pointMouse.handle(event);
            if (!event.isConsumed()) {
                rootMouse.handle(event);
            }
        };
    }

    private boolean isDraggingRoot() {
        return rootMouse != null && rootMouse.isDragging();
    }

    /**
     * Whether c is meant at this place of the canvas, and not a root next to it. The nearest wins. If both are at the same place
     * it is c, unless the root was selected in the list. So each of them can always be moved away.
     */
    private boolean isPointNearest(double x, double y) {
        CanvasGeometry geometry = nova.explorer().geometry();
        double distance = Math.hypot(geometry.x(nova.re()) - x, geometry.y(nova.im()) - y);
        if (distance > CanvasGeometry.GRAB_RADIUS) {
            return false;
        }
        return !nova.areRootsShown() || nova.roots().entries().stream().noneMatch(root -> {
            double ofRoot = Math.hypot(geometry.x(root.position().re()) - x, geometry.y(root.position().im()) - y);
            return ofRoot < distance || ofRoot == distance && root.id() == nova.selectedRoot();
        });
    }

    @Override
    public void windowLeft() {
        if (rootMouse != null) {
            rootMouse.windowLeft();
        }
    }

    @Override
    public Cursor cursor() {
        Cursor ofPoint = pointMouse == null ? null : pointMouse.cursor();
        return ofPoint != null || rootMouse == null ? ofPoint : rootMouse.cursor();
    }

    @Override
    public String hint() {
        return !nova.roots().isEmpty() ? "" : nova.areRootsShown() ? "Double-click to place a root" : "Add a root in the sidebar";
    }

    @Override
    public List<MenuItem> editItems() {
        return roots.editItems();
    }

    @Override
    public void deleteSelected() {
        roots.deleteSelected();
    }

    @Override
    public List<InputHelp> help() {
        return List.of(new InputHelp("Change c", "Drag its handle, or drag on the small map"),
                new InputHelp("Open the picture of a point on the map", "Double-click the point"),
                new InputHelp("Change to the other side", "Click its small picture"),
                new InputHelp("Zoom the small map", "Turn the mouse wheel over it"),
                new InputHelp("Add a root to the picture", "Double-click an empty place"),
                new InputHelp("Move a root", "Drag its handle"),
                RootsControls.SNAP_HELP,
                new InputHelp("Delete the selected root", "Delete"));
    }

    OtherSidePicture otherSide() {
        return c.otherSide();
    }

    RootHandles rootHandles() {
        return rootHandles;
    }

    @Override
    public void close() {
        c.close();
    }
}
