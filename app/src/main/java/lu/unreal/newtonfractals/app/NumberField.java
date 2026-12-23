package lu.unreal.newtonfractals.app;

import javafx.css.PseudoClass;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;

import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * A text field for a value that lives in the model. Valid input takes effect while typing. Invalid input is marked and
 * replaced by the current value when leaving the field or pressing Enter or Escape.
 */
final class NumberField extends TextField {

    private static final PseudoClass INVALID = PseudoClass.getPseudoClass("invalid");

    private final Supplier<String> current;
    private final Predicate<String> apply;
    /** While the input is being applied, the model must not overwrite what the user is typing. */
    private boolean applying;

    /**
     * @param current the value in the model, as text
     * @param apply   changes the model, or returns false if the text is not a valid value
     */
    NumberField(Supplier<String> current, Predicate<String> apply) {
        this.current = current;
        this.apply = apply;
        getStyleClass().add("number-field");
        refresh();
        textProperty().subscribe((before, after) -> textChanged(after));
        setOnAction(event -> refresh());
        focusedProperty().subscribe((before, focused) -> {
            if (!focused) {
                refresh();
            }
        });
        addEventHandler(KeyEvent.KEY_PRESSED, event -> {
            if (event.getCode() == KeyCode.ESCAPE) {
                refresh();
            }
        });
    }

    /** Shows the value in the model. Call this whenever it has changed. */
    void refresh() {
        if (applying) {
            return;
        }
        String text = current.get();
        if (!text.equals(getText())) {
            applying = true; // not input from the user
            setText(text);
            applying = false;
        }
        pseudoClassStateChanged(INVALID, false);
    }

    private void textChanged(String text) {
        if (applying) {
            return;
        }
        applying = true;
        try {
            pseudoClassStateChanged(INVALID, !apply.test(text));
        } finally {
            applying = false;
        }
    }
}
