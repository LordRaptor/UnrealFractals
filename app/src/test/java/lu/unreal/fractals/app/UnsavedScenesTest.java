package lu.unreal.fractals.app;

import lu.unreal.fractals.app.Dialogs.UnsavedChanges;
import lu.unreal.fractals.fractal.newton.Root;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** What is marked as unsaved, and the one question about it before the app closes. */
@Timeout(30)
class UnsavedScenesTest {

    private static final FractalModule NEWTON = NewtonModule.INSTANCE;
    private static final FractalModule NOVA = NovaModule.INSTANCE;
    private static final FractalModule MANDELBROT = MandelbrotModule.INSTANCE;

    @TempDir
    Path folder;
    private final ExplorerModel model = new ExplorerModel();
    private final NewtonModel newton = new NewtonModel(model);
    private final NovaModel nova = new NovaModel(model);
    private final MandelbrotModel mandelbrot = new MandelbrotModel(model);
    private final FakeDialogs dialogs = new FakeDialogs();
    private final UserSettings settings = UserSettings.temporary(Path.of("renders"));
    private final SceneDocument document = new SceneDocument(model, dialogs, settings);

    private void choose(FractalModule module) {
        model.chooseFractal(module, SceneState.startingWith(module.start()));
    }

    private void change(FractalModule module) {
        choose(module);
        if (module == NEWTON) {
            newton.moveRoot(1, 2, 2);
        } else if (module == NOVA) {
            nova.moveRoot(1, 3, 3);
        } else {
            mandelbrot.moveTo(0.1, 0.2);
        }
    }

    private void changeAll() {
        change(NEWTON);
        change(MANDELBROT);
        change(NOVA);
    }

    private Path save(FractalModule module, String name) {
        choose(module);
        dialogs.file = folder.resolve(name);
        assertTrue(document.saveAs());
        dialogs.calls.clear();
        dialogs.savedFractals.clear();
        return folder.resolve(name);
    }

    /** In the order of the chooser: Newton, Nova, Mandelbrot. */
    private List<String> marks() {
        assertEquals(model.modules().all(), document.filesProperty().get().stream().map(SceneFile::module).toList());
        return document.filesProperty().get().stream().map(SceneFile::mark).toList();
    }

    private String title() {
        return document.titleProperty().get();
    }

    // Marks

    @Test
    void whatWasNotTouchedHasNoMark() {
        assertEquals(List.of("", "", ""), marks());
        model.zoomAt(100, 100, 2);
        assertTrue(title().startsWith("*"));
        assertEquals(List.of("", "", ""), marks(), "a look around is not asked about");
        choose(MANDELBROT);
        model.zoomAt(100, 100, 2);
        assertEquals(List.of("", "", ""), marks());
        model.zoomAt(100, 100, 20);
        assertEquals(List.of("", "", "* not saved yet"), marks());
    }

    @Test
    void marksFollowChangesUndoSaveOpenAndNew() {
        change(NEWTON);
        assertEquals(List.of("* not saved yet", "", ""), marks());
        model.undo();
        assertEquals(List.of("", "", ""), marks());
        model.redo();
        assertEquals(List.of("* not saved yet", "", ""), marks());
        Path file = save(NEWTON, "a.json");
        assertEquals(List.of("a.json", "", ""), marks());
        newton.setFactor(0.9, 0);
        assertEquals(List.of("* a.json", "", ""), marks());
        change(MANDELBROT);
        assertEquals(List.of("* a.json", "", "* not saved yet"), marks());
        model.undo(); // c
        assertEquals(List.of("* a.json", "", ""), marks());
        model.undo(); // the change of the fractal
        model.undo(); // A
        assertEquals(List.of("a.json", "", ""), marks());
        newton.setFactor(0.9, 0);
        dialogs.file = file;
        dialogs.answer = UnsavedChanges.DISCARD;
        document.open();
        assertEquals(List.of("a.json", "", ""), marks());
        newton.setFactor(0.9, 0);
        document.newScene();
        assertEquals(List.of("", "", ""), marks());
        assertEquals("Unreal Fractals", title());
    }

    /** Anything with a file is asked about, also a look around. */
    @Test
    void theViewOfAFileCounts() {
        save(NEWTON, "a.json");
        model.zoomAt(100, 100, 2);
        assertEquals(List.of("* a.json", "", ""), marks());
    }

    @Test
    void aTrialIsAChange() {
        assertTrue(newton.tryArrangement(RootArrangement.START.withPattern(RootPattern.of(RootPattern.Kind.LINE))));
        assertEquals(List.of("* not saved yet", "", ""), marks());
        model.cancelTrial();
        assertEquals(List.of("", "", ""), marks());
    }

