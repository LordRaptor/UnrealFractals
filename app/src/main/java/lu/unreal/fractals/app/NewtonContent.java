package lu.unreal.fractals.app;

import lu.unreal.fractals.engine.Viewport;
import lu.unreal.fractals.fractal.FractalDefinition;
import lu.unreal.fractals.fractal.newton.NewtonFormula;
import lu.unreal.fractals.fractal.newton.NewtonFractal;
import lu.unreal.fractals.fractal.newton.NewtonMapFormula;
import lu.unreal.fractals.fractal.newton.NewtonMapFractal;
import lu.unreal.fractals.fractal.newton.NewtonParameters;
import lu.unreal.fractals.fractal.newton.Root;

import java.util.List;

/**
 * The roots with their colors and the other parameters of a Newton fractal, and the map of all positions of one root.
 *
 * @param isMap         whether the map is shown, and not the Newton fractal
 * @param epsilon       see {@link NewtonParameters}
 * @param varied        the id of the root that the map is about. Always one that exists, or {@link RootList#NONE} if there are none
 * @param otherViewport where the side that is not shown was left
 */
record NewtonContent(boolean isMap, RootList roots, Factor factor, double epsilon, int varied, Viewport otherViewport)
        implements RootsContent {

    /** The roots of z^3 - 1. */
    static final List<Root> START_ROOTS =
            List.of(new Root(1, 0), new Root(-0.5, Math.sqrt(0.75)), new Root(-0.5, -Math.sqrt(0.75)));

    static final NewtonContent START = of(START_ROOTS);

    /** If the root of the map is gone, it is about the first one. Files leave that out, so this must never change. */
    NewtonContent {
        if (roots.find(varied).isEmpty()) {
            varied = roots.isEmpty() ? RootList.NONE : roots.entries().getFirst().id();
        }
    }

    /** The Newton fractal, with the map as it is at first. */
    NewtonContent(RootList roots, Factor factor, double epsilon) {
        this(false, roots, factor, epsilon, RootList.NONE, NewtonMapFractal.INSTANCE.startViewport());
    }

    /** With default colors, A = 1 and the default epsilon. */
    static NewtonContent of(List<Root> roots) {
        return new NewtonContent(RootList.of(roots), Factor.ONE, NewtonParameters.DEFAULT_EPSILON);
    }

    /** What a file contains that only has this one side. A map does not say where its root is. */
    static NewtonContent of(FractalDefinition<?> definition, List<Integer> partColors) {
        return switch (definition.parameters()) {
            case NewtonFormula formula ->
                    new NewtonContent(roots(formula, partColors), factor(formula), formula.epsilon());
            case NewtonMapFormula map -> {
                RootList roots = roots(map.root() == NewtonMapFormula.NONE ? map.fixed()
                        : map.at(usualPosition(map.fixed().roots())), partColors);
                yield new NewtonContent(true, roots, factor(map.fixed()), map.fixed().epsilon(), idAt(map.root(), roots),
                        NewtonFractal.INSTANCE.startViewport());
            }
            default -> throw new IllegalArgumentException("Not a Newton fractal");
        };
    }

    private static RootList roots(NewtonFormula formula, List<Integer> colors) {
        return colors.isEmpty() ? RootList.of(formula.roots()) : RootList.of(formula.roots(), colors);
    }

    private static Factor factor(NewtonFormula formula) {
        return new Factor(formula.aRe(), formula.aIm());
    }

    private static int idAt(int index, RootList roots) {
        return index >= 0 && index < roots.entries().size() ? roots.entries().get(index).id() : RootList.NONE;
    }

    /**
     * Where the root of a map is if a file does not say so: at the average of the others. If there is one already, it goes up by
     * 1 until the place is free, or down where numbers end. Must never change, because files leave it out.
     */
    private static Root usualPosition(List<Root> others) {
        Root place = average(others);
        double step = place.im() + others.size() > NewtonFormula.MAX_COORDINATE ? -1 : 1;
        while (isTaken(place, others)) {
            place = new Root(place.re(), place.im() + step);
        }
        return place;
    }

    private static boolean isTaken(Root place, List<Root> others) {
        return others.stream().anyMatch(root -> root.re() == place.re() && root.im() == place.im());
    }

    /** Zero if there are none. */
    static Root average(List<Root> roots) {
        return roots.isEmpty() ? new Root(0, 0) : new Root(roots.stream().mapToDouble(Root::re).sum() / roots.size(),
                roots.stream().mapToDouble(Root::im).sum() / roots.size());
    }

    @Override
    public NewtonContent withRoots(RootList newRoots) {
        return new NewtonContent(isMap, newRoots, factor, epsilon, varied, otherViewport);
    }

    @Override
    public NewtonContent withFactor(Factor newFactor) {
        return new NewtonContent(isMap, roots, newFactor, epsilon, varied, otherViewport);
    }

    @Override
    public NewtonContent withEpsilon(double newEpsilon) {
        return new NewtonContent(isMap, roots, factor, newEpsilon, varied, otherViewport);
    }

    NewtonContent withVaried(int id) {
        return new NewtonContent(isMap, roots, factor, epsilon, id, otherViewport);
    }

    private NewtonFormula formula() {
        return new NewtonFormula(roots.positions(), factor.re(), factor.im(), epsilon);
    }

    /** The map as it is calculated, whichever side is shown. */
    NewtonMapFormula mapFormula() {
        return roots.isEmpty() ? new NewtonMapFormula(formula(), NewtonMapFormula.NONE)
                : NewtonMapFormula.of(formula(), number(varied) - 1);
    }

    private FractalDefinition<?> side(boolean map) {
        return map ? new FractalDefinition<>(NewtonMapFractal.INSTANCE, mapFormula())
                : new FractalDefinition<>(NewtonFractal.INSTANCE, formula());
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

    /** Only takes from it what this side does not have: the position of the root of the map, or which one that is. */
    @Override
    public NewtonContent withOtherSide(OtherSide side) {
        NewtonContent changed = switch (side.definition().parameters()) {
            case NewtonFormula formula when isMap -> roots.isEmpty() || formula.roots().size() != roots.entries().size() ? this
                    : withRoots(roots.change(varied, entry -> entry.withPosition(formula.roots().get(number(varied) - 1))));
            case NewtonMapFormula map when !isMap -> withVaried(idAt(map.root(), roots));
            default -> throw new IllegalArgumentException("Not the other side");
        };
        return new NewtonContent(isMap, changed.roots, factor, epsilon, changed.varied, side.viewport());
    }

    @Override
    public NewtonContent turned(Viewport left) {
        return new NewtonContent(!isMap, roots, factor, epsilon, varied, left);
    }

    /** From the Newton fractal, the map of the selected root is opened. */
    @Override
    public NewtonContent linkedTo(int selectedPart) {
        return isMap || roots.find(selectedPart).isEmpty() ? this : withVaried(selectedPart);
    }

    /** On the map, the root that it is about is the selected one. */
    @Override
    public int selectable(int id) {
        return isMap ? varied : RootsContent.super.selectable(id);
    }

    @Override
    public NewtonContent takeOver(FractalContent other, boolean isContinued) {
        NewtonContent changed = (NewtonContent) RootsContent.super.takeOver(other, isContinued);
        return isSameRoot(varied, changed, isContinued) ? changed : changed.withVaried(RootList.NONE);
    }

    /** Which root the map is about only decides what is looked at, so it belongs to the view. It stays if there is no such root here. */
    @Override
    public NewtonContent withViewOf(FractalContent other) {
        NewtonContent that = (NewtonContent) other;
        return new NewtonContent(that.isMap, roots, factor, epsilon, roots.find(that.varied).isPresent() ? that.varied : varied,
                that.otherViewport);
    }

    @Override
    public String whyEmpty() {
        return !isMap ? RootsContent.super.whyEmpty() : isMapDefined() ? ""
                : "The map of a root needs at least " + NewtonMapFormula.MIN_ROOTS + " roots, so the image would be empty.";
    }

    /** Whether there are enough roots for the map. */
    boolean isMapDefined() {
        return roots.entries().size() >= NewtonMapFormula.MIN_ROOTS;
    }

    @Override
    public String summary() {
        return isMap ? "Map of root " + number(varied) + ", " + describeRoots() : describeRoots();
    }

    /** The map does not show in its colors which root it is about. */
    @Override
    public String status() {
        if (!isMap || roots.isEmpty()) {
            return "";
        }
        Root position = roots.find(varied).orElseThrow().position();
        return "Root " + number(varied) + " = " + Numbers.brief(position.re(), position.im());
    }
}
