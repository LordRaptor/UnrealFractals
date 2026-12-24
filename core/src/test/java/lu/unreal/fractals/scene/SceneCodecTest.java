package lu.unreal.fractals.scene;

import com.google.gson.JsonObject;
import lu.unreal.fractals.coloring.ColorModel;
import lu.unreal.fractals.coloring.Coloring;
import lu.unreal.fractals.coloring.NumberSetting;
import lu.unreal.fractals.coloring.Setting;
import lu.unreal.fractals.coloring.SettingValues;
import lu.unreal.fractals.engine.Channel;
import lu.unreal.fractals.engine.TileColoring;
import lu.unreal.fractals.engine.TileKernel;
import lu.unreal.fractals.engine.Viewport;
import lu.unreal.fractals.fractal.Fractal;
import lu.unreal.fractals.fractal.FractalDefinition;
import lu.unreal.fractals.fractal.mandelbrot.JuliaFractal;
import lu.unreal.fractals.fractal.newton.NewtonFormula;
import lu.unreal.fractals.fractal.newton.NewtonFractal;
import lu.unreal.fractals.fractal.newton.Root;
import lu.unreal.fractals.json.FileFormatException;
import lu.unreal.fractals.json.JsonFields;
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
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SceneCodecTest {

    private final SceneCodec codec = new SceneCodec(List.of(NewtonFractal.INSTANCE));

    @Test
    void everyValueSurvivesExactly() throws Exception {
        List<Root> roots = List.of(new Root(0.1 + 0.2, -0.0), new Root(Double.MIN_VALUE, -1e9), new Root(1.0 / 3, 1e-300));
        List<ColorModel> models = NewtonFractal.INSTANCE.colorModels();
        ColorModel smooth = models.get(2);
        Coloring coloring = change(change(Coloring.defaults(models), smooth), models.get(1))
                .withModel(smooth).withPartColors(List.of(0, 0xFFFFFF, 0x12AB00));
        FractalScene scene = new FractalScene(
                new FractalDefinition<>(NewtonFractal.INSTANCE, new NewtonFormula(roots, Math.PI, -1e-17, 1.23e-14)),
                new Viewport(-0.7436438870371587, 0.13182590420531198, 1.0000000000000002e-100), FrameShape.OUTPUT_SIZE,
                new Quality(65_535, 4), true, new Quality(1, 3), new ImageSize(7087, 4724),
                coloring);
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
            "model": "by-root"                   | "model": "plasma"           | does not know the color model "plasma"
            "settings": {                        | "colors": {                 | "coloring.settings" is missing
            "strength": 0.85                     | "strength": 2               | "coloring.settings.strength" must be a number from 0.0 to 1.0
            "shadeBy": "iterations"              | "shadeBy": "size"           | "coloring.settings.shadeBy" has the unknown value "size"
            "shadeBy": "iterations"              | "shadeBy": 1                | "coloring.settings.shadeBy"
            "unconverged": "#000000"             | "unconverged": "black"      | not a color
            "rootColors": [                      | "rootColors": [ "#123456",  | "coloring.settings.rootColors" has 2 colors, but 1 are needed
            "inverted": false                    | "inverted": 0               | "coloring.otherSettings.grayscale.inverted"
            """)
    void saysWhatIsWrong(String valid, String broken, String message) {
        String text = codec.write(scene(List.of(new Root(1, 2))));
        assertTrue(text.contains(valid), text);
        assertMessage(message, text.replace(valid, broken));
    }

    /** Written by the app before there were other color models than "by-root", which had no settings but the colors. */
    @Test
    void opensScenesFromBeforeColorModels() throws Exception {
        String text = """
                {
                  "format": "fractal-explorer-scene",
                  "version": 1,
                  "fractal": "newton",
                  "parameters": {
                    "roots": [ { "re": 1.0, "im": 0.0 }, { "re": -1.0, "im": 0.5 } ],
                    "a": { "re": 1.0, "im": 0.0 },
                    "epsilon": 1.0E-6
                  },
                  "viewport": { "centerRe": 0.0, "centerIm": 0.0, "height": 4.0 },
                  "frame": "window",
                  "previewQuality": { "iterationLimit": 100, "supersampling": 1, "useFinalQuality": false },
                  "finalQuality": { "iterationLimit": 500, "supersampling": 2 },
                  "outputSize": { "width": 1920, "height": 1080 },
                  "coloring": {
                    "model": "by-root",
                    "settings": { "rootColors": [ "#52a7ff", "#ff52a0" ] }
                  }
                }
                """;
        Coloring expected = Coloring.defaults(NewtonFractal.INSTANCE.colorModels());
        Coloring read = codec.read(text).coloring();
        assertEquals(List.of(0x52A7FF, 0xFF52A0), read.partColors());
        assertEquals(expected, read.withPartColors(List.of()));
        for (ColorModel model : read.models().subList(0, 3)) {
            assertEquals(read, read.withModel(model).withPartColors(List.of(0x52A7FF, 0xFF52A0)).withModel(read.model()),
                    "every model has the colors of the roots");
        }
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
                Coloring.defaults(new Spiral().colorModels()));
        assertEquals(spiral, both.read(both.write(spiral)));
    }

    @Test
    void theOtherSideIsOptional() throws Exception {
        FractalScene one = scene(List.of(new Root(3, 4)));
        assertFalse(codec.write(one).contains("otherSide"));
        SceneCodec both = new SceneCodec(List.of(NewtonFractal.INSTANCE, JuliaFractal.INSTANCE));
        FractalScene two = new FractalScene(one.definition(), one.viewport(), one.frameShape(), one.previewQuality(), true,
                one.finalQuality(), one.outputSize(), one.coloring(), new FractalScene.OtherSide(
                JuliaFractal.of(new JuliaFractal.Parameter(-0.1 - 0.2, 1.0 / 3)), new Viewport(0.1, -1e-17, 1e-9),
                new Quality(777, 2), new Quality(65_535, 4)));
        String text = both.write(two);
        assertEquals(two, both.read(text));
        assertEquals("\"otherSide.parameters.cRe\" must be a number from -1000.0 to 1000.0",
                assertThrows(FileFormatException.class, () -> both.read(text.replace("-0.30000000000000004", "1e4")))
                        .getMessage());
        for (String field : List.of("viewport", "previewQuality", "finalQuality", "fractal")) {
            int last = text.lastIndexOf('"' + field + '"');
            String damaged = text.substring(0, last) + "\"x" + text.substring(last + 1);
            assertThrows(FileFormatException.class, () -> both.read(damaged), field);
        }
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

    /** A second name for the old file still has the old content only if the file was replaced instead of overwritten. */
    @Test
    void neverWritesIntoAnExistingFile(@TempDir Path directory) throws Exception {
        Path file = directory.resolve("scene.json");
        FractalScene first = scene(List.of());
        codec.save(first, file);
        Path old = Files.createLink(directory.resolve("old.json"), file);
        codec.save(scene(List.of(new Root(3, 4))), file);
        assertEquals(first, codec.open(old));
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

    /** Gives every number of a model an unusual value. */
    private static Coloring change(Coloring coloring, ColorModel model) {
        for (Setting<?> setting : model.settings()) {
            if (setting instanceof NumberSetting number) {
                coloring = coloring.with(model, number, number.min() + (number.max() - number.min()) / 3);
            }
        }
        return coloring;
    }

    private static FractalScene scene(List<Root> roots) {
        return new FractalScene(new FractalDefinition<>(NewtonFractal.INSTANCE, new NewtonFormula(roots, 1, 0, 1e-6)),
                Viewport.DEFAULT, FrameShape.MATCH_WINDOW, new Quality(100, 1), false, new Quality(500, 2),
                new ImageSize(1920, 1080), Coloring.defaults(NewtonFractal.INSTANCE.colorModels())
                        .withPartColors(roots.stream().map(root -> 0x4A8FD6).toList()));
    }

    private static final ColorModel PLAIN = new ColorModel() {

        @Override
        public String id() {
            return "plain";
        }

        @Override
        public String displayName() {
            return "Plain";
        }

        @Override
        public List<Channel> channels() {
            return List.of();
        }

        @Override
        public List<Setting<?>> settings() {
            return List.of();
        }

        @Override
        public TileColoring createColoring(SettingValues values, FractalDefinition<?> definition) {
            throw new UnsupportedOperationException();
        }
    };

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

        @Override
        public List<ColorModel> colorModels() {
            return List.of(PLAIN);
        }
    }
}
