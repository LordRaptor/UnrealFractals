package lu.unreal.newtonfractals.app;

import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TitledPane;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.VBox;
import javafx.stage.Window;
import lu.unreal.newtonfractals.engine.Viewport;
import lu.unreal.newtonfractals.fractal.newton.NewtonParameters;
import lu.unreal.newtonfractals.scene.FrameShape;
import lu.unreal.newtonfractals.scene.ImageSize;

import java.util.List;
import java.util.function.Supplier;

import static lu.unreal.newtonfractals.app.Settings.decimalField;
import static lu.unreal.newtonfractals.app.Settings.integerField;
import static lu.unreal.newtonfractals.app.Settings.row;
import static lu.unreal.newtonfractals.app.Settings.rows;

/**
 * The settings next to the preview. The sections can be folded, and the final render is always visible at the bottom, however
 * far the others are scrolled.
 */
final class Sidebar extends BorderPane {

    private final ExplorerModel model;
    private final UserSettings settings;

    /**
     * @param window   the main window; can supply null as long as there is none
     * @param jobPanel shows the final render in progress
     */
    Sidebar(ExplorerModel model, UserSettings settings, Supplier<Window> window, Runnable exportImage, Node jobPanel) {
        this.model = model;
        this.settings = settings;
        getStyleClass().add("sidebar");
        RootsSection roots = new RootsSection(model);
        TitledPane rootsPane = section("roots", "", roots);
        rootsPane.textProperty().bind(roots.titleProperty());
        VBox sections = new VBox(rootsPane, factorSection(), section("coloring", "Coloring", new ColoringSection(model).node()),
                viewportSection(), previewQualitySection(),
                section("polynomial", "Polynomial", new PolynomialSection(model).node()));
        ScrollPane scroller = new ScrollPane(sections);
        scroller.setId("sections");
        scroller.setFitToWidth(true);
        scroller.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        setCenter(scroller);

        Button export = Settings.button("export-image", "Export image...", exportImage);
        export.setTooltip(new Tooltip("Ctrl+E"));
        VBox exporting = new VBox(export, jobPanel);
        exporting.getStyleClass().add("export");
        VBox bottom = new VBox(finalRenderSection(window), exporting);
        bottom.getStyleClass().add("final-render");
        setBottom(bottom);
    }

    private TitledPane section(String id, String title, Node... content) {
        return Settings.folding(id, title, settings, content);
    }

    private Node factorSection() {
        NumberField re = decimalField("factor-re", model, () -> model.factor().re(),
                value -> model.setFactor(value, model.factor().im()));
        NumberField im = decimalField("factor-im", model, () -> model.factor().im(),
                value -> model.setFactor(model.factor().re(), value));
        Label hint = new Label();
        hint.setId("attraction-hint");
        hint.getStyleClass().add("hint");
        hint.setWrapText(true);
        hint.setMinHeight(USE_PREF_SIZE);
        hint.setTooltip(new Tooltip("""
                A root of multiplicity m attracts nearby points only if |1 − A/m| < 1.
                Otherwise much of the picture may stay black."""));
        model.stateProperty().subscribe(state -> hint.setText(
                state.design().factor().attractionHint(state.design().roots().highestMultiplicity())));

        NumberField epsilon = decimalField("epsilon", model, () -> model.state().epsilon(), model::setEpsilon);
        epsilon.setTooltip(new Tooltip("How close to a root the calculation stops, "
                + Numbers.exact(NewtonParameters.MIN_EPSILON) + " to " + Numbers.exact(NewtonParameters.MAX_EPSILON)));
        return section("factor", "Factor A", rows(row("Real", re), row("Imaginary", im)), new FactorPad(model), hint,
                Settings.button("reset-factor", "Reset to 1", () -> model.setFactor(1, 0)),
                rows(row("Epsilon", epsilon)));
    }

    private Node viewportSection() {
        NumberField re = decimalField("center-re", model, () -> model.viewport().centerRe(),
                value -> model.setViewport(new Viewport(value, model.viewport().centerIm(), model.viewport().height())));
        NumberField im = decimalField("center-im", model, () -> model.viewport().centerIm(),
                value -> model.setViewport(new Viewport(model.viewport().centerRe(), value, model.viewport().height())));
        NumberField height = decimalField("height", model, () -> model.viewport().height(), value -> value > 0
                && model.setViewport(new Viewport(model.viewport().centerRe(), model.viewport().centerIm(), value)));
        ComboBox<FrameShape> shape = Settings.choice("aspect-ratio", model, List.of(FrameShape.values()),
                Sidebar::label, () -> model.state().frameShape(), model::setFrameShape);
        Button reset = Settings.button("reset-viewport", "Reset view", model::resetViewport);
        reset.setTooltip(new Tooltip("Home"));
        return section("viewport", "Viewport",
                rows(row("Center re", re), row("Center im", im), row("Height", height), row("Aspect ratio", shape)),
                reset);
    }

    private static String label(FrameShape shape) {
        return switch (shape) {
            case MATCH_WINDOW -> "Match window";
            case OUTPUT_SIZE -> "Output size";
            case SQUARE -> "1:1";
            case THREE_TO_TWO -> "3:2";
            case SIXTEEN_TO_NINE -> "16:9";
        };
    }

    private Node previewQualitySection() {
        CheckBox atFinalQuality = new CheckBox("Preview at final quality");
        atFinalQuality.setId("preview-at-final-quality");
        atFinalQuality.setTooltip(new Tooltip("Uses the iteration limit and samples of the final render"));
        model.stateProperty().subscribe(state -> atFinalQuality.setSelected(state.previewAtFinalQuality()));
        atFinalQuality.setOnAction(event -> model.setPreviewAtFinalQuality(atFinalQuality.isSelected()));

        Node quality = rows(Settings.quality("", model, () -> model.state().previewQuality(), model::setPreviewQuality));
        quality.disableProperty().bind(atFinalQuality.selectedProperty());
        return section("preview-quality", "Preview quality", quality, atFinalQuality);
    }

    private Node finalRenderSection(Supplier<Window> window) {
        NumberField width = integerField("output-width", model, () -> model.state().outputSize().width(),
                value -> setOutputSize(value, model.state().outputSize().height()));
        NumberField height = integerField("output-height", model, () -> model.state().outputSize().height(),
                value -> setOutputSize(model.state().outputSize().width(), value));
        for (NumberField field : List.of(width, height)) {
            field.setTooltip(new Tooltip("Pixels, 1 to " + ImageSize.MAX_SIDE));
        }
        ResolutionBox resolution = new ResolutionBox("output-screen", model, window, model::setOutputSize);
        TitledPane section = section("final-render", "",
                rows(row("Resolution", resolution), row("Width", width), row("Height", height)),
                rows(Settings.quality("final-", model, () -> model.state().finalQuality(), model::setFinalQuality)));
        // Also useful while the section is folded.
        section.textProperty().bind(model.stateProperty().map(
                state -> "Final render: " + ExportText.size(state.outputSize())));
        return section;
    }

    private boolean setOutputSize(int width, int height) {
        if (!ImageSize.isSide(width) || !ImageSize.isSide(height)) {
            return false;
        }
        model.setOutputSize(new ImageSize(width, height));
        return true;
    }
}
