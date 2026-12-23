package lu.unreal.newtonfractals.coloring;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;
import lu.unreal.newtonfractals.json.FileFormatException;
import lu.unreal.newtonfractals.json.JsonFields;

import java.util.List;
import java.util.Objects;

/** One of several options. */
public record ChoiceSetting(String id, String label, String description, List<Option> options, Option defaultValue)
        implements Setting<ChoiceSetting.Option> {

    /**
     * @param id    identifies the option in files; never changes
     * @param label for the user
     */
    public record Option(String id, String label) {

        public Option {
            Objects.requireNonNull(id);
            Objects.requireNonNull(label);
        }
    }

    public ChoiceSetting {
        Objects.requireNonNull(id);
        Objects.requireNonNull(label);
        Objects.requireNonNull(description);
        options = List.copyOf(options);
        if (!options.contains(defaultValue)) {
            throw new IllegalArgumentException("Default is not an option of " + id + ": " + defaultValue);
        }
    }

    @Override
    public boolean allows(Option value) {
        return options.contains(value);
    }

    @Override
    public JsonElement toJson(Option value) {
        return new JsonPrimitive(value.id());
    }

    @Override
    public Option read(JsonFields json) throws FileFormatException {
        String text = json.string(id);
        for (Option option : options) {
            if (option.id().equals(text)) {
                return option;
            }
        }
        throw json.problem(id, "has the unknown value \"" + text + "\"");
    }
}
