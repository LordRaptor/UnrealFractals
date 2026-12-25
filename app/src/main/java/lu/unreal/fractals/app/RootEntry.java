package lu.unreal.fractals.app;

import lu.unreal.fractals.fractal.newton.Root;

/**
 * A root in the list. The color belongs to the entry, so it stays the same when other roots come and go.
 *
 * @param id  identifies the entry while its position and color change, greater than 0
 * @param rgb color as 0xRRGGBB
 */
record RootEntry(int id, Root position, int rgb) implements ColoredPart {

    RootEntry withId(int newId) {
        return new RootEntry(newId, position, rgb);
    }

    RootEntry withPosition(Root newPosition) {
        return new RootEntry(id, newPosition, rgb);
    }

    RootEntry withColor(int newRgb) {
        return new RootEntry(id, position, newRgb);
    }

    boolean isAt(Root other) {
        return position.re() == other.re() && position.im() == other.im(); // 0 and -0 are the same place
    }
}
