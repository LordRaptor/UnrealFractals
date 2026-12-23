package lu.unreal.newtonfractals.app;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.OptionalInt;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NumbersTest {

    @ParameterizedTest
    @CsvSource({"1, 1", "-0.5, -0.5", "' .25 ', 0.25", "3., 3", "+2e-3, 0.002", "'0,75', 0.75", "1E5, 100000"})
    void readsNumbers(String text, double expected) {
        assertEquals(expected, Numbers.parseDecimal(text).orElseThrow());
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "-", ".", "1e", "abc", "NaN", "Infinity", "1e999", "0x1p3", "1d", "1.000,5", "1 2"})
    void rejectsEverythingElse(String text) {
        assertTrue(Numbers.parseDecimal(text).isEmpty());
        assertTrue(Numbers.parseInteger(text).isEmpty());
    }

    @Test
    void readsIntegers() {
        assertEquals(OptionalInt.of(100), Numbers.parseInteger(" 100 "));
        assertTrue(Numbers.parseInteger("99999999999").isEmpty());
        assertTrue(Numbers.parseInteger("1.5").isEmpty());
    }

    @ParameterizedTest
    @CsvSource({"0, 0", "-0.0, 0", "4, 4", "100, 100", "-0.5, -0.5", "0.1, 0.1", "1e-10, 1e-10", "1.5e-7, 1.5e-7",
            "1e8, 1e8", "0.30000000000000004, 0.30000000000000004"})
    void writesNumbersThatReadBackExactly(double value, String expected) {
        assertEquals(expected, Numbers.exact(value));
        assertEquals(value + 0.0, Numbers.parseDecimal(expected).orElseThrow());
    }

    @ParameterizedTest
    @CsvSource({"-0.2112, 0.4333, 0.005, -0.211 + 0.433i", "1, -2, 1, 1 - 2i", "-0.0001, 0, 0.01, 0.00 + 0.00i",
            "12345.6, 0, 100, 12346 + 0i",
            "1.234567e-21, -5e-22, 1e-24, 1.235e-21 - 5.00e-22i", "0, 1.5e-30, 1e-23, 0 + 0i",
            "0.5, 1e-20, 1e-22, 0.5000000000000000 + 1.00e-20i"})
    void showsComplexNumbersWithUsefulDecimals(double re, double im, double resolution, String expected) {
        assertEquals(expected, Numbers.complex(re, im, resolution));
    }

    @ParameterizedTest
    @CsvSource({"1, 1x", "1.2, 1.2x", "0.25, 0.25x", "12.3456, 12.3x", "123456, 123000x", "2.5e9, 2.50e+09x",
            "0.0001, 1.00e-04x", "999.9, 1000x"})
    void showsZoomFactors(double factor, String expected) {
        assertEquals(expected, Numbers.zoom(factor));
    }
}
