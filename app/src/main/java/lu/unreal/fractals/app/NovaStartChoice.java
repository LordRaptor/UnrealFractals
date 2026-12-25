package lu.unreal.fractals.app;

import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import lu.unreal.fractals.fractal.newton.CriticalPoint;
import lu.unreal.fractals.fractal.newton.NewtonFormula;

import static lu.unreal.fractals.app.Settings.decimalField;

/** Where the map starts: at the critical point of one of the roots, or at any other place. */
final class NovaStartChoice extends VBox {

    private final NovaModel nova;
    private final UserSettings settings;
    private final RootChoice choice;
    private final Label hint = new Label();
    private final Node fields;

    NovaStartChoice(NovaModel nova, UserSettings settings) {
        this.nova = nova;
        this.settings = settings;
        getStyleClass().add("section");
        setPadding(Insets.EMPTY);
        choice = new RootChoice("map-start", "Other value", this::choose);
        choice.setTooltip(new Tooltip("""
                What the map calculates for every c is where this point goes.
                A critical point of the step finds black areas best."""));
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
        settings.notationProperty().subscribe(notation -> show());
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
        boolean isOther = content.start().other() != null;
        choice.show(content.roots(), isOther ? RootList.NONE : content.start().root(), settings.notation());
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
                + Numbers.complex(start.re(), start.im(), RootChoice.SHOWN_DIGITS / 100) + ".";
    }
}
