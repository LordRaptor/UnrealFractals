package lu.unreal.newtonfractals.app;

import javafx.scene.paint.Color;

/**
 * A color as its place on the hue circle. More precise than its code, and gray and black also have a hue here, so that it
 * is not lost on the way to another color.
 *
 * @param hue        degrees, from 0 to below 360
 * @param saturation 0 for gray, to 1
 * @param brightness 0 for black, to 1
 */
record Hsb(double hue, double saturation, double brightness) {

    static Hsb of(int rgb) {
        Color color = RootHandles.toColor(rgb);
        return new Hsb(color.getHue() % 360, color.getSaturation(), color.getBrightness());
    }

    int rgb() {
        return RootHandles.toRgb(Color.hsb(hue, saturation, brightness));
    }

    /** The place of another color, which keeps what that color leaves open. */
    Hsb follow(int rgb) {
        if (rgb == rgb()) {
            return this;
        }
        Hsb next = of(rgb);
        if (next.brightness == 0) {
            return new Hsb(hue, saturation, 0);
        }
        return next.saturation == 0 ? new Hsb(hue, 0, next.brightness) : next;
    }

    Hsb withHue(double newHue) {
        return new Hsb(((newHue % 360) + 360) % 360, saturation, brightness);
    }

    Hsb withSaturation(double newSaturation) {
        return new Hsb(hue, newSaturation, brightness);
    }

    Hsb withBrightness(double newBrightness) {
        return new Hsb(hue, saturation, newBrightness);
    }
}
