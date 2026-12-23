package lu.unreal.newtonfractals.app;

import java.nio.file.Path;
import java.time.Duration;
import java.util.Optional;

/**
 * What the final render is doing now.
 *
 * @param folder     of the render; null while it is not known
 * @param done       finished tiles, or finished rows while the image is being written
 * @param total      all tiles or rows; 0 while not known
 * @param remaining  time that the current phase still needs, if known
 * @param image      the finished image, only for {@link Phase#FINISHED}
 * @param failure    only for {@link Phase#FAILED}
 */
record JobStatus(Phase phase, Path folder, long done, long total, Optional<Duration> remaining, Path image,
                 Throwable failure) {

    enum Phase {
        /** Nothing to show. */
        NONE,
        /** The folder is being created or read. */
        PREPARING,
        CALCULATING,
        /** Pausing or cancelling: waits for the tiles being calculated. */
        STOPPING,
        PAUSED,
        WRITING_IMAGE,
        FINISHED,
        CANCELLED,
        FAILED;

        /** Whether something is running in the background. */
        boolean isBusy() {
            return switch (this) {
                case PREPARING, CALCULATING, STOPPING, WRITING_IMAGE -> true;
                case NONE, PAUSED, FINISHED, CANCELLED, FAILED -> false;
            };
        }
    }

    static final JobStatus NONE = new JobStatus(Phase.NONE, null, 0, 0, Optional.empty(), null, null);

    boolean isBusy() {
        return phase.isBusy();
    }

    /** Whether all tiles are there, so that only the image is missing. */
    boolean allTilesDone() {
        return total > 0 && done == total;
    }
}
