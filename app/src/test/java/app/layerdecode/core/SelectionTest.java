package app.layerdecode.core;

import org.junit.Test;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Random;
import java.util.zip.GZIPOutputStream;
import static org.junit.Assert.*;

/** What the user sees and copies, including ambiguity and boundaries between snippets. */
public class SelectionTest {
    private static final String SAMPLE = "JUU4JTkzJTlEJUU3JTg5JTk5";
    private static String b64(String s) {
        return Base64.getEncoder().encodeToString(s.getBytes(StandardCharsets.UTF_8));
    }

    private static Selection check(String source, String... expected) {
        Selection s = Selection.analyze(source, Decoder.Mode.AUTO);
        assertEquals(source, s.original);
        assertEquals(source, expected.length, s.items.size());
        for (int i = 0; i < expected.length; i++) {
            Selection.Item item = s.items.get(i);
            assertEquals(source, expected[i], item.choices.get(0).output());
            assertTrue(item.choices.size() <= 3);
            for (Decoder.Result option : item.choices) {
                assertEquals(item.input, option.input);
                assertTrue(option.steps.size() <= Decoder.MAX_STEPS);
            }
        }
        assertEquals(String.join("\n", expected), s.copyText(new int[expected.length]));
        return s;
    }

    @Test public void selectsOnlyThePayloadWithinProse() {
        Selection result = check("这是一段测试：" + SAMPLE + "。", "蓝牙");
        assertTrue(result.extracted);
        assertEquals(SAMPLE, result.items.get(0).input);
        assertEquals("Base64  →  URL", result.items.get(0).choices.get(0).path());
        check("「" + SAMPLE + "」", "蓝牙");
        check("👋 你好，SGVsbG8=。", "Hello");
        check("prefix (SGVsbG8=) suffix!", "Hello");
        check("取值：%E4%BD%A0%E5%A5%BD。", "你好");
        check("转义：\\u4F60\\u597D。", "你好");
        check("字节：48 65 6C 6C 6F。", "Hello");
        check("十六进制：E4BDA0E5A5BD。", "你好");
        check("【SGVs\u200bbG8=】", "Hello");
    }

    @Test public void extractsValuesWithoutChangingOrFollowingLinks() {
        check("https://example.org/share?msg=SGVsbG8%3D&id=4869", "Hello");
        check("https://example.org/?msg=5L2g5aW9&other=" + SAMPLE, "你好", "蓝牙");
        check("{\"msg\":\"5L2g5aW9\"}", "你好");
        check("data:text/plain;charset=utf-8;base64,5L2g5aW9", "你好");
        check("https://example.org/?id=4869", "https://example.org/?id=4869");
        check("链接：https://example.com/?q=SGk%3D", "Hi");
    }

    @Test public void mixedEscapesRemainSeparateAndWholeStreamsStillWork() {
        check("内容：abc%20def 和 SGk=", "abc def", "Hi");
        check("内容：SGk。", "Hi");
        check("Hex: 4869", "Hi");
        check("十六进制：4869。", "Hi");
        check("SGVsbG8=,=E4=BD=A0=E5=A5=BD", "Hello", "你好");
        check("标签：&lt;hi&gt;，问候：SGVsbG8=。", "<hi>", "Hello");
        check("内容为&#20320;&#22909;。", "你好");
        check("标题：=?UTF-8?B?5L2g5aW9?=，示例：SGVsbG8=。", "你好", "Hello");
        check("你好%20世界", "你好 世界");
        check("JUU4JTkz\nJTlEJUU3\nJTg5JTk5", "蓝牙");
        check("4869\n4F4B", "Hi", "OK");
    }

    @Test public void shortLabeledValuesAndEscapedPunctuationKeepTheirBoundaries() {
        check("Base64: QWJj", "Abc");
        check("账号：QWJj，code：REVG", "Abc", "DEF");
        check("Hello%20world!", "Hello world!");
        check("Hello%20world，欢迎。", "Hello world");
        check("https://example.org/?q=QWJj&id=4869", "Abc");
        check("选中文本：%E4%BD%A0%E5%A5%BD，然后是%21", "你好", "!");
    }

