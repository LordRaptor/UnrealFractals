package lu.unreal.fractals.app;

import lu.unreal.fractals.engine.Viewport;
import lu.unreal.fractals.fractal.FractalDefinition;

import java.util.List;

/**
 * What the user designs of one fractal, such as its roots. Everything shared by all fractals keeps this without looking into
 * it: only the {@link FractalModule} it belongs to and its controls know the type.
 *
 * <p>Immutable, with an {@code equals} that tells whether there is something to undo or to save.
 */
interface FractalContent {

    /** What to calculate. If this is equal for two contents with the same parts, a kernel made for one is used for both. */
    FractalDefinition<?> definition();

    /** The parts with a color of their own, in the order that calculated values refer to. */
    default List<? extends ColoredPart> parts() {
        return List.of();
    }

    /** Why every picture is empty, as a sentence for the user; an empty text if there is something to see. */
    default String whyEmpty() {
        return "";
    }

    /** The parameters in one line, to recognize a stored render. */
    String summary();

    /** What the status bar says about it, or an empty text. */
    default String status() {
        return "";
    }

    /**
     * What a fractal with two sides shows on the other one. Such a pair is a map and the picture for a point of it: the
     * content holds both, and which of them is shown.
     *
     * @param viewport where it was left
     */
    record OtherSide(FractalDefinition<?> definition, Viewport viewport) {
    }

    /** The side that is not shown, or null if there is only one. */
    default OtherSide otherSide() {
        return null;
    }

    /** What {@link #otherSide} is if a file says nothing about it. Must stay as it is, because those files look like that. */
    default OtherSide usualOtherSide() {
        return otherSide();
    }

    /** @param side of the same fractal as {@link #otherSide} */
    default FractalContent withOtherSide(OtherSide side) {
        throw new UnsupportedOperationException("There is only one side");
    }

    /**
     * The same, but with the other side being shown. The parts keep their identities.
     *
     * @param left the viewport of the side that is shown now
     */
    default FractalContent turned(Viewport left) {
        throw new UnsupportedOperationException("There is only one side");
    }

    /** What became of a point of the picture, for the status bar. Empty if that says nothing about this content any more. */
    default String describe(CalculatedSample sample) {
        return "";
    }

    /**
     * This content, if the selected part decides what the other side is about. Called before that side is shown or changed.
     *
     * @param selectedPart an id, or {@link ColoredPart#NONE}
     */
    default FractalContent linkedTo(int selectedPart) {
        return this;
    }

    /**
     * Which part becomes selected if this one should be. Not every content leaves that to the user.
     *
     * @param id can also be that of a part that does not exist any more
     */
    default int selectable(int id) {
        return parts().stream().anyMatch(part -> part.id() == id) ? id : ColoredPart.NONE;
    }

    /**
     * What can go along to another fractal, so that a design can be continued there. Null if there is nothing. Its {@code equals}
     * tells whether it was changed since.
     */
    default Object shared() {
        return null;
    }

    /**
     * This content, with what the other one shares. Only called if both share something.
     *
     * @param other       of another module
     * @param isContinued whether both had the same before, so that parts with the same id still are the same part
     */
    default FractalContent takeOver(FractalContent other, boolean isContinued) {
        return this;
    }

    /**
     * The same parameters, seen as in the other content: with its side and its viewport.
     *
     * @param other of the same module
     */
    default FractalContent withViewOf(FractalContent other) {
        return this;
    }

    /** Whether the parameters are the same, and at most the viewports or the side being shown are not. */
    default boolean differsOnlyInView(FractalContent other) {
        return getClass().equals(other.getClass()) && equals(other.withViewOf(this));
    }
}
