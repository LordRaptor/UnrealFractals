package lu.unreal.newtonfractals.fractal.newton;

import java.util.List;

/**
 * The parameters of a Newton fractal without the iteration limit, which depends on the quality.
 *
 * @param roots   at most {@link NewtonParameters#MAX_ROOTS}
 * @param aRe     real part of the factor A
 * @param aIm     imaginary part of A
 * @param epsilon see {@link NewtonParameters}
 */
public record NewtonFormula(List<Root> roots, double aRe, double aIm, double epsilon) {

    /** Largest real and imaginary part of a root and of A, either positive or negative. The same as for a viewport. */
    public static final double MAX_COORDINATE = 1e9;

    public NewtonFormula {
        roots = List.copyOf(roots);
        for (Root root : roots) {
            if (!isAllowed(root.re(), root.im())) {
                throw new IllegalArgumentException("Root is too large: " + root);
            }
        }
        if (!isAllowed(aRe, aIm)) {
            throw new IllegalArgumentException("A is too large: " + aRe + ", " + aIm);
        }
        new NewtonParameters(roots, aRe, aIm, 1, epsilon); // checks the rest
    }

    /** Whether a root or A may have this value. */
    public static boolean isAllowed(double re, double im) {
        return Math.abs(re) <= MAX_COORDINATE && Math.abs(im) <= MAX_COORDINATE;
    }

    public NewtonParameters withIterationLimit(int iterationLimit) {
        return new NewtonParameters(roots, aRe, aIm, iterationLimit, epsilon);
    }
}
