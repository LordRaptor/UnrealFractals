package lu.unreal.newtonfractals.scene;

import com.google.gson.JsonObject;
import lu.unreal.newtonfractals.engine.TileKernel;
import lu.unreal.newtonfractals.engine.Viewport;
import lu.unreal.newtonfractals.fractal.ColoringSettings;
import lu.unreal.newtonfractals.fractal.Fractal;
import lu.unreal.newtonfractals.fractal.FractalDefinition;
import lu.unreal.newtonfractals.fractal.newton.NewtonFormula;
import lu.unreal.newtonfractals.fractal.newton.NewtonFractal;
import lu.unreal.newtonfractals.fractal.newton.Root;
import lu.unreal.newtonfractals.fractal.newton.RootColoring;
import lu.unreal.newtonfractals.json.FileFormatException;
import lu.unreal.newtonfractals.json.JsonFields;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SceneCodecTest {

    private final SceneCodec codec = new SceneCodec(List.of(NewtonFractal.INSTANCE));

    @Test
    void everyValueSurvivesExactly() throws Exception {
        List<Root> roots = List.of(new Root(0.1 + 0.2, -0.0), new Root(Double.MIN_VALUE, -1e9), new Root(1.0 / 3, 1e-300));
        FractalScene scene = new FractalScene(
                new FractalDefinition<>(NewtonFractal.INSTANCE, new NewtonFormula(roots, Math.PI, -1e-17, 1.23e-14)),
                new Viewport(-0.7436438870371587, 0.13182590420531198, 1.0000000000000002e-100), FrameShape.OUTPUT_SIZE,
                new Quality(65_535, 4), true, new Quality(1, 3), new ImageSize(7087, 4724),
                RootColoring.toSettings(List.of(0, 0xFFFFFF, 0x12AB00)));
        assertEquals(scene, codec.read(codec.write(scene)));
    }

    @Test
    void randomNumbersSurviveExactlyInAnyLanguage() throws Exception {
        Locale before = Locale.getDefault();
        try {
            Locale.setDefault(Locale.GERMANY);
            Random random = new Random(1);
            for (int i = 0; i < 500; i++) {
                double value = Math.scalb(random.nextDouble() - 0.5, random.nextInt(-300, 30));
                FractalScene scene = scene(List.of(new Root(value, random.nextGaussian())));
                assertEquals(scene, codec.read(codec.write(scene)));
            }
        } finally {
            Locale.setDefault(before);
        }
    }

    @Test
    void noRootsIsAValidScene() throws Exception {
        FractalScene scene = scene(List.of());
        assertEquals(scene, codec.read(codec.write(scene)));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "null", "[]", "3", "{", "not json", "{} {}", "{\"a\":NaN}", "{'format':1}"})
    void rejectsWhatIsNotAJsonObject(String text) {
        assertMessage("The file is damaged or not a JSON file", text);
    }

    @Test
    void rejectsEveryTruncatedFile() {
        String text = codec.write(scene(List.of(new Root(1, 2)))).strip();
        for (int length = 0; length < text.length(); length++) {
            String part = text.substring(0, length);
            assertThrows(FileFormatException.class, () -> codec.read(part));
        }
    }

    @Test
    void rejectsExtremeNesting() {
        assertMessage("damaged", "{\"a\":" + "[".repeat(100_000) + "]".repeat(100_000) + "}");
    }

    /** Every line replaces a part of a valid file and names a part of the expected message. */
    @ParameterizedTest
    @CsvSource(delimiter = '|', quoteCharacter = '`', textBlock = """
            "format": "fractal-explorer-scene"   | "format": "render"          | not a scene
            "version": 1                         | "version": 2                | newer version
            "version": 1                         | "version": 0                | "version"
            "version": 1                         | "version": 1.5              | "version"
            "fractal": "newton"                  | "fractal": "julia"          | does not know the fractal "julia"
            "fractal": "newton"                  | "fractal": 5                | "fractal"
            "re": 1.0                            | "re": 1e400                 | "parameters.roots[0].re"
            "re": 1.0                            | "re": 2e9                   | "parameters.roots[0].re"
            "re": 1.0                            | "re": "1"                   | "parameters.roots[0].re"
            "re": 1.0                            | "real": 1.0                 | "parameters.roots[0].re" is missing
            "epsilon": 1.0E-6                    | "epsilon": 0                | "parameters.epsilon"
            "height": 4.0                        | "height": -4.0              | "viewport.height"
            "height": 4.0                        | "height": 1e-101            | "viewport.height"
            "centerRe": 0.0                      | "centerRe": null            | "viewport.centerRe"
            "frame": "window"                    | "frame": "round"            | "frame"
            "iterationLimit": 100                | "iterationLimit": 65536     | "previewQuality.iterationLimit"
            "iterationLimit": 500                | "iterationLimit": 0         | "finalQuality.iterationLimit"
            "supersampling": 2                   | "supersampling": 5          | "finalQuality.supersampling"
            "useFinalQuality": false             | "useFinalQuality": "false"  | "previewQuality.useFinalQuality"
            "width": 1920                        | "width": 1e99999999999      | "outputSize.width"
            "model": "by-root"                   | "model": []                 | "coloring.model"
            "settings": {                        | "colors": {                 | "coloring.settings" is missing
            """)
    void saysWhatIsWrong(String valid, String broken, String message) {
        String text = codec.write(scene(List.of(new Root(1, 2))));
        assertTrue(text.contains(valid), text);
        assertMessage(message, text.replace(valid, broken));
    }

    @Test
    void rejectsTooManyRoots() {
        String text = codec.write(scene(List.of()));
        String roots = "{\"re\":1,\"im\":1}" + ",{\"re\":1,\"im\":1}".repeat(64);
        assertMessage("at most 64", text.replace("\"roots\": []", "\"roots\": [" + roots + "]"));
    }

    @Test
    void worksForAnyFractal() throws Exception {
        SceneCodec both = new SceneCodec(List.of(NewtonFractal.INSTANCE, new Spiral()));
        FractalScene newton = scene(List.of());
        FractalScene spiral = new FractalScene(new FractalDefinition<>(new Spiral(), 7), newton.viewport(),
                newton.frameShape(), newton.previewQuality(), false, newton.finalQuality(), newton.outputSize(),
                new ColoringSettings("anything", new JsonObject()));
        assertEquals(spiral, both.read(both.write(spiral)));
    }

    @Test
    void savesAndOpensFiles(@TempDir Path directory) throws Exception {
        Path file = directory.resolve("schön.json");
        codec.save(scene(List.of()), file);
        FractalScene second = scene(List.of(new Root(3, 4)));
        codec.save(second, file);
        assertEquals(second, codec.open(file));
        try (Stream<Path> files = Files.list(directory)) {
            assertEquals(List.of(file), files.toList(), "no temporary files are left");
        }
    }

    @Test
    void reportsUnusableFiles(@TempDir Path directory) throws Exception {
        assertThrows(NoSuchFileException.class, () -> codec.open(directory.resolve("missing.json")));
        assertThrows(IOException.class, () -> codec.save(scene(List.of()), directory.resolve("missing/scene.json")));
        Path file = directory.resolve("binary.json");
        Files.write(file, new byte[]{(byte) 0xFF, (byte) 0xFE, 0, 1});
        assertThrows(FileFormatException.class, () -> codec.open(file));
        Files.write(file, new byte[2 << 20]);
        assertThrows(FileFormatException.class, () -> codec.open(file));
    }

    private void assertMessage(String expected, String text) {
        String message = assertThrows(FileFormatException.class, () -> codec.read(text)).getMessage();
        assertTrue(message.contains(expected), message);
    }

    private static FractalScene scene(List<Root> roots) {
        return new FractalScene(new FractalDefinition<>(NewtonFractal.INSTANCE, new NewtonFormula(roots, 1, 0, 1e-6)),
                Viewport.DEFAULT, FrameShape.MATCH_WINDOW, new Quality(100, 1), false, new Quality(500, 2),
                new ImageSize(1920, 1080), RootColoring.toSettings(roots.stream().map(root -> 0x4A8FD6).toList()));
    }

    private record Spiral() implements Fractal<Integer> {

        @Override
        public String id() {
            return "spiral";
        }

        @Override
        public int kernelVersion() {
            return 1;
        }

        @Override
        public JsonObject writeParameters(Integer arms) {
            JsonObject json = new JsonObject();
            json.addProperty("arms", arms);
            return json;
        }

        @Override
        public Integer readParameters(JsonFields json) throws FileFormatException {
            return json.integer("arms", 1, 10);
        }

        @Override
        public TileKernel createKernel(Integer arms, int iterationLimit) {
            throw new UnsupportedOperationException();
        }
    }
}
