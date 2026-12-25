package lu.unreal.fractals.app;

import lu.unreal.fractals.app.Dialogs.UnsavedChanges;
import lu.unreal.fractals.app.ExplorerModel.Limit;
import lu.unreal.fractals.app.NovaContent.Point;
import lu.unreal.fractals.app.NovaContent.Start;
import lu.unreal.fractals.engine.TileKernel;
import lu.unreal.fractals.engine.Viewport;
import lu.unreal.fractals.fractal.newton.CriticalPoint;
import lu.unreal.fractals.fractal.newton.Root;
import lu.unreal.fractals.scene.Quality;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.OptionalInt;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The rules for the two sides of a Nova fractal, for what it shares with Newton fractals, and for its files. Without a window. */
class NovaSidesTest {

    private static final Viewport MAP = new Viewport(-0.35, 0, 2);
    private static final Viewport PICTURE = new Viewport(1, 0, 5);
    private static final int BLUE = 0x0000FF;

    @TempDir
    Path folder;
    private final ExplorerModel model = new ExplorerModel(FractalModules.OF_THE_APP, NovaContent.START, System::nanoTime);
    private final NovaModel nova = new NovaModel(model);
    private final NewtonModel newton = new NewtonModel(model);
    private final FakeDialogs dialogs = new FakeDialogs();
    private final UserSettings settings = UserSettings.temporary(Path.of("renders"));
    private final SceneDocument document = new SceneDocument(model, dialogs, settings);

    private void choose(FractalModule module) {
        model.chooseFractal(module, settings.newScene(module.start()));
    }

    private void assertC(double re, double im) {
        assertEquals(new Point(re, im), nova.content().c());
    }

    private static List<Integer> colors(RootsModel ofFractal) {
        return ofFractal.roots().colors();
    }

    /** The questions when leaving the app, all answered with "do not save". Afterwards, there is nothing to redo. */
    private List<String> questions() {
        dialogs.calls.clear();
        dialogs.answer = UnsavedChanges.DISCARD;
        SceneState shown = model.state();
        assertTrue(document.mayLeave());
        while (!model.state().equals(shown)) {
            model.undo(); // a question shows its fractal, which is a step of its own
        }
        return List.copyOf(dialogs.calls);
    }

    private void assertAsks(boolean expected, String when) {
        assertEquals(expected ? 1 : 0, questions().size(), when);
    }

    // The link

    @Test
    void movingThePointDoesNotCalculateTheMapAgain() {
        TileKernel kernel = model.previewRequestProperty().get().kernel();
        Object render = model.state().renderSettings(OptionalInt.empty());
        assertTrue(nova.moveTo(-0.25, 0.5));
        assertSame(kernel, model.previewRequestProperty().get().kernel());
        assertEquals(render, model.state().renderSettings(OptionalInt.empty()));
        nova.showOtherSide();
        kernel = model.previewRequestProperty().get().kernel();
        nova.startAt(3, 4);
        assertSame(kernel, model.previewRequestProperty().get().kernel(), "the picture does not depend on the start of the map");
        nova.moveTo(0, 0);
        assertNotEquals(kernel, model.previewRequestProperty().get().kernel());
    }

    @Test
    void bothSidesKeepTheirViewAndQuality() {
        Viewport place = new Viewport(-0.66, 0, 0.05);
        model.setViewport(place);
        model.setPreviewQuality(new Quality(2222, 2));
        nova.showOtherSide();
        assertEquals(PICTURE, model.viewport());
        assertEquals(new Quality(500, 1), model.state().previewQuality());
        model.setPreviewQuality(new Quality(444, 1));
        nova.showOtherSide();
        assertEquals(place, model.viewport());
        assertEquals(new Quality(2222, 2), model.state().previewQuality());
    }

