package lu.unreal.fractals.fractal.newton;

import java.util.List;

/**
 * A point where the derivative of the step {@code z - A * p(z) / p'(z) + c} is 0, whatever c is. If a cycle attracts anything, it
 * also attracts one of these, so a map that starts here finds it.
 *
 * <p>With A = 1, every simple root is such a point. For another A, this is where that point moves to while A goes straight from
 * 1 to its value.
 *
 * @param isFound false if there is no way to follow it; the position is that of the root then
 */
public record CriticalPoint(double re, double im, boolean isFound) {

    /** A step of the way is accepted if correcting the estimate is this much shorter than the step itself. */
    private static final double GOOD_ESTIMATE = 0.05;
    private static final double PRECISION = 1e-13;
    /** What is left of 1 - 1 because of rounding. */
    private static final double ROUNDING = 1e-15;
    /** The smallest part of the way in one step. Two critical points are too close to be told apart there. */
    private static final double SMALLEST_STEP = 1e-12;
    private static final int MAX_CORRECTIONS = 5;
    private static final int MAX_STEPS = 5000;

    /** Part of the format of stored renders: if this ever finds other points, the kernel version has to be raised. */
    static CriticalPoint ofRoot(NewtonFormula formula, int index) {
        Root root = formula.roots().get(index);
        boolean isSimple = formula.roots().stream().filter(other -> other.re() == root.re() && other.im() == root.im()).count() == 1;
        if (isSimple && formula.aRe() == 1 && formula.aIm() == 0) {
            return new CriticalPoint(root.re(), root.im(), true);
        }
        boolean passesZero = formula.aIm() == 0 && formula.aRe() <= 0; // where two of these points always meet
        if (isSimple && !passesZero) {
            Path path = new Path(formula.roots(), index);
            if (path.follow(formula.aRe() - 1, formula.aIm())) {
                double re = root.re() + path.uRe;
                double im = root.im() + path.uIm;
                if (NewtonFormula.isAllowed(re, im)) {
                    return new CriticalPoint(re, im, true);
                }
            }
        }
        return new CriticalPoint(root.re(), root.im(), false);
    }

    /**
     * With S1 and S2 as the sums of 1 / (z - r) and 1 / (z - r)^2 over all roots, the derivative is 0 where S1^2 = A * S2. Seen
     * from the root itself, with u as the distance to it and T1 and T2 as the sums over the others, that is
     * {@code g = (1 + u * T1)^2 - A * (1 + u^2 * T2) = 0}, which has no pole there.
     */
    static final class Path {

        /** From each of the other roots to this one. */
        private final double[] fromRe;
        private final double[] fromIm;
        double uRe;
        double uIm;

        // Results of evaluate
        /** What u has to change by so that g becomes 0. */
        private double correctionRe;
        private double correctionIm;
        /** Whether g is 0, as far as that can be said. */
        private boolean isZero;
        /** How much u changes with A. */
        private double slopeRe;
        private double slopeIm;
        private int evaluations;

        Path(List<Root> roots, int index) {
            Root root = roots.get(index);
            fromRe = new double[roots.size() - 1];
            fromIm = new double[roots.size() - 1];
            for (int k = 0, i = 0; k < roots.size(); k++) {
                if (k != index) {
                    fromRe[i] = root.re() - roots.get(k).re();
                    fromIm[i++] = root.im() - roots.get(k).im();
                }
            }
        }

        /** @return whether the end was reached, with u for it */
        boolean follow(double wayRe, double wayIm) {
            double done = 0;
            double step = 1;
            for (int i = 0; i < MAX_STEPS && done < 1; i++) {
                double next = Math.min(1, done + step);
                double beforeRe = uRe;
                double beforeIm = uIm;
                if (moveTo(next, next - done, wayRe, wayIm)) {
                    done = next;
                    step *= 2;
                } else {
                    uRe = beforeRe;
                    uIm = beforeIm;
                    step = (next - done) / 4;
                    if (!(step >= SMALLEST_STEP)) {
                        return false;
                    }
                }
            }
            return done == 1;
        }

