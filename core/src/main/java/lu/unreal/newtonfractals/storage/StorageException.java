package lu.unreal.newtonfractals.storage;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** Something about a stored render does not work. The message is meant for the user. */
public final class StorageException extends IOException {

    public enum Problem {
        /** There is no stored render in the directory. */
        NOT_A_RENDER,
        /** {@code render.json} or {@code coloring.json} is damaged or contains something this version does not know. */
        UNREADABLE,
        /** Written by a newer version of the app. */
        NEWER_FORMAT,
        /** Calculated by another version of the fractal's kernel, so new tiles would not fit the existing ones. */
        OTHER_KERNEL_VERSION,
        /** The settings in {@code render.json} are not those that the tiles were calculated with. */
        SETTINGS_CHANGED,
        /** For a new render: the directory already has one with the same settings. Open it to continue. */
        SAME_RENDER_EXISTS,
        /** For a new render: the directory already has another one. */
        OTHER_RENDER_EXISTS,
        /** For a new render: the directory contains something else with a name that a render needs. */
        NAME_TAKEN,
        /** Another job or another process is using the directory. */
        LOCKED,
        /** For an image: not all tiles are there, or some turned out to be damaged. Calculate the render again to repair it. */
        INCOMPLETE,
        /** For an image: there is already one with this name. */
        IMAGE_EXISTS,
        /** For an image: the existing one cannot be replaced, most likely because another program has it open. */
        IMAGE_IN_USE,
        /** Nothing can be written into the directory. The render can be looked at, but not continued or exported. */
        READ_ONLY,
        DISK_FULL,
        /** The directory is gone, access was denied, or the disk reported an error. */
        ACCESS_FAILED
    }

    /** With less free space than this, a failed write is blamed on it. More than a tile or a piece of an image needs. */
    private static final long LITTLE_SPACE = 16L << 20;

    private final Problem problem;

    public StorageException(Problem problem, String message) {
        this(problem, message, null);
    }

    public StorageException(Problem problem, String message, Throwable cause) {
        super(message, cause);
        this.problem = problem;
    }

    public Problem problem() {
        return problem;
    }

    /** Finds out why a file in this directory could not be written. */
    public static StorageException writing(Path directory, IOException cause) {
        if (cause instanceof StorageException known) {
            return known;
        }
        if (!Files.isDirectory(directory)) {
            return new StorageException(Problem.ACCESS_FAILED, "The folder " + directory + " does not exist any more", cause);
        }
        try {
            if (Files.getFileStore(directory).getUsableSpace() < LITTLE_SPACE) {
                return new StorageException(Problem.DISK_FULL, "There is no space left on the disk with " + directory, cause);
            }
        } catch (IOException e) {
            cause.addSuppressed(e);
        }
        return new StorageException(Problem.ACCESS_FAILED, "Could not write to " + directory + ": " + describe(cause), cause);
    }

    static StorageException reading(Path file, IOException cause) {
        return new StorageException(Problem.ACCESS_FAILED, "Could not read " + file + ": " + describe(cause), cause);
    }

    /** The message of many of these exceptions is only the name of the file. */
    private static String describe(IOException e) {
        String type = e.getClass().getSimpleName().replace("Exception", "");
        return e.getClass() == IOException.class ? e.getMessage() : type + ", " + e.getMessage();
    }
}
