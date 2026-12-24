package lu.unreal.fractals.app;

import lu.unreal.fractals.coloring.ColorModel;
import lu.unreal.fractals.engine.Cancellation;
import lu.unreal.fractals.engine.Channel;
import lu.unreal.fractals.engine.PreviewFrame;
import lu.unreal.fractals.engine.PreviewRequest;
import lu.unreal.fractals.engine.RenderEngine;
import lu.unreal.fractals.engine.TileColoring;
import lu.unreal.fractals.engine.TileData;
import lu.unreal.fractals.engine.TileKernel;
import lu.unreal.fractals.engine.TileRegion;
import lu.unreal.fractals.fractal.newton.Root;
import lu.unreal.fractals.scene.Quality;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The test thread plays the part of the JavaFX thread and decides when to take deliveries. */
@Timeout(value = 30, threadMode = Timeout.ThreadMode.SEPARATE_THREAD)
class LivePreviewTest {

    private final BlockingQueue<Runnable> uiActions = new LinkedBlockingQueue<>();
    private final ExplorerModel model = new ExplorerModel();
    private final NewtonModel newton = new NewtonModel(model);
    private LivePreview preview;
    private final List<HeldUpColoring> heldUp = new ArrayList<>();

    private void create(PictureColoring coloring) {
        preview = new LivePreview(RenderEngine.forPreview(), coloring, uiActions::add);
        model.setCanvas(100, 60, 1);
    }

    private void show() {
        preview.show(model.previewRequestProperty().get(), model.state().pictureSource());
    }

    /** Takes deliveries until the current request has its final picture. */
    private PaintedFrame waitForFinalPicture() throws InterruptedException {
        PaintedFrame frame;
        do {
            uiActions.take().run();
            frame = preview.frameProperty().get();
        } while (frame == null || !frame.isFinal() || frame.request() != model.previewRequestProperty().get());
        return frame;
    }

    private PaintedFrame waitForColoring(PictureColoring coloring) throws InterruptedException {
        while (preview.frameProperty().get().coloring() != coloring) {
            uiActions.take().run();
        }
        return preview.frameProperty().get();
    }

    /** Everything in one color. */
    private static PictureColoring plain(int argb) {
        return source -> (data, colors) -> Arrays.fill(colors, argb);
    }

    @AfterEach
    void close() {
        heldUp.forEach(coloring -> coloring.release.countDown()); // or else closing would wait forever after a failure
        preview.close();
    }

    @Test
    void refinesToTheFinalPictureWithTheRequestedSamples() throws InterruptedException {
        create(model.sceneColoring());
        model.setPreviewQuality(new Quality(100, 2));
        show();
        PaintedFrame frame = waitForFinalPicture();
        assertSame(model.previewRequestProperty().get(), frame.request());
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
        create(model.sceneColoring());
        show();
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
        create(model.sceneColoring());
        show();
        Runnable delivery = uiActions.take();
        preview.close();
        delivery.run();
        assertNull(preview.frameProperty().get());
        show(); // is ignored
        preview.recolor(plain(1)); // and so is this
        assertNull(preview.calculatedFrame());
    }

    /** The picture was not final when it was stopped, and neither its refinement nor anything else follows. */
    @Test
    void stopsUntilTheNextRequest() throws InterruptedException {
        create(model.sceneColoring());
        CountDownLatch started = new CountDownLatch(1);
        AtomicBoolean cancelled = new AtomicBoolean();
        TileKernel endless = new TileKernel() {
            @Override
            public List<Channel> channels() {
                return model.previewRequestProperty().get().kernel().channels();
            }

            @Override
            public boolean compute(TileRegion region, TileData out, Cancellation cancel) {
                started.countDown();
                while (!cancel.isCancelled()) {
                    Thread.onSpinWait();
                }
                cancelled.set(true);
                return false;
            }
        };
        preview.show(new PreviewRequest(endless, model.viewport(), 100, 60, 1), model.state().pictureSource());
        started.await();
        preview.stop();
        while (!cancelled.get()) {
            Thread.sleep(1); // the test has a time limit
        }
        assertNull(preview.frameProperty().get());
        assertTrue(uiActions.isEmpty());
        show();
        waitForFinalPicture();
    }

