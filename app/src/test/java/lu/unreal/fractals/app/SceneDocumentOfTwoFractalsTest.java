package lu.unreal.fractals.app;

import lu.unreal.fractals.app.Dialogs.UnsavedChanges;
import lu.unreal.fractals.engine.Viewport;
import lu.unreal.fractals.fractal.newton.Root;
import lu.unreal.fractals.scene.ImageSize;
import lu.unreal.fractals.scene.Quality;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/** The files and the questions with Newton fractals and the Mandelbrot set side by side. */
@Timeout(30)
class SceneDocumentOfTwoFractalsTest {

    private static final Viewport DEEP = new Viewport(-0.7436438870371587, 0.13182590420531198, 1e-9);

    @TempDir
    Path folder;
    private final ExplorerModel model = new ExplorerModel();
    private final NewtonModel newton = new NewtonModel(model);
    private final FakeDialogs dialogs = new FakeDialogs();
    private final SceneDocument document = new SceneDocument(model, dialogs, UserSettings.temporary(Path.of("renders")));

    private void choose(FractalModule module) {
        model.chooseFractal(module, SceneState.startingWith(module.start()));
    }

    private void chooseMandelbrot() {
        choose(MandelbrotModule.INSTANCE);
    }

    private void chooseNewton() {
        choose(NewtonModule.INSTANCE);
    }

    private String title() {
        return document.titleProperty().get();
    }

    /** Saves the scene being shown. */
    private Path saveAs(String name) {
        Path file = folder.resolve(name);
        dialogs.file = file;
        assertTrue(document.saveAs());
        dialogs.calls.clear();
        return file;
    }

    // Whether a place is worth a question

    @Test
    void aPlaceInTheMandelbrotSetIsNotThrownAwayWithoutAQuestion() {
        chooseMandelbrot();
        model.setViewport(DEEP);
        assertFalse(document.mayLeave());
        document.newScene();
        assertEquals(List.of("unsaved your Mandelbrot / Julia scene", "unsaved your Mandelbrot / Julia scene"), dialogs.calls);
        assertEquals(DEEP, model.viewport());

        chooseNewton();
        assertFalse(document.mayLeave(), "also while another fractal is shown");
        assertEquals(MandelbrotModule.INSTANCE, model.module());
    }

    @Test
    void asksFromATenfoldZoomOn() {
        chooseMandelbrot();
        model.setViewport(new Viewport(-0.7, 0.1, 0.28));
        assertTrue(document.mayLeave());
        model.setViewport(new Viewport(-0.7, 0.1, 0.27));
        assertFalse(document.mayLeave());
    }

    @Test
    void changedIterationLimitsAreAskedAbout() {
        chooseMandelbrot();
        SceneState start = model.state();
        for (SceneState changed : List.of(start.withPreviewQuality(new Quality(3000, 1)),
                start.withFinalQuality(new Quality(20_000, 2)))) {
            model.setPreviewQuality(changed.previewQuality());
            model.setFinalQuality(changed.finalQuality());
            assertFalse(document.mayLeave());
        }
    }

    @Test
    void peekingAroundIsNotAskedAbout() {
        chooseMandelbrot();
        model.setViewport(new Viewport(0.3, 0.5, 1));
        model.setPreviewQuality(model.state().previewQuality().withSupersampling(3));
        model.setPreviewAtFinalQuality(true);
        model.setOutputSize(new ImageSize(10, 10));
        assertTrue(document.mayLeave());
        document.newScene();
        assertEquals(List.of(), dialogs.calls);
    }

    // Files

    @Test
    void suggestsANamePerFractal() {
        document.saveAs();
        chooseMandelbrot();
        document.saveAs();
        assertEquals(List.of("save in null as newton.json", "save in null as mandelbrot.json"), dialogs.calls);
    }

    @Test
    void doesNotSaveOverTheSceneOfAnotherFractal() throws Exception {
        Path file = saveAs("a.json");
        String before = Files.readString(file);
        chooseMandelbrot();
        model.setViewport(DEEP);
        dialogs.firstFiles.addAll(List.of(file, folder.resolve("x").resolve("..").resolve("a.json")));
        dialogs.file = folder.resolve("b.json");
        assertTrue(document.save());
        assertEquals(5, dialogs.calls.size(), dialogs.calls.toString());
        for (int refusal : new int[]{1, 3}) {
            assertTrue(dialogs.calls.get(refusal).startsWith("The scene could not be saved: a.json"));
            assertTrue(dialogs.calls.get(refusal).contains("Newton"), "whose it is");
        }
        assertEquals(before, Files.readString(file));
        assertEquals("b.json - Unreal Fractals", title());
        chooseNewton();
        assertEquals("a.json - Unreal Fractals", title());
    }

