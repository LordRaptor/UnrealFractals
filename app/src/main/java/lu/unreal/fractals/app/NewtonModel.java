package lu.unreal.fractals.app;

import lu.unreal.fractals.engine.Viewport;
import lu.unreal.fractals.fractal.newton.NewtonFormula;
import lu.unreal.fractals.fractal.newton.NewtonFractal;
import lu.unreal.fractals.fractal.newton.Root;

/**
 * The rules for changing a Newton fractal, and for the map of a root. The marked point is that root. The map is about the
 * selected one, so on the map there always is one, and selecting another changes the scene. From the Newton fractal it is the
 * selected one, or the last one if none is selected.
 */
final class NewtonModel extends RootsModel implements MarkedPoint {

    /** Selecting one root after the other on the map is one step for undo. */
    private static final Object SELECTION = new Object();

    NewtonModel(ExplorerModel explorer) {
        super(explorer);
    }

    @Override
    public NewtonModule module() {
        return NewtonModule.INSTANCE;
    }

    @Override
    NewtonContent content() {
        return (NewtonContent) super.content();
    }

    @Override
    public boolean isMapShown() {
        return content().isMap();
    }

    @Override
    boolean isAboutSelectedRoot() {
        return isMapShown();
    }

    @Override
    int selectedRoot() {
        return isShown() && isMapShown() ? content().varied() : super.selectedRoot();
    }

    @Override
    void selectRoot(int id) {
        if (!isMapShown()) {
            super.selectRoot(id);
        } else if (roots().find(id).isPresent()) {
            explorer().edit(SELECTION, () -> {
                explorer().changeContent(content().withVaried(id));
                return true;
            });
        }
    }

    /** The content with the root that links the sides now. */
    private NewtonContent linked() {
        return content().linkedTo(selectedRoot());
    }

    /** The id of the root that the map is about, or would be; {@link RootList#NONE} if there are no roots. */
    int linkedRoot() {
        return linked().varied();
    }

    /** Its place in the list, beginning with 1. */
    int linkedNumber() {
        return content().number(linkedRoot());
    }

    /** Not a number if there are no roots. */
    @Override
    public double re() {
        return roots().find(linkedRoot()).map(root -> root.position().re()).orElse(Double.NaN);
    }

    @Override
    public double im() {
        return roots().find(linkedRoot()).map(root -> root.position().im()).orElse(Double.NaN);
    }

    @Override
    public FractalContent.OtherSide otherSide() {
        return linked().otherSide();
    }

    /**
     * Around the average of the roots, where the map begins. So the middle belongs to the root whose color the map has at the
     * position of its root. The brightness can differ a little if A is not 1 or if roots are at the same place.
     */
    @Override
    public Viewport pictureViewport() {
        Root average = NewtonContent.average(roots().positions());
        return new Viewport(average.re(), average.im(), NewtonFractal.INSTANCE.startViewport().height());
    }

    @Override
    public boolean moveTo(double re, double im) {
        if (roots().isEmpty()) {
            return false;
        }
        if (!NewtonFormula.isAllowed(re, im)) {
            return explorer().refuse(ExplorerModel.Limit.RANGE);
        }
        explorer().changeContent(withLinkedRootAt(re, im));
        return true;
    }

    /** From now on, the map is about this root, whatever is selected later. */
    private NewtonContent withLinkedRootAt(double re, double im) {
        NewtonContent linked = linked();
        return linked.withRoots(linked.roots().change(linked.varied(), entry -> entry.withPosition(new Root(re, im))));
    }

    @Override
    public boolean open(double re, double im) {
        if (roots().isEmpty()) {
            return false;
        }
        if (!NewtonFormula.isAllowed(re, im)) {
            return explorer().refuse(ExplorerModel.Limit.RANGE);
        }
        explorer().showOtherSide(withLinkedRootAt(re, im));
        return true;
    }

    @Override
    String mouseHint() {
        if (!isMapShown()) {
            return super.mouseHint();
        }
        if (!content().isMapDefined()) {
            return "The map of a root needs at least 3 roots.";
        }
        return "Every point of the picture is a position of the selected root. The color says where the average of all roots ends "
                + "up. Black: it never settles." + (content().mapFormula().findsAllCycles() ? ""
                : " With more than 3 roots or another A than 1, many black areas of the Newton fractals are not found.");
    }

    @Override
    String addHint() {
        return isMapShown() && content().isMapDefined() ? "In the middle of the map" : super.addHint();
    }
}
