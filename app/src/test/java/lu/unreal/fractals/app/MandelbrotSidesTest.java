package lu.unreal.fractals.app;

import lu.unreal.fractals.app.Dialogs.UnsavedChanges;
import lu.unreal.fractals.app.ExplorerModel.Limit;
import lu.unreal.fractals.engine.TileKernel;
import lu.unreal.fractals.engine.Viewport;
import lu.unreal.fractals.fractal.mandelbrot.JuliaFractal;
import lu.unreal.fractals.fractal.mandelbrot.JuliaFractal.Parameter;
import lu.unreal.fractals.fractal.mandelbrot.MandelbrotFractal;
import lu.unreal.fractals.scene.Quality;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.OptionalInt;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The rules for the Mandelbrot set and its Julia sets, without a window. */
@Timeout(30)
class MandelbrotSidesTest {

    private static final Viewport MAP = MandelbrotFractal.INSTANCE.startViewport();
    private static final Viewport JULIA = JuliaFractal.INSTANCE.startViewport();
    private static final Viewport PLACE = new Viewport(-0.7453, 0.1127, 0.01);

    @TempDir
    Path folder;
    private final ExplorerModel model = new ExplorerModel(FractalModules.OF_THE_APP, MandelbrotContent.START, System::nanoTime);
    private final MandelbrotModel c = new MandelbrotModel(model);
    private final FakeDialogs dialogs = new FakeDialogs();
    private final UserSettings settings = UserSettings.temporary(Path.of("renders"));
    private final SceneDocument document = new SceneDocument(model, dialogs, settings);

    private void assertC(double re, double im) {
        assertEquals(new Parameter(re, im), c.content().c());
    }

    /** Whether leaving the app asks what to do with the scene. */
    private boolean asks() {
        dialogs.calls.clear();
        dialogs.answer = UnsavedChanges.DISCARD;
        assertTrue(document.mayLeave());
        return !dialogs.calls.isEmpty();
    }

    @Test
    void movingThePointDoesNotCalculateTheMapAgain() {
        TileKernel kernel = model.previewRequestProperty().get().kernel();
        Object request = model.previewRequestProperty().get();
        Object render = model.state().renderSettings(OptionalInt.empty());
        assertTrue(c.moveTo(-1, 0.25));
        assertC(-1, 0.25);
        assertSame(kernel, model.previewRequestProperty().get().kernel());
        assertEquals(request, model.previewRequestProperty().get());
        assertEquals(render, model.state().renderSettings(OptionalInt.empty()));
        c.showOtherSide();
        assertEquals(JuliaFractal.of(new Parameter(-1, 0.25)), model.state().definition());
        assertNotEquals(kernel, model.previewRequestProperty().get().kernel());
    }

    @Test
    void bothSidesKeepTheirViewAndQualityButShareTheColors() {
        model.setViewport(PLACE);
        model.setPreviewQuality(new Quality(2222, 2));
        model.setFinalQuality(new Quality(3333, 3));
        c.showOtherSide();
        assertEquals(JULIA, model.viewport());
        assertEquals(JULIA, model.startViewport());
        assertEquals(new Quality(1000, 1), model.state().previewQuality());
        assertEquals(new Quality(5000, 2), model.state().finalQuality());
        Viewport detail = new Viewport(0.5, 0.25, 0.5);
        model.setViewport(detail);
        model.setPreviewQuality(new Quality(444, 1));
        model.setColorModel(model.coloring().models().getLast());
        c.showOtherSide();
        assertEquals(PLACE, model.viewport());
        assertEquals(new Quality(2222, 2), model.state().previewQuality());
        assertEquals(new Quality(3333, 3), model.state().finalQuality());
        assertEquals("grayscale", model.coloring().model().id());
        c.showOtherSide();
        assertEquals(detail, model.viewport());
        assertEquals(444, model.state().previewQuality().iterationLimit());
        model.resetViewport();
        assertEquals(JULIA, model.viewport());
        assertEquals(PLACE, c.otherSide().viewport());
    }