    /** The parts keep their identities, so the selection and the start of the map stay with their root. */
    @Test
    void turningKeepsTheRootsAsTheyAre() {
        nova.removeRoot(1);
        nova.setRootColor(3, BLUE);
        nova.startAtRoot(3);
        nova.selectRoot(3);
        RootList roots = nova.roots();
        nova.showOtherSide();
        assertEquals(roots, nova.roots());
        assertEquals(3, nova.selectedRoot());
        assertEquals(Start.ofRoot(3), nova.content().start());
        nova.moveRoot(3, 2, 2);
        nova.showOtherSide();
        assertEquals(new Root(2, 2), nova.roots().find(3).orElseThrow().position());
        assertEquals(new CriticalPoint(2, 2, true), nova.startPoint());
    }

    @Test
    void undoCoversEverythingThatIsNew() {
        nova.moveTo(-0.5, 0);
        nova.open(-0.25, 0.25);
        nova.setFactor(0.9, 0);
        nova.startAtRoot(2);
        nova.startAt(1, 1);
        nova.setEpsilon(1e-4);
        for (int i = 0; i < 4; i++) {
            model.undo();
        }
        assertFalse(nova.isMapShown());
        assertC(-0.25, 0.25);
        assertEquals(Factor.ONE, nova.factor());
        assertEquals(Start.ofRoot(1), nova.content().start());
        model.undo();
        assertTrue(nova.isMapShown(), "opening the picture of another point is one step");
        assertC(-0.5, 0);
        model.undo();
        assertEquals(NovaContent.START, model.content());
        assertFalse(model.canUndoProperty().get());
        for (int i = 0; i < 6; i++) {
            model.redo();
        }
        assertEquals(Start.at(1, 1), nova.content().start());
        assertEquals(1e-4, nova.epsilon());
    }

    @Test
    void refusesWhatIsOutOfRange() {
        for (boolean isMap : new boolean[]{true, false}) {
            assertFalse(nova.moveTo(2e9, 0));
            assertEquals(Limit.RANGE, model.limitProperty().get());
            assertFalse(nova.open(0, Double.NaN));
            assertFalse(nova.startAt(-2e9, 0));
            assertEquals(isMap, nova.isMapShown());
            assertC(-0.46, 0.03);
            nova.showOtherSide();
        }
    }

    @Test
    void nothingHappensWhileAnotherFractalIsShown() {
        nova.selectRoot(1);
        choose(NewtonModule.INSTANCE);
        SceneState before = model.state();
        nova.moveTo(0, 0);
        nova.open(0, 0);
        nova.showOtherSide();
        nova.startAt(0, 0);
        nova.startAtRoot(2);
        nova.setFactor(2, 0);
        nova.selectRoot(2);
        assertEquals(0, model.selectedPart(), "the roots of both have the same ids");
        newton.selectRoot(2);
        assertEquals(RootList.NONE, nova.selectedRoot());
        nova.removeRoot(2);
        assertEquals(before, model.state());
        assertEquals(NovaContent.START, nova.content());
    }

    // Roots on the map

    /** The plane of the map is that of c, so they are placed in the picture. */
    @Test
    void newRootsArePlacedInThePicture() {
        Viewport picture = new Viewport(100, 50, 1);
        nova.showOtherSide();
        model.setViewport(picture);
        nova.showOtherSide();
        assertTrue(nova.addRootInView());
        assertEquals(new Root(100, 50), nova.roots().positions().getLast());
        assertTrue(nova.addRandomRoots(5, new Random(1)));
        for (Root root : nova.roots().positions().subList(4, 9)) {
            assertEquals(100, root.re(), 1);
            assertEquals(50, root.im(), 0.5);
        }
        assertEquals(MAP, model.viewport());
        model.undo();
        assertEquals(4, nova.roots().entries().size(), "one step");
    }

    @Test
    void theMapStartsAtTheFirstRootIfItsOwnIsGone() {
        nova.startAtRoot(2);
        nova.removeRoot(1);
        assertEquals(Start.ofRoot(2), nova.content().start());
        nova.removeRoot(2);
        assertEquals(Start.ofRoot(3), nova.content().start());
        nova.removeRoot(3);
        assertTrue(nova.content().roots().isEmpty());
        assertEquals("There are no roots, so the image would be empty.", nova.content().whyEmpty());
        nova.showOtherSide();
        nova.addRoot(new Root(5, 5));
        assertEquals(new CriticalPoint(5, 5, true), nova.startPoint());
        for (int i = 0; i < 4; i++) {
            model.undo();
        }
        assertEquals(Start.ofRoot(2), nova.content().start(), "it comes back with the root");
    }

