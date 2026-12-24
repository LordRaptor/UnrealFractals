package lu.unreal.fractals.engine;

/** Tells a running calculation whether its result is still wanted. Must be cheap and safe to call from any thread. */
@FunctionalInterface
public interface Cancellation {

    Cancellation NEVER = () -> false;

    boolean isCancelled();
}
