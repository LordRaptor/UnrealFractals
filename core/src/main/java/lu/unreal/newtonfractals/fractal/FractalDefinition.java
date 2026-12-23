package lu.unreal.newtonfractals.fractal;

import com.google.gson.JsonObject;
import lu.unreal.newtonfractals.engine.TileKernel;

import java.util.Objects;

/** A fractal together with its parameters: what to calculate, but not which part of it or how precisely. */
public record FractalDefinition<P>(Fractal<P> fractal, P parameters) {

    public FractalDefinition {
        Objects.requireNonNull(fractal);
        Objects.requireNonNull(parameters);
    }

    public TileKernel createKernel(int iterationLimit) {
        return fractal.createKernel(parameters, iterationLimit);
    }

    /** See {@link Fractal#coloredParts}. */
    public int coloredParts() {
        return fractal.coloredParts(parameters);
    }

    public JsonObject writeParameters() {
        return fractal.writeParameters(parameters);
    }
}
