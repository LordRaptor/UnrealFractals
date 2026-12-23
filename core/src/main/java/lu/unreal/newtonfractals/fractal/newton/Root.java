package lu.unreal.newtonfractals.fractal.newton;

/** A root of the polynomial. */
public record Root(double re, double im) {

    public Root {
        if (!Double.isFinite(re) || !Double.isFinite(im)) {
            throw new IllegalArgumentException("Root must be finite: " + re + ", " + im);
        }
    }
}
