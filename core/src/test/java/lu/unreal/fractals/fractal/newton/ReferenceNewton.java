package lu.unreal.fractals.fractal.newton;

import java.math.BigDecimal;
import java.math.MathContext;

/**
 * Slow, simple Newton iteration with 50 digits, to check the kernels against. Uses {@code p / p' = 1 / sum(1 / (z - r))}
 * and shares no code with them.
 */
final class ReferenceNewton {

    private static final MathContext DIGITS = new MathContext(50);
    private static final double NUDGE = 1e-9;

    /** @param root index of the root reached, -1 if not converged, -2 if undefined */
    record Outcome(int root, int iterations, double re, double im) {
    }

    private record Big(BigDecimal re, BigDecimal im) {

        static Big of(double re, double im) {
            return new Big(new BigDecimal(re), new BigDecimal(im));
        }

        Big plus(Big o) {
            return new Big(re.add(o.re, DIGITS), im.add(o.im, DIGITS));
        }

        Big minus(Big o) {
            return new Big(re.subtract(o.re, DIGITS), im.subtract(o.im, DIGITS));
        }

        Big times(Big o) {
            return new Big(re.multiply(o.re, DIGITS).subtract(im.multiply(o.im, DIGITS), DIGITS),
                    re.multiply(o.im, DIGITS).add(im.multiply(o.re, DIGITS), DIGITS));
        }

        Big reciprocal() {
            BigDecimal square = absSquared();
            return new Big(re.divide(square, DIGITS), im.negate().divide(square, DIGITS));
        }

        BigDecimal absSquared() {
            return re.multiply(re, DIGITS).add(im.multiply(im, DIGITS), DIGITS);
        }

        boolean isZero() {
            return re.signum() == 0 && im.signum() == 0;
        }
    }

    private ReferenceNewton() {
    }

    static Outcome iterate(NewtonParameters p, double re, double im) {
        return iterate(p, null, re, im);
    }

    /** The same with c added in every step. Then it stops when a step is at most epsilon * |A|, and never if A is 0. */
    static Outcome iterateNova(NewtonParameters p, double cRe, double cIm, double re, double im) {
        return iterate(p, Big.of(cRe, cIm), re, im);
    }

    /** @param c null for Newton's method */
    private static Outcome iterate(NewtonParameters p, Big c, double re, double im) {
        Big[] roots = p.roots().stream().map(r -> Big.of(r.re(), r.im())).toArray(Big[]::new);
        Big a = Big.of(p.aRe(), p.aIm());
        BigDecimal epsilonSquared = new BigDecimal(p.epsilon()).pow(2, DIGITS);
        Big z = Big.of(re, im);
        for (int n = 0; ; n++) {
            Big sum = Big.of(0, 0);
            boolean onRoot = false;
            for (Big root : roots) {
                Big difference = z.minus(root);
                if (difference.isZero()) {
                    onRoot = true;
                    break;
                }
                sum = sum.plus(difference.reciprocal());
            }
            if (onRoot && c == null) {
                return outcome(nearest(roots, z), n, z);
            }
            if (!onRoot && sum.isZero()) {
                return outcome(-2, n, z);
            }
            Big quotient = onRoot ? Big.of(0, 0) : sum.reciprocal();
            Big step = c == null ? quotient : a.times(quotient).minus(c);
            BigDecimal enough = c == null ? epsilonSquared : epsilonSquared.multiply(a.absSquared(), DIGITS);
            if (step.absSquared().compareTo(enough) <= 0 && (c == null || !a.isZero())) {
                return outcome(nearest(roots, z), n, z);
            }
            if (n == p.iterationLimit()) {
                return outcome(-1, n, z);
            }
            z = z.minus(c == null ? a.times(step) : step);
        }
    }

    /**
     * Whether nearby start points have the same outcome. Elsewhere rounding decides the result, so kernels may differ.
     */
    static boolean isStable(NewtonParameters p, double re, double im) {
        Outcome center = iterate(p, re, im);
        return same(center, iterate(p, re + NUDGE, im)) && same(center, iterate(p, re - NUDGE, im))
                && same(center, iterate(p, re, im + NUDGE)) && same(center, iterate(p, re, im - NUDGE));
    }

    private static boolean same(Outcome a, Outcome b) {
        return a.root() == b.root() && a.iterations() == b.iterations();
    }

    private static Outcome outcome(int root, int iterations, Big z) {
        return new Outcome(root, iterations, z.re().doubleValue(), z.im().doubleValue());
    }

    private static int nearest(Big[] roots, Big z) {
        int best = 0;
        for (int k = 1; k < roots.length; k++) {
            if (z.minus(roots[k]).absSquared().compareTo(z.minus(roots[best]).absSquared()) < 0) {
                best = k;
            }
        }
        return best;
    }
}
