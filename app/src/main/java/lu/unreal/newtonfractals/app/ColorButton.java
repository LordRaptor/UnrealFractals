package lu.unreal.newtonfractals.app;

import javafx.scene.control.Button;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.Region;

import java.util.function.IntConsumer;
import java.util.function.IntSupplier;
import java.util.function.Supplier;

/** A button with a color that lives in the model. It opens a {@link ColorPopup} to choose another one. */
final class ColorButton extends Button {

    private final String description;
    private final IntSupplier current;
    private final Supplier<ColorPopup> create;
    /** Made when it is first needed, because it has many parts and there can be many buttons. */
    private ColorPopup popup;
    private final Region swatch = new Region();

    /**
     * @param current the color in the model, as 0xRRGGBB
     * @param change  changes the model
     */
    ColorButton(String id, ExplorerModel model, String description, IntSupplier current, IntConsumer change) {
        this.description = description;
        this.current = current;
        create = () -> new ColorPopup(model, current, change);
        setId(id);
        getStyleClass().add("color-button");
        swatch.getStyleClass().add("chosen-color");
        setGraphic(swatch);
        setTooltip(new Tooltip());
        setOnAction(event -> popup().showBelow(this));
        sceneProperty().subscribe(scene -> {
            if (scene == null && popup != null) {
                popup.hide(); // what has the color was deleted
            }
        });
        refresh();
    }

    ColorPopup popup() {
        if (popup == null) {
            popup = create.get();
        }
        return popup;
    }

    /** Shows the color in the model. Call this whenever it has changed. */
    void refresh() {
        int rgb = current.getAsInt();
        swatch.setStyle("swatch-color: " + ColorCodes.hex(rgb) + ";");
        getTooltip().setText(description + "\n" + ColorCodes.describe(rgb));
        setAccessibleText(ColorCodes.describe(rgb));
        if (popup != null && popup.isShowing()) {
            popup.refresh();
        }
    }
}
