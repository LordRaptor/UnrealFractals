package lu.unreal.newtonfractals.files;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.AccessDeniedException;
import java.nio.file.Files;
import java.nio.file.FileSystemException;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

class AtomicFilesTest {

    private static final byte[] CONTENT = {1, 2, 3};

    @TempDir
    Path directory;

    @Test
    void theFileAppearsOnlyWhenItIsComplete() throws IOException {
        Path file = directory.resolve("file");
        AtomicFiles.write(file, true, out -> {
            out.write(1);
            out.flush();
            assertFalse(Files.exists(file));
            out.write(2);
        });
        assertEquals(2, Files.size(file));
        assertEquals(Set.of("file"), names());
    }

    @Test
    void aFailureKeepsTheOldFile() throws IOException {
        Path file = Files.writeString(directory.resolve("file"), "old");
        IOException failure = new IOException("disk full");
        assertSame(failure, assertThrows(IOException.class, () -> AtomicFiles.write(file, false, out -> {
            out.write(CONTENT);
            throw failure;
        })));
        assertEquals("old", Files.readString(file));
        assertEquals(Set.of("file"), names());
    }

    @Test
    void waitsUntilAVirusScannerIsDone() throws IOException {
        Path file = Files.writeString(directory.resolve("file"), "old");
        AtomicInteger attempts = new AtomicInteger();
        AtomicFiles.write(file, false, out -> out.write(CONTENT), (from, to) -> {
            switch (attempts.incrementAndGet()) {
                case 1 -> throw new AccessDeniedException(from.toString());
                case 2 -> throw new FileSystemException(from.toString(), null, "used by another process");
                default -> Files.move(from, to, StandardCopyOption.ATOMIC_MOVE);
            }
        }, Duration.ofMinutes(1));
        assertEquals(3, attempts.get());
        assertEquals(3, Files.size(file));
    }

    @Test
    void givesUpAfterAWhile() throws IOException {
        Path file = Files.writeString(directory.resolve("file"), "old");
        assertThrows(AccessDeniedException.class, () -> AtomicFiles.write(file, false, out -> out.write(CONTENT),
                (from, to) -> {
                    throw new AccessDeniedException(from.toString());
                }, Duration.ofMillis(20)));
        assertEquals("old", Files.readString(file));
        assertEquals(Set.of("file"), names());
    }

    @Test
    void doesNotWaitForWhatCannotPass() {
        AtomicInteger attempts = new AtomicInteger();
        assertThrows(NoSuchFileException.class, () -> AtomicFiles.write(directory.resolve("file"), false,
                out -> out.write(CONTENT), (from, to) -> {
                    attempts.incrementAndGet();
                    throw new NoSuchFileException(from.toString());
                }, Duration.ofMinutes(1)));
        assertEquals(1, attempts.get());
    }

    @Test
    void deletesOnlyItsOwnLeftovers() throws IOException {
        for (String name : Set.of("1-2.tile.0123456789abcdef.tmp", "1-2.tile", "notes.tmp", "1-2.tile.tmp",
                "photo.png.0123456789abcdef.tmp", "1-2.tile.0123456789ABCDEF.tmp.txt")) {
            Files.write(directory.resolve(name), CONTENT);
        }
        AtomicFiles.deleteLeftovers(directory, Pattern.compile("[0-9]+-[0-9]+\\.tile"), Duration.ofHours(1));
        assertEquals(6, names().size(), "it may still be in use");
        AtomicFiles.deleteLeftovers(directory, Pattern.compile("[0-9]+-[0-9]+\\.tile"), Duration.ZERO);
        assertEquals(Set.of("1-2.tile", "notes.tmp", "1-2.tile.tmp", "photo.png.0123456789abcdef.tmp",
                "1-2.tile.0123456789ABCDEF.tmp.txt"), names());
        AtomicFiles.deleteLeftovers(directory.resolve("missing"), Pattern.compile(".*"), Duration.ZERO);
    }

    private Set<String> names() throws IOException {
        try (Stream<Path> files = Files.list(directory)) {
            return files.map(file -> file.getFileName().toString()).collect(Collectors.toSet());
        }
    }
}
