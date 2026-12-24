package lu.unreal.newtonfractals.app;

import lu.unreal.newtonfractals.app.StoredRenders.ColorChoice;
import lu.unreal.newtonfractals.app.StoredRenders.Entry;
import lu.unreal.newtonfractals.coloring.Coloring;
import lu.unreal.newtonfractals.fractal.newton.NewtonFractal;
import lu.unreal.newtonfractals.fractal.newton.Root;
import lu.unreal.newtonfractals.scene.ImageSize;
import lu.unreal.newtonfractals.storage.StoredRender;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.List;
import java.util.OptionalInt;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StoredRendersTest {

    @TempDir
    Path base;
    private final StoredRenders renders =
            new StoredRenders(new Background(Runnable::run, Runnable::run), FractalModules.OF_THE_APP);

    private Path create(String name, int age, int rootColor) throws Exception {
        ExplorerModel model = new ExplorerModel();
        model.setOutputSize(new ImageSize(600, 400));
        new NewtonModel(model).setRootColor(1, rootColor);
        StoredRender render = StoredRender.create(base.resolve(name), model.state().renderSettings(OptionalInt.of(300)),
                model.state().coloringWithParts());
        Files.setLastModifiedTime(render.directory().resolve("render.json"), FileTime.fromMillis(1_000_000_000L - age * 10_000L));
        return render.directory();
    }

    private List<String> names() {
        return renders.entries().stream().map(Entry::name).toList();
    }

    @Test
    void listsTheNewestFirstAndIgnoresEverythingElse() throws Exception {
        create("old", 3, 0);
        create("new", 1, 0);
        create("middle", 2, 0);
        Files.createDirectory(base.resolve("photos"));
        Files.writeString(base.resolve("file.txt"), "");
        renders.search(base);
        assertEquals(List.of("new", "middle", "old"), names());
        assertEquals("", renders.messageProperty().get());

        renders.search(base.resolve("old")); // the folder of a render itself
        assertEquals(List.of("old", "new", "middle"), names());
        assertEquals(base, renders.folderProperty().get());
    }

    @Test
    void saysIfThereIsNothing() {
        renders.search(base.resolve("missing"));
        assertEquals("There are no renders in this folder yet.", renders.messageProperty().get());
    }

    @Test
    void showsRendersThatCannotBeUsed() throws Exception {
        Files.writeString(create("broken", 1, 0).resolve("render.json"), "{");
        Files.writeString(create("colorless", 2, 0).resolve("coloring.json"), "{");
        renders.search(base);
        Entry broken = renders.entries().stream().filter(entry -> entry.name().equals("broken")).findFirst().orElseThrow();
        assertNull(broken.render());
        assertEquals("Cannot be used", broken.state());
        assertTrue(renders.describe(broken).contains("damaged"), renders.describe(broken));
        Entry colorless = renders.entries().stream().filter(entry -> entry != broken).findFirst().orElseThrow();
        assertEquals("0% calculated", colorless.state());
        assertTrue(colorless.problem().contains("default colors"));
        assertEquals(NewtonFractal.INSTANCE.colorModels().getFirst(), colorless.coloring().model());
    }

    @Test
    void saysThatARenderIsWriteProtected() throws Exception {
        File lock = create("a", 1, 0).resolve("render.lock").toFile();
        assertTrue(lock.setWritable(false));
        renders.search(base);
        assertTrue(lock.setWritable(true)); // or it could not be deleted
        Entry entry = renders.entries().getFirst();
        assertFalse(entry.writable());
        assertTrue(renders.describe(entry).contains("write-protected"));
        renders.search(base);
        assertTrue(renders.entries().getFirst().writable());
    }

    @Test
    void anOlderSearchIsForgotten() throws Exception {
        create("a", 1, 0);
        ManualUi ui = new ManualUi();
        StoredRenders slow = new StoredRenders(new Background(Runnable::run, ui), FractalModules.OF_THE_APP);
        slow.search(base);
        slow.search(base.resolve("missing"));
        ui.runUntil("the search has ended", () -> slow.messageProperty().get().startsWith("There are no"));
        assertEquals(List.of(), slow.entries());
    }

    @Test
    void describesTheRender() throws Exception {
        create("a", 1, 0);
        renders.search(base);
        String text = renders.describe(renders.entries().getFirst());
        for (String part : List.of("0 of 6 tiles", "600 × 400 pixels", "5.1 × 3.4 cm at 300 DPI", "500 iterations", "3 roots",
                "A = 1", "height 4", "No image yet")) {
            assertTrue(text.contains(part), part + " in " + text);
        }
    }

    @Test
    void offersTheSavedColorsThoseOfTheExplorerAndAllModels() throws Exception {
        create("a", 1, 0x123456);
        renders.search(base);
        Entry entry = renders.entries().getFirst();
        ExplorerModel explorer = new ExplorerModel();
        new NewtonModel(explorer).setRootColor(1, 0xABCDEF);
        explorer.setColorModel(explorer.coloring().models().get(1));
        List<ColorChoice> choices = StoredRenders.colorChoices(entry, explorer.state());
        assertEquals(List.of("As saved: By root", "As in the explorer: Classic Periodic", "Classic Periodic",
                "Classic Smooth", "Grayscale"), choices.stream().map(ColorChoice::label).toList());
        assertEquals(0x123456, choices.getFirst().coloring().partColors().getFirst());
        assertEquals(0xABCDEF, choices.get(1).coloring().partColors().getFirst());

        new NewtonModel(explorer).addRoot(new Root(2, 2)); // now the colors of its roots do not fit
        Coloring adapted = StoredRenders.colorChoices(entry, explorer.state()).get(1).coloring();
        assertEquals(entry.coloring().partColors(), adapted.partColors());
        assertNotEquals(entry.coloring().model(), adapted.model());
    }
}
