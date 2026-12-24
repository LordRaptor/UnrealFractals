package lu.unreal.newtonfractals.coloring;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import lu.unreal.newtonfractals.json.FileFormatException;
import lu.unreal.newtonfractals.json.JsonFields;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Several colors as 0xRRGGBB in a certain order, which the user can change, add and remove. Only the colors are the value and
 * are stored, whether they come from one of the ready-made lists or not.
 *
 * @param minSize   the fewest colors
 * @param maxSize   the most colors
 * @param readyMade lists to choose from, at least one. The first is the default
 */
public record ColorListSetting(String id, String label, String description, int minSize, int maxSize,
                               List<ReadyMade> readyMade) implements Setting<List<Integer>> {

    /** @param name for the user */
    public record ReadyMade(String name, List<Integer> colors) {

        public ReadyMade {
            Objects.requireNonNull(name);
            colors = List.copyOf(colors);
        }
    }

    public ColorListSetting {
        Objects.requireNonNull(id);
        Objects.requireNonNull(label);
        Objects.requireNonNull(description);
        if (minSize < 1 || minSize > maxSize) {
            throw new IllegalArgumentException("Not a usable size for " + id + ": " + minSize + " to " + maxSize);
        }
        readyMade = List.copyOf(readyMade);
        if (readyMade.isEmpty()) {
            throw new IllegalArgumentException("There is no default for " + id);
        }
        for (ReadyMade list : readyMade) {
            if (!isAllowed(list.colors(), minSize, maxSize)) {
                throw new IllegalArgumentException("Not allowed for " + id + ": " + list);
            }
        }
    }

    private static boolean isAllowed(List<Integer> colors, int minSize, int maxSize) {
        return colors.size() >= minSize && colors.size() <= maxSize && colors.stream().allMatch(ColorSetting::isColor);
    }

    @Override
    public List<Integer> defaultValue() {
        return readyMade.getFirst().colors();
    }

    @Override
    public boolean allows(List<Integer> value) {
        return isAllowed(value, minSize, maxSize);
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
        if (!allows(colors)) {
            throw json.problem(id, "must have " + minSize + " to " + maxSize + " colors, not " + colors.size());
        }
        return List.copyOf(colors);
    }
}
