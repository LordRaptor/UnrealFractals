package lu.unreal.newtonfractals.engine;

import java.util.Objects;

/**
 * What a preview should show.
 *
 * @param width         width in pixels
 * @param height        height in pixels
 * @param supersampling samples per pixel in each direction once the preview is fully refined, 1 to 4;
 *                      fewer are used if they would take up too much memory

 */
public record PreviewRequest(TileKernel kernel, Viewport viewport, int width, int height, int supersampling) {

    public PreviewRequest {
        Objects.requireNonNull(kernel);
        Objects.requireNonNull(viewport);
        if (width < 1 || height < 1) {
            throw new IllegalArgumentException("Size must be at least 1x1: " + width + "x" + height);
        }
        if (supersampling < 1 || supersampling > Downsampler.MAX_SAMPLES_PER_SIDE) {
            throw new IllegalArgumentException("Supersampling must be 1 to 4: " + supersampling);
        }
        viewport.grid(width * supersampling, height * supersampling); // fails now instead of while refining
    }

    /** One sample for each block of factor x factor pixels. May reach beyond the image, equally on both sides. */
    SampleGrid reducedGrid(int factor) {
        return new SampleGrid(viewport.centerRe(), viewport.centerIm(), viewport.height() / height * factor,
                Math.ceilDiv(width, factor), Math.ceilDiv(height, factor));
    }

    /** May have fewer samples than requested. */
    SampleGrid supersampledGrid(int samplesPerSide) {
        return viewport.grid(width * samplesPerSide, height * samplesPerSide);
    }
}
