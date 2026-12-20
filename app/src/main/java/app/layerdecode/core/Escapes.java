package app.layerdecode.core;

import java.io.ByteArrayOutputStream;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Decode just one layer of escaped content. Never execute markup, open URLs or fetch data. */
final class Escapes {
    static final Pattern ENTITY = Pattern.compile(
            "&(#(?:[xX][a-fA-F0-9]{1,8}|[0-9]{1,10})|[a-zA-Z][a-zA-Z0-9]{1,31});");
    private static final Pattern CODE_POINT = Pattern.compile("(?i)U\\+([0-9a-f]{4,6})(?![0-9a-f])");
    static final Pattern MAIL_WORD = Pattern.compile(
            "=\\?([A-Za-z0-9_\\-]{1,30})\\?([bBqQ])\\?([^?\\r\\n]{1,8192})\\?=");
    private static final Pattern NUMERIC_FIELD = Pattern.compile(
            "(?:^|[?&;\\s])[A-Za-z_][A-Za-z_0-9.\\-]*=\\d+(?=$|[&#;\\s])");
    private static final Pattern QUERY_FIELD = Pattern.compile("&[A-Za-z_][A-Za-z_0-9.\\-]*=");

    private Escapes() {}

    static Decoder.Step entities(String s) {
        if (s.indexOf('&') < 0 || s.indexOf(';') < 0) return null;
        Matcher m = ENTITY.matcher(s);
        StringBuilder out = new StringBuilder(s.length());
        int from = 0;
        while (m.find()) {
            String name = m.group(1);
            String replacement;
            if (name.charAt(0) == '#') {
                boolean hex = name.charAt(1) == 'x' || name.charAt(1) == 'X';
                int cp;
                try {
                    cp = Integer.parseInt(name.substring(hex ? 2 : 1), hex ? 16 : 10);
                } catch (NumberFormatException invalid) {
                    continue;
                }
                if (!scalar(cp)) continue;
                replacement = new String(Character.toChars(cp));
            } else {
                replacement = Entities.get(name);
            }
            if (replacement == null) continue;
            out.append(s, from, m.start()).append(replacement);
            from = m.end();
        }
        return from == 0 ? null : new Decoder.Step("HTML", out.append(s, from, s.length()).toString());
    }

    static Decoder.Step percent(String s, boolean form) {
        if (s.indexOf('%') < 0 && !(form && s.indexOf('+') >= 0)) return null;
        return runs(form ? Decoder.text("表单 URL", "Form URL")
                : Decoder.text("URL", "URL"), form ? s.replace('+', ' ') : s, "%", form);
    }

    static Decoder.Step quotedPrintable(String s, boolean auto) {
        if (s.indexOf('=') < 0) return null;
        String joined = s.replace("=\r\n", "").replace("=\n", "");
        if (auto && joined.equals(s)) {
            int count = 0;
            for (int i = 0; i < s.length() - 2; i++) {
                if (s.charAt(i) == '=' && Packed.pair(s, i + 1) >= 0) count++;
            }
            if (count == 0 || count == 1 && !s.startsWith("=") && !s.contains("=20")) return null;
            // A numeric assignment or a query string can contain a series of apparent =XX bytes.
            if (s.contains("://") || s.indexOf('&') >= 0 && (s.indexOf('?') >= 0 || QUERY_FIELD.matcher(s).find())
                    || NUMERIC_FIELD.matcher(s).find()) return null;
        }
        return runs("Quoted-Printable", joined, "=", !joined.equals(s));
    }

