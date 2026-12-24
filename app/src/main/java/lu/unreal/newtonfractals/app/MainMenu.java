package lu.unreal.newtonfractals.app;

import javafx.beans.value.ObservableValue;
import javafx.scene.control.CheckMenuItem;
import javafx.scene.control.Menu;
import javafx.scene.control.MenuBar;
import javafx.scene.control.MenuItem;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.input.KeyCombination;

import java.util.ArrayList;
import java.util.List;

/** The menu bar. JavaFX also runs the keyboard shortcuts of its items. */
final class MainMenu extends MenuBar {

    /** What the window does for some of the items. */
    record Actions(Runnable undo, Runnable redo, Runnable exportImage, Runnable openRender, Runnable showControls,
                   Runnable exit) {
    }

    private final Menu edit;
    /** The items for editing that every fractal has. */
    private final List<MenuItem> common;

    MainMenu(ExplorerModel model, SceneDocument document, Actions actions) {
        Menu file = new Menu("File", null,
                item("New", "Ctrl+N", document::newScene),
                item("Open...", "Ctrl+O", document::open),
                item("Save", "Ctrl+S", document::save),
                item("Save as...", "Ctrl+Shift+S", document::saveAs),
                new SeparatorMenuItem(),
                item("Export image...", "Ctrl+E", actions.exportImage()),
                item("Open render...", "Ctrl+Shift+O", actions.openRender()),
                new SeparatorMenuItem(),
                item("Exit", null, actions.exit()));
        common = List.of(enabledIf(model.canUndoProperty(), item("Undo", "Ctrl+Z", actions.undo())),
                enabledIf(model.canRedoProperty(), item("Redo", "Ctrl+Y", actions.redo())));
        edit = new Menu("Edit", null, common.toArray(MenuItem[]::new));
        CheckMenuItem handles = new CheckMenuItem("Show handles");
        handles.selectedProperty().bindBidirectional(model.handlesVisibleProperty());
        Menu view = new Menu("View", null, item("Reset view", "Home", model::resetViewport), handles);
        Menu help = new Menu("Help", null, item("Mouse and keyboard", "F1", actions.showControls()));
        getMenus().addAll(file, edit, view, help);
    }

    /** From now on, there are the items for editing this fractal. */
    void show(FractalControls ofFractal) {
        List<MenuItem> items = new ArrayList<>(common);
        if (!ofFractal.editItems().isEmpty()) {
            items.add(new SeparatorMenuItem());
            items.addAll(ofFractal.editItems());
        }
        edit.getItems().setAll(items);
    }

    /** @param shortcut null if there is none */
    static MenuItem item(String text, String shortcut, Runnable action) {
        MenuItem item = new MenuItem(text);
        if (shortcut != null) {
            item.setAccelerator(KeyCombination.valueOf(shortcut));
        }
        item.setOnAction(event -> action.run());
        return item;
    }

    static MenuItem enabledIf(ObservableValue<Boolean> condition, MenuItem item) {
        item.disableProperty().bind(condition.map(enabled -> !enabled));
        return item;
    }
}
