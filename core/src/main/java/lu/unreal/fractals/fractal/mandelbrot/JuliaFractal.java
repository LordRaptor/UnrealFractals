package lu.unreal.fractals.fractal.mandelbrot;

import com.google.gson.JsonObject;
import lu.unreal.fractals.coloring.ColorModel;
import lu.unreal.fractals.engine.TileKernel;
import lu.unreal.fractals.engine.Viewport;
import lu.unreal.fractals.fractal.Fractal;
import lu.unreal.fractals.fractal.FractalDefinition;
import lu.unreal.fractals.json.FileFormatException;
import lu.unreal.fractals.json.JsonFields;

import java.util.List;

/** From where does {@code z * z + c} stay close to 0, for one c? Every point of the Mandelbrot set stands for one of these. */
public final class JuliaFractal implements Fractal<JuliaFractal.Parameter> {

    /** Far more than anything worth seeing: from a distance of 2 on, only single points are left. */
    public static final double MAX_PARAMETER = 1000;

    /** The constant that is added in every step. */
    public record Parameter(double re, double im) {

        public Parameter {
            if (!isAllowed(re, im)) {
                throw new IllegalArgumentException("Out of range: " + re + ", " + im);
            }
            // -0.0 gives the same picture, so it must also be equal
            re += 0.0;
            im += 0.0;
        }

        public static boolean isAllowed(double re, double im) {
            return Math.abs(re) <= MAX_PARAMETER && Math.abs(im) <= MAX_PARAMETER;
        }
    }

    public static final JuliaFractal INSTANCE = new JuliaFractal();

    /**
     * Most sets are wider than high, and nearly always narrower than a window of this height. Must never change, and neither
     * must the iteration limits: scene files leave out the other side if it is like this.
     */
    private static final Viewport START = new Viewport(0, 0, 3);

    private JuliaFractal() {
    }

    public static FractalDefinition<Parameter> of(Parameter c) {
        return new FractalDefinition<>(INSTANCE, c);
    }

    @Override
    public String id() {
        return "julia";
    }

    @Override
    public int kernelVersion() {
        return 1;
    }

    @Override
    public JsonObject writeParameters(Parameter c) {
        JsonObject json = new JsonObject();
        json.addProperty("cRe", c.re());
        json.addProperty("cIm", c.im());
        return json;
    }

    @Override
    public Parameter readParameters(JsonFields json) throws FileFormatException {
        return new Parameter(json.number("cRe", -MAX_PARAMETER, MAX_PARAMETER),
                json.number("cIm", -MAX_PARAMETER, MAX_PARAMETER));
    }

    @Override
    public TileKernel createKernel(Parameter c, int iterationLimit) {
        return new JuliaKernel(c.re(), c.im(), iterationLimit);
    }

    /** The same as for the Mandelbrot set, so that both can be shown side by side in the same colors. */
    @Override
    public List<ColorModel> colorModels() {
        return MandelbrotFractal.INSTANCE.colorModels();
    }

    @Override
    public Viewport startViewport() {
        return START;
    }

    @Override
    public int previewIterationLimit() {
        return MandelbrotFractal.INSTANCE.previewIterationLimit();
    }

    @Override
    public int finalIterationLimit() {
        return MandelbrotFractal.INSTANCE.finalIterationLimit();
    }
}
