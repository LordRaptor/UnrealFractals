package lu.unreal.newtonfractals.app;

import javafx.scene.control.ComboBox;
import javafx.stage.Window;
import lu.unreal.newtonfractals.scene.ImageSize;

import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** Offers common resolutions for the final image. It always shows which of them the scene has. */
final class ResolutionBox extends ComboBox<Resolution> {

    private final ExplorerModel model;
    private final Supplier<Window> window;
    /** While true, the value changes because of the model and not because of the user. */
    private boolean refreshing;

    /** @param window the main window, whose screen is offered too; can supply null as long as there is none */
    ResolutionBox(String id, ExplorerModel model, Supplier<Window> window, Consumer<ImageSize> change) {
        this.model = model;
        this.window = window;
        setId(id);
        setMaxWidth(Double.MAX_VALUE);
        setConverter(Settings.converter(Resolution::label));
        model.stateProperty().subscribe(state -> refresh());
        setOnShowing(event -> refresh()); // the window may be on another screen now
        setOnAction(event -> {
            if (refreshing || getValue() == null) {
                return;
            }
            if (getValue() == Resolution.CUSTOM) {
                refresh(); // says nothing about the size, so everything stays as it is
            } else {
                change.accept(getValue().size());
            }
        });
        setVisibleRowCount(getItems().size());
    }

    private void refresh() {
        List<Resolution> choices = Resolution.choices(Screens.pixels(Screens.of(window.get())));
        Resolution shown = Resolution.of(model.state().outputSize(), choices, getValue());
        refreshing = true;
        if (!getItems().equals(choices)) {
            getItems().setAll(choices);
        }
        setValue(shown);
        refreshing = false;
    }
}