    @Test
    void undoCoversThePointAndTheSide() {
        c.moveTo(-1, 0);
        model.setPreviewQuality(new Quality(2222, 2));
        c.open(0, 1);
        assertFalse(c.isMapShown());
        assertC(0, 1);
        model.setViewport(new Viewport(0, 0, 1));
        model.setPreviewQuality(new Quality(444, 1));
        c.showOtherSide();
        model.undo();
        assertFalse(c.isMapShown());
        assertEquals(new Viewport(0, 0, 1), model.viewport());
        assertEquals(444, model.state().previewQuality().iterationLimit());
        model.undo();
        model.undo();
        assertTrue(c.isMapShown(), "opening the Julia set of another point is one step");
        assertC(-1, 0);
        assertEquals(MAP, model.viewport());
        assertEquals(new Quality(2222, 2), model.state().previewQuality(), "undo does not cover it");
        model.undo();
        assertEquals(MandelbrotContent.START, model.content());
        assertFalse(model.canUndoProperty().get());
        for (int i = 0; i < 4; i++) {
            model.redo();
        }
        assertTrue(c.isMapShown());
        assertC(0, 1);
        assertFalse(model.canRedoProperty().get());
    }

    @Test
    void refusesWhatIsOutOfRange() {
        assertFalse(c.moveTo(1001, 0));
        assertEquals(Limit.RANGE, model.limitProperty().get());
        assertFalse(c.open(0, Double.NaN));
        assertEquals(MandelbrotContent.START, model.content());
    }

    @Test
    void nothingHappensWhileAnotherFractalIsShown() {
        model.chooseFractal(NewtonModule.INSTANCE, SceneState.startingWith(NewtonModule.INSTANCE.start()));
        SceneState before = model.state();
        c.moveTo(0, 0);
        c.open(0, 0);
        c.showOtherSide();
        assertEquals(before, model.state());
        assertEquals(MandelbrotContent.START, c.content());
    }

    @Test
    void aFileContainsBothSides() throws Exception {
        model.setViewport(PLACE);
        model.setPreviewQuality(new Quality(2222, 2));
        c.moveTo(-0.1 - 0.2, 1.0 / 3);
        SceneState map = model.state();
        c.showOtherSide();
        model.setViewport(new Viewport(0, 0.5, 1));
        model.setFinalQuality(new Quality(777, 1));
        SceneState julia = model.state();
        dialogs.file = folder.resolve("julia.json");
        assertTrue(document.save());
        assertEquals(List.of("save in null as julia.json"), dialogs.calls);
        model.load(map);
        dialogs.file = folder.resolve("map.json");
        assertTrue(document.saveAs());
        assertTrue(Files.readString(dialogs.file).contains("\"otherSide\""));

        for (SceneState saved : List.of(julia, map)) {
            document.newScene();
            assertEquals(MandelbrotContent.START, model.content());
            dialogs.file = folder.resolve(saved == map ? "map.json" : "julia.json");
            document.open();
            assertEquals(saved, model.state());
            assertFalse(document.isModified());
        }
    }

    /** The usual point must never be another one, because older files do not mention it. */
    @Test
    void aFileOnlyMentionsTheOtherSideIfItIsSpecial() throws Exception {
        dialogs.file = folder.resolve("scene.json");
        assertTrue(document.save());
        assertFalse(Files.readString(dialogs.file).contains("otherSide"));
        assertC(-0.8, 0.156);
        c.open(0, 1);
        assertTrue(document.save());
        assertFalse(Files.readString(dialogs.file).contains("otherSide"), "the map is as it always is");
        model.load(SceneState.startingWith(NewtonModule.INSTANCE.start()));
        document.open();
        assertC(0, 1);
        assertFalse(c.isMapShown());
        assertEquals(MAP, c.otherSide().viewport());
    }

    /**
     * What files without `otherSide` mean, as plain numbers. Files of users look like that, so if this test fails, the change is
     * wrong and not the test.
     */
    @Test
    void theOtherSideOfOlderFilesNeverChanges() throws Exception {
        dialogs.file = folder.resolve("scene.json");
        for (String side : List.of("map", "julia")) {
            assertTrue(document.save());
            assertFalse(Files.readString(dialogs.file).contains("otherSide"), side);
            document.open();
            c.showOtherSide();
            assertEquals(side.equals("map") ? new Viewport(0, 0, 3) : new Viewport(-0.6, 0, 2.7), model.viewport());
            assertC(-0.8, 0.156);
            assertEquals(new Quality(1000, 1), model.state().previewQuality());
            assertEquals(new Quality(5000, 2), model.state().finalQuality());
        }
    }

