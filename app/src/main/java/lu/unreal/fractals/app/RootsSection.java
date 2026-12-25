package lu.unreal.fractals.app;

import javafx.beans.property.ReadOnlyStringProperty;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.css.PseudoClass;
import javafx.event.EventTarget;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.Tooltip;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import lu.unreal.fractals.fractal.newton.NewtonParameters;
import lu.unreal.fractals.fractal.newton.Root;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.OptionalDouble;
import java.util.OptionalInt;
import java.util.function.DoublePredicate;
import java.util.function.DoubleSupplier;
import java.util.random.RandomGenerator;

/** Shows and edits the list of roots. One row per root, which stays the same object while the root exists. */
final class RootsSection extends VBox {

    private static final PseudoClass SELECTED = PseudoClass.getPseudoClass("selected");

    private final RootsModel rootsModel;
    private final ExplorerModel model;
    private final UserSettings settings;
    private final ReadOnlyStringWrapper title = new ReadOnlyStringWrapper();
    private final VBox rows = new VBox();
    private final HBox notation = new HBox(
            notationButton(Notation.CARTESIAN, "re + im i", "Show and type the real and the imaginary part of every root"),
            notationButton(Notation.POLAR, "distance ∠ angle°", """
                    Show and type how far every root is from 0, and in which direction.
                    Angles are in degrees, counterclockwise from the right."""));
    private final ScrollPane scroller = new ScrollPane(rows);
    private final Label sharedHint = new Label("Roots at the same position all have the color of the first one.");
    /** By the id of the root. */
    private final Map<Integer, RootRow> rowsById = new HashMap<>();
    private RootList shown;
    /** Not part of the scene. */
    private int randomCount = 5;

    RootsSection(RootsModel rootsModel, UserSettings settings) {
        this.rootsModel = rootsModel;
        this.settings = settings;
        model = rootsModel.explorer();
        getStyleClass().add("section");
        scroller.setId("root-list");
        scroller.setFitToWidth(true);
        scroller.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        Label mouseHint = new Label();
        mouseHint.setId("roots-hint");
        for (Label hint : List.of(sharedHint, mouseHint)) {
            hint.getStyleClass().add("hint");
            hint.setWrapText(true);
            hint.setMinHeight(USE_PREF_SIZE);
        }

        Button add = Settings.button("add-root", "+ Add root", rootsModel::addRootInView);
        Tooltip addTooltip = new Tooltip();
        add.setTooltip(addTooltip);
        CheckBox handles = new CheckBox("Show handles");
        handles.setId("show-handles");
        handles.selectedProperty().bindBidirectional(model.handlesVisibleProperty());
        HBox buttons = new HBox(add, handles);
        buttons.getStyleClass().add("buttons");
        Button addRandom = Settings.button("add-random", "Add random roots",
                () -> rootsModel.addRandomRoots(randomCount, RandomGenerator.getDefault()));
        Tooltip randomTooltip = new Tooltip();
        addRandom.setTooltip(randomTooltip);
        NumberField count = new NumberField("random-count", model, () -> String.valueOf(randomCount), this::setRandomCount);
        count.setTooltip(new Tooltip("How many, 1 to " + NewtonParameters.MAX_ROOTS));
        count.setPrefColumnCount(3);
        HBox random = new HBox(addRandom, count);
        random.getStyleClass().add("buttons");
        RootArrangePanel arranging = new RootArrangePanel(rootsModel);
        Button arrange = Settings.button("arrange-roots", "Arrange roots...", arranging::open);
        arrange.setTooltip(new Tooltip("In a circle, rings, a line, a grid or a spiral"));
        notation.setId("notation");
        notation.getStyleClass().add("side-switch");
        getChildren().addAll(mouseHint, notation, scroller, sharedHint, buttons, random, arrange, arranging);
        rootsModel.rootsSource().ifPresent(source -> getChildren().add(copyButton(source.displayName())));

        model.stateProperty().subscribe(state -> {
            showRoots(rootsModel.roots());
            mouseHint.setText(rootsModel.mouseHint());
            addTooltip.setText(rootsModel.addHint());
            randomTooltip.setText("At random places in the picture" + (rootsModel.areRootsShown() ? "" : " of c"));
        });
        // Even if the roots of the new scene are the same.
        model.loadCountProperty().subscribe(changed -> rowsById.values().forEach(RootRow::forgetTyped));
        settings.notationProperty().subscribe(chosen -> {
            showNotation();
            rowsById.values().forEach(RootRow::showNotation);
        });
        // There is only one trial, and it is that of the fractal being shown.
        model.trialProperty().subscribe(isTrial -> {
            boolean isOpen = isTrial && rootsModel.isShown();
            Settings.show(arrange, !isOpen);
            Settings.show(arranging, isOpen);
        });
        rootsModel.selectedRootProperty().subscribe(selected -> showSelected(rootsModel.selectedRoot()));
    }

