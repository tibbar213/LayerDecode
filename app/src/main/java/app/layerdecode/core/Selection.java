package app.layerdecode.core;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.regex.Matcher;

import app.layerdecode.core.Decoder.Mode;
import app.layerdecode.core.Decoder.Result;
import app.layerdecode.core.Decoder.Step;

/** A bounded interpretation of one selection. The source is kept intact for review. */
public final class Selection {
    public static final int MAX_ITEMS = 32;
    public final String original;
    public final boolean extracted;
    public final List<Item> items;
    public final String notice;

    public static final class Item {
        public final String input;
        public final List<Result> choices;

        private Item(Result result, boolean automatic) {
            input = result.input;
            choices = Choices.rank(result, automatic);
        }

        public Result choice(int index) {
            return choices.get(index >= 0 && index < choices.size() ? index : 0);
        }
    }

    private Selection(String original, List<Item> items, boolean extracted, String notice) {
        this.original = original;
        this.items = Collections.unmodifiableList(items);
        this.extracted = extracted;
        this.notice = notice;
    }

    public String copyText(int[] selected) {
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < items.size(); i++) {
            if (i > 0) out.append('\n');
            out.append(items.get(i).choice(i < selected.length ? selected[i] : 0).output());
        }
        return out.toString();
    }

    public static Selection analyze(String source, Mode first) {
        return analyze(source, first, 0);
    }

    public static Selection analyze(String source, Mode first, int shift) {
        boolean automatic = first == null || first == Mode.AUTO;
        Result full = Decoder.decode(source, first, shift);
        if (automatic && !full.input.isEmpty() && !Thread.currentThread().isInterrupted()
                && !full.stopped && !isStream(full)) {
            Scan scan = new Scan(full.input);
            scan.run();
            if (scan.preferFragments(full)) {
                return new Selection(full.input, scan.items, true, scan.notice);
            }
            if (!scan.notice.isEmpty() && scan.items.isEmpty()) {
                return new Selection(full.input, Collections.singletonList(new Item(full, true)),
                        false, scan.notice);
            }
        }
        return new Selection(full.input, Collections.singletonList(new Item(full, automatic)), false, "");
    }

    /** Keep encodings with an internal syntax and conventional line folding intact. */
    private static boolean isStream(Result full) {
        if (full.steps.isEmpty()) return false;
        Mode mode = full.steps.get(0).mode;
        String s = full.input.trim();
        int eol = s.indexOf('\n');
        if (mode == Mode.ASCII85 || mode == Mode.DATA_URI && eol < 0) return true;
        if ((mode == Mode.BINARY || mode == Mode.DECIMAL || mode == Mode.HEX
                || mode == Mode.OCTAL) && eol < 0) return true;
        if (mode == Mode.BASE64 || mode == Mode.BASE32) {
            if (eol < 0) return s.indexOf(' ') < 0 && s.indexOf('\t') < 0;
            int width = eol > 0 && s.charAt(eol - 1) == '\r' ? eol - 1 : eol;
            if (full.steps.size() > 1 || width <= 4 || width == 60 || width == 64 || width == 72
                    || width == 76 || width == 80) return true;
        }
        return false;
    }

    /** Linear token scan. Never try every substring or recursively rescan decoded text. */
    private static final class Scan {
        private static final int MAX_PROBES = 256;
        private final String text;
        private final Matcher entity, mailWord;
        private final List<Item> items = new ArrayList<>();
        private int probes, historySize, maxCopySize;
        private String notice = "";
        private boolean context;
        private int lastEnd;

        Scan(String text) {
            this.text = text;
            entity = Escapes.ENTITY.matcher(text);
            mailWord = Escapes.MAIL_WORD.matcher(text);
        }

        void run() {
            int n = text.length();
            for (int i = 0; i < n && notice.isEmpty();) {
                if (Thread.currentThread().isInterrupted()) return;
                if (text.charAt(i) == '&') {
                    int end = entityEnd(i);
                    if (end > i) {
                        consider(i, end, false);
                        i = end;
                        continue;
                    }
                }
                if (text.startsWith("=?", i) && mailWord.region(i, n).lookingAt()) {
                    consider(i, mailWord.end(), false);
                    i = mailWord.end();
                    continue;
                }
                if (!token(text.charAt(i))) { i++; continue; }
                int start = i;
                i = wordEnd(i);
                // Do not scan protocol, host, or path components as arbitrary encoded words.
                if (text.startsWith("://", i)) {
                    i += 3;
                    while (i < n && (token(text.charAt(i)) || ".:~".indexOf(text.charAt(i)) >= 0)) i++;
                    continue;
                }
                int equals = start;
                while (equals < i && text.charAt(equals) != '=') equals++;
                if (equals > start && equals + 1 < i && text.charAt(equals + 1) != '='
                        && fieldName(start, equals)) start = equals + 1;

                boolean grouped = false;
                if (byteGroup(start, i)) {
                    int end = i;
                    while (end < n && byteSeparator(text.charAt(end))) {
                        int begin = end;
                        while (begin < n && byteSeparator(text.charAt(begin))) begin++;
                        int next = wordEnd(begin);
                        if (!byteGroup(begin, next)) break;
                        end = next;
                    }
                    if (end > i) { i = end; grouped = true; }
                }
                if (grouped || promising(start, i)) consider(start, i, grouped);
            }
            if (!items.isEmpty() && hasContext(lastEnd, n)) context = true;
        }

        private void consider(int start, int end, boolean grouped) {
            if (start == 0 && end == text.length()) return;
            if (++probes > MAX_PROBES) {
                notice = Decoder.text("选文中的片段太多，已停止查找。请分段选择。",
                        "There are too many fragments. Search stopped. Select fewer sections.");
                return;
            }
            Result result = Decoder.decode(text.substring(start, end));
            if (result.steps.isEmpty()) {
                if (result.stopped) notice = result.message;
                return;
            }
            if (!reliable(result, grouped)) return;
            if (items.size() == MAX_ITEMS) {
                notice = Decoder.text("只显示前 ", "Showing the first ") + MAX_ITEMS
                        + Decoder.text(" 个结果，请分段选择其余内容。",
                                " results. Select the remaining text in sections.");
                return;
            }
            if (hasContext(lastEnd, start)) context = true;
            lastEnd = end;
            Item item = new Item(result, true);
            int longest = 0;
            for (Result option : item.choices) {
                longest = Math.max(longest, option.output().length());
                for (Step step : option.steps) historySize += step.text.length();
            }
            maxCopySize += longest + (items.isEmpty() ? 0 : 1);
            if (maxCopySize > Decoder.MAX_BYTES || historySize > Decoder.MAX_TOTAL) {
                notice = Decoder.text("批量结果过长，已停止提取。请分段选择其余内容。",
                        "The batch result is too long. Extraction stopped. Select the remaining text in sections.");
                return;
            }
            items.add(item);
        }

        // Treat a run of entities as a unit, but leave normal prose like "你 &amp; 我" intact.
        private int entityEnd(int start) {
            int end = start, next = start, count = 0;
            while (entity.region(next, text.length()).lookingAt()) {
                count++;
                end = entity.end();
                next = end;
                while (next < text.length() && alphaNumeric(text.charAt(next))) next++;
            }
            return count > 1 || text.startsWith("&#", start) ? end : start;
        }

        private boolean hasContext(int from, int to) {
            for (int i = from; i < to; i++) {
                char c = text.charAt(i);
                if (!Character.isWhitespace(c) && !Character.isSpaceChar(c)) return true;
            }
            return false;
        }

        boolean preferFragments(Result full) {
            if (items.isEmpty()) return false;
            if (!notice.isEmpty() || full.steps.isEmpty()) return true;
            if (!context && items.size() == 1) return false;
            Mode mode = full.steps.get(0).mode;
            // "Hello%20world!" is already one URL-escaped string, including the final '!'.
            // Preserve punctuation if there is no surrounding prose or additional transform.
            if (mode == Mode.URL && items.size() == 1 && items.get(0).choice(0).steps.size() == 1
                    && text.startsWith(items.get(0).input) && onlyPunctuationAfter(lastEnd)) return false;
            if (mode == Mode.BASE64 || mode == Mode.BASE32 || mode == Mode.BINARY
                    || mode == Mode.HEX || mode == Mode.DECIMAL) {
                return items.size() >= 2 && !context;
            }
            if (mode == Mode.MIME && !context) {
                for (Item item : items) if (item.choice(0).steps.get(0).mode != Mode.MIME) return true;
                return false;
            }
            if (!context && text.indexOf('\n') < 0 && (mode == Mode.URL || mode == Mode.UNICODE)) {
                for (Item item : items) if (item.choice(0).steps.get(0).mode != mode) return true;
                return false;
            }
            return true;
        }

        private boolean onlyPunctuationAfter(int from) {
            for (int i = from; i < text.length(); i++) {
                if (".,!?:;。！？，；：".indexOf(text.charAt(i)) < 0) return false;
            }
            return true;
        }

        private static boolean reliable(Result r, boolean grouped) {
            Step first = r.steps.get(0);
            if (grouped) return first.mode == Mode.BINARY || first.mode == Mode.HEX
                    || first.mode == Mode.DECIMAL || first.mode == Mode.OCTAL;
            if (first.mode == Mode.QUOTED_PRINTABLE) return r.input.startsWith("=");
            if (first.mode == Mode.URL && r.steps.size() == 1) {
                return !first.text.trim().isEmpty()
                        && (first.note.isEmpty() || "GB18030".equals(first.note));
            }
            return first.mode != Mode.BASE58 || r.input.length() >= 10;
        }

        private boolean promising(int start, int end) {
            int length = end - start;
            if (length < 4) return length == 3 && (text.charAt(start) == '%' || isLabeled(start, end));
            boolean number = false, lower = false, upper = false, bits = true;
            for (int i = start; i < end; i++) {
                char c = text.charAt(i);
                if (c == '=' || c == '%' || c == '\\' || c == '+' || c == '/') return true;
                if (c != '0' && c != '1') bits = false;
                if (c >= '0' && c <= '9') number = true;
                if (c >= 'A' && c <= 'Z') upper = true;
                if (c >= 'a' && c <= 'z') lower = true;
            }
            // Numeric IDs and short ordinary words in surrounding prose are not payloads.
            if (!lower && !upper) return bits && length >= 8 && length % 8 == 0
                    || explicitHex(start) || separateLine(start, end);
            return number || upper && (length >= 7 || isLabeled(start, end));
        }

        private boolean isLabeled(int start, int end) {
            int i = start;
            while (i > 0 && text.charAt(i - 1) == ' ') i--;
            return i > 0 && ":：=「".indexOf(text.charAt(i - 1)) >= 0 || separateLine(start, end);
        }

        private boolean explicitHex(int start) {
            int i = start;
            while (i > 0 && " :：=".indexOf(text.charAt(i - 1)) >= 0) i--;
            return text.regionMatches(true, i - 3, "hex", 0, 3) || text.startsWith("十六进制", i - 4);
        }

        private boolean separateLine(int start, int end) {
            return (start == 0 || text.charAt(start - 1) == '\n')
                    && (end == text.length() || text.charAt(end) == '\r' || text.charAt(end) == '\n');
        }

        private boolean fieldName(int start, int end) {
            for (int i = start; i < end; i++) {
                char c = text.charAt(i);
                if (!alphaNumeric(c) && c != '_' && c != '-') return false;
            }
            return true;
        }

        private boolean byteGroup(int start, int end) {
            int len = end - start;
            if (len == 4 && text.regionMatches(true, start, "0x", 0, 2)) {
                return Packed.pair(text, start + 2) >= 0;
            }
            if (len == 2) return Packed.pair(text, start) >= 0;
            if (len == 0 || len > 3 && len != 8) return false;
            for (int i = start; i < end; i++) {
                char c = text.charAt(i);
                if (c < '0' || c > (len == 8 ? '1' : '9')) return false;
            }
            return true;
        }

        private int wordEnd(int i) {
            while (i < text.length() && token(text.charAt(i))) i++;
            return i;
        }

        private static boolean alphaNumeric(char c) {
            return c >= '0' && c <= '9' || c >= 'A' && c <= 'Z' || c >= 'a' && c <= 'z';
        }

        private static boolean token(char c) {
            return alphaNumeric(c) || "+/_-%=\\\u200b\ufeff".indexOf(c) >= 0;
        }

        private static boolean byteSeparator(char c) {
            return c == ' ' || c == '\t' || c == ',' || c == ';' || c == ':';
        }
    }
}
