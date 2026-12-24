package lu.unreal.newtonfractals.storage;

import lu.unreal.newtonfractals.storage.StorageException.Problem;

import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.file.AccessDeniedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.HashSet;
import java.util.Set;

/**
 * Keeps two jobs, or two processes, from working in the same directory. The operating system releases the lock when a
 * process ends in any way. The file itself stays, because deleting it could take it from under a process that just opened it.
 */
final class DirectoryLock implements AutoCloseable {

    static final String FILE_NAME = "render.lock";

    /** The locks of a process that just ended can take a moment to disappear. */
    private static final int ATTEMPTS = 10;
    private static final long WAIT_MILLIS = 50;

    /**
     * The directories locked by this process. File locks do not work between its threads: on Linux, closing any channel of a
     * file ends all locks that the process has on it.
     */
    private static final Set<Path> LOCKED = new HashSet<>();

    private final Path directory;
    private final FileChannel channel;

    private DirectoryLock(Path directory, FileChannel channel) {
        this.directory = directory;
        this.channel = channel;
    }

    /** @param directory must exist */
    static DirectoryLock acquire(Path directory) throws StorageException {
        Path real;
        try {
            real = directory.toRealPath();
        } catch (IOException e) {
            throw StorageException.writing(directory, e);
        }
        synchronized (LOCKED) {
            if (!LOCKED.add(real)) {
                throw locked(directory);
            }
        }
        FileChannel channel = null;
        try {
            channel = FileChannel.open(real.resolve(FILE_NAME), StandardOpenOption.CREATE, StandardOpenOption.WRITE);
            if (!lock(channel)) {
                throw locked(directory);
            }
            return new DirectoryLock(real, channel);
        } catch (AccessDeniedException e) {
            release(real, null);
            throw new StorageException(Problem.READ_ONLY, "The folder " + directory + " is write-protected, so nothing can be "
                    + "calculated or exported in it. Copy it to another place first", e);
        } catch (IOException e) {
            release(real, channel);
            throw StorageException.writing(directory, e);
        } catch (RuntimeException | Error e) {
            release(real, channel);
            throw e;
        }
    }

    /** Whether nothing but the permissions keeps {@link #acquire} from working. */
    static boolean isPossible(Path directory) {
        Path file = directory.resolve(FILE_NAME);
        return Files.isWritable(Files.exists(file) ? file : directory);
    }

    private static boolean lock(FileChannel channel) throws IOException {
        for (int attempt = 1; ; attempt++) {
            FileLock lock = channel.tryLock();
            if (lock != null) {
                return true;
            }
            if (attempt == ATTEMPTS) {
                return false;
            }
            try {
                Thread.sleep(WAIT_MILLIS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return false;
            }
        }
    }

    private static StorageException locked(Path directory) {
        return new StorageException(Problem.LOCKED, "Another export is using the folder " + directory);
    }

    @Override
    public void close() {
        release(directory, channel);
    }

    private static void release(Path directory, FileChannel channel) {
        try {
            if (channel != null) {
                channel.close();
            }
        } catch (IOException e) {
            // the lock is released with the process at the latest
        } finally {
            synchronized (LOCKED) {
                LOCKED.remove(directory);
            }
        }
    }
}
