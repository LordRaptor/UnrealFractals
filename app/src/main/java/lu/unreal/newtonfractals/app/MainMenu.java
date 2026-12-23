package lu.unreal.newtonfractals.app;

import javafx.beans.value.ObservableValue;
import javafx.scene.control.Menu;
import javafx.scene.control.MenuBar;
import javafx.scene.control.MenuItem;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.input.KeyCombination;

/** The menu bar. JavaFX also runs the keyboard shortcuts of its items. */
final class MainMenu extends MenuBar {

    MainMenu(ExplorerModel model, SceneDocument document, Runnable undo, Runnable redo, Runnable exit) {
        Menu file = new Menu("File", null,
                item("New", "Ctrl+N", document::newScene),
                item("Open...", "Ctrl+O", document::open),
                new SeparatorMenuItem(),
                item("Save", "Ctrl+S", document::save),
                item("Save as...", "Ctrl+Shift+S", document::saveAs),
                new SeparatorMenuItem(),
                item("Exit", null, exit));
        Menu edit = new Menu("Edit", null,
                enabledIf(model.canUndoProperty(), item("Undo", "Ctrl+Z", undo)),
                enabledIf(model.canRedoProperty(), item("Redo", "Ctrl+Y", redo)));
        getMenus().addAll(file, edit);
    }

    private static MenuItem item(String text, String shortcut, Runnable action) {
        MenuItem item = new MenuItem(text);
        if (shortcut != null) {
            item.setAccelerator(KeyCombination.valueOf(shortcut));
        }
        item.setOnAction(event -> action.run());
        return item;
    }

    private static MenuItem enabledIf(ObservableValue<Boolean> condition, MenuItem item) {
        item.disableProperty().bind(condition.map(enabled -> !enabled));
        return item;
    }
}
