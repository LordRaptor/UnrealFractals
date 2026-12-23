package lu.unreal.newtonfractals.scene;

import java.util.Arrays;
import java.util.Optional;

/** What decides the aspect ratio of the viewport. */
public enum FrameShape {
    MATCH_WINDOW("window"),
    OUTPUT_SIZE("output"),
    SQUARE("1:1"),
    THREE_TO_TWO("3:2"),
    SIXTEEN_TO_NINE("16:9");

    private final String id;

    FrameShape(String id) {
        this.id = id;
    }

    /** Identifies the shape in files. */
    public String id() {
        return id;
    }

    static Optional<FrameShape> byId(String id) {
        return Arrays.stream(values()).filter(shape -> shape.id.equals(id)).findFirst();
    }
}