    @Test
    void theFileThatAnotherFractalTookOverIsGone() throws Exception {
        Path file = save(NEWTON, "a.json");
        Path other = save(MANDELBROT, "b.json");
        Files.copy(other, file, StandardCopyOption.REPLACE_EXISTING);
        dialogs.file = file;
        document.open();
        assertEquals(List.of("* not saved yet", "", "a.json"), marks());
    }

    /** Every movement of a drag changes the scene, but not what is marked. */
    @Test
    void marksAreOnlyMadeAgainIfTheyChange() {
        change(MANDELBROT);
        change(NEWTON);
        List<SceneFile> before = document.filesProperty().get();
        model.beginGesture();
        for (int i = 0; i < 10; i++) {
            newton.moveRoot(1, i, 3);
            assertSame(before, document.filesProperty().get());
        }
        model.endGesture();
    }

    // Closing

    @Test
    void closesWithoutAQuestionIfThereIsNothingToSave() {
        choose(MANDELBROT);
        choose(NOVA);
        assertTrue(document.mayLeave());
        assertEquals(List.of(), dialogs.calls);
        assertEquals(NOVA, model.module());
    }

    @Test
    void theOnlyChangedFractalHasTheShortQuestion() {
        change(NEWTON);
        choose(MANDELBROT);
        assertFalse(document.mayLeave());
        assertEquals(List.of("unsaved your Newton scene"), dialogs.calls);
        assertEquals(NEWTON, model.module(), "it is shown");

        save(NEWTON, "a.json");
        newton.moveRoot(1, 4, 4);
        choose(MANDELBROT);
        dialogs.answer = UnsavedChanges.SAVE;
        assertTrue(document.mayLeave());
        assertEquals(List.of("unsaved a.json (Newton)"), dialogs.calls);
        assertEquals(List.of("a.json", "", ""), marks());
    }

    @Test
    void severalHaveOneQuestionBeginningWithTheOneBeingShown() {
        changeAll();
        save(MANDELBROT, "m.json");
        change(MANDELBROT);
        mandelbrot.moveTo(0.3, 0.3);
        choose(NOVA);
        SceneState shown = model.state();
        List<String> before = marks();
        assertFalse(document.mayLeave());
        assertEquals(List.of("unsaved [Nova: not saved yet, Newton: not saved yet, Mandelbrot / Julia: m.json]"), dialogs.calls);
        assertEquals(shown, model.state());
        assertEquals(before, marks());

        dialogs.answer = UnsavedChanges.DISCARD;
        assertTrue(document.mayLeave());
        assertEquals(2, dialogs.calls.size());
        assertEquals(shown, model.state());
        assertEquals(before, marks(), "the app can still stay open because of a render");
    }

    @Test
    void savesEverythingThatIsTicked() throws Exception {
        changeAll();
        dialogs.answer = UnsavedChanges.SAVE;
        dialogs.firstFiles.addAll(List.of(folder.resolve("nova.json"), folder.resolve("newton.json")));
        dialogs.file = Files.createDirectory(folder.resolve("sub")).resolve("m.json");
        assertTrue(document.mayLeave());
        assertEquals(List.of("Nova", "Newton", "Mandelbrot / Julia"), dialogs.savedFractals);
        assertEquals(List.of("newton.json", "nova.json", "m.json"), marks());
        assertTrue(Files.readString(folder.resolve("nova.json")).contains("\"nova-map\""));
        assertTrue(Files.readString(folder.resolve("newton.json")).contains("\"newton\""));
        assertTrue(Files.readString(folder.resolve("sub/m.json")).contains("\"mandelbrot\""));
        assertEquals(folder.resolve("sub"), settings.sceneFolder());
        assertEquals(NOVA, model.module(), "as before, if the app stays open because of a render");
        for (String title : List.of("nova.json", "newton.json", "m.json")) {
            choose(title.startsWith("nova") ? NOVA : title.startsWith("newton") ? NEWTON : MANDELBROT);
            assertEquals(title + " - Unreal Fractals", title());
        }
        assertTrue(document.mayLeave());
    }

    @Test
    void whatIsNotTickedStaysUnsaved() {
        changeAll();
        SceneState unticked = model.stateOf(MANDELBROT);
        dialogs.answer = UnsavedChanges.SAVE;
        dialogs.unticked.addAll(List.of(MANDELBROT, NOVA));
        dialogs.file = folder.resolve("newton.json");
        assertTrue(document.mayLeave());
        assertEquals(List.of("newton.json", "* not saved yet", "* not saved yet"), marks());
        assertEquals(unticked, model.stateOf(MANDELBROT));
        assertFalse(Files.exists(folder.resolve("nova.json")));
    }

