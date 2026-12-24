package lu.unreal.fractals.app;

import lu.unreal.fractals.app.ExplorerModel.Limit;
import lu.unreal.fractals.app.NovaContent.Point;
import lu.unreal.fractals.app.NovaContent.Start;
import lu.unreal.fractals.fractal.newton.CriticalPoint;
import lu.unreal.fractals.fractal.newton.NewtonFormula;
import lu.unreal.fractals.fractal.newton.NovaMapFormula;

/** The rules for changing a Nova fractal: c and where the map starts, in addition to the roots. */
final class NovaModel extends RootsModel implements MarkedPoint {

    // The last start point that was calculated. That can take a while with many roots, and it is needed for every change.
    private NovaMapFormula startOf;
    private CriticalPoint startPoint;

    NovaModel(ExplorerModel explorer) {
        super(explorer);
    }

    @Override
    public NovaModule module() {
        return NovaModule.INSTANCE;
    }

    @Override
    NovaContent content() {
        return (NovaContent) super.content();
    }

    @Override
    boolean areRootsShown() {
        return !isMapShown();
    }

    /** On the map, new roots are placed in the picture of c, because the plane of the map is that of c. */
    @Override
    CanvasGeometry geometry() {
        CanvasGeometry shown = super.geometry();
        return isMapShown() ? shown.withViewport(content().otherViewport()) : shown;
    }

    @Override
    String attractionHint() {
        return "With c = 0:\n" + super.attractionHint();
    }

    @Override
    public boolean isMapShown() {
        return content().isMap();
    }

    /** Also in the picture, where c is only a small part of every step, but can be dragged while watching what it does. */
    @Override
    public boolean isHandleShown() {
        return true;
    }

    @Override
    public double re() {
        return content().c().re();
    }

    @Override
    public double im() {
        return content().c().im();
    }

    @Override
    public boolean moveTo(double re, double im) {
        return change(content().withC(new Point(re, im)), re, im);
    }

    @Override
    public boolean open(double re, double im) {
        if (!NewtonFormula.isAllowed(re, im)) {
            return explorer().refuse(Limit.RANGE);
        }
        explorer().showOtherSide(content().withC(new Point(re, im)));
        return true;
    }

    /** Where the map starts. */
    CriticalPoint startPoint() {
        NovaMapFormula formula = content().mapFormula();
        if (!formula.equals(startOf)) {
            startOf = formula;
            startPoint = formula.startPoint();
        }
        return startPoint;
    }

    /** Starts the map at the critical point of a root. */
    void startAtRoot(int id) {
        explorer().changeContent(content().withStart(Start.ofRoot(id)));
    }

    boolean startAt(double re, double im) {
        return change(content().withStart(Start.at(re, im)), re, im);
    }

    private boolean change(NovaContent changed, double re, double im) {
        if (!NewtonFormula.isAllowed(re, im)) {
            return explorer().refuse(Limit.RANGE);
        }
        explorer().changeContent(changed);
        return true;
    }
}
