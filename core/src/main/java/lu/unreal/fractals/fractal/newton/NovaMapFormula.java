package lu.unreal.fractals.fractal.newton;

import java.util.Objects;

/** The parameters of the map of c, of which every point stands for a {@link NovaFormula}. */
public record NovaMapFormula(NewtonFormula newton, NovaStart start) {

    public NovaMapFormula {
        Objects.requireNonNull(start);
        if (start instanceof NovaStart.AtRoot(int index) && index >= Math.max(1, newton.roots().size())) {
            throw new IllegalArgumentException("There is no root " + index);
        }
    }

    /** Where z begins. Calculates it, so ask only once. */
    public CriticalPoint startPoint() {
        return switch (start) {
            case NovaStart.At(double re, double im) -> new CriticalPoint(re, im, true);
            case NovaStart.AtRoot(int index) -> newton.roots().isEmpty() ? new CriticalPoint(0, 0, true)
                    : CriticalPoint.ofRoot(newton, index);
        };
    }
}
