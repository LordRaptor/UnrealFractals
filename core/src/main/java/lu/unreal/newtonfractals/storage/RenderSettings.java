package lu.unreal.newtonfractals.storage;

import lu.unreal.newtonfractals.engine.SampleGrid;
import lu.unreal.newtonfractals.engine.Viewport;
import lu.unreal.newtonfractals.fractal.FractalDefinition;
import lu.unreal.newtonfractals.scene.FractalScene;
import lu.unreal.newtonfractals.scene.ImageSize;
import lu.unreal.newtonfractals.scene.Quality;

import java.util.Objects;
import java.util.OptionalInt;

/**
 * What a stored render shows, and how precisely. The constructor throws an {@link IllegalArgumentException} with a message
 * for the user if that is not possible.
 *
 * @param size the finished image in pixels
 * @param dpi  the resolution for printing, which is only noted in the image and does not affect the calculation
 */
public record RenderSettings(FractalDefinition<?> definition, Viewport viewport, Quality quality, ImageSize size,
                             OptionalInt dpi) {

    public static final int MAX_DPI = 10_000;

    public RenderSettings {
        Objects.requireNonNull(definition);
        Objects.requireNonNull(quality);
        Objects.requireNonNull(size);
        if (dpi.isPresent() && (dpi.getAsInt() < 1 || dpi.getAsInt() > MAX_DPI)) {
            throw new IllegalArgumentException("The resolution must be from 1 to " + MAX_DPI + " DPI: " + dpi.getAsInt());
        }
        if (!FractalScene.isInRange(viewport)) {
            throw new IllegalArgumentException("The view is out of range: " + viewport);
        }
        int samples = quality.supersampling();
        if (!viewport.isPreciseFor(size.width() * samples, size.height() * samples)) {
            throw new IllegalArgumentException("The view is zoomed in too far for an image of " + size.width() + "x"
                    + size.height() + " pixels with " + samples + "x" + samples + " samples each");
        }
    }

    /** Whether both calculate exactly the same values. Only the resolution for printing can differ. */
    public boolean calculatesSameAs(RenderSettings other) {
        return equals(new RenderSettings(other.definition, other.viewport, other.quality, other.size, dpi));
    }

    /**
     * All samples of the image. Each side is at most {@link ImageSize#MAX_SIDE} times 4 long, but their product can be
     * larger than an {@code int}.
     */
    public SampleGrid grid() {
        return viewport.grid(size.width() * quality.supersampling(), size.height() * quality.supersampling());
    }
}
