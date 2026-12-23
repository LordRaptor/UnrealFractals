package lu.unreal.newtonfractals.engine;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ViewportTest {

    @Test
    void defaultShowsTheOriginWithHeightFour() {
        assertEquals(new Viewport(0, 0, 4), Viewport.DEFAULT);
    }

    @ParameterizedTest
    @CsvSource({"NaN, 0, 1", "0, Infinity, 1", "0, 0, 0", "0, 0, -1", "0, 0, NaN", "0, 0, Infinity"})
    void rejectsInvalidViewports(double re, double im, double height) {
        assertThrows(IllegalArgumentException.class, () -> new Viewport(re, im, height));
    }

    @Test
    void gridHasSquarePixelsAndTakesItsScaleFromTheHeight() {
        assertEquals(new SampleGrid(1, 2, 0.01, 600, 400), new Viewport(1, 2, 4).grid(600, 400));
    }

    @ParameterizedTest
    @CsvSource({"2", "0.5", "1.25"})
    void zoomingAtAPointKeepsItInPlace(double factor) {
        Viewport before = new Viewport(1, -2, 4);
        Viewport after = before.zoomAt(1.75, -3, factor);
        assertEquals(4 / factor, after.height(), 1e-15);
        assertEquals((1.75 - before.centerRe()) / before.height(), (1.75 - after.centerRe()) / after.height(), 1e-14);
        assertEquals((-3 - before.centerIm()) / before.height(), (-3 - after.centerIm()) / after.height(), 1e-14);
    }

    @Test
    void zoomingToATallRectangleKeepsItsHeight() {
        assertEquals(new Viewport(2, 3, 4), Viewport.zoomTo(1, 1, 3, 5, 1.5));
    }

    @Test
    void zoomingToAWideRectangleGrowsItsHeight() {
        assertEquals(new Viewport(3, 1.5, 4), Viewport.zoomTo(0, 1, 6, 2, 1.5));
    }

    @Test
    void zoomingToARectangleTakesCornersInAnyOrder() {
        assertEquals(Viewport.zoomTo(0, 1, 6, 2, 1.5), Viewport.zoomTo(6, 2, 0, 1, 1.5));
    }

    @Test
    void rejectsEmptyRectangles() {
        assertThrows(IllegalArgumentException.class, () -> Viewport.zoomTo(1, 1, 1, 1, 1.5));
    }

    @ParameterizedTest
    @ValueSource(doubles = {0, -1, Double.NaN, Double.POSITIVE_INFINITY})
    void rejectsInvalidAspectRatios(double aspectRatio) {
        assertThrows(IllegalArgumentException.class, () -> Viewport.zoomTo(0, 0, 1, 1, aspectRatio));
    }

    @Test
    void panningMovesTheCenter() {
        assertEquals(new Viewport(1.5, 1, 4), new Viewport(1, 2, 4).pan(0.5, -1));
    }

    @ParameterizedTest
    @CsvSource({"0, 0", "1, 0", "0, -1", "-1000, 3"})
    void samplesAreDistinctUpToThePrecisionLimit(double re, double im) {
        Viewport viewport = new Viewport(re, im, 4);
        int steps = 0;
        while (viewport.isPreciseFor(1200, 800)) {
            SampleGrid grid = viewport.grid(1200, 800);
            for (int i = 1; i < 800; i++) {
                assertEquals(1, (grid.re(i) - grid.re(i - 1)) / grid.unitsPerSample(), 0.1);
                assertEquals(1, (grid.im(i - 1) - grid.im(i)) / grid.unitsPerSample(), 0.1);
            }
            viewport = viewport.zoomAt(re, im, 2);
            steps++;
        }
        assertTrue(steps > 25, "stopped after " + steps);
    }

    @Test
    void precisionDependsOnPixelSizeAndDistanceFromTheOrigin() {
        Viewport viewport = new Viewport(1, 0, 1e-11);
        assertTrue(viewport.isPreciseFor(1200, 800));
        assertFalse(viewport.isPreciseFor(12000, 8000));
        assertFalse(viewport.pan(1000, 0).isPreciseFor(1200, 800));
        assertFalse(viewport.pan(0, 1000).isPreciseFor(1200, 800));
    }
}