    /** A picture for the old roots must not use the colors of the new ones, which may even be fewer. */
    @Test
    void everyPictureUsesTheColorsOfItsOwnRoots() throws InterruptedException {
        create(model.sceneColoring());
        show();
        newton.removeRoot(1);
        newton.removeRoot(2);
        preview.recolor(model.sceneColoring());
        show();
        PaintedFrame shown = waitForFinalPicture();
        assertNull(preview.failureProperty().get());
        int rgb = shown.argb()[0];
        assertTrue((rgb >> 8 & 0xFF) > (rgb >> 16 & 0xFF) && (rgb >> 8 & 0xFF) > (rgb & 0xFF), "the green root is left");
    }

    /** With supersampling, because recoloring has to average the samples too. */
    @Test
    void recoloringGivesTheSamePictureAsCalculatingButCalculatesNothing() throws InterruptedException {
        create(model.sceneColoring());
        model.setPreviewQuality(new Quality(100, 2));
        show();
        waitForFinalPicture();
        PreviewFrame values = preview.calculatedFrame();
        for (ColorModel colorModel : model.coloring().models()) {
            model.setColorModel(colorModel);
            newton.setRootColor(1, newton.roots().colors().getFirst() ^ 0x3F0000);
            preview.recolor(model.sceneColoring());
            PaintedFrame recolored = waitForColoring(model.sceneColoring());
            assertSame(values, preview.calculatedFrame());
            assertTrue(recolored.isFinal());
            int[] expected = PaintedFrame.paint(values, model.sceneColoring(), model.state().pictureSource()).argb();
            assertTrue(Arrays.equals(expected, recolored.argb()), colorModel.id());
        }
    }

    /** The first recoloring is held up until others are waiting. Of those only the last one is painted. */
    @Test
    void onlyTheNewestOfManyColoringsIsPainted() throws InterruptedException {
        create(plain(0xFF000000));
        show();
        waitForFinalPicture();
        CountDownLatch started = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        PictureColoring slow = source -> {
            started.countDown();
            await(release);
            return (data, colors) -> Arrays.fill(colors, 0xFF000001);
        };
        preview.recolor(slow);
        started.await();
        preview.recolor(source -> {
            throw new AssertionError("was replaced before it was used");
        });
        PictureColoring last = plain(0xFF000003);
        preview.recolor(last);
        release.countDown();
        assertEquals(0xFF000003, waitForColoring(last).argb()[0]);
        assertNull(preview.failureProperty().get());
        preview.close();
        assertTrue(uiActions.isEmpty(), "nothing older follows");
    }

    /**
     * The painting of an old picture is held up until the next picture was calculated. That one has to wait; if it did not,
     * the old picture would replace it afterwards.
     */
    @Test
    void aSlowRecoloringNeverReplacesANewerPicture() throws InterruptedException {
        create(plain(0xFF000000));
        show();
        PaintedFrame first = waitForFinalPicture();
        HeldUpColoring slow = heldUp(0xFF000001);
        preview.recolor(slow);
        slow.started.await();
        model.zoomAt(10, 10, 2);
        show();
        PreviewRequest wanted = model.previewRequestProperty().get();
        while (!isPaintingBlocked() && !isShownInFull(wanted)) {
            Runnable action = uiActions.poll(1, TimeUnit.MILLISECONDS);
            if (action != null) {
                action.run();
            }
        }
        // Painting with these colors can only begin after the slow painting has ended.
        HeldUpColoring newest = heldUp(0xFF000002);
        preview.recolor(newest);
        slow.release.countDown();
        newest.started.await();
        boolean newPictureSeen = preview.frameProperty().get().request() == wanted;
        while (!uiActions.isEmpty()) {
            uiActions.take().run();
        }
        assertFalse(newPictureSeen && preview.frameProperty().get().request() == first.request(),
                "went back to the old picture");
        newest.release.countDown();
        while (!isShownInFull(wanted) || preview.frameProperty().get().coloring() != newest) {
            uiActions.take().run();
            PaintedFrame shown = preview.frameProperty().get();
            assertTrue(shown.request() == first.request() || shown.coloring() == newest, "a new picture in old colors");
        }
    }

    /** The old picture is painted in the current colors after the values of the new one have replaced its values. */
    @Test
    void aSlowRecoloringDoesNotMakeANewPictureLookPainted() throws InterruptedException {
        create(plain(0xFF000000));
        show();
        waitForFinalPicture();
        boolean onePass = false;
        while (!onePass) { // a second pass would paint in any case; there is none once the calculation is known to be fast
            HeldUpColoring slow = heldUp(0xFF000001);
            preview.recolor(slow);
            slow.started.await();
            PreviewFrame old = preview.calculatedFrame();
            model.zoomAt(10, 10, 1.01);
            show();
            while (preview.calculatedFrame() == old) {
                Thread.sleep(1); // the test has a time limit
            }
            onePass = preview.calculatedFrame().isFinal();
            slow.release.countDown();
            waitForFinalPicture(); // would never come
        }
    }