    /** Nothing has to be asked for these, so there is no reason to show them. */
    @Test
    void scenesWithAFileAreSavedWithoutBeingShown() {
        for (FractalModule module : List.of(NEWTON, MANDELBROT)) {
            change(module);
            save(module, module == NEWTON ? "newton.json" : "m.json");
        }
        choose(NEWTON);
        newton.moveRoot(1, 5, 5);
        choose(MANDELBROT);
        mandelbrot.moveTo(0.3, 0.3);
        choose(NOVA);
        List<FractalModule> seen = new ArrayList<>();
        model.stateProperty().subscribe(state -> seen.add(model.module()));
        dialogs.answer = UnsavedChanges.SAVE;
        assertTrue(document.mayLeave());
        assertEquals(List.of(NOVA), seen);
        assertEquals(List.of("newton.json", "", "m.json"), marks());
        assertEquals("Unreal Fractals", title());
        dialogs.file = folder.resolve("newton.json");
        document.open();
        assertEquals(new Root(5, 5), newton.roots().positions().getFirst());
    }

    @Test
    void aCancelledFileDialogKeepsTheAppOpen() {
        changeAll();
        SceneState last = model.stateOf(MANDELBROT);
        dialogs.answer = UnsavedChanges.SAVE;
        dialogs.unticked.add(MANDELBROT);
        dialogs.firstFiles.add(folder.resolve("nova.json"));
        dialogs.file = null;
        assertFalse(document.mayLeave());
        assertEquals(List.of("* not saved yet", "nova.json", "* not saved yet"), marks());
        assertEquals(NEWTON, model.module(), "where it stopped");
        assertEquals("*Untitled - Unreal Fractals", title());
        assertEquals(new Root(2, 2), newton.roots().positions().getFirst());
        assertEquals(last, model.stateOf(MANDELBROT));
        assertEquals(folder, settings.sceneFolder());
    }

    @Test
    void failedSavingKeepsTheAppOpen() throws IOException {
        change(NEWTON);
        Path file = save(NEWTON, "newton.json");
        newton.moveRoot(1, 5, 5);
        change(MANDELBROT);
        change(NOVA);
        Files.delete(file);
        Files.createDirectories(file.resolve("in the way"));
        dialogs.answer = UnsavedChanges.SAVE;
        dialogs.file = folder.resolve("nova.json");
        assertFalse(document.mayLeave());
        assertTrue(dialogs.calls.getLast().startsWith("The scene could not be saved: newton.json"), dialogs.calls.toString());
        assertEquals(List.of("* newton.json", "nova.json", "* not saved yet"), marks());
        assertEquals(NEWTON, model.module());
        assertEquals("*newton.json - Unreal Fractals", title());
    }

    /** Also not to one that was only saved a moment ago. */
    @Test
    void twoFractalsNeverShareAFile() throws IOException {
        changeAll();
        dialogs.answer = UnsavedChanges.SAVE;
        dialogs.unticked.add(MANDELBROT);
        dialogs.firstFiles.addAll(List.of(folder.resolve("a.json"), folder.resolve("a.json")));
        dialogs.file = null;
        assertFalse(document.mayLeave());
        assertTrue(dialogs.calls.stream().anyMatch(call -> call.contains("This file is your Nova scene")),
                dialogs.calls.toString());
        assertTrue(Files.readString(folder.resolve("a.json")).contains("\"nova-map\""));
        assertEquals(List.of("* not saved yet", "a.json", "* not saved yet"), marks());
    }

    // Undo after the question

    /** Every state from here on with undo, and back with redo. Ends where it began. */
    private List<SceneState> history() {
        List<SceneState> states = new ArrayList<>();
        int undone = 0;
        for (; model.canUndoProperty().get(); undone++) {
            model.undo();
            states.add(model.state());
        }
        for (int i = 0; i < undone; i++) {
            model.redo();
            states.add(model.state());
        }
        int redone = 0;
        for (; model.canRedoProperty().get(); redone++) {
            model.redo();
            states.add(model.state());
        }
        for (int i = 0; i < redone; i++) {
            model.undo();
        }
        return states;
    }

    /** Whether everything, one or nothing is saved, and also if the app stays open because of a render. */
    @Test
    void askingLeavesUndoAndRedoAsTheyAre() {
        changeAll();
        nova.moveRoot(1, 4, 4);
        model.undo();
        List<SceneState> before = history();
        SceneState shown = model.state();
        for (UnsavedChanges answer : List.of(UnsavedChanges.CANCEL, UnsavedChanges.DISCARD, UnsavedChanges.SAVE)) {
            dialogs.answer = answer;
            dialogs.firstFiles.addAll(List.of(folder.resolve("nova.json"), folder.resolve("newton.json")));
            dialogs.file = folder.resolve("m.json");
            assertEquals(answer != UnsavedChanges.CANCEL, document.mayLeave());
            assertEquals(shown, model.state());
            assertTrue(model.canRedoProperty().get());
            assertEquals(before, history(), answer.toString());
        }
        assertEquals(List.of("newton.json", "nova.json", "m.json"), marks());
    }