    private static Decoder.Step runs(String name, String s, String prefix, boolean changed) {
        StringBuilder out = new StringBuilder(s.length());
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        boolean gb = false, partial = false;
        for (int i = 0; i < s.length();) {
            int start = i;
            bytes.reset();
            while (s.startsWith(prefix, i)) {
                int next = Packed.pair(s, i + prefix.length());
                if (next < 0) break;
                bytes.write(next);
                i += prefix.length() + 2;
            }
            if (start == i) {
                if (s.startsWith(prefix, i)) partial = true;
                out.append(s.charAt(i++));
                continue;
            }
            byte[] data = bytes.toByteArray();
            if (start == 0 && i == s.length() && data.length >= 4) {
                Decoder.Step all = TextBytes.fromBytes(name, data, true);
                if (all != null) return all;
            }
            String value = TextBytes.strict(data, 0, "UTF-8");
            if (value == null) {
                value = TextBytes.chinese(data);
                if (value != null) gb = true;
            }
            if (value == null) {
                out.append(s, start, i);
                partial = true;
            } else {
                out.append(value);
                changed = true;
            }
        }
        String note = partial ? Decoder.text("保留了无效转义", "invalid escape preserved")
                : gb ? "GB18030" : "";
        return changed ? new Decoder.Step(name, out.toString(), note) : null;
    }

    private static boolean scalar(int cp) {
        return Character.isValidCodePoint(cp) && (cp < 0xd800 || cp > 0xdfff);
    }

    static Decoder.Step unescape(String raw, boolean auto) {
        if (raw.contains("U+") || raw.contains("u+")) {
            Matcher matcher = CODE_POINT.matcher(raw);
            StringBuilder text = new StringBuilder();
            int end = 0;
            while (matcher.find()) {
                int cp = Integer.parseInt(matcher.group(1), 16);
                if (!scalar(cp)) continue;
                text.append(raw, end, matcher.start()).appendCodePoint(cp);
                end = matcher.end();
            }
            if (end > 0) return new Decoder.Step("Unicode", text.append(raw, end, raw.length()).toString());
        }
        if (raw.indexOf('\\') < 0 && !raw.contains("%u")) return null;
        boolean quoted = raw.length() >= 2 && raw.startsWith("\"") && raw.endsWith("\"");
        String s = quoted ? raw.substring(1, raw.length() - 1) : raw;
        StringBuilder out = new StringBuilder(s.length());
        boolean strong = false, changed = false, hexBytes = false;
        for (int i = 0; i < s.length();) {
            char c = s.charAt(i);
            if (i + 1 >= s.length() || c != '\\' && !s.startsWith("%u", i)) {
                out.append(c);
                i++;
                continue;
            }
            char kind = s.charAt(i + 1);
            if (kind == 'u' || kind == 'U') {
                int start = i + 2;
                int end = start + (kind == 'u' ? 4 : 8);
                boolean braces = s.startsWith("{", start);
                if (braces) {
                    start++;
                    end = start;
                    while (end < s.length() && end - start < 6 && Packed.digit(s.charAt(end)) >= 0) end++;
                    if (end == start || !s.startsWith("}", end)) end = -1;
                }
                int cp = hexPoint(s, start, end);
                if (scalar(cp) || !braces && kind == 'u' && cp >= 0xd800 && cp <= 0xdfff) {
                    out.appendCodePoint(cp);
                    strong = changed = true;
                    i = end + (braces ? 1 : 0);
                    continue;
                }
            } else if (kind == 'x' && Packed.pair(s, i + 2) >= 0) {
                int start = i;
                ByteArrayOutputStream bytes = new ByteArrayOutputStream();
                while (s.startsWith("\\x", i) && Packed.pair(s, i + 2) >= 0) {
                    bytes.write(Packed.pair(s, i + 2));
                    i += 4;
                }
                byte[] data = bytes.toByteArray();
                String text = TextBytes.strict(data, 0, "UTF-8");
                if (text == null) text = TextBytes.chinese(data);
                if (text == null) out.append(s, start, i);
                else {
                    out.append(text);
                    strong = changed = hexBytes = true;
                }
                continue;
            } else if (c == '\\') {
                int pos = "nrt\"\\/'".indexOf(kind);
                if (pos >= 0) {
                    if (kind == '\\' && (s.startsWith("u", i + 2) || s.startsWith("x", i + 2)))
                        strong = true;
                    out.append("\n\r\t\"\\/'".charAt(pos));
                    changed = true;
                    i += 2;
                    continue;
                }
            }
            out.append(c);
            i++;
        }
        if (!changed || auto && !strong && !quoted) return null;
        return new Decoder.Step(hexBytes ? Decoder.text("Hex 转义", "Hex escapes")
                : "Unicode", out.toString());
    }

