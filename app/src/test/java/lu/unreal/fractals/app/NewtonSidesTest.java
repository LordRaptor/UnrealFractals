package lu.unreal.fractals.app;

import lu.unreal.fractals.app.Dialogs.UnsavedChanges;
import lu.unreal.fractals.app.ExplorerModel.Limit;
import lu.unreal.fractals.engine.TileKernel;
import lu.unreal.fractals.engine.Viewport;
import lu.unreal.fractals.fractal.FractalDefinition;
import lu.unreal.fractals.fractal.newton.NewtonFormula;
import lu.unreal.fractals.fractal.newton.NewtonMapFormula;
import lu.unreal.fractals.fractal.newton.NewtonMapFractal;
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

/** The rules for a Newton fractal and the map of one of its roots, and for its files. Without a window. */
class NewtonSidesTest {

    private static final Viewport MAP = new Viewport(-0.5, 0, 6);
    private static final Viewport PICTURE = new Viewport(0, 0, 4);
    private static final int BLUE = 0x0000FF;

    @TempDir
    Path folder;
    private final ExplorerModel model = new ExplorerModel();
    private final NewtonModel newton = new NewtonModel(model);
    private final NovaModel nova = new NovaModel(model);
    private final FakeDialogs dialogs = new FakeDialogs();
    private final UserSettings settings = UserSettings.temporary(Path.of("renders"));
    private final SceneDocument document = new SceneDocument(model, dialogs, settings);

    private void choose(FractalModule module) {
        model.chooseFractal(module, settings.newScene(module.start()));
    }

    private void showMap() {
        assertFalse(newton.isMapShown());
        newton.showOtherSide();
        assertTrue(newton.isMapShown());
    }

    private Root position(int id) {
        return newton.roots().find(id).orElseThrow().position();
    }

    private void assertMapOf(int id) {
        assertEquals(id, newton.linkedRoot());
        assertEquals(id, newton.content().varied());
        if (newton.isMapShown() && newton.isShown()) {
            assertEquals(id, model.selectedPart(), "on the map it is always the selected one");
            assertEquals(id, newton.selectedRoot());
        }
    }

    private Path saveAs(String name) {
        dialogs.file = folder.resolve(name);
        assertTrue(document.saveAs());
        return dialogs.file;
    }

    private void assertAsks(int expected, String when) {
        dialogs.calls.clear();
        dialogs.answer = UnsavedChanges.DISCARD;
        SceneState shown = model.state();
        assertTrue(document.mayLeave());
        while (!model.state().equals(shown)) {
            model.undo(); // a question shows its fractal, which is a step of its own
        }
        assertEquals(expected, dialogs.calls.size(), when + " " + dialogs.calls);
    }

    // The Newton fractal stays what it was

    @Test
    void theAppStartsWithTheNewtonFractal() {
        assertFalse(newton.isMapShown());
        assertEquals("newton", model.state().definition().fractal().id());
        assertEquals(PICTURE, model.viewport());
        assertEquals(RootList.NONE, model.selectedPart());
        assertEquals("", model.content().status());
        assertEquals("3 roots, A = 1", model.content().summary());
        assertFalse(document.isModified());
    }

    @Test
    void aFileOnlyMentionsTheMapIfThereIsSomethingSpecialAboutIt() throws Exception {
        newton.addRoot(new Root(2, 2));
        newton.removeRoot(1);
        newton.selectRoot(3);
        newton.setFactor(0.9, 0);
        model.setViewport(new Viewport(1, 1, 1));
        assertFalse(Files.readString(saveAs("a.json")).contains("otherSide"), "the first root is the usual one, whatever its id");
        showMap();
        newton.showOtherSide();
        assertTrue(Files.readString(saveAs("a.json")).contains("\"varied\": 1"), "the selected one was opened");
    }

    /** Selecting is not a change there, as ever. */
    @Test
    void selectingARootInTheNewtonFractalChangesNothing() {
        SceneState before = model.state();
        newton.selectRoot(3);
        assertEquals(before, model.state());
        assertFalse(model.canUndoProperty().get());
        assertFalse(document.isModified());
        newton.selectRoot(RootList.NONE);
        assertEquals(RootList.NONE, model.selectedPart());
        newton.addRoot(new Root(3, 3));
        assertEquals(4, model.selectedPart());
    }