    @Test
    void theShortQuestionAlsoLeavesThemAsTheyAre() {
        change(NEWTON);
        choose(MANDELBROT);
        model.undo();
        model.redo();
        SceneState shown = model.state();
        List<SceneState> before = history();
        dialogs.answer = UnsavedChanges.DISCARD;
        assertTrue(document.mayLeave());
        assertEquals(shown, model.state(), "as before, if the app stays open because of a render");
        assertEquals(before, history());
        dialogs.answer = UnsavedChanges.CANCEL;
        assertFalse(document.mayLeave());
        assertEquals(NEWTON, model.module());
        assertEquals(before.size(), history().size());
    }

    /** The app stays at another fractal than before. */
    @Test
    void undoGoesOnWhereItWasAfterACancelledFileDialog() {
        changeAll();
        nova.moveRoot(1, 4, 4);
        nova.moveRoot(1, 5, 5);
        model.undo();
        dialogs.answer = UnsavedChanges.SAVE;
        dialogs.unticked.add(NOVA);
        dialogs.file = null;
        for (int expected : new int[]{5, 4, 3}) {
            assertFalse(document.mayLeave());
            assertEquals(NEWTON, model.module());
            if (expected == 5) {
                model.redo();
            } else {
                model.undo();
            }
            assertEquals(NOVA, model.module());
            assertEquals(new Root(expected, expected), nova.roots().positions().getFirst());
        }
    }

    @Test
    void goingBackAfterACancelledFileDialogChangesNothing() {
        changeAll();
        nova.moveRoot(1, 4, 4);
        model.undo();
        SceneState last = model.state();
        List<SceneState> before = history();
        dialogs.answer = UnsavedChanges.SAVE;
        dialogs.unticked.add(NOVA);
        dialogs.file = null;
        assertFalse(document.mayLeave());
        assertEquals(NEWTON, model.module());
        Root unchanged = newton.roots().positions().getFirst();
        newton.moveRoot(1, unchanged.re(), unchanged.im());
        assertTrue(model.canRedoProperty().get(), "that was no change");
        choose(NOVA);
        assertEquals(last, model.state());
        assertTrue(model.canRedoProperty().get());
        assertEquals(before, history());
    }

    /** From then on, showing it is a step like choosing it. */
    @Test
    void aChangeAfterACancelledFileDialogCanBeUndone() {
        changeAll();
        SceneState last = model.state();
        dialogs.answer = UnsavedChanges.SAVE;
        dialogs.unticked.add(NOVA);
        dialogs.file = null;
        assertFalse(document.mayLeave());
        assertEquals(NEWTON, model.module());
        SceneState stopped = model.state();
        newton.moveRoot(1, 2, 2);
        model.undo();
        assertEquals(NOVA, model.module(), "it was there already, so this was no change");
        model.redo();
        assertFalse(document.mayLeave());
        newton.moveRoot(1, 6, 6);
        model.undo();
        assertEquals(stopped, model.state());
        model.undo();
        assertEquals(last, model.state());
        model.redo();
        model.redo();
        assertEquals(new Root(6, 6), newton.roots().positions().getFirst());
        assertFalse(model.canRedoProperty().get());
    }

    /** Also what begins with a trial, or with choosing another fractal. */
    @Test
    void everythingElseWorksWhereItStopped() {
        for (int i = 0; i < 2; i++) {
            changeAll();
            SceneState last = model.state();
            dialogs.answer = UnsavedChanges.SAVE;
            dialogs.unticked.add(NOVA);
            dialogs.file = null;
            assertFalse(document.mayLeave());
            SceneState stopped = model.state();
            if (i == 0) {
                assertTrue(newton.tryArrangement(RootArrangement.START.withPattern(RootPattern.of(RootPattern.Kind.LINE))));
                model.cancelTrial();
                assertEquals(stopped, model.state());
            } else {
                choose(MANDELBROT);
                model.undo();
                assertEquals(stopped, model.state());
            }
            model.undo();
            assertEquals(last, model.state());
        }
    }

    @Test
    void aTrialIsAppliedAndSaved() {
        change(MANDELBROT);
        choose(NEWTON);
        assertTrue(newton.tryArrangement(RootArrangement.START.withPattern(RootPattern.of(RootPattern.Kind.LINE))));
        List<Root> arranged = newton.roots().positions();
        assertFalse(document.mayLeave());
        assertEquals(List.of("unsaved [Newton: not saved yet, Mandelbrot / Julia: not saved yet]"), dialogs.calls);
        assertFalse(model.trialProperty().get());
        assertEquals(arranged, newton.roots().positions());
    }
}