    // From Newton to Nova and back

    @Test
    void rootsColorsAndTheFactorComeAlong() {
        choose(NewtonModule.INSTANCE);
        newton.removeRoot(2);
        newton.addRoot(new Root(0.25, 1.5));
        newton.setRootColor(1, BLUE);
        newton.setFactor(0.9, 0.1);
        newton.setEpsilon(1e-3);
        model.setViewport(new Viewport(0, 0, 0.5));
        model.setPreviewQuality(new Quality(77, 1));
        choose(NovaModule.INSTANCE);
        assertEquals(newton.roots(), nova.roots());
        assertEquals(new Factor(0.9, 0.1), nova.factor());
        assertC(-0.46, 0.03);
        assertEquals(1e-6, nova.epsilon(), "stands for something else here");
        assertEquals(MAP, model.viewport());
        assertEquals(500, model.state().previewQuality().iterationLimit());

        nova.open(0.1, 0.1);
        nova.moveRoot(1, 3, 3);
        nova.setRootColor(3, 0x123456);
        nova.setFactor(1.1, 0);
        choose(NewtonModule.INSTANCE);
        assertEquals(nova.roots(), newton.roots());
        assertEquals(new Factor(1.1, 0), newton.factor());
        assertEquals(1e-3, newton.epsilon());
        assertEquals(new Viewport(0, 0, 0.5), model.viewport());
        choose(NovaModule.INSTANCE);
        assertC(0.1, 0.1);
        assertFalse(nova.isMapShown());
    }

    @Test
    void theMandelbrotSetInBetweenTakesNothingAlong() {
        choose(MandelbrotModule.INSTANCE);
        choose(NewtonModule.INSTANCE);
        newton.moveRoot(1, 3, 3);
        choose(MandelbrotModule.INSTANCE);
        choose(NovaModule.INSTANCE);
        assertEquals(NovaContent.START, nova.content());
    }

    @Test
    void undoAlsoTakesBackWhatCameAlong() {
        choose(NewtonModule.INSTANCE);
        choose(NovaModule.INSTANCE);
        choose(NewtonModule.INSTANCE);
        newton.moveRoot(1, 3, 3);
        choose(NovaModule.INSTANCE);
        assertEquals(new Root(3, 3), nova.roots().positions().getFirst());
        model.undo();
        assertEquals(new Root(3, 3), newton.roots().positions().getFirst());
        assertEquals(new Root(1, 0), nova.roots().positions().getFirst(), "as it was before");
        model.redo();
        assertEquals(new Root(3, 3), nova.roots().positions().getFirst());
        model.undo();
        model.undo();
        model.undo();
        assertEquals(NovaContent.START, model.content());
    }

    /** What came along is still where it came from, so it is only asked about there. */
    @Test
    void whatCameAlongIsNotWorthASecondQuestion() {
        choose(NewtonModule.INSTANCE);
        choose(NovaModule.INSTANCE);
        choose(NewtonModule.INSTANCE);
        assertAsks(false, "nothing was changed");
        newton.moveRoot(1, 3, 3);
        choose(NovaModule.INSTANCE);
        assertAsks(true, "only about the Newton fractal");
        model.undo();
        assertAsks(true, "still only about that");
        model.undo();
        assertAsks(false, "the root is back");
        newton.moveRoot(1, 3, 3);
        choose(NovaModule.INSTANCE);
        nova.moveTo(0, 0);
        assertEquals(List.of("unsaved [Nova: not saved yet, Newton: not saved yet]"), questions(),
                "now there is something in both");
        nova.moveTo(-0.46, 0.03);
        assertAsks(true, "only the Newton fractal is changed again");
    }

