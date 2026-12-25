package lu.unreal.fractals.app;

import javafx.beans.property.ReadOnlyIntegerProperty;
import javafx.geometry.Rectangle2D;
import lu.unreal.fractals.app.ExplorerModel.Limit;
import lu.unreal.fractals.fractal.newton.NewtonFormula;
import lu.unreal.fractals.fractal.newton.NewtonParameters;
import lu.unreal.fractals.fractal.newton.Root;

import java.util.Optional;
import java.util.random.RandomGenerator;

/**
 * The rules for changing the roots, A and epsilon of a fractal that has them. Has no state of its own: everything is in the
 * {@link ExplorerModel}. While that shows another fractal, this still has the values from before, so that its controls never see
 * anything else.
 */
abstract class RootsModel {

    static final Limit TOO_MANY_ROOTS = new Limit("There can be at most " + NewtonParameters.MAX_ROOTS + " roots");

    /** Distance between a new root and the others, on the canvas. */
    private static final double FREE_SPACE = 40;
    /** After this many random places without enough distance to the others, there is probably no space. */
    private static final int MAX_TRIES = 200;

    private final ExplorerModel explorer;

    RootsModel(ExplorerModel explorer) {
        this.explorer = explorer;
    }

    public ExplorerModel explorer() {
        return explorer;
    }

    /** That of the fractal with these roots. */
    abstract FractalModule module();

    RootsContent content() {
        return contentOf(module());
    }

    /** Whether the picture is one where the roots have a place, and not a map of something else. */
    boolean areRootsShown() {
        return true;
    }

    /**
     * Whether the picture is about the selected root. Then a root is only selected on purpose, and not because it is dragged,
     * added or gets another color.
     */
    boolean isAboutSelectedRoot() {
        return false;
    }

    /** What the mouse does with roots in the picture, as this is not visible there. */
    String mouseHint() {
        return areRootsShown() ? "In the picture, drag a root to move it, or double-click to add one. F1 shows more."
                : "The roots have no place on this map. Open the picture of c to drag them.";
    }

    /** Where the button for a new root puts it. */
    String addHint() {
        return areRootsShown() ? "Or double-click in the picture" : "In the middle of the picture of c";
    }

    /** Where the roots are in the picture. If they are not shown, this is the picture in which they would be. */
    CanvasGeometry geometry() {
        return explorer.geometry();
    }

    /** What A means for the roots, as a sentence for the user. */
    String attractionHint() {
        return factor().attractionHint(roots().highestMultiplicity());
    }

    RootList roots() {
        return content().roots();
    }

    Factor factor() {
        return content().factor();
    }

    double epsilon() {
        return content().epsilon();
    }

    /** The id of the selected part of the fractal being shown. Use {@link #selectedRoot} for its value. */
    ReadOnlyIntegerProperty selectedRootProperty() {
        return explorer.selectedPartProperty();
    }

    /** The id of the selected root, or {@link RootList#NONE}, also while another fractal is shown. */
    int selectedRoot() {
        return isShown() ? explorer.selectedPart() : RootList.NONE;
    }

    /** Does nothing while another fractal is shown, whose parts can have the same ids. */
    void selectRoot(int id) {
        if (isShown()) {
            explorer.selectPart(id);
        }
    }

    boolean isShown() {
        return explorer.module().equals(module());
    }

    /**
     * Adds a root, and selects it unless the picture {@linkplain #isAboutSelectedRoot is about another one}.
     *
     * @return whether that was possible; {@link ExplorerModel#limitProperty} says why not
     */
    boolean addRoot(Root position) {
        if (roots().isFull()) {
            return explorer.refuse(TOO_MANY_ROOTS);
        }
        if (!NewtonFormula.isAllowed(position.re(), position.im())) {
            return explorer.refuse(Limit.RANGE);
        }
        changeRoots(roots().add(position));
        if (!isAboutSelectedRoot()) {
            selectRoot(roots().entries().getLast().id());
        }
        return true;
    }

    /** Adds a root in the middle of the view, or near it if there are others. */
    boolean addRootInView() {
        CanvasGeometry now = geometry();
        double x = now.width() / 2;
        double y = now.height() / 2;
        for (int i = 1; i < 1000 && !isFree(x, y, roots()); i++) { // along a spiral
            double distance = 0.5 * FREE_SPACE * Math.sqrt(i);
            x = now.width() / 2 + distance * Math.cos(i * 2.4);
            y = now.height() / 2 + distance * Math.sin(i * 2.4);
        }
        return addRoot(rootAt(x, y));
    }

