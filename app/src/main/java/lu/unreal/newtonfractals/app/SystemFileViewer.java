package lu.unreal.newtonfractals.app;

import javafx.application.HostServices;

import java.io.IOException;
import java.nio.file.Path;

/** Uses the programs of the operating system. */
final class SystemFileViewer implements FileViewer {

    private final HostServices services;

    SystemFileViewer(HostServices services) {
        this.services = services;
    }

    @Override
    public void open(Path file) {
        services.showDocument(file.toUri().toString());
    }

    @Override
    public void showInFolder(Path file) {
        if (System.getProperty("os.name").startsWith("Windows")) {
            try {
                // The Explorer wants the comma and the path as separate arguments, or else it fails for paths with spaces.
                new ProcessBuilder("explorer.exe", "/select,", file.toString()).start();
                return;
            } catch (IOException e) {
                // shows the folder without selecting the file
            }
        }
        open(file.getParent());
    }
}
