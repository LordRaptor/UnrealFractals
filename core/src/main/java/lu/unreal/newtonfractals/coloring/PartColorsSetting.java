package lu.unreal.newtonfractals.coloring;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import lu.unreal.newtonfractals.json.FileFormatException;
import lu.unreal.newtonfractals.json.JsonFields;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * One color as 0xRRGGBB for each part of the fractal, such as each root, in the order of the parts. By default the list is
 * empty; a model then uses colors of its own.
 *
 * <p>Parts and their colors are edited where the user edits the parts, so there is no control for this in the settings of
 * the model.
 */
public record PartColorsSetting(String id, String label, String description) implements Setting<List<Integer>> {

    public PartColorsSetting {
        Objects.requireNonNull(id);
        Objects.requireNonNull(label);
        Objects.requireNonNull(description);
    }

    @Override
    public List<Integer> defaultValue() {
        return List.of();
    }

    @Override
    public boolean allows(List<Integer> value) {
        return value.stream().allMatch(ColorSetting::isColor);
    }

    @Override
    public JsonElement toJson(List<Integer> value) {
        JsonArray colors = new JsonArray();
        value.forEach(rgb -> colors.add(ColorSetting.toText(rgb)));
        return colors;
    }

    @Override
    public List<Integer> read(JsonFields json) throws FileFormatException {
        List<Integer> colors = new ArrayList<>();
        for (String text : json.strings(id)) {
            colors.add(ColorSetting.parse(text));
        }
        return List.copyOf(colors);
    }
}
