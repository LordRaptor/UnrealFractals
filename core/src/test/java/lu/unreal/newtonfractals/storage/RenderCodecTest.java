package lu.unreal.newtonfractals.storage;

import com.google.gson.JsonParser;
import lu.unreal.newtonfractals.engine.Viewport;
import lu.unreal.newtonfractals.fractal.FractalDefinition;
import lu.unreal.newtonfractals.fractal.newton.NewtonFormula;
import lu.unreal.newtonfractals.fractal.newton.NewtonFractal;
import lu.unreal.newtonfractals.fractal.newton.Root;
import lu.unreal.newtonfractals.scene.ImageSize;
import lu.unreal.newtonfractals.scene.Quality;
import lu.unreal.newtonfractals.storage.StorageException.Problem;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.OptionalInt;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RenderCodecTest {

    private static final List<NewtonFractal> KNOWN = List.of(NewtonFractal.INSTANCE);
    private static final RenderSettings SETTINGS = settings(1 / 3.0, 1, 1e-6, new Viewport(0.1, -0.2, 4), 500, 2, 300, 200);

    @Test
    void everySettingSurvives() throws Exception {
        assertEquals(SETTINGS, RenderCodec.read(RenderCodec.write(SETTINGS), KNOWN));
        RenderSettings printed = withDpi(300);
        assertEquals(printed, RenderCodec.read(RenderCodec.write(printed), KNOWN));
    }

    /** If this fails, existing renders can no longer be continued. */
    @Test
    void theHashNeverChanges() {
        assertEquals("d6bcfd13d327a38e6ed3978485bb406353446196af49458925380bdd28f95102", hash(SETTINGS));
    }

    @Test
    void theHashDoesNotDependOnTheLanguage() {
        String expected = hash(SETTINGS);
        Locale before = Locale.getDefault();
        try {
            for (String language : List.of("de-DE", "tr-TR", "ar-EG-u-nu-arab", "hi-IN-u-nu-deva")) {
                Locale.setDefault(Locale.forLanguageTag(language));
                assertEquals(expected, hash(SETTINGS));
            }
        } finally {
            Locale.setDefault(before);
        }
    }

    @Test
    void theHashCoversEverythingThatIsCalculated() {
        Viewport view = SETTINGS.viewport();
        Set<String> hashes = new HashSet<>();
        List<RenderSettings> different = List.of(SETTINGS,
                settings(Math.nextUp(1 / 3.0), 1, 1e-6, view, 500, 2, 300, 200),
                settings(1 / 3.0, 1.5, 1e-6, view, 500, 2, 300, 200),
                settings(1 / 3.0, 1, 1e-7, view, 500, 2, 300, 200),
                settings(1 / 3.0, 1, 1e-6, new Viewport(Math.nextUp(0.1), -0.2, 4), 500, 2, 300, 200),
                settings(1 / 3.0, 1, 1e-6, new Viewport(0.1, 0.2, 4), 500, 2, 300, 200),
                settings(1 / 3.0, 1, 1e-6, new Viewport(0.1, -0.2, 40), 500, 2, 300, 200),
                settings(1 / 3.0, 1, 1e-6, view, 501, 2, 300, 200),
                settings(1 / 3.0, 1, 1e-6, view, 500, 1, 600, 400),
                settings(1 / 3.0, 1, 1e-6, view, 500, 2, 301, 200),
                settings(1 / 3.0, 1, 1e-6, view, 500, 2, 200, 300),
                new TestFractal().settings(300, 200, 2),
                new TestFractal(2, region -> { }).settings(300, 200, 2));
        different.forEach(settings -> hashes.add(hash(settings)));
        assertEquals(different.size(), hashes.size());
        for (RenderSettings one : different) {
            for (RenderSettings other : different) {
                assertEquals(one == other, one.calculatesSameAs(other));
            }
        }
        assertTrue(SETTINGS.calculatesSameAs(withDpi(300)));
        assertTrue(withDpi(300).calculatesSameAs(SETTINGS));
        assertEquals(hash(SETTINGS), hash(withDpi(300)), "the resolution is only noted in the image");
    }

    @Test
    void theHashDependsOnValuesInsteadOfTheirText() {
        String form = canonical("{\"a\": 0.000001, \"b\": [1, true, null, \"x\"]}");
        assertEquals(form, canonical("{ \"b\":[1.0,true,null,\"x\"],\"a\":1.0E-6 }"));
        assertNotEquals(canonical("[0.0]"), canonical("[-0.0]"));
        assertNotEquals(canonical("[1, 23]"), canonical("[12, 3]"));
        assertNotEquals(canonical("[\"a\", \"b\"]"), canonical("[\"a\\\"1:b\"]"));
        assertNotEquals(canonical("[9007199254740993]"), canonical("[9007199254740992]"));
    }

    private static String canonical(String json) {
        StringBuilder out = new StringBuilder();
        RenderCodec.appendCanonical(JsonParser.parseString(json), out);
        return out.toString();
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', quoteCharacter = '`', textBlock = """
            "format": "fractal-explorer-render" | "format": "fractal-explorer-scene" | NOT_A_RENDER         | not a render
            "version": 1                        | "version": 2                       | NEWER_FORMAT         | newer version
            "version": 1                        | "version": "1"                     | UNREADABLE           | "version"
            "kernelVersion": 1                  | "kernelVersion": 2                 | OTHER_KERNEL_VERSION | another version
            "kernelVersion": 1                  | "kernelVersion": 0                 | OTHER_KERNEL_VERSION | another version
            "fractal": "newton"                 | "fractal": "julia"                 | UNREADABLE           | "julia"
            "iterationLimit": 500               | "iterationLimit": 501              | SETTINGS_CHANGED     | changed
            "supersampling": 2                  | "supersampling": 3                 | SETTINGS_CHANGED     | changed
            "supersampling": 2                  | "supersampling": 5                 | UNREADABLE           | supersampling
            "width": 300                        | "width": 200                       | SETTINGS_CHANGED     | changed
            "width": 300                        | "width": 2000000000                | UNREADABLE           | "size.width"
            "epsilon": 1.0E-6                   | "epsilon": 1.0E-7                  | SETTINGS_CHANGED     | changed
            "height": 4.0                       | "height": 5.0                      | SETTINGS_CHANGED     | changed
            "height": 4.0                       | "height": 1e-90                    | UNREADABLE           | zoomed in too far
            "tileSize": 512                     | "tileSize": 256                    | UNREADABLE           | "tileSize"
            "settingsHash": "                   | "settingsHash": "0                 | SETTINGS_CHANGED     | changed
            "settingsHash":                     | "hash":                            | UNREADABLE           | "settingsHash"
            """)
    void saysWhatIsWrong(String valid, String broken, Problem problem, String message) {
        String text = RenderCodec.write(SETTINGS);
        assertTrue(text.contains(valid), text);
        StorageException e = assertThrows(StorageException.class,
                () -> RenderCodec.read(text.replace(valid, broken), KNOWN));
        assertEquals(problem, e.problem());
        assertTrue(e.getMessage().contains(message), e.getMessage());
    }

    @Test
    void rejectsEveryTruncatedFile() {
        String text = RenderCodec.write(SETTINGS).strip();
        for (int length = 0; length < text.length(); length++) {
            String part = text.substring(0, length);
            assertEquals(Problem.UNREADABLE,
                    assertThrows(StorageException.class, () -> RenderCodec.read(part, KNOWN)).problem());
        }
    }

    @Test
    void rejectsImpossibleSettings() {
        assertThrows(IllegalArgumentException.class, () -> withDpi(0));
        String message = assertThrows(IllegalArgumentException.class,
                () -> settings(1, 1, 1e-6, new Viewport(0.1, 0.1, 1e-13), 500, 4, 100_000, 100_000)).getMessage();
        assertTrue(message.contains("zoomed in too far for an image of 100000x100000 pixels"), message);
    }

    @Test
    void supportsMoreSamplesThanAnArrayCanHold() {
        RenderSettings largest = settings(1, 1, 1e-6, Viewport.DEFAULT, 500, 4, ImageSize.MAX_SIDE, ImageSize.MAX_SIDE);
        long bytes = DiskEstimate.maxTileBytes(largest.grid(), NewtonFractal.INSTANCE.createKernel(
                (NewtonFormula) largest.definition().parameters(), 1).channels());
        assertTrue(bytes > 160_000_000_000L * 15, "bytes: " + bytes);
        assertTrue(bytes < 160_000_000_000L * 16, "bytes: " + bytes);
    }

    private static String hash(RenderSettings settings) {
        return HexFormat.of().formatHex(RenderCodec.hash(settings));
    }

    private static RenderSettings withDpi(int dpi) {
        return new RenderSettings(SETTINGS.definition(), SETTINGS.viewport(), SETTINGS.quality(), SETTINGS.size(),
                OptionalInt.of(dpi));
    }

    private static RenderSettings settings(double root, double a, double epsilon, Viewport viewport, int limit, int samples,
                                           int width, int height) {
        NewtonFormula formula = new NewtonFormula(List.of(new Root(root, -0.0), new Root(-1e9, 1e-300)), a, 0, epsilon);
        return new RenderSettings(new FractalDefinition<>(NewtonFractal.INSTANCE, formula), viewport,
                new Quality(limit, samples), new ImageSize(width, height), OptionalInt.empty());
    }
}
