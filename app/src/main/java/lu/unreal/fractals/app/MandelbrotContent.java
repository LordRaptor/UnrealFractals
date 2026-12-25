package lu.unreal.fractals.app;

import lu.unreal.fractals.engine.Viewport;
import lu.unreal.fractals.fractal.FractalDefinition;
import lu.unreal.fractals.fractal.escape.EscapeTime;
import lu.unreal.fractals.fractal.mandelbrot.JuliaFractal;
import lu.unreal.fractals.fractal.mandelbrot.JuliaFractal.Parameter;
import lu.unreal.fractals.fractal.mandelbrot.MandelbrotFractal;

/**
 * The Mandelbrot set with a marked point c, and the Julia set of that point.
 *
 * @param isMap        whether the Mandelbrot set is shown, and not the Julia set
 * @param otherViewport where the side that is not shown was left
 */
record MandelbrotContent(boolean isMap, Parameter c, Viewport otherViewport) implements FractalContent {

    /** Files that were saved before there was a marked point look as if it was here, so this must stay. */
    private static final Parameter USUAL_C = new Parameter(-0.8, 0.156);

    static final MandelbrotContent START =
            new MandelbrotContent(true, USUAL_C, JuliaFractal.INSTANCE.startViewport());

    /** What a file contains that only has this one side. */
    static MandelbrotContent of(FractalDefinition<?> definition) {
        return definition.parameters() instanceof Parameter c
                ? new MandelbrotContent(false, c, MandelbrotFractal.INSTANCE.startViewport()) : START;
    }

    MandelbrotContent withC(Parameter newC) {
        return new MandelbrotContent(isMap, newC, otherViewport);
    }

    @Override
    public FractalDefinition<?> definition() {
        return isMap ? MandelbrotFractal.DEFINITION : JuliaFractal.of(c);
    }

    @Override
    public OtherSide otherSide() {
        return new OtherSide(isMap ? JuliaFractal.of(c) : MandelbrotFractal.DEFINITION, otherViewport);
    }

    @Override
    public OtherSide usualOtherSide() {
        return of(definition()).otherSide();
    }

    @Override
    public MandelbrotContent withOtherSide(OtherSide side) {
        return new MandelbrotContent(isMap, side.definition().parameters() instanceof Parameter ofSide ? ofSide : c,
                side.viewport());
    }

    @Override
    public MandelbrotContent turned(Viewport left) {
        return new MandelbrotContent(!isMap, c, left);
    }

    @Override
    public MandelbrotContent withViewOf(FractalContent other) {
        MandelbrotContent that = (MandelbrotContent) other;
        return new MandelbrotContent(that.isMap, c, that.otherViewport);
    }

    @Override
    public String summary() {
        return isMap ? "Mandelbrot set" : "Julia set of c = " + Numbers.exact(c.re(), c.im());
    }

    @Override
    public String status() {
        return "c = " + Numbers.brief(c.re(), c.im());
    }

    @Override
    public String describe(CalculatedSample sample) {
        int iterations = Short.toUnsignedInt(sample.values().shorts(EscapeTime.ITERATIONS)[sample.index()]);
        return iterations == EscapeTime.NEVER ? "inside" : iterations == 1 ? "1 iteration" : iterations + " iterations";
    }
}
