package lu.unreal.fractals.app;

import java.util.List;

/**
 * The content of a fractal that is made with roots and the factor A. What edits these works with this, so that every such fractal
 * can use it.
 */
interface RootsContent extends FractalContent {

    RootList roots();

    Factor factor();

    /** See {@link lu.unreal.fractals.fractal.newton.NewtonParameters}. */
    double epsilon();

    RootsContent withRoots(RootList newRoots);

    RootsContent withFactor(Factor newFactor);

    RootsContent withEpsilon(double newEpsilon);

    /** The roots with their colors, and A. */
    @Override
    default FractalContent takeOver(FractalContent other) {
        return other instanceof RootsContent content ? withRoots(content.roots()).withFactor(content.factor()) : this;
    }

    @Override
    default List<RootEntry> parts() {
        return roots().entries();
    }

    @Override
    default String whyEmpty() {
        return roots().isEmpty() ? "There are no roots, so the image would be empty." : "";
    }

    /** The roots and A in a few words. */
    default String describeRoots() {
        int count = roots().entries().size();
        return (count == 1 ? "1 root" : count + " roots") + ", A = " + (factor().im() == 0 ? Numbers.exact(factor().re())
                : Numbers.exact(factor().re(), factor().im()));
    }
}
