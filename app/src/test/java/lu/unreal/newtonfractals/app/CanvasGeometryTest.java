package lu.unreal.newtonfractals.app;

import javafx.geometry.Rectangle2D;
import lu.unreal.newtonfractals.engine.SampleGrid;
import lu.unreal.newtonfractals.engine.Viewport;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class CanvasGeometryTest {

    private static final AspectRatio SQUARE = AspectRatio.of("1:1", 1, 1);
    private static final AspectRatio WIDE = AspectRatio.of("4:1", 4, 1);

    private static CanvasGeometry geometry(Viewport viewport, AspectRatio ratio, double scale) {
        return new CanvasGeometry(viewport, ratio, 1200, 800, scale);
    }

    @Test
    void theFrameIsTheWholeCanvasOrTheLargestCenteredRectangle() {
        assertRectangle(0, 0, 1200, 800, geometry(Viewport.DEFAULT, AspectRatio.MATCH_WINDOW, 1).frame());
        assertRectangle(200, 0, 800, 800, geometry(Viewport.DEFAULT, SQUARE, 1).frame());
        assertRectangle(0, 250, 1200, 300, geometry(Viewport.DEFAULT, WIDE, 1).frame());
    }

    @Test
    void theHeightOfTheViewportFillsTheFrameWithImaginaryValuesUpwards() {
        Viewport viewport = new Viewport(10, 20, 4);
        CanvasGeometry matching = geometry(viewport, AspectRatio.MATCH_WINDOW, 1);
        assertEquals(7, matching.re(0), 1e-12);
        assertEquals(22, matching.im(0), 1e-12);
        assertEquals(18, matching.im(800), 1e-12);

        CanvasGeometry wide = geometry(viewport, WIDE, 1);
        assertEquals(2, wide.re(0), 1e-12);
        assertEquals(22, wide.im(250), 1e-12);
        assertEquals(18, wide.im(550), 1e-12);
    }

    @Test
    void theWholeCanvasIsCalculatedAtRealScreenPixels() {
        CanvasGeometry wide = geometry(new Viewport(1, 2, 3), WIDE, 1.5);
        assertEquals(1800, wide.pixelWidth());
        assertEquals(1200, wide.pixelHeight());
        assertEquals(3.0 / 450, wide.unitsPerPixel(), 1e-15);
        SampleGrid grid = wide.canvasViewport().grid(wide.pixelWidth(), wide.pixelHeight());
        assertEquals(wide.unitsPerPixel(), grid.unitsPerSample(), 1e-15);
        assertEquals(wide.re(0.5 / 1.5), grid.re(0), 1e-12);
        assertEquals(wide.im(1198.5 / 1.5), grid.im(1198), 1e-12);
        assertRectangle(0, 0, 1200, 800, wide.place(grid));
    }

    @Test
    void anImageOfAnotherViewportIsPlacedWhereItBelongs() {
        CanvasGeometry before = geometry(Viewport.DEFAULT, AspectRatio.MATCH_WINDOW, 1);
        SampleGrid grid = before.canvasViewport().grid(1200, 800);
        // Panned so that the picture moved right by 100 and down by 40
        assertRectangle(100, 40, 1200, 800, before.withViewport(new Viewport(-0.5, 0.2, 4)).place(grid));
        // Magnified twice around the center
        assertRectangle(-600, -400, 2400, 1600, before.withViewport(new Viewport(0, 0, 2)).place(grid));
    }

    @Test
    void aReducedImageLargerThanTheCanvasStaysCentered() {
        CanvasGeometry odd = new CanvasGeometry(Viewport.DEFAULT, AspectRatio.MATCH_WINDOW, 1001, 801, 1);
        SampleGrid grid = new SampleGrid(0, 0, odd.unitsPerPixel() * 4, 251, 201);
        assertRectangle(-1.5, -1.5, 1004, 804, odd.place(grid));
    }

    @Test
    void placementStaysExactFarIntoAZoom() {
        CanvasGeometry before = geometry(new Viewport(0.5, 0.25, 1e-10), AspectRatio.MATCH_WINDOW, 1);
        SampleGrid grid = before.canvasViewport().grid(1200, 800);
        double shift = 80 * before.unitsPerPixel();
        Rectangle2D place = before.withViewport(before.viewport().pan(shift, 0)).place(grid);
        assertEquals(-80, place.getMinX(), 0.01);
    }

    @Test
    void aZoomRectangleGrowsToTheRatioOfTheFrame() {
        CanvasGeometry square = geometry(Viewport.DEFAULT, SQUARE, 1);
        Viewport zoomed = square.zoomTo(600, 400, 700, 420);
        assertEquals(0.5, zoomed.height(), 1e-12);
        assertEquals(0.25, zoomed.centerRe(), 1e-12);
        assertEquals(-0.05, zoomed.centerIm(), 1e-12);
        assertRectangle(600, 360, 100, 100, square.place(zoomed));
    }

    @Test
    void aTinyCanvasStillHasAPixel() {
        CanvasGeometry tiny = new CanvasGeometry(Viewport.DEFAULT, AspectRatio.MATCH_WINDOW, 0.2, 0.3, 1);
        assertEquals(1, tiny.pixelWidth());
        assertEquals(1, tiny.pixelHeight());
        assertThrows(IllegalArgumentException.class, () -> tiny.withCanvas(0, 10, 1));
    }

    private static void assertRectangle(double x, double y, double width, double height, Rectangle2D actual) {
        assertEquals(x, actual.getMinX(), 1e-9);
        assertEquals(y, actual.getMinY(), 1e-9);
        assertEquals(width, actual.getWidth(), 1e-9);
        assertEquals(height, actual.getHeight(), 1e-9);
    }
}
