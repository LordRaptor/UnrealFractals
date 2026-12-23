package lu.unreal.newtonfractals.app;

import javafx.application.Platform;
import javafx.collections.ListChangeListener;
import javafx.scene.control.ColorPicker;
import javafx.scene.control.Tooltip;
import javafx.stage.Stage;
import javafx.stage.Window;

import java.util.function.IntConsumer;
import java.util.function.IntSupplier;

/** A button with a color that lives in the model. It opens a palette to choose another one. */
final class ColorButton extends ColorPicker {

    private final IntSupplier current;

    /**
     * @param current the color in the model, as 0xRRGGBB
     * @param change  changes the model
     */
    ColorButton(String id, String description, IntSupplier current, IntConsumer change) {
        this.current = current;
        setId(id);
        getStyleClass().addAll("button", "color-button");
        setTooltip(new Tooltip(description));
        refresh();
        setOnAction(event -> change.accept(RootHandles.toRgb(getValue())));
        // The window for custom colors shows its color here before it is chosen, and leaves it when it is just closed.
        ListChangeListener<Window> windowClosed = changes -> {
            while (changes.next()) {
                if (changes.getRemoved().stream().anyMatch(window -> window instanceof Stage)) {
                    refreshLater();
                }
            }
        };
        showingProperty().subscribe((before, showing) -> {
            if (showing) {
                Window.getWindows().addListener(windowClosed);
            } else {
                Window.getWindows().removeListener(windowClosed);
                refreshLater();
            }
        });
    }

    /** Shows the color in the model. Call this whenever it has changed. */
    void refresh() {
        setValue(RootHandles.toColor(current.getAsInt()));
    }

    /** A chosen color reaches the model only after everything was closed. */
    private void refreshLater() {
        Platform.runLater(this::refresh);
    }
}
