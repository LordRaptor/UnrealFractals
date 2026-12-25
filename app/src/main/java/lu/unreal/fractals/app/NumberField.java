package lu.unreal.fractals.app;

import javafx.css.PseudoClass;
import javafx.scene.Scene;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;

import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * A text field for a value that lives in the model. Valid input takes effect while typing. Invalid input is marked and
 * replaced by the current value when leaving the field or pressing Enter or Escape.
 *
 * <p>For undo in the model, everything typed until then is one step. While typing, the field undoes its own input.
 */
final class NumberField extends TextField {

    private static final PseudoClass INVALID = PseudoClass.getPseudoClass("invalid");

    private final ExplorerModel model;
    private final Supplier<String> current;
    private final Predicate<String> apply;
    /** The text before the user started typing. */
    private String original = "";
    /** Whether something was typed since the last {@link #finish}, even if the text is the same again. */
    private boolean edited;
    /** While the input is being applied, the model must not overwrite what the user is typing. */
    private boolean applying;

    /**
     * @param current the value in the model, as text
     * @param apply   changes the model, or returns false if the text is not a valid value
     */
    NumberField(String id, ExplorerModel model, Supplier<String> current, Predicate<String> apply) {
        this.model = model;
        this.current = current;
        this.apply = apply;
        setId(id);
        getStyleClass().add("number-field");
        refresh();
        textProperty().subscribe((before, after) -> textChanged(after));
        setOnAction(event -> finish());
        // Unlike focusedProperty, this does not change when the user switches to another window and back.
        sceneProperty().flatMap(Scene::focusOwnerProperty).subscribe(focusOwner -> {
            if (focusOwner != this) {
                finish();
            }
        });
        addEventHandler(KeyEvent.KEY_PRESSED, event -> {
            if (event.getCode() == KeyCode.ESCAPE) {
                finish();
            }
        });
    }

    /** Shows the value in the model. Call this whenever it has changed. */
    void refresh() {
        if (applying) {
            return;
        }
        String text = current.get();
        original = text;
        if (!text.equals(getText())) {
            applying = true; // not input from the user
            setText(text);
            applying = false;
        }
        pseudoClassStateChanged(INVALID, false);
    }

    /** Whether something is being typed. Then Enter, Escape and leaving the field end that. */
    boolean isEdited() {
        return edited;
    }

    /** Undoes the last input. Returns false if nothing was typed, so that undo is meant for the scene. */
    boolean undoTyping() {
        if (getText().equals(original) || !isUndoable()) {
            return false;
        }
        undo();
        return true;
    }

    boolean redoTyping() {
        if (!isRedoable()) {
            return false;
        }
        redo();
        return true;
    }

    private void finish() {
        if (edited) {
            edited = false;
            refresh();
            model.finishInput();
        }
    }

    private void textChanged(String text) {
        if (applying) {
            return;
        }
        edited = true;
        applying = true;
        try {
            pseudoClassStateChanged(INVALID, !model.edit(this, () -> apply.test(text)));
        } finally {
            applying = false;
        }
    }
}
