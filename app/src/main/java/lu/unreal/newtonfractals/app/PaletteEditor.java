package lu.unreal.newtonfractals.app;

import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.control.RadioMenuItem;
import javafx.scene.control.Tooltip;
import javafx.scene.image.ImageView;
import javafx.scene.image.PixelFormat;
import javafx.scene.image.WritableImage;
import javafx.scene.layout.FlowPane;
import lu.unreal.newtonfractals.coloring.ColorListSetting;
import lu.unreal.newtonfractals.coloring.ColorListSetting.ReadyMade;
import lu.unreal.newtonfractals.coloring.Gradient;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.stream.Collectors;

/**
 * Edits colors that blend into each other: a strip that shows them and offers the ready-made ones, and a button for each color.
 * Every change is one step to undo, except that dragging in the popup of a color is a single step as everywhere.
 */
final class PaletteEditor {

    private static final int STRIP_WIDTH = 126;
    private static final int STRIP_HEIGHT = 16;

    private final ColorListSetting setting;
    private final Supplier<List<Integer>> current;
    private final Consumer<List<Integer>> change;
    private final MenuButton strip = new MenuButton();
    private final FlowPane colors = new FlowPane();
    /** One for each color that is possible, of which only the first ones are shown. */
    private final List<ColorButton> buttons = new ArrayList<>();
    private final Button add;
    private final Button remove;
    private List<Integer> shown = List.of();

    PaletteEditor(String id, ExplorerModel model, ColorListSetting setting, Supplier<List<Integer>> current,
                  Consumer<List<Integer>> change) {
        this.setting = setting;
        this.current = current;
        this.change = change;
        strip.setId(id);
        strip.setMaxWidth(Double.MAX_VALUE);
        strip.setTooltip(new Tooltip());
        for (ReadyMade readyMade : setting.readyMade()) {
            RadioMenuItem item = new RadioMenuItem(readyMade.name(), stripOf(readyMade.colors()));
            item.setOnAction(event -> {
                change.accept(readyMade.colors());
                selectItem(); // clicking the selected one again would deselect it
            });
            strip.getItems().add(item);
        }
        colors.setId(id + "-list");
        colors.getStyleClass().add("palette-colors");
        for (int i = 0; i < setting.maxSize(); i++) {
            buttons.add(createButton(id + "-" + (i + 1), model, i));
        }
        add = button(id + "-add", "+", "Add a color at the end", this::append);
        remove = button(id + "-remove", "\u2212", "Remove the last color", () -> removeAt(current.get().size() - 1));
        model.stateProperty().subscribe(state -> refresh());
    }

    /** Shows how the colors blend, and opens the list of the ready-made palettes. */
    Node strip() {
        return strip;
    }

    /** The buttons to change, add and remove colors. */
    Node colors() {
        return colors;
    }

    private ColorButton createButton(String id, ExplorerModel model, int index) {
        ColorButton button = new ColorButton(id, model, "Color " + (index + 1) + ", right-click to add or remove",
                () -> index < current.get().size() ? current.get().get(index) : 0, rgb -> {
            // The popup of a color that was just removed may still want to finish what was typed.
            if (index < current.get().size()) {
                List<Integer> changed = new ArrayList<>(current.get());
                changed.set(index, rgb);
                change.accept(changed);
            }
        });
        MenuItem addAfter = MainMenu.item("Add a color after this one", null, () -> insert(index + 1));
        MenuItem removeThis = MainMenu.item("Remove this color", null, () -> removeAt(index));
        ContextMenu menu = new ContextMenu(addAfter, removeThis);
        menu.setOnShowing(event -> {
            addAfter.setDisable(current.get().size() == setting.maxSize());
            removeThis.setDisable(current.get().size() == setting.minSize());
        });
        button.setContextMenu(menu);
        return button;
    }

    private static Button button(String id, String text, String description, Runnable action) {
        Button button = new Button(text);
        button.setId(id);
        button.getStyleClass().add("palette-button");
        button.setTooltip(new Tooltip(description));
        button.setOnAction(event -> action.run());
        return button;
    }

