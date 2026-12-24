package lu.unreal.newtonfractals.app;

import lu.unreal.newtonfractals.app.PrintSize.Unit;
import lu.unreal.newtonfractals.scene.ImageSize;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PrintSizeTest {

    @Test
    void convertsBothWays() {
        assertEquals(Optional.of(new ImageSize(7087, 4724)), new PrintSize(60, 40, 300).pixels());
        PrintSize print = PrintSize.of(new ImageSize(3000, 1500), 300);
        assertEquals(25.4, print.widthCm(), 1e-12);
        assertEquals(12.7, print.heightCm(), 1e-12);
        assertEquals(10, Unit.INCHES.fromCentimeters(print.widthCm()), 1e-12);
        assertEquals(25.4, Unit.INCHES.toCentimeters(10), 1e-12);
    }

    @Test
    void everyNumberOfPixelsSurvivesTheWayToPaperAndBack() {
        for (int pixels = 1; pixels <= ImageSize.MAX_SIDE; pixels += 7) {
            ImageSize size = new ImageSize(pixels, ImageSize.MAX_SIDE + 1 - pixels);
            assertEquals(Optional.of(size), PrintSize.of(size, 299).pixels());
        }
    }

    @Test
    void thereAreNoImagesOutsideTheLimits() {
        assertTrue(new PrintSize(0, 10, 300).pixels().isEmpty());
        assertTrue(new PrintSize(-5, 10, 300).pixels().isEmpty());
        assertTrue(new PrintSize(10, 1e300, 300).pixels().isEmpty());
        assertTrue(new PrintSize(10, 900, 300).pixels().isEmpty());
        assertFalse(new PrintSize(10, 800, 300).pixels().isEmpty());
        assertFalse(Unit.PIXELS.isLength());
    }
}
