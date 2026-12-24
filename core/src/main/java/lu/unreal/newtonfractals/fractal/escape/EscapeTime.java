package lu.unreal.newtonfractals.fractal.escape;

import lu.unreal.newtonfractals.engine.Channel;
import lu.unreal.newtonfractals.engine.ChannelType;

import java.util.List;

/**
 * What every fractal stores that asks whether a point runs away, and how fast. Its color models work with these values, whatever
 * the formula is.
 */
public final class EscapeTime {

    /**
     * Whoever gets further away from 0 than this never comes back. 2 would be enough for that, but only far outside does the
     * distance tell how close a point was to escaping one step earlier, which is what makes colors smooth.
     */
    public static final double RADIUS = 256;

    /** Steps until {@code |z|} was above {@link #RADIUS}, as an unsigned value and at least 1, or {@link #NEVER}. */
    public static final Channel ITERATIONS = new Channel("iterations", ChannelType.SHORT);
    /** z after those steps; 0 for a point that did not escape. */
    public static final Channel Z_RE = new Channel("zRe", ChannelType.FLOAT);
    public static final Channel Z_IM = new Channel("zIm", ChannelType.FLOAT);

    /** Instead of the steps, for a point that did not escape within the limit. The limit itself is not known to color models. */
    public static final short NEVER = 0;

    public static final List<Channel> CHANNELS = List.of(ITERATIONS, Z_RE, Z_IM);

    private EscapeTime() {
    }
}
