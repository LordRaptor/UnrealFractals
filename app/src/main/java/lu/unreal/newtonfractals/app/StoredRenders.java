package lu.unreal.newtonfractals.app;

import javafx.beans.property.ReadOnlyObjectProperty;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.beans.property.ReadOnlyStringProperty;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import lu.unreal.newtonfractals.coloring.ColorModel;
import lu.unreal.newtonfractals.coloring.Coloring;
import lu.unreal.newtonfractals.engine.Cancellation;
import lu.unreal.newtonfractals.fractal.Fractal;
import lu.unreal.newtonfractals.fractal.newton.NewtonFormula;
import lu.unreal.newtonfractals.storage.RenderSettings;
import lu.unreal.newtonfractals.storage.StorageException;
import lu.unreal.newtonfractals.storage.StoredRender;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.stream.Stream;

/** Finds the renders in a folder, one after the other in the background. */
final class StoredRenders {

    /**
     * A folder with a render.
     *
     * @param render   null if it cannot be used
     * @param coloring the colors saved with it, or the default ones if those cannot be read; null without a render
     * @param images   names of the images that were already written
     * @param writable whether it can be continued or exported
     * @param problem  why it cannot be used, or what is special about it; otherwise an empty text
     */
    record Entry(Path folder, StoredRender render, Coloring coloring, List<String> images, boolean writable,
                 String problem) {

        String name() {
            return folder.getFileName().toString();
        }

        /** In a few words, for the list. */
        String state() {
            if (render == null) {
                return "Cannot be used";
            }
            return render.isComplete() ? "Complete" : render.tilesDone() * 100L / render.tilesTotal() + "% calculated";
        }
    }

    record ColorChoice(String label, Coloring coloring) {
    }

    private final Background background;
    private final List<? extends Fractal<?>> known;
    private final ObservableList<Entry> entries = FXCollections.observableArrayList();
    private final ReadOnlyObjectWrapper<Path> folder = new ReadOnlyObjectWrapper<>();
    private final ReadOnlyStringWrapper message = new ReadOnlyStringWrapper("");
    /** Identifies the newest search, so that the results of older ones are ignored. */
    private volatile Object search;

    StoredRenders(Background background, List<? extends Fractal<?>> known) {
        this.background = background;
        this.known = known;
    }

    ObservableList<Entry> entries() {
        return entries;
    }

    /** The folder that is searched. */
    ReadOnlyObjectProperty<Path> folderProperty() {
        return folder.getReadOnlyProperty();
    }

    /** Says that there is nothing to see, or that the search is not finished. */
    ReadOnlyStringProperty messageProperty() {
        return message.getReadOnlyProperty();
    }

    private record Listing(Path folder, List<Path> renders) {
    }

    /** @param chosen contains renders, or is one itself. Then it comes first, followed by its neighbours */
    void search(Path chosen) {
        Object current = new Object();
        search = current;
        entries.clear();
        folder.set(chosen);
        message.set("Looking for renders...");
        background.run(() -> list(chosen), listing -> {
            if (search == current) {
                folder.set(listing.folder());
                loadNext(listing.renders().iterator(), current);
            }
        }, failure -> {
            if (search == current) {
                message.set("This folder cannot be read.");
            }
        });
    }

    /** Ignores everything that is still to be found. */
    void stop() {
        search = null;
    }

    private static Listing list(Path chosen) throws IOException {
        if (!RenderFolders.isRender(chosen) || chosen.getParent() == null) {
            return new Listing(chosen, RenderFolders.rendersIn(chosen));
        }
        List<Path> renders = new ArrayList<>(RenderFolders.rendersIn(chosen.getParent()));
        renders.remove(chosen);
        renders.addFirst(chosen);
        return new Listing(chosen.getParent(), renders);
    }

    private void loadNext(Iterator<Path> remaining, Object current) {
        if (!remaining.hasNext()) {
            message.set(entries.isEmpty() ? "There are no renders in this folder yet." : "");
            return;
        }
        Path next = remaining.next();
        background.run(() -> load(next, () -> search != current), entry -> {
            if (search == current) {
                entries.add(entry);
                loadNext(remaining, current);
            }
        }, failure -> {
            if (search == current) {
                entries.add(new Entry(next, null, null, List.of(), false, ExportText.describe(failure)));
                loadNext(remaining, current);
            }
        });
    }

