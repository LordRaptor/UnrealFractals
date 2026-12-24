package lu.unreal.fractals.fractal.newton;

import java.util.Objects;

/**
 * The parameters of a Nova fractal: those of a Newton fractal, and the constant c that is added in every step.
 */
public record NovaFormula(NewtonFormula newton, double cRe, double cIm) {

    public NovaFormula {
        Objects.requireNonNull(newton);
        if (!NewtonFormula.isAllowed(cRe, cIm)) {
            throw new IllegalArgumentException("c is too large: " + cRe + ", " + cIm);
        }
        // -0.0 gives the same picture, so it must also be equal
        cRe += 0.0;
        cIm += 0.0;
    }
}
