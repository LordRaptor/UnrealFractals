package lu.unreal.fractals.app;

import javafx.scene.control.ComboBox;
import javafx.scene.control.ListCell;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntConsumer;

/** A menu to choose one of the roots. It names them by their number and the code of their color, and not only by the color. */
final class RootChoice extends ComboBox<RootChoice.Item> {

    /**
     * @param root       its id, or {@link RootList#NONE} for what is no root
     * @param shortLabel for the closed menu, where there is less space
     */
    record Item(int root, String label, String shortLabel) {
    }

    /** For the position of a root in the menu, which is only there to recognize it. */
    static final double SHOWN_DIGITS = 0.01;

    private final String other;
    /** While the menu is adapted to other roots, it selects whatever it likes. That is not the choice of the user. */
    private boolean adapting;

    /**
     * @param other  what can be chosen instead of a root, or null
     * @param choose is told the id of the root, or {@link RootList#NONE}
     */
    RootChoice(String id, String other, IntConsumer choose) {
        this.other = other;
        setId(id);
        setMaxWidth(Double.MAX_VALUE);
        setConverter(Settings.converter(Item::label));
        setButtonCell(new ListCell<>() {
            @Override
            protected void updateItem(Item item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? "" : item.shortLabel());
            }
        });
        setOnAction(event -> {
            if (!adapting && getValue() != null) {
                choose.accept(getValue().root());
            }
        });
    }

    /**
     * @param chosen   an id, or {@link RootList#NONE}
     * @param notation of the positions
     */
    void show(RootList roots, int chosen, Notation notation) {
        List<Item> items = new ArrayList<>();
        for (RootEntry root : roots.entries()) {
            String name = "Root " + (items.size() + 1);
            String color = "  " + ColorCodes.hex(root.rgb());
            double re = root.position().re();
            double im = root.position().im();
            String position = notation == Notation.POLAR ? PolarPoint.of(re, im).brief() : Numbers.complex(re, im, SHOWN_DIGITS);
            items.add(new Item(root.id(), name + ": " + position + color, name + color));
        }
        if (other != null) {
            items.add(new Item(RootList.NONE, other, other));
        }
        adapting = true;
        if (!getItems().equals(items)) {
            getItems().setAll(items);
        }
        setValue(items.stream().filter(item -> item.root() == chosen).findFirst().orElse(null));
        adapting = false;
    }
}
