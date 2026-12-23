package lu.unreal.newtonfractals.app;

import javafx.animation.AnimationTimer;
import javafx.stage.Stage;
import lu.unreal.newtonfractals.engine.PreviewRequest;
import lu.unreal.newtonfractals.fractal.newton.Root;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.IntStream;

/**
 * Measures how fluid the preview is in the real window: the viewport or a root is changed before every screen update, as
 * if it was dragged, and every new picture on the screen is counted. Run it with {@code gradlew :app:previewSpeed}; it takes about
 * 45 seconds. See docs/benchmarks/preview.md.
 *
 * <p>Latency is from the change until JavaFX starts drawing the picture that shows it. The graphics card and the screen
 * add their own delay, which cannot be seen from here.
 */
final class PreviewSpeed {

    private static final int WIDTH = 1200;
    private static final int HEIGHT = 800;
    private static final double WARM_UP_SECONDS = 3;
    private static final double DRAG_SECONDS = 4;
    private static final int PAUSES = 5;

    private record Shown(PaintedFrame frame, double latency) {
    }

    private final ExplorerModel model;
    private final boolean movesRoot;
    private ExplorerView view;
    private Stage stage;
    private AnimationTimer mouse;

    // Only used on the JavaFX thread.
    private final Map<PreviewRequest, Long> inputTimes = new IdentityHashMap<>();
    private final List<Shown> shown = new ArrayList<>();
    private final List<Double> updateIntervals = new ArrayList<>();
    private long lastUpdate;
    private long lastInput;
    private PaintedFrame lastFrame;

    /** @param movesRoot whether to drag a root instead of the picture */
    private PreviewSpeed(int degree, boolean movesRoot) {
        this.movesRoot = movesRoot;
        model = new ExplorerModel(IntStream.range(0, degree)
                .mapToObj(k -> new Root(Math.cos(2 * Math.PI * k / degree), Math.sin(2 * Math.PI * k / degree))).toList());
    }

    public static void main(String[] args) throws Exception {
        for (int degree : new int[]{3, 8}) {
            new PreviewSpeed(degree, false).measure(degree);
            new PreviewSpeed(degree, true).measure(degree);
        }
        System.exit(0);
    }

    private void measure(int degree) throws Exception {
        Fx.run(this::open);
        drag(WARM_UP_SECONDS);
        waitForFinalPicture();
        drag(DRAG_SECONDS);
        Fx.run(() -> report(degree));
        double[] pauses = new double[PAUSES];
        for (int i = 0; i < PAUSES; i++) {
            drag(0.3);
            waitForFinalPicture();
            pauses[i] = Fx.call(() -> shown.getLast().latency());
        }
        print("  full resolution after the last change: %s ms", summary(pauses));
        Fx.run(() -> {
            stage.close();
            view.close();
        });
    }

    private void open() {
        view = new ExplorerView(model);
        stage = new Stage();
        stage.setScene(view.scene());
        stage.show();
        stage.setX(0);
        stage.setY(0);
        stage.setWidth(stage.getWidth() + WIDTH - view.previewPane().getWidth());
        stage.setHeight(stage.getHeight() + HEIGHT - view.previewPane().getHeight());
        view.scene().addPostLayoutPulseListener(this::screenUpdated);
        long start = System.nanoTime();
        mouse = new AnimationTimer() {
            @Override
            public void handle(long now) {
                double angle = (System.nanoTime() - start) / 1e9 * 3;
                if (movesRoot) {
                    model.moveRoot(1, 1 + 0.4 * Math.cos(angle), 0.4 * Math.sin(angle));
                } else {
                    model.pan(4 * Math.cos(angle), 4 * Math.sin(angle));
                }
                lastInput = System.nanoTime();
                inputTimes.put(model.previewRequestProperty().get(), lastInput);
            }
        };
    }

    private void drag(double seconds) throws Exception {
        Fx.run(() -> {
            model.resetViewport();
            shown.clear();
            updateIntervals.clear();
            inputTimes.clear();
            lastUpdate = 0;
            model.beginGesture(); // as for a real drag
            mouse.start();
        });
        Thread.sleep((long) (seconds * 1000));
        Fx.run(() -> {
            mouse.stop();
            model.endGesture();
        });
    }

    private void screenUpdated() {
        long now = System.nanoTime();
        if (lastUpdate != 0) {
            updateIntervals.add((now - lastUpdate) / 1e6);
        }
        lastUpdate = now;
        PaintedFrame frame = view.preview().frameProperty().get();
        if (frame != null && frame != lastFrame) {
            lastFrame = frame;
            Long input = inputTimes.get(frame.request());
            if (input != null) {
                shown.add(new Shown(frame, (now - input) / 1e6));
            }
        }
    }

    private void waitForFinalPicture() throws Exception {
        Fx.waitFor("the final picture is shown", () -> lastFrame != null && lastFrame.isFinal()
                && lastFrame.request().equals(model.previewRequestProperty().get()));
    }

    private void report(int degree) {
        Map<Integer, Integer> factors = new TreeMap<>();
        int switches = 0;
        for (int i = 0; i < shown.size(); i++) {
            int factor = shown.get(i).frame().factor();
            factors.merge(factor, 1, Integer::sum);
            if (i > 0 && factor != shown.get(i - 1).frame().factor()) {
                switches++;
            }
        }
        CanvasGeometry geometry = model.geometry();
        print("Degree %d, dragging %s, %d x %d pixels", degree, movesRoot ? "a root" : "the picture", geometry.pixelWidth(), geometry.pixelHeight());
        print("  new pictures while dragging: %.1f per second", shown.size() / DRAG_SECONDS);
        print("  pictures by reduction factor: %s, %d changes of it", factors, switches);
        print("  calculating and coloring: %s ms",
                summary(shown.stream().mapToDouble(s -> s.frame().elapsed().toNanos() / 1e6).toArray()));
        print("  latency: %s ms", summary(shown.stream().mapToDouble(Shown::latency).toArray()));
        print("  time between screen updates: %s ms",
                summary(updateIntervals.stream().mapToDouble(Double::doubleValue).toArray()));
    }

    private static String summary(double[] values) {
        double[] sorted = values.clone();
        Arrays.sort(sorted);
        return String.format(Locale.ROOT, "median %.1f, 95%% below %.1f, longest %.1f", sorted[sorted.length / 2],
                sorted[(int) (sorted.length * 0.95)], sorted[sorted.length - 1]);
    }

    private static void print(String format, Object... values) {
        System.out.println(String.format(Locale.ROOT, format, values));
    }
}
