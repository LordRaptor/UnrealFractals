package lu.unreal.newtonfractals.engine;

/**
 * Positions of all samples of an image in the complex plane. Samples are at pixel centers, and imaginary values increase
 * upwards, so row 0 has the largest one. Positions come from the index in the whole image, so that tiles join exactly.
 */
public record SampleGrid(double centerRe, double centerIm, double unitsPerSample, int width, int height) {

    public SampleGrid {
        if (!Double.isFinite(centerRe) || !Double.isFinite(centerIm)) {
            throw new IllegalArgumentException("Center must be finite: " + centerRe + ", " + centerIm);
        }
        if (!(unitsPerSample > 0) || !Double.isFinite(unitsPerSample)) {
            throw new IllegalArgumentException("Units per sample must be positive and finite: " + unitsPerSample);
        }
        if (width < 1 || height < 1) {
            throw new IllegalArgumentException("Size must be at least 1x1: " + width + "x" + height);
        }
    }

    public double re(int column) {
        return centerRe + (column + 0.5 - width / 2.0) * unitsPerSample;
    }

    public double im(int row) {
        return centerIm - (row + 0.5 - height / 2.0) * unitsPerSample;
    }
}
