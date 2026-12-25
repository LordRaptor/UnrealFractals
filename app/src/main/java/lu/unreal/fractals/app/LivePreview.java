package lu.unreal.fractals.app;

import javafx.beans.property.ReadOnlyObjectProperty;
import javafx.beans.property.ReadOnlyObjectWrapper;
import lu.unreal.fractals.engine.PreviewFrame;
import lu.unreal.fractals.engine.PreviewListener;
import lu.unreal.fractals.engine.PreviewRenderer;
import lu.unreal.fractals.engine.PreviewRequest;
import lu.unreal.fractals.engine.RenderEngine;
import lu.unreal.fractals.engine.SampleGrid;
import lu.unreal.fractals.engine.Tile;
import lu.unreal.fractals.engine.TileKernel;
import lu.unreal.fractals.engine.TileRegion;

import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Calculates and colors pictures in the background and hands them to the user interface.
 *
 * <p>The values of the newest picture are kept, so that new colors need no calculation. Painting always takes the newest
 * values and the newest colors, and only one painting is done at a time. So no picture is ever replaced by an older one,
 * and changes that arrive while painting are covered together by the next one.
 *
 * <p>Everything public to the views happens on the JavaFX thread. If pictures are finished faster than that thread can
 * take them, only the newest one is delivered, so that work never piles up there.
 */
final class LivePreview implements AutoCloseable {

    private final RenderEngine engine;
    private final PreviewRenderer renderer;
    private final ExecutorService recolorer = Executors.newSingleThreadExecutor(
            Thread.ofPlatform().name("recoloring").daemon().factory());
    /** What each kernel was made for. An older picture may still be calculated while the scene already changed. */
    private final Map<TileKernel, PictureSource> sources = Collections.synchronizedMap(new WeakHashMap<>());
    private final Executor uiThread;

    private final ReadOnlyObjectWrapper<PaintedFrame> frame = new ReadOnlyObjectWrapper<>();
    private final ReadOnlyObjectWrapper<Throwable> failure = new ReadOnlyObjectWrapper<>();

    /** Held while painting. Never taken by the JavaFX thread. */
    private final Object paintLock = new Object();

    // Everything below is guarded by this object's lock, which is never held for long.

    /** The values to paint. Replaced by every new picture, so that at most one with supersampling is in memory. */
    private PreviewFrame calculated;
    private PictureColoring coloring;
    /** The coloring with which {@link #calculated} was painted; null if it was not painted yet. */
    private PictureColoring paintedColoring;
    private boolean recoloringPending;

    // What the next delivery will bring.
    private boolean deliveryPending;
    private PaintedFrame newFrame;
    private PreviewFrame newValues;
    private Throwable calculationFailure;
    private Throwable paintingFailure;

    /**
     * The values of the picture in {@link #frame}, only used on the JavaFX thread. Before values with supersampling are calculated,
     * a smaller picture replaces the older ones here, too.
     */
    private PreviewFrame shownValues;

    private volatile boolean closed;

    /**
     * @param engine   used only here, and closed together with this
     * @param coloring how to color until {@link #recolor} is called
     * @param uiThread runs actions on the JavaFX thread, normally {@code Platform::runLater}
     */
    LivePreview(RenderEngine engine, PictureColoring coloring, Executor uiThread) {
        this.engine = engine;
        renderer = new PreviewRenderer(engine, new Listener());
        this.coloring = coloring;
        this.uiThread = uiThread;
    }

    /** The newest picture; null until there is one. */
    ReadOnlyObjectProperty<PaintedFrame> frameProperty() {
        return frame.getReadOnlyProperty();
    }

    /**
     * What was calculated for this place in the picture being shown, or null if it is not in there.
     *
     * @param re in the complex plane, because the picture may be older than the view
     */
    CalculatedSample sampleAt(double re, double im) {
        if (shownValues == null) {
            return null;
        }
        SampleGrid grid = shownValues.grid();
        double x = Math.floor((re - grid.centerRe()) / grid.unitsPerSample() + grid.width() / 2.0);
        double y = Math.floor((grid.centerIm() - im) / grid.unitsPerSample() + grid.height() / 2.0);
        for (Tile tile : shownValues.tiles()) {
            TileRegion region = tile.region();
            if (x >= region.x() && x < region.x() + region.width() && y >= region.y() && y < region.y() + region.height()) {
                return new CalculatedSample(frame.get().source(), tile.data(),
                        ((int) y - region.y()) * region.width() + (int) x - region.x());
            }
        }
        return null;
    }

