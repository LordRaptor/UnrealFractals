package lu.unreal.newtonfractals.app;

import lu.unreal.newtonfractals.engine.Viewport;

/** The wording of the status bar. */
final class StatusText {

    private StatusText() {
    }

    static String zoom(Viewport viewport) {
        return "Zoom " + Numbers.zoom(Viewport.DEFAULT.height() / viewport.height());
    }

    /** @param frame the picture being shown, or null */
    static String render(PaintedFrame frame) {
        if (frame == null) {
            return "Calculating...";
        }
        String resolution = frame.factor() == 1 ? "Full resolution" : "1/" + frame.factor() + " resolution";
        String samples = frame.supersampling() == 1 ? "" : ", " + frame.supersampling() + " x " + frame.supersampling()
                + " samples";
        return resolution + samples + ", " + Math.round(frame.elapsed().toNanos() / 1e6) + " ms";
    }

    /** The most important thing to tell the user, or an empty text. */
    static String message(Throwable failure, ExplorerModel.Limit limit) {
        if (failure != null) {
            String detail = failure.getMessage() == null ? "" : ": " + failure.getMessage();
            return "Calculation failed: " + failure.getClass().getSimpleName() + detail;
        }
        return switch (limit) {
            case NONE -> "";
            case PRECISION -> "Zoom limit reached: neighbouring pixels are too close for the precision of the numbers";
            case RANGE -> "That is outside the range that can be shown";
        };
    }
}
