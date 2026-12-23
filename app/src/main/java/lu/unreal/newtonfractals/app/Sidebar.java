package lu.unreal.newtonfractals.app;

import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.VBox;
import lu.unreal.newtonfractals.engine.Viewport;
import lu.unreal.newtonfractals.fractal.newton.NewtonParameters;
import lu.unreal.newtonfractals.scene.FrameShape;
import lu.unreal.newtonfractals.scene.ImageSize;

import java.util.List;

import static lu.unreal.newtonfractals.app.Settings.decimalField;
import static lu.unreal.newtonfractals.app.Settings.integerField;
import static lu.unreal.newtonfractals.app.Settings.row;
import static lu.unreal.newtonfractals.app.Settings.rows;
import static lu.unreal.newtonfractals.app.Settings.section;

/** The settings next to the preview, one section below the other. */
final class Sidebar extends ScrollPane {

    private final ExplorerModel model;

    Sidebar(ExplorerModel model) {
        this.model = model;
        getStyleClass().add("sidebar");
        setFitToWidth(true);
        setHbarPolicy(ScrollBarPolicy.NEVER);
        VBox sections = new VBox(new RootsSection(model), new PolynomialSection(model).node(), factorSection(),
                viewportSection(), previewQualitySection(), finalRenderSection(), new ColoringSection(model).node());
        sections.getStyleClass().add("sections");
        setContent(sections);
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
        return section("Factor A", rows(row("Real", re), row("Imaginary", im)), new FactorPad(model), hint,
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
        return section("Viewport",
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

        Node settings = rows(Settings.quality("", model, () -> model.state().previewQuality(), model::setPreviewQuality));
        settings.disableProperty().bind(atFinalQuality.selectedProperty());
        return section("Preview quality", settings, atFinalQuality);
    }

    private Node finalRenderSection() {
        NumberField width = integerField("output-width", model, () -> model.state().outputSize().width(),
                value -> setOutputSize(value, model.state().outputSize().height()));
        NumberField height = integerField("output-height", model, () -> model.state().outputSize().height(),
                value -> setOutputSize(model.state().outputSize().width(), value));
        for (NumberField field : List.of(width, height)) {
            field.setTooltip(new Tooltip("Pixels, 1 to " + ImageSize.MAX_SIDE));
        }
        return section("Final render", rows(row("Width", width), row("Height", height)),
                rows(Settings.quality("final-", model, () -> model.state().finalQuality(), model::setFinalQuality)));
    }

    private boolean setOutputSize(int width, int height) {
        if (!ImageSize.isSide(width) || !ImageSize.isSide(height)) {
            return false;
        }
        model.setOutputSize(new ImageSize(width, height));
        return true;
    }
}