    /** Why the latest calculation or coloring failed; null if it did not. */
    ReadOnlyObjectProperty<Throwable> failureProperty() {
        return failure.getReadOnlyProperty();
    }

    /**
     * Starts calculating this and returns at once.
     *
     * @param source what the kernel of the request was made for
     */
    void show(PreviewRequest request, PictureSource source) {
        if (!closed) {
            sources.put(request.kernel(), source);
            renderer.update(request);
        }
    }

    /** Stops calculating until {@link #show} is called again. The picture stays. */
    void stop() {
        if (!closed) {
            renderer.stop();
        }
    }

    /** Uses these colors from now on, also for the current picture. Returns at once and does not calculate anything. */
    synchronized void recolor(PictureColoring newColoring) {
        coloring = newColoring;
        if (!closed && calculated != null && !recoloringPending) {
            recoloringPending = true;
            recolorer.execute(this::recolorNow);
        }
    }

    private void recolorNow() {
        synchronized (this) {
            recoloringPending = false; // later changes need another run
        }
        paint();
    }

    /** Paints the newest values with the newest colors, unless that was already done. */
    private void paint() {
        synchronized (paintLock) {
            PreviewFrame values;
            PictureColoring colors;
            synchronized (this) {
                if (closed || calculated == null || coloring == paintedColoring) {
                    return;
                }
                values = calculated;
                colors = coloring;
            }
            PictureSource source = sources.get(values.request().kernel());
            if (!colors.fits(source)) {
                return; // another fractal was chosen, whose own picture will follow
            }
            PaintedFrame painted = null;
            Throwable problem = null;
            try {
                painted = PaintedFrame.paint(values, colors, source);
            } catch (Throwable e) {
                problem = e;
            }
            synchronized (this) {
                if (values == calculated) {
                    paintedColoring = colors;
                }
                paintingFailure = problem;
                deliverLater(painted, values);
            }
        }
    }

    /** Stops all calculations and waits for the threads to end. */
    @Override
    public void close() {
        synchronized (this) {
            closed = true;
            calculated = null;
        }
        recolorer.shutdown();
        renderer.close();
        engine.close();
        recolorer.close();
    }

    /** @param values those of the picture, if there is one */
    private synchronized void deliverLater(PaintedFrame finished, PreviewFrame values) {
        if (finished != null) {
            newFrame = finished;
            newValues = values;
        }
        if (!deliveryPending) {
            deliveryPending = true;
            uiThread.execute(this::deliver);
        }
    }

    /** For tests: the picture that the next delivery will bring, or null. */
    synchronized PaintedFrame waitingFrame() {
        return newFrame;
    }

    /** For tests: the values that are kept for recoloring, or null. */
    synchronized PreviewFrame calculatedFrame() {
        return calculated;
    }

    private void deliver() {
        PaintedFrame finished;
        PreviewFrame values;
        Throwable cause;
        synchronized (this) {
            deliveryPending = false;
            finished = newFrame;
            values = newValues;
            cause = calculationFailure != null ? calculationFailure : paintingFailure;
            newFrame = null;
            newValues = null;
        }
        if (closed) {
            return;
        }
        if (finished != null) {
            shownValues = values;
            frame.set(finished);
        }
        failure.set(cause);
    }

    /** Called on the threads of the engine. */
    private final class Listener implements PreviewListener {

        /** Paints before returning, so that the next calculation waits and the resolution adapts to the whole effort. */
        @Override
        public void frameReady(PreviewFrame finished) {
            synchronized (LivePreview.this) {
                if (closed) {
                    return;
                }
                calculated = finished;
                paintedColoring = null;
                calculationFailure = null;
            }
            paint();
        }

        @Override
        public void failed(PreviewRequest request, Throwable cause) {
            synchronized (LivePreview.this) {
                calculationFailure = cause;
                deliverLater(null, null);
            }
        }
    }
}
