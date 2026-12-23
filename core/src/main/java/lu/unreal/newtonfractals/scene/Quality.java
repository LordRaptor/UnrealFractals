package lu.unreal.newtonfractals.scene;

import lu.unreal.newtonfractals.engine.Downsampler;
import lu.unreal.newtonfractals.fractal.Fractal;

/**
 * How precisely to calculate a picture.
 *
 * @param iterationLimit 1 to {@link Fractal#MAX_ITERATION_LIMIT}
 * @param supersampling  samples per pixel in each direction, 1 to 4
 */
public record Quality(int iterationLimit, int supersampling) {

    public Quality {
        if (!isIterationLimit(iterationLimit)) {
            throw new IllegalArgumentException("Iteration limit is out of range: " + iterationLimit);
        }
        if (supersampling < 1 || supersampling > Downsampler.MAX_SAMPLES_PER_SIDE) {
            throw new IllegalArgumentException("Supersampling must be 1 to 4: " + supersampling);
        }
    }

    public static boolean isIterationLimit(int value) {
        return value >= 1 && value <= Fractal.MAX_ITERATION_LIMIT;
    }

    public Quality withIterationLimit(int newLimit) {
        return new Quality(newLimit, supersampling);
    }

    public Quality withSupersampling(int samplesPerSide) {
        return new Quality(iterationLimit, samplesPerSide);
    }
}
