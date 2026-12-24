package lu.unreal.newtonfractals.app;

import javafx.stage.Screen;
import javafx.stage.Window;
import lu.unreal.newtonfractals.scene.ImageSize;

import java.util.Comparator;

final class Screens {

    private Screens() {
    }

    /** The screen that shows most of this window. The main one if the window is on none, or null. */
    static Screen of(Window window) {
        if (window == null) {
            return Screen.getPrimary();
        }
        return Screen.getScreens().stream().filter(screen -> sharedArea(screen, window) > 0)
                .max(Comparator.comparingDouble(screen -> sharedArea(screen, window))).orElse(Screen.getPrimary());
    }

    /** The number of real pixels, whatever Windows is set to scale the display to. */
    static ImageSize pixels(Screen screen) {
        return pixels(screen.getBounds().getWidth(), screen.getBounds().getHeight(), screen.getOutputScaleX(),
                screen.getOutputScaleY());
    }

    static ImageSize pixels(double width, double height, double scaleX, double scaleY) {
        return new ImageSize(pixels(width, scaleX), pixels(height, scaleY));
    }

    /**
     * JavaFX rounds the size to whole units of its own, so that 1920 pixels at 175% are 1097 units or 1919.75 pixels. Screens
     * have an even number of pixels, and the nearest one is right.
     */
    private static int pixels(double units, double scale) {
        return Math.clamp(2 * Math.round(units * scale / 2), 1, ImageSize.MAX_SIDE);
    }

    private static double sharedArea(Screen screen, Window window) {
        double width = Math.min(screen.getBounds().getMaxX(), window.getX() + window.getWidth())
                - Math.max(screen.getBounds().getMinX(), window.getX());
        double height = Math.min(screen.getBounds().getMaxY(), window.getY() + window.getHeight())
                - Math.max(screen.getBounds().getMinY(), window.getY());
        return width > 0 && height > 0 ? width * height : 0; // also if the window has no place yet, which is NaN
    }
}
