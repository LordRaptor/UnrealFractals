package lu.unreal.newtonfractals.app;

import java.nio.file.Path;

/** Shows files outside of the app. */
interface FileViewer {

    /** Opens a file with the program that the user has chosen for this type, or a folder. */
    void open(Path file);

    /** Opens the folder that contains the file, and selects the file if possible. */
    void showInFolder(Path file);
}
