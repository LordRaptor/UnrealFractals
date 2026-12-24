package lu.unreal.newtonfractals.app;

import javafx.scene.control.Label;
import javafx.scene.control.MenuItem;
import javafx.scene.control.TitledPane;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.Region;
import lu.unreal.newtonfractals.fractal.newton.NewtonParameters;

import java.util.List;

import static lu.unreal.newtonfractals.app.Settings.decimalField;
import static lu.unreal.newtonfractals.app.Settings.row;
import static lu.unreal.newtonfractals.app.Settings.rows;

/** The roots, A and the polynomial in the window. */
final class NewtonControls implements FractalControls {

    private final NewtonModel newton;
    private final UserSettings settings;
    private final RootHandles handles = new RootHandles();

    NewtonControls(NewtonModel newton, UserSettings settings) {
        this.newton = newton;
        this.settings = settings;
    }

    @Override
    public List<TitledPane> sections() {
        RootsSection roots = new RootsSection(newton);
        TitledPane rootsPane = Settings.folding("roots", "", settings, roots);
        rootsPane.textProperty().bind(roots.titleProperty());
        return List.of(rootsPane, factorSection());
    }

    @Override
    public List<TitledPane> lastSections() {
        return List.of(Settings.folding("polynomial", "Polynomial", settings, new PolynomialSection(newton).node()));
    }

    private TitledPane factorSection() {
        ExplorerModel model = newton.explorer();
        NumberField re = decimalField("factor-re", model, () -> newton.factor().re(),
                value -> newton.setFactor(value, newton.factor().im()));
        NumberField im = decimalField("factor-im", model, () -> newton.factor().im(),
                value -> newton.setFactor(newton.factor().re(), value));
        Label hint = new Label();
        hint.setId("attraction-hint");
        hint.getStyleClass().add("hint");
        hint.setWrapText(true);
        hint.setMinHeight(Region.USE_PREF_SIZE);
        hint.setTooltip(new Tooltip("""
                A root of multiplicity m attracts nearby points only if |1 − A/m| < 1.
                Otherwise much of the picture may stay black."""));
        model.stateProperty().subscribe(state -> hint.setText(
                newton.factor().attractionHint(newton.roots().highestMultiplicity())));

        NumberField epsilon = decimalField("epsilon", model, newton::epsilon, newton::setEpsilon);
        epsilon.setTooltip(new Tooltip("How close to a root the calculation stops, "
                + Numbers.exact(NewtonParameters.MIN_EPSILON) + " to " + Numbers.exact(NewtonParameters.MAX_EPSILON)));
        return Settings.folding("factor", "Factor A", settings, rows(row("Real", re), row("Imaginary", im)),
                new FactorPad(newton), hint, Settings.button("reset-factor", "Reset to 1", () -> newton.setFactor(1, 0)),
                rows(row("Epsilon", epsilon)));
    }

    @Override
    public RootHandles handles() {
        return handles;
    }

    @Override
    public void placeHandles(CanvasGeometry geometry) {
        handles.update(newton.roots(), newton.selectedRoot(), geometry);
    }

    @Override
    public void install(PreviewPane pane) {
        RootMouseHandler.install(pane, handles, newton);
    }

    @Override
    public String hint() {
        return newton.roots().isEmpty() ? "Double-click to place a root" : "";
    }

    @Override
    public List<MenuItem> editItems() {
        return List.of(MainMenu.item("Add root", null, newton::addRootInView),
                MainMenu.enabledIf(newton.selectedRootProperty().map(id -> id.intValue() != RootList.NONE),
                        MainMenu.item("Delete root", "Delete", this::deleteSelected)));
    }

    @Override
    public void deleteSelected() {
        newton.removeRoot(newton.selectedRoot());
    }

    @Override
    public List<InputHelp> help() {
        return List.of(new InputHelp("Add a root", "Double-click an empty place"),
                new InputHelp("Move a root", "Drag its handle"),
                new InputHelp("Delete the selected root", "Delete"));
    }
}