    @Test
    void upperCaseIsTheSameFileOnWindows() {
        assumeTrue(File.separatorChar == '\\');
        saveAs("a.json");
        chooseMandelbrot();
        dialogs.firstFiles.add(folder.resolve("A.JSON"));
        dialogs.file = null;
        assertFalse(document.saveAs());
        assertTrue(dialogs.calls.get(1).contains("Newton"), dialogs.calls.toString());
        assertFalse(document.isModified());
        assertEquals("Unreal Fractals", title());
    }

    /** Another program put a scene of the Mandelbrot set where that of Newton was. */
    @Test
    void openingTheFileOfAnotherFractalTakesItOver() throws Exception {
        Path file = saveAs("a.json");
        chooseMandelbrot();
        Path other = saveAs("b.json");
        Files.copy(other, file, StandardCopyOption.REPLACE_EXISTING);
        String replaced = Files.readString(file);
        dialogs.file = file;
        document.open();
        assertEquals("a.json - Unreal Fractals", title());

        chooseNewton();
        assertEquals("*Untitled - Unreal Fractals", title(), "it is in no file any more");
        assertFalse(document.mayLeave());
        assertEquals("unsaved your Newton scene", dialogs.calls.getLast());
        dialogs.file = null;
        assertFalse(document.save(), "asks for a name");
        assertEquals(replaced, Files.readString(file));
        saveAs("c.json");
        assertTrue(document.mayLeave());
    }

    // Opening

    @Test
    void openingOnlyAsksAboutWhatIsReplaced() {
        chooseMandelbrot();
        Path file = saveAs("m.json");
        chooseNewton();
        newton.moveRoot(1, 2, 2);
        dialogs.file = file;
        document.open();
        assertEquals(MandelbrotModule.INSTANCE, model.module());
        assertEquals(List.of("open in " + folder), dialogs.calls, "the roots are still there");

        model.setViewport(DEEP);
        chooseNewton();
        document.open();
        assertEquals("unsaved m.json (Mandelbrot / Julia)", dialogs.calls.getLast());
        assertEquals(DEEP, model.viewport(), "it is shown, and was kept");
    }

    @Test
    void aFileThatCannotBeReadLeadsToNoQuestion() throws Exception {
        newton.moveRoot(1, 2, 2);
        dialogs.file = Files.writeString(folder.resolve("a.json"), "{}");
        document.open();
        assertEquals(2, dialogs.calls.size(), dialogs.calls.toString());
        assertTrue(dialogs.calls.getLast().startsWith("The scene could not be opened"));
    }

    /** Otherwise the older scene, which was read before the question, would be shown. */
    @Test
    void savingToTheFileThatIsBeingOpenedKeepsTheChanges() {
        saveAs("a.json");
        newton.moveRoot(1, 2, 2);
        dialogs.answer = UnsavedChanges.SAVE;
        document.open();
        assertEquals(new Root(2, 2), newton.roots().positions().getFirst());
        assertFalse(document.isModified());
    }

    // Undo

    @Test
    void aNewSceneOnlyForgetsTheStepsOfItsFractal() {
        newton.removeRoot(1);
        chooseMandelbrot();
        model.setViewport(DEEP);
        dialogs.answer = UnsavedChanges.DISCARD;
        document.newScene();
        assertEquals(new Viewport(-0.6, 0, 2.7), model.viewport());

        model.undo();
        assertEquals(NewtonModule.INSTANCE, model.module());
        assertEquals(2, newton.roots().entries().size());
        model.undo();
        assertEquals(3, newton.roots().entries().size());
        assertFalse(model.canUndoProperty().get());
        assertEquals("Unreal Fractals", title());
        model.redo();
        model.redo();
        assertEquals(MandelbrotModule.INSTANCE, model.module());
        assertEquals(new Viewport(-0.6, 0, 2.7), model.viewport());
        assertFalse(document.isModified());
        assertFalse(model.canRedoProperty().get());
    }

    /** Newton, Mandelbrot, Newton without a change becomes a single step, or undo would seem to do nothing. */
    @Test
    void noStepWithoutAChangeIsLeft() {
        chooseMandelbrot();
        Path file = saveAs("m.json");
        chooseNewton();
        newton.moveRoot(1, 2, 2);
        chooseMandelbrot();
        chooseNewton();
        dialogs.file = file;
        document.open();
        model.undo();
        assertEquals(new Root(2, 2), newton.roots().positions().getFirst());
        model.undo();
        assertEquals(NewtonContent.START, model.content());
        assertFalse(model.canUndoProperty().get());
    }
}
