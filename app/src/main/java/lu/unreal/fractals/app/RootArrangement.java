package lu.unreal.fractals.app;

import lu.unreal.fractals.fractal.newton.NewtonParameters;
import lu.unreal.fractals.fractal.newton.Root;

import java.util.ArrayList;
import java.util.List;

/**
 * Which roots go into a pattern.
 *
 * @param isNew    whether roots are added and the others stay, or all existing ones are moved
 * @param newCount how many are added in that case, at least 1
 */
record RootArrangement(RootPattern pattern, boolean isNew, int newCount) {

    static final RootArrangement START = new RootArrangement(RootPattern.of(RootPattern.Kind.CIRCLE), false, 6);

    RootArrangement withPattern(RootPattern newPattern) {
        return new RootArrangement(newPattern, isNew, newCount);
    }

    RootArrangement withNewCount(int count) {
        return new RootArrangement(pattern, isNew, count);
    }

    /** @param roots the existing ones, which decide how many can be added */
    RootArrangement withNew(boolean addNew, RootList roots) {
        return new RootArrangement(pattern, addNew, newCount).fitting(roots);
    }

    /** The same as far as it is possible: without roots, there is nothing to move, and the number of new ones is limited. */
    RootArrangement fitting(RootList roots) {
        int free = NewtonParameters.MAX_ROOTS - roots.entries().size();
        return new RootArrangement(pattern, roots.isEmpty() || isNew && free > 0, free > 0 ? Math.min(newCount, free) : newCount);
    }

    /** Whether there are not too many roots afterwards. */
    boolean fits(RootList roots) {
        return !isNew || roots.entries().size() + newCount <= NewtonParameters.MAX_ROOTS;
    }

    /** The places of the roots that are added or moved. */
    List<Root> places(RootList roots) {
        return pattern.places(isNew ? newCount : roots.entries().size());
    }

    /** Only if it {@linkplain #fits fits}. Moved roots keep their order, ids and colors. */
    RootList applyTo(RootList roots) {
        List<Root> places = places(roots);
        if (isNew) {
            RootList longer = roots;
            for (Root place : places) {
                longer = longer.add(place);
            }
            return longer;
        }
        List<RootEntry> moved = new ArrayList<>();
        for (RootEntry entry : roots.entries()) {
            moved.add(entry.withPosition(places.get(moved.size())));
        }
        return new RootList(moved, roots.lastId());
    }
}
