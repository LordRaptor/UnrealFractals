package lu.unreal.newtonfractals.app;

import lu.unreal.newtonfractals.fractal.FractalDefinition;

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
}