    /** The file has other roots than what is shown then. */
    @Test
    void aSavedSceneIsModifiedByWhatComesAlong() throws Exception {
        dialogs.file = folder.resolve("nova.json");
        assertTrue(document.save());
        choose(NewtonModule.INSTANCE);
        newton.moveRoot(1, 3, 3);
        choose(NovaModule.INSTANCE);
        assertTrue(document.isModified());
        assertEquals(List.of("unsaved [Nova: nova.json, Newton: not saved yet]"), questions());
        model.undo();
        assertAsks(true, "it is as in the file again");
    }

    // Nothing is taken over where it would replace something

    /** Seven more than in a new scene, which exist nowhere else. */
    private RootList addOwnRoots(RootsModel ofFractal) {
        assertTrue(ofFractal.addRandomRoots(7, new Random(1)));
        assertEquals(10, ofFractal.roots().entries().size());
        return ofFractal.roots();
    }

    private Path saveAs(String name) {
        dialogs.file = folder.resolve(name);
        assertTrue(document.saveAs());
        return dialogs.file;
    }

    @Test
    void aNewSceneDoesNotReplaceTheRootsOfTheOther() {
        choose(NewtonModule.INSTANCE);
        RootList own = addOwnRoots(newton);
        choose(NovaModule.INSTANCE);
        assertEquals(own, nova.roots());
        document.newScene();
        choose(NewtonModule.INSTANCE);
        assertEquals(own, newton.roots());
        assertTrue(document.isModified());
        assertAsks(true, "the ten roots are not saved");
        choose(NovaModule.INSTANCE);
        assertEquals(own, nova.roots(), "there was nothing in the new scene");
    }

    @Test
    void aFractalThatIsShownForTheFirstTimeDoesNotReplaceThem() {
        RootList own = addOwnRoots(nova);
        choose(MandelbrotModule.INSTANCE);
        choose(NewtonModule.INSTANCE);
        choose(NovaModule.INSTANCE);
        assertEquals(own, nova.roots());
        assertTrue(document.isModified());
        assertAsks(true, "the ten roots are not saved");
        choose(NewtonModule.INSTANCE);
        assertEquals(own, newton.roots(), "there was nothing in it");
    }

    @Test
    void savingDoesNotWriteOtherRootsIntoTheFile() throws Exception {
        addOwnRoots(nova);
        Path file = saveAs("nova.json");
        String saved = Files.readString(file);
        choose(MandelbrotModule.INSTANCE);
        choose(NewtonModule.INSTANCE);
        choose(NovaModule.INSTANCE);
        assertFalse(document.isModified());
        assertTrue(document.save());
        assertEquals(saved, Files.readString(file));
    }

    @Test
    void aFileThatIsOpenedDoesNotReplaceTheRootsOfTheOther() {
        nova.moveRoot(1, 3, 3);
        Path file = saveAs("nova.json");
        document.newScene();
        choose(NewtonModule.INSTANCE);
        RootList own = addOwnRoots(newton);
        choose(NovaModule.INSTANCE);
        dialogs.file = file;
        document.open();
        assertEquals(new Root(3, 3), nova.roots().positions().getFirst());
        choose(NewtonModule.INSTANCE);
        assertEquals(own, newton.roots());
        assertAsks(true, "the ten roots are not saved");
        choose(NovaModule.INSTANCE);
        assertEquals(3, nova.roots().entries().size(), "both stay as they are");
        assertFalse(document.isModified());
    }

    @Test
    void aRenderThatIsOpenedDoesNotReplaceTheRootsOfTheOther() {
        var render = model.state().renderSettings(OptionalInt.empty());
        choose(NewtonModule.INSTANCE);
        RootList own = addOwnRoots(newton);
        choose(NovaModule.INSTANCE);
        assertTrue(document.openRender(render, model.coloring()));
        assertEquals(3, nova.roots().entries().size());
        choose(NewtonModule.INSTANCE);
        assertEquals(own, newton.roots());
    }

