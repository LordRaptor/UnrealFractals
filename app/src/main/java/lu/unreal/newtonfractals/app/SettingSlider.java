package lu.unreal.newtonfractals.app;

import javafx.scene.control.Slider;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import lu.unreal.newtonfractals.coloring.NumberSetting;

import java.util.function.DoubleConsumer;
import java.util.function.Supplier;

/**
 * A slider for a number in the model. Its own value is the position from 0 to 1, see {@link NumberSetting#toPosition}. For
 * undo, one drag is one step, and so is everything done with the keyboard until the slider loses the focus.
 */
final class SettingSlider extends Slider {

    private static final double KEYBOARD_STEP = 0.02;

    private final NumberSetting setting;
    private final Supplier<Double> current;
    /** While true, a new position does not come from the user. */
    private boolean refreshing;

    SettingSlider(String id, ExplorerModel model, NumberSetting setting, Supplier<Double> current, DoubleConsumer change) {
        super(0, 1, setting.toPosition(current.get()));
        this.setting = setting;
        this.current = current;
        setId(id);
        setBlockIncrement(KEYBOARD_STEP);
        setMinWidth(0);
        setPrefWidth(80);
        model.stateProperty().subscribe(state -> refresh());
        valueProperty().subscribe((before, after) -> {
            if (!refreshing) {
                model.edit(this, () -> {
                    change.accept(setting.fromPosition(after.doubleValue()));
                    return true;
                });
            }
        });
        // Filters, because the parts of the slider handle these events themselves.
        addEventFilter(MouseEvent.MOUSE_PRESSED, event -> {
            if (event.getButton() == MouseButton.PRIMARY) {
                requestFocus(); // ends input in a field
                model.beginGesture();
            }
        });
        addEventFilter(MouseEvent.MOUSE_RELEASED, event -> {
            if (event.getButton() == MouseButton.PRIMARY) {
                model.endGesture();
            }
        });
        focusedProperty().subscribe((before, focused) -> {
            if (!focused) {
                model.finishStep();
            }
        });
    }

    /** Does not move the slider within one rounded value, or else a small step of the keyboard would have no effect. */
    private void refresh() {
        if (current.get() == setting.fromPosition(getValue())) {
            return;
        }
        refreshing = true;
        setValue(setting.toPosition(current.get()));
        refreshing = false;
    }
}
