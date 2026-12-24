package lu.unreal.newtonfractals.coloring;

import com.google.gson.JsonObject;
import lu.unreal.newtonfractals.engine.TileColoring;
import lu.unreal.newtonfractals.fractal.FractalDefinition;
import lu.unreal.newtonfractals.json.FileFormatException;
import lu.unreal.newtonfractals.json.JsonFields;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * The color model in use and the settings of all models of a fractal, so that each keeps its own while another one is
 * chosen. Immutable.
 */
public final class Coloring {

    private static final String MODEL = "model";
    private static final String SETTINGS = "settings";
    private static final String OTHER_SETTINGS = "otherSettings";

    private final List<ColorModel> models;
    private final int chosen;
    /** In the order of the models. */
    private final List<SettingValues> values;

    private Coloring(List<ColorModel> models, int chosen, List<SettingValues> values) {
        this.models = models;
        this.chosen = chosen;
        this.values = values;
    }

    /** The first model, with the default settings. */
    public static Coloring defaults(List<ColorModel> models) {
        return new Coloring(List.copyOf(models), 0, models.stream().map(SettingValues::defaults).toList());
    }

    /** All models to choose from. */
    public List<ColorModel> models() {
        return models;
    }

    public ColorModel model() {
        return models.get(chosen);
    }

    /** The settings of the model in use. */
    public SettingValues values() {
        return values.get(chosen);
    }

    /** The settings of any of the {@link #models}. */
    public SettingValues values(ColorModel model) {
        return values.get(indexOf(model));
    }

    /** Uses another model with the settings it had before. */
    public Coloring withModel(ColorModel model) {
        return new Coloring(models, indexOf(model), values);
    }

    /** Changes a setting of any of the {@link #models}. */
    public <T> Coloring with(ColorModel model, Setting<T> setting, T value) {
        return withValues(indexOf(model), values(model).with(setting, value));
    }

    /** Resets all settings of one model. */
    public Coloring withDefaults(ColorModel model) {
        return withValues(indexOf(model), SettingValues.defaults(model));
    }

    private Coloring withValues(int index, SettingValues newValues) {
        List<SettingValues> copy = new ArrayList<>(values);
        copy.set(index, newValues);
        return new Coloring(models, chosen, List.copyOf(copy));
    }

    private int indexOf(ColorModel model) {
        int index = models.indexOf(model);
        if (index < 0) {
            throw new IllegalArgumentException("Not a color model of this fractal: " + model.id());
        }
        return index;
    }

    /** The colors of the parts of the fractal, or an empty list if they have the default colors. */
    public List<Integer> partColors() {
        List<ColorModel> chosenFirst = new ArrayList<>(models);
        chosenFirst.addFirst(model());
        for (ColorModel model : chosenFirst) {
            for (Setting<?> setting : model.settings()) {
                if (setting instanceof PartColorsSetting colors && !values(model).get(colors).isEmpty()) {
                    return values(model).get(colors);
                }
            }
        }
        return List.of();
    }

    /** Gives the parts of the fractal these colors in every model that uses them. */
    public Coloring withPartColors(List<Integer> colors) {
        Coloring result = this;
        for (ColorModel model : models) {
            for (Setting<?> setting : model.settings()) {
                if (setting instanceof PartColorsSetting partColors) {
                    result = result.with(model, partColors, List.copyOf(colors));
                }
            }
        }
        return result;
    }

    /**
     * Turns values into colors with the model in use. The result does not depend on this object.
     *
     * @param definition what the values were calculated with, which can be something else than what the user sees now
     * @throws IllegalArgumentException if that is a fractal with other models
     */
    public TileColoring createColoring(FractalDefinition<?> definition) {
        checkBelongsTo(definition);
        return model().createColoring(values(), definition);
    }

    /** Throws an {@link IllegalArgumentException} if the fractal has other models. */
    public void checkBelongsTo(FractalDefinition<?> definition) {
        if (!models.equals(definition.fractal().colorModels())) {
            throw new IllegalArgumentException("The coloring belongs to another fractal");
        }
    }

    public JsonObject toJson() {
        JsonObject others = new JsonObject();
        models.stream().filter(model -> model != model()).forEach(model -> others.add(model.id(), values(model).toJson()));
        JsonObject json = new JsonObject();
        json.addProperty(MODEL, model().id());
        json.add(SETTINGS, values().toJson());
        json.add(OTHER_SETTINGS, others);
        return json;
    }

    /**
     * Reads the result of {@link #toJson}. The settings of the other models are optional, and unknown ones among those
     * models are ignored.
     *
     * @param models the models that can be used
     * @param parts  how many parts the fractal has that can have their own color
     */
    public static Coloring read(JsonFields json, List<ColorModel> models, int parts) throws FileFormatException {
        String id = json.string(MODEL);
        Coloring coloring = defaults(models);
        ColorModel chosen = models.stream().filter(model -> model.id().equals(id)).findFirst().orElseThrow(
                () -> new FileFormatException("This version of the app does not know the color model \"" + id + "\""));
        coloring = coloring.withModel(chosen).withSettings(chosen, json.object(SETTINGS), parts);
        if (json.has(OTHER_SETTINGS)) {
            JsonFields others = json.object(OTHER_SETTINGS);
            for (ColorModel model : models) {
                if (model != chosen && others.has(model.id())) {
                    coloring = coloring.withSettings(model, others.object(model.id()), parts);
                }
            }
        }
        // A model that did not use the colors of the parts yet when this was written gets those of the others.
        return coloring.withPartColors(coloring.partColors());
    }

    private Coloring withSettings(ColorModel model, JsonFields json, int parts) throws FileFormatException {
        SettingValues read = SettingValues.read(model, json);
        for (Setting<?> setting : model.settings()) {
            if (setting instanceof PartColorsSetting colors) {
                int count = read.get(colors).size();
                if (count != 0 && count != parts) {
                    throw json.problem(setting.id(), "has " + count + " colors, but " + parts + " are needed");
                }
            }
        }
        return withValues(indexOf(model), read);
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof Coloring that && chosen == that.chosen && models.equals(that.models)
                && values.equals(that.values);
    }

    @Override
    public int hashCode() {
        return Objects.hash(chosen, values);
    }

    @Override
    public String toString() {
        return model().id() + " " + values();
    }
}
