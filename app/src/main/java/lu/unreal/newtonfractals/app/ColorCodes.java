package lu.unreal.newtonfractals.app;

import java.util.OptionalInt;
import java.util.regex.Pattern;

/** Colors as text. */
final class ColorCodes {

    private static final Pattern HEX = Pattern.compile("#?[0-9a-fA-F]{6}");

    private ColorCodes() {
    }

    /** Such as {@code #00A0FF}. */
    static String hex(int rgb) {
        return String.format("#%06X", rgb);
    }

    /** Such as {@code #00A0FF · RGB 0, 160, 255}. */
    static String describe(int rgb) {
        return hex(rgb) + " · RGB " + (rgb >> 16 & 0xFF) + ", " + (rgb >> 8 & 0xFF) + ", " + (rgb & 0xFF);
    }

    /** Reads six digits, with or without the {@code #}. */
    static OptionalInt parseHex(String text) {
        String code = text.strip();
        return HEX.matcher(code).matches() ? OptionalInt.of(Integer.parseInt(code.replace("#", ""), 16))
                : OptionalInt.empty();
    }
}
