package lu.unreal.newtonfractals.app;

import javafx.scene.Node;
import javafx.scene.control.MenuItem;
import javafx.scene.control.TitledPane;

import java.util.List;

/** What one kind of fractal adds to the window: its part of the sidebar, and what can be done in the picture. */
interface FractalControls {

    /** One line in the list of what the mouse and the keyboard do. */
    record InputHelp(String action, String input) {
    }

    /** New sections for the sidebar, above those that all fractals have. See {@link Settings#folding}. */
    List<TitledPane> sections();

    /** Less important sections, below the others. */
    default List<TitledPane> lastSections() {
        return List.of();
    }

    /** Drawn over the picture. Must not receive the mouse, see {@link #install}. */
    Node handles();

    /** Puts the handles where they belong now. Called at most once per screen update. */
    void placeHandles(CanvasGeometry geometry);

    /**
     * Reacts to the mouse in the picture. This sees the events before the navigation does if it uses filters, and has to
     * consume those that it uses.
     */
    void install(PreviewPane pane);

    /** What to do if there is nothing to see, in the middle of the picture. Otherwise an empty text. */
    default String hint() {
        return "";
    }

    /** For the menu. */
    default List<MenuItem> editItems() {
        return List.of();
    }

    /** The Delete key was pressed, and not while typing. */
    default void deleteSelected() {
    }

    default List<InputHelp> help() {
        return List.of();
    }
}