    /**
     * Adds roots at random places in the frame, not close to others as long as there is space. This is one step for undo.
     *
     * @return whether any could be added; {@link ExplorerModel#limitProperty} says why not all
     */
    boolean addRandomRoots(int count, RandomGenerator random) {
        Rectangle2D frame = geometry().frame();
        RootList longer = roots();
        for (int i = 0; i < count && !longer.isFull(); i++) {
            Root position = randomPosition(frame, random);
            for (int tries = 1; tries < MAX_TRIES && !isFree(position, longer); tries++) {
                position = randomPosition(frame, random);
            }
            if (!NewtonFormula.isAllowed(position.re(), position.im())) {
                return explorer.refuse(Limit.RANGE);
            }
            longer = longer.add(position);
        }
        int added = longer.entries().size() - roots().entries().size();
        changeRoots(longer);
        if (added < count) {
            explorer.refuse(TOO_MANY_ROOTS);
        }
        return added > 0;
    }

    /** The roots without those that are only shown for trial. */
    RootList rootsWithoutTrial() {
        return isShown() ? ((RootsContent) explorer.contentWithoutTrial()).roots() : roots();
    }

    /**
     * Shows the roots in a pattern, as a {@linkplain ExplorerModel#tryContent trial} that replaces an earlier one.
     *
     * @return whether that was possible; {@link ExplorerModel#limitProperty} says why not, and nothing changes then
     */
    boolean tryArrangement(RootArrangement arrangement) {
        if (!isShown()) {
            return false;
        }
        RootList before = rootsWithoutTrial();
        if (!arrangement.fits(before)) {
            return explorer.refuse(TOO_MANY_ROOTS);
        }
        if (!arrangement.places(before).stream().allMatch(place -> NewtonFormula.isAllowed(place.re(), place.im()))) {
            return explorer.refuse(Limit.RANGE);
        }
        explorer.tryContent(((RootsContent) explorer.contentWithoutTrial()).withRoots(arrangement.applyTo(before)));
        return true;
    }

    private Root randomPosition(Rectangle2D frame, RandomGenerator random) {
        return rootAt(frame.getMinX() + random.nextDouble() * frame.getWidth(),
                frame.getMinY() + random.nextDouble() * frame.getHeight());
    }

    private boolean isFree(Root position, RootList others) {
        return isFree(geometry().x(position.re()), geometry().y(position.im()), others);
    }

    private boolean isFree(double x, double y, RootList others) {
        return others.positions().stream()
                .allMatch(root -> Math.hypot(geometry().x(root.re()) - x, geometry().y(root.im()) - y) >= FREE_SPACE);
    }

    /** The place on the canvas in the complex plane. */
    Root rootAt(double x, double y) {
        return new Root(geometry().roundedRe(x), geometry().roundedIm(y));
    }

    boolean moveRoot(int id, double re, double im) {
        if (roots().find(id).isEmpty()) {
            return false;
        }
        if (!NewtonFormula.isAllowed(re, im)) {
            return explorer.refuse(Limit.RANGE);
        }
        changeRoots(roots().change(id, entry -> entry.withPosition(new Root(re, im))));
        return true;
    }

    /** @param rgb 0xRRGGBB */
    void setRootColor(int id, int rgb) {
        changeRoots(roots().change(id, entry -> entry.withColor(rgb)));
    }

    void removeRoot(int id) {
        changeRoots(roots().remove(id));
    }

    boolean setFactor(double re, double im) {
        if (!NewtonFormula.isAllowed(re, im)) {
            return explorer.refuse(Limit.RANGE);
        }
        explorer.changeContent(content().withFactor(new Factor(re, im)));
        return true;
    }

    boolean setEpsilon(double epsilon) {
        if (!(epsilon >= NewtonParameters.MIN_EPSILON && epsilon <= NewtonParameters.MAX_EPSILON)) {
            return false;
        }
        explorer.changeContent(content().withEpsilon(epsilon));
        return true;
    }

    // Another fractal

    /** The other fractal with roots, which can be copied from there. If there are more some day, the user has to choose. */
    Optional<FractalModule> rootsSource() {
        return explorer.modules().all().stream()
                .filter(module -> !module.equals(module()) && module.start() instanceof RootsContent).findFirst();
    }

    /** Whether the other fractal has other roots, colors or another A. */
    boolean canCopyRoots() {
        return rootsSource().map(this::contentOf)
                .filter(source -> !factor().equals(source.factor()) || !roots().looksLike(source.roots())).isPresent();
    }

    /** Replaces the roots with their colors, and A, by what the other fractal has now. */
    void copyRoots() {
        rootsSource().map(this::contentOf).ifPresent(source ->
                explorer.changeContent(content().withRoots(roots().replacedBy(source.roots())).withFactor(source.factor())));
    }

    private RootsContent contentOf(FractalModule withRoots) {
        return (RootsContent) explorer.stateOf(withRoots).design().content();
    }

    private void changeRoots(RootList roots) {
        explorer.changeContent(content().withRoots(roots));
    }
}
