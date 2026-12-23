package lu.unreal.newtonfractals.app;

import javafx.geometry.HPos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.util.StringConverter;
import lu.unreal.newtonfractals.engine.Downsampler;
import lu.unreal.newtonfractals.engine.Viewport;
import lu.unreal.newtonfractals.fractal.newton.NewtonParameters;

import java.util.List;
import java.util.OptionalDouble;
import java.util.OptionalInt;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.stream.IntStream;

/** The settings next to the preview, one section below the other. */
final class Sidebar extends ScrollPane {

    private final ExplorerModel model;

    Sidebar(ExplorerModel model) {
        this.model = model;
        getStyleClass().add("sidebar");
        setFitToWidth(true);
        setHbarPolicy(ScrollBarPolicy.NEVER);
        VBox sections = new VBox(viewportSection(), previewQualitySection());
        sections.getStyleClass().add("sections");
        setContent(sections);
    }

    private Node viewportSection() {
        NumberField re = viewportField("center-re", Viewport::centerRe,
                (old, value) -> new Viewport(value, old.centerIm(), old.height()));
        NumberField im = viewportField("center-im", Viewport::centerIm,
                (old, value) -> new Viewport(old.centerRe(), value, old.height()));
        NumberField height = viewportField("height", Viewport::height,
                (old, value) -> value > 0 ? new Viewport(old.centerRe(), old.centerIm(), value) : null);

        ComboBox<AspectRatio> aspectRatio = choice("aspect-ratio", AspectRatio.CHOICES, AspectRatio::label,
                model::setAspectRatio);
        model.geometryProperty().subscribe(geometry -> aspectRatio.setValue(geometry.aspectRatio()));

        Button reset = new Button("Reset view");
        reset.setId("reset-viewport");
        reset.setTooltip(new Tooltip("Home"));
        reset.setMaxWidth(Double.MAX_VALUE);
        reset.setOnAction(event -> model.resetViewport());

        return section("Viewport",
                row("Center re", re), row("Center im", im), row("Height", height), row("Aspect ratio", aspectRatio),
                row("", reset));
    }

    private Node previewQualitySection() {
        NumberField iterations = new NumberField(() -> Integer.toString(model.iterationLimitProperty().get()), text -> {
            OptionalInt value = Numbers.parseInteger(text);
            return value.isPresent() && model.setIterationLimit(value.getAsInt());
        });
        iterations.setId("iteration-limit");
        iterations.setTooltip(new Tooltip("1 to " + NewtonParameters.MAX_ITERATION_LIMIT));
        model.iterationLimitProperty().subscribe(iterations::refresh);

        List<Integer> samples = IntStream.rangeClosed(1, Downsampler.MAX_SAMPLES_PER_SIDE).boxed().toList();
        ComboBox<Integer> supersampling = choice("supersampling", samples, n -> n == 1 ? "1 (off)" : n + " x " + n,
                model::setSupersampling);
        supersampling.setTooltip(new Tooltip("Samples per pixel, calculated once you pause"));
        model.supersamplingProperty().subscribe(value -> supersampling.setValue(value.intValue()));

        return section("Preview quality", row("Iteration limit", iterations), row("Samples per pixel", supersampling));
    }

    private interface ViewportChange {

        /** Returns null if the value is not possible. */
        Viewport apply(Viewport old, double value);
    }

    private NumberField viewportField(String id, Function<Viewport, Double> get, ViewportChange change) {
        NumberField field = new NumberField(() -> Numbers.exact(get.apply(model.viewport())), text -> {
            OptionalDouble value = Numbers.parseDecimal(text);
            if (value.isEmpty()) {
                return false;
            }
            Viewport viewport = change.apply(model.viewport(), value.getAsDouble());
            return viewport != null && model.setViewport(viewport);
        });
        field.setId(id);
        model.geometryProperty().subscribe(field::refresh);
        return field;
    }

    private static <T> ComboBox<T> choice(String id, List<T> values, Function<T, String> label, Consumer<T> apply) {
        ComboBox<T> box = new ComboBox<>();
        box.setId(id);
        box.getItems().setAll(values);
        box.setMaxWidth(Double.MAX_VALUE);
        box.setConverter(new StringConverter<>() {
            @Override
            public String toString(T value) {
                return value == null ? "" : label.apply(value);
            }

            @Override
            public T fromString(String text) {
                throw new UnsupportedOperationException("The box is not editable");
            }
        });
        box.setOnAction(event -> apply.accept(box.getValue()));
        return box;
    }

    private record Row(String label, Node control) {
    }

    private static Row row(String label, Node control) {
        return new Row(label, control);
    }

    private static Node section(String title, Row... rows) {
        Label heading = new Label(title);
        heading.getStyleClass().add("section-title");
        GridPane grid = new GridPane();
        grid.getStyleClass().add("settings");
        ColumnConstraints labels = new ColumnConstraints(110);
        ColumnConstraints controls = new ColumnConstraints();
        controls.setHgrow(Priority.ALWAYS);
        controls.setHalignment(HPos.LEFT);
        controls.setFillWidth(true);
        grid.getColumnConstraints().addAll(labels, controls);
        for (int i = 0; i < rows.length; i++) {
            Label label = new Label(rows[i].label());
            label.setLabelFor(rows[i].control());
            grid.addRow(i, label, rows[i].control());
        }
        VBox section = new VBox(heading, grid);
        section.getStyleClass().add("section");
        return section;
    }
}
