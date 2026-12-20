package app.layerdecode.core;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.junit.Assert.*;

import org.junit.Test;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.net.URLEncoder;
import java.util.Base64;
import java.util.Random;
import java.util.zip.DeflaterOutputStream;
import java.util.zip.GZIPOutputStream;

public class DecoderTest {
    @Test public void englishPresentationCanBeSelectedWithoutChangingTheDecoder() {
        boolean previous = Decoder.isEnglish();
        try {
            Decoder.setEnglish(true);
            assertEquals("Auto detect", Decoder.Mode.AUTO.title());
            assertEquals("The text is too long. Select it in sections of at most 65,536 characters.",
                    Decoder.decode("x".repeat(Decoder.MAX_INPUT + 1)).message);
            assertEquals("Base64  →  URL", Decoder.decode("JUU4JTkzJTlEJUU3JTg5JTk5").path());
        } finally {
            Decoder.setEnglish(previous);
        }
    }

    private static void expect(String expected, String input) {
        Decoder.Result result = Decoder.decode(input);
        assertEquals(input + " via " + result.path(), expected, result.output());
        assertFalse(input, result.steps.isEmpty());
        assertTrue(input + " " + result.message, result.message.isEmpty());
    }

    private static void unchanged(String... sources) {
        for (String s : sources) {
            Decoder.Result result = Decoder.decode(s);
            assertEquals(s + " via " + result.path(), s, result.output());
            assertTrue(s, result.steps.isEmpty());
        }
    }

    private static String b64(String s) {
        return Base64.getEncoder().encodeToString(s.getBytes(UTF_8));
    }

    @Test public void exampleChainHasRealHistory() {
        String source = "SGVsbG8sIOS4lueVjO%2B8gQ%3D%3D";
        Decoder.Result r = Decoder.decode(source);
        assertEquals(source, r.input);
        assertEquals("URL  →  Base64", r.path());
        assertEquals("SGVsbG8sIOS4lueVjO+8gQ==", r.steps.get(0).text);
        assertEquals("Hello, 世界！", r.output());
        expect("OK", "NGY0Yg%3D%3D");
        expect("解码成功", "ZThhN2EzZTdhMDgxZTY4ODkwZTU4YTlm");
        expect("hello", b64(b64(b64(b64(b64("hello"))))));
    }

    @Test public void urlAndFormKeepDifferentPlusSemantics() {
        expect("A+B C", "A+B%20C");
        expect("C++ 文档", "C%2B%2B%20%E6%96%87%E6%A1%A3");
        expect("x+z", "%2578%252Bz");
        expect("你好", "%C4%E3%BA%C3");
        assertEquals("A B+C", Decoder.decode("A+B%2BC", Decoder.Mode.FORM).output());
        assertEquals("A B", Decoder.decode("A+B", Decoder.Mode.FORM).output());
        unchanged("C++", "2+2=4", "a+b", "100% complete", "%E4%BD", "%ZZ", "https://host/path?id=42");
    }

    @Test public void entitiesAndCodePoints() {
        expect("你 & 我", "&#x4f60; &amp; &#25105;");
        expect("你好", "&amp;#20320;&amp;#22909;");
        expect("<p>© …</p>", "&lt;p&gt;&copy;&thinsp;&hellip;&lt;/p&gt;");
        expect("🦊", "&#129418;");
        expect("你好 👋", "\\u4f60\\u597d \\ud83d\\udc4b");
        expect("中文", "%u4E2D%u6587");
        expect("你好", "\\\\u4f60\\\\u597d");
        expect("🦊", "\\U0001F98A");
        expect("🦊", "\\u{1F98A}");
        expect("你 🦊", "U+4F60 U+1F98A");
        expect("你好", "\\xE4\\xBD\\xA0\\xE5\\xA5\\xBD");
        expect("A\nB\tC", "\"A\\nB\\tC\"");
        unchanged("&bogus;", "&#x110000;", "\\ud83d", "\\u123Z", "C:\\new\\test.txt");
    }

    @Test public void byteSequences() {
        expect("Hi", "4869");
        expect("AB", "41 42");
        expect("AB", "65 66");
        expect("Hey", "48 65 79");
        assertEquals(")*", Decoder.decode("41 42", Decoder.Mode.DECIMAL).output());
        expect("Hello", "48 65 6C 6C 6F");
        expect("Hello", "0x48, 0x65, 0x6c, 0x6c, 0x6f");
        expect("你好", "E4BDA0E5A5BD");
        expect("你好", "C4E3BAC3");
        expect("你好", "228,189,160,229,165,189");
        expect("Hello", "72 101 108 108 111");
        expect("Hi", "01001000 01101001");
        expect("Hi", "0100100001101001");
        expect("Hi", "\\110\\151");
        expect("Hi", "FFFE48006900");
        expect("Hi", "00480069");
        expect("Hi", "FEFF00480069");
        expect("Hi", "EFBBBF4869");
        assertEquals("Hi", Decoder.decode("110 151", Decoder.Mode.OCTAL).output());
    }

