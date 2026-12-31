package app.layerdecode.core;

import app.layerdecode.core.Decoder.Mode;
import org.junit.Test;
import static org.junit.Assert.*;

public class ManualFormatsTest {
    @Test public void onlyAnExplicitShiftChangesLetters() {
        String sample = "Khoor, Zruog! AbC xyz 你好 🐇";
        assertTrue(Decoder.decode(sample).steps.isEmpty());
        assertTrue(Decoder.decode(sample, Mode.CAESAR).steps.isEmpty());
        assertEquals(sample, Decoder.decode(sample, Mode.CAESAR, 26).output());
        assertEquals(sample, Decoder.decode(sample, Mode.CAESAR, -1).output());
        Decoder.Result result = Decoder.decode(sample, Mode.CAESAR, 3);
        assertEquals("Hello, World! XyZ uvw 你好 🐇", result.output());
        assertEquals(1, result.steps.size());
        assertEquals(Mode.CAESAR, result.steps.get(0).mode);
        assertTrue(result.steps.get(0).note.contains("3"));
        assertEquals("Az", Decoder.decode("Ba", Mode.CAESAR, 1).output());
        assertEquals("Za", Decoder.decode("Yz", Mode.CAESAR, 25).output());
        assertTrue(Decoder.decode("中文 + 42", Mode.CAESAR, 3).steps.isEmpty());
        assertTrue(Decoder.decode("x".repeat(Decoder.MAX_INPUT + 1), Mode.CAESAR, 3).input.isEmpty());
    }

    @Test public void manualLayerKeepsHistoryAndContinuesWithEncodings() {
        Selection selection = Selection.analyze("VJn=", Mode.CAESAR, 3);
        assertFalse(selection.extracted);
        Decoder.Result result = selection.items.get(0).choice(0);
        assertEquals(2, result.steps.size());
        assertEquals("VJn=", result.input);
        assertEquals("SGk=", result.steps.get(0).text);
        assertEquals("Hi", selection.copyText(new int[0]));
        assertEquals("Hi", Decoder.decode("SGk=", Mode.BASE64, 3).output());
    }

    @Test public void morseNeedsWordAndLetterBoundaries() {
        String message = "... --- ... / .---- ..--- ...--";
        assertTrue(Decoder.decode(message).steps.isEmpty());
        assertEquals("SOS 123", Decoder.decode(message, Mode.MORSE).output());
        assertEquals("HI @", Decoder.decode(".... ..\n.--.-.", Mode.MORSE).output());
        assertEquals("A B", Decoder.decode(".-/-...", Mode.MORSE).output());
        assertTrue(Decoder.decode("... ------ ...", Mode.MORSE).steps.isEmpty());
        assertTrue(Decoder.decode("... x --- ...", Mode.MORSE).steps.isEmpty());
        assertTrue(Decoder.decode("...", Mode.AUTO).steps.isEmpty());
    }
}
