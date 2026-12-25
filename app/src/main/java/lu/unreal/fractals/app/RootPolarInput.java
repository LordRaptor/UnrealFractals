package lu.unreal.fractals.app;

import lu.unreal.fractals.fractal.newton.Root;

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
            original = newPosition;
            shown = PolarPoint.of(newPosition.re(), newPosition.im());
            ofOriginal = shown;
        }
    }

    PolarPoint shown() {
        return shown;
    }

    /**
     * @param move moves the root there, or returns false if it may not be there. Can already call {@link #show}
     * @return whether it was moved
     */
    boolean type(PolarPoint wanted, Predicate<Root> move) {
        Root positionBefore = position;
        PolarPoint shownBefore = shown;
        Offset offset = wanted.toOffset();
        position = wanted.equals(ofOriginal) ? original : new Root(offset.x(), offset.y());
        shown = wanted;
        if (!move.test(position)) {
            position = positionBefore;
            shown = shownBefore;
            return false;
        }
        return true;
    }
}