    private static int hexPoint(String s, int start, int end) {
        if (end > s.length() || start >= end) return -1;
        int v = 0;
        for (int j = start; j < end; j++) {
            int d = Packed.digit(s.charAt(j));
            if (d < 0) return -1;
            v = v * 16 + d;
            if (v > Character.MAX_CODE_POINT) return -1;
        }
        return v;
    }

    static Decoder.Step dataUri(String s) {
        if (!s.regionMatches(true, 0, "data:", 0, 5)) return null;
        int comma = s.indexOf(',');
        if (comma < 5 || comma > 256 || comma == s.length() - 1) return null;
        String header = s.substring(5, comma).toLowerCase(Locale.ROOT);
        String data = s.substring(comma + 1);
        String charset = null;
        for (String field : header.split(";")) {
            String part = field.trim();
            if (part.startsWith("charset=")) {
                charset = part.substring(8).trim().replace("\"", "").toUpperCase(Locale.ROOT);
                if (!knownCharset(charset)) return null;
            }
        }
        if (header.endsWith(";base64")) {
            Decoder.Step escaped = percent(data, false);
            if (escaped != null) data = escaped.text;
            byte[] bytes = Packed.base64(data, false);
            if (bytes == null) return null;
            if (charset == null) return TextBytes.fromBytes("Data URI · Base64", bytes, true);
            return declaredText("Data URI · Base64", bytes, charset);
        }
        if (charset != null) {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            for (int i = 0; i < data.length(); i++) {
                char c = data.charAt(i);
                if (c == '%') {
                    int b = Packed.pair(data, i + 1);
                    if (b < 0) return null;
                    bytes.write(b);
                    i += 2;
                } else if (c < 128) bytes.write(c);
                else return null;
            }
            return declaredText("Data URI", bytes.toByteArray(), charset);
        }
        Decoder.Step decoded = percent(data, false);
        return new Decoder.Step("Data URI", decoded == null ? data : decoded.text,
                decoded == null ? "" : decoded.note);
    }

    private static Decoder.Step declaredText(String name, byte[] bytes, String charset) {
        String text = TextBytes.strict(bytes, 0, charset);
        if (text == null) return null;
        if (text.startsWith("\ufeff")) text = text.substring(1);
        return new Decoder.Step(name, text, charset.equals("UTF-8") ? "" : charset);
    }

    private static boolean knownCharset(String charset) {
        switch (charset) {
            case "UTF-8": case "UTF8": case "GBK": case "GB2312": case "GB18030":
            case "ISO-8859-1": case "US-ASCII": case "BIG5": case "UTF-16":
            case "UTF-16LE": case "UTF-16BE": case "SHIFT_JIS": case "WINDOWS-1252":
                return true;
            default: return false;
        }
    }

    static Decoder.Step mime(String s) {
        if (!s.contains("=?") || !s.contains("?=")) return null;
        Matcher m = MAIL_WORD.matcher(s);
        StringBuilder result = new StringBuilder(s.length());
        int from = 0;
        while (m.find()) {
            String charset = m.group(1).toUpperCase(Locale.ROOT);
            if (!knownCharset(charset)) continue;
            String data = m.group(3);
            byte[] bytes = m.group(2).equalsIgnoreCase("B") ? Packed.base64(data, false) : mailQ(data);
            if (bytes == null) continue;
            String text = TextBytes.strict(bytes, 0, charset);
            if (text == null) continue;
            String gap = s.substring(from, m.start());
            if (from == 0 || !gap.trim().isEmpty()) result.append(gap);
            result.append(text);
            from = m.end();
        }
        return from == 0 ? null : new Decoder.Step(Decoder.text("邮件标题", "MIME header"),
                result.append(s, from, s.length()).toString());
    }

    private static byte[] mailQ(String s) {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            if (ch == '=') {
                int next = Packed.pair(s, i + 1);
                if (next < 0) return null;
                bytes.write(next);
                i += 2;
            } else if (ch < 128) bytes.write(ch == '_' ? ' ' : ch);
            else return null;
        }
        return bytes.toByteArray();
    }
}