    /** The same rule as for a new scene and for closing the app. */
    @Test
    void openingAsksOnlyIfSomethingWouldBeLost() throws Exception {
        dialogs.file = folder.resolve("scene.json");
        assertTrue(document.save());
        var render = model.state().renderSettings(OptionalInt.empty());
        for (boolean opensRender : new boolean[]{false, true}) {
            Runnable open = () -> {
                if (opensRender) {
                    document.openRender(render, model.coloring());
                } else {
                    document.open();
                }
            };
            dialogs.answer = UnsavedChanges.DISCARD;
            document.openRender(render, model.coloring()); // as a scene without a file
            dialogs.calls.clear();
            c.showOtherSide();
            model.setViewport(new Viewport(0, 0, 1));
            open.run();
            assertFalse(dialogs.calls.contains("unsaved your Mandelbrot / Julia scene"), "only looked at");
            assertTrue(c.isMapShown());

            document.openRender(render, model.coloring());
            c.moveTo(0, 1);
            dialogs.answer = UnsavedChanges.CANCEL;
            open.run();
            assertEquals("unsaved your Mandelbrot / Julia scene", dialogs.calls.getLast());
            assertC(0, 1);
            c.moveTo(-0.8, 0.156);
        }
    }

    @Test
    void refusesAnotherSideThatDoesNotBelongToTheFractal() throws Exception {
        c.moveTo(0, 1);
        dialogs.file = folder.resolve("scene.json");
        assertTrue(document.save());
        SceneState before = model.state();
        String text = Files.readString(dialogs.file);
        Files.writeString(dialogs.file, text.replace("\"fractal\": \"julia\"", "\"fractal\": \"mandelbrot\""));
        dialogs.calls.clear();
        document.open();
        assertTrue(dialogs.calls.getLast().contains("\"otherSide\" does not belong to this fractal"), dialogs.calls.toString());
        assertEquals(before, model.state());
    }

    @Test
    void movingThePointIsWorkOnBothSides() {
        assertFalse(asks());
        c.moveTo(0, 1);
        assertTrue(asks());
        c.showOtherSide();
        assertTrue(asks());
        document.newScene();
        c.showOtherSide();
        assertFalse(asks(), "only looked at");
        c.moveTo(0, 1);
        assertTrue(asks());
        c.moveTo(-0.8, 0.156);
        assertFalse(asks());
    }

    @Test
    void aPlaceIsWorkOnWhicheverSideItWasFound() {
        c.showOtherSide();
        model.setViewport(new Viewport(0, 0, JULIA.height() / 9));
        assertFalse(asks());
        model.setViewport(new Viewport(0, 0, JULIA.height() / 10));
        assertTrue(asks());
        c.showOtherSide();
        assertTrue(asks(), "the place on the other side would be lost");
        document.newScene();
        model.setViewport(PLACE);
        c.showOtherSide();
        assertTrue(asks());
        document.newScene();
        model.setFinalQuality(new Quality(9999, 2));
        c.showOtherSide();
        assertTrue(asks());
    }

    @Test
    void aRenderOpensTheSideItWasMadeOf() {
        c.open(0, 1);
        model.setPreviewQuality(new Quality(444, 1));
        var julia = model.state().renderSettings(OptionalInt.empty());
        c.showOtherSide();
        model.setPreviewQuality(new Quality(2222, 1));
        var map = model.state().renderSettings(OptionalInt.empty());
        dialogs.answer = UnsavedChanges.DISCARD;
        assertTrue(document.openRender(julia, model.coloring()));
        assertFalse(c.isMapShown());
        assertC(0, 1);
        assertEquals(julia, model.state().renderSettings(OptionalInt.empty()));
        assertEquals(444, model.state().previewQuality().iterationLimit(), "that of this side");
        assertTrue(document.openRender(map, model.coloring()));
        assertTrue(c.isMapShown());
        assertEquals(map, model.state().renderSettings(OptionalInt.empty()));
    }

    @Test
    void newScenesUseTheLastFinalQualityOfEachSide() {
        settings.setFinalRender(JuliaFractal.INSTANCE, model.state().outputSize(), new Quality(777, 3));
        document.newScene();
        assertEquals(new Quality(5000, 2), model.state().finalQuality());
        c.showOtherSide();
        assertEquals(new Quality(777, 3), model.state().finalQuality());
    }

    @Test
    void saysWhichPictureItIs() {
        assertEquals("Mandelbrot set", model.content().summary());
        c.open(-0.390541, -0.586788);
        assertEquals("Julia set of c = -0.390541 - 0.586788i", model.content().summary());
        assertEquals("c = -0.390541 - 0.586788i", model.content().status());
    }
}
