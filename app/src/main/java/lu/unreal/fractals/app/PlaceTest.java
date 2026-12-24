package lu.unreal.fractals.app;

/** Answers a question about a place on the canvas. */
@FunctionalInterface
interface PlaceTest {

    PlaceTest NEVER = (x, y) -> false;

    boolean isTrueAt(double x, double y);
}
