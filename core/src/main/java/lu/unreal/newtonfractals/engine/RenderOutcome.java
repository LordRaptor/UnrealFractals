package lu.unreal.newtonfractals.engine;

/** How a render ended. The cause is null unless it failed. */
public record RenderOutcome(Status status, Throwable cause) {

    public enum Status {
        COMPLETED, CANCELLED, FAILED
    }

    public static final RenderOutcome COMPLETED = new RenderOutcome(Status.COMPLETED, null);
    public static final RenderOutcome CANCELLED = new RenderOutcome(Status.CANCELLED, null);

    public RenderOutcome {
        if ((status == Status.FAILED) != (cause != null)) {
            throw new IllegalArgumentException("Exactly the failed outcomes need a cause: " + status + ", " + cause);
        }
    }

    public static RenderOutcome failed(Throwable cause) {
        return new RenderOutcome(Status.FAILED, cause);
    }
}
