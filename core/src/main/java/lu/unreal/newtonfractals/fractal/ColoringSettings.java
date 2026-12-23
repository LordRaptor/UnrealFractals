package lu.unreal.newtonfractals.fractal;

import com.google.gson.JsonObject;

import java.util.Objects;

/** The chosen color model and its settings, in the form that the model itself defines. */
public record ColoringSettings(String model, JsonObject settings) {

    public ColoringSettings {
        Objects.requireNonNull(model);
        settings = settings.deepCopy();
    }

    @Override
    public JsonObject settings() {
        return settings.deepCopy(); // JSON objects can be modified
    }
}
