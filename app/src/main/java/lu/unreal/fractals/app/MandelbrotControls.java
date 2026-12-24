package lu.unreal.fractals.app;

import javafx.event.EventHandler;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.control.TitledPane;
import javafx.scene.control.Tooltip;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import lu.unreal.fractals.fractal.mandelbrot.JuliaFractal;
import lu.unreal.fractals.fractal.mandelbrot.JuliaFractal.Parameter;

import java.util.List;

import static lu.unreal.fractals.app.Settings.decimalField;

/** The point c in the window: its handle on the Mandelbrot set, and a section with a small picture of the other side. */
final class MandelbrotControls implements FractalControls {

    /** A value of c with a well-known Julia set. */
    record Known(String name, double re, double im) {
    }

    static final List<Known> KNOWN = List.of(new Known("Spirals", -0.8, 0.156), new Known("Rabbit", -0.1226, 0.7449),
            new Known("Basilica", -1, 0), new Known("San Marco", -0.75, 0), new Known("Siegel disc", -0.390541, -0.586788),
            new Known("Dendrite", 0, 1));

    private final MandelbrotModel model;
    private final PointHandle handle = new PointHandle("point-handle");
    private final Label handleHint = new Label("c: double-click to open its Julia set");
    private final Pane handles = new Pane(handle, handleHint);
    private final OtherSidePicture otherSide;
    private final List<TitledPane> sections;

    MandelbrotControls(MandelbrotModel model, UserSettings settings) {
        this.model = model;
        handles.setMouseTransparent(true);
        handleHint.getStyleClass().add("handle-hint");
        handleHint.setManaged(false);
        handleHint.setVisible(false);

        Label hint = new Label();
        hint.setId("other-side-hint");
        hint.getStyleClass().add("hint");
        hint.setWrapText(true);
        hint.setMinHeight(Region.USE_PREF_SIZE);
        TitledPane section = Settings.folding("parameter-c", "", settings, fields(), knownValues());
        otherSide = new OtherSidePicture(model, section.expandedProperty());
        ((Pane) section.getContent()).getChildren().addAll(otherSide, hint);
        model.explorer().stateProperty().subscribe(state -> {
            section.setText(model.isMapShown() ? "Julia set of c" : "Parameter c");
            hint.setText(model.isMapShown() ? "The Julia set of the marked point. Click it to open it."
                    : "Drag on the map to change c. Turn the wheel to zoom it. Click it to open it.");
        });
        sections = List.of(section);
    }

    private Node fields() {
        NumberField re = decimalField("c-re", model.explorer(), model::re, value -> model.moveTo(value, model.im()));
        NumberField im = decimalField("c-im", model.explorer(), model::im, value -> model.moveTo(model.re(), value));
        for (NumberField field : List.of(re, im)) {
            field.setTooltip(new Tooltip((field == re ? "Real" : "Imaginary") + " part, up to "
                    + Numbers.exact(JuliaFractal.MAX_PARAMETER)));
            field.setPrefWidth(100);
            HBox.setHgrow(field, Priority.ALWAYS);
        }
        HBox fields = new HBox(new Label("c"), re, new Label("+"), im, new Label("i"));
        fields.getStyleClass().add("complex-fields");
        return fields;
    }

    private MenuButton knownValues() {
        MenuButton button = new MenuButton("Well-known values");
        button.setId("known-values");
        button.setMaxWidth(Double.MAX_VALUE);
        for (Known known : KNOWN) {
            MenuItem item = new MenuItem(known.name() + ": " + MandelbrotContent.text(new Parameter(known.re(), known.im())));
            item.setOnAction(event -> model.moveTo(known.re(), known.im()));
            button.getItems().add(item);
        }
        return button;
    }

    @Override
    public List<TitledPane> sections() {
        return sections;
    }

    @Override
    public Pane handles() {
        return handles;
    }

    @Override
    public void placeHandles(CanvasGeometry geometry) {
        if (!model.isMapShown()) {
            handle.setVisible(false);
            handleHint.setVisible(false);
            return;
        }
        handle.show(geometry, model.re(), model.im());
        handleHint.autosize();
        double right = handle.getLayoutX() + 22;
        boolean fits = right + handleHint.getWidth() <= geometry.width();
        handleHint.relocate(fits ? right : handle.getLayoutX() - 22 - handleHint.getWidth(),
                handle.getLayoutY() - handleHint.getHeight() / 2);
    }

    private void showHovered(boolean hovered) {
        handle.setHovered(hovered);
        handleHint.setVisible(hovered);
    }

    @Override
    public EventHandler<MouseEvent> mouseHandler(PreviewPane pane) {
        return new PointMouseHandler(pane, model, this::showHovered);
    }

    @Override
    public List<InputHelp> help() {
        return List.of(new InputHelp("Change c", "Drag its handle, or drag on the small Mandelbrot set"),
                new InputHelp("Open the Julia set of a point", "Double-click the point"),
                new InputHelp("Change to the other side", "Click its small picture"),
                new InputHelp("Zoom the small Mandelbrot set", "Turn the mouse wheel over it"),
                new InputHelp("Change a color of the palette", "Click it"),
                new InputHelp("Add or remove a color anywhere", "Right-click a color of the palette"));
    }

    OtherSidePicture otherSide() {
        return otherSide;
    }

    @Override
    public void close() {
        otherSide.close();
    }
}
