package lu.unreal.newtonfractals.app;

import lu.unreal.newtonfractals.scene.ImageSize;
import lu.unreal.newtonfractals.scene.Quality;
import lu.unreal.newtonfractals.storage.StorageException;

import java.time.Duration;
import java.util.Locale;
import java.util.Optional;

/** The wording of everything about final renders. */
final class ExportText {

    /** Differences in shape that nobody can see. */
    private static final double SAME_RATIO = 0.005;

    private ExportText() {
    }

    static String size(ImageSize size) {
        return size.width() + " × " + size.height();
    }

    static String quality(Quality quality) {
        int samples = quality.supersampling();
        return quality.iterationLimit() + " iterations, " + (samples == 1 ? "1 sample" : samples + " × " + samples + " samples")
                + " per pixel";
    }

    /** How many samples there are to calculate. */
    static String samples(ImageSize size, Quality quality) {
        double millions = (double) size.width() * size.height() * quality.supersampling() * quality.supersampling() / 1e6;
        return millions < 1000 ? String.format(Locale.ROOT, millions < 10 ? "%.1f" : "%.0f", millions) + " million samples"
                : String.format(Locale.ROOT, "%.1f", millions / 1000) + " billion samples";
    }

    /** How a print is as large as an image. */
    static String print(ImageSize size, int dpi) {
        PrintSize print = PrintSize.of(size, dpi);
        return String.format(Locale.ROOT, "%.1f × %.1f cm at %d DPI", print.widthCm(), print.heightCm(), dpi);
    }

    /** What the image contains compared to the view, whose height is always the same. Both are width / height. */
    static String content(double imageRatio, double viewRatio) {
        if (Math.abs(imageRatio / viewRatio - 1) <= SAME_RATIO) {
            return "The image shows the same part of the fractal as the preview.";
        }
        long percent = Math.max(1, Math.round(Math.abs(imageRatio / viewRatio - 1) * 100));
        String change = imageRatio > viewRatio ? "The image is " + percent + "% wider than the view, and shows more on the left "
                + "and right." : "The image is " + percent + "% narrower than the view, which is cut off on the left and right.";
        return change + " The frame in the preview shows exactly what it will contain.";
    }

    /** As Windows writes it, where a GB has 1024 MB. */
    static String bytes(long bytes) {
        if (bytes < 1 << 20) {
            return Math.max(1, Math.ceilDiv(bytes, 1L << 10)) + " KB";
        }
        double megabytes = (double) bytes / (1 << 20);
        String unit = " MB";
        if (megabytes >= 1000) {
            megabytes /= 1024;
            unit = " GB";
        }
        return String.format(Locale.ROOT, megabytes < 10 ? "%.1f" : "%.0f", megabytes) + unit;
    }

    static String remaining(Optional<Duration> time) {
        if (time.isEmpty()) {
            return "";
        }
        long seconds = time.get().toSeconds();
        if (seconds < 60) {
            return seconds <= 10 ? "a few seconds left" : "about " + Math.ceilDiv(seconds, 10) * 10 + " seconds left";
        }
        long minutes = Math.round(seconds / 60.0);
        if (minutes < 60) {
            return minutes == 1 ? "about 1 minute left" : "about " + minutes + " minutes left";
        }
        return "about " + minutes / 60 + " h " + minutes % 60 + " min left";
    }

    static String tiles(long done, long total) {
        return done + " of " + total + (total == 1 ? " tile" : " tiles");
    }

    /** Explains a failure of a render or an image. */
    static String describe(Throwable failure) {
        return switch (failure) {
            case StorageException e when e.problem() == StorageException.Problem.INCOMPLETE ->
                    "Some tiles are missing or damaged. Calculate them again to repair the render; the others are kept.";
            case StorageException e when e.problem() == StorageException.Problem.DISK_FULL ->
                    sentence(e.getMessage()) + " Free some space, then continue. All finished tiles are kept.";
            case StorageException e when e.problem() == StorageException.Problem.LOCKED ->
                    sentence(e.getMessage()) + " Maybe another window of the app is open.";
            case StorageException e -> sentence(e.getMessage());
            case OutOfMemoryError e -> "There is not enough memory for this. Close other programs, or choose a smaller size.";
            default -> "Unexpected problem: " + failure.getClass().getSimpleName()
                    + (failure.getMessage() == null ? "" : ", " + failure.getMessage()) + ".";
        };
    }

    /** Messages of exceptions have no full stop. */
    static String sentence(String message) {
        return message.endsWith(".") ? message : message + ".";
    }
}
