package lu.unreal.newtonfractals.files;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.channels.Channels;
import java.nio.channels.FileChannel;
import java.nio.file.AccessDeniedException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.DirectoryStream;
import java.nio.file.FileSystemException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.FileTime;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.concurrent.ThreadLocalRandom;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Writes files so that they are either complete or not there at all: first to a temporary file in the same directory,
 * which is then renamed. An existing file is only replaced once the new one is complete.
 */
public final class AtomicFiles {

    /** Writes the content of a file. */
    @FunctionalInterface
    public interface Content {
        void writeTo(OutputStream out) throws IOException;
    }

    /** Renames a file; a separate type so that tests can make it fail. */
    @FunctionalInterface
    interface Mover {
        void move(Path from, Path to) throws IOException;
    }

    /** Virus scanners open new files for a moment, and Windows does not rename open files. */
    private static final Duration PATIENCE = Duration.ofSeconds(2);
    private static final long FIRST_WAIT_MILLIS = 5;
    private static final long LONGEST_WAIT_MILLIS = 200;

    /** The name of the target, 16 hexadecimal digits and the ending. */
    private static final Pattern TEMPORARY_NAME = Pattern.compile("(.+)\\.[0-9a-f]{16}\\.tmp");

    private AtomicFiles() {
    }

    /**
     * Creates or replaces a file. The directory must exist.
     *
     * @param durable whether to wait until the content is on the disk. Without it, a power failure soon afterwards can
     *                leave a damaged file under the final name, so only leave it out if damage is noticed when reading
     */
    public static void write(Path target, boolean durable, Content content) throws IOException {
        write(target, durable, content, AtomicFiles::rename, PATIENCE);
    }

    static void write(Path target, boolean durable, Content content, Mover mover, Duration patience) throws IOException {
        String random = HexFormat.of().toHexDigits(ThreadLocalRandom.current().nextLong());
        Path temporary = target.resolveSibling(target.getFileName() + "." + random + ".tmp");
        try {
            try (FileChannel channel = FileChannel.open(temporary, StandardOpenOption.WRITE,
                    StandardOpenOption.CREATE_NEW)) {
                content.writeTo(Channels.newOutputStream(channel));
                if (durable) {
                    channel.force(true);
                }
            }
            moveWithPatience(temporary, target, mover, patience);
        } catch (Throwable e) {
            try {
                Files.deleteIfExists(temporary);
            } catch (IOException suppressed) {
                e.addSuppressed(suppressed);
            }
            throw e;
        }
    }

    /** Writes a whole buffer; a shorthand for {@link #write(Path, boolean, Content)}. */
    public static void write(Path target, boolean durable, byte[] content) throws IOException {
        write(target, durable, out -> out.write(content));
    }

    private static void rename(Path from, Path to) throws IOException {
        try {
            Files.move(from, to, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(from, to, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private static void moveWithPatience(Path from, Path to, Mover mover, Duration patience) throws IOException {
        long start = System.nanoTime();
        long wait = FIRST_WAIT_MILLIS;
        while (true) {
            try {
                mover.move(from, to);
                return;
            } catch (FileSystemException e) {
                if (!mayPass(e) || Files.isDirectory(to) || System.nanoTime() - start >= patience.toNanos()) {
                    throw e;
                }
            }
            try {
                Thread.sleep(wait);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IOException("Interrupted while renaming " + from, e);
            }
            wait = Math.min(2 * wait, LONGEST_WAIT_MILLIS);
        }
    }

    /** Files in use are reported as one of these two types, depending on how they are open. */
    private static boolean mayPass(FileSystemException e) {
        return e instanceof AccessDeniedException || e.getClass() == FileSystemException.class;
    }

    /**
     * Deletes what interrupted calls of {@link #write} have left in a directory. Only safe while nobody else is writing the
     * same kind of files there, except for files older than {@code minimumAge}. What cannot be deleted is left alone.
     *
     * @param targetName the names of the files that would have been written
     */
    public static void deleteLeftovers(Path directory, Pattern targetName, Duration minimumAge) throws IOException {
        if (!Files.isDirectory(directory)) {
            return;
        }
        FileTime newest = FileTime.from(Instant.now().minus(minimumAge));
        try (DirectoryStream<Path> files = Files.newDirectoryStream(directory, "*.tmp")) {
            for (Path file : files) {
                Matcher name = TEMPORARY_NAME.matcher(file.getFileName().toString());
                if (name.matches() && targetName.matcher(name.group(1)).matches()) {
                    try {
                        if (Files.isRegularFile(file) && Files.getLastModifiedTime(file).compareTo(newest) <= 0) {
                            Files.delete(file);
                        }
                    } catch (IOException e) {
                        // it is only a waste of space, and the next attempt may succeed
                    }
                }
            }
        }
    }
}
