package lu.unreal.newtonfractals.job;

import java.time.Duration;
import java.util.Optional;

/**
 * How far a job is.
 *
 * @param step       what the numbers are about
 * @param done       finished units of work, including those from before the step. Units turn out to be about equally large
 * @param total      all units, at least 1
 * @param doneBefore units that this step did not have to do
 * @param elapsed    time since the step started
 */
public record Progress(Step step, long done, long total, long doneBefore, Duration elapsed) {

    public enum Step {
        /** Looks whether earlier work can be used, which says nothing about the speed of the work itself. */
        CHECKING,
        WORKING
    }

    /** From 0 to 1. */
    public double fraction() {
        return (double) done / total;
    }

    /** The time needed for the rest of the step at the speed so far; empty until something was finished. */
    public Optional<Duration> estimatedRemaining() {
        long finished = done - doneBefore;
        if (finished <= 0) {
            return Optional.empty();
        }
        return Optional.of(Duration.ofNanos((long) ((double) elapsed.toNanos() / finished * (total - done))));
    }
}
