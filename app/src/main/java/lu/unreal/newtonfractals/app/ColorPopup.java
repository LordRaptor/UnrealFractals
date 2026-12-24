package lu.unreal.newtonfractals.app;

import javafx.css.PseudoClass;
import javafx.geometry.Bounds;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.Tooltip;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.Region;
import javafx.scene.layout.TilePane;
import javafx.scene.layout.VBox;
import javafx.stage.Popup;

import java.util.ArrayList;
import java.util.List;
import java.util.OptionalInt;
import java.util.function.DoubleFunction;
import java.util.function.IntConsumer;
import java.util.function.IntFunction;
import java.util.function.IntSupplier;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.function.ToDoubleFunction;

/**
 * Chooses a color that lives in the model: from a palette, on a hue circle, or by its codes. Every change takes effect at
 * once and can be undone, so there is nothing to confirm.
 */
final class ColorPopup extends Popup {

    private static final PseudoClass SELECTED = PseudoClass.getPseudoClass("selected");

    private static final int COLUMNS = 12;
    /** The rows of the palette below the grays, as saturation and brightness. */
    private static final double[][] SHADES = {{0.3, 1}, {0.6, 1}, {1, 1}, {1, 0.75}, {1, 0.5}, {1, 0.25}};

    private final ExplorerModel model;
    private final IntSupplier current;
    private final IntConsumer change;
    private final HueCircle circle;
    private final List<Swatch> swatches = new ArrayList<>();
    private final List<NumberField> codes = new ArrayList<>();
    private final NumberField hex;
    private Hsb color = new Hsb(0, 0, 0);

    /**
     * @param current the color in the model, as 0xRRGGBB
     * @param change  changes the model
     */
    ColorPopup(ExplorerModel model, IntSupplier current, IntConsumer change) {
        this.model = model;
        this.current = current;
        this.change = change;
        circle = new HueCircle(model, this::choose);
        hex = code("color-hex", "The code of the color, such as #00A0FF", () -> ColorCodes.hex(current.getAsInt()), text -> {
            OptionalInt rgb = ColorCodes.parseHex(text);
            rgb.ifPresent(value -> choose(color.follow(value)));
            return rgb.isPresent();
        });
        GridPane fields = new GridPane();
        fields.getStyleClass().add("color-codes");
        fields.addRow(0, new Label("Hex"), hex);
        GridPane.setColumnSpan(hex, 3);
        fields.addRow(1, new Label("RGB"), channel("color-red", "Red", 16), channel("color-green", "Green", 8),
                channel("color-blue", "Blue", 0));
        fields.addRow(2, new Label("HSB"),
                part("color-hue", "Hue in degrees", 360, Hsb::hue, value -> color.withHue(value)),
                part("color-saturation", "Saturation in percent", 100, hsb -> hsb.saturation() * 100,
                        value -> color.withSaturation(value / 100)),
                part("color-brightness", "Brightness in percent", 100, hsb -> hsb.brightness() * 100,
                        value -> color.withBrightness(value / 100)));

        VBox content = new VBox(palette(), circle, fields);
        content.getStyleClass().add("color-popup");
        content.addEventFilter(KeyEvent.KEY_PRESSED, event -> {
            if (UndoKeys.handle(event, getScene(), model)) {
                event.consume();
            }
        });
        // The main window gets every key that is left over, where Delete would remove what is selected.
        content.addEventHandler(KeyEvent.KEY_PRESSED, event -> {
            if (event.getCode() != KeyCode.ESCAPE && !event.isShortcutDown()) {
                event.consume();
            }
        });
        getContent().add(content);
        setAutoHide(true);
        setOnHiding(event -> {
            circle.endDrag();
            circle.requestFocus(); // ends input in a field
        });
    }

    /** Opens below a node of the main window, or wherever there is enough space for it. */
    void showBelow(Node node) {
        color = Hsb.of(current.getAsInt());
        refresh();
        Bounds place = node.localToScreen(node.getLayoutBounds());
        show(node, place.getMinX(), place.getMaxY() + 2);
        hex.requestFocus(); // to copy or replace it right away
        hex.selectAll();
    }

    /** Shows the color in the model. Call this whenever it has changed. */
    void refresh() {
        int rgb = current.getAsInt();
        color = color.follow(rgb);
        circle.show(color);
        codes.forEach(NumberField::refresh);
        swatches.forEach(swatch -> swatch.pseudoClassStateChanged(SELECTED, swatch.rgb == rgb));
    }

    private void choose(Hsb chosen) {
        color = chosen;
        change.accept(chosen.rgb());
        refresh(); // the model does not notice when only the hue of a gray changes
    }

    private NumberField channel(String id, String name, int shift) {
        return number(id, name, 255, () -> current.getAsInt() >> shift & 0xFF,
                value -> color.follow(current.getAsInt() & ~(0xFF << shift) | value << shift));
    }

    private NumberField part(String id, String name, int max, ToDoubleFunction<Hsb> get, DoubleFunction<Hsb> with) {
        return number(id, name, max, () -> (int) Math.round(get.applyAsDouble(color)), with::apply);
    }

    private NumberField number(String id, String name, int max, IntSupplier get, IntFunction<Hsb> with) {
        return code(id, name + ", 0 to " + max, () -> String.valueOf(get.getAsInt()), text -> {
            OptionalInt value = Numbers.parseInteger(text);
            if (value.isEmpty() || value.getAsInt() < 0 || value.getAsInt() > max) {
                return false;
            }
            choose(with.apply(value.getAsInt()));
            return true;
        });
    }

    private NumberField code(String id, String description, Supplier<String> get,
                             Predicate<String> apply) {
        NumberField field = new NumberField(id, model, get, apply);
        field.setTooltip(new Tooltip(description));
        field.setPrefColumnCount(4);
        codes.add(field);
        return field;
    }

    private TilePane palette() {
        for (int column = 0; column < COLUMNS; column++) {
            swatches.add(new Swatch(new Hsb(0, 0, 1 - column / (COLUMNS - 1.0)).rgb()));
        }
        for (double[] shade : SHADES) {
            for (int column = 0; column < COLUMNS; column++) {
                swatches.add(new Swatch(new Hsb(column * 360.0 / COLUMNS, shade[0], shade[1]).rgb()));
            }
        }
        TilePane palette = new TilePane();
        palette.getStyleClass().add("color-swatches");
        palette.setPrefColumns(COLUMNS);
        palette.getChildren().addAll(swatches);
        return palette;
    }

    private final class Swatch extends Region {

        private final int rgb;

        Swatch(int rgb) {
            this.rgb = rgb;
            getStyleClass().add("color-swatch");
            setStyle("swatch-color: " + ColorCodes.hex(rgb) + ";");
            Tooltip.install(this, new Tooltip(ColorCodes.describe(rgb)));
            setOnMousePressed(event -> {
                circle.requestFocus(); // ends input in a field
                choose(color.follow(rgb));
            });
        }
    }
}
