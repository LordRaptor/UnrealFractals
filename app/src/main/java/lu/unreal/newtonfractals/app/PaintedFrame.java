package lu.unreal.newtonfractals.app;

import lu.unreal.newtonfractals.engine.Downsampler;
import lu.unreal.newtonfractals.engine.PreviewFrame;
import lu.unreal.newtonfractals.engine.PreviewRequest;
import lu.unreal.newtonfractals.engine.SampleGrid;
import lu.unreal.newtonfractals.engine.Tile;
import lu.unreal.newtonfractals.engine.TileColoring;
import lu.unreal.newtonfractals.engine.TileRegion;

import java.time.Duration;

/**
 * A finished picture, ready to be shown. The pixels are never written again, so any thread may read them.
 *
 * @param request       what it was calculated for
 * @param source        what its values were calculated with
 * @param coloring      what it was colored with
 * @param grid          where its samples are; use this to find its place on the screen
 * @param width         width of the picture in pixels
 * @param height        height of the picture in pixels
 * @param argb          opaque colors, row by row
 * @param factor        screen pixels per picture pixel in each direction
 * @param supersampling samples per picture pixel in each direction
 * @param elapsed       time for calculating and coloring
 * @param isFinal       whether no better version of this picture will follow
 */
record PaintedFrame(PreviewRequest request, PictureSource source, PictureColoring coloring, SampleGrid grid, int width,
                    int height, int[] argb, int factor, int supersampling, Duration elapsed, boolean isFinal) {

    /**
     * Colors all samples and averages them per pixel, on several processors.
     *
     * @param source what the values were calculated with
     */
    static PaintedFrame paint(PreviewFrame frame, PictureColoring pictureColoring, PictureSource source) {
        long start = System.nanoTime();
        TileColoring coloring = pictureColoring.forPicture(source);
        int samples = frame.supersampling();
        int width = frame.grid().width() / samples;
        int height = frame.grid().height() / samples;
        int[] argb = new int[width * height];
        // The tiles do not overlap, so they can be written at the same time.
        frame.tiles().parallelStream().forEach(tile -> paint(tile, coloring, samples, argb, width));
        Duration elapsed = frame.elapsed().plusNanos(System.nanoTime() - start);
        return new PaintedFrame(frame.request(), source, pictureColoring, frame.grid(), width, height, argb, frame.factor(),
                samples, elapsed, frame.isFinal());
    }

    private static void paint(Tile tile, TileColoring coloring, int samples, int[] argb, int stride) {
        TileRegion region = tile.region();
        int[] colors = new int[region.width() * region.height()];
        coloring.color(tile.data(), colors);
        int offset = region.y() / samples * stride + region.x() / samples;
        if (samples > 1) {
            Downsampler.average(colors, region.width() / samples, region.height() / samples, samples, argb, offset,
                    stride);
            return;
        }
        for (int row = 0; row < region.height(); row++) {
            System.arraycopy(colors, row * region.width(), argb, offset + row * stride, region.width());
        }
    }
}
