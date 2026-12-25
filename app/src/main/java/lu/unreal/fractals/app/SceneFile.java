package lu.unreal.fractals.app;

import java.nio.file.Path;

/**
 * What the user needs to know about the scene of one fractal.
 *
 * @param file      null if it was neither opened nor saved yet
 * @param isUnsaved whether it has changes that the app asks about before they are lost
 */
record SceneFile(FractalModule module, Path file, boolean isUnsaved) {

    /** For the ids of controls. */
    String id() {
        return module.fractals().getFirst().id();
    }

    String fractal() {
        return module.displayName();
    }

    /** The name of the file, or what stands for it. An empty text if there is nothing to say. */
    String name() {
        return file != null ? file.getFileName().toString() : isUnsaved ? "not saved yet" : "";
    }

    /** The name with a star for unsaved changes, as in the title of the window. */
    String mark() {
        return (isUnsaved ? "* " : "") + name();
    }

    /** For a question about it. */
    String description() {
        return file != null ? name() + " (" + fractal() + ")" : "your " + fractal() + " scene";
    }
}
