package lu.unreal.newtonfractals.app;

import javafx.beans.property.ReadOnlyIntegerProperty;
import javafx.geometry.Rectangle2D;
import lu.unreal.newtonfractals.app.ExplorerModel.Limit;
import lu.unreal.newtonfractals.fractal.newton.NewtonFormula;
import lu.unreal.newtonfractals.fractal.newton.NewtonParameters;
import lu.unreal.newtonfractals.fractal.newton.Root;

import java.util.random.RandomGenerator;

/**
 * The rules for changing a Newton fractal. Has no state of its own: everything is in the {@link ExplorerModel}. While that
 * shows another fractal, this still has the values from before, so that its controls never see anything else.
 */
final class NewtonModel {

    static final Limit TOO_MANY_ROOTS = new Limit("There can be at most " + NewtonParameters.MAX_ROOTS + " roots");

    /** Distance between a new root and the others, on the canvas. */
    private static final double FREE_SPACE = 40;
    /** After this many random places without enough distance to the others, there is probably no space. */
    private static final int MAX_TRIES = 200;

    private final ExplorerModel explorer;

    NewtonModel(ExplorerModel explorer) {
        this.explorer = explorer;
    }

    ExplorerModel explorer() {
        return explorer;
    }

    NewtonContent content() {
        return (NewtonContent) explorer.stateOf(NewtonModule.INSTANCE).design().content();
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

    /** The id of the selected root, or {@link RootList#NONE}. */
    ReadOnlyIntegerProperty selectedRootProperty() {
        return explorer.selectedPartProperty();
    }

    int selectedRoot() {
        return explorer.selectedPart();
    }

    void selectRoot(int id) {
        explorer.selectPart(id);
    }

    /**
     * Adds and selects a root.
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
        selectRoot(roots().entries().getLast().id());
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

    private CanvasGeometry geometry() {
        return explorer.geometry();
    }

    private void changeRoots(RootList roots) {
        explorer.changeContent(content().withRoots(roots));
    }
}
