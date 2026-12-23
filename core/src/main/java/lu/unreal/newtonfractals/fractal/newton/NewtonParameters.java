package lu.unreal.newtonfractals.fractal.newton;

import java.util.List;

/**
 * Everything that determines the calculated values of a Newton fractal, apart from the sample positions.
 *
 * @param roots          roots of the polynomial; repeating one raises its multiplicity
 * @param aRe            real part of the factor A in {@code z - A * p(z) / p'(z)}
 * @param aIm            imaginary part of A
 * @param iterationLimit largest number of steps to apply
 * @param epsilon        a sample has converged when {@code |p / p'|} is at most this
 */
public record NewtonParameters(List<Root> roots, double aRe, double aIm, int iterationLimit, double epsilon) {

    public static final int MAX_ROOTS = 64;
    public static final int MAX_ITERATION_LIMIT = 65_535;
    public static final double MIN_EPSILON = 1e-15;
    public static final double MAX_EPSILON = 1;
    public static final double DEFAULT_EPSILON = 1e-6;

    public NewtonParameters {
        roots = List.copyOf(roots);
        if (roots.size() > MAX_ROOTS) {
            throw new IllegalArgumentException("At most " + MAX_ROOTS + " roots allowed: " + roots.size());
        }
        if (!Double.isFinite(aRe) || !Double.isFinite(aIm)) {
            throw new IllegalArgumentException("A must be finite: " + aRe + ", " + aIm);
        }
        if (iterationLimit < 1 || iterationLimit > MAX_ITERATION_LIMIT) {
            throw new IllegalArgumentException(
                    "Iteration limit must be from 1 to " + MAX_ITERATION_LIMIT + ": " + iterationLimit);
        }
        if (!(epsilon >= MIN_EPSILON && epsilon <= MAX_EPSILON)) {
            throw new IllegalArgumentException(
                    "Epsilon must be from " + MIN_EPSILON + " to " + MAX_EPSILON + ": " + epsilon);
        }
    }
}