        /** How often all roots were added up until now, which is what takes the time. */
        int evaluations() {
            return evaluations;
        }

        /** Estimates u from its slope, and corrects it. */
        private boolean moveTo(double part, double step, double wayRe, double wayIm) {
            evaluate(1 + (part - step) * wayRe, (part - step) * wayIm);
            double moveRe = step * (slopeRe * wayRe - slopeIm * wayIm);
            double moveIm = step * (slopeRe * wayIm + slopeIm * wayRe);
            double tolerance = GOOD_ESTIMATE * abs(moveRe, moveIm);
            uRe += moveRe;
            uIm += moveIm;
            for (int i = 0; i < MAX_CORRECTIONS; i++) {
                evaluate(1 + part * wayRe, part * wayIm);
                double size = abs(correctionRe, correctionIm);
                if (size <= PRECISION * abs(uRe, uIm) || isZero) {
                    return true;
                }
                if (!(size <= tolerance)) { // also for NaN
                    return false;
                }
                uRe += correctionRe;
                uIm += correctionIm;
                tolerance = size / 2;
            }
            return false;
        }

        private void evaluate(double aRe, double aIm) {
            evaluations++;
            double t1Re = 0;
            double t1Im = 0;
            double t2Re = 0;
            double t2Im = 0;
            double t3Re = 0;
            double t3Im = 0;
            for (int k = 0; k < fromRe.length; k++) {
                double dRe = fromRe[k] + uRe;
                double dIm = fromIm[k] + uIm;
                double square = dRe * dRe + dIm * dIm;
                double wRe = dRe / square;
                double wIm = -dIm / square;
                double w2Re = wRe * wRe - wIm * wIm;
                double w2Im = 2 * wRe * wIm;
                t1Re += wRe;
                t1Im += wIm;
                t2Re += w2Re;
                t2Im += w2Im;
                t3Re += w2Re * wRe - w2Im * wIm;
                t3Im += w2Re * wIm + w2Im * wRe;
            }
            // 1 + u * T1
            double bRe = 1 + uRe * t1Re - uIm * t1Im;
            double bIm = uRe * t1Im + uIm * t1Re;
            // u * T2
            double ut2Re = uRe * t2Re - uIm * t2Im;
            double ut2Im = uRe * t2Im + uIm * t2Re;
            // 1 + u^2 * T2
            double eRe = 1 + uRe * ut2Re - uIm * ut2Im;
            double eIm = uRe * ut2Im + uIm * ut2Re;
            double gRe = bRe * bRe - bIm * bIm - (aRe * eRe - aIm * eIm);
            double gIm = 2 * bRe * bIm - (aRe * eIm + aIm * eRe);
            // The derivative of g: 2 * (1 + u * T1) * (T1 - u * T2) - 2 * A * u * (T2 - u * T3)
            double fRe = t1Re - ut2Re;
            double fIm = t1Im - ut2Im;
            double hRe = t2Re - (uRe * t3Re - uIm * t3Im);
            double hIm = t2Im - (uRe * t3Im + uIm * t3Re);
            double uhRe = uRe * hRe - uIm * hIm;
            double uhIm = uRe * hIm + uIm * hRe;
            double dgRe = 2 * (bRe * fRe - bIm * fIm - (aRe * uhRe - aIm * uhIm));
            double dgIm = 2 * (bRe * fIm + bIm * fRe - (aRe * uhIm + aIm * uhRe));
            isZero = abs(gRe, gIm) <= ROUNDING * (1 + abs(aRe, aIm) * abs(eRe, eIm));
            double square = dgRe * dgRe + dgIm * dgIm;
            correctionRe = -(gRe * dgRe + gIm * dgIm) / square;
            correctionIm = -(gIm * dgRe - gRe * dgIm) / square;
            slopeRe = (eRe * dgRe + eIm * dgIm) / square;
            slopeIm = (eIm * dgRe - eRe * dgIm) / square;
        }

        /** Unlike {@code Math.hypot}, this gives the same on every computer. */
        private static double abs(double re, double im) {
            return Math.sqrt(re * re + im * im);
        }
    }
}
