package lu.unreal.newtonfractals.app;

import lu.unreal.newtonfractals.engine.SampleGrid;
import lu.unreal.newtonfractals.engine.Viewport;
import lu.unreal.newtonfractals.scene.ImageSize;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.HashSet;
import java.util.List;
import java.util.OptionalInt;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ResolutionTest {

    private static final ImageSize FULL_HD = new ImageSize(1920, 1080);

    /** JavaFX rounds the size of a screen to whole units of its own. These are what it reports. */
    @ParameterizedTest
    @CsvSource({"1920, 1080, 1, 1920, 1080", "1536, 864, 1.25, 1920, 1080", "1280, 720, 1.5, 1920, 1080",
            "1097, 617, 1.75, 1920, 1080", "853, 480, 2.25, 1920, 1080", "1745, 982, 1.100000023841858, 1920, 1080",
            "2194, 1234, 1.75, 3840, 2160", "1093, 614, 1.25, 1366, 768"})
    void knowsTheRealPixelsOfAScreen(double width, double height, double scale, int pixelWidth, int pixelHeight) {
        assertEquals(new ImageSize(pixelWidth, pixelHeight), Screens.pixels(width, height, scale, scale));
    }

    @Test
    void theScreenComesFirst() {
        List<Resolution> choices = Resolution.choices(FULL_HD);
        assertEquals(15, choices.size());
        assertSame(Resolution.CUSTOM, choices.getLast());
        assertEquals("This screen (1920 × 1080)", choices.getFirst().label());
        assertEquals("1920 × 1080 (Full HD, 16:9)", choices.get(1).label());
        assertEquals(14, new HashSet<>(choices.stream().map(Resolution::size).toList()).size(), "only the screen is there twice");
    }

    @Test
    void aSizeWithoutANameIsCustom() {
        List<Resolution> choices = Resolution.choices(FULL_HD);
        assertSame(Resolution.CUSTOM, Resolution.of(new ImageSize(1920, 1081), choices, null));
        assertSame(choices.get(1), Resolution.of(FULL_HD, choices, null));
        assertSame(choices.getFirst(), Resolution.of(FULL_HD, choices, choices.getFirst()), "what the user has chosen stays");
        ImageSize laptop = new ImageSize(1366, 768);
        assertEquals("This screen (1366 × 768)", Resolution.of(laptop, Resolution.choices(laptop), null).label());
    }

    /** Whatever the shape, the image has one scale, the height of the view, and shows what the frame does. */
    @ParameterizedTest
    @CsvSource({"3840, 2160", "3440, 1440", "1080, 1920"})
    void aCircleStaysACircle(int width, int height) {
        ExplorerModel model = new ExplorerModel();
        model.setViewport(new Viewport(0.25, -0.5, 3));
        model.setOutputSize(new ImageSize(width, height));
        model.showExportFrame(true);
        SampleGrid grid = model.state().renderSettings(OptionalInt.empty()).grid();
        int samples = model.state().finalQuality().supersampling();
        assertEquals(width * samples, grid.width());
        assertEquals(height * samples, grid.height());

        double perColumn = (grid.re(grid.width() - 1) - grid.re(0)) / (grid.width() - 1);
        double perRow = (grid.im(0) - grid.im(grid.height() - 1)) / (grid.height() - 1);
        assertEquals(perRow, perColumn, 1e-15);
        assertEquals(3, perRow * grid.height(), 1e-12, "the height of the view");

        CanvasGeometry geometry = model.geometry();
        var frame = geometry.frame();
        assertEquals(grid.re(0), geometry.re(frame.getMinX()), perColumn);
        assertEquals(grid.re(grid.width() - 1), geometry.re(frame.getMaxX()), perColumn);
        assertEquals(grid.im(0), geometry.im(frame.getMinY()), perRow);
        assertEquals(grid.im(grid.height() - 1), geometry.im(frame.getMaxY()), perRow);
        assertTrue(frame.getWidth() <= geometry.width() + 1e-9 && frame.getHeight() <= geometry.height() + 1e-9);
    }
}
