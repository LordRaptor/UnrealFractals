package lu.unreal.fractals.app;

import javafx.beans.property.ReadOnlyStringProperty;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.css.PseudoClass;
import javafx.event.EventTarget;
import javafx.geometry.Bounds;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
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
import java.util.Map;
import java.util.OptionalDouble;
import java.util.OptionalInt;
import java.util.function.DoubleFunction;
import java.util.function.ToDoubleFunction;
import java.util.random.RandomGenerator;

/** Shows and edits the list of roots. One row per root, which stays the same object while the root exists. */
final class RootsSection extends VBox {

    private static final PseudoClass SELECTED = PseudoClass.getPseudoClass("selected");

    private final RootsModel rootsModel;
    private final ExplorerModel model;
    private final ReadOnlyStringWrapper title = new ReadOnlyStringWrapper();
    private final VBox rows = new VBox();
    private final ScrollPane scroller = new ScrollPane(rows);
    private final Label sharedHint = new Label("Roots at the same position all have the color of the first one.");
    /** By the id of the root. */
    private final Map<Integer, RootRow> rowsById = new HashMap<>();
    private RootList shown;
    /** Not part of the scene. */
    private int randomCount = 5;

    RootsSection(RootsModel rootsModel) {
        this.rootsModel = rootsModel;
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
        getChildren().addAll(mouseHint, scroller, sharedHint, buttons, random);

        model.stateProperty().subscribe(state -> {
            showRoots(rootsModel.roots());
            mouseHint.setText(rootsModel.mouseHint());
            addTooltip.setText(rootsModel.addHint());
            randomTooltip.setText("At random places in the picture" + (rootsModel.areRootsShown() ? "" : " of c"));
        });
        rootsModel.selectedRootProperty().subscribe(selected -> showSelected(rootsModel.selectedRoot()));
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
        Settings.show(sharedHint, roots.highestMultiplicity() > 1);
    }

    private void showSelected(int selected) {
        rowsById.forEach((id, row) -> row.pseudoClassStateChanged(SELECTED, id == selected));
        RootRow row = rowsById.get(selected);
        if (row != null && getScene() != null) {
            scrollTo(row);
        }
    }

    private void scrollTo(RootRow row) {
        scroller.applyCss();
        scroller.layout(); // a new row has no position before this
        double visible = scroller.getViewportBounds().getHeight();
        double hidden = rows.getHeight() - visible;
        if (hidden <= 0) {
            return;
        }
        Bounds place = row.getBoundsInParent();
        double top = scroller.getVvalue() * hidden;
        if (place.getMinY() < top) {
            scroller.setVvalue(place.getMinY() / hidden);
        } else if (place.getMaxY() > top + visible) {
            scroller.setVvalue((place.getMaxY() - visible) / hidden);
        }
    }

    private final class RootRow extends HBox {

        /** Its place in the list, as other parts of the sidebar name it. */
        private final Label number = new Label();
        private final ColorButton color;
        private final NumberField re;
        private final NumberField im;
        private RootEntry entry;

        RootRow(RootEntry entry) {
            this.entry = entry;
            int id = entry.id();
            getStyleClass().add("root-row");
            number.setId("root-" + id + "-number");
            number.getStyleClass().add("root-number");
            color = new ColorButton("root-" + id + "-color", model, "Change the color of this root",
                    () -> this.entry.rgb(), rgb -> rootsModel.setRootColor(id, rgb));
            re = coordinate("re", Root::re, value -> new Root(value, this.entry.position().im()));
            im = coordinate("im", Root::im, value -> new Root(this.entry.position().re(), value));
            Button delete = new Button("×");
            delete.setId("root-" + id + "-delete");
            delete.getStyleClass().add("delete-root");
            delete.setTooltip(new Tooltip("Delete this root"));
            delete.setOnAction(event -> rootsModel.removeRoot(id));
            getChildren().addAll(number, color, re, new Label("+"), im, new Label("i"), delete);
            // Whatever is clicked or reached with the Tab key in this row, its root is selected. If the picture is about that root,
            // the buttons do not do that, because it would change with every color or deleted root.
            addEventFilter(MouseEvent.MOUSE_PRESSED, event -> {
                if (!rootsModel.isAboutSelectedRoot() || !isIn(event.getTarget(), color) && !isIn(event.getTarget(), delete)) {
                    rootsModel.selectRoot(id);
                }
            });
            focusWithinProperty().subscribe((before, focused) -> {
                if (focused && !rootsModel.isAboutSelectedRoot()) {
                    rootsModel.selectRoot(id);
                }
            });
            for (NumberField field : List.of(re, im)) {
                field.focusedProperty().subscribe((before, focused) -> {
                    if (focused && rootsModel.isAboutSelectedRoot()) {
                        rootsModel.selectRoot(id);
                    }
                });
            }
        }

        private static boolean isIn(EventTarget target, Node parent) {
            Node node = target instanceof Node hit ? hit : null;
            while (node != null && node != parent) {
                node = node.getParent();
            }
            return node != null;
        }

        private NumberField coordinate(String name, ToDoubleFunction<Root> get, DoubleFunction<Root> change) {
            NumberField field = new NumberField("root-" + entry.id() + "-" + name, model,
                    () -> Numbers.exact(get.applyAsDouble(entry.position())), text -> {
                OptionalDouble value = Numbers.parseDecimal(text);
                if (value.isEmpty()) {
                    return false;
                }
                Root moved = change.apply(value.getAsDouble());
                return rootsModel.moveRoot(entry.id(), moved.re(), moved.im());
            });
            field.setPrefColumnCount(4);
            HBox.setHgrow(field, Priority.ALWAYS);
            return field;
        }

        void show(RootEntry newEntry, int newNumber) {
            entry = newEntry;
            number.setText(String.valueOf(newNumber));
            color.refresh();
            re.refresh();
            im.refresh();
        }
    }
}
