package lu.unreal.newtonfractals.app;

import javafx.geometry.Rectangle2D;
import lu.unreal.newtonfractals.app.ExplorerModel.Limit;
import lu.unreal.newtonfractals.coloring.ChoiceSetting;
import lu.unreal.newtonfractals.coloring.ColorModel;
import lu.unreal.newtonfractals.coloring.ColorSetting;
import lu.unreal.newtonfractals.coloring.NumberSetting;
import lu.unreal.newtonfractals.coloring.Setting;
import lu.unreal.newtonfractals.engine.PreviewRequest;
import lu.unreal.newtonfractals.engine.TileData;
import lu.unreal.newtonfractals.engine.Viewport;
import lu.unreal.newtonfractals.fractal.newton.NewtonFractal;
import lu.unreal.newtonfractals.fractal.newton.NewtonKernel;
import lu.unreal.newtonfractals.fractal.newton.Root;
import lu.unreal.newtonfractals.scene.FrameShape;
import lu.unreal.newtonfractals.scene.ImageSize;
import lu.unreal.newtonfractals.scene.Quality;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Random;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ExplorerModelTest {

    private final ExplorerModel model = new ExplorerModel();
    private final NewtonModel newton = new NewtonModel(model);

    @Test
    void zoomingKeepsThePointUnderThePointer() {
        double re = model.geometry().re(300);
        double im = model.geometry().im(100);
        for (int i = 0; i < 40; i++) {
            assertTrue(model.zoomAt(300, 100, 1.2));
        }
        assertEquals(4 / Math.pow(1.2, 40), model.viewport().height(), 1e-12);
        assertEquals(re, model.geometry().re(300), 1e-12);
        assertEquals(im, model.geometry().im(100), 1e-12);
    }

    @Test
    void panningMovesThePictureWithThePointer() {
        double re = model.geometry().re(300);
        double im = model.geometry().im(100);
        model.pan(50, -20);
        assertEquals(re, model.geometry().re(350), 1e-12);
        assertEquals(im, model.geometry().im(80), 1e-12);
    }

    @Test
    void zoomsToARectangleAndIgnoresAnEmptyOne() {
        assertTrue(model.zoomToRectangle(600, 400, 900, 600));
        assertEquals(new Viewport(0.75, -0.5, 1), model.viewport());
        assertFalse(model.zoomToRectangle(5, 5, 5, 5));
        assertEquals(new Viewport(0.75, -0.5, 1), model.viewport());
    }

    @Test
    void resizingAndAspectRatioKeepCenterAndHeight() {
        Viewport viewport = new Viewport(1, 2, 3);
        model.setViewport(viewport);
        model.setCanvas(500, 900, 1.25);
        model.setFrameShape(FrameShape.SIXTEEN_TO_NINE);
        assertEquals(viewport, model.viewport());
        PreviewRequest request = model.previewRequestProperty().get();
        assertEquals(625, request.width());
        assertEquals(1125, request.height());
    }

    @Test
    void zoomingInStopsAtThePrecisionLimitWithAMessage() {
        model.setViewport(new Viewport(1, 0, 4));
        int steps = 0;
        while (model.zoomAt(600, 400, 2)) {
            assertEquals(Limit.NONE, model.limitProperty().get());
            assertTrue(++steps < 100);
        }
        assertEquals(Limit.PRECISION, model.limitProperty().get());
        assertTrue(model.geometry().isPrecise(1));
        assertFalse(model.zoomToRectangle(600, 400, 610, 410));

        assertTrue(model.zoomAt(600, 400, 0.5));
        assertEquals(Limit.NONE, model.limitProperty().get());
    }

    @Test
    void aViewportBeyondTheLimitAfterResizingCanStillBeLeft() {
        model.setViewport(new Viewport(1, 0, 4));
        while (model.zoomAt(600, 400, 1.1)) {
            assertEquals(Limit.NONE, model.limitProperty().get());
        }
        model.setPreviewQuality(new Quality(100, 4));
        assertEquals(Limit.PRECISION, model.limitProperty().get());
        assertTrue(model.pan(10, 0));
        assertFalse(model.zoomAt(600, 400, 1.1));
        assertTrue(model.zoomAt(600, 400, 0.9));
        assertEquals(Limit.PRECISION, model.limitProperty().get());
        model.resetViewport();
        assertEquals(Limit.NONE, model.limitProperty().get());
    }

    @Test
    void endlessZoomingNeverFails() {
        for (double factor : new double[]{0.5, 2, 1e-300, 1e300, 0}) {
            model.resetViewport();
            int steps = 0;
            while (model.zoomAt(600, 400, factor)) {
                assertTrue(++steps < 1000);
            }
            assertEquals(Limit.RANGE, model.limitProperty().get());
        }
        model.setViewport(new Viewport(0, 0, 1e9));
        while (model.pan(1200, 800)) {
            assertEquals(Limit.NONE, model.limitProperty().get());
        }
        assertEquals(Limit.RANGE, model.limitProperty().get());
    }

    @Test
    void movingTheViewDoesNotNeedANewKernel() {
        PreviewRequest first = model.previewRequestProperty().get();
        model.zoomAt(1, 1, 2);
        model.setPreviewQuality(new Quality(100, 3));
        PreviewRequest second = model.previewRequestProperty().get();
        assertSame(first.kernel(), second.kernel());
        assertEquals(3, second.supersampling());
        model.setPreviewQuality(new Quality(250, 3));
        assertNotSame(first.kernel(), model.previewRequestProperty().get().kernel());
    }

    @Test
    void rootsCanBeAddedMovedAndRemoved() {
        assertTrue(newton.addRoot(new Root(2, 1)));
        int added = newton.selectedRoot();
        assertEquals(new Root(2, 1), position(added));
        assertTrue(newton.moveRoot(added, 3, -1));
        assertEquals(new Root(3, -1), position(added));
        PreviewRequest before = model.previewRequestProperty().get();
        newton.removeRoot(added);
        assertNotSame(before.kernel(), model.previewRequestProperty().get().kernel());
        assertEquals(RootList.NONE, newton.selectedRoot());
        assertEquals(NewtonContent.START_ROOTS, newton.roots().positions());
        assertFalse(newton.moveRoot(added, 0, 0));
        newton.removeRoot(added);
        assertEquals(3, newton.roots().entries().size());
    }

    @Test
    void thereAreAtMostSixtyFourRoots() {
        for (int i = 3; i < 64; i++) {
            assertTrue(newton.addRootInView());
        }
        assertEquals(1, newton.roots().highestMultiplicity(), "new roots do not cover others");
        assertEquals(Limit.NONE, model.limitProperty().get());
        assertFalse(newton.addRootInView());
        assertFalse(newton.addRoot(new Root(0, 0)));
        assertEquals(NewtonModel.TOO_MANY_ROOTS, model.limitProperty().get());
        assertEquals(64, newton.roots().entries().size());
        newton.removeRoot(1);
        assertEquals(Limit.NONE, model.limitProperty().get());
    }

    @Test
    void randomRootsAreSpreadOverTheFrameInOneStep() {
        model.setFrameShape(FrameShape.SQUARE);
        assertTrue(newton.addRandomRoots(20, new Random(1)));
        assertEquals(23, newton.roots().entries().size());
        assertEquals(23, Set.copyOf(newton.roots().colors()).size());
        List<Root> added = newton.roots().positions().subList(3, 23);
        Rectangle2D frame = model.geometry().frame();
        for (Root root : added) {
            assertTrue(frame.contains(model.geometry().x(root.re()), model.geometry().y(root.im())), root.toString());
        }
        for (int i = 0; i < 23; i++) {
            for (int j = 0; j < i; j++) {
                Root a = newton.roots().positions().get(i);
                Root b = newton.roots().positions().get(j);
                double distance = Math.hypot(a.re() - b.re(), a.im() - b.im()) / model.geometry().unitsPerPixel();
                assertTrue(distance > 39, i + " and " + j + " are " + distance + " pixels apart");
            }
        }
        for (int quarter = 0; quarter < 4; quarter++) {
            int q = quarter;
            assertTrue(added.stream().anyMatch(root -> (root.re() > 0) == (q < 2) && (root.im() > 0) == (q % 2 == 0)));
        }
        model.undo();
        assertEquals(NewtonContent.START_ROOTS, newton.roots().positions());
        assertFalse(model.canUndoProperty().get());
    }

    @Test
    void randomRootsStopAtTheLimit() {
        assertTrue(newton.addRandomRoots(64, new Random(1)));
        assertEquals(64, newton.roots().entries().size());
        assertEquals(NewtonModel.TOO_MANY_ROOTS, model.limitProperty().get());
        assertFalse(newton.addRandomRoots(1, new Random(1)));
    }

    /** The view is too small for the usual distance between so many. */
    @Test
    void randomRootsFitIntoASmallView() {
        model.setCanvas(60, 60, 1);
        assertTrue(newton.addRandomRoots(30, new Random(1)));
        assertEquals(33, newton.roots().entries().size());
    }

    @Test
    void valuesOutOfRangeAreRefused() {
        assertFalse(newton.addRoot(new Root(2e9, 0)));
        assertFalse(newton.moveRoot(1, 0, -2e9));
        assertFalse(newton.setFactor(0, 1e10));
        assertEquals(Limit.RANGE, model.limitProperty().get());
        assertFalse(newton.setEpsilon(0));
        assertFalse(newton.setEpsilon(2));
        assertEquals(SceneState.startingWith(NewtonContent.START), model.state());
        model.finishInput();
        assertEquals(Limit.NONE, model.limitProperty().get());
    }

    @Test
    void worksWithoutRoots() {
        for (int id = 1; id <= 3; id++) {
            newton.removeRoot(id);
        }
        assertTrue(newton.roots().isEmpty());
        assertTrue(newton.addRootInView());
        assertEquals(new Root(0, 0), newton.roots().positions().getFirst());
    }

    @Test
    void undoCoversRootsColorsFactorAndViewport() {
        SceneState start = model.state();
        newton.moveRoot(1, 5, 5);
        newton.setRootColor(2, 0x123456);
        newton.setFactor(0.5, 0.5);
        model.setViewport(new Viewport(1, 1, 1));
        newton.removeRoot(3);
        SceneState end = model.state();
        PreviewRequest lastRequest = model.previewRequestProperty().get();
        for (int i = 0; i < 5; i++) {
            assertTrue(model.canUndoProperty().get());
            model.undo();
        }
        assertFalse(model.canUndoProperty().get());
        assertEquals(start, model.state());
        assertEquals(Viewport.DEFAULT, model.geometry().viewport());
        for (int i = 0; i < 5; i++) {
            model.redo();
        }
        assertEquals(end, model.state());
        assertFalse(model.canRedoProperty().get());
        assertEquals(lastRequest.viewport(), model.previewRequestProperty().get().viewport());
    }

    @Test
    void undoKeepsSettingsItDoesNotCover() {
        newton.moveRoot(1, 5, 5);
        model.setFinalQuality(new Quality(700, 3));
        model.setPreviewAtFinalQuality(true);
        model.undo();
        assertEquals(new Quality(700, 3), model.state().finalQuality());
        assertTrue(model.state().previewAtFinalQuality());
        assertEquals(NewtonContent.START_ROOTS, newton.roots().positions());
    }

    @Test
    void undoCoversEpsilon() {
        PreviewRequest before = model.previewRequestProperty().get();
        assertTrue(newton.setEpsilon(1e-3));
        PreviewRequest changed = model.previewRequestProperty().get();
        assertNotSame(before.kernel(), changed.kernel());
        model.undo();
        assertEquals(1e-6, newton.epsilon());
        assertEquals(SceneState.startingWith(NewtonContent.START), model.state());
        assertFalse(model.canUndoProperty().get());
        model.redo();
        assertEquals(1e-3, newton.epsilon());
    }

    @Test
    void aGestureIsOneStepAndCannotBeUndoneHalfway() {
        model.beginGesture();
        newton.moveRoot(1, 2, 2);
        model.undo();
        assertEquals(new Root(2, 2), position(1));
        newton.moveRoot(1, 3, 3);
        model.zoomAt(1, 1, 2);
        model.endGesture();
        assertEquals(new Root(3, 3), position(1));
        newton.moveRoot(1, 4, 4);
        model.undo();
        assertEquals(new Root(3, 3), position(1));
        model.undo();
        assertEquals(new Root(1, 0), position(1));
        assertEquals(Viewport.DEFAULT, model.viewport());
        assertFalse(model.canUndoProperty().get());
    }

    @Test
    void openingASceneEndsAGesture() {
        model.beginGesture();
        newton.moveRoot(1, 2, 2);
        model.load(SceneState.startingWith(NewtonContent.START));
        assertFalse(model.gestureProperty().get());
        newton.moveRoot(1, 3, 3);
        newton.moveRoot(1, 4, 4);
        model.undo();
        assertEquals(new Root(3, 3), position(1));
    }

    /** The end of the first one was lost. */
    @Test
    void aNewGestureEndsTheOneBefore() {
        model.beginGesture();
        newton.moveRoot(1, 2, 2);
        model.beginGesture();
        newton.moveRoot(1, 3, 3);
        model.endGesture();
        model.undo();
        assertEquals(new Root(2, 2), position(1));
        model.undo();
        assertEquals(new Root(1, 0), position(1));
    }

    @Test
    void turningTheWheelWithoutAPauseIsOneStep() {
        long[] now = {0};
        ExplorerModel model = new ExplorerModel(FractalModules.OF_THE_APP, NewtonContent.START, () -> now[0]);
        long pause = ExplorerModel.WHEEL_PAUSE.toNanos();
        for (int i = 0; i < 5; i++) {
            now[0] += pause; // each is short enough, but not their sum
            model.zoomAt(100, 100, 2);
        }
        Viewport first = model.viewport();
        now[0] += pause + 1;
        model.zoomAt(100, 100, 2);
        model.undo();
        assertEquals(first, model.viewport());
        model.undo();
        assertEquals(Viewport.DEFAULT, model.viewport());
    }

    @Test
    void undoingAnAddedRootAlsoEndsItsSelection() {
        newton.addRoot(new Root(2, 1));
        model.undo();
        assertEquals(RootList.NONE, newton.selectedRoot());
    }

    @Test
    void thePreviewCanUseTheFinalQuality() {
        assertEquals(1, model.previewRequestProperty().get().supersampling());
        assertEquals(100, model.previewRequestProperty().get().maxSteps());
        model.setPreviewAtFinalQuality(true);
        assertEquals(2, model.previewRequestProperty().get().supersampling());
        assertEquals(500, model.previewRequestProperty().get().maxSteps());
        model.setFinalQuality(new Quality(700, 3));
        assertEquals(3, model.previewRequestProperty().get().supersampling());
        assertEquals(700, model.previewRequestProperty().get().maxSteps());
    }

    @Test
    void theFrameCanFollowTheOutputSize() {
        model.setFrameShape(FrameShape.OUTPUT_SIZE);
        model.setOutputSize(new ImageSize(300, 100));
        assertEquals(3, model.geometry().aspectRatio().value());
        for (ImageSize extreme : new ImageSize[]{new ImageSize(100_000, 1), new ImageSize(1, 100_000)}) {
            model.setOutputSize(extreme);
            assertTrue(model.geometry().frame().getWidth() > 0);
        }
    }

    @Test
    void changingColorsDoesNotCalculateAnything() {
        PreviewRequest before = model.previewRequestProperty().get();
        SceneColoring first = model.sceneColoring();
        newton.setRootColor(1, 0x123456);
        SceneColoring second = model.sceneColoring();
        assertNotSame(first, second);
        model.setColorModel(smooth());
        assertNotSame(second, model.sceneColoring());
        assertTrue(model.setColorSetting(smooth(), brightness(), 3.0));
        model.resetColorSettings();
        model.undo();
        assertEquals(before, model.previewRequestProperty().get());
        assertSame(before.kernel(), model.previewRequestProperty().get().kernel());
    }

    @Test
    void movingARootOrTheViewDoesNotChangeTheColors() {
        SceneColoring before = model.sceneColoring();
        newton.moveRoot(1, 2, 2);
        model.zoomAt(1, 1, 2);
        model.setColorSetting(smooth(), brightness(), brightness().defaultValue());
        assertSame(before, model.sceneColoring());
        newton.addRoot(new Root(0, 0));
        assertNotSame(before, model.sceneColoring());
    }

    @Test
    void undoCoversTheColorModelAndItsSettings() {
        SceneState start = model.state();
        model.setColorModel(smooth());
        model.setColorSetting(smooth(), brightness(), 3.0);
        model.resetColorSettings();
        assertEquals(1, model.coloring().values().get(brightness()));
        model.undo();
        assertEquals(3, model.coloring().values().get(brightness()));
        model.undo();
        model.undo();
        assertEquals(start, model.state());
        assertFalse(model.canUndoProperty().get());
        assertFalse(model.setColorSetting(smooth(), brightness(), -1.0));
        assertFalse(model.canUndoProperty().get());
    }

    @Test
    void resettingTheSettingsKeepsTheModelAndTheColorsOfTheRoots() {
        newton.setRootColor(1, 0x123456);
        model.setColorSetting(model.coloring().model(), unconverged(), 0xFFFFFF);
        model.resetColorSettings();
        assertEquals(0, model.coloring().values().get(unconverged()));
        assertEquals(0x123456, newton.roots().find(1).orElseThrow().rgb());
    }

    /** Roots are found by their identity, since their order in an older picture can be another one. */
    @Test
    void anOlderPictureGetsTheNewColorsOfItsOwnRoots() {
        model.setColorSetting(model.coloring().model(), strength(), 0.0);
        PictureSource calculated = model.state().pictureSource();
        newton.setRootColor(1, 0x111111);
        newton.removeRoot(1);
        newton.setRootColor(3, 0x333333);
        newton.addRoot(new Root(5, 5));
        TileData data = new TileData(model.coloring().model().channels(), 3, 1);
        System.arraycopy(new byte[]{0, 1, 2}, 0, data.bytes(NewtonKernel.ROOT), 0, 3);
        int[] argb = new int[3];
        model.sceneColoring().forPicture(calculated).color(data, argb);
        List<Integer> original = calculated.parts().stream().<Integer>map(ColoredPart::rgb).toList();
        assertEquals(0xFF000000 | original.get(0), argb[0], "a root that is gone keeps its color");
        assertEquals(0xFF000000 | original.get(1), argb[1]);
        assertEquals(0xFF333333, argb[2]);
    }

    @Test
    void theClassicModelsCanUseTheColorsOfTheRoots() {
        model.setColorModel(smooth());
        ChoiceSetting source = (ChoiceSetting) setting(smooth(), "colorsFrom");
        assertTrue(model.setColorSetting(smooth(), source, source.options().getLast()));
        PreviewRequest request = model.previewRequestProperty().get();
        newton.setRootColor(1, 0x123456);
        assertEquals(request, model.previewRequestProperty().get());
        TileData data = new TileData(smooth().channels(), 1, 1);
        data.floats(NewtonKernel.MAX_ABS)[0] = (float) Math.PI; // the brightest ring
        int[] argb = new int[1];
        model.sceneColoring().forPicture(model.state().pictureSource()).color(data, argb);
        assertEquals(0xFF123456, argb[0]);
    }

    /** The number of iterations that is normal depends on A, so a late picture needs the A that it was calculated with. */
    @Test
    void anOlderPictureIsColoredForItsOwnFormula() {
        newton.setFactor(0.5, 0);
        PictureSource calculated = model.state().pictureSource();
        TileData data = new TileData(model.coloring().model().channels(), 1, 1);
        data.shorts(NewtonKernel.ITERATIONS)[0] = 25;
        int[] expected = new int[1];
        model.sceneColoring().forPicture(calculated).color(data, expected);
        newton.setFactor(1, 0);
        int[] argb = new int[1];
        model.sceneColoring().forPicture(calculated).color(data, argb);
        assertEquals(expected[0], argb[0]);
        model.sceneColoring().forPicture(model.state().pictureSource()).color(data, argb);
        assertTrue((argb[0] & 0xFF) < (expected[0] & 0xFF), "25 iterations are many for A = 1");
    }

    /** Opening a scene gives new identities to roots that may be at the same places as before. */
    @Test
    void aKernelAlwaysStandsForTheSameRoots() {
        newton.removeRoot(1);
        PreviewRequest before = model.previewRequestProperty().get();
        SceneState scene = SceneState.startingWith(NewtonContent.of(newton.roots().positions()));
        model.load(scene);
        assertNotSame(before.kernel(), model.previewRequestProperty().get().kernel());
    }

    private static ColorModel smooth() {
        return NewtonFractal.INSTANCE.colorModels().stream().filter(m -> m.id().equals("classic-smooth")).findFirst()
                .orElseThrow();
    }

    private static NumberSetting brightness() {
        return (NumberSetting) setting(smooth(), "brightness");
    }

    private NumberSetting strength() {
        return (NumberSetting) setting(model.coloring().model(), "strength");
    }

    private ColorSetting unconverged() {
        return (ColorSetting) setting(model.coloring().model(), "unconverged");
    }

    private static Setting<?> setting(ColorModel colorModel, String id) {
        return colorModel.settings().stream().filter(s -> s.id().equals(id)).findFirst().orElseThrow();
    }

    private Root position(int id) {
        return newton.roots().find(id).orElseThrow().position();
    }
}
