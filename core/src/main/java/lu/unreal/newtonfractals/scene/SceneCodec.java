package lu.unreal.newtonfractals.scene;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import lu.unreal.newtonfractals.coloring.Coloring;
import lu.unreal.newtonfractals.engine.Viewport;
import lu.unreal.newtonfractals.fractal.Fractal;
import lu.unreal.newtonfractals.fractal.FractalDefinition;
import lu.unreal.newtonfractals.json.FileFormatException;
import lu.unreal.newtonfractals.json.JsonFields;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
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

    /** Real scenes have a few kilobytes. */
    private static final int MAX_FILE_SIZE = 1 << 20;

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
        return gson.toJson(json) + "\n";
    }

    public FractalScene read(String text) throws FileFormatException {
        JsonFields json = JsonFields.parse(text);
        if (!json.has("format") || !json.string("format").equals(FORMAT)) {
            throw new FileFormatException("This is not a scene of the Fractal Explorer");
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
                DescriptionJson.readSize(json.object("outputSize")), coloring);
    }

    /** Replaces the file only after everything was written, so that a failure never damages an existing scene. */
    public void save(FractalScene scene, Path file) throws IOException {
        Path target = file.toAbsolutePath();
        Path temporary = Files.createTempFile(target.getParent(), "scene", ".tmp");
        try {
            try (FileChannel out = FileChannel.open(temporary, StandardOpenOption.WRITE)) {
                ByteBuffer content = StandardCharsets.UTF_8.encode(write(scene));
                while (content.hasRemaining()) {
                    out.write(content);
                }
                out.force(true); // or else a power failure after the move could leave an empty file
            }
            try {
                Files.move(temporary, target, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(temporary, target, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    public FractalScene open(Path file) throws IOException, FileFormatException {
        byte[] content;
        try (InputStream in = Files.newInputStream(file)) {
            content = in.readNBytes(MAX_FILE_SIZE + 1);
        }
        if (content.length > MAX_FILE_SIZE) {
            throw new FileFormatException("The file is too large to be a scene");
        }
        try {
            return read(StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(content)).toString());
        } catch (CharacterCodingException e) {
            throw new FileFormatException("The file is damaged or not a JSON file");
        }
    }
}
