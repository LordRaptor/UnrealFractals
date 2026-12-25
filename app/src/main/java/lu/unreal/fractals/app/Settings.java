package lu.unreal.fractals.app;

import javafx.geometry.Bounds;
import javafx.geometry.HPos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TitledPane;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.util.StringConverter;
import lu.unreal.fractals.coloring.ColorModel;
import lu.unreal.fractals.coloring.Coloring;
import lu.unreal.fractals.engine.Downsampler;
import lu.unreal.fractals.fractal.Fractal;
import lu.unreal.fractals.scene.Quality;

import java.util.List;
import java.util.OptionalDouble;
import java.util.OptionalInt;
import java.util.function.Consumer;
import java.util.function.DoublePredicate;
import java.util.function.Function;
import java.util.function.IntPredicate;
import java.util.function.Supplier;
import java.util.stream.IntStream;

/** Building blocks for the sections of the sidebar. The controls always show what is in the model. */
final class Settings {

    private Settings() {
    }

    static VBox section(String title, Node... content) {
        Label heading = new Label(title);
        heading.getStyleClass().add("section-title");
        VBox section = new VBox(heading);
        section.getChildren().addAll(content);
        section.getStyleClass().add("section");
        return section;
    }

    /**
     * A section whose content can be hidden by clicking its title. That is remembered.
     *
     * @param id identifies the section in the settings of the user
     */
    static TitledPane folding(String id, String title, UserSettings settings, Node... content) {
        VBox box = new VBox(content);
        box.getStyleClass().add("section");
        TitledPane pane = new TitledPane(title, box);
        pane.setId("section-" + id);
        pane.setAnimated(false);
        pane.setExpanded(!settings.isFolded(id));
        pane.expandedProperty().subscribe((before, expanded) -> settings.setFolded(id, !expanded));
        return pane;
    }

    /** @param description shown when the mouse is over the label; may be null */
    record Row(String label, Node control, String description) {
    }

    static Row row(String label, Node control) {
        return new Row(label, control, null);
    }

    static GridPane rows(Row... rows) {
        return rows(118, rows);
    }

    /** @param labelWidth less than usual where the controls need more space */
    static GridPane rows(double labelWidth, Row... rows) {
        GridPane grid = new GridPane();
        grid.getStyleClass().add("settings");
        ColumnConstraints labels = new ColumnConstraints(labelWidth);
        ColumnConstraints controls = new ColumnConstraints();
        controls.setHgrow(Priority.ALWAYS);
        controls.setHalignment(HPos.LEFT);
        controls.setFillWidth(true);
        grid.getColumnConstraints().addAll(labels, controls);
        for (int i = 0; i < rows.length; i++) {
            Label label = new Label(rows[i].label());
            label.setLabelFor(rows[i].control());
            if (rows[i].description() != null) {
                label.setTooltip(new Tooltip(rows[i].description()));
            }
            grid.addRow(i, label, rows[i].control());
        }
        return grid;
    }

    /** @param change changes the model, or returns false if the value is not allowed */
    static NumberField decimalField(String id, ExplorerModel model, Supplier<Double> current, DoublePredicate change) {
        NumberField field = new NumberField(id, model, () -> Numbers.exact(current.get()), text -> {
            OptionalDouble value = Numbers.parseDecimal(text);
            return value.isPresent() && change.test(value.getAsDouble());
        });
        model.stateProperty().subscribe(state -> field.refresh());
        return field;
    }

    static NumberField integerField(String id, ExplorerModel model, Supplier<Integer> current, IntPredicate change) {
        NumberField field = new NumberField(id, model, () -> current.get().toString(), text -> {
            OptionalInt value = Numbers.parseInteger(text);
            return value.isPresent() && change.test(value.getAsInt());
        });
        model.stateProperty().subscribe(state -> field.refresh());
        return field;
    }