    private Entry load(Path folder, Cancellation cancel) throws IOException {
        StoredRender render = StoredRender.open(folder, known, cancel);
        Coloring coloring;
        String problem = "";
        try {
            coloring = render.coloring();
        } catch (StorageException e) {
            coloring = Coloring.defaults(render.settings().definition().fractal().colorModels());
            problem = ExportText.sentence(e.getMessage()) + " The default colors are used instead.";
        }
        boolean writable = render.isWritable();
        if (!writable) {
            problem = (problem + " This folder is write-protected, so the render cannot be continued or exported here. Copy it "
                    + "to another place first.").strip();
        }
        return new Entry(folder, render, coloring, images(render.imageDirectory()), writable, problem);
    }

    private static List<String> images(Path folder) throws IOException {
        if (!Files.isDirectory(folder)) {
            return List.of();
        }
        try (Stream<Path> files = Files.list(folder)) {
            return files.map(file -> file.getFileName().toString()).filter(name -> name.endsWith(".png")).sorted().toList();
        }
    }

    /** The ways to color a render: as saved with it, like the scene in the explorer, or with its settings for another model. */
    static List<ColorChoice> colorChoices(Entry entry, SceneState explorer) {
        List<ColorChoice> choices = new ArrayList<>();
        Coloring saved = entry.coloring();
        choices.add(new ColorChoice("As saved: " + saved.model().displayName(), saved));
        Coloring current = colorsOf(explorer, entry);
        if (current != null) {
            choices.add(new ColorChoice("As in the explorer: " + current.model().displayName(), current));
        }
        for (ColorModel model : saved.models()) {
            if (model != saved.model()) {
                choices.add(new ColorChoice(model.displayName(), saved.withModel(model)));
            }
        }
        return choices;
    }

    /** The colors of the roots only fit if there are as many of them. Null if the render is of another kind of fractal. */
    private static Coloring colorsOf(SceneState explorer, Entry entry) {
        Coloring colors = explorer.coloringWithRoots();
        if (!colors.models().equals(entry.coloring().models())) {
            return null;
        }
        boolean fits = explorer.design().roots().entries().size() == entry.render().settings().definition().coloredParts();
        return fits ? colors : colors.withPartColors(entry.coloring().partColors());
    }

    /** What a render shows and how far it is, in several lines. */
    static String describe(Entry entry) {
        if (entry.render() == null) {
            return entry.problem();
        }
        StoredRender render = entry.render();
        RenderSettings settings = render.settings();
        List<String> lines = new ArrayList<>();
        lines.add(ExportText.tiles(render.tilesDone(), render.tilesTotal()) + " calculated"
                + (render.isComplete() ? ", complete" : ""));
        lines.add(ExportText.size(settings.size()) + " pixels"
                + (settings.dpi().isPresent() ? ", " + ExportText.print(settings.size(), settings.dpi().getAsInt()) : ""));
        lines.add(ExportText.quality(settings.quality()));
        if (settings.definition().parameters() instanceof NewtonFormula formula) {
            int count = formula.roots().size();
            lines.add((count == 1 ? "1 root" : count + " roots") + ", A = "
                    + Numbers.exact(formula.aRe()) + (formula.aIm() == 0 ? "" : (formula.aIm() < 0 ? " - " : " + ")
                    + Numbers.exact(Math.abs(formula.aIm())) + "i"));
        }
        lines.add("Center " + Numbers.complex(settings.viewport().centerRe(), settings.viewport().centerIm(),
                settings.viewport().height() / 1000) + ", height " + Numbers.exact(settings.viewport().height()));
        lines.add(entry.images().isEmpty() ? "No image yet" : "Images: " + String.join(", ", entry.images()));
        if (!entry.problem().isEmpty()) {
            lines.add(entry.problem());
        }
        return String.join("\n", lines);
    }
}
