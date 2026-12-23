package lu.unreal.newtonfractals.app;

import lu.unreal.newtonfractals.app.ExplorerModel.Limit;
import lu.unreal.newtonfractals.engine.PreviewRequest;
import lu.unreal.newtonfractals.engine.Viewport;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ExplorerModelTest {

    private final ExplorerModel model = new ExplorerModel();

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
        model.setAspectRatio(AspectRatio.CHOICES.getLast());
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
        model.setSupersampling(4);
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
    void onlyTheIterationLimitNeedsANewKernel() {
        PreviewRequest first = model.previewRequestProperty().get();
        model.zoomAt(1, 1, 2);
        model.setSupersampling(3);
        PreviewRequest second = model.previewRequestProperty().get();
        assertSame(first.kernel(), second.kernel());
        assertEquals(3, second.supersampling());
        assertTrue(model.setIterationLimit(250));
        assertNotSame(first.kernel(), model.previewRequestProperty().get().kernel());
        assertFalse(model.setIterationLimit(0));
        assertFalse(model.setIterationLimit(65_536));
        assertEquals(250, model.iterationLimitProperty().get());
    }
}