    // The link

    @Test
    void theMapOpensForTheSelectedRoot() {
        newton.selectRoot(2);
        assertEquals(2, newton.linkedRoot());
        assertEquals(position(2).re(), newton.re());
        assertEquals(position(2).im(), newton.im());
        assertEquals(new NewtonMapFormula(new NewtonFormula(List.of(position(1), position(3)), 1, 0, 1e-6), 1),
                newton.otherSide().definition().parameters());
        showMap();
        assertMapOf(2);
        assertEquals(MAP, model.viewport());
        newton.showOtherSide();
        assertEquals(2, newton.selectedRoot());
        newton.selectRoot(RootList.NONE);
        assertEquals(2, newton.linkedRoot(), "the last one, if none is selected");
        showMap();
        assertMapOf(2);
    }

    /** Otherwise it would be the map of another root as soon as the selection is gone. */
    @Test
    void movingTheSelectedRootFromTheNewtonFractalMakesTheMapItsOwn() throws Exception {
        newton.selectRoot(3);
        assertTrue(newton.moveTo(0.5, 0.5));
        assertEquals(new Root(0.5, 0.5), position(3));
        assertMapOf(3);
        model.undo();
        assertEquals(NewtonContent.START, model.content(), "one step");
        model.redo();
        newton.selectRoot(RootList.NONE);
        assertMapOf(3);
        choose(NovaModule.INSTANCE);
        choose(NewtonModule.INSTANCE);
        assertMapOf(3);
        assertTrue(Files.readString(saveAs("a.json")).contains("\"varied\": 2"));
        document.open();
        assertEquals(3, newton.linkedNumber());
    }

    @Test
    void movingTheRootOfTheMapDoesNotCalculateItAgain() {
        showMap();
        TileKernel kernel = model.previewRequestProperty().get().kernel();
        Object render = model.state().renderSettings(OptionalInt.empty());
        assertTrue(newton.moveTo(0.25, 0.5));
        assertEquals(new Root(0.25, 0.5), position(1));
        assertEquals("Root 1 = 0.25 + 0.5i", model.content().status());
        assertSame(kernel, model.previewRequestProperty().get().kernel());
        assertEquals(render, model.state().renderSettings(OptionalInt.empty()));
        newton.moveRoot(2, 3, 3);
        assertNotEquals(kernel, model.previewRequestProperty().get().kernel());
    }

    @Test
    void openingAPointMovesTheRootThere() {
        newton.selectRoot(3);
        showMap();
        SceneState map = model.state();
        assertTrue(newton.open(2, -1));
        assertFalse(newton.isMapShown());
        assertEquals(new Root(2, -1), position(3));
        assertEquals(3, newton.selectedRoot());
        assertEquals(PICTURE, model.viewport());
        model.undo();
        assertEquals(map, model.state(), "one step");
        assertMapOf(3);
    }

    @Test
    void bothSidesKeepTheirViewAndQuality() {
        model.setPreviewQuality(new Quality(222, 1));
        showMap();
        assertEquals(new Quality(300, 1), model.state().previewQuality());
        assertEquals(new Quality(1000, 2), model.state().finalQuality());
        Viewport place = new Viewport(0, 2.95, 0.2);
        model.setViewport(place);
        newton.showOtherSide();
        assertEquals(PICTURE, model.viewport());
        assertEquals(new Quality(222, 1), model.state().previewQuality());
        showMap();
        assertEquals(place, model.viewport());
    }

    /** Then the color in its middle is that of the map at the root, wherever that is. */
    @Test
    void theSmallPictureIsAroundTheAverage() {
        newton.moveRoot(1, 4, 6);
        assertEquals(new Viewport(1, 2, 4), newton.pictureViewport());
    }

    // Which root it is

    @Test
    void selectingAnotherRootOnTheMapCanBeUndone() {
        showMap();
        newton.selectRoot(2);
        newton.selectRoot(3);
        assertMapOf(3);
        newton.selectRoot(RootList.NONE);
        newton.selectRoot(77);
        assertMapOf(3);
        model.selectPart(RootList.NONE);
        assertMapOf(3);
        model.undo();
        assertMapOf(1);
        assertTrue(newton.isMapShown(), "looking at one after the other is one step");
        model.redo();
        assertMapOf(3);
    }