    static <T> ComboBox<T> choice(String id, ExplorerModel model, List<T> values, Function<T, String> label,
                                  Supplier<T> current, Consumer<T> change) {
        ComboBox<T> box = new ComboBox<>();
        box.setId(id);
        box.getItems().setAll(values);
        box.setMaxWidth(Double.MAX_VALUE);
        box.setConverter(converter(label));
        model.stateProperty().subscribe(state -> box.setValue(current.get()));
        box.setOnAction(event -> change.accept(box.getValue()));
        return box;
    }

    /** Chooses among the color models of the fractal being shown. */
    static ComboBox<ColorModel> colorModelChoice(String id, ExplorerModel model) {
        ComboBox<ColorModel> box = new ComboBox<>();
        box.setId(id);
        box.setMaxWidth(Double.MAX_VALUE);
        box.setConverter(converter(ColorModel::displayName));
        // While the box is adapted to another fractal, it selects whatever it likes. That is not the choice of the user.
        boolean[] adapting = {false};
        model.stateProperty().subscribe(state -> {
            Coloring coloring = state.design().coloring();
            adapting[0] = true;
            if (!box.getItems().equals(coloring.models())) {
                box.getItems().setAll(coloring.models());
            }
            box.setValue(coloring.model());
            adapting[0] = false;
        });
        box.setOnAction(event -> {
            if (!adapting[0]) {
                model.setColorModel(box.getValue());
            }
        });
        return box;
    }

    /** Tells a box how to show its values. */
    static <T> StringConverter<T> converter(Function<T, String> label) {
        return new StringConverter<>() {
            @Override
            public String toString(T value) {
                return value == null ? "" : label.apply(value);
            }

            @Override
            public T fromString(String text) {
                throw new UnsupportedOperationException("The box is not editable");
            }
        };
    }

    static Row[] quality(String idPrefix, ExplorerModel model, Supplier<Quality> current, Consumer<Quality> change) {
        NumberField iterations = integerField(idPrefix + "iteration-limit", model, () -> current.get().iterationLimit(),
                value -> {
                    if (!Quality.isIterationLimit(value)) {
                        return false;
                    }
                    change.accept(current.get().withIterationLimit(value));
                    return true;
                });
        iterations.setTooltip(new Tooltip("1 to " + Fractal.MAX_ITERATION_LIMIT));
        ComboBox<Integer> supersampling = choice(idPrefix + "supersampling", model,
                IntStream.rangeClosed(1, Downsampler.MAX_SAMPLES_PER_SIDE).boxed().toList(),
                n -> n == 1 ? "1 (off)" : n + " × " + n, () -> current.get().supersampling(),
                value -> change.accept(current.get().withSupersampling(value)));
        return new Row[]{row("Iteration limit", iterations), row("Samples per pixel", supersampling)};
    }

    static Button button(String id, String text, Runnable action) {
        Button button = new Button(text);
        button.setId(id);
        button.setMaxWidth(Double.MAX_VALUE);
        button.setOnAction(event -> action.run());
        return button;
    }

    /** Scrolls the innermost pane around this node just as far as needed to see all of it. */
    static void scrollTo(Node node) {
        Node parent = node.getParent();
        while (parent != null && !(parent instanceof ScrollPane)) {
            parent = parent.getParent();
        }
        if (!(parent instanceof ScrollPane scroller)) {
            return;
        }
        scroller.applyCss();
        scroller.layout(); // something new has no position before this
        Node content = scroller.getContent();
        double visible = scroller.getViewportBounds().getHeight();
        double hidden = content.getLayoutBounds().getHeight() - visible;
        if (hidden <= 0) {
            return;
        }
        Bounds place = content.sceneToLocal(node.localToScene(node.getLayoutBounds()));
        double top = scroller.getVvalue() * hidden;
        if (place.getMinY() < top) {
            scroller.setVvalue(place.getMinY() / hidden);
        } else if (place.getMaxY() > top + visible) {
            scroller.setVvalue((place.getMaxY() - visible) / hidden);
        }
    }

    /** Hides a node without leaving a gap. */
    static void show(Node node, boolean visible) {
        node.setVisible(visible);
        node.setManaged(visible);
    }
}
