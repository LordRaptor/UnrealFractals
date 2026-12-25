package lu.unreal.fractals.app;

import javafx.collections.FXCollections;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.RadioButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import lu.unreal.fractals.app.RootPattern.Field;
import lu.unreal.fractals.app.RootPattern.Kind;
import lu.unreal.fractals.fractal.newton.NewtonParameters;

import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;
import java.util.OptionalDouble;
import java.util.OptionalInt;
import java.util.function.Predicate;
import java.util.function.Supplier;

import static lu.unreal.fractals.app.Settings.row;
import static lu.unreal.fractals.app.Settings.rows;

/**
 * Puts roots into a pattern. Everything chosen here is shown at once as a {@linkplain ExplorerModel#tryContent trial}, and this is
 * visible as long as that lasts. The values are not part of the scene, but this keeps them for the next time.
 */
final class RootArrangePanel extends VBox {

    private static final double LABEL_WIDTH = 86;

    private final RootsModel rootsModel;
    private final ExplorerModel model;
    private final ComboBox<Kind> kind = new ComboBox<>();
    private final RadioButton all = new RadioButton();
    private final RadioButton added = new RadioButton("new:");
    private final NumberField count;
    private final Map<Field, NumberField> fields = new EnumMap<>(Field.class);
    /** The rows that not every pattern has. */
    private final VBox ofKind = new VBox();
    private Kind shownKind;
    private RootArrangement arrangement = RootArrangement.START;

    RootArrangePanel(RootsModel rootsModel) {
        this.rootsModel = rootsModel;
        model = rootsModel.explorer();
        setId("arrange-panel");
        getStyleClass().addAll("arrange-panel", ExplorerView.TRIAL_CONTROLS);

        kind.setId("arrange-pattern");
        kind.setItems(FXCollections.observableArrayList(Kind.values()));
        kind.setConverter(Settings.converter(Kind::displayName));
        kind.setMaxWidth(Double.MAX_VALUE);
        kind.setOnAction(event -> choose(arrangement.withPattern(arrangement.pattern().withKind(kind.getValue()))));

        ToggleGroup target = new ToggleGroup();
        all.setId("arrange-all");
        all.setTooltip(new Tooltip("Moves the roots into the pattern, in the order of the list. They keep their colors"));
        all.setOnAction(event -> choose(arrangement.withNew(false, rootsModel.rootsWithoutTrial())));
        added.setId("arrange-new");
        added.setTooltip(new Tooltip("Adds roots and leaves the others where they are"));
        added.setOnAction(event -> choose(arrangement.withNew(true, rootsModel.rootsWithoutTrial())));
        for (RadioButton button : new RadioButton[]{all, added}) {
            button.setToggleGroup(target);
            button.setMinWidth(USE_PREF_SIZE);
        }
        count = field("arrange-count", () -> String.valueOf(arrangement.newCount()), this::setNewCount);
        count.setTooltip(new Tooltip("How many, as long as there are at most " + NewtonParameters.MAX_ROOTS + " roots"));
        count.disableProperty().bind(added.selectedProperty().not());
        HBox roots = line(all, added, count);

        for (Field field : Field.values()) {
            NumberField input = field("arrange-" + field.name().toLowerCase(Locale.ROOT).replace('_', '-'),
                    () -> Numbers.exact(arrangement.pattern().value(field)), text -> setValue(field, text));
            input.setTooltip(new Tooltip(field.hint()));
            fields.put(field, input);
        }
        HBox center = line(fields.get(Field.CENTER_RE), new Label("+"), fields.get(Field.CENTER_IM), new Label("i"));

        Button cancel = Settings.button("arrange-cancel", "Cancel", model::cancelTrial);
        cancel.setTooltip(new Tooltip("Escape"));
        Button apply = Settings.button("arrange-apply", "Apply", model::applyTrial);
        HBox buttons = new HBox(cancel, apply);
        buttons.getStyleClass().add("buttons");
        for (Button button : new Button[]{cancel, apply}) {
            button.setPrefWidth(100); // both the same
            HBox.setHgrow(button, Priority.ALWAYS);
        }
        getChildren().addAll(rows(LABEL_WIDTH, row("Pattern", kind), row("Roots", roots), row("Center", center)), ofKind, buttons);
    }

    private static HBox line(Node... nodes) {
        HBox line = new HBox(nodes);
        line.getStyleClass().add("complex-fields");
        return line;
    }

    private NumberField field(String id, Supplier<String> current, Predicate<String> change) {
        NumberField field = new NumberField(id, model, current, change);
        field.setPrefWidth(60);
        field.setMinWidth(34);
        HBox.setHgrow(field, Priority.ALWAYS);
        return field;
    }

    /**
     * Begins a trial with what was last used, as far as that is possible with the present roots. But it always begins with all roots,
     * because new ones would be exactly on those that were added the last time.
     */
    void open() {
        RootArrangement last = arrangement.withNew(false, rootsModel.rootsWithoutTrial());
        if (!change(last)) {
            // It fitted when there were fewer roots. This always does.
            change(last.withPattern(RootPattern.of(last.pattern().kind())));
        }
        Settings.scrollTo(this);
    }

    private boolean setNewCount(String text) {
        OptionalInt value = Numbers.parseInteger(text);
        return value.isPresent() && value.getAsInt() >= 1 && change(arrangement.withNewCount(value.getAsInt()));
    }

    private boolean setValue(Field field, String text) {
        OptionalDouble value = Numbers.parseDecimal(text);
        return value.isPresent() && field.allows(value.getAsDouble())
                && change(arrangement.withPattern(arrangement.pattern().with(field, value.getAsDouble())));
    }

    /** For controls that cannot be marked: if the choice is refused, they show the old one again. */
    private void choose(RootArrangement wanted) {
        if (!wanted.equals(arrangement) && !change(wanted)) {
            showValues();
        }
    }

    private boolean change(RootArrangement wanted) {
        int before = rootsModel.roots().entries().size();
        if (!rootsModel.tryArrangement(wanted)) {
            return false;
        }
        arrangement = wanted;
        showValues();
        if (rootsModel.roots().entries().size() != before) {
            Settings.scrollTo(this); // the list above has another height
        }
        return true;
    }

    private void showValues() {
        RootList roots = rootsModel.rootsWithoutTrial();
        all.setText("all " + roots.entries().size());
        all.setDisable(roots.isEmpty());
        added.setDisable(roots.isFull());
        (arrangement.isNew() ? added : all).setSelected(true);
        count.refresh();
        fields.values().forEach(NumberField::refresh);
        kind.setValue(arrangement.pattern().kind());
        showFields(arrangement.pattern().kind());
    }

    private void showFields(Kind ofPattern) {
        if (ofPattern == shownKind) {
            return;
        }
        shownKind = ofPattern;
        ofKind.getChildren().setAll(rows(LABEL_WIDTH, ofPattern.fields().stream().map(field -> row(ofPattern.label(field),
                field.isAngle() ? line(fields.get(field), new Label("°")) : fields.get(field))).toArray(Settings.Row[]::new)));
        Settings.scrollTo(this); // the buttons are at the bottom
    }
}