    @Test public void plainAssignmentsAreNotQuotedPrintable() {
        for (String text : new String[]{"abc=2024&id=4869", "id=2024\ncount=4142",
                "user=abc&sort=desc", "page=20&filter=all", "v=41; n=42"}) {
            check(text, text);
            assertTrue(Decoder.decode(text).steps.isEmpty());
        }
        check("hello=20world", "hello world");
        check("=41=42=43", "ABC");
        check("abc=2024&id=4869&msg=SGVsbG8=", "Hello");
    }

    @Test public void independentlyDecodesRepeatedAndMixedItemsInOrder() {
        check("SGVsbG8=\r\n5L2g5aW9", "Hello", "你好");
        check("5L2g5aW9\n5LiW55WM", "你好", "世界");
        check("SGVsbG8=   5L2g5aW9", "Hello", "你好");
        check("一、SGVsbG8=；二、" + SAMPLE + "；三、SGVsbG8=。", "Hello", "蓝牙", "Hello");
        check("标题\nSGVsbG8=\n\nE4BDA0E5A5BD\n" + SAMPLE + "\n结尾", "Hello", "你好", "蓝牙");
        check("设备：" + SAMPLE + "，问候：5L2g5aW9。", "蓝牙", "你好");
        check("SGVsbG8=，%E4%BD%A0%E5%A5%BD；\\u4e16\\u754c", "Hello", "你好", "世界");
    }

    @Test public void doesNotBreakSoftWrappingOrStructuredContent() {
        assertFalse(check("SGVs\r\nbG8=", "Hello").extracted);
        check("hel=\r\nlo=20world", "hello world");
        check("=?UTF-8?Q?=E4=BD=A0=E5=A5=BD?= \r\n =?UTF-8?B?IOS4lueVjA==?=", "你好 世界");
        check("你 &amp; 我", "你 & 我");
        check("A+B%20C", "A+B C");
        check("48 65 6C 6C 6F", "Hello");
        check("01001000 01101001", "Hi");
        check("65 66", "AB");
        check("A%20B%E4%BD%ZZ", "A B%E4%BD%ZZ");
        String plain = "Wrap this line without splitting the payload. ".repeat(7);
        for (int width : new int[]{64, 76}) {
            String wrapped = b64(plain).replaceAll("(.{" + width + "})", "$1\r\n");
            check(wrapped, plain);
        }
        check("NGY0Yg%3D%3D", "OK");
        check("ZThhN2EzZTdhMDgxZTY4ODkwZTU4YTlm", "解码成功");
        check(SAMPLE, "蓝牙");
    }

    @Test public void offersTheDeeperLayerWithoutAutomaticallyEatingShortLabels() {
        Selection s = check("UVE=", "QQ");
        assertEquals(2, s.items.get(0).choices.size());
        assertEquals("A", s.copyText(new int[]{1}));
        assertEquals(1, s.items.get(0).choices.get(0).steps.size());
        assertEquals(2, s.items.get(0).choices.get(1).steps.size());
        assertEquals("Hi", check("NDg2OQ==", "4869").copyText(new int[]{1}));
        check(b64("SGVsbG8="), "Hello");
        check("5L2g5aW9", "你好");
        check("SGVsbG8=", "Hello");
    }

    @Test public void distinguishesCompetingFormatsAndHonorsManualOverrides() {
        assertEquals(")*", check("41 42", "AB").copyText(new int[]{1}));
        assertEquals("ef", check("65 66", "AB").copyText(new int[]{1}));
        assertEquals("A B+C", check("A+B%2BC", "A+B+C").copyText(new int[]{1}));
        Selection manual = Selection.analyze("41 42", Decoder.Mode.DECIMAL);
        assertEquals(")*", manual.copyText(new int[]{0}));
        assertEquals(1, manual.items.get(0).choices.size());
        Selection joined = Selection.analyze("5L2g5aW9\n5LiW55WM", Decoder.Mode.BASE64);
        assertEquals("你好世界", joined.copyText(new int[]{0}));
        assertFalse(joined.extracted);
    }

