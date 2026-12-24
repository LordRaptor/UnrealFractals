package lu.unreal.newtonfractals.app;

import lu.unreal.newtonfractals.scene.ImageSize;

import java.util.Optional;

/** The size of a print. Keeps what was typed exactly, because pixels are only whole numbers. */
record PrintSize(double widthCm, double heightCm, int dpi) {

    enum Unit {
        PIXELS("Pixels", 0), CENTIMETERS("Centimeters", 1), INCHES("Inches", 2.54);

        private final String label;
        /** 0 for pixels, whose size on paper depends on the resolution. */
        private final double centimeters;

        Unit(String label, double centimeters) {
            this.label = label;
            this.centimeters = centimeters;
        }

        String label() {
            return label;
        }

        /** Whether this unit is a length on paper. */
        boolean isLength() {
            return centimeters > 0;
        }

        double toCentimeters(double value) {
            return value * centimeters;
        }

        double fromCentimeters(double value) {
            return value / centimeters;
        }
    }

    private static final double CENTIMETERS_PER_INCH = 2.54;

    static PrintSize of(ImageSize size, int dpi) {
        return new PrintSize(size.width() * CENTIMETERS_PER_INCH / dpi, size.height() * CENTIMETERS_PER_INCH / dpi, dpi);
    }

    /** The nearest number of pixels. Empty if there can be no image of this size. */
    Optional<ImageSize> pixels() {
        long width = Math.round(widthCm / CENTIMETERS_PER_INCH * dpi);
        long height = Math.round(heightCm / CENTIMETERS_PER_INCH * dpi);
        if (width < 1 || width > ImageSize.MAX_SIDE || height < 1 || height > ImageSize.MAX_SIDE) {
            return Optional.empty();
        }
        return Optional.of(new ImageSize((int) width, (int) height));
    }

    PrintSize withWidthCm(double newWidth) {
        return new PrintSize(newWidth, heightCm, dpi);
    }

    PrintSize withHeightCm(double newHeight) {
        return new PrintSize(widthCm, newHeight, dpi);
    }

    PrintSize withDpi(int newDpi) {
        return new PrintSize(widthCm, heightCm, newDpi);
    }
}
