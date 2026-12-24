package lu.unreal.fractals.app;

import javafx.geometry.Rectangle2D;
import javafx.scene.image.ImageView;
import javafx.scene.image.PixelBuffer;
import javafx.scene.image.PixelFormat;
import javafx.scene.image.WritableImage;
import lu.unreal.fractals.fractal.Fractal;

import java.nio.IntBuffer;

/** Shows the pictures of a {@link LivePreview}. Until a new one arrives, the old one is moved and scaled to where it belongs. */
final class PictureView extends ImageView {

    /** A picture magnified more than this is not worth showing until its replacement arrives. */
    private static final double LARGEST_PLACEHOLDER = 1e6;

    private PaintedFrame frame;

    PictureView() {
        setManaged(false);
    }

    /** Call {@link #place} afterwards. */
    void show(PaintedFrame newest) {
        frame = newest;
        // The image uses the array itself instead of a copy. All colors are opaque, so they count as premultiplied.
        setImage(new WritableImage(new PixelBuffer<>(frame.width(), frame.height(), IntBuffer.wrap(frame.argb()),
                PixelFormat.getIntArgbPreInstance())));
    }

    /** @param wanted what should be seen. A picture of another fractal is hidden */
    void place(CanvasGeometry geometry, Fractal<?> wanted) {
        if (frame == null) {
            return;
        }
        Rectangle2D place = geometry.place(frame.grid());
        boolean usable = frame.source().definition().fractal().equals(wanted)
                && Math.max(place.getWidth(), place.getHeight()) < LARGEST_PLACEHOLDER;
        setVisible(usable);
        if (usable) {
            setX(place.getMinX());
            setY(place.getMinY());
            setFitWidth(place.getWidth());
            setFitHeight(place.getHeight());
        }
    }
}