    /** Its text also says why it is disabled, because there is no tooltip then. */
    private Button copyButton(String source) {
        Button copy = Settings.button("copy-roots", "", rootsModel::copyRoots);
        copy.setTooltip(new Tooltip("Replaces all roots with their colors, and A, by those that " + source
                + " has now.\nCtrl+Z brings them back."));
        model.stateProperty().subscribe(state -> {
            boolean isUseful = rootsModel.canCopyRoots();
            copy.setDisable(!isUseful);
            copy.setText((isUseful ? "Copy roots and A from " : "Same roots and A as ") + source);
        });
        return copy;
    }

    /** Only changes what is seen: the positions stay as they are. */
    private ToggleButton notationButton(Notation notation, String text, String hint) {
        ToggleButton button = new ToggleButton(text);
        button.setId("notation-" + notation.name().toLowerCase(Locale.ROOT));
        button.setUserData(notation);
        button.setTooltip(new Tooltip(hint));
        button.setPrefWidth(100); // both the same, whatever their text
        button.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(button, Priority.ALWAYS);
        button.setOnAction(event -> {
            settings.notationProperty().set(notation);
            showNotation(); // the button of the chosen one stays pressed
        });
        return button;
    }

    private void showNotation() {
        notation.getChildren().forEach(button ->
                ((ToggleButton) button).setSelected(button.getUserData() == settings.notation()));
    }

    /** For the section: also says how many roots there are. */
    ReadOnlyStringProperty titleProperty() {
        return title.getReadOnlyProperty();
    }

    private boolean setRandomCount(String text) {
        OptionalInt value = Numbers.parseInteger(text);
        if (value.isEmpty() || value.getAsInt() < 1 || value.getAsInt() > NewtonParameters.MAX_ROOTS) {
            return false;
        }
        randomCount = value.getAsInt();
        return true;
    }

    private void showRoots(RootList roots) {
        if (roots.equals(shown)) {
            return;
        }
        shown = roots;
        List<RootRow> inOrder = new ArrayList<>();
        for (RootEntry entry : roots.entries()) {
            RootRow row = rowsById.computeIfAbsent(entry.id(), id -> new RootRow(entry));
            inOrder.add(row);
            row.show(entry, inOrder.size());
        }
        rowsById.keySet().removeIf(id -> roots.find(id).isEmpty());
        if (!rows.getChildren().equals(inOrder)) {
            rows.getChildren().setAll(inOrder);
        }
        title.set("Roots (" + roots.entries().size() + " of " + NewtonParameters.MAX_ROOTS + ")");
        Settings.show(scroller, !roots.isEmpty());
        Settings.show(notation, !roots.isEmpty());
        Settings.show(sharedHint, roots.highestMultiplicity() > 1);
    }

    private void showSelected(int selected) {
        rowsById.forEach((id, row) -> row.pseudoClassStateChanged(SELECTED, id == selected));
        RootRow row = rowsById.get(selected);
        if (row != null && getScene() != null) {
            Settings.scrollTo(row);
        }
    }

    private final class RootRow extends HBox {

        /** Its place in the list, as other parts of the sidebar name it. */
        private final Label number = new Label();
        private final ColorButton color;
        private final Button delete = new Button("×");
        private final NumberField re;
        private final NumberField im;
        private final NumberField distance;
        private final NumberField angle;
        private final RootPolarInput polar = new RootPolarInput();
        private RootEntry entry;

