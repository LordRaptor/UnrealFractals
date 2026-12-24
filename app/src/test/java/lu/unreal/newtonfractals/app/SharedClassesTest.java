package lu.unreal.newtonfractals.app;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * All classes of the app are in one package, because otherwise most of them would have to be public. So the compiler does not
 * notice when a shared class uses something of a single fractal, but this test does.
 */
class SharedClassesTest {

    private static final Path SOURCES = Path.of("src/main/java/lu/unreal/newtonfractals/app");
    /** The classes of a single fractal in the app begin like this. */
    private static final Pattern OF_ONE_FRACTAL = Pattern.compile("(Newton|Root|Factor|Polynomial|Mandelbrot).*");

    @Test
    void onlyTheListOfModulesMentionsASingleFractal() {
        Pattern use = use();
        List<String> found = classes().stream().filter(name -> !OF_ONE_FRACTAL.matcher(name).matches())
                .filter(name -> use.matcher(read(SOURCES.resolve(name + ".java"))).find()).toList();
        assertEquals(List.of("FractalModules"), found);
    }

    /** Whole words, so that the text "Factor A" would be found, but not the factor of a preview. */
    @Test
    void everyClassOfASingleFractalWouldBeFound() {
        Pattern use = use();
        for (String line : List.of("        Factor a = new Factor(1, 0);", "        VBox roots = new RootsSection(newton);",
                "    private RootList roots;", "import lu.unreal.newtonfractals.fractal.newton.ByRootModel;",
                "import lu.unreal.newtonfractals.fractal.mandelbrot.MandelbrotFractal;")) {
            assertTrue(use.matcher(line).find(), line);
        }
        for (String line : List.of("        int factor = frame.factor();", "        double zoomFactor = 1.2;")) {
            assertFalse(use.matcher(line).find(), line);
        }
    }

    /** The name of any class of a single fractal, or anything from its package in the core. */
    private static Pattern use() {
        String names = classes().stream().filter(name -> OF_ONE_FRACTAL.matcher(name).matches()).collect(Collectors.joining("|"));
        return Pattern.compile("\\b(" + names + ")\\b|\\bfractal\\.(newton|mandelbrot)\\b");
    }

    private static List<String> classes() {
        try (Stream<Path> files = Files.list(SOURCES)) {
            return files.map(file -> file.getFileName().toString().replaceFirst("\\.java$", "")).sorted().toList();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static String read(Path file) {
        try {
            return Files.readString(file);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
