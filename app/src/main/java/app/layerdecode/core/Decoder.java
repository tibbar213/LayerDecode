package app.layerdecode.core;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Pure text in, immutable text and a reversible-to-view history out. No Android dependencies. */
public final class Decoder {
    public static final int MAX_INPUT = 65_536;
    public static final int MAX_BYTES = 131_072;
    public static final int MAX_STEPS = 12;
    static final int MAX_TOTAL = 524_288;
    private static volatile boolean english;

    /** The Android shell configures this once per Activity. JVM tests keep Chinese by default. */
    public static void setEnglish(boolean value) { english = value; }

    public static boolean isEnglish() { return english; }

    public static String text(String chinese, String englishText) {
        return english ? englishText : chinese;
    }

    public enum Mode {
        AUTO("自动识别", "Auto detect"), CAESAR("凯撒密码 · 已知位移", "Caesar · known shift"),
        BASE64("Base64 / URL-safe", "Base64 / URL-safe"),
        HEX("Hex 十六进制", "Hex"), URL("URL 百分号", "URL percent-encoding"),
        FORM("表单 URL（+ 为空格）", "Form URL (+ as space)"),
        UNICODE("Unicode / 转义", "Unicode / escapes"), HTML("HTML 实体", "HTML entities"),
        BASE32("Base32", "Base32"), BINARY("二进制", "Binary"), DECIMAL("十进制字节", "Decimal bytes"),
        OCTAL("八进制字节", "Octal bytes"), BASE58("Base58", "Base58"), ASCII85("Ascii85", "Ascii85"),
        QUOTED_PRINTABLE("Quoted-Printable", "Quoted-Printable"), MIME("邮件标题", "MIME header"),
        DATA_URI("Data URI", "Data URI"), MORSE("摩尔斯电码", "Morse code");

        private final String chinese, english;

        Mode(String chinese, String english) {
            this.chinese = chinese;
            this.english = english;
        }

        public String title() { return Decoder.text(chinese, english); }
    }

    public static final class Step {
        public final String name;
        public final String text;
        public final String note;
        final Mode mode;

        Step(String name, String text) { this(name, text, ""); }

        Step(String name, String text, String note) { this(name, text, note, null); }

        private Step(String name, String text, String note, Mode mode) {
            this.name = name;
            this.text = text;
            this.note = note;
            this.mode = mode;
        }

        Step via(Mode format) {
            return mode == null ? new Step(name, text, note, format) : this;
        }
    }

    public static final class Result {
        public final String input;
        public final List<Step> steps;
        public final String message;
        final boolean stopped;

        Result(String input, List<Step> steps, String message) {
            this(input, steps, message, false);
        }

        private Result(String input, List<Step> steps, String message, boolean stopped) {
            this.input = input;
            this.steps = Collections.unmodifiableList(steps);
            this.message = message;
            this.stopped = stopped;
        }

        public String output() {
            return steps.isEmpty() ? input : steps.get(steps.size() - 1).text;
        }

        public String path() {
            StringBuilder s = new StringBuilder();
            for (Step step : steps) {
                if (s.length() != 0) s.append("  →  ");
                s.append(step.name);
            }
            return s.toString();
        }
    }

    // More specific syntax wins. A plain '+' by itself never triggers form decoding.
    private static final Mode[] ORDER = {
            Mode.DATA_URI, Mode.MIME, Mode.UNICODE, Mode.HTML, Mode.URL,
            Mode.QUOTED_PRINTABLE, Mode.BINARY, Mode.OCTAL, Mode.DECIMAL, Mode.HEX,
            Mode.ASCII85, Mode.BASE32, Mode.BASE64, Mode.BASE58
    };

    private Decoder() {}

    public static Result decode(String source) { return decode(source, Mode.AUTO); }

    /** A manual choice fixes the first transform only. All subsequent steps use detection. */
    public static Result decode(String source, Mode first) {
        return decode(source, first, 0);
    }

