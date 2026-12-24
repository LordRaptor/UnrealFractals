package lu.unreal.fractals.fractal.newton;

/** Where z begins on the map of a Nova fractal, for every c. */
public sealed interface NovaStart {

    /**
     * At the critical point that belongs to a root, see {@link CriticalPoint}.
     *
     * @param index of the root; 0 is also allowed if there are no roots
     */
    record AtRoot(int index) implements NovaStart {

        public AtRoot {
            if (index < 0 || index >= NewtonParameters.MAX_ROOTS) {
                throw new IllegalArgumentException("Not a root: " + index);
            }
        }
    }

    /** At a chosen place. */
    record At(double re, double im) implements NovaStart {

        public At {
            if (!NewtonFormula.isAllowed(re, im)) {
                throw new IllegalArgumentException("Out of range: " + re + ", " + im);
            }
            // -0.0 gives the same picture, so it must also be equal
            re += 0.0;
            im += 0.0;
        }
    }
}
