package lu.unreal.fractals.scene;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import lu.unreal.fractals.coloring.Coloring;
import lu.unreal.fractals.engine.Viewport;
import lu.unreal.fractals.files.AtomicFiles;
import lu.unreal.fractals.files.TextFiles;
import lu.unreal.fractals.fractal.Fractal;
import lu.unreal.fractals.fractal.FractalDefinition;
import lu.unreal.fractals.json.FileFormatException;
import lu.unreal.fractals.json.JsonFields;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;

/**
 * Writes scenes as JSON and reads them again. Reading either gives a complete and valid scene or fails.
 *
 * <p>Raise {@link #VERSION} when an older version of the app would misunderstand a file. New optional fields do not need
 * that, because unknown fields are ignored.
 */
public final class SceneCodec {

    static final String FORMAT = "fractal-explorer-scene";
    static final int VERSION = 1;
    private static final String OTHER_SIDE = "otherSide";

    private final Gson gson = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    private final List<Fractal<?>> fractals;

    /** @param fractals those that may appear in a scene */
    public SceneCodec(List<Fractal<?>> fractals) {
        this.fractals = List.copyOf(fractals);
    }

    public String write(FractalScene scene) {
        JsonObject preview = DescriptionJson.write(scene.previewQuality());
        preview.addProperty("useFinalQuality", scene.previewAtFinalQuality());
        JsonObject json = new JsonObject();
        json.addProperty("format", FORMAT);
        json.addProperty("version", VERSION);
        DescriptionJson.addDefinition(json, scene.definition());
        json.add("viewport", DescriptionJson.write(scene.viewport()));
        json.addProperty("frame", scene.frameShape().id());
        json.add("previewQuality", preview);
        json.add("finalQuality", DescriptionJson.write(scene.finalQuality()));
        json.add("outputSize", DescriptionJson.write(scene.outputSize()));
        json.add("coloring", DescriptionJson.write(scene.coloring()));
        if (scene.otherSide() != null) {
            json.add(OTHER_SIDE, write(scene.otherSide()));
        }
        return gson.toJson(json) + "\n";
    }

    private static JsonObject write(FractalScene.OtherSide side) {
        JsonObject json = new JsonObject();
        DescriptionJson.addDefinition(json, side.definition());
        json.add("viewport", DescriptionJson.write(side.viewport()));
        json.add("previewQuality", DescriptionJson.write(side.previewQuality()));
        json.add("finalQuality", DescriptionJson.write(side.finalQuality()));
        return json;
    }

    private FractalScene.OtherSide readOtherSide(JsonFields json) throws FileFormatException {
        return new FractalScene.OtherSide(DescriptionJson.readDefinition(json, fractals),
                DescriptionJson.readViewport(json.object("viewport")),
                DescriptionJson.readQuality(json.object("previewQuality")),
                DescriptionJson.readQuality(json.object("finalQuality")));
    }

    public FractalScene read(String text) throws FileFormatException {
        JsonFields json = JsonFields.parse(text);
        if (!json.has("format") || !json.string("format").equals(FORMAT)) {
            throw new FileFormatException("This is not a scene of Unreal Fractals");
        }
        int version = json.integer("version", 1, Integer.MAX_VALUE);
        if (version > VERSION) {
            throw new FileFormatException("The scene was saved by a newer version of the app (format " + version
                    + ", this version knows " + VERSION + ")");
        }
        FractalDefinition<?> definition = DescriptionJson.readDefinition(json, fractals);
        Viewport viewport = DescriptionJson.readViewport(json.object("viewport"));
        String frame = json.string("frame");
        FrameShape shape = FrameShape.byId(frame)
                .orElseThrow(() -> new FileFormatException("\"frame\" has the unknown value \"" + frame + "\""));
        JsonFields preview = json.object("previewQuality");
        Coloring coloring = DescriptionJson.readColoring(json.object("coloring"), definition);
        return new FractalScene(definition, viewport, shape, DescriptionJson.readQuality(preview),
                preview.flag("useFinalQuality"), DescriptionJson.readQuality(json.object("finalQuality")),
                DescriptionJson.readSize(json.object("outputSize")), coloring,
                json.has(OTHER_SIDE) ? readOtherSide(json.object(OTHER_SIDE)) : null);
    }

    /** Replaces the file only after everything was written, so that a failure never damages an existing scene. */
    public void save(FractalScene scene, Path file) throws IOException {
        AtomicFiles.write(file.toAbsolutePath(), true, write(scene).getBytes(StandardCharsets.UTF_8));
    }

    public FractalScene open(Path file) throws IOException, FileFormatException {
        return read(TextFiles.read(file, "a scene"));
    }
}
