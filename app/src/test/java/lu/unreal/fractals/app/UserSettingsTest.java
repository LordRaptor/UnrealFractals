package lu.unreal.fractals.app;

import javafx.geometry.Dimension2D;
import lu.unreal.fractals.fractal.mandelbrot.MandelbrotFractal;
import lu.unreal.fractals.fractal.newton.NewtonFractal;
import lu.unreal.fractals.scene.ImageSize;
import lu.unreal.fractals.scene.Quality;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class UserSettingsTest {

    @TempDir
    Path folder;

    private UserSettings load() {
        return UserSettings.load(folder.resolve("new").resolve("settings.json"), folder.resolve("default"));
    }

    private void saveEverything() {
        try (UserSettings settings = load()) {
            settings.setSceneFolder(folder.resolve("scenes ä"));
            settings.setRenderFolder(folder.resolve("renders"));
            settings.setSizeUnit(PrintSize.Unit.INCHES);
            settings.setDpi(240);
            settings.setFinalRender(NewtonFractal.INSTANCE, new ImageSize(700, 500), new Quality(900, 3));
            settings.setWindow(new Dimension2D(1000.5, 700), true);
            settings.setFolded("roots", true);
            settings.setFolded("viewport", false);
            settings.notationProperty().set(Notation.POLAR);
            settings.save();
        }
    }

    @Test
    void everythingSurvivesTheNextStart() {
        saveEverything();
        try (UserSettings settings = load()) {
            assertEquals(folder.resolve("scenes ä"), settings.sceneFolder());
            assertEquals(folder.resolve("renders"), settings.renderFolder());
            assertEquals(PrintSize.Unit.INCHES, settings.sizeUnit());
            assertEquals(240, settings.dpi());
            assertEquals(new ImageSize(700, 500), settings.outputSize());
            assertEquals(new Quality(900, 3), settings.finalQuality(NewtonFractal.INSTANCE));
            assertEquals(new Dimension2D(1000.5, 700), settings.window());
            assertTrue(settings.maximized());
            assertEquals(Notation.POLAR, settings.notation());
            assertEquals(Set.of("roots", "polynomial", "preview-quality", "final-render"), settings.foldedSections());
        }
    }

    /** The settings of older versions do not mention these sections, which must not make them unfolded. */
    @Test
    void newerSectionsAreFoldedUntilTheUserUnfoldsThem() throws Exception {
        saveEverything();
        Path file = folder.resolve("new").resolve("settings.json");
        String older = Files.readString(file).replaceAll(",\\s*\"unfoldedSections\": \\[[^]]*]", "");
        assertFalse(older.contains("unfolded"));
        Files.writeString(file, older);
        try (UserSettings settings = load()) {
            assertTrue(settings.isFolded("nova-factor"));
            assertTrue(settings.isFolded("polynomial"));
            assertFalse(settings.isFolded("factor"));
            settings.setFolded("nova-factor", false);
            settings.save();
        }
        try (UserSettings settings = load()) {
            assertFalse(settings.isFolded("nova-factor"));
            assertTrue(settings.isFolded("nova-polynomial"));
            settings.setFolded("nova-factor", true);
            assertTrue(settings.isFolded("nova-factor"));
        }
    }

    @Test
    void theFirstStartHasDefaults() {
        try (UserSettings settings = load()) {
            assertNull(settings.sceneFolder());
            assertNull(settings.window());
            assertEquals(Notation.CARTESIAN, settings.notation());
            assertEquals(folder.resolve("default"), settings.renderFolder());
            assertEquals(SceneState.DEFAULT_OUTPUT_SIZE, settings.outputSize());
        }
    }

    @Test
    void everyFractalHasAFinalQualityOfItsOwn() throws Exception {
        saveEverything();
        try (UserSettings settings = load()) {
            assertEquals(new Quality(500, 2), settings.finalQuality(DiscFractal.INSTANCE));
            settings.setFinalRender(DiscFractal.INSTANCE, new ImageSize(80, 60), new Quality(77, 4));
            SceneState scene = settings.newScene(new DiscModule().start());
            assertEquals(new Quality(77, 4), scene.finalQuality());
            assertEquals(new ImageSize(80, 60), scene.outputSize());
            settings.save();
        }
        try (UserSettings settings = load()) {
            assertEquals(new Quality(77, 4), settings.finalQuality(DiscFractal.INSTANCE));
            assertEquals(new Quality(900, 3), settings.finalQuality(NewtonFractal.INSTANCE));
        }
    }

    @Test
    void aDamagedQualityOfOneFractalDoesNotAffectTheOthers() throws Exception {
        Path file = folder.resolve("new").resolve("settings.json");
        Files.createDirectories(file.getParent());
        for (String damaged : new String[]{"7", "{}", "{\"iterationLimit\": 0, \"supersampling\": 3}"}) {
            Files.writeString(file, "{\"finalQualities\": {\"a\": " + damaged + ", \"newton\": {\"iterationLimit\": 900, "
                    + "\"supersampling\": 3}, \"mandelbrot\": " + damaged + ", \"disc\": {\"iterationLimit\": 800, "
                    + "\"supersampling\": 4}, \"z\": " + damaged + "}}");
            try (UserSettings settings = load()) {
                assertEquals(new Quality(900, 3), settings.finalQuality(NewtonFractal.INSTANCE));
                assertEquals(new Quality(800, 4), settings.finalQuality(DiscFractal.INSTANCE));
                assertEquals(new Quality(5000, 2), settings.finalQuality(MandelbrotFractal.INSTANCE));
            }
        }
    }

    /** As version 1 saved them, when there were only Newton fractals. */
    @Test
    void readsTheFinalQualityOfOlderVersions() throws Exception {
        Path file = folder.resolve("new").resolve("settings.json");
        Files.createDirectories(file.getParent());
        Files.writeString(file, "{\"finalQuality\": {\"iterationLimit\": 900, \"supersampling\": 3}}");
        try (UserSettings settings = load()) {
            assertEquals(new Quality(900, 3), settings.finalQuality(NewtonFractal.INSTANCE));
            assertEquals(new Quality(500, 2), settings.finalQuality(DiscFractal.INSTANCE));
        }
    }

    /** Every single value can be wrong without any effect on the others. */
    @Test
    void damagedValuesHaveTheirDefaults() throws Exception {
        saveEverything();
        Path file = folder.resolve("new").resolve("settings.json");
        String text = Files.readString(file);
        String damaged = text.replace("\"INCHES\"", "\"MILES\"").replace("\"dpi\": 240", "\"dpi\": -3")
                .replace("\"POLAR\"", "\"SPHERICAL\"")
                .replace("\"width\": 1000.5", "\"width\": \"wide\"").replace("\"supersampling\": 3", "\"supersampling\": 9")
                .replaceFirst("\"sceneFolder\": \"[^\"]*\"", "\"sceneFolder\": \"a\\\\u0000b\"");
        Files.writeString(file, damaged);
        try (UserSettings settings = load()) {
            assertEquals(PrintSize.Unit.PIXELS, settings.sizeUnit());
            assertEquals(300, settings.dpi());
            assertEquals(Notation.CARTESIAN, settings.notation());
            assertNull(settings.window());
            assertNull(settings.sceneFolder());
            assertEquals(new Quality(500, 2), settings.finalQuality(NewtonFractal.INSTANCE));
            assertEquals(new ImageSize(700, 500), settings.outputSize());
            assertEquals(folder.resolve("renders"), settings.renderFolder());
        }
        for (String garbage : new String[]{"", "[]", "\0\0\0", text.substring(0, 60)}) {
            Files.writeString(file, garbage);
            try (UserSettings settings = load()) {
                assertEquals(300, settings.dpi());
                settings.setDpi(150);
                settings.save();
            }
            try (UserSettings settings = load()) {
                assertEquals(150, settings.dpi(), "a damaged file is replaced");
            }
        }
    }

    @Test
    void temporarySettingsAreNotSaved() throws Exception {
        try (UserSettings settings = UserSettings.temporary(folder.resolve("x"))) {
            settings.save();
        }
        try (var files = Files.list(folder)) {
            assertEquals(0, files.count());
        }
    }

    @Test
    void usesTheUsualFoldersOfTheSystem() throws Exception {
        Path home = folder.resolve("home");
        Path other = folder.resolve("other");
        assertEquals(other.resolve("Unreal Fractals").resolve("settings.json"),
                UserFolders.settingsFile("Windows 11", Map.of("APPDATA", other.toString()), home));
        assertEquals(home.resolve("AppData/Roaming/Unreal Fractals/settings.json"),
                UserFolders.settingsFile("Windows 10", Map.of(), home));
        assertEquals(other.resolve("unreal-fractals/settings.json"),
                UserFolders.settingsFile("Linux", Map.of("XDG_CONFIG_HOME", other.toString()), home));
        assertEquals(home.resolve(".config/unreal-fractals/settings.json"),
                UserFolders.settingsFile("Linux", Map.of("XDG_CONFIG_HOME", "relative"), home));

        Map<String, String> oneDrive = Map.of("OneDrive", other.toString());
        assertEquals(home.resolve("Unreal Fractals"), UserFolders.renders(oneDrive, home));
        Files.createDirectories(other.resolve("Pictures"));
        assertEquals(other.resolve("Pictures/Unreal Fractals"), UserFolders.renders(oneDrive, home));
        Files.createDirectories(home.resolve("Pictures"));
        assertEquals(home.resolve("Pictures/Unreal Fractals"), UserFolders.renders(oneDrive, home));
        assertFalse(Files.exists(home.resolve("Pictures/Unreal Fractals")));
    }

    /** Until version 1.2 the app had another name, and its folders too. */
    @Test
    void keepsUsingTheFoldersOfItsOldName() throws Exception {
        Path home = folder.resolve("home");
        Map<String, String> nothing = Map.of();
        Path oldSettings = home.resolve("AppData/Roaming/Fractal Explorer/settings.json");
        Path newSettings = home.resolve("AppData/Roaming/Unreal Fractals/settings.json");
        Files.createDirectories(oldSettings.getParent());
        assertEquals(newSettings, UserFolders.settingsFile("Windows 10", nothing, home), "an empty folder is not enough");
        Files.writeString(oldSettings, "{}");
        assertEquals(oldSettings, UserFolders.settingsFile("Windows 10", nothing, home));
        Files.createDirectories(newSettings.getParent());
        Files.writeString(newSettings, "{}");
        assertEquals(newSettings, UserFolders.settingsFile("Windows 10", nothing, home));

        Path oldLinux = home.resolve(".config/fractal-explorer/settings.json");
        Files.createDirectories(oldLinux.getParent());
        Files.writeString(oldLinux, "{}");
        assertEquals(oldLinux, UserFolders.settingsFile("Linux", nothing, home));

        Path oldRenders = Files.createDirectories(home.resolve("Pictures/Newton Fractals"));
        assertEquals(oldRenders, UserFolders.renders(nothing, home));
        Path newRenders = Files.createDirectories(home.resolve("Pictures/Unreal Fractals"));
        assertEquals(newRenders, UserFolders.renders(nothing, home));
    }
}
