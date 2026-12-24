package lu.unreal.newtonfractals.app;

import lu.unreal.newtonfractals.fractal.FractalDefinition;
import lu.unreal.newtonfractals.fractal.newton.NewtonFormula;
import lu.unreal.newtonfractals.fractal.newton.NewtonFractal;
import lu.unreal.newtonfractals.fractal.newton.NewtonParameters;
import lu.unreal.newtonfractals.fractal.newton.Root;

import java.util.List;

/**
 * The roots with their colors, and the other parameters of a Newton fractal.
 *
 * @param epsilon see {@link NewtonParameters}
 */
record NewtonContent(RootList roots, Factor factor, double epsilon) implements FractalContent {

    /** The roots of z^3 - 1. */
    static final List<Root> START_ROOTS =
            List.of(new Root(1, 0), new Root(-0.5, Math.sqrt(0.75)), new Root(-0.5, -Math.sqrt(0.75)));

    static final NewtonContent START = of(START_ROOTS);

    /** With default colors, A = 1 and the default epsilon. */
    static NewtonContent of(List<Root> roots) {
        return new NewtonContent(RootList.of(roots), Factor.ONE, NewtonParameters.DEFAULT_EPSILON);
    }

    NewtonContent withRoots(RootList newRoots) {
        return new NewtonContent(newRoots, factor, epsilon);
    }

    NewtonContent withFactor(Factor newFactor) {
        return new NewtonContent(roots, newFactor, epsilon);
    }

    NewtonContent withEpsilon(double newEpsilon) {
        return new NewtonContent(roots, factor, newEpsilon);
    }

    @Override
    public FractalDefinition<NewtonFormula> definition() {
        return new FractalDefinition<>(NewtonFractal.INSTANCE,
                new NewtonFormula(roots.positions(), factor.re(), factor.im(), epsilon));
    }

    @Override
    public List<RootEntry> parts() {
        return roots.entries();
    }

    @Override
    public String whyEmpty() {
        return roots.isEmpty() ? "There are no roots, so the image would be empty." : "";
    }

    @Override
    public String summary() {
        int count = roots.entries().size();
        return (count == 1 ? "1 root" : count + " roots") + ", A = " + Numbers.exact(factor.re())
                + (factor.im() == 0 ? "" : (factor.im() < 0 ? " - " : " + ") + Numbers.exact(Math.abs(factor.im())) + "i");
    }
}
