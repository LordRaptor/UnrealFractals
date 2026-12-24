package lu.unreal.newtonfractals.app;

import lu.unreal.newtonfractals.scene.ImageSize;

import java.util.ArrayList;
import java.util.List;

/**
 * A size to choose for the final image, usually that of a common screen.
 *
 * @param size null for {@link #CUSTOM}
 */
record Resolution(String label, ImageSize size) {

    /** Shown for every size that is not one of the others. It is one of the choices, or the box could not show it. */
    static final Resolution CUSTOM = new Resolution("Custom", null);

    private static final List<Resolution> COMMON = List.of(
            named("Full HD, 16:9", 1920, 1080),
            named("QHD, 16:9", 2560, 1440),
            named("4K UHD, 16:9", 3840, 2160),
            named("5K, 16:9", 5120, 2880),
            named("8K, 16:9", 7680, 4320),
            named("16:10", 1920, 1200),
            named("16:10", 2560, 1600),
            named("16:10", 3840, 2400),
            named("ultrawide", 2560, 1080),
            named("ultrawide", 3440, 1440),
            named("ultrawide", 5120, 1440),
            named("phone, upright", 1080, 1920),
            named("phone, upright", 1440, 2560));

    private static Resolution named(String name, int width, int height) {
        ImageSize size = new ImageSize(width, height);
        return new Resolution(ExportText.size(size) + " (" + name + ")", size);
    }

    /** @param screen the size of the screen of the user, which comes first. {@link #CUSTOM} is the last one */
    static List<Resolution> choices(ImageSize screen) {
        List<Resolution> choices = new ArrayList<>();
        choices.add(new Resolution("This screen (" + ExportText.size(screen) + ")", screen));
        choices.addAll(COMMON);
        choices.add(CUSTOM);
        return List.copyOf(choices);
    }

    /**
     * What to show for this size.
     *
     * @param chosen is kept if it has this size, because two choices can have the same one; may be null
     */
    static Resolution of(ImageSize size, List<Resolution> choices, Resolution chosen) {
        if (chosen != null && size.equals(chosen.size()) && choices.contains(chosen)) {
            return chosen;
        }
        return choices.reversed().stream().filter(choice -> size.equals(choice.size())).findFirst().orElse(CUSTOM);
    }
}
