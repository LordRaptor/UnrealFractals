package lu.unreal.fractals.app;

import lu.unreal.fractals.fractal.newton.NewtonKernel;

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
    record Shared(RootList roots, Factor factor) {
    }

    @Override
    default Shared shared() {
        return new Shared(roots(), factor());
    }

    @Override
    default RootsContent takeOver(FractalContent other, boolean isContinued) {
        return other.shared() instanceof Shared(RootList roots, Factor factor) ? withRoots(roots).withFactor(factor) : this;
    }

    /**
     * Whether this id means the same root in what was taken over, and not another one that happens to have it.
     *
     * @param isContinued see {@link #takeOver}
     */
    default boolean isSameRoot(int id, RootsContent takenOver, boolean isContinued) {
        return isContinued || roots().find(id).map(RootEntry::position).equals(takenOver.roots().find(id).map(RootEntry::position));
    }

    /** The place of a root in the list, beginning with 1; 0 if there is no such root. */
    default int number(int id) {
        return roots().entries().stream().map(RootEntry::id).toList().indexOf(id) + 1;
    }

    /** The colors of the picture stand for the same, but not everybody can tell them apart. */
    @Override
    default String describe(CalculatedSample sample) {
        byte root = sample.values().bytes(NewtonKernel.ROOT)[sample.index()];
        if (root < 0) {
            return root == NewtonKernel.NOT_CONVERGED ? "never settles" : "not defined";
        }
        return roots().find(sample.source().parts().get(root).id())
                .map(entry -> "ends " + whereItEnds() + " root " + number(entry.id()) + "  " + ColorCodes.hex(entry.rgb())).orElse("");
    }

    /** Before the name of a root. */
    default String whereItEnds() {
        return "at";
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
