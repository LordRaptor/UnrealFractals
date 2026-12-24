package lu.unreal.newtonfractals.app;

import javafx.scene.Scene;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyCodeCombination;
import javafx.scene.input.KeyCombination;
import javafx.scene.input.KeyEvent;

/** Undo and redo for every window that changes the scene. While something is being typed, that is undone first. */
final class UndoKeys {

    private static final KeyCombination UNDO = new KeyCodeCombination(KeyCode.Z, KeyCombination.CONTROL_DOWN);
    private static final KeyCombination REDO = new KeyCodeCombination(KeyCode.Y, KeyCombination.CONTROL_DOWN);
    private static final KeyCombination OTHER_REDO =
            new KeyCodeCombination(KeyCode.Z, KeyCombination.CONTROL_DOWN, KeyCombination.SHIFT_DOWN);

    private UndoKeys() {
    }

    /** Does what the key is for, or returns false if it is for something else. */
    static boolean handle(KeyEvent event, Scene scene, ExplorerModel model) {
        if (UNDO.match(event)) {
            undo(scene, model);
        } else if (REDO.match(event) || OTHER_REDO.match(event)) {
            redo(scene, model);
        } else {
            return false;
        }
        return true;
    }

    static void undo(Scene scene, ExplorerModel model) {
        if (!(scene.getFocusOwner() instanceof NumberField field && field.undoTyping())) {
            model.undo();
        }
    }

    static void redo(Scene scene, ExplorerModel model) {
        if (!(scene.getFocusOwner() instanceof NumberField field && field.redoTyping())) {
            model.redo();
        }
    }
}
