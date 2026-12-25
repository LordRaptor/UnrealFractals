package lu.unreal.fractals.app;

import javafx.event.EventHandler;
import javafx.scene.Cursor;
import javafx.scene.control.MenuItem;
import javafx.scene.control.TitledPane;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import lu.unreal.fractals.fractal.newton.Root;

import java.util.List;

/** The roots, A, the polynomial and the small picture of the other side in the window. */
final class NewtonControls implements FractalControls {

    private static final List<InputHelp> MAP_HELP = List.of(
            new InputHelp("Choose the root that the map is about", "Click its handle or its number, or use Map of"),
            new InputHelp("Move a root", "Drag its handle"),
            RootsControls.SNAP_HELP,
            new InputHelp("Open the Newton fractal of a point", "Double-click the point"),
            new InputHelp("Change to the other side", "Click its small picture"),
            new InputHelp("Delete the selected root", "Delete"));

    private final NewtonModel newton;
    private final UserSettings settings;
    private final RootsControls roots;
    private final NewtonSideSection onMap;
    private final NewtonSideSection onPicture;
    private final RootHandles handles = new RootHandles();
    /** Null until it is needed. */
    private RootMouseHandler mouse;

    NewtonControls(NewtonModel newton, UserSettings settings) {
        this.newton = newton;
        this.settings = settings;
        roots = new RootsControls(newton, settings, "", "How close to a root the calculation stops");
        onMap = new NewtonSideSection(newton, settings, true);
        onPicture = new NewtonSideSection(newton, settings, false);
    }

    @Override
    public List<TitledPane> sections() {
        return List.of(roots.roots(), onMap.section(), roots.factor(), onPicture.section());
    }

    @Override
    public List<TitledPane> lastSections() {
        return List.of(roots.polynomial());
    }

    @Override
    public RootHandles handles() {
        return handles;
    }

    @Override
    public void placeHandles(CanvasGeometry geometry) {
        handles.update(newton.roots(), newton.selectedRoot(), geometry);
    }

    @Override
    public EventHandler<MouseEvent> mouseHandler(PreviewPane pane) {
        mouse = new RootMouseHandler(pane, handles, newton, settings::notation, PlaceTest.NEVER);
        return event -> {
            if (newton.isMapShown() && event.getEventType() == MouseEvent.MOUSE_PRESSED && event.getClickCount() == 2
                    && event.getButton() == MouseButton.PRIMARY && !event.isShiftDown()
                    && (newton.content().isMapDefined() || mouse.find(event.getX(), event.getY()) != RootList.NONE)) {
                event.consume();
                pane.requestFocus();
                openPicture(event.getX(), event.getY());
            } else {
                mouse.handle(event);
            }
        };
    }

    /** Puts the root of the map there, unless there is one already, and shows its Newton fractal. */
    private void openPicture(double x, double y) {
        int hit = mouse.find(x, y);
        if (hit == RootList.NONE) {
            Root place = newton.rootAt(x, y);
            newton.open(place.re(), place.im());
        } else {
            newton.selectRoot(hit);
            newton.showOtherSide();
        }
    }

    @Override
    public void windowLeft() {
        if (mouse != null) {
            mouse.windowLeft();
        }
    }

    @Override
    public Cursor cursor() {
        return mouse == null ? null : mouse.cursor();
    }

    @Override
    public String hint() {
        if (newton.isMapShown()) {
            return newton.content().isMapDefined() ? "" : "The map of a root needs at least 3 roots. Double-click to add one";
        }
        return newton.roots().isEmpty() ? "Double-click to place a root" : "";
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
        return newton.isMapShown() ? MAP_HELP : RootsControls.HELP;
    }

    /** The small picture that is visible now if its section is unfolded. */
    OtherSidePicture otherSide() {
        return (newton.isMapShown() ? onMap : onPicture).picture();
    }

    @Override
    public void close() {
        onMap.close();
        onPicture.close();
    }
}
