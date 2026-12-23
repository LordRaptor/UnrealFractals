package lu.unreal.newtonfractals.math;

import java.util.Arrays;

/** A polynomial given by its coefficients. Only for display and tests: the kernels work directly from the roots. */
public class ComplexPolynomial implements Polynomial {

    /** Size of a rounding error relative to the numbers involved. */
    private static final double ROUNDING = Math.ulp(1.0);

    private final Complex[] coefficients;

    /**
     * Expands the product of all {@code z - root}. Parts of a coefficient that cannot be told from a rounding error are
     * exactly 0, so that the roots of z^3 - 1 give just that.
     */
    public static ComplexPolynomial createFromRoots(Complex... roots) {
        if (roots.length < 1) {
            throw new IllegalArgumentException("At least 1 root required");
        }
        int degree = roots.length;
        // Dividing all roots by a power of two is exact, and keeps the numbers in range.
        int exponent = Math.getExponent(Arrays.stream(roots).mapToDouble(Complex::abs).max().orElseThrow());
        if (exponent < Double.MIN_EXPONENT) {
            exponent = 0; // all roots are practically 0
        }
        double[] rootsRe = new double[degree];
        double[] rootsIm = new double[degree];
        for (int k = 0; k < degree; k++) {
            rootsRe[k] = Math.scalb(roots[k].getReal(), -exponent);
            rootsIm[k] = Math.scalb(roots[k].getImaginary(), -exponent);
        }
        spreadOut(rootsRe, rootsIm);

        double[] re = new double[degree + 1];
        double[] im = new double[degree + 1];
        double[] sizes = new double[degree + 1]; // the same product for the absolute values, without any cancellation
        re[0] = 1;
        sizes[0] = 1;
        double largest = 1; // of all coefficients on the way
        for (int k = 0; k < degree; k++) {
            double rootRe = rootsRe[k];
            double rootIm = rootsIm[k];
            double size = Math.hypot(rootRe, rootIm);
            for (int i = k + 1; i >= 0; i--) {
                double lowerRe = i > 0 ? re[i - 1] : 0;
                double lowerIm = i > 0 ? im[i - 1] : 0;
                double newRe = lowerRe - (rootRe * re[i] - rootIm * im[i]);
                double newIm = lowerIm - (rootRe * im[i] + rootIm * re[i]);
                re[i] = newRe;
                im[i] = newIm;
                sizes[i] = (i > 0 ? sizes[i - 1] : 0) + size * sizes[i];
                largest = Math.max(largest, Math.max(Math.abs(newRe), Math.abs(newIm)));
            }
        }

        Complex[] coefficients = new Complex[degree + 1];
        for (int i = 0; i <= degree; i++) {
            double error = 4 * degree * ROUNDING * Math.min(sizes[i], largest);
            int scale = exponent * (degree - i);
            coefficients[i] = new Complex(Math.abs(re[i]) <= error ? 0 : Math.scalb(re[i], scale),
                    Math.abs(im[i]) <= error ? 0 : Math.scalb(im[i], scale));
        }
        return new ComplexPolynomial(coefficients);
    }

    /**
     * Orders the roots so that each is as far as possible from those before it (a Leja order). Multiplying neighbours
     * first would make the numbers on the way, and with them the rounding errors, extremely large for many roots.
     */
    private static void spreadOut(double[] re, double[] im) {
        int count = re.length;
        double[] distances = new double[count]; // logarithm of the product of the distances to the roots chosen so far
        for (int k = 0; k < count; k++) {
            distances[k] = Math.log(Math.hypot(re[k], im[k]));
        }
        for (int next = 0; next < count; next++) {
            int farthest = next;
            for (int k = next + 1; k < count; k++) {
                if (distances[k] > distances[farthest]) {
                    farthest = k;
                }
            }
            swap(re, next, farthest);
            swap(im, next, farthest);
            swap(distances, next, farthest);
            for (int k = next + 1; k < count; k++) {
                distances[k] += Math.log(Math.hypot(re[k] - re[next], im[k] - im[next]));
            }
        }
    }

    private static void swap(double[] values, int i, int j) {
        double value = values[i];
        values[i] = values[j];
        values[j] = value;
    }

    /** @param coefficients the constant term first */
    public ComplexPolynomial(Complex... coefficients) {
        this.coefficients = coefficients;
    }

    public Complex[] getCoefficients() {
        return coefficients;
    }

    /** Whether all coefficients are within the range of a {@code double}. */
    public boolean isFinite() {
        return Arrays.stream(coefficients).allMatch(c -> Double.isFinite(c.getReal()) && Double.isFinite(c.getImaginary()));
    }

    @Override
    public ComplexPolynomial derivative() {
        Complex[] d = new Complex[coefficients.length - 1];

        for (int i = 1; i < coefficients.length; i++) {
            Complex c = new Complex(0, 0);
            ComplexMath.multiply(coefficients[i], i, c);
            d[i - 1] = c;
        }

        return new ComplexPolynomial(d);
    }

    @Override
    public void evaluate(Complex x, Complex out) {
        out.setValue(0, 0);
        Complex tmp = new Complex(0, 0);
        for (int i = 0; i < coefficients.length; i++) {
            Complex coefficient = coefficients[i];
            if (i == 0) {
                ComplexMath.add(out, coefficient, out);
            } else {
                ComplexMath.pow(x, i, tmp);
                ComplexMath.multiply(tmp, coefficient, tmp);
                ComplexMath.add(tmp, out, out);
            }
        }
    }

    /** For example {@code z³ − 1}. */
    @Override
    public String toString() {
        return MathText.polynomial(coefficients);
    }
}
