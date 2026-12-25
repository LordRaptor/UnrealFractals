package lu.unreal.fractals.app;

import lu.unreal.fractals.engine.Viewport;

/**
 * The point that links the two sides of a fractal: it can be moved on the map, and the other side is the picture that belongs
 * to it. Whatever reacts to the mouse uses this, so that it works for any such pair.
 */
interface MarkedPoint {

    ExplorerModel explorer();

    FractalModule module();

    /** Whether the map is the side being shown, and not the picture. */
    boolean isMapShown();

    /** Whether the point has a handle in the large picture. If that is not the map, it can be dragged there, but nothing is opened. */
    default boolean isHandleShown() {
        return isMapShown();
    }

    double re();

    double im();

    /** @return whether the point may be there; {@link ExplorerModel#limitProperty} says why not */
    boolean moveTo(double re, double im);

    /** Shows the picture for this point instead of the map. Together with moving there, this is one step for undo. */
    boolean open(double re, double im);

    /** The side that is not shown. */
    default FractalContent.OtherSide otherSide() {
        return explorer().stateOf(module()).design().content().otherSide();
    }

    /** What a small picture shows of the side that is not the map. */
    default Viewport pictureViewport() {
        return otherSide().definition().fractal().startViewport();
    }

    /** Does nothing while another fractal is shown. */
    default void showOtherSide() {
        explorer().showOtherSide(explorer().stateOf(module()).design().content());
    }
}