    static Result decode(String source, Mode first, int shift) {
        List<Step> steps = new ArrayList<>();
        if (source == null || source.trim().isEmpty()) {
            return new Result("", steps, text("没有收到文字，请重新选择或粘贴文本。",
                    "No text was received. Select or paste text and try again."));
        }
        if (source.length() > MAX_INPUT) {
            return new Result("", steps, text("文本过长，请分段选择，每段最多 65,536 个字符。",
                    "The text is too long. Select it in sections of at most 65,536 characters."));
        }
        if (first == Mode.CAESAR && (shift < 1 || shift > 25)) {
            return new Result(source, steps, text("请输入已知的位移量（1–25）。",
                    "Enter the known shift (1–25)."));
        }
        String value = source;
        int total = value.length();
        for (;;) {
            if (Thread.currentThread().isInterrupted()) return new Result(source, steps,
                    text("解码已停止。", "Decoding stopped."), true);
            Step step;
            try {
                step = steps.isEmpty() && first == Mode.CAESAR
                        ? undoShift(value, shift) : next(value, steps.isEmpty() ? first : Mode.AUTO);
            } catch (DecodeLimit e) {
                return new Result(source, steps, e.getMessage(), true);
            }
            if (step == null) break;
            if (steps.size() >= MAX_STEPS || (total += step.text.length()) > MAX_TOTAL) {
                return new Result(source, steps,
                        text("已到达解码上限，以下是最后一层可读结果。",
                                "The decoding limit was reached. Showing the last readable layer."), true);
            }
            steps.add(step);
            value = step.text;
        }
        String message = "";
        if (steps.isEmpty()) {
            message = first == Mode.CAESAR
                    ? text("原文中没有可移位的英文字母。", "No English letters to shift.")
                    : first == Mode.AUTO
                    ? text("没有识别出可解码的文本。可手动指定格式，或检查选区是否完整。",
                            "No decodable text was recognized. Choose a format or check that the selection is complete.")
                    : text("按所选格式未得到可读文本，请检查原文或换一种格式。",
                            "The selected format produced no readable text. Check the source or choose another format.");
        }
        return new Result(source, steps, message);
    }

    // Manual only. The supplied encryption shift applies once to ASCII letters.
    private static Step undoShift(String value, int shift) {
        char[] letters = value.toCharArray();
        boolean changed = false;
        for (int i = 0; i < letters.length; i++) {
            char c = letters[i];
            int base;
            if (c >= 'A' && c <= 'Z') base = 'A';
            else if (c >= 'a' && c <= 'z') base = 'a';
            else continue;
            letters[i] = (char) (base + (c - base + 26 - shift) % 26);
            changed = true;
        }
        return changed ? new Step(text("凯撒密码", "Caesar"), new String(letters),
                text("位移 ", "shift ") + shift, Mode.CAESAR) : null;
    }

    private static Step next(String value, Mode first) {
        boolean auto = first == null || first == Mode.AUTO;
        String trimmed = value.trim();
        if (trimmed.isEmpty()) return null;
        for (Mode mode : auto ? ORDER : new Mode[]{first}) {
            Step step;
            switch (mode) {
                case DATA_URI: step = Escapes.dataUri(trimmed); break;
                case MIME: step = Escapes.mime(value); break;
                case UNICODE: step = Escapes.unescape(value, auto); break;
                case URL: case FORM: step = Escapes.percent(value, mode == Mode.FORM); break;
                case HTML: step = Escapes.entities(value); break;
                case QUOTED_PRINTABLE: step = Escapes.quotedPrintable(value, auto); break;
                case MORSE: step = Morse.read(trimmed); break;
                default: step = Packed.read(mode, trimmed, auto);
            }
            if (step != null && !value.equals(step.text) && TextBytes.readable(step.text)) {
                return step.via(mode);
            }
        }
        return null;
    }

    static final class DecodeLimit extends RuntimeException {
        DecodeLimit(String message) { super(message); }
    }
}