    /** Undo leads back to where nothing had been passed on yet, so the roots only exist in the Newton fractal again. */
    @Test
    void afterUndoTheRootsAreNotTakenForThoseThatWerePassedOn() {
        choose(NewtonModule.INSTANCE);
        RootList own = addOwnRoots(newton);
        choose(NovaModule.INSTANCE);
        model.undo();
        choose(MandelbrotModule.INSTANCE);
        choose(NovaModule.INSTANCE);
        nova.removeRoot(1);
        RootList ofNova = nova.roots();
        choose(NewtonModule.INSTANCE);
        assertEquals(own, newton.roots());
        choose(NovaModule.INSTANCE);
        assertEquals(ofNova, nova.roots());
    }

    /** Undo can lead to a step from before a scene was opened, when both still had the roots that are now in the file. */
    @Test
    void undoDoesNotBringBackWhatWasForgottenWithTheLastScene() {
        saveAs("nova.json");
        choose(NewtonModule.INSTANCE);
        RootList own = addOwnRoots(newton);
        document.open();
        assertEquals(NovaModule.INSTANCE, model.module());
        model.undo();
        assertEquals(own, newton.roots());
        choose(NovaModule.INSTANCE);
        assertEquals(NovaContent.START, nova.content());
        assertFalse(document.isModified());
    }

    /** The step before the last change of the fractal had other roots in both, and they still belong together. */
    @Test
    void rootsStillGoAlongAfterUndoAndRedo() {
        saveAs("nova.json");
        choose(NewtonModule.INSTANCE);
        saveAs("newton.json");
        newton.moveRoot(1, 3, 3);
        choose(NovaModule.INSTANCE);
        model.undo();
        newton.moveRoot(1, 4, 4);
        choose(NovaModule.INSTANCE);
        assertEquals(new Root(4, 4), nova.roots().positions().getFirst());
        nova.moveRoot(1, 5, 5);
        model.undo();
        model.undo();
        model.redo();
        model.redo();
        choose(NewtonModule.INSTANCE);
        assertEquals(new Root(5, 5), newton.roots().positions().getFirst());
    }

    /** What came along replaces only the roots in what counts as unchanged, and not where the user looked around. */
    @Test
    void lookingAroundBeforeIsNotWorthASecondQuestion() {
        choose(NewtonModule.INSTANCE);
        model.setViewport(new Viewport(0.5, 0, 3));
        choose(NovaModule.INSTANCE);
        nova.moveRoot(1, 3, 3);
        choose(NewtonModule.INSTANCE);
        assertEquals(new Root(3, 3), newton.roots().positions().getFirst());
        assertAsks(true, "only about the Nova fractal");
        newton.moveRoot(1, 4, 4);
        assertEquals(List.of("unsaved [Newton: not saved yet, Nova: not saved yet]"), questions(),
                "now there is something in both");
    }

    /** The same the other way round, with the sides that Nova has and a start that is lost with its root. */
    @Test
    void lookingAroundOnBothSidesIsNotWorthASecondQuestion() {
        model.setViewport(new Viewport(-0.5, 0, 1));
        nova.showOtherSide();
        model.setViewport(new Viewport(0, 0, 1));
        choose(NewtonModule.INSTANCE);
        newton.removeRoot(1);
        choose(NovaModule.INSTANCE);
        assertEquals(Start.ofRoot(2), nova.content().start());
        assertAsks(true, "only about the Newton fractal");
        model.undo();
        assertAsks(true, "still only about that");
        model.undo();
        assertAsks(false, "the root is back");
        choose(NovaModule.INSTANCE);
        nova.showOtherSide();
        model.setViewport(new Viewport(-0.5, 0, 0.1));
        assertAsks(true, "a place was found on the map");
    }

    // Where the map starts

