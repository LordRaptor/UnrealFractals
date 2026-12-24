package lu.unreal.newtonfractals.app;

import javafx.stage.Screen;
import javafx.stage.Window;

import java.util.Comparator;

final class Screens {

    private Screens() {
    }

    /** The screen that shows most of this window. The main one if the window is on none. */
    static Screen of(Window window) {
        return Screen.getScreens().stream().filter(screen -> sharedArea(screen, window) > 0)
                .max(Comparator.comparingDouble(screen -> sharedArea(screen, window))).orElse(Screen.getPrimary());
    }

    private static double sharedArea(Screen screen, Window window) {
        double width = Math.min(screen.getBounds().getMaxX(), window.getX() + window.getWidth())
                - Math.max(screen.getBounds().getMinX(), window.getX());
        double height = Math.min(screen.getBounds().getMaxY(), window.getY() + window.getHeight())
                - Math.max(screen.getBounds().getMinY(), window.getY());
        return width > 0 && height > 0 ? width * height : 0; // also if the window has no place yet, which is NaN
    }
}
