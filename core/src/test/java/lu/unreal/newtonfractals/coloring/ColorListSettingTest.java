package lu.unreal.newtonfractals.coloring;

import lu.unreal.newtonfractals.coloring.ColorListSetting.ReadyMade;
import lu.unreal.newtonfractals.json.FileFormatException;
import lu.unreal.newtonfractals.json.JsonFields;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ColorListSettingTest {

    private static final ReadyMade TWO = new ReadyMade("Two", List.of(0x000001, 0xFF8000));
    private static final ColorListSetting SETTING =
            new ColorListSetting("colors", "Colors", "", 2, 3, List.of(TWO, new ReadyMade("Three", List.of(1, 2, 3))));

    @Test
    void theFirstReadyMadeListIsTheDefault() {
        assertEquals(TWO.colors(), SETTING.defaultValue());
    }

    @Test
    void allowsOnlyAFewColors() {
        assertTrue(SETTING.allows(List.of(5, 6, 5)), "also the same one twice");
        assertFalse(SETTING.allows(List.of(5)));
        assertFalse(SETTING.allows(List.of(5, 6, 7, 8)));
        assertFalse(SETTING.allows(List.of(5, 0x1000000)));
        assertThrows(IllegalArgumentException.class, () -> new ColorListSetting("c", "", "", 3, 4, List.of(TWO)));
        assertThrows(IllegalArgumentException.class, () -> new ColorListSetting("c", "", "", 1, 4, List.of()));
    }

    @Test
    void survivesAsJson() throws Exception {
        assertEquals("[\"#000001\",\"#ff8000\"]", SETTING.toJson(TWO.colors()).toString());
        assertEquals(TWO.colors(), SETTING.read(JsonFields.parse("{\"colors\":[\"#000001\",\"#ff8000\"]}")));
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {"[\"#000001\"] | must have 2 to 3 colors, not 1", "[\"#000001\",\"red\"] | red",
            "7 | colors"})
    void saysWhatIsWrongInAFile(String json, String expected) {
        String message = assertThrows(FileFormatException.class,
                () -> SETTING.read(JsonFields.parse("{\"colors\":" + json + "}"))).getMessage();
        assertTrue(message.contains(expected), message);
    }
}
