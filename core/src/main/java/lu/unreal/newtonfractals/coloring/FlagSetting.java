package lu.unreal.newtonfractals.coloring;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;
import lu.unreal.newtonfractals.json.FileFormatException;
import lu.unreal.newtonfractals.json.JsonFields;

import java.util.Objects;

/** Something that is on or off. */
public record FlagSetting(String id, String label, String description, Boolean defaultValue) implements Setting<Boolean> {

    public FlagSetting {
        Objects.requireNonNull(id);
        Objects.requireNonNull(label);
        Objects.requireNonNull(description);
        Objects.requireNonNull(defaultValue);
    }

    @Override
    public boolean allows(Boolean value) {
        return true;
    }

    @Override
    public JsonElement toJson(Boolean value) {
        return new JsonPrimitive(value);
    }

    @Override
    public Boolean read(JsonFields json) throws FileFormatException {
        return json.flag(id);
    }
}
