package lu.unreal.newtonfractals.export;

import lu.unreal.newtonfractals.coloring.ColorModel;
import lu.unreal.newtonfractals.coloring.Coloring;
import lu.unreal.newtonfractals.engine.RenderEngine;
import lu.unreal.newtonfractals.engine.RenderOutcome;
import lu.unreal.newtonfractals.engine.Viewport;
import lu.unreal.newtonfractals.fractal.FractalDefinition;
import lu.unreal.newtonfractals.fractal.newton.NewtonFormula;
import lu.unreal.newtonfractals.fractal.newton.NewtonFractal;
import lu.unreal.newtonfractals.fractal.newton.Root;
import lu.unreal.newtonfractals.job.Job;
import lu.unreal.newtonfractals.scene.ImageSize;
import lu.unreal.newtonfractals.scene.Quality;
import lu.unreal.newtonfractals.storage.DiskEstimate;
import lu.unreal.newtonfractals.storage.RenderSettings;
import lu.unreal.newtonfractals.storage.StorageException;
import lu.unreal.newtonfractals.storage.StoredRender;

import java.io.IOException;
import java.lang.management.ManagementFactory;
import java.lang.management.MemoryPoolMXBean;
import java.lang.management.MemoryType;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.OptionalInt;
import java.util.function.Supplier;
import java.util.stream.IntStream;
import java.util.stream.Stream;

/**
 * Measures a 60x40 cm print at 300 DPI with 2x2 samples and 8 roots, from the calculation to an image for every color model.
 * Run by hand with {@code gradlew :core:exportSpeed}. The directory keeps the render, about 0.6 GB. If it already has the
 * render, only the check of the tiles and the export are measured.
 */
final class ExportSpeed {

    private ExportSpeed() {
    }

    public static void main(String[] args) throws IOException {
        Path directory = Path.of(args[0]);
        List<Root> roots = IntStream.range(0, 8)
                .mapToObj(i -> new Root(Math.cos(i * Math.PI / 4), Math.sin(i * Math.PI / 4))).toList();
        RenderSettings settings = new RenderSettings(
                new FractalDefinition<>(NewtonFractal.INSTANCE, new NewtonFormula(roots, 1, 0, 1e-6)), Viewport.DEFAULT,
                new Quality(500, 2), new ImageSize(7087, 4724), OptionalInt.of(300));
        Coloring coloring = Coloring.defaults(NewtonFractal.INSTANCE.colorModels());
        long samples = (long) settings.grid().width() * settings.grid().height();
        print("%d million samples, at most %.0f MB, %d threads, heap %d MB", samples / 1_000_000,
                DiskEstimate.of(settings, directory).maxTileBytes() / 1e6, RenderEngine.exportThreads(),
                Runtime.getRuntime().maxMemory() >> 20);

        StoredRender render;
        try {
            render = StoredRender.create(directory, settings, coloring);
            StoredRender created = render;
            measure("calculating", () -> created.calculate(progress -> { }));
        } catch (StorageException e) {
            render = StoredRender.open(directory, List.of(NewtonFractal.INSTANCE));
        }
        StoredRender complete = render;
        long bytes = size(directory.resolve("tiles"));
        print("tiles: %.0f MB, %.2f bytes per sample", bytes / 1e6, (double) bytes / samples);
        measure("checking all tiles", () -> complete.calculate(progress -> { }));
        for (ColorModel model : coloring.models()) {
            String name = model.id() + ".png";
            measure("exporting " + name,
                    () -> ImageExport.start(complete, coloring.withModel(model), name, true, progress -> { }));
            print("  %.1f MB", Files.size(render.imageDirectory().resolve(name)) / 1e6);
        }
    }

    private static void measure(String what, Supplier<Job> work) {
        List<MemoryPoolMXBean> heap = ManagementFactory.getMemoryPoolMXBeans().stream()
                .filter(pool -> pool.getType() == MemoryType.HEAP).toList();
        System.gc();
        heap.forEach(MemoryPoolMXBean::resetPeakUsage);
        long start = System.nanoTime();
        RenderOutcome outcome = work.get().completion().join();
        double seconds = (System.nanoTime() - start) / 1e9;
        long peak = heap.stream().mapToLong(pool -> pool.getPeakUsage().getUsed()).sum();
        print("%s: %.1f s, peak heap at most %d MB, %s", what, seconds, peak >> 20, outcome);
    }

    private static long size(Path directory) throws IOException {
        long size = 0;
        try (Stream<Path> files = Files.list(directory)) {
            for (Path file : files.toList()) {
                size += Files.size(file);
            }
        }
        return size;
    }

    private static void print(String format, Object... arguments) {
        System.out.printf(Locale.ROOT, format + "%n", arguments);
    }
}
