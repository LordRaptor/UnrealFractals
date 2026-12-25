package lu.unreal.fractals.fractal.newton;

import java.util.ArrayList;
import java.util.List;

/**
 * The parameters of the map of a root, of which every point stands for the {@link NewtonFormula} with this root there. Where that
 * root is now is not part of them, because the map does not depend on it.
 *
 * @param fixed the other roots in their order, A and epsilon
 * @param root  the index of the root that is not fixed, among all of them; {@link #NONE} if there are no roots at all
 */
public record NewtonMapFormula(NewtonFormula fixed, int root) {

    public static final int NONE = -1;
    /** With fewer, there is nothing to see: the average of two roots is a point where Newton's method is not defined. */
    public static final int MIN_ROOTS = 3;

    public NewtonMapFormula {
        int others = fixed.roots().size();
        if (root == NONE ? others > 0 : root < 0 || root > others || others == NewtonParameters.MAX_ROOTS) {
            throw new IllegalArgumentException("There is no root " + root + " together with " + others + " others");
        }
    }

    /** The map to which this picture belongs. */
    public static NewtonMapFormula of(NewtonFormula picture, int root) {
        List<Root> others = new ArrayList<>(picture.roots());
        if (root != NONE) {
            others.remove(root);
        }
        return new NewtonMapFormula(new NewtonFormula(others, picture.aRe(), picture.aIm(), picture.epsilon()), root);
    }

    /** How many roots there are, with the one that is not fixed. */
    public int count() {
        return root == NONE ? 0 : fixed.roots().size() + 1;
    }

    /** What a point of the map stands for. */
    public NewtonFormula at(Root position) {
        List<Root> all = new ArrayList<>(fixed.roots());
        if (root != NONE) {
            all.add(root, position);
        }
        return new NewtonFormula(all, fixed.aRe(), fixed.aIm(), fixed.epsilon());
    }

    /**
     * Where z begins: the average of all roots. With three roots and A = 1, any cycle that attracts something also attracts this
     * point. Otherwise it misses many, see {@link #findsAllCycles}.
     */
    public Root start(double re, double im) {
        double sumRe = 0;
        double sumIm = 0;
        for (Root each : fixed.roots()) {
            sumRe += each.re();
            sumIm += each.im();
        }
        return new Root((sumRe + re) / count(), (sumIm + im) / count());
    }

    /** Whether everything is black where the picture has black areas, and not only some of it. */
    public boolean findsAllCycles() {
        return count() == MIN_ROOTS && fixed.aRe() == 1 && fixed.aIm() == 0;
    }
}