    @Test public void choicesAreIndependentAndCopyUsesOnlyTheSelectedText() {
        Selection s = check("UVE=\nNDg2OQ==\nSGVsbG8=", "QQ", "4869", "Hello");
        assertEquals("A\n4869\nHello", s.copyText(new int[]{1, 0, 0}));
        assertEquals("QQ\nHi\nHello", s.copyText(new int[]{0, 1, 0}));
        assertEquals("QQ\n4869\nHello", s.copyText(new int[]{-1, 99, 0}));
        check(b64("  中文  \n"), "  中文  \n");
    }

    @Test public void ordinaryProseAndMalformedTokensDoNotBecomeBatches() {
        for (String text : new String[]{"普通文字", "Hello world! This is a plain message.",
                "价格 4869 元，编号 4142。", "id=4869", "保存到 C:\\new\\test.txt",
                "version 1.2.0, Android 6.0", "今天是 2026-12-19", "QQ 音乐",
                "foo=42", "https://github.com/tibbar213/LayerDecode", "SGVsbG8==",
                "无效：SGVsbG8==。", "id=2024&count=1200", "a+b", "C++"}) {
            Selection s = check(text, text);
            assertFalse(text, s.extracted);
            assertTrue(text, s.items.get(0).choices.get(0).steps.isEmpty());
        }
    }

    @Test public void batchAndExpansionLimitsAreVisibleAndBounded() throws Exception {
        Selection s = Selection.analyze("SGVsbG8=\n".repeat(100), Decoder.Mode.AUTO);
        assertEquals(Selection.MAX_ITEMS, s.items.size());
        assertFalse(s.notice.isEmpty());
        assertEquals("Hello\n".repeat(Selection.MAX_ITEMS).trim(), s.copyText(new int[s.items.size()]));
        assertEquals("", Selection.analyze("x".repeat(65537), Decoder.Mode.AUTO).original);
        assertEquals("", Selection.analyze(null, Decoder.Mode.AUTO).original);
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (GZIPOutputStream out = new GZIPOutputStream(bytes)) {
            out.write("!".repeat(74000).getBytes(StandardCharsets.UTF_8));
        }
        String token = Base64.getEncoder().encodeToString(bytes.toByteArray());
        Selection limited = Selection.analyze("1：" + token + " 2：" + token, Decoder.Mode.AUTO);
        assertEquals(1, limited.items.size());
        assertFalse(limited.notice.isEmpty());
        assertEquals(74000, limited.copyText(new int[]{0}).length());
    }

    @Test public void randomUnicodeAndComposedSelectionsStayIntact() {
        Random r = new Random(72);
        for (int i = 0; i < 80; i++) {
            String a = "测试 " + r.nextInt(9999) + " 👏";
            String b = "欢迎 " + r.nextInt(9999) + " 🎉";
            check("一：" + b64(a) + "。二：" + b64(b64(b)) + "！", a, b);
        }
    }

    @Test public void randomBoundariesAndLongBrokenSelectionsStayBounded() {
        String characters = "abcdEFGH0123456789?%/+=-_ #&:;@\\{}!「」。\r\n\t😀";
        Random random = new Random(106);
        for (int i = 0; i < 1500; i++) {
            StringBuilder input = new StringBuilder();
            for (int j = random.nextInt(320); j > 0; j--) {
                input.append(characters.charAt(random.nextInt(characters.length())));
            }
            Selection s = Selection.analyze(input.toString(), Decoder.Mode.AUTO);
            assertTrue(s.items.size() > 0 && s.items.size() <= Selection.MAX_ITEMS);
            assertTrue(s.copyText(new int[0]).length() <= Decoder.MAX_BYTES);
        }
        for (String text : new String[]{"&amp;".repeat(13000), "A".repeat(65536),
                "\\u4F60".repeat(10000), "data:".repeat(12000), "SGVsbG8= ".repeat(7000)}) {
            Selection s = Selection.analyze(text, Decoder.Mode.AUTO);
            assertTrue(s.items.size() > 0 && s.items.size() <= Selection.MAX_ITEMS);
            assertTrue(s.copyText(new int[0]).length() <= Decoder.MAX_BYTES);
        }
    }
}
