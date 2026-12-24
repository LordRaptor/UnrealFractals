package lu.unreal.fractals.app;

import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import lu.unreal.fractals.fractal.newton.CriticalPoint;
import lu.unreal.fractals.fractal.newton.NewtonFormula;

import java.util.ArrayList;
import java.util.List;

import static lu.unreal.fractals.app.Settings.decimalField;

/** Where the map starts: at the critical point of one of the roots, or at any other place. */
final class NovaStartChoice extends VBox {

    /**
     * @param root       its id, or {@link RootList#NONE} for another place
     * @param shortLabel for the closed menu, where there is less space
     */
    private record Item(int root, String label, String shortLabel) {
    }

    /** For the position of a root in the menu, which is only there to recognize it, as are its number and its color. */
    private static final double SHOWN_DIGITS = 0.01;

    private final NovaModel nova;
    private final ComboBox<Item> choice = new ComboBox<>();
    private final Label hint = new Label();
    private final Node fields;
    /** While the menu is adapted to other roots, it selects whatever it likes. That is not the choice of the user. */
    private boolean adapting;

    NovaStartChoice(NovaModel nova) {
        this.nova = nova;
        getStyleClass().add("section");
        setPadding(Insets.EMPTY);
        choice.setId("map-start");
        choice.setMaxWidth(Double.MAX_VALUE);
        choice.setConverter(Settings.converter(Item::label));
        choice.setButtonCell(new ListCell<>() {
            @Override
            protected void updateItem(Item item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? "" : item.shortLabel());
            }
        });
        choice.setTooltip(new Tooltip("""
                What the map calculates for every c is where this point goes.
                A critical point of the step finds black areas best."""));
        choice.setOnAction(event -> {
            if (!adapting && choice.getValue() != null) {
                choose(choice.getValue().root());
            }
        });
        NumberField re = decimalField("map-start-re", nova.explorer(), () -> nova.startPoint().re(),
                value -> nova.startAt(value, nova.startPoint().im()));
        NumberField im = decimalField("map-start-im", nova.explorer(), () -> nova.startPoint().im(),
                value -> nova.startAt(nova.startPoint().re(), value));
        fields = PointSection.complexFields("z", re, im, NewtonFormula.MAX_COORDINATE);
        hint.setId("map-start-hint");
        hint.getStyleClass().add("hint");
        hint.setWrapText(true);
        hint.setMinHeight(USE_PREF_SIZE);
        Label name = new Label("Map starts at");
        name.setMinWidth(USE_PREF_SIZE);
        HBox line = new HBox(name, choice);
        line.getStyleClass().add("complex-fields");
        HBox.setHgrow(choice, Priority.ALWAYS);
        getChildren().addAll(line, fields, hint);
        nova.explorer().stateProperty().subscribe(state -> show());
    }

    /** Another place is at first where the map starts already, so that nothing jumps. */
    private void choose(int root) {
        if (root != RootList.NONE) {
            nova.startAtRoot(root);
        } else {
            nova.startAt(nova.startPoint().re(), nova.startPoint().im());
        }
    }

    private void show() {
        NovaContent content = nova.content();
        List<Item> items = new ArrayList<>();
        for (RootEntry root : content.roots().entries()) {
            String name = "Root " + (items.size() + 1);
            String color = "  " + ColorCodes.hex(root.rgb());
            String position = Numbers.complex(root.position().re(), root.position().im(), SHOWN_DIGITS);
            items.add(new Item(root.id(), name + ": " + position + color, name + color));
        }
        items.add(new Item(RootList.NONE, "Other value", "Other value"));
        adapting = true;
        if (!choice.getItems().equals(items)) {
            choice.getItems().setAll(items);
        }
        boolean isOther = content.start().other() != null;
        choice.setValue(items.stream().filter(item -> item.root() == (isOther ? RootList.NONE : content.start().root()))
                .findFirst().orElse(null));
        adapting = false;

        Settings.show(fields, isOther);
        String text = isOther || content.roots().isEmpty() ? "" : hint(nova.startPoint());
        hint.setText(text);
        Settings.show(hint, !text.isEmpty());
    }

    private String hint(CriticalPoint start) {
        if (!start.isFound()) {
            return "This root leads to no critical point for this A, so the map starts at the root itself and may miss black areas.";
        }
        return nova.factor().equals(Factor.ONE) ? "" : "With this A, its critical point is "
                + Numbers.complex(start.re(), start.im(), SHOWN_DIGITS / 100) + ".";
    }
}
