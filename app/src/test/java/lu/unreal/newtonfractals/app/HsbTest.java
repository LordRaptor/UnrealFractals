package lu.unreal.newtonfractals.app;

import org.junit.jupiter.api.Test;

import java.util.OptionalInt;

import static org.junit.jupiter.api.Assertions.assertEquals;

class HsbTest {

    @Test
    void everyColorStaysTheSame() {
        for (int red = 0; red < 256; red += 3) {
            for (int green = 0; green < 256; green += 3) {
                for (int blue = 0; blue < 256; blue += 3) {
                    int rgb = red << 16 | green << 8 | blue;
                    assertEquals(rgb, Hsb.of(rgb).rgb());
                }
            }
        }
    }

    @Test
    void knowsTheMainHues() {
        assertEquals(new Hsb(0, 1, 1), Hsb.of(0xFF0000));
        assertEquals(new Hsb(120, 1, 1), Hsb.of(0x00FF00));
        assertEquals(new Hsb(240, 1, 1), Hsb.of(0x0000FF));
    }

    @Test
    void grayAndBlackKeepWhatTheyDoNotHave() {
        Hsb blue = new Hsb(240, 0.5, 0.5);
        assertEquals(new Hsb(240, 0, 1), blue.follow(0xFFFFFF));
        assertEquals(new Hsb(240, 0.5, 0), blue.follow(0x000000));
        assertEquals(Hsb.of(0xFF0000), blue.follow(0xFF0000));
    }

    @Test
    void keepsItsExactValuesWhenTheColorIsTheSame() {
        Hsb exact = new Hsb(200.123, 0.4567, 0.7891);
        assertEquals(exact, exact.follow(exact.rgb()));
    }

    @Test
    void writesAndReadsCodes() {
        assertEquals("#00A0FF", ColorCodes.hex(0x00A0FF));
        assertEquals("#00A0FF · RGB 0, 160, 255", ColorCodes.describe(0x00A0FF));
        assertEquals(OptionalInt.of(0x00A0FF), ColorCodes.parseHex("#00A0FF"));
        assertEquals(OptionalInt.of(0x00A0FF), ColorCodes.parseHex(" 00a0ff "));
        for (String wrong : new String[]{"", "#", "#00A0F", "#00A0FFF", "#00A0FG", "-0A0FF", "##00A0FF"}) {
            assertEquals(OptionalInt.empty(), ColorCodes.parseHex(wrong), wrong);
        }
    }
}
