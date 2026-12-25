package lu.unreal.fractals.app;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.geometry.Dimension2D;
import lu.unreal.fractals.files.AtomicFiles;
import lu.unreal.fractals.files.TextFiles;
import lu.unreal.fractals.fractal.Fractal;
import lu.unreal.fractals.json.FileFormatException;
import lu.unreal.fractals.json.JsonFields;
import lu.unreal.fractals.scene.DescriptionJson;
import lu.unreal.fractals.scene.ImageSize;
import lu.unreal.fractals.scene.Quality;
import lu.unreal.fractals.storage.RenderSettings;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * What the app remembers until the next start. Whatever is missing or damaged in the file has its default; the settings
 * are not worth an error message.
 */
final class UserSettings implements AutoCloseable {

    static final int DEFAULT_DPI = 300;

    /**
     * Sections that came after the first version and are folded until the user unfolds them. The settings of older versions do not
     * mention them, so it is the unfolded ones that are written.
     */
    private static final Set<String> FOLDED_AT_FIRST = Set.of("nova-factor", "nova-polynomial", "newton-map");

    private static final double MAX_WINDOW_SIDE = 100_000;
    /** The only fractal of older versions, which saved a single quality for the final render. */
    private static final String FIRST_FRACTAL = "newton";
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    /** Null if nothing is to be saved. */
    private final Path file;
    /** Writes one file after the other. */
    private final ExecutorService writer = Executors.newSingleThreadExecutor(
            Thread.ofPlatform().name("settings").daemon().factory());

    private Path sceneFolder;
    private Path renderFolder;
    private PrintSize.Unit sizeUnit = PrintSize.Unit.PIXELS;
    private int dpi = DEFAULT_DPI;
    private ImageSize outputSize = SceneState.DEFAULT_OUTPUT_SIZE;
    /** By the id of the fractal. Those without an entry have their default. */
    private final Map<String, Quality> finalQualities = new HashMap<>();
    private final ObjectProperty<Notation> notation = new SimpleObjectProperty<>(Notation.CARTESIAN);
    private Dimension2D window;
    private boolean maximized;
    private Set<String> foldedSections = Set.of("viewport", "preview-quality", "polynomial", "final-render");
    /** Of those {@link #FOLDED_AT_FIRST}. */
    private Set<String> unfoldedSections = Set.of();

    private UserSettings(Path file, Path renderFolder) {
        this.file = file;
        this.renderFolder = renderFolder;
    }

    /** Settings that are forgotten at the end, for tests and tools. */
    static UserSettings temporary(Path renderFolder) {
        return new UserSettings(null, renderFolder);
    }

    /** @param defaultRenderFolder where renders go until the user chooses another folder */
    static UserSettings load(Path file, Path defaultRenderFolder) {
        UserSettings settings = new UserSettings(file, defaultRenderFolder);
        try {
            settings.read(JsonFields.parse(TextFiles.read(file, "settings")));
        } catch (IOException | FileFormatException e) {
            // the first start, or a damaged file that is replaced at the end
        }
        return settings;
    }

    /** Reads one setting, or fails and leaves the default. */
    @FunctionalInterface
    private interface Reader {
        void read() throws FileFormatException;
    }

    private void read(JsonFields json) {
        List<Reader> readers = List.of(
                () -> sceneFolder = folder(json, "sceneFolder"),
                () -> renderFolder = folder(json, "renderFolder"),
                () -> sizeUnit = PrintSize.Unit.valueOf(json.string("sizeUnit")),
                () -> dpi = json.integer("dpi", 1, RenderSettings.MAX_DPI),
                () -> outputSize = DescriptionJson.readSize(json.object("outputSize")),
                () -> finalQualities.put(FIRST_FRACTAL, DescriptionJson.readQuality(json.object("finalQuality"))),
                () -> readFinalQualities(json.object("finalQualities")),
                () -> notation.set(Notation.valueOf(json.string("notation"))),
                () -> window = new Dimension2D(json.object("window").number("width", 1, MAX_WINDOW_SIDE),
                        json.object("window").number("height", 1, MAX_WINDOW_SIDE)),
                () -> maximized = json.object("window").flag("maximized"),
                () -> foldedSections = Set.copyOf(json.strings("foldedSections")),
                () -> unfoldedSections = Set.copyOf(json.strings("unfoldedSections")));
        readers.forEach(UserSettings::read);
    }

    private void readFinalQualities(JsonFields json) {
        for (String fractal : json.names()) {
            read(() -> finalQualities.put(fractal, DescriptionJson.readQuality(json.object(fractal))));
        }
    }

    private static void read(Reader reader) {
        try {
            reader.read();
        } catch (FileFormatException | IllegalArgumentException e) {
            // keeps the default
        }
    }

    private static Path folder(JsonFields json, String name) throws FileFormatException {
        Path folder = Path.of(json.string(name));
        if (!folder.isAbsolute()) {
            throw json.problem(name, "must be a complete path");
        }
        return folder;
    }

