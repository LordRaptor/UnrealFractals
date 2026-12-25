package lu.unreal.fractals.app;

import javafx.event.EventHandler;
import javafx.scene.Cursor;
import javafx.scene.Node;
import javafx.scene.control.MenuItem;
import javafx.scene.control.TitledPane;
import javafx.scene.input.MouseEvent;

import java.util.List;

/**
 * What one kind of fractal adds to the window: its part of the sidebar, and what can be done in the picture. The window uses
 * it only while such a fractal is shown, and asks again each time, so nodes and menu items must always be the same objects.
 */
interface FractalControls {

    /** One line in the list of what the mouse and the keyboard do. */
    record InputHelp(String action, String input) {
    }

    /** Sections for the sidebar, above those that all fractals have. See {@link Settings#folding}. */
    List<TitledPane> sections();

    /** Less important sections, below the others. */
    default List<TitledPane> lastSections() {
        return List.of();
    }

    /** Drawn over the picture. Must not receive the mouse, see {@link #mouseHandler}. */
    Node handles();

    /** Puts the handles where they belong now. Called at most once per screen update. */
    void placeHandles(CanvasGeometry geometry);

    /**
     * Reacts to the mouse in the picture. It sees the events before the navigation does, and has to consume those that it
     * uses. Called once.
     */
    EventHandler<MouseEvent> mouseHandler(PreviewPane pane);

    /** The window lost the focus. If the mouse button is released now, nobody may see it. */
    default void windowLeft() {
    }

    /** For what is under the mouse, or null. Call {@link PreviewPane#updateCursor} when it changes. */
    default Cursor cursor() {
        return null;
    }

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

    /** The window is gone. Has to stop everything in the background. */
    default void close() {
    }
}
