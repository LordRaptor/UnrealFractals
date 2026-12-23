package lu.unreal.newtonfractals.app;

import lu.unreal.newtonfractals.scene.ImageSize;
import lu.unreal.newtonfractals.scene.Quality;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.time.Duration;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ExportTextTest {

    @ParameterizedTest
    @CsvSource({"3, a few seconds left", "11, about 20 seconds left", "59, about 60 seconds left", "61, about 1 minute left",
            "100, about 2 minutes left", "3540, about 59 minutes left", "3600, about 1 h 0 min left",
            "9000, about 2 h 30 min left"})
    void remainingTimeIsRoughlyRounded(long seconds, String expected) {
        assertEquals(expected, ExportText.remaining(Optional.of(Duration.ofSeconds(seconds))));
    }

    @Test
    void anUnknownTimeIsNotShown() {
        assertEquals("", ExportText.remaining(Optional.empty()));
    }

    @ParameterizedTest
    @CsvSource({"0, 1 KB", "1500, 2 KB", "3145728, 3.0 MB", "452984832, 432 MB", "2147483648, 2.0 GB", "131941395333120, 122880 GB"})
    void bytesHaveASuitableUnit(long bytes, String expected) {
        assertEquals(expected, ExportText.bytes(bytes));
    }

    @Test
    void saysHowTheImageDiffersFromTheView() {
        assertTrue(ExportText.content(1.5, 1.5001).contains("the same part"));
        assertTrue(ExportText.content(1.8, 1.5).startsWith("The image is 20% wider"));
        assertTrue(ExportText.content(1.2, 1.5).startsWith("The image is 20% narrower"));
    }

    @Test
    void describesSizeAndEffort() {
        ImageSize print = new ImageSize(7087, 4724);
        assertEquals("60.0 × 40.0 cm at 300 DPI", ExportText.print(print, 300));
        assertEquals("134 million samples", ExportText.samples(print, new Quality(500, 2)));
        assertEquals("0.5 million samples", ExportText.samples(new ImageSize(1000, 500), new Quality(500, 1)));
    }
}
