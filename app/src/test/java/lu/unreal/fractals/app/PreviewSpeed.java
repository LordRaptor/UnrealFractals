package lu.unreal.fractals.app;

import javafx.animation.AnimationTimer;
import javafx.stage.Stage;
import lu.unreal.fractals.coloring.NumberSetting;
import lu.unreal.fractals.engine.Viewport;
import lu.unreal.fractals.fractal.newton.ByRootModel;
import lu.unreal.fractals.fractal.newton.NewtonFractal;
import lu.unreal.fractals.fractal.newton.NovaMapFractal;
import lu.unreal.fractals.fractal.newton.Root;
import lu.unreal.fractals.scene.ImageSize;
import lu.unreal.fractals.scene.Quality;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.OptionalInt;
import java.util.TreeMap;
import java.util.stream.IntStream;
import java.util.stream.Stream;

/**
 * Measures how fluid the preview is in the real window: the viewport, a root or a color setting is changed before every screen update, as
 * if it was dragged, and every new picture on the screen is counted. Run it with {@code gradlew :app:previewSpeed}; it takes about
 * three minutes, or less for only one fractal with {@code -Ponly=nova} or {@code -Ponly=newton-map}. See
 * docs/benchmarks/preview.md.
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

    private enum Dragged {
        PICTURE("the picture"), ROOT("a root"), COLOR_SETTING("a color setting"),
        /** On the Julia side, this changes the large picture. */
        C("c"),
        /** On the map, only the small picture changes, and is what is measured. */
        C_ON_THE_MAP("the marked point, small picture");

        final String text;

        Dragged(String text) {
            this.text = text;
        }
    }

    private record Shown(PaintedFrame frame, double latency) {
    }

    private final ExplorerModel model;
    private final boolean isNova;
    private final RootsModel roots;
    private final Dragged dragged;
    /** Where to drag, or null for the start view. */
    private final Viewport place;
    private ExplorerView view;
    private Stage stage;
    private AnimationTimer mouse;

    // Only used on the JavaFX thread.
    /** By the request or, for a color setting, by the coloring. */
    private final Map<Object, Long> inputTimes = new IdentityHashMap<>();
    /** By what the small picture shows, because its request is only made after the input. */
    private final Map<Object, Long> inputTimesOfC = new HashMap<>();
    private final List<Shown> shown = new ArrayList<>();
    private final List<Double> updateIntervals = new ArrayList<>();
    private long lastUpdate;
    private long lastInput;
    private PaintedFrame lastFrame;

    private PreviewSpeed(int degree, Dragged dragged) {
        this(rootsOnACircle(degree), dragged, null);
    }

    private PreviewSpeed(FractalContent content, Dragged dragged, Viewport place) {
        this.dragged = dragged;
        this.place = place;
        model = new ExplorerModel(FractalModules.OF_THE_APP, content, System::nanoTime);
        isNova = content instanceof NovaContent;
        roots = isNova ? new NovaModel(model) : new NewtonModel(model);
    }

    private static NewtonContent rootsOnACircle(int degree) {
        return NewtonContent.of(IntStream.range(0, degree)
                .mapToObj(k -> new Root(Math.cos(2 * Math.PI * k / degree), Math.sin(2 * Math.PI * k / degree))).toList());
    }

    /** The marked point goes around the largest black disc of the map, close to its edge. */
    private static void measureNova() throws Exception {
        NovaContent map = NovaContent.START;
        NovaContent picture = map.turned(NovaMapFractal.INSTANCE.startViewport());
        new PreviewSpeed(map, Dragged.PICTURE, null).measure("Nova map");
        new PreviewSpeed(map, Dragged.C_ON_THE_MAP, null).measure("Nova map");
        new PreviewSpeed(picture, Dragged.C, null).measure("Nova");
        new PreviewSpeed(picture, Dragged.ROOT, null).measure("Nova");
    }

    /** The root of the map goes around the black areas at about 2.05, and in the picture around where it is at first. */
    private static void measureNewtonMap() throws Exception {
        for (int degree : new int[]{3, 8}) {
            NewtonContent map = rootsOnACircle(degree).turned(NewtonFractal.INSTANCE.startViewport());
            new PreviewSpeed(map, Dragged.PICTURE, null).measure("Map of a root, degree " + degree);
            new PreviewSpeed(map, Dragged.C_ON_THE_MAP, null).measure("Map of a root, degree " + degree);
        }
    }

    public static void main(String[] args) throws Exception {
        if (args.length > 0 && args[0].equals("newton-map")) {
            measureNewtonMap();
            System.exit(0);
        }
        if (args.length > 0 && args[0].equals("nova")) {
            measureNova();
            System.exit(0);
        }
        for (int degree : new int[]{3, 8}) {
            new PreviewSpeed(degree, Dragged.PICTURE).measure("Degree " + degree);
            new PreviewSpeed(degree, Dragged.ROOT).measure("Degree " + degree);
        }
        new PreviewSpeed(MandelbrotModule.INSTANCE.start(), Dragged.PICTURE, null).measure("Mandelbrot");
        new PreviewSpeed(MandelbrotModule.INSTANCE.start(), Dragged.PICTURE, new Viewport(-0.125, 0.744, 0.05))
                .measure("Mandelbrot, edge of the period 3 bulb");
        MandelbrotContent map = MandelbrotContent.START;
        new PreviewSpeed(map, Dragged.C_ON_THE_MAP, null).measure("Mandelbrot");
        new PreviewSpeed(MandelbrotContent.of(map.otherSide().definition()), Dragged.C, null).measure("Julia");
        measureNewtonMap();
        measureNova();
        for (int samples : new int[]{1, 4}) {
            new PreviewSpeed(8, Dragged.COLOR_SETTING).measureRecoloring(samples);
        }
        measureDuringARender();
        System.exit(0);
    }

    private void measure(String title) throws Exception {
        Fx.run(this::open);
        drag(WARM_UP_SECONDS);
        waitForFinalPicture();
        drag(DRAG_SECONDS);
        Fx.run(() -> report(title));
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

    private void measureRecoloring(int samples) throws Exception {
        Fx.run(() -> {
            model.setPreviewQuality(new Quality(100, samples));
            open();
        });
        waitForFinalPicture();
        drag(WARM_UP_SECONDS);
        drag(DRAG_SECONDS);
        Fx.run(() -> {
            print("Dragging a color setting, %d x %d samples per pixel", samples, samples);
            printPictures();
            stage.close();
            view.close();
        });
    }

    /** Exploring has to stay fluid while a final render uses the other processors. */
    private static void measureDuringARender() throws Exception {
        Path folder = Files.createTempDirectory("preview-speed");
        for (Dragged dragged : new Dragged[]{Dragged.PICTURE, Dragged.ROOT}) {
            PreviewSpeed speed = new PreviewSpeed(3, dragged);
            Fx.run(() -> {
                speed.model.setOutputSize(new ImageSize(20_000, 14_000)); // takes longer than the measurement
                speed.open();
                speed.view.exports().start(new ExportModel.Request(new RenderFolders.Choice(folder, dragged.name(), "", null),
                        speed.model.state().renderSettings(OptionalInt.empty()), speed.model.state().coloringWithParts()));
            });
            speed.drag(WARM_UP_SECONDS);
            int before = speed.tilesDone();
            speed.drag(DRAG_SECONDS);
            int after = speed.tilesDone();
            speed.waitForFinalPicture();
            Fx.run(() -> {
                print("During a final render, which finished %d tiles meanwhile:", after - before);
                speed.report("Degree 3");
                speed.view.exports().shutDown();
            });
            Fx.waitFor("the render has stopped", () -> !speed.view.exports().isBusy());
            Fx.run(() -> {
                speed.stage.close();
                speed.view.close();
            });
        }
        try (Stream<Path> files = Files.walk(folder)) {
            for (Path file : files.sorted(Comparator.reverseOrder()).toList()) {
                Files.delete(file);
            }
        }
    }

    private int tilesDone() throws Exception {
        return Fx.call(() -> {
            JobStatus status = view.exports().status();
            if (status.phase() != JobStatus.Phase.CALCULATING) {
                throw new IllegalStateException("The render is not running: " + status);
            }
            return (int) status.done();
        });
    }

    private void open() {
        view = WindowTest.createView(model);
        stage = new Stage();
        stage.setScene(view.scene());
        stage.show();
        stage.setX(0);
        stage.setY(0);
        stage.setWidth(stage.getWidth() + WIDTH - view.previewPane().getWidth());
        stage.setHeight(stage.getHeight() + HEIGHT - view.previewPane().getHeight());
        view.scene().addPostLayoutPulseListener(this::screenUpdated);
        NumberSetting contrast = (NumberSetting) ByRootModel.INSTANCE.settings().stream()
                .filter(setting -> setting.id().equals("contrast")).findFirst().orElseThrow();
        long start = System.nanoTime();
        mouse = new AnimationTimer() {
            @Override
            public void handle(long now) {
                double angle = (System.nanoTime() - start) / 1e9 * 3;
                switch (dragged) {
                    case PICTURE -> model.pan(4 * Math.cos(angle), 4 * Math.sin(angle));
                    case ROOT -> {
                        double re = 1 + 0.4 * Math.cos(angle);
                        double im = 0.4 * Math.sin(angle);
                        roots.moveRoot(1, re, im);
                        view.previewPane().showDragGrid(re, im, false, Notation.POLAR); // as with the real mouse
                    }
                    case COLOR_SETTING -> model.setColorSetting(ByRootModel.INSTANCE, contrast, 2 + Math.sin(angle));
                    case C, C_ON_THE_MAP -> moveC(angle / 3);
                }
                lastInput = System.nanoTime();
                if (dragged == Dragged.C_ON_THE_MAP) {
                    inputTimesOfC.put(model.content().otherSide().definition(), lastInput);
                }
                inputTimes.put(dragged == Dragged.COLOR_SETTING ? model.sceneColoring()
                        : model.previewRequestProperty().get(), lastInput);
            }
        };
    }

    /** Around a disc of the map, from spirals to large areas inside: for the Mandelbrot set, that left of the heart shape. */
    private void moveC(double angle) {
        if (isNova) {
            new NovaModel(model).moveTo(-0.44 + 0.08 * Math.cos(angle), 0.08 * Math.sin(angle));
        } else if (roots instanceof NewtonModel newton && newton.isShown()) {
            newton.moveTo(2.05 + 0.3 * Math.cos(angle), 0.3 * Math.sin(angle));
        } else {
            new MandelbrotModel(model).moveTo(-1 + 0.27 * Math.cos(angle), 0.27 * Math.sin(angle));
        }
    }

    private void drag(double seconds) throws Exception {
        Fx.run(() -> {
            model.resetViewport();
            if (place != null) {
                model.setViewport(place);
            }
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
        PaintedFrame frame = watched().frameProperty().get();
        if (frame != null && frame != lastFrame) {
            lastFrame = frame;
            Long input = dragged == Dragged.C_ON_THE_MAP ? inputTimesOfC.get(frame.source().definition())
                    : inputTimes.get(dragged == Dragged.COLOR_SETTING ? frame.coloring() : frame.request());
            if (input != null) {
                shown.add(new Shown(frame, (now - input) / 1e6));
            }
        }
    }

    private void waitForFinalPicture() throws Exception {
        Fx.waitFor("the final picture is shown", () -> dragged == Dragged.C_ON_THE_MAP
                ? smallPicture().isFinal() && lastFrame == watched().frameProperty().get()
                : lastFrame != null && lastFrame.isFinal()
                && lastFrame.request().equals(model.previewRequestProperty().get()));
    }

    private OtherSidePicture smallPicture() {
        return switch (view.controls()) {
            case NovaControls nova -> nova.otherSide();
            case NewtonControls newton -> newton.otherSide();
            case MandelbrotControls mandelbrot -> mandelbrot.otherSide();
            default -> throw new IllegalStateException("There is no small picture");
        };
    }

    private LivePreview watched() {
        return dragged == Dragged.C_ON_THE_MAP && smallPicture().preview() != null ? smallPicture().preview() : view.preview();
    }

    private void report(String title) {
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
        print("%s, dragging %s, %d x %d pixels", title, dragged.text, geometry.pixelWidth(), geometry.pixelHeight());
        if (dragged == Dragged.C_ON_THE_MAP) {
            print("  of the small picture:");
        }
        print("  pictures by reduction factor: %s, %d changes of it", factors, switches);
        print("  calculating and coloring: %s ms",
                summary(shown.stream().mapToDouble(s -> s.frame().elapsed().toNanos() / 1e6).toArray()));
        printPictures();
    }

    private void printPictures() {
        print("  new pictures while dragging: %.1f per second", shown.size() / DRAG_SECONDS);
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
