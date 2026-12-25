package lu.unreal.fractals.app;

import lu.unreal.fractals.fractal.newton.Root;

import java.util.Collection;
import java.util.function.Predicate;

/**
 * The distance and the angle of one root while they are typed. Remembers what the position alone does not tell: the exact number
 * that was not typed, and an angle at 0, where it makes no difference yet. All of that is forgotten as soon as the root is
 * somewhere else.
 */
final class RootPolarInput {

    private Root position;
    private PolarPoint shown;
    /** The last position that was not typed here, with its numbers. Typing these again leads back to exactly that. */
    private Root original;
    private PolarPoint ofOriginal;

    /** Call this whenever the root may have moved, for whatever reason. */
    void show(Root newPosition) {
        if (!newPosition.equals(position)) {
            position = newPosition;
            forget();
        }
    }

    /** From now on only the position counts, and not what was typed. */
    void forget() {
        original = position;
        shown = PolarPoint.of(position.re(), position.im());
        ofOriginal = shown;
    }

    PolarPoint shown() {
        return shown;
    }

    /**
     * @param others the other roots. With the same numbers as one of them, this root gets exactly its position
     * @param move   moves the root there, or returns false if it may not be there. Can already call {@link #show}
     * @return whether it was moved
     */
    boolean type(PolarPoint wanted, Collection<RootPolarInput> others, Predicate<Root> move) {
        Root positionBefore = position;
        PolarPoint shownBefore = shown;
        position = positionOf(wanted, others);
        shown = wanted;
        if (!move.test(position)) {
            position = positionBefore;
            shown = shownBefore;
            return false;
        }
        return true;
    }

    /**
     * Positions that differ only in the last digit have the same numbers. So a position that is already known by these numbers comes
     * before a calculated one.
     */
    private Root positionOf(PolarPoint wanted, Collection<RootPolarInput> others) {
        if (wanted.distance() == 0 && position.re() == 0 && position.im() == 0) {
            return position; // also if it is stored as -0.0
        }
        if (wanted.equals(ofOriginal)) {
            return original;
        }
        for (RootPolarInput other : others) {
            if (wanted.equals(other.shown)) {
                return other.position;
            }
        }
        if (wanted.equals(shown)) {
            return position;
        }
        Offset offset = wanted.toOffset();
        return new Root(offset.x(), offset.y());
    }
}
