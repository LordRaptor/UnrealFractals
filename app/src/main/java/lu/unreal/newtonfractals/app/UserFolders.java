package lu.unreal.newtonfractals.app;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.stream.Stream;

/** Where files of a user belong on this computer. */
final class UserFolders {

    private static final String SETTINGS_FILE = "settings.json";
    private static final String RENDERS = "Newton Fractals";

    private UserFolders() {
    }

    static Path settingsFile() {
        return settingsFile(System.getProperty("os.name"), System.getenv(), Path.of(System.getProperty("user.home")));
    }

    static Path settingsFile(String system, Map<String, String> environment, Path home) {
        if (system.startsWith("Windows")) {
            return absolute(environment.get("APPDATA"), home.resolve("AppData").resolve("Roaming"))
                    .resolve(SceneDocument.APP_NAME).resolve(SETTINGS_FILE);
        }
        return absolute(environment.get("XDG_CONFIG_HOME"), home.resolve(".config"))
                .resolve("fractal-explorer").resolve(SETTINGS_FILE);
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
        return Stream.of(home, oneDrive).map(folder -> folder.resolve("Pictures")).filter(Files::isDirectory)
                .findFirst().orElse(home).resolve(RENDERS);
    }
}
