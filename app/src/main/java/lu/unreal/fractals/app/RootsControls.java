package lu.unreal.fractals.app;

import javafx.scene.control.Label;
import javafx.scene.control.MenuItem;
import javafx.scene.control.TitledPane;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.Region;
import lu.unreal.fractals.fractal.newton.NewtonParameters;

import java.util.List;

import static lu.unreal.fractals.app.Settings.decimalField;
import static lu.unreal.fractals.app.Settings.row;
import static lu.unreal.fractals.app.Settings.rows;

/** What every fractal with roots and A has in the window: the sections, the menu items and the Delete key. */
final class RootsControls {

    static final FractalControls.InputHelp SNAP_HELP =
            new FractalControls.InputHelp("Snap a root to the grid", "Hold Shift while dragging it");
    static final List<FractalControls.InputHelp> HELP = List.of(
            new FractalControls.InputHelp("Add a root", "Double-click an empty place"),
            new FractalControls.InputHelp("Move a root", "Drag its handle"),
            SNAP_HELP,
            new FractalControls.InputHelp("Delete the selected root", "Delete"));

    private final RootsModel rootsModel;
    private final UserSettings settings;
    private final String idPrefix;
    private final TitledPane roots;
    private final TitledPane factor;
    private final TitledPane polynomial;
    private final List<MenuItem> editItems;

    /** @param idPrefix makes the ids of the sections different from those of another fractal, because each is folded on its own */
    RootsControls(RootsModel rootsModel, UserSettings settings, String idPrefix, String epsilonHint) {
        this.rootsModel = rootsModel;
        this.settings = settings;
        this.idPrefix = idPrefix;
        roots = rootsSection();
        factor = factorSection(epsilonHint);
        polynomial = Settings.folding(idPrefix + "polynomial", "Polynomial", settings, new PolynomialSection(rootsModel).node());
        editItems = List.of(MainMenu.item("Add root", null, rootsModel::addRootInView),
                MainMenu.enabledIf(rootsModel.selectedRootProperty().map(id -> id.intValue() != RootList.NONE),
                        MainMenu.item("Delete root", "Delete", this::deleteSelected)));
    }

    private TitledPane rootsSection() {
        RootsSection list = new RootsSection(rootsModel, settings);
        TitledPane section = Settings.folding(idPrefix + "roots", "", settings, list);
        section.textProperty().bind(list.titleProperty());
        section.expandedProperty().subscribe((before, expanded) -> {
            if (!expanded && rootsModel.isShown()) {
                rootsModel.explorer().applyTrial(); // nobody would expect undo to cancel what is out of sight
            }
        });
        return section;
    }

    private TitledPane factorSection(String epsilonHint) {
        ExplorerModel model = rootsModel.explorer();
        NumberField re = decimalField("factor-re", model, () -> rootsModel.factor().re(),
                value -> rootsModel.setFactor(value, rootsModel.factor().im()));
        NumberField im = decimalField("factor-im", model, () -> rootsModel.factor().im(),
                value -> rootsModel.setFactor(rootsModel.factor().re(), value));
        Label hint = new Label();
        hint.setId("attraction-hint");
        hint.getStyleClass().add("hint");
        hint.setWrapText(true);
        hint.setMinHeight(Region.USE_PREF_SIZE);
        hint.setTooltip(new Tooltip("""
                A root of multiplicity m attracts nearby points only if |1 − A/m| < 1.
                Otherwise much of the picture may stay black."""));
        model.stateProperty().subscribe(state -> hint.setText(rootsModel.attractionHint()));

        NumberField epsilon = decimalField("epsilon", model, rootsModel::epsilon, rootsModel::setEpsilon);
        epsilon.setTooltip(new Tooltip(epsilonHint + ", "
                + Numbers.exact(NewtonParameters.MIN_EPSILON) + " to " + Numbers.exact(NewtonParameters.MAX_EPSILON)));
        return Settings.folding(idPrefix + "factor", "Factor A", settings, rows(row("Real", re), row("Imaginary", im)),
                new FactorPad(rootsModel), hint, Settings.button("reset-factor", "Reset to 1", () -> rootsModel.setFactor(1, 0)),
                rows(row("Epsilon", epsilon)));
    }

    /** The list of roots. */
    TitledPane roots() {
        return roots;
    }

    /** A and epsilon. */
    TitledPane factor() {
        return factor;
    }

    TitledPane polynomial() {
        return polynomial;
    }

    List<MenuItem> editItems() {
        return editItems;
    }

    void deleteSelected() {
        rootsModel.removeRoot(rootsModel.selectedRoot());
    }
}
