package lu.unreal.fractals.fractal.newton;

import java.util.List;

/**
 * Numbers of iterations as if every root were simple and A were 1, so that the shades of a picture hardly change with A.
 *
 * <p>Near a simple root with A = 1, each step squares the distance to the root, and a few steps are enough. Otherwise, near a
 * root of multiplicity m, it only multiplies it by q = |1 - A / m|. Every sample then needs about ln(epsilon) / ln(q)
 * iterations at the end, which say nothing about the shape. How many more that are than for a simple root with A = 1 is
 * calculated here and subtracted. What is left tells how long a sample took to come near a root.
 *
 * <p>That also takes longer when A is small, because all steps are shorter. So what is left is multiplied by
 * sqrt(2 |A| / m) if that is below 1. The square root is a compromise found with pictures: without a factor they become dark
 * again for A below 0.3, and in proportion to A the shading of the boundaries would vanish.
 *
 * <p>Everything follows from the formula, and nothing from the picture.
 */
final class EvenedIterations {

    /** How near to a root the end begins, compared with the distance between roots. Fits the iterations of real pictures. */
    private static final double NEAR = 0.25;

    private final NewtonFormula formula;
    /** The index of a root that is not in the formula, because it is somewhere else in every sample, or -1. */
    private final int varied;
    /** The smallest distance that is not yet close enough to a simple root, compared with the distance between roots. */
    private final double target;

    EvenedIterations(NewtonFormula formula) {
        this(formula, NewtonMapFormula.NONE);
    }

    /** The root that is not fixed counts as a simple one. */
    EvenedIterations(NewtonMapFormula map) {
        this(map.fixed(), map.root());
    }

    private EvenedIterations(NewtonFormula formula, int varied) {
        this.formula = formula;
        this.varied = varied;
        target = formula.epsilon() / typicalDistance(formula.roots());
    }

    /** The geometric mean of the distances between roots at different places, which a single far one hardly changes. */
    private static double typicalDistance(List<Root> roots) {
        double sum = 0;
        int count = 0;
        for (int i = 0; i < roots.size(); i++) {
            for (int k = 0; k < i; k++) {
                double distance = distance(roots.get(i), roots.get(k));
                if (distance > 0) {
                    sum += Math.log(distance);
                    count++;
                }
            }
        }
        return count == 0 ? 1 : Math.exp(sum / count);
    }

    private static double distance(Root a, Root b) {
        return Math.hypot(a.re() - b.re(), a.im() - b.im());
    }

    /** How many roots are at the same place as this one; 1 if there is no such root. */
    int multiplicity(int root) {
        List<Root> roots = formula.roots();
        int index = varied >= 0 && root > varied ? root - 1 : root;
        return root == varied || index >= roots.size() ? 1
                : (int) roots.stream().filter(other -> distance(other, roots.get(index)) == 0).count();
    }

    /** For all samples that end at a root of this multiplicity. */
    Correction correction(int multiplicity) {
        // The kernel stops at |p / p'| <= epsilon, which is the distance to the root divided by its multiplicity.
        double steps = steps(1 - formula.aRe() / multiplicity, -formula.aIm() / multiplicity, multiplicity * target);
        double stepLength = Math.hypot(formula.aRe(), formula.aIm()) / multiplicity;
        return new Correction(Math.max(0, steps - steps(0, 0, target)), Math.sqrt(Math.min(1, 2 * stepLength)));
    }

    /**
     * @param extra  how many iterations more than a simple root with A = 1 this root needs at the end; infinite if it attracts
     *               nothing
     * @param factor from 0 to 1, for the other iterations
     */
    record Correction(double extra, double factor) {

        /** What to use instead of this number of iterations: from 0 to that number. */
        double apply(int iterations) {
            return Math.max(0, iterations - extra) * factor;
        }
    }

    /**
     * The iterations from {@link #NEAR} to the target if each one squares the distance or multiplies it by |q|, whichever is
     * larger. The result is not rounded, so that it changes continuously with q.
     */
    private static double steps(double qRe, double qIm, double target) {
        if (target >= NEAR) {
            return 0;
        }
        double q = Math.hypot(qRe, qIm);
        if (q >= 1) {
            return Double.POSITIVE_INFINITY;
        }
        // If the steps go too far, to the opposite side of the root, the distance shrinks faster at first when q is near -1.
        // The limit keeps the start before the target.
        double overshoot = Math.min(0, qRe);
        double start = Math.max(NEAR * Math.sqrt(1 - overshoot * overshoot), Math.sqrt(NEAR * target));
        if (q >= start) {
            return Math.log(target / start) / Math.log(q);
        }
        if (q <= target) {
            return log2(Math.log(target) / Math.log(start));
        }
        return log2(Math.log(q) / Math.log(start)) + Math.log(target / q) / Math.log(q); // squares until q, then multiplies
    }

    private static double log2(double value) {
        return Math.log(value) / Math.log(2);
    }
}
