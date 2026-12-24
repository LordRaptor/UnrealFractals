package lu.unreal.newtonfractals.files;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FileNamesTest {

    @ParameterizedTest
    @ValueSource(strings = {"a", "Mein schönes Bild 2.png", ".hidden", "console", "com10", "nullable.png", "a.nul", "COM", "a  b"})
    void allowsWhatEverySystemCanStore(String name) {
        assertTrue(FileNames.isPortable(name));
    }

    /** Windows sends what is written to such a name to a device, or fails in confusing ways. */
    @ParameterizedTest
    @ValueSource(strings = {"nul", "NUL.png", "Con.png", "aux.png", "prn.tar.gz", "com1.png", "LPT9", "com¹", "nul .png",
            "CONIN$", "", " ", " a", "a ", "a.", "..", "a/b", "a\\b", "c:a", "a?", "a\nb"})
    void refusesEverythingElse(String name) {
        assertFalse(FileNames.isPortable(name));
    }
}
