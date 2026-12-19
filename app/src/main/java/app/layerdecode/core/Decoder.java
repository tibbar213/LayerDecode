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

    public enum Mode {
        AUTO("自动识别"), BASE64("Base64 / URL-safe"), HEX("Hex 十六进制"),
        URL("URL 百分号"), FORM("表单 URL（+ 为空格）"), UNICODE("Unicode / 转义"),
        HTML("HTML 实体"), BASE32("Base32"), BINARY("二进制"), DECIMAL("十进制字节"),
        OCTAL("八进制字节"), BASE58("Base58"), ASCII85("Ascii85"),
        QUOTED_PRINTABLE("Quoted-Printable"), MIME("邮件标题"), DATA_URI("Data URI");

        public final String title;

        Mode(String title) { this.title = title; }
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
        List<Step> steps = new ArrayList<>();
        if (source == null || source.trim().isEmpty()) {
            return new Result("", steps, "没有收到文字，请重新选择或粘贴文本。");
        }
        if (source.length() > MAX_INPUT) {
            return new Result("", steps, "文本过长，请分段选择，每段最多 65,536 个字符。");
        }
        String value = source;
        int total = value.length();
        for (;;) {
            if (Thread.currentThread().isInterrupted()) return new Result(source, steps, "解码已停止。", true);
            Step step;
            try {
                step = next(value, steps.isEmpty() ? first : Mode.AUTO);
            } catch (DecodeLimit e) {
                return new Result(source, steps, e.getMessage(), true);
            }
            if (step == null) break;
            if (steps.size() >= MAX_STEPS || (total += step.text.length()) > MAX_TOTAL) {
                return new Result(source, steps, "已到达解码上限，以下是最后一层可读结果。", true);
            }
            steps.add(step);
            value = step.text;
        }
        String message = "";
        if (steps.isEmpty()) {
            message = first == Mode.AUTO
                    ? "没有识别出可解码的文本。可手动指定格式，或检查选区是否完整。"
                    : "按所选格式未得到可读文本，请检查原文或换一种格式。";
        }
        return new Result(source, steps, message);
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