    /** A root that is added later is another one, although it may have the color of the one that was deleted. */
    @Test
    void theMapDoesNotStartAtARootThatHasNothingToDoWithTheOldOne() {
        nova.startAtRoot(3);
        choose(NewtonModule.INSTANCE);
        newton.removeRoot(3);
        newton.addRoot(new Root(7, 7));
        choose(NovaModule.INSTANCE);
        assertEquals(new Root(7, 7), nova.roots().positions().getLast());
        assertEquals(new CriticalPoint(1, 0, true), nova.startPoint(), "the first one");

        nova.startAtRoot(2);
        choose(NewtonModule.INSTANCE);
        newton.moveRoot(2, 4, 4);
        choose(NovaModule.INSTANCE);
        assertEquals(new CriticalPoint(4, 4, true), nova.startPoint(), "it was only moved");
    }

    /** Roots of two scenes can have the same ids without being the same. */
    @Test
    void theMapDoesNotStartAtARootOfAnotherScene() {
        nova.startAtRoot(2);
        var render = model.state().renderSettings(OptionalInt.empty());
        document.newScene();
        dialogs.answer = UnsavedChanges.DISCARD;
        choose(NewtonModule.INSTANCE);
        newton.removeRoot(2);
        newton.moveRoot(1, 5, 5);
        newton.moveRoot(3, 6, 6);
        saveAs("newton.json");
        document.newScene();
        dialogs.file = folder.resolve("newton.json");
        document.open();
        assertTrue(document.openRender(render, model.coloring()));
        assertEquals(Start.ofRoot(2), nova.content().start());
        choose(NewtonModule.INSTANCE);
        choose(NovaModule.INSTANCE);
        assertEquals(new Root(5, 5), nova.roots().positions().getFirst());
        assertEquals(new CriticalPoint(5, 5, true), nova.startPoint());
    }

    /** The question must be about what would be lost, and not about something that it brings along itself. */
    @Test
    void theQuestionShowsTheOtherFractalAsItWasLeft() {
        nova.moveRoot(1, 3, 3);
        NovaContent changed = nova.content();
        choose(MandelbrotModule.INSTANCE);
        choose(NewtonModule.INSTANCE);
        dialogs.answer = UnsavedChanges.CANCEL;
        assertFalse(document.mayLeave());
        assertEquals(NovaModule.INSTANCE, model.module());
        assertEquals(changed, model.content());
    }

    // Unsaved work

    @Test
    void everythingButALookAroundIsWork() {
        assertAsks(false, "a new scene");
        List<Runnable> changes = List.of(() -> nova.moveTo(0, 1), () -> nova.moveRoot(1, 2, 2), () -> nova.setRootColor(1, BLUE),
                () -> nova.setFactor(2, 0), () -> nova.setEpsilon(1e-4), () -> nova.startAtRoot(2), () -> nova.startAt(0, 0),
                () -> model.setViewport(new Viewport(-0.66, 0, 0.2)), () -> model.setFinalQuality(new Quality(9999, 2)));
        for (Runnable change : changes) {
            for (boolean onMap : new boolean[]{true, false}) {
                document.newScene();
                if (!onMap) {
                    nova.showOtherSide();
                    assertAsks(false, "only looked at");
                }
                change.run();
                assertAsks(true, "change " + changes.indexOf(change));
                nova.showOtherSide();
                assertAsks(true, "change " + changes.indexOf(change) + ", seen from the other side");
            }
        }
        document.newScene();
        model.setViewport(new Viewport(-0.5, 0, 0.21));
        assertAsks(false, "not yet a place");
    }

    // Files

    @Test
    void aFileContainsBothSides() throws Exception {
        nova.setRootColor(2, BLUE);
        nova.setFactor(0.8, -0.1);
        nova.setEpsilon(1e-4);
        nova.moveTo(-0.1 - 0.2, 1.0 / 3);
        model.setViewport(new Viewport(-0.66, 0, 0.05));
        for (Start start : List.of(Start.ofRoot(3), Start.at(1.0 / 3, -2))) {
            model.setPreviewQuality(new Quality(2222, 2));
            if (start.other() == null) {
                nova.startAtRoot(start.root());
            } else {
                nova.startAt(start.other().re(), start.other().im());
            }
            for (int side = 0; side < 2; side++) {
                nova.showOtherSide();
                SceneState saved = model.state();
                dialogs.file = folder.resolve("scene.json");
                assertTrue(document.saveAs());
                assertTrue(Files.readString(dialogs.file).contains("\"otherSide\""));
                document.newScene();
                assertEquals(NovaContent.START, model.content());
                document.open();
                assertEquals(saved, model.state());
                assertFalse(document.isModified());
            }
        }
    }