    private HeldUpColoring heldUp(int argb) {
        HeldUpColoring coloring = new HeldUpColoring(argb);
        heldUp.add(coloring);
        return coloring;
    }

    private boolean isShownInFull(PreviewRequest request) {
        PaintedFrame shown = preview.frameProperty().get();
        return shown.isFinal() && shown.request() == request;
    }

    /** Whether a thread of the engine waits until another one has finished painting. */
    private static boolean isPaintingBlocked() {
        return Thread.getAllStackTraces().entrySet().stream().anyMatch(entry -> entry.getKey().getName().startsWith("preview-")
                && entry.getKey().getState() == Thread.State.BLOCKED
                && Arrays.stream(entry.getValue()).anyMatch(call -> call.getClassName().equals(LivePreview.class.getName())
                        && call.getMethodName().equals("paint")));
    }

    /** Everything in one color, but the first use waits until it is released. */
    private static final class HeldUpColoring implements PictureColoring {

        final CountDownLatch started = new CountDownLatch(1);
        final CountDownLatch release = new CountDownLatch(1);
        private final AtomicBoolean used = new AtomicBoolean();
        private final int argb;

        HeldUpColoring(int argb) {
            this.argb = argb;
        }

        @Override
        public TileColoring forPicture(PictureSource source) {
            if (!used.getAndSet(true)) {
                started.countDown();
                LivePreviewTest.await(release);
            }
            return (data, colors) -> Arrays.fill(colors, argb);
        }
    }

    @Test
    void aRunningCalculationAppearsInTheNewestColors() throws InterruptedException {
        create(model.sceneColoring());
        show();
        PictureColoring newest = plain(0xFF000002);
        preview.recolor(newest);
        waitForFinalPicture();
        assertEquals(0xFF000002, waitForColoring(newest).argb()[0]);
    }

    /** Otherwise the memory limit for supersampling would have to count two pictures. */
    @Test
    void onlyTheValuesOfTheNewestPictureAreKept() throws InterruptedException {
        create(model.sceneColoring());
        model.setPreviewQuality(new Quality(100, 3));
        show();
        waitForFinalPicture();
        PreviewFrame supersampled = preview.calculatedFrame();
        assertEquals(3, supersampled.supersampling());
        model.zoomAt(10, 10, 2);
        show();
        while (preview.frameProperty().get().request() != model.previewRequestProperty().get()) {
            uiActions.take().run();
        }
        assertNotSame(supersampled, preview.calculatedFrame());
        waitForFinalPicture();
        preview.close();
        assertNull(preview.calculatedFrame());
    }

    @Test
    void aFailureIsReportedAndOtherColorsWorkAgain() throws InterruptedException {
        TileColoring broken = (data, argb) -> {
            throw new IllegalStateException("broken");
        };
        create(source -> broken);
        show();
        uiActions.take().run();
        Throwable failure = preview.failureProperty().get();
        assertNotNull(failure);
        assertTrue(StatusText.message(failure, ExplorerModel.Limit.NONE).contains("broken"));
        assertNull(preview.frameProperty().get());

        preview.recolor(model.sceneColoring());
        waitForFinalPicture();
        assertNull(preview.failureProperty().get());
        assertSame(model.sceneColoring(), preview.frameProperty().get().coloring());
    }

    @Test
    void recoloringDoesNotHideThatTheCalculationFailed() throws InterruptedException {
        create(model.sceneColoring());
        show();
        waitForFinalPicture();
        PreviewRequest request = model.previewRequestProperty().get();
        PreviewRequest failing = new PreviewRequest(new FailingKernel(request.kernel().channels()), request.viewport(), 100,
                60, 1);
        preview.show(failing, model.state().pictureSource());
        while (preview.failureProperty().get() == null) {
            uiActions.take().run();
        }
        PictureColoring other = plain(0xFF000005);
        preview.recolor(other);
        waitForColoring(other);
        assertNotNull(preview.failureProperty().get());
    }

    private static void await(CountDownLatch latch) {
        try {
            latch.await();
        } catch (InterruptedException e) {
            throw new IllegalStateException(e);
        }
    }
}