        RootRow(RootEntry entry) {
            this.entry = entry;
            polar.show(entry.position());
            int id = entry.id();
            getStyleClass().add("root-row");
            number.setId("root-" + id + "-number");
            number.getStyleClass().add("root-number");
            color = new ColorButton("root-" + id + "-color", model, "Change the color of this root",
                    () -> this.entry.rgb(), rgb -> rootsModel.setRootColor(id, rgb));
            re = field("re", () -> this.entry.position().re(), value -> move(new Root(value, this.entry.position().im())));
            im = field("im", () -> this.entry.position().im(), value -> move(new Root(this.entry.position().re(), value)));
            distance = field("distance", () -> polar.shown().distance(),
                    value -> Double.compare(value, 0.0) >= 0 // -0 is refused too, because it is the beginning of -0.5
                            && polar.type(new PolarPoint(value, polar.shown().degrees()), others(), this::move));
            angle = field("angle", () -> polar.shown().degrees(),
                    value -> polar.type(new PolarPoint(polar.shown().distance(), value), others(), this::move));
            delete.setId("root-" + id + "-delete");
            delete.getStyleClass().add("delete-root");
            delete.setTooltip(new Tooltip("Delete this root"));
            delete.setOnAction(event -> rootsModel.removeRoot(id));
            showNotation();
            // Whatever is clicked or reached with the Tab key in this row, its root is selected. If the picture is about that root,
            // only a click beside the controls does that. Otherwise the picture would change while something else is meant.
            List<Node> controls = List.of(color, re, im, distance, angle, delete);
            addEventFilter(MouseEvent.MOUSE_PRESSED, event -> {
                if (!rootsModel.isAboutSelectedRoot() || controls.stream().noneMatch(control -> isIn(event.getTarget(), control))) {
                    rootsModel.selectRoot(id);
                }
            });
            focusWithinProperty().subscribe((before, focused) -> {
                if (focused && !rootsModel.isAboutSelectedRoot()) {
                    rootsModel.selectRoot(id);
                }
            });
        }

        private static boolean isIn(EventTarget target, Node parent) {
            Node node = target instanceof Node hit ? hit : null;
            while (node != null && node != parent) {
                node = node.getParent();
            }
            return node != null;
        }

        private List<RootPolarInput> others() {
            return rowsById.values().stream().filter(row -> row != this).map(row -> row.polar).toList();
        }

        private boolean move(Root position) {
            return rootsModel.moveRoot(entry.id(), position.re(), position.im());
        }

        private NumberField field(String name, DoubleSupplier current, DoublePredicate change) {
            NumberField field = new NumberField("root-" + entry.id() + "-" + name, model,
                    () -> Numbers.exact(current.getAsDouble()), text -> {
                OptionalDouble value = Numbers.parseDecimal(text);
                return value.isPresent() && change.test(value.getAsDouble());
            });
            // Often there is not enough space for all digits.
            Tooltip tooltip = new Tooltip();
            tooltip.setOnShowing(event -> tooltip.setText(describe(field) + "\n\n" + Numbers.exact(entry.position().re(),
                    entry.position().im()) + "\n" + polar.shown()));
            field.setTooltip(tooltip);
            field.setPrefColumnCount(4);
            HBox.setHgrow(field, Priority.ALWAYS);
            return field;
        }

        void show(RootEntry newEntry, int newNumber) {
            entry = newEntry;
            number.setText(String.valueOf(newNumber));
            polar.show(entry.position());
            color.refresh();
            refreshFields();
            for (NumberField field : List.of(re, im, distance, angle)) {
                field.setAccessibleText("Root " + newNumber + ": " + describe(field));
            }
        }

        void forgetTyped() {
            polar.forget();
            refreshFields();
        }

        private String describe(NumberField field) {
            return field == re ? "Real part" : field == im ? "Imaginary part" : field == distance ? "Distance from 0, not negative"
                    : "Angle in degrees, counterclockwise from the right";
        }

        /** The fields that cannot be seen are up to date when they are shown again. */
        private void refreshFields() {
            boolean isPolar = settings.notation() == Notation.POLAR;
            (isPolar ? distance : re).refresh();
            (isPolar ? angle : im).refresh();
        }

        void showNotation() {
            refreshFields();
            if (settings.notation() == Notation.POLAR) {
                getChildren().setAll(number, color, distance, new Label("∠"), angle, new Label("°"), delete);
            } else {
                getChildren().setAll(number, color, re, new Label("+"), im, new Label("i"), delete);
            }
        }
    }
}