    private String write() {
        JsonObject json = new JsonObject();
        if (sceneFolder != null) {
            json.addProperty("sceneFolder", sceneFolder.toString());
        }
        json.addProperty("renderFolder", renderFolder.toString());
        json.addProperty("sizeUnit", sizeUnit.name());
        json.addProperty("dpi", dpi);
        json.add("outputSize", DescriptionJson.write(outputSize));
        JsonObject qualities = new JsonObject();
        new TreeMap<>(finalQualities).forEach((fractal, quality) -> qualities.add(fractal, DescriptionJson.write(quality)));
        json.add("finalQualities", qualities);
        json.addProperty("notation", notation().name());
        if (window != null) {
            JsonObject size = new JsonObject();
            size.addProperty("width", window.getWidth());
            size.addProperty("height", window.getHeight());
            size.addProperty("maximized", maximized);
            json.add("window", size);
        }
        JsonArray folded = new JsonArray();
        new TreeSet<>(foldedSections).forEach(folded::add);
        json.add("foldedSections", folded);
        JsonArray unfolded = new JsonArray();
        new TreeSet<>(unfoldedSections).forEach(unfolded::add);
        json.add("unfoldedSections", unfolded);
        return GSON.toJson(json) + "\n";
    }

    /** Writes the file in the background. */
    void save() {
        if (file == null) {
            return;
        }
        byte[] content = write().getBytes(StandardCharsets.UTF_8);
        writer.execute(() -> {
            try {
                Files.createDirectories(file.getParent());
                AtomicFiles.write(file, true, content);
            } catch (IOException e) {
                // the next start has older settings
            }
        });
    }

    /** Waits until everything is written. */
    @Override
    public void close() {
        writer.close();
    }

    /** Where the last scene was opened or saved, or null. */
    Path sceneFolder() {
        return sceneFolder;
    }

    void setSceneFolder(Path folder) {
        sceneFolder = folder;
    }

    /** Contains a folder for each render. Does not have to exist. */
    Path renderFolder() {
        return renderFolder;
    }

    void setRenderFolder(Path folder) {
        renderFolder = folder;
    }

    PrintSize.Unit sizeUnit() {
        return sizeUnit;
    }

    void setSizeUnit(PrintSize.Unit unit) {
        sizeUnit = unit;
    }

    int dpi() {
        return dpi;
    }

    void setDpi(int newDpi) {
        dpi = newDpi;
    }

    /** A scene that starts with this content, and with what was last used for a final render. */
    SceneState newScene(FractalContent content) {
        SceneState scene = SceneState.startingWith(content).withOutputSize(outputSize)
                .withFinalQuality(finalQuality(content.definition().fractal()));
        FractalContent.OtherSide other = content.otherSide();
        return other == null ? scene : scene.withOtherSide(new SceneState.Qualities(scene.otherSide().preview(),
                finalQuality(other.definition().fractal())));
    }

    /** What new scenes start with, as is the {@link #finalQuality}. */
    ImageSize outputSize() {
        return outputSize;
    }

    /** Each fractal has its own, because one needs many more iterations than another. */
    Quality finalQuality(Fractal<?> fractal) {
        return finalQualities.getOrDefault(fractal.id(), SceneState.defaultFinalQuality(fractal));
    }

    void setFinalRender(Fractal<?> fractal, ImageSize size, Quality quality) {
        outputSize = size;
        finalQualities.put(fractal.id(), quality);
    }

    /** How the positions of roots are shown and typed. The same for every fractal that has some. */
    ObjectProperty<Notation> notationProperty() {
        return notation;
    }

    Notation notation() {
        return notation.get();
    }

    /** The size of the window while it is not maximized. Null if it is not known. */
    Dimension2D window() {
        return window;
    }

    boolean maximized() {
        return maximized;
    }

    void setWindow(Dimension2D size, boolean isMaximized) {
        window = size;
        maximized = isMaximized;
    }

    /** Ids of the sections in the sidebar that only show their title, without those {@link #FOLDED_AT_FIRST}. */
    Set<String> foldedSections() {
        return foldedSections;
    }

    /** Whether a section in the sidebar only shows its title. */
    boolean isFolded(String section) {
        return FOLDED_AT_FIRST.contains(section) ? !unfoldedSections.contains(section) : foldedSections.contains(section);
    }

    void setFolded(String section, boolean folded) {
        if (FOLDED_AT_FIRST.contains(section)) {
            unfoldedSections = changed(unfoldedSections, section, !folded);
        } else {
            foldedSections = changed(foldedSections, section, folded);
        }
    }

    private static Set<String> changed(Set<String> sections, String section, boolean contained) {
        Set<String> changed = new TreeSet<>(sections);
        if (contained) {
            changed.add(section);
        } else {
            changed.remove(section);
        }
        return Set.copyOf(changed);
    }
}
