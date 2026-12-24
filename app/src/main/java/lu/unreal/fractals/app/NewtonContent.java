package lu.unreal.fractals.app;

import lu.unreal.fractals.fractal.FractalDefinition;
import lu.unreal.fractals.fractal.newton.NewtonFormula;
import lu.unreal.fractals.fractal.newton.NewtonFractal;
import lu.unreal.fractals.fractal.newton.NewtonParameters;
import lu.unreal.fractals.fractal.newton.Root;

import java.util.List;

/**
 * The roots with their colors, and the other parameters of a Newton fractal.
 *
 * @param epsilon see {@link NewtonParameters}
 */
record NewtonContent(RootList roots, Factor factor, double epsilon) implements RootsContent {

    /** The roots of z^3 - 1. */
    static final List<Root> START_ROOTS =
            List.of(new Root(1, 0), new Root(-0.5, Math.sqrt(0.75)), new Root(-0.5, -Math.sqrt(0.75)));

    static final NewtonContent START = of(START_ROOTS);

    /** With default colors, A = 1 and the default epsilon. */
    static NewtonContent of(List<Root> roots) {
        return new NewtonContent(RootList.of(roots), Factor.ONE, NewtonParameters.DEFAULT_EPSILON);
    }

    @Override
    public NewtonContent withRoots(RootList newRoots) {
        return new NewtonContent(newRoots, factor, epsilon);
    }

    @Override
    public NewtonContent withFactor(Factor newFactor) {
        return new NewtonContent(roots, newFactor, epsilon);
    }

    @Override
    public NewtonContent withEpsilon(double newEpsilon) {
        return new NewtonContent(roots, factor, newEpsilon);
    }

    @Override
    public FractalDefinition<NewtonFormula> definition() {
        return new FractalDefinition<>(NewtonFractal.INSTANCE,
                new NewtonFormula(roots.positions(), factor.re(), factor.im(), epsilon));
    }

    @Override
    public String summary() {
        return describeRoots();
    }
}