    @Test public void packedRfcEncodings() {
        expect("你好", "5L2g5aW9");
        expect("Hello", "SGVsbG8=");
        expect("Hello", "SGVs\r\nbG8");
        expect("Hello", "\ufeffSGVs\u200bbG8=\u00a0");
        expect("Hello", "  SGVsbG8=\r\n");
        expect("M", "TQ==");
        expect("M", "TQ");
        expect("Hi", "SGk");
        expect("M", b64("TQ"));
        expect("Hey", "SGV5");
        expect("🦊", Base64.getUrlEncoder().withoutPadding().encodeToString("🦊".getBytes(UTF_8)));
        expect("foobar", "MZXW6YTBOI======");
        expect("中文测试", "4S4K3ZUWQ7TLLC7IV6KQ====");
        expect("Hello", "JBSWY3DP");
        expect("Hello World!", "2NEpo7TZRRrLZSi2U");
        expect("Hello world", "<~87cURD]j7BEbo7~>");
        assertEquals("M", Decoder.decode("TQ", Decoder.Mode.BASE64).output());
        assertEquals("A", Decoder.decode("41", Decoder.Mode.HEX).output());
        assertNull(Packed.base64("SGVsbG8==", false));
        assertNull(Packed.base64("S=GVsbG8", false));
        assertNull(Packed.base64("AR==", false));
        assertNull(Packed.base64("AAA===", false));
    }

    @Test public void structuredEncodings() {
        expect("你好", "data:text/plain;charset=utf-8;base64,5L2g5aW9");
        expect("Hi!", "data:text/plain,Hi%21");
        expect("café", "data:text/plain;charset=iso-8859-1,caf%E9");
        expect("café", "data:text/plain;charset=iso-8859-1;base64,Y2Fm6Q==");
        expect("你好", "data:text/plain;charset=GBK,%C4%E3%BA%C3");
        expect("你好", "=?UTF-8?B?5L2g5aW9?=");
        expect("你好 世界", "=?UTF-8?Q?=E4=BD=A0=E5=A5=BD?= \r\n =?UTF-8?B?IOS4lueVjA==?=");
        expect("你好", "=E4=BD=A0=E5=A5=BD");
        expect("hello world", "hel=\r\nlo=20world");
        expect("ABC", "=41=42=43");
    }

    private static String compress(String raw, boolean gzip) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (OutputStream out = gzip ? new GZIPOutputStream(bytes) : new DeflaterOutputStream(bytes)) {
            out.write(raw.getBytes(UTF_8));
        }
        return Base64.getEncoder().encodeToString(bytes.toByteArray());
    }

    @Test public void compressedDataAndLimit() throws IOException {
        for (boolean gzip : new boolean[]{true, false}) {
            String data = compress("SGVsbG8=", gzip);
            expect("Hello", data);
            assertEquals(gzip ? "Gzip" : "Zlib", Decoder.decode(data).steps.get(0).note);
            String bomb = compress("a".repeat(Decoder.MAX_BYTES + 1), gzip);
            assertTrue(Decoder.decode(bomb).message.contains("128 KiB"));
            unchanged(data.substring(0, data.length() - 4));
        }
    }

    @Test public void avoidsPlausiblePlainTextAndBinary() {
        unchanged("Hello", "hello world", "test", "password", "中文和 emoji 😄", "2026-12-19",
                "example", "abcd", "Some text", "deadbeef", "12345678", "00000000", "null",
                "http://example.org", "100%", "SGVsbG8==", "====", "foo=42", "C:\\temp", "a.txt",
                "AAECAwQFBg==", "iVBORw0KGgo=", "Base64", "2024", "OK", "UTF-8",
                "id=2024", "JAVA", "DEADBEEF", "2026", "PASSWORD");
        assertEquals("", Decoder.decode(null).output());
        assertEquals("", Decoder.decode("  \n").output());
    }

    @Test public void partialUrlsAreVisibleAndWhitespaceIsPreserved() {
        Decoder.Result partial = Decoder.decode("A%20B%E4%BD%ZZ");
        assertEquals("A B%E4%BD%ZZ", partial.output());
        assertTrue(partial.steps.get(0).note.contains("无效"));
        expect(" ", "%20");
        expect("  中文  \n", b64("  中文  \n"));
    }

    @Test public void depthAndSizeGuards() {
        String s = "终点";
        for (int i = 0; i < Decoder.MAX_STEPS + 1; i++) s = b64(s);
        Decoder.Result r = Decoder.decode(s);
        assertEquals(Decoder.MAX_STEPS, r.steps.size());
        assertFalse(r.message.isEmpty());
        assertEquals(b64("终点"), r.output());
        assertTrue(Decoder.decode("x".repeat(Decoder.MAX_INPUT + 1)).message.contains("过长"));
        assertTrue(Decoder.decode("=".repeat(Decoder.MAX_INPUT)).steps.isEmpty());
        assertTrue(Decoder.decode("A".repeat(Decoder.MAX_INPUT)).steps.isEmpty());
    }

    @Test public void reversibleRoundTrips() throws Exception {
        Random random = new Random(35954333L);
        for (int i = 0; i < 160; i++) {
            StringBuilder original = new StringBuilder("测试／");
            for (int n = 0; n < 1 + i % 45; n++) original.append((char) (0x4e00 + random.nextInt(20000)));
            original.append(" 👋  \n");
            String s = original.toString();
            String b = b64(s);
            expect(s, b);
            expect(s, URLEncoder.encode(b, "UTF-8"));
            expect(s, Base64.getUrlEncoder().withoutPadding().encodeToString(s.getBytes(UTF_8)));
            expect(s, b64(b64(b)));
        }
    }

    @Test public void malformedInputsStayBounded() {
        Random random = new Random(42346);
        String alphabet = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz %#&;_+?=,\\/:-{}<~>\"";
        for (int i = 0; i < 3000; i++) {
            StringBuilder data = new StringBuilder();
            for (int j = random.nextInt(180); j > 0; j--) data.append(alphabet.charAt(random.nextInt(alphabet.length())));
            Decoder.Result r = Decoder.decode(data.toString());
            assertTrue(r.steps.size() <= Decoder.MAX_STEPS);
            assertTrue(r.output().length() <= Decoder.MAX_BYTES);
        }
    }
}
