package lu.unreal.newtonfractals.job;

import java.time.Duration;
import java.util.Optional;

/**
 * How far a job is.
 *
 * @param done       finished units of work, including those from before the job. Units turn out to be about equally large
 * @param total      all units, at least 1
 * @param doneBefore units that this job did not have to do
 * @param elapsed    time since the job started
 */
public record Progress(long done, long total, long doneBefore, Duration elapsed) {

    /** From 0 to 1. */
    public double fraction() {
        return (double) done / total;
    }

    /** The time needed for the rest at the speed so far; empty until something was finished. */
    public Optional<Duration> estimatedRemaining() {
        long finished = done - doneBefore;
        if (finished <= 0) {
            return Optional.empty();
        }
        return Optional.of(Duration.ofNanos((long) ((double) elapsed.toNanos() / finished * (total - done))));
    }
}
