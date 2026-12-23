package lu.unreal.newtonfractals.engine;

import java.util.Objects;

/** One value that a fractal stores for every sample. */
public record Channel(String name, ChannelType type) {

    public Channel {
        Objects.requireNonNull(name);
        Objects.requireNonNull(type);
    }
}
