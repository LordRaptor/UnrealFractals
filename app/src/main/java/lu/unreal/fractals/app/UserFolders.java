package lu.unreal.fractals.app;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.stream.Stream;

/** Where files of a user belong on this computer. */
final class UserFolders {

    private static final String SETTINGS_FILE = "settings.json";
    private static final String RENDERS = "Unreal Fractals";
    // What the folders were called until version 1.2. They stay in use where they exist.
    private static final String OLD_NAME = "Fractal Explorer";
    private static final String OLD_NAME_ELSEWHERE = "fractal-explorer";
    private static final String OLD_RENDERS = "Newton Fractals";

    private UserFolders() {
    }

    static Path settingsFile() {
        return settingsFile(System.getProperty("os.name"), System.getenv(), Path.of(System.getProperty("user.home")));
    }

    static Path settingsFile(String system, Map<String, String> environment, Path home) {
        if (system.startsWith("Windows")) {
            return settingsFile(absolute(environment.get("APPDATA"), home.resolve("AppData").resolve("Roaming")),
                    SceneDocument.APP_NAME, OLD_NAME);
        }
        return settingsFile(absolute(environment.get("XDG_CONFIG_HOME"), home.resolve(".config")), "unreal-fractals",
                OLD_NAME_ELSEWHERE);
    }

    private static Path settingsFile(Path parent, String name, String oldName) {
        Path file = parent.resolve(name).resolve(SETTINGS_FILE);
        Path old = parent.resolve(oldName).resolve(SETTINGS_FILE);
        return Files.exists(old) && !Files.exists(file) ? old : file;
    }

    private static Path absolute(String folder, Path otherwise) {
        return folder != null && !folder.isBlank() && Path.of(folder).isAbsolute() ? Path.of(folder) : otherwise;
    }

    static Path renders() {
        return renders(System.getenv(), Path.of(System.getProperty("user.home")));
    }

    /** Windows can move the pictures of a user to OneDrive. */
    static Path renders(Map<String, String> environment, Path home) {
        Path oneDrive = absolute(environment.get("OneDrive"), home);
        Path pictures = Stream.of(home, oneDrive).map(folder -> folder.resolve("Pictures")).filter(Files::isDirectory)
                .findFirst().orElse(home);
        Path folder = pictures.resolve(RENDERS);
        Path old = pictures.resolve(OLD_RENDERS);
        return Files.isDirectory(old) && !Files.exists(folder) ? old : folder;
    }
}
