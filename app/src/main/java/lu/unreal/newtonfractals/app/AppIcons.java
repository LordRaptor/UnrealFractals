package lu.unreal.newtonfractals.app;

import javafx.scene.image.Image;

import java.util.List;
import java.util.Objects;

/** The icon of the app in all its sizes, of which the system chooses the best one for each place. */
final class AppIcons {

    static final List<Integer> SIZES = List.of(16, 24, 32, 48, 64, 128, 256);

    private AppIcons() {
    }

    /** Dialogs inherit the icons of the window they belong to. */
    static List<Image> all() {
        return SIZES.stream().map(size -> "icon/icon-" + size + ".png").map(AppIcons::load).toList();
    }

    private static Image load(String name) {
        return new Image(Objects.requireNonNull(AppIcons.class.getResource(name), name).toExternalForm());
    }
}
