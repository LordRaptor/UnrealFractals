package lu.unreal.newtonfractals.app;

import lu.unreal.newtonfractals.engine.Cancellation;
import lu.unreal.newtonfractals.fractal.Fractal;
import lu.unreal.newtonfractals.storage.RenderSettings;
import lu.unreal.newtonfractals.storage.StorageException;
import lu.unreal.newtonfractals.storage.StoredRender;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CancellationException;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Decides which folder a render can use. The app is stricter than {@link StoredRender#create}: a render never goes into a
 * folder that contains anything else. All methods access the disk.
 */
final class RenderFolders {

    private static final String RENDER_FILE = "render.json";
    /** All that is left if the app ended while creating a render. */
    private static final Pattern LEFTOVERS = Pattern.compile("render\\.lock|render\\.json\\..+\\.tmp");

    /** What a folder can be used for, given what is to be calculated. */
    enum Use {
        /** Does not exist yet, or is empty. */
        NEW,
        /** Has this render already, but not all of its tiles. */
        CONTINUE,
        /** Has this render already, and only the image has to be written. */
        COMPLETE,
        REFUSED
    }

    /**
     * What was found in a folder.
     *
     * @param render  the existing render for {@link Use#CONTINUE} and {@link Use#COMPLETE}, otherwise null
     * @param problem why it is refused, otherwise null
     */
    record Found(Path folder, Use use, StoredRender render, String problem) {
    }

    /**
     * Where a render is to go.
     *
     * @param base      the folder that contains one folder for each render
     * @param name      of the folder for this render; null to find one
     * @param stem      start of the name to find
     * @param preferred a folder to look at first, in case it already contains the render; may be null
     */
    record Choice(Path base, String name, String stem, Path preferred) {
    }

    private RenderFolders() {
    }

    /**
     * Finds the folder for a render. Without a name, that is the first one that is free or that already contains exactly
     * this render.
     *
     * @throws CancellationException if cancelled while counting the tiles of an existing render
     */
    static Found find(Choice choice, RenderSettings settings, List<? extends Fractal<?>> known, Cancellation cancel) {
        if (choice.name() != null) {
            return look(choice.base().resolve(choice.name()), settings, known, cancel);
        }
        if (choice.preferred() != null && contains(choice.preferred(), settings, known)) {
            return look(choice.preferred(), settings, known, cancel);
        }
        for (int i = 1; ; i++) {
            Path folder = choice.base().resolve(i == 1 ? choice.stem() : choice.stem() + "-" + i);
            if (!Files.exists(folder) || contains(folder, settings, known)) {
                return look(folder, settings, known, cancel);
            }
        }
    }

    private static boolean contains(Path folder, RenderSettings settings, List<? extends Fractal<?>> known) {
        try {
            return Files.exists(folder.resolve(RENDER_FILE))
                    && StoredRender.readSettings(folder, known).calculatesSameAs(settings);
        } catch (StorageException e) {
            return false;
        }
    }

    private static Found look(Path folder, RenderSettings settings, List<? extends Fractal<?>> known, Cancellation cancel) {
        if (!Files.exists(folder)) {
            return new Found(folder, Use.NEW, null, null);
        }
        if (!Files.isDirectory(folder)) {
            return refused(folder, "There already is a file with this name. Choose another name.");
        }
        try {
            if (!Files.exists(folder.resolve(RENDER_FILE))) {
                return isEmpty(folder) ? new Found(folder, Use.NEW, null, null)
                        : refused(folder, "This folder already contains other files. Choose another name, so that nothing gets "
                        + "mixed up.");
            }
            if (!StoredRender.readSettings(folder, known).calculatesSameAs(settings)) {
                return refused(folder, "This folder already contains another render, which will not be changed. Choose another "
                        + "name.");
            }
            StoredRender render = StoredRender.open(folder, known, cancel);
            if (!render.isWritable()) {
                return refused(folder, "This folder already contains this render, but it is write-protected. Choose another name.");
            }
            return new Found(folder, render.isComplete() ? Use.COMPLETE : Use.CONTINUE, render, null);
        } catch (StorageException e) {
            return refused(folder, ExportText.sentence(e.getMessage()) + " Choose another name.");
        } catch (IOException e) {
            return refused(folder, "This folder cannot be read. Choose another one.");
        }
    }

    private static Found refused(Path folder, String problem) {
        return new Found(folder, Use.REFUSED, null, problem);
    }

    private static boolean isEmpty(Path folder) throws IOException {
        try (Stream<Path> files = Files.list(folder)) {
            return files.allMatch(file -> LEFTOVERS.matcher(file.getFileName().toString()).matches());
        }
    }

    static boolean isRender(Path folder) {
        return Files.isRegularFile(folder.resolve(RENDER_FILE));
    }

    /** The folders with renders directly inside this one, the newest first. */
    static List<Path> rendersIn(Path folder) throws IOException {
        if (!Files.isDirectory(folder)) {
            return List.of();
        }
        record Dated(Path folder, long time) {
        }
        try (Stream<Path> files = Files.list(folder)) {
            return files.filter(RenderFolders::isRender)
                    .map(render -> new Dated(render, render.resolve(RENDER_FILE).toFile().lastModified()))
                    .sorted((a, b) -> Long.compare(b.time(), a.time())).map(Dated::folder).toList();
        }
    }
}