    @Test
    void addingRootsKeepsTheMapOfThisOne() {
        showMap();
        newton.selectRoot(2);
        assertTrue(newton.addRootInView());
        assertMapOf(2);
        assertEquals(4, newton.roots().entries().size());
        assertTrue(newton.addRandomRoots(5, new Random(1)));
        assertMapOf(2);
        for (Root root : newton.roots().positions().subList(3, 9)) {
            assertEquals(0, root.im(), 3, "in the view of the map");
        }
        model.undo();
        assertEquals(4, newton.roots().entries().size());
        model.undo();
        assertEquals(3, newton.roots().entries().size());
        assertMapOf(2);
    }

    @Test
    void theMapIsAboutTheFirstRootIfItsOwnIsGone() {
        newton.selectRoot(2);
        showMap();
        newton.removeRoot(1);
        assertMapOf(2);
        assertEquals("Map of root 1, 2 roots, A = 1", model.content().summary(), "the number in the list");
        newton.removeRoot(2);
        assertMapOf(3);
        newton.removeRoot(3);
        assertMapOf(RootList.NONE);
        assertEquals("", model.content().status());
        newton.addRoot(new Root(5, 5));
        assertMapOf(4);
        for (int i = 0; i < 3; i++) {
            model.undo();
        }
        assertMapOf(2);
        assertEquals(2, newton.roots().entries().size());
    }

    /** Also while the Newton fractal is shown, where a root is deleted without thinking of the map. */
    @Test
    void aDeletedRootComesBackToTheMapWithUndo() {
        newton.selectRoot(3);
        showMap();
        newton.showOtherSide();
        newton.removeRoot(3);
        assertEquals(1, newton.linkedRoot());
        newton.addRoot(new Root(1, 1));
        newton.selectRoot(RootList.NONE);
        assertEquals(1, newton.linkedRoot(), "a new root is another one");
        model.undo();
        model.undo();
        assertEquals(3, newton.linkedRoot());
    }

    @Test
    void withoutRootsThereIsNothingToMove() {
        for (int id = 1; id <= 3; id++) {
            newton.removeRoot(id);
        }
        SceneState empty = model.state();
        for (int side = 0; side < 2; side++) {
            NewtonContent before = newton.content();
            assertFalse(newton.moveTo(1, 1));
            assertFalse(newton.open(1, 1));
            assertTrue(Double.isNaN(newton.re()));
            assertEquals(before, newton.content());
            assertEquals(newton.isMapShown() ? MAP : PICTURE, model.viewport());
            newton.showOtherSide();
        }
        assertEquals(empty, model.state());
        assertEquals(PICTURE, newton.pictureViewport());
    }

    @Test
    void saysThatItNeedsThreeRoots() {
        newton.removeRoot(3);
        assertEquals("", model.content().whyEmpty(), "two are enough for the Newton fractal");
        showMap();
        assertEquals("The map of a root needs at least 3 roots, so the image would be empty.", model.content().whyEmpty());
        assertEquals("The map of a root needs at least 3 roots.", newton.mouseHint());
        newton.addRoot(new Root(0, 1));
        assertEquals("", model.content().whyEmpty());
    }

    @Test
    void saysWhenBlackAreasMayBeMissing() {
        String more = "many black areas of the Newton fractals are not found";
        showMap();
        assertFalse(newton.mouseHint().contains(more));
        newton.addRoot(new Root(0, 1));
        assertTrue(newton.mouseHint().contains(more));
        newton.removeRoot(4);
        newton.setFactor(1, 0.1);
        assertTrue(newton.mouseHint().contains(more));
    }

    @Test
    void refusesWhatIsOutOfRange() {
        for (int side = 0; side < 2; side++) {
            NewtonContent before = newton.content();
            assertFalse(newton.moveTo(2e9, 0));
            assertEquals(Limit.RANGE, model.limitProperty().get());
            assertFalse(newton.open(0, Double.NaN));
            assertEquals(before, newton.content());
            newton.showOtherSide();
        }
    }

