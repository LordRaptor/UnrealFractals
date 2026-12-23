package lu.unreal.newtonfractals.engine;

/** Receives the tiles of a render as they are finished, on several worker threads at once and in no fixed order. */
@FunctionalInterface
public interface TileSink {

    /** An exception fails the whole render. */
    void accept(Tile tile) throws Exception;
}
