package lu.unreal.fractals.app;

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
import lu.unreal.fractals.engine.Viewport;
import lu.unreal.fractals.scene.FrameShape;
import lu.unreal.fractals.scene.ImageSize;

import java.util.List;
import java.util.function.Supplier;

import static lu.unreal.fractals.app.Settings.decimalField;
import static lu.unreal.fractals.app.Settings.integerField;
import static lu.unreal.fractals.app.Settings.row;
import static lu.unreal.fractals.app.Settings.rows;

/**
 * The settings next to the preview. The sections can be folded, and the final render is always visible at the bottom, however
 * far the others are scrolled.
 */
final class Sidebar extends BorderPane {

    private final ExplorerModel model;
    private final SceneDocument document;
    private final UserSettings settings;
    /** The sections of the fractal being shown, above and below those that all fractals have. */
    private final VBox first = new VBox();
    private final VBox last = new VBox();

    /**
     * @param window   the main window; can supply null as long as there is none
     * @param jobPanel shows the final render in progress
     */
    Sidebar(ExplorerModel model, SceneDocument document, UserSettings settings, Supplier<Window> window, Runnable exportImage,
            Node jobPanel) {
        this.model = model;
        this.document = document;
        this.settings = settings;
        getStyleClass().add("sidebar");
        VBox sections = new VBox(first, section("coloring", "Coloring", new ColoringSection(model).node()), viewportSection(),
                previewQualitySection(), last);
        if (model.modules().all().size() > 1) {
            sections.getChildren().addFirst(fractalSection());
        }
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

    /** From now on, there are the sections of this fractal. */
    void show(FractalControls ofFractal) {
        first.getChildren().setAll(ofFractal.sections());
        last.getChildren().setAll(ofFractal.lastSections());
    }

    private Node fractalSection() {
        ComboBox<FractalModule> chooser = Settings.choice("fractal", model, model.modules().all(), FractalModule::displayName,
                model::module, this::chooseFractal);
        chooser.setCellFactory(list -> new FractalCell(document.filesProperty()));
        chooser.setTooltip(new Tooltip("""
                Every fractal stays as you leave it while the app is open.
                Between Newton and Nova, the roots with their colors and A go along, but only
                if the other one has no file and no unsaved changes, or if its roots, colors
                and A are still those that last went along."""));
        AlsoUnsaved alsoUnsaved = new AlsoUnsaved(model, document.filesProperty(), module -> {
            chooseFractal(module);
            chooser.requestFocus(); // the name that was clicked is gone
        });
        return section("fractal", "Fractal", chooser, alsoUnsaved, new SideSwitch(model));
    }

    private void chooseFractal(FractalModule module) {
        model.chooseFractal(module, settings.newScene(module.start()));
    }

    private TitledPane section(String id, String title, Node... content) {
        return Settings.folding(id, title, settings, content);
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