    @Test
    void nothingHappensWhileAnotherFractalIsShown() {
        showMap();
        NewtonContent hidden = newton.content();
        choose(NovaModule.INSTANCE);
        SceneState before = model.state();
        newton.selectRoot(2);
        newton.moveTo(0, 0);
        newton.open(0, 0);
        newton.showOtherSide();
        assertEquals(before, model.state());
        assertEquals(hidden, newton.content());
        assertEquals(RootList.NONE, newton.selectedRoot());
        assertEquals(1, newton.linkedRoot());
        assertEquals(RootList.NONE, model.selectedPart());
        choose(NewtonModule.INSTANCE);
        assertMapOf(1);
    }

    // Together with Nova

    @Test
    void whatIsMovedOnTheMapComesAlongToNovaAndBack() {
        newton.selectRoot(2);
        showMap();
        newton.moveTo(0, 2.95);
        newton.setRootColor(2, BLUE);
        choose(NovaModule.INSTANCE);
        assertEquals(newton.roots(), nova.roots());
        nova.moveRoot(2, 7, 7);
        nova.setFactor(1.1, 0);
        choose(NewtonModule.INSTANCE);
        assertTrue(newton.isMapShown());
        assertMapOf(2);
        assertEquals(new Root(7, 7), position(2));
        assertEquals(new Factor(1.1, 0), newton.factor());
        for (int i = 0; i < 4; i++) {
            model.undo();
        }
        assertEquals(NewtonModule.INSTANCE, model.module());
        assertEquals(new Root(0, 2.95), position(2));
        assertMapOf(2);
        for (int i = 0; i < 4; i++) {
            model.redo();
        }
        assertEquals(new Root(7, 7), position(2));
        assertMapOf(2);
    }

    @Test
    void aRootDeletedInNovaIsNotTakenForAnother() {
        newton.selectRoot(3);
        showMap();
        choose(NovaModule.INSTANCE);
        nova.removeRoot(3);
        nova.addRoot(new Root(9, 9));
        choose(NewtonModule.INSTANCE);
        assertMapOf(1);
        model.undo();
        model.undo();
        model.undo();
        model.undo();
        assertMapOf(3);
    }

    /** Roots of two scenes can have the same ids without being the same. */
    @Test
    void theMapIsNotAboutARootOfAnotherScene() {
        newton.selectRoot(2);
        showMap();
        newton.showOtherSide();
        newton.selectRoot(RootList.NONE);
        choose(MandelbrotModule.INSTANCE);
        dialogs.answer = UnsavedChanges.DISCARD;
        model.load(SceneState.startingWith(NovaContent.START));
        nova.moveRoot(2, 5, 5);
        nova.moveRoot(1, 6, 6);
        choose(NewtonModule.INSTANCE);
        assertEquals(new Root(5, 5), position(2), "there was nothing of its own");
        assertEquals(1, newton.linkedRoot());
    }

    @Test
    void whatIsDoneOnTheMapIsNeverReplaced() {
        List<Runnable> work = List.of(() -> newton.moveTo(0, 2.95), () -> newton.moveRoot(3, 1, 1),
                () -> model.setViewport(new Viewport(0, 2.95, 0.2)), () -> model.setPreviewQuality(new Quality(2222, 1)));
        for (Runnable change : work) {
            document.newScene();
            dialogs.answer = UnsavedChanges.DISCARD;
            newton.selectRoot(2);
            showMap();
            change.run();
            SceneState own = model.state();
            // Loaded and not chosen, so that nothing was passed on.
            model.load(SceneState.startingWith(NovaContent.START));
            nova.moveRoot(1, 8, 8);
            choose(NewtonModule.INSTANCE);
            assertEquals(own, model.state(), "work " + work.indexOf(change));
        }
    }

    /** With a file, everything in it is one's own, also which root the map is about. */
    @Test
    void aFileWithAMapIsNeverReplaced() throws Exception {
        newton.selectRoot(2);
        showMap();
        Path file = saveAs("map.json");
        String saved = Files.readString(file);
        SceneState own = model.state();
        model.load(SceneState.startingWith(NovaContent.START));
        nova.moveRoot(1, 8, 8);
        choose(NewtonModule.INSTANCE);
        assertEquals(own, model.state());
        assertFalse(document.isModified());
        assertTrue(document.save());
        assertEquals(saved, Files.readString(file));
    }

    // Unsaved work

