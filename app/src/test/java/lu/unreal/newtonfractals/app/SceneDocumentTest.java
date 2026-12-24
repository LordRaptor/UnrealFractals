package lu.unreal.newtonfractals.app;

import lu.unreal.newtonfractals.app.Dialogs.UnsavedChanges;
import lu.unreal.newtonfractals.coloring.ColorModel;
import lu.unreal.newtonfractals.coloring.ColorSetting;
import lu.unreal.newtonfractals.engine.Viewport;
import lu.unreal.newtonfractals.fractal.newton.Root;
import lu.unreal.newtonfractals.scene.FrameShape;
import lu.unreal.newtonfractals.scene.ImageSize;
import lu.unreal.newtonfractals.scene.Quality;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SceneDocumentTest {

    @TempDir
    Path folder;
    private final ExplorerModel model = new ExplorerModel();
    private final NewtonModel newton = new NewtonModel(model);
    private final FakeDialogs dialogs = new FakeDialogs();
    private final SceneDocument document = new SceneDocument(model, dialogs, UserSettings.temporary(Path.of("renders")));

    private String title() {
        return document.titleProperty().get();
    }

    @Test
    void aSavedSceneOpensExactlyAsItWas() {
        newton.removeRoot(2);
        newton.addRoot(new Root(0.1 + 0.2, -1.0 / 3));
        newton.setRootColor(1, 0x00FF7F);
        newton.setFactor(0.9, -0.1);
        newton.setEpsilon(1e-7);
        model.setViewport(new Viewport(0.1, 0.2, 0.3));
        model.setFrameShape(FrameShape.OUTPUT_SIZE);
        model.setOutputSize(new ImageSize(1000, 700));
        model.setPreviewQuality(new Quality(222, 3));
        model.setFinalQuality(new Quality(3333, 4));
        model.setPreviewAtFinalQuality(true);
        ColorModel byRoot = model.coloring().model();
        ColorSetting undefined = (ColorSetting) byRoot.settings().getLast();
        model.setColorSetting(byRoot, undefined, 0x445566);
        model.setColorModel(model.coloring().models().get(1));
        SceneState before = model.state();
        dialogs.file = folder.resolve("mine.json");
        assertTrue(document.save());
        dialogs.answer = UnsavedChanges.DISCARD;
        document.newScene();
        assertEquals(SceneState.startingWith(NewtonContent.START), model.state());
        assertEquals("Fractal Explorer", title());

        document.open();
        SceneState after = model.state();
        assertEquals(before.toScene(), after.toScene());
        assertEquals(before.design().coloring(), after.design().coloring());
        assertEquals(0x445566, model.coloring().values(byRoot).get(undefined));
        assertEquals(before.coloringWithParts().partColors(), after.coloringWithParts().partColors());
        assertEquals("mine.json - Fractal Explorer", title());
        assertFalse(document.isModified());
        assertFalse(model.canUndoProperty().get());
    }

    @Test
    void theTitleShowsUnsavedChanges() {
        assertEquals("Fractal Explorer", title());
        newton.moveRoot(1, 2, 2);
        assertEquals("*Untitled - Fractal Explorer", title());
        model.undo();
        assertEquals("Fractal Explorer", title());
        newton.setEpsilon(1e-5);
        dialogs.file = folder.resolve("a.json");
        document.save();
        assertEquals("a.json - Fractal Explorer", title());
        newton.setEpsilon(1e-4);
        assertEquals("*a.json - Fractal Explorer", title());
    }

    @Test
    void saveUsesTheSameFileAndSaveAsAsksAgain() {
        dialogs.file = folder.resolve("a.json");
        document.save();
        newton.moveRoot(1, 2, 2);
        assertTrue(document.save());
        assertEquals(List.of("save in null as newton.json"), dialogs.calls);
        dialogs.file = folder.resolve("b.json");
        document.saveAs();
        assertEquals("save in " + folder.toAbsolutePath() + " as a.json", dialogs.calls.getLast());
        assertEquals("b.json - Fractal Explorer", title());
        dialogs.file = null;
        assertFalse(document.saveAs());
        assertEquals("b.json - Fractal Explorer", title());
    }

    @Test
    void asksBeforeDiscardingChanges() {
        assertTrue(document.mayDiscard());
        document.newScene();
        assertEquals(List.of(), dialogs.calls, "nothing to lose yet");

        newton.moveRoot(1, 2, 2);
        SceneState changed = model.state();
        document.newScene();
        assertFalse(document.mayDiscard());
        assertEquals(List.of("unsaved Untitled", "unsaved Untitled"), dialogs.calls);
        assertEquals(changed, model.state());

        dialogs.file = folder.resolve("other.json");
        ExplorerModel other = new ExplorerModel();
        new SceneDocument(other, dialogs, UserSettings.temporary(Path.of("renders"))).save();
        document.open();
        assertEquals("unsaved Untitled", dialogs.calls.getLast());
        assertEquals(changed, model.state());
        dialogs.file = null;

        dialogs.answer = UnsavedChanges.SAVE; // but then no file is chosen
        document.newScene();
        assertEquals(changed, model.state());
        dialogs.file = folder.resolve("a.json");
        document.newScene();
        assertTrue(Files.exists(dialogs.file));
        assertEquals("Fractal Explorer", title());
    }

    @Test
    void lookingAroundInTheStartingSceneIsNotWorthAQuestion() {
        model.setViewport(new Viewport(1, 2, 0.5));
        model.setPreviewQuality(new Quality(222, 3));
        model.setFinalQuality(new Quality(3333, 4));
        model.setOutputSize(new ImageSize(10, 10));
        model.setPreviewAtFinalQuality(true);
        assertTrue(document.isModified(), "it can still be saved");
        assertTrue(document.mayLeave());
        document.newScene();
        assertEquals(List.of(), dialogs.calls);
        assertEquals(Viewport.DEFAULT, model.viewport());
    }

    @Test
    void everyOtherChangeOfTheStartingSceneIsAskedAbout() {
        List<Runnable> changes = List.of(() -> newton.moveRoot(1, 2, 2), () -> newton.setRootColor(1, 0x123456),
                () -> newton.setFactor(0.9, 0), () -> newton.setEpsilon(1e-5),
                () -> model.setColorModel(model.coloring().models().get(1)),
                () -> model.setFrameShape(FrameShape.SQUARE));
        for (Runnable change : changes) {
            model.load(SceneState.startingWith(NewtonContent.START));
            model.zoomAt(1, 1, 2);
            dialogs.calls.clear();
            change.run();
            assertFalse(document.mayLeave());
            assertEquals(List.of("unsaved Untitled"), dialogs.calls);
        }
    }

    @Test
    void aSceneWithAFileIsAskedAboutAfterAnyChange() {
        dialogs.file = folder.resolve("a.json");
        document.save();
        assertTrue(document.mayLeave());
        model.zoomAt(1, 1, 2);
        assertFalse(document.mayLeave());
        assertEquals("unsaved a.json", dialogs.calls.getLast());
    }

    /** The dialog receives the release of the mouse button, so the drag would never end. */
    @Test
    void aQuestionEndsADrag() {
        List<Runnable> questions = List.of(document::open, document::saveAs, document::newScene);
        for (Runnable question : questions) {
            newton.moveRoot(1, 1, 1);
            model.beginGesture();
            newton.moveRoot(1, 2, 2);
            question.run();
            assertFalse(model.gestureProperty().get());
            model.undo();
            assertEquals(new Root(1, 1), newton.roots().positions().getFirst());
        }
    }

    @Test
    void aDamagedFileChangesNothing() throws Exception {
        dialogs.file = folder.resolve("a.json");
        document.save();
        String text = Files.readString(dialogs.file);
        String start = text.replaceFirst("\"rootColors\": \\[\\s*\"#\\w+\",", "\"rootColors\": [");
        assertFalse(start.equals(text));
        newton.moveRoot(1, 2, 2);
        SceneState state = model.state();
        dialogs.answer = UnsavedChanges.DISCARD;
        for (String broken : new String[]{"", "{}", text.replace("\"newton\"", "\"other\""), text.replace("by-root", "x"),
                start}) {
            Files.writeString(dialogs.file, broken);
            document.open();
            assertTrue(dialogs.calls.getLast().startsWith("The scene could not be opened: a.json"), dialogs.calls.getLast());
            assertEquals(state, model.state());
            assertTrue(model.canUndoProperty().get());
            assertEquals("*a.json - Fractal Explorer", title());
        }
        dialogs.file = folder.resolve("missing.json");
        document.open();
        assertTrue(dialogs.calls.getLast().endsWith("does not exist."));
        assertEquals(state, model.state());
    }

    @Test
    void aFailureToSaveIsReportedAndKeepsTheMarker() {
        newton.moveRoot(1, 2, 2);
        dialogs.file = folder.resolve("missing").resolve("a.json");
        assertFalse(document.save());
        assertTrue(dialogs.calls.getLast().startsWith("The scene could not be saved"));
        assertEquals("*Untitled - Fractal Explorer", title());
        dialogs.answer = UnsavedChanges.SAVE;
        assertFalse(document.mayDiscard(), "the window must stay open");
    }
}
