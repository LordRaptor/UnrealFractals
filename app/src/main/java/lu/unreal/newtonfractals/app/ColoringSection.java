package lu.unreal.newtonfractals.app;

import javafx.scene.Node;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ColorPicker;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import lu.unreal.newtonfractals.app.Settings.Row;
import lu.unreal.newtonfractals.coloring.ChoiceSetting;
import lu.unreal.newtonfractals.coloring.ColorModel;
import lu.unreal.newtonfractals.coloring.ColorSetting;
import lu.unreal.newtonfractals.coloring.FlagSetting;
import lu.unreal.newtonfractals.coloring.NumberSetting;
import lu.unreal.newtonfractals.coloring.PartColorsSetting;
import lu.unreal.newtonfractals.coloring.Setting;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Chooses the color model and changes its settings. The controls are made from the descriptions of the settings; nothing
 * here knows a certain model. The id of a control is that of the model and of the setting, such as {@code by-root-strength}.
 */
final class ColoringSection {

    private final ExplorerModel model;
    /** Made when a model is first used and kept, because they are connected to the model of the app forever. */
    private final Map<ColorModel, GridPane> controls = new HashMap<>();
    private final StackPane shownControls = new StackPane();
    private final VBox node;

    ColoringSection(ExplorerModel model) {
        this.model = model;
        ComboBox<ColorModel> chooser = Settings.choice("color-model", model, model.coloring().models(),
                ColorModel::displayName, () -> model.coloring().model(), model::setColorModel);
        node = Settings.section("Coloring", Settings.rows(Settings.row("Color model", chooser)), shownControls,
                Settings.button("reset-coloring", "Reset these settings", model::resetColorSettings));
        model.stateProperty().subscribe(state -> showControls(state.design().coloring().model()));
    }

    VBox node() {
        return node;
    }

    private void showControls(ColorModel colorModel) {
        GridPane wanted = controls.computeIfAbsent(colorModel, this::createControls);
        if (!shownControls.getChildren().contains(wanted)) {
            shownControls.getChildren().setAll(wanted);
        }
    }

    private GridPane createControls(ColorModel colorModel) {
        List<Row> rows = new ArrayList<>();
        for (Setting<?> setting : colorModel.settings()) {
            Node control = createControl(colorModel, setting);
            if (control != null) {
                rows.add(new Row(setting.label(), control, setting.description()));
            }
        }
        return Settings.rows(rows.toArray(Row[]::new));
    }

    /** Null if the setting is edited elsewhere. */
    private Node createControl(ColorModel colorModel, Setting<?> setting) {
        String id = colorModel.id() + "-" + setting.id();
        return switch (setting) {
            case NumberSetting number -> number(id, colorModel, number);
            case ChoiceSetting choice -> Settings.choice(id, model, choice.options(), ChoiceSetting.Option::label,
                    () -> current(colorModel, choice), value -> model.setColorSetting(colorModel, choice, value));
            case FlagSetting flag -> flag(id, colorModel, flag);
            case ColorSetting color -> {
                ColorPicker picker = Settings.color(id, color.description(),
                        rgb -> model.setColorSetting(colorModel, color, rgb));
                model.stateProperty().subscribe(
                        state -> picker.setValue(RootHandles.toColor(current(colorModel, color))));
                yield picker;
            }
            case PartColorsSetting parts -> null; // in the list of roots
        };
    }

    private <T> T current(ColorModel colorModel, Setting<T> setting) {
        return model.coloring().values(colorModel).get(setting);
    }

    private Node number(String id, ColorModel colorModel, NumberSetting setting) {
        NumberField field = Settings.decimalField(id, model, () -> current(colorModel, setting),
                value -> model.setColorSetting(colorModel, setting, value));
        field.setTooltip(new Tooltip(setting.description() + "\n" + Numbers.exact(setting.min()) + " to "
                + Numbers.exact(setting.max())));
        if (setting.slider() == NumberSetting.Slider.NONE) {
            return field;
        }
        field.setPrefColumnCount(4);
        SettingSlider slider = new SettingSlider(id + "-slider", model, setting, () -> current(colorModel, setting),
                value -> model.setColorSetting(colorModel, setting, value));
        HBox.setHgrow(slider, Priority.ALWAYS);
        HBox both = new HBox(slider, field);
        both.getStyleClass().add("slider-row");
        return both;
    }

    private Node flag(String id, ColorModel colorModel, FlagSetting setting) {
        CheckBox box = new CheckBox();
        box.setId(id);
        box.setTooltip(new Tooltip(setting.description()));
        model.stateProperty().subscribe(state -> box.setSelected(current(colorModel, setting)));
        box.setOnAction(event -> model.setColorSetting(colorModel, setting, box.isSelected()));
        return box;
    }
}