    @Test
    void lookingAtTheMapIsNotWorthAQuestion() {
        assertAsks(0, "a new scene");
        showMap();
        assertAsks(0, "the other side");
        newton.selectRoot(2);
        assertAsks(0, "another root");
        model.setViewport(new Viewport(0, 0, 0.61));
        assertAsks(0, "not yet a place");
        newton.showOtherSide();
        model.setViewport(new Viewport(0, 0, 1e-3));
        model.setPreviewQuality(new Quality(999, 1));
        assertAsks(0, "never for the Newton fractal, as before");
    }

    @Test
    void everythingElseIsWork() {
        List<Runnable> changes = List.of(() -> newton.moveTo(0, 1), () -> newton.moveRoot(3, 2, 2),
                () -> newton.setRootColor(1, BLUE), () -> newton.setFactor(2, 0), () -> newton.setEpsilon(1e-4),
                newton::addRootInView, () -> model.setViewport(new Viewport(0, 0, 0.6)),
                () -> model.setFinalQuality(new Quality(9999, 2)));
        for (Runnable change : changes) {
            document.newScene();
            dialogs.answer = UnsavedChanges.DISCARD;
            showMap();
            change.run();
            assertAsks(1, "change " + changes.indexOf(change));
            newton.showOtherSide();
            assertAsks(1, "seen from the other side: change " + changes.indexOf(change));
        }
    }

    @Test
    void anotherRootIsAChangeOfAFile() {
        showMap();
        saveAs("map.json");
        newton.selectRoot(2);
        assertTrue(document.isModified());
        assertAsks(1, "the file has another map");
        newton.selectRoot(1);
        assertFalse(document.isModified());
    }

    // Files

    @Test
    void aFileContainsBothSides() throws Exception {
        newton.removeRoot(1);
        newton.addRoot(new Root(0.1 + 0.2, -1.0 / 3));
        newton.addRoot(new Root(1, 1));
        newton.setRootColor(3, BLUE);
        newton.setFactor(0.8, -0.1);
        newton.setEpsilon(1e-4);
        model.setViewport(new Viewport(0.5, 0.25, 0.125));
        newton.selectRoot(4);
        showMap();
        model.setViewport(new Viewport(0, 3, 0.5));
        model.setPreviewQuality(new Quality(2222, 2));
        for (int side = 0; side < 2; side++) {
            SceneState saved = model.state();
            assertTrue(Files.readString(saveAs("scene.json")).contains("\"otherSide\""));
            List<Root> positions = newton.roots().positions();
            document.newScene();
            assertEquals(NewtonContent.START, model.content());
            document.open();
            assertEquals(saved.toScene(), model.state().toScene());
            assertEquals(positions, newton.roots().positions());
            assertEquals(3, newton.linkedNumber());
            assertFalse(document.isModified());
            newton.showOtherSide();
        }
    }

    /**
     * What files without `otherSide` mean, as plain numbers. Files of users look like that, so if this test fails, the change is
     * wrong and not the test.
     */
    @Test
    void whatFilesLeaveOutNeverChanges() throws Exception {
        assertFalse(Files.readString(saveAs("scene.json")).contains("otherSide"));
        document.open();
        assertFalse(newton.isMapShown());
        assertEquals(1, newton.linkedNumber());
        showMap();
        assertEquals("Viewport[centerRe=-0.5, centerIm=0.0, height=6.0]", model.viewport().toString());
        assertEquals(new Quality(300, 1), model.state().previewQuality());
        assertEquals(new Quality(1000, 2), model.state().finalQuality());

        dialogs.answer = UnsavedChanges.DISCARD;
        document.newScene();
        newton.moveRoot(1, 4, 1);
        newton.moveRoot(2, 2, 3);
        newton.moveRoot(3, 3, 2);
        newton.selectRoot(3);
        showMap(); // of the third root, which is amid the others
        assertFalse(Files.readString(saveAs("map.json")).contains("otherSide"));
        document.open();
        assertEquals(List.of(new Root(4, 1), new Root(2, 3), new Root(3, 2)), newton.roots().positions());
        assertEquals(3, newton.linkedNumber());
        newton.showOtherSide();
        assertEquals("Viewport[centerRe=0.0, centerIm=0.0, height=4.0]", model.viewport().toString());
        assertEquals(new Quality(100, 1), model.state().previewQuality());
        assertEquals(new Quality(500, 2), model.state().finalQuality());
    }

