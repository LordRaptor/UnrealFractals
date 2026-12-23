package lu.unreal.newtonfractals.engine;

/**
 * Receives the results of a {@link PreviewRenderer}, one call at a time on a worker thread. The next calculation waits for
 * the call to return, so time spent here counts towards the update rate.
 */
public interface PreviewListener {

    void frameReady(PreviewFrame frame);

    /** A calculation, or {@link #frameReady}, has failed. The request is not refined any further. */
    void failed(PreviewRequest request, Throwable cause);
}