    /**
     * What files without `otherSide` mean, as plain numbers. Files of users look like that, so if this test fails, the change is
     * wrong and not the test.
     */
    @Test
    void whatFilesLeaveOutNeverChanges() throws Exception {
        dialogs.file = folder.resolve("scene.json");
        for (boolean map : new boolean[]{true, false}) {
            assertTrue(document.save());
            assertFalse(Files.readString(dialogs.file).contains("otherSide"));
            document.open();
            assertEquals(map, nova.isMapShown());
            nova.showOtherSide();
            assertEquals(map ? new Viewport(1, 0, 5) : new Viewport(-0.35, 0, 2), model.viewport());
            assertC(-0.46, 0.03);
            assertEquals(Start.ofRoot(1), nova.content().start());
            assertEquals(new Quality(500, 1), model.state().previewQuality());
            assertEquals(new Quality(2000, 2), model.state().finalQuality());
        }
    }

    @Test
    void refusesAnotherSideThatDoesNotBelongToIt() throws Exception {
        nova.moveTo(0, 1);
        dialogs.file = folder.resolve("scene.json");
        assertTrue(document.save());
        SceneState before = model.state();
        String text = Files.readString(dialogs.file);
        for (String other : List.of("nova-map", "newton")) {
            Files.writeString(dialogs.file, text.replace("\"fractal\": \"nova\"", "\"fractal\": \"" + other + "\""));
            dialogs.calls.clear();
            document.open();
            assertTrue(dialogs.calls.getLast().contains("The scene could not be opened"), dialogs.calls.toString());
            assertEquals(before, model.state());
        }
    }

    @Test
    void suggestsANameForEverySide() {
        document.saveAs();
        nova.showOtherSide();
        document.saveAs();
        assertEquals(List.of("save in null as nova-map.json", "save in null as nova.json"), dialogs.calls);
    }

    /** The other fractals may be open at the same time, and one file cannot contain two of them. */
    @Test
    void doesNotSaveOverTheSceneOfNewton() throws Exception {
        choose(NewtonModule.INSTANCE);
        dialogs.file = folder.resolve("a.json");
        assertTrue(document.save());
        String before = Files.readString(dialogs.file);
        choose(NovaModule.INSTANCE);
        dialogs.firstFiles.add(dialogs.file);
        dialogs.file = folder.resolve("b.json");
        assertTrue(document.save());
        assertEquals(before, Files.readString(folder.resolve("a.json")));
        assertTrue(Files.readString(folder.resolve("b.json")).contains("\"nova-map\""));
    }

    @Test
    void aRenderOpensTheSideItWasMadeOf() {
        nova.open(0, 1);
        var picture = model.state().renderSettings(OptionalInt.empty());
        nova.showOtherSide();
        nova.startAtRoot(2);
        var map = model.state().renderSettings(OptionalInt.empty());
        dialogs.answer = UnsavedChanges.DISCARD;
        assertTrue(document.openRender(picture, model.coloring()));
        assertFalse(nova.isMapShown());
        assertC(0, 1);
        assertTrue(document.openRender(map, model.coloring()));
        assertTrue(nova.isMapShown());
        assertEquals(Start.ofRoot(2), nova.content().start());
    }

    @Test
    void saysWhichPictureItIs() {
        assertEquals("Map of c, 3 roots, A = 1", model.content().summary());
        nova.setFactor(0.5, -0.25);
        nova.open(-0.25, -0.5);
        assertEquals("3 roots, A = 0.5 - 0.25i, c = -0.25 - 0.5i", model.content().summary());
        assertEquals("c = -0.25 - 0.5i", model.content().status());
    }
}
