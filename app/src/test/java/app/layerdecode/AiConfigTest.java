package app.layerdecode;

import app.layerdecode.core.Decoder;
import org.junit.Test;

import static app.layerdecode.AiConfig.Protocol.CHAT;
import static app.layerdecode.AiConfig.Protocol.RESPONSES;
import static app.layerdecode.FormatHints.Source.*;
import static org.junit.Assert.*;

public class AiConfigTest {
    @Test public void resolvesStandardAndCustomEndpoints() {
        String chat = "https://example.org/v1/chat/completions";
        for (String url : new String[]{"HTTPS://EXAMPLE.ORG", "https://example.org/",
                "https://example.org/v1", chat, chat + "/", "https://example.org/v1/responses"}) {
            AiConfig config = new AiConfig(CHAT, url, "  vendor/model:tag  ");
            assertEquals(chat, config.endpoint);
            assertEquals("vendor/model:tag", config.model);
            assertEquals("https://example.org/v1/responses", new AiConfig(RESPONSES, url, "id").endpoint);
        }
        AiConfig custom = new AiConfig(RESPONSES,
                "https://example.org:443/proxy/api/v1/chat/completions", "id");
        assertEquals("https://example.org:443/proxy/api/v1/responses", custom.endpoint);
        assertEquals("https://example.org/responses",
                new AiConfig(RESPONSES, "https://example.org/chat/completions", "id").endpoint);
        assertTrue(custom.sameTarget(new AiConfig(RESPONSES, custom.endpoint, "id")));
        assertFalse(custom.sameTarget(new AiConfig(RESPONSES, custom.endpoint, "other")));
        assertFalse(custom.sameTarget(new AiConfig(CHAT, custom.endpoint, "id")));
        assertFalse(custom.sameTarget(null));
    }

    @Test public void rejectsAmbiguousOrInsecureSettings() {
        for (String url : new String[]{"", "http://localhost:8888/v1", "ftp://x.net", "example.com",
                "https://", "https://example.com:0", "https://example.com:65536", "https://x:/v1",
                "https://user:password@example.org/v1", "https://example.org?token=value",
                "https://example.org/#fragment", "https://example.org/../v1",
                "https://example.org/%2f/%2e", "https://example.org/a/../b",
                "https://example.org//different", "https://bad.org\\@example.org", "https://example.org\nHost:x"}) {
            assertThrows(url, IllegalArgumentException.class, () -> new AiConfig(CHAT, url, "id"));
        }
        for (String name : new String[]{"  ", "test\nkey", "x\u202eabc", "a".repeat(193)}) {
            assertThrows(IllegalArgumentException.class, () -> new AiConfig(CHAT, "https://test.org", name));
        }
        assertFalse(AiConfig.validKey("key\r\nheader:value"));
        assertFalse(AiConfig.validKey("Bearer key"));
        assertFalse(AiConfig.validKey("a".repeat(4097)));
        assertTrue(AiConfig.validKey("abc_-123.foo"));
        assertTrue(AiConfig.validKey(""));
    }

    @Test public void onlyStructuralFeaturesCanReachTheModel() {
        String a = "MysteryPrivateContents+12345";
        String b = "ExampleAnotherSentence+67890";
        assertEquals(a.length(), b.length());
        String hints = FormatHints.from(a, WEB_FORM).features;
        assertEquals(hints, FormatHints.from(b, WEB_FORM).features);
        assertFalse(hints.contains("Mystery"));
        assertTrue(hints.contains("source=WEB_FORM"));
        assertTrue(hints.contains("plus"));
        assertTrue(FormatHints.from(".. / .-", UNKNOWN).features.contains("dots_dashes_slashes"));
        assertTrue(FormatHints.from("SGVsbG8=", UNKNOWN).features.contains("trailing_equals=1"));
        assertTrue(FormatHints.from("a%20b", URL).features.contains("percent_byte"));
        assertTrue(FormatHints.from("=?utf-8?B?TQ==?=", EMAIL).features.contains("mime_markers"));
        assertTrue(FormatHints.from("0".repeat(Decoder.MAX_INPUT), BYTES).features.length() < 512);
        assertThrows(IllegalArgumentException.class, () -> FormatHints.from(" ", UNKNOWN));
        assertThrows(IllegalArgumentException.class,
                () -> FormatHints.from("x".repeat(Decoder.MAX_INPUT + 1), UNKNOWN));
    }

    @Test public void onlyKnownTextFormatNamesAreAccepted() {
        assertEquals(Decoder.Mode.FORM, FormatHints.parse(" form\n"));
        assertEquals(Decoder.Mode.MORSE, FormatHints.parse("MORSE"));
        assertNull(FormatHints.parse("NONE"));
        for (String value : new String[]{null, "", "AUTO", "CAESAR", "URL\nBASE64",
                "https://localhost", "here is the result", "BASE64".repeat(20)}) {
            assertThrows(IllegalArgumentException.class, () -> FormatHints.parse(value));
        }
    }
}
