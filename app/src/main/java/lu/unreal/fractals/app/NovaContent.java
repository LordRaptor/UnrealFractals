package lu.unreal.fractals.app;

import lu.unreal.fractals.engine.Viewport;
import lu.unreal.fractals.fractal.FractalDefinition;
import lu.unreal.fractals.fractal.newton.NewtonFormula;
import lu.unreal.fractals.fractal.newton.NewtonParameters;
import lu.unreal.fractals.fractal.newton.NovaFormula;
import lu.unreal.fractals.fractal.newton.NovaFractal;
import lu.unreal.fractals.fractal.newton.NovaMapFormula;
import lu.unreal.fractals.fractal.newton.NovaMapFractal;
import lu.unreal.fractals.fractal.newton.NovaStart;
import lu.unreal.fractals.fractal.newton.Root;

import java.util.List;
import java.util.Optional;

/**
 * The roots and A of a Newton fractal with a marked point c, and the map of all c.
 *
 * @param isMap         whether the map is shown, and not the picture for c
 * @param otherViewport where the side that is not shown was left
 */
record NovaContent(boolean isMap, RootList roots, Factor factor, double epsilon, Point c, Start start,
                   Viewport otherViewport) implements RootsContent {

    /** A point of the complex plane. */
    record Point(double re, double im) {

        Point {
            re += 0.0; // -0.0 becomes 0, which is the same place
            im += 0.0;
        }
    }

    /**
     * Where z begins on the map.
     *
     * @param root  the id of the root whose critical point it is, or {@link RootList#NONE}
     * @param other the chosen place if there is no root, otherwise null
     */
    record Start(int root, Point other) {

        static Start ofRoot(int id) {
            return new Start(id, null);
        }

        static Start at(double re, double im) {
            return new Start(RootList.NONE, new Point(re, im));
        }
    }

    /**
     * Files leave out c if it is this, and the start if it is that of the first root. So neither may ever change, or scenes of
     * users would look different.
     */
    private static final Point USUAL_C = new Point(-0.46, 0.03);
    private static final int FIRST_ID = 1;

    static final NovaContent START = new NovaContent(true, RootList.of(NewtonContent.START_ROOTS), Factor.ONE,
            NewtonParameters.DEFAULT_EPSILON, USUAL_C, Start.ofRoot(FIRST_ID), NovaFractal.INSTANCE.startViewport());

    /** If the root where it starts is gone, it starts at the first one. */
    NovaContent {
        if (start.other() == null && roots.find(start.root()).isEmpty()) {
            start = Start.ofRoot(roots.isEmpty() ? FIRST_ID : roots.entries().getFirst().id());
        }
    }

    /** What a file contains that only has this one side. */
    static NovaContent of(FractalDefinition<?> definition, List<Integer> partColors) {
        return switch (definition.parameters()) {
            case NovaFormula formula -> {
                RootList roots = roots(formula.newton(), partColors);
                yield new NovaContent(false, roots, factor(formula.newton()), formula.newton().epsilon(),
                        new Point(formula.cRe(), formula.cIm()), Start.ofRoot(FIRST_ID), NovaMapFractal.INSTANCE.startViewport());
            }
            case NovaMapFormula formula -> {
                RootList roots = roots(formula.newton(), partColors);
                yield new NovaContent(true, roots, factor(formula.newton()), formula.newton().epsilon(), USUAL_C,
                        start(formula.start(), roots), NovaFractal.INSTANCE.startViewport());
            }
            default -> throw new IllegalArgumentException("Not a Nova fractal");
        };
    }

    private static RootList roots(NewtonFormula formula, List<Integer> colors) {
        return colors.isEmpty() ? RootList.of(formula.roots()) : RootList.of(formula.roots(), colors);
    }

    private static Factor factor(NewtonFormula formula) {
        return new Factor(formula.aRe(), formula.aIm());
    }

    private static Start start(NovaStart start, RootList roots) {
        return switch (start) {
            case NovaStart.At(double re, double im) -> Start.at(re, im);
            case NovaStart.AtRoot(int index) -> Start.ofRoot(
                    index < roots.entries().size() ? roots.entries().get(index).id() : FIRST_ID);
        };
    }

    NovaContent withC(Point newC) {
        return new NovaContent(isMap, roots, factor, epsilon, newC, start, otherViewport);
    }

    NovaContent withStart(Start newStart) {
        return new NovaContent(isMap, roots, factor, epsilon, c, newStart, otherViewport);
    }

    @Override
    public NovaContent withRoots(RootList newRoots) {
        return new NovaContent(isMap, newRoots, factor, epsilon, c, start, otherViewport);
    }

    @Override
    public NovaContent withFactor(Factor newFactor) {
        return new NovaContent(isMap, roots, newFactor, epsilon, c, start, otherViewport);
    }

    @Override
    public NovaContent withEpsilon(double newEpsilon) {
        return new NovaContent(isMap, roots, factor, newEpsilon, c, start, otherViewport);
    }

    private NewtonFormula newton() {
        return new NewtonFormula(roots.positions(), factor.re(), factor.im(), epsilon);
    }

    /** The map as it is calculated, whichever side is shown. */
    NovaMapFormula mapFormula() {
        NovaStart ofMap = start.other() != null ? new NovaStart.At(start.other().re(), start.other().im())
                : new NovaStart.AtRoot(roots.isEmpty() ? 0 : roots.entries().indexOf(roots.find(start.root()).orElseThrow()));
        return new NovaMapFormula(newton(), ofMap);
    }

    private FractalDefinition<?> side(boolean map) {
        return map ? new FractalDefinition<>(NovaMapFractal.INSTANCE, mapFormula())
                : new FractalDefinition<>(NovaFractal.INSTANCE, new NovaFormula(newton(), c.re(), c.im()));
    }

    @Override
    public FractalDefinition<?> definition() {
        return side(isMap);
    }

    @Override
    public OtherSide otherSide() {
        return new OtherSide(side(!isMap), otherViewport);
    }

    @Override
    public OtherSide usualOtherSide() {
        return of(definition(), List.of()).otherSide();
    }

    /** Only takes from it what this side does not have: c or the start. */
    @Override
    public NovaContent withOtherSide(OtherSide side) {
        NovaContent changed = switch (side.definition().parameters()) {
            case NovaFormula formula when isMap -> withC(new Point(formula.cRe(), formula.cIm()));
            case NovaMapFormula formula when !isMap -> withStart(start(formula.start(), roots));
            default -> throw new IllegalArgumentException("Not the other side");
        };
        return new NovaContent(isMap, roots, factor, epsilon, changed.c, changed.start, side.viewport());
    }

    @Override
    public NovaContent turned(Viewport left) {
        return new NovaContent(!isMap, roots, factor, epsilon, c, start, left);
    }

    /** The map only keeps its start if it is the same root there, and not another one that happens to have this id. */
    @Override
    public NovaContent takeOver(FractalContent other, boolean isContinued) {
        NovaContent changed = (NovaContent) RootsContent.super.takeOver(other, isContinued);
        boolean isSameRoot = isContinued || position(start.root()).equals(changed.position(start.root()));
        return start.other() != null || isSameRoot ? changed : changed.withStart(Start.ofRoot(FIRST_ID));
    }

    private Optional<Root> position(int id) {
        return roots.find(id).map(RootEntry::position);
    }

    @Override
    public NovaContent withViewOf(FractalContent other) {
        NovaContent that = (NovaContent) other;
        return new NovaContent(that.isMap, roots, factor, epsilon, c, start, that.otherViewport);
    }

    @Override
    public String summary() {
        return isMap ? "Map of c, " + describeRoots() : describeRoots() + ", " + status();
    }

    @Override
    public String status() {
        return "c = " + Numbers.exact(c.re(), c.im());
    }
}
