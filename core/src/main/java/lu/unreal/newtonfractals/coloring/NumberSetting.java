package lu.unreal.newtonfractals.coloring;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;
import lu.unreal.newtonfractals.json.FileFormatException;
import lu.unreal.newtonfractals.json.JsonFields;

import java.math.BigDecimal;
import java.util.Objects;

/**
 * A number from {@code min} to {@code max}.
 *
 * @param step   what a slider rounds to; any other number in the range can still be typed
 * @param slider whether to show a slider, and how its values are spread
 */
public record NumberSetting(String id, String label, String description, double min, double max, double step,
                            Double defaultValue, Slider slider) implements Setting<Double> {

    public enum Slider {
        NONE,
        LINEAR,
        /** Equal distances are equal factors. For ranges with values of very different size, all above 0. */
        LOGARITHMIC
    }

    public NumberSetting {
        Objects.requireNonNull(id);
        Objects.requireNonNull(label);
        Objects.requireNonNull(description);
        if (!(min < max) || !(step > 0) || !(min >= -Double.MAX_VALUE) || !(max <= Double.MAX_VALUE)
                || slider == Slider.LOGARITHMIC && min <= 0) {
            throw new IllegalArgumentException("Not a usable range for " + id + ": " + min + " to " + max + " by " + step);
        }
        if (!(defaultValue >= min && defaultValue <= max)) {
            throw new IllegalArgumentException("Default is out of range for " + id + ": " + defaultValue);
        }
    }

    @Override
    public boolean allows(Double value) {
        return value >= min && value <= max;
    }

    /** The nearest multiple of the step, without leaving the range. */
    public double round(double value) {
        BigDecimal rounded = BigDecimal.valueOf(step).multiply(BigDecimal.valueOf(Math.round(value / step)));
        return Math.clamp(rounded.doubleValue(), min, max);
    }

    /** Where a value is on the slider, from 0 to 1. */
    public double toPosition(double value) {
        return slider == Slider.LOGARITHMIC ? Math.log(value / min) / Math.log(max / min) : (value - min) / (max - min);
    }

    /** The rounded value at a position on the slider. */
    public double fromPosition(double position) {
        return round(slider == Slider.LOGARITHMIC ? min * Math.pow(max / min, position) : min + position * (max - min));
    }

    @Override
    public JsonElement toJson(Double value) {
        return new JsonPrimitive(value);
    }

    @Override
    public Double read(JsonFields json) throws FileFormatException {
        return json.number(id, min, max);
    }
}
