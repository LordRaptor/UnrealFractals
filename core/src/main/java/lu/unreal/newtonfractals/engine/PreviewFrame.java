package lu.unreal.newtonfractals.engine;

import java.time.Duration;
import java.util.List;

/**
 * One calculated version of a preview. Keep the latest one to change colors without calculating again.
 *
 * @param request       what was asked for; may be older than the latest request while input continues
 * @param grid          the samples. At a reduced resolution it can be slightly larger than the image, with the same center
 * @param tiles         the values of all samples, in no fixed order. Every tile consists of whole pixels
 * @param factor        pixels per sample in each direction: 1, 2, 4 or 8
 * @param supersampling samples per pixel in each direction; above 1 only if the factor is 1
 * @param elapsed       calculation time
 * @param isFinal       whether this is the best quality for the request
 */
public record PreviewFrame(PreviewRequest request, SampleGrid grid, List<Tile> tiles, int factor, int supersampling,
                           Duration elapsed, boolean isFinal) {

    public PreviewFrame {
        tiles = List.copyOf(tiles);
    }
}
