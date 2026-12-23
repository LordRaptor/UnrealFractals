package lu.unreal.newtonfractals.app;

import lu.unreal.newtonfractals.engine.PreviewRequest;
import lu.unreal.newtonfractals.engine.TileColoring;
import lu.unreal.newtonfractals.scene.Quality;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The test thread plays the part of the JavaFX thread and decides when to take deliveries. */
@Timeout(value = 30, threadMode = Timeout.ThreadMode.SEPARATE_THREAD)
class LivePreviewTest {

    private final BlockingQueue<Runnable> uiActions = new LinkedBlockingQueue<>();
    private final ExplorerModel model = new ExplorerModel();
    private LivePreview preview;
    private TileColoring coloring;

    private void create(TileColoring coloring) {
        this.coloring = coloring;
        preview = new LivePreview(uiActions::add);
        model.setCanvas(100, 60, 1);
    }

    @AfterEach
    void close() {
        preview.close();
    }

    @Test
    void refinesToTheFinalPictureWithTheRequestedSamples() throws InterruptedException {
        create(model.coloring());
        model.setPreviewQuality(new Quality(100, 2));
        PreviewRequest request = model.previewRequestProperty().get();
        preview.show(request, coloring);
        PaintedFrame frame;
        do {
            uiActions.take().run();
            frame = preview.frameProperty().get();
        } while (!frame.isFinal());
        assertSame(request, frame.request());
        assertEquals(2, frame.supersampling());
        assertEquals(100, frame.width());
        assertEquals(60, frame.height());
        assertEquals(200, frame.grid().width());
        for (int color : frame.argb()) {
            assertEquals(0xFF, color >>> 24);
        }
    }

    @Test
    void aBusyUserInterfaceGetsOnlyTheNewestPicture() throws InterruptedException {
        create(model.coloring());
        preview.show(model.previewRequestProperty().get(), coloring);
        // Both the reduced and the final picture are finished before the first is taken.
        while (preview.waitingFrame() == null || !preview.waitingFrame().isFinal()) {
            Thread.sleep(5); // the test has a time limit
        }
        assertEquals(1, uiActions.size());
        uiActions.take().run();
        assertTrue(preview.frameProperty().get().isFinal(), "the newest picture is delivered");
    }

    @Test
    void nothingArrivesAfterClosing() throws InterruptedException {
        create(model.coloring());
        preview.show(model.previewRequestProperty().get(), coloring);
        Runnable delivery = uiActions.take();
        preview.close();
        delivery.run();
        assertNull(preview.frameProperty().get());
        preview.show(model.previewRequestProperty().get(), coloring); // is ignored
    }

    /** A picture for the old roots must not use the colors of the new ones, which may even be fewer. */
    @Test
    void everyPictureUsesTheColorsOfItsOwnRoots() throws InterruptedException {
        create(model.coloring());
        PreviewRequest threeRoots = model.previewRequestProperty().get();
        preview.show(threeRoots, model.coloring());
        model.removeRoot(1);
        model.removeRoot(2);
        preview.show(model.previewRequestProperty().get(), model.coloring());
        while (preview.frameProperty().get() == null || !preview.frameProperty().get().isFinal()) {
            uiActions.take().run();
            assertNull(preview.failureProperty().get());
        }
        PaintedFrame shown = preview.frameProperty().get();
        assertSame(model.previewRequestProperty().get(), shown.request());
        int rgb = shown.argb()[0];
        assertTrue((rgb >> 8 & 0xFF) > (rgb >> 16 & 0xFF) && (rgb >> 8 & 0xFF) > (rgb & 0xFF), "the green root is left");
    }

    @Test
    void aFailureIsReportedAndTheNextChangeWorksAgain() throws InterruptedException {
        TileColoring colors = model.coloring();
        IllegalStateException problem = new IllegalStateException("broken");
        boolean[] broken = {true};
        create((data, argb) -> {
            if (broken[0]) {
                throw problem;
            }
            colors.color(data, argb);
        });
        preview.show(model.previewRequestProperty().get(), coloring);
        uiActions.take().run();
        Throwable failure = preview.failureProperty().get();
        assertNotNull(failure);
        assertTrue(StatusText.message(failure, ExplorerModel.Limit.NONE).contains("broken"));
        assertNull(preview.frameProperty().get());

        broken[0] = false;
        model.zoomAt(10, 10, 2);
        preview.show(model.previewRequestProperty().get(), coloring);
        uiActions.take().run();
        assertNull(preview.failureProperty().get());
        assertNotNull(preview.frameProperty().get());
        assertFalse(preview.frameProperty().get().argb().length == 0);
    }
}
