package lu.unreal.fractals.app;

import javafx.event.EventHandler;
import javafx.scene.Cursor;
import javafx.scene.control.MenuItem;
import javafx.scene.control.TitledPane;
import javafx.scene.input.MouseEvent;

import java.util.List;

/** The roots, A and the polynomial in the window. */
final class NewtonControls implements FractalControls {

    private final NewtonModel newton;
    private final RootsControls roots;
    private final RootHandles handles = new RootHandles();
    /** Null until it is needed. */
    private RootMouseHandler mouse;

    NewtonControls(NewtonModel newton, UserSettings settings) {
        this.newton = newton;
        roots = new RootsControls(newton, settings, "", "How close to a root the calculation stops");
    }

    @Override
    public List<TitledPane> sections() {
        return List.of(roots.roots(), roots.factor());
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
        mouse = new RootMouseHandler(pane, handles, newton, PlaceTest.NEVER);
        return mouse;
    }

    @Override
    public Cursor cursor() {
        return mouse == null ? null : mouse.cursor();
    }

    @Override
    public String hint() {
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
        return RootsControls.HELP;
    }
}
