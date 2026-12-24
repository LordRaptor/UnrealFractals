package lu.unreal.newtonfractals.app;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * All classes of the app are in one package, because otherwise most of them would have to be public. So the compiler does not
 * notice when a shared class uses something of a single fractal, but this test does.
 */
class SharedClassesTest {

    private static final Path SOURCES = Path.of("src/main/java/lu/unreal/newtonfractals/app");
    /** The classes for Newton fractals in the app begin like this. */
    private static final Pattern OF_NEWTON = Pattern.compile("(Newton|Root|Factor|Polynomial).*");
    private static final Pattern USE_OF_NEWTON =
            Pattern.compile("\\b(Newton|Root|Factor|Polynomial)[A-Z]\\w*|fractal\\.newton\\b");

    @Test
    void onlyTheListOfModulesMentionsNewton() throws IOException {
        List<Path> shared;
        try (Stream<Path> files = Files.list(SOURCES)) {
            shared = files.filter(file -> !OF_NEWTON.matcher(file.getFileName().toString()).matches()).sorted().toList();
        }
        List<String> found = shared.stream().filter(file -> USE_OF_NEWTON.matcher(read(file)).find())
                .map(file -> file.getFileName().toString()).toList();
        assertEquals(List.of("FractalModules.java"), found);
    }

    private static String read(Path file) {
        try {
            return Files.readString(file);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