    /** The new color should be easy to see: with the hue that is missing most, and light if its neighbors are dark. */
    private void append() {
        List<Integer> changed = new ArrayList<>(current.get());
        if (changed.size() < setting.maxSize()) {
            boolean dark = lightness(changed.getLast()) + lightness(changed.getFirst()) < 1;
            changed.add(new Hsb(missingHue(changed), dark ? 0.45 : 0.9, dark ? 1 : 0.4).rgb());
            change.accept(changed);
        }
    }

    /** The middle of the widest gap on the hue circle. Grays have no hue. */
    private static double missingHue(List<Integer> colors) {
        double[] hues = colors.stream().map(Hsb::of).filter(color -> color.saturation() > 0.1).mapToDouble(Hsb::hue)
                .sorted().toArray();
        if (hues.length == 0) {
            return 0;
        }
        double widest = 0;
        double middle = 0;
        for (int i = 0; i < hues.length; i++) {
            double next = i + 1 < hues.length ? hues[i + 1] : hues[0] + 360;
            if (next - hues[i] > widest) {
                widest = next - hues[i];
                middle = (hues[i] + next) / 2;
            }
        }
        return middle % 360;
    }

    /** Roughly how light a color looks, from 0 to 1. */
    private static double lightness(int rgb) {
        return (0.299 * (rgb >> 16 & 0xFF) + 0.587 * (rgb >> 8 & 0xFF) + 0.114 * (rgb & 0xFF)) / 255;
    }

    /** The new color is what was already visible in the middle between its neighbors. */
    private void insert(int index) {
        List<Integer> changed = new ArrayList<>(current.get());
        int size = changed.size();
        if (size < setting.maxSize()) {
            changed.add(index, Gradient.repeating(changed, 2 * size)[2 * index - 1] & 0xFFFFFF);
            change.accept(changed);
        }
    }

    private void removeAt(int index) {
        List<Integer> changed = new ArrayList<>(current.get());
        if (changed.size() > setting.minSize()) {
            changed.remove(index);
            change.accept(changed);
        }
    }

    private void refresh() {
        List<Integer> wanted = current.get();
        if (wanted.equals(shown)) {
            return;
        }
        if (wanted.size() != shown.size()) {
            List<Node> nodes = new ArrayList<>(buttons.subList(0, wanted.size()));
            nodes.add(add);
            nodes.add(remove);
            colors.getChildren().setAll(nodes);
            add.setDisable(wanted.size() == setting.maxSize());
            remove.setDisable(wanted.size() == setting.minSize());
        }
        shown = wanted;
        buttons.subList(0, wanted.size()).forEach(ColorButton::refresh);
        strip.setGraphic(stripOf(wanted));
        String name = setting.readyMade().stream().filter(readyMade -> readyMade.colors().equals(wanted))
                .map(ReadyMade::name).findFirst().orElse("Your own colors");
        strip.getTooltip().setText(name + "\n" + codes(wanted));
        strip.setAccessibleText(name);
        selectItem();
    }

    private void selectItem() {
        for (int i = 0; i < strip.getItems().size(); i++) {
            ((RadioMenuItem) strip.getItems().get(i)).setSelected(setting.readyMade().get(i).colors().equals(current.get()));
        }
    }

    private static String codes(List<Integer> colors) {
        return colors.stream().map(ColorCodes::hex).collect(Collectors.joining(" "));
    }

    private static Node stripOf(List<Integer> colors) {
        WritableImage image = new WritableImage(STRIP_WIDTH, STRIP_HEIGHT);
        int[] blended = Gradient.repeating(colors, STRIP_WIDTH);
        for (int y = 0; y < STRIP_HEIGHT; y++) {
            image.getPixelWriter().setPixels(0, y, STRIP_WIDTH, 1, PixelFormat.getIntArgbInstance(), blended, 0, STRIP_WIDTH);
        }
        return new ImageView(image);
    }
}
