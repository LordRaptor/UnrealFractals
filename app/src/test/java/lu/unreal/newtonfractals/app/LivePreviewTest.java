package lu.unreal.newtonfractals.app;

import lu.unreal.newtonfractals.engine.PreviewRequest;
import lu.unreal.newtonfractals.engine.TileColoring;
import lu.unreal.newtonfractals.fractal.newton.RootColoring;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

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

    private void create(TileColoring coloring) {
        preview = new LivePreview(coloring, uiActions::add);
        model.setCanvas(100, 60, 1);
    }

    @AfterEach
    void close() {
        preview.close();
    }

    @Test
    void refinesToTheFinalPictureWithTheRequestedSamples() throws InterruptedException {
        create(new RootColoring());
        model.setSupersampling(2);
        PreviewRequest request = model.previewRequestProperty().get();
        preview.show(request);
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
        CountDownLatch painted = new CountDownLatch(2);
        create((data, argb) -> painted.countDown());
        // Both the reduced and the final picture are finished before the first is taken. The canvas is a single tile
        // when reduced, so the second call to the coloring belongs to the next picture.
        model.setCanvas(30, 30, 1);
        preview.show(model.previewRequestProperty().get());
        assertTrue(painted.await(20, TimeUnit.SECONDS));
        preview.close(); // waits for the threads, so every delivery has been made
        assertEquals(1, uiActions.size());
        uiActions.take().run();
        assertNull(preview.frameProperty().get(), "nothing arrives after closing");
        preview.show(model.previewRequestProperty().get());
    }

    @Test
    void aFailureIsReportedAndTheNextChangeWorksAgain() throws InterruptedException {
        RootColoring colors = new RootColoring();
        IllegalStateException problem = new IllegalStateException("broken");
        boolean[] broken = {true};
        create((data, argb) -> {
            if (broken[0]) {
                throw problem;
            }
            colors.color(data, argb);
        });
        preview.show(model.previewRequestProperty().get());
        uiActions.take().run();
        Throwable failure = preview.failureProperty().get();
        assertNotNull(failure);
        assertTrue(StatusText.message(failure, ExplorerModel.Limit.NONE).contains("broken"));
        assertNull(preview.frameProperty().get());

        broken[0] = false;
        model.zoomAt(10, 10, 2);
        preview.show(model.previewRequestProperty().get());
        uiActions.take().run();
        assertNull(preview.failureProperty().get());
        assertNotNull(preview.frameProperty().get());
        assertFalse(preview.frameProperty().get().argb().length == 0);
    }
}
