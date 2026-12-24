package lu.unreal.newtonfractals.app;

import lu.unreal.newtonfractals.engine.PreviewRequest;
import lu.unreal.newtonfractals.scene.Quality;
import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertEquals;

class StatusTextTest {

    @Test
    void describesThePictureBeingShown() {
        assertEquals("Calculating...", StatusText.render(null));
        assertEquals("1/4 resolution, 12 ms", StatusText.render(frame(1, 4, 1, false)));
        assertEquals("Full resolution, 12 ms", StatusText.render(frame(1, 1, 1, true)));
        assertEquals("Full resolution, 2 x 2 samples, 12 ms", StatusText.render(frame(2, 1, 2, true)));
    }

    @Test
    void saysWhenThereIsNotEnoughMemoryForAllSamples() {
        assertEquals("Full resolution, 12 ms", StatusText.render(frame(4, 1, 1, false)));
        assertEquals("Full resolution, 3 x 3 samples (4 x 4 needs too much memory), 12 ms",
                StatusText.render(frame(4, 1, 3, true)));
    }

    private static PaintedFrame frame(int requested, int factor, int supersampling, boolean isFinal) {
        ExplorerModel model = new ExplorerModel();
        model.setPreviewQuality(new Quality(100, requested));
        PreviewRequest request = model.previewRequestProperty().get();
        return new PaintedFrame(request, null, null, request.viewport().grid(1, 1), 1, 1, new int[1], factor, supersampling,
                Duration.ofNanos(12_300_000), isFinal);
    }
}