    /**
     * Where the root of a map is if its file does not say so: at the average of the others, and one higher as long as there
     * is one already. As plain numbers, because files of users look like that. If this test fails, the change is wrong.
     */
    @Test
    void whereTheRootOfAMapIsNeverChanges() throws Exception {
        assertRootOfMap(new Root(2, 1), new Root(1, 0), new Root(3, 2));
        assertRootOfMap(new Root(0, 1), new Root(-1, 0), new Root(0, 0), new Root(1, 0));
        assertRootOfMap(new Root(0, 1), new Root(-1, 0), new Root(-0.0, -0.0), new Root(1, 0));
        assertRootOfMap(new Root(0, 3), new Root(-1, -1), new Root(0, 0), new Root(1, -2), new Root(0, 1), new Root(0, 2));
        assertRootOfMap(new Root(0, 0));
        assertRootOfMap(new Root(5, 7), new Root(5, 6));
        assertRootOfMap(new Root(1, 999999999), new Root(1, 1e9), new Root(1, 1e9)); // there is no more space above
    }

    private void assertRootOfMap(Root expected, Root... fixed) throws Exception {
        NewtonMapFormula formula = new NewtonMapFormula(new NewtonFormula(List.of(fixed), 1, 0, 1e-6), 0);
        model.load(SceneState.startingWith(NewtonContent.of(new FractalDefinition<>(NewtonMapFractal.INSTANCE, formula), List.of())));
        assertEquals(expected, new Root(newton.re(), newton.im()));
        assertFalse(Files.readString(saveAs("map.json")).contains("otherSide"));
        document.open();
        assertEquals(expected, new Root(newton.re(), newton.im()));
        assertEquals(formula, model.state().definition().parameters());
    }

    /** The status bar has less space than the fields, which have all digits. */
    @Test
    void theStatusHasFewerDigits() {
        newton.selectRoot(3);
        showMap();
        assertEquals("Root 3 = -0.5 - 0.866025i", model.content().status());
        newton.moveTo(1.23456789e-7, -123456789);
        assertEquals("Root 3 = 1.23457e-7 - 1.23457e8i", model.content().status());
        choose(NovaModule.INSTANCE);
        nova.moveTo(-0.123456789, 1.0 / 3);
        assertEquals("c = -0.123457 + 0.333333i", model.content().status());
        assertTrue(model.content().summary().startsWith("Map of c"));
        nova.showOtherSide();
        assertTrue(model.content().summary().endsWith("c = -0.123456789 + 0.3333333333333333i"), model.content().summary());
    }

    @Test
    void mapsWithFewRootsCanBeSaved() {
        showMap();
        for (int left = 2; left >= 0; left--) {
            newton.removeRoot(newton.roots().entries().getLast().id());
            SceneState saved = model.state();
            saveAs("few.json");
            document.open();
            assertEquals(saved.toScene(), model.state().toScene());
            assertEquals(left, newton.roots().entries().size());
            assertFalse(document.isModified());
        }
    }

    @Test
    void refusesAnotherSideThatDoesNotBelongToIt() throws Exception {
        showMap();
        Path file = saveAs("scene.json");
        SceneState before = model.state();
        String text = Files.readString(file);
        int other = text.indexOf("\"otherSide\"");
        Files.writeString(file, text.substring(0, other)
                + text.substring(other).replace("\"fractal\": \"newton\"", "\"fractal\": \"julia\""));
        dialogs.calls.clear();
        document.open();
        assertTrue(dialogs.calls.getLast().contains("The scene could not be opened"), dialogs.calls.toString());
        assertEquals(before, model.state());
    }

    @Test
    void aRenderOpensTheSideItWasMadeOf() {
        newton.selectRoot(2);
        showMap();
        var map = model.state().renderSettings(OptionalInt.empty());
        assertEquals("Map of root 2, 3 roots, A = 1", model.content().summary());
        var coloring = model.state().coloringWithParts();
        document.newScene();
        dialogs.answer = UnsavedChanges.DISCARD;
        assertTrue(document.openRender(map, coloring));
        assertMapOf(2);
        assertEquals(map, model.state().renderSettings(OptionalInt.empty()));
    }

    @Test
    void suggestsANameForEverySide() {
        document.saveAs();
        showMap();
        document.saveAs();
        assertEquals(List.of("save in null as newton.json", "save in null as newton-map.json"), dialogs.calls);
    }
}
