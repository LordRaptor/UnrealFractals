package lu.unreal.newtonfractals.app;

import javafx.beans.property.ReadOnlyObjectProperty;
import javafx.beans.property.ReadOnlyObjectWrapper;
import lu.unreal.newtonfractals.engine.PreviewFrame;
import lu.unreal.newtonfractals.engine.PreviewListener;
import lu.unreal.newtonfractals.engine.PreviewRenderer;
import lu.unreal.newtonfractals.engine.PreviewRequest;
import lu.unreal.newtonfractals.engine.RenderEngine;
import lu.unreal.newtonfractals.engine.TileColoring;

import java.util.concurrent.Executor;

/**
 * Calculates and colors pictures in the background and hands them to the user interface.
 *
 * <p>Everything public to the views happens on the JavaFX thread. If pictures are finished faster than that thread can
 * take them, only the newest one is delivered, so that work never piles up there.
 */
final class LivePreview implements AutoCloseable {

    private final RenderEngine engine = RenderEngine.forPreview();
    private final PreviewRenderer renderer = new PreviewRenderer(engine, new Listener());
    private final TileColoring coloring;
    private final Executor uiThread;

    private final ReadOnlyObjectWrapper<PaintedFrame> frame = new ReadOnlyObjectWrapper<>();
    private final ReadOnlyObjectWrapper<Throwable> failure = new ReadOnlyObjectWrapper<>();

    // What the next delivery will bring. Guarded by this object's lock.
    private boolean deliveryPending;
    private PaintedFrame newFrame;
    private Throwable newFailure;

    private volatile boolean closed;

    /** @param uiThread runs actions on the JavaFX thread, normally {@code Platform::runLater} */
    LivePreview(TileColoring coloring, Executor uiThread) {
        this.coloring = coloring;
        this.uiThread = uiThread;
    }

    /** The newest picture; null until there is one. */
    ReadOnlyObjectProperty<PaintedFrame> frameProperty() {
        return frame.getReadOnlyProperty();
    }

    /** Why the latest calculation failed; null if it did not. */
    ReadOnlyObjectProperty<Throwable> failureProperty() {
        return failure.getReadOnlyProperty();
    }

    /** Starts calculating this and returns at once. */
    void show(PreviewRequest request) {
        if (!closed) {
            renderer.update(request);
        }
    }

    /** Stops all calculations and waits for the threads to end. */
    @Override
    public void close() {
        closed = true;
        renderer.close();
        engine.close();
    }

    private synchronized void deliverLater(PaintedFrame finished, Throwable cause) {
        if (finished != null) {
            newFrame = finished;
        }
        newFailure = cause;
        if (!deliveryPending) {
            deliveryPending = true;
            uiThread.execute(this::deliver);
        }
    }

    private void deliver() {
        PaintedFrame finished;
        Throwable cause;
        synchronized (this) {
            deliveryPending = false;
            finished = newFrame;
            cause = newFailure;
            newFrame = null;
        }
        if (closed) {
            return;
        }
        if (finished != null) {
            frame.set(finished);
        }
        failure.set(cause);
    }

    /** Called on the threads of the engine. */
    private final class Listener implements PreviewListener {

        @Override
        public void frameReady(PreviewFrame calculated) {
            deliverLater(PaintedFrame.paint(calculated, coloring), null);
        }

        @Override
        public void failed(PreviewRequest request, Throwable cause) {
            deliverLater(null, cause);
        }
    }
}
