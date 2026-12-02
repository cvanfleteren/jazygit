package net.vanfleteren.jazygit.core.process;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.vavr.collection.List;
import org.junit.jupiter.api.Test;

class WindowsArgumentsTest {

    @Test
    void anArgumentWithoutAQuoteIsLeftAsItIs() {
        assertEquals("C:\\Users\\me\\repo\\", WindowsArguments.escaped("C:\\Users\\me\\repo\\"));
        assertEquals("two words", WindowsArguments.escaped("two words"));
        assertEquals("", WindowsArguments.escaped(""));
    }

    @Test
    void aQuoteIsEscapedAndTheBackslashesBeforeItDoubled() {
        assertEquals("Fix \\\"x\\\" now", WindowsArguments.escaped("Fix \"x\" now"));
        assertEquals("\\\"", WindowsArguments.escaped("\""));
        assertEquals("a\\\\\\\"b", WindowsArguments.escaped("a\\\"b"));
        assertEquals("a\\\\\\\\\\\"b\\c", WindowsArguments.escaped("a\\\\\"b\\c"));
    }

    @Test
    void theProgramIsLeftAsItIs() {
        assertEquals(
                List.of("\"C:\\a b\\x.exe\"", "-m", "\\\"x\\\""),
                WindowsArguments.of(List.of("\"C:\\a b\\x.exe\"", "-m", "\"x\"")));
        assertEquals(List.empty(), WindowsArguments.of(List.empty()));
    }
}
