package lu.unreal.newtonfractals.job;

import lu.unreal.newtonfractals.engine.RenderOutcome;
import lu.unreal.newtonfractals.job.Progress.Step;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CountDownLatch;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

@Timeout(value = 20, threadMode = Timeout.ThreadMode.SEPARATE_THREAD)
class JobTest {

    @Test
    void reportsHowItEnded() {
        assertEquals(RenderOutcome.COMPLETED, Job.start("test", job -> { }).completion().join());
        Exception failure = new Exception();
        assertSame(failure, Job.start("test", job -> { throw failure; }).completion().join().cause());
        CancellationException unexpected = new CancellationException();
        assertSame(unexpected, Job.start("test", job -> { throw unexpected; }).completion().join().cause(),
                "nobody cancelled the job");
    }

    @Test
    void canBeCancelledWhileItWaits() {
        CountDownLatch started = new CountDownLatch(1);
        Job job = Job.start("test", self -> {
            CountDownLatch cancelled = new CountDownLatch(1);
            self.onCancel(cancelled::countDown);
            started.countDown();
            cancelled.await();
            self.throwIfCancelled();
        });
        await(started);
        job.cancel();
        assertEquals(RenderOutcome.CANCELLED, job.completion().join());
        job.cancel();
    }

    @Test
    void aCancellationThatComesTooLateDoesNotCount() {
        Job job = Job.start("test", Job::cancel);
        assertEquals(RenderOutcome.COMPLETED, job.completion().join());
        List<String> actions = new ArrayList<>();
        job.onCancel(() -> actions.add("run at once"));
        assertEquals(1, actions.size());
    }

    @Test
    void estimatesTheRemainingTime() {
        List<Progress> reports = new ArrayList<>();
        ProgressReporter reporter = new ProgressReporter(reports::add, Step.WORKING, 40, 100);
        reporter.finished(10);
        reporter.finished(5);
        assertEquals(List.of(40L, 50L, 55L), reports.stream().map(Progress::done).toList());
        assertEquals(List.of(40L, 40L, 40L), reports.stream().map(Progress::doneBefore).toList());
        assertEquals(Optional.empty(), reports.getFirst().estimatedRemaining());
        assertEquals(Optional.of(Duration.ofSeconds(50)),
                new Progress(Step.WORKING, 50, 100, 40, Duration.ofSeconds(10)).estimatedRemaining());
        assertEquals(0.5, new Progress(Step.WORKING, 50, 100, 40, Duration.ZERO).fraction());
    }

    private static void await(CountDownLatch latch) {
        try {
            latch.await();
        } catch (InterruptedException e) {
            throw new AssertionError(e);
        }
    }
}
