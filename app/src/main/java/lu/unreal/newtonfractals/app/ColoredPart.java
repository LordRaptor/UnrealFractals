package lu.unreal.newtonfractals.app;

/** A part of the fractal with a color of its own, such as a root. */
interface ColoredPart {

    /** The id of no part. */
    int NONE = 0;

    /** Identifies the part while it changes and others come and go. Greater than 0. */
    int id();

    /** 0xRRGGBB. */
    int rgb();
}
