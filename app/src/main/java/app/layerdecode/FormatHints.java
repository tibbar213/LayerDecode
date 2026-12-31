package app.layerdecode;

import app.layerdecode.core.Decoder;
import app.layerdecode.core.Decoder.Mode;
import java.util.Locale;
import java.util.regex.Pattern;

/** The network layer takes this object, never the selected text or a free-form prompt. */
final class FormatHints {
    enum Source {
        UNKNOWN("不确定", "Not sure"), WEB_FORM("网页表单", "Web form"),
        URL("网址", "URL"), EMAIL("邮件", "Email"), BYTES("字节序列", "Byte sequence");

        private final String zh, en;
        Source(String zh, String en) { this.zh = zh; this.en = en; }
        String label() { return Decoder.text(zh, en); }
    }

    private static final String ALLOWED = "BASE64 HEX URL FORM UNICODE HTML BASE32 BINARY DECIMAL "
            + "OCTAL BASE58 ASCII85 QUOTED_PRINTABLE MIME DATA_URI MORSE";
    static final String INSTRUCTIONS = "Identify a text encoding from structural features only. "
            + "Choose the first decoding format for the specified source. FORM means plus as space, "
            + "URL preserves plus. For plain text, encryption, unsupported or ambiguous data choose NONE. "
            + "Return exactly one uppercase identifier without explanation or Markdown: " + ALLOWED + " NONE.";
    private static final Pattern PERCENT = Pattern.compile("%[0-9a-fA-F]{2}");
    private static final Pattern QUOTED = Pattern.compile("=[0-9a-fA-F]{2}");

    final String features;

    private FormatHints(String features) { this.features = features; }

    static FormatHints from(String input, Source source) {
        String s = input.trim();
        if (s.isEmpty() || input.length() > Decoder.MAX_INPUT) throw new IllegalArgumentException();
        int length = 0, groups = 0, width = 0, maxWidth = 0, padding = 0;
        boolean upper = false, lower = false, digits = false, other = false;
        boolean hex = true, binary = true, octal = true, morse = true;
        boolean b64 = true, b32 = true, b58 = true;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (Character.isWhitespace(c) || Character.isSpaceChar(c)) {
                width = 0;
                continue;
            }
            length++;
            if (width++ == 0) groups++;
            maxWidth = Math.max(maxWidth, width);
            boolean az = c >= 'a' && c <= 'z', AZ = c >= 'A' && c <= 'Z';
            boolean digit = c >= '0' && c <= '9';
            upper |= AZ;
            lower |= az;
            digits |= digit;
            other |= !AZ && !az && !digit;
            hex &= digit || az && c <= 'f' || AZ && c <= 'F';
            binary &= c == '0' || c == '1';
            octal &= digit && c <= '7';
            morse &= c == '.' || c == '-' || c == '/';
            b64 &= az || AZ || digit || "+/-_=".indexOf(c) >= 0;
            b32 &= az || AZ || c >= '2' && c <= '7' || c == '=';
            b58 &= (az || AZ || digit) && "0OIl".indexOf(c) == -1;
            padding = c == '=' ? padding + 1 : 0;
        }
        StringBuilder f = new StringBuilder("source=").append(source.name())
                .append(" nonspace_units=").append(length).append(" groups=").append(groups)
                .append(" longest_group=").append(maxWidth).append(" trailing_equals=").append(padding)
                .append(" flags=");
        if (upper) f.append(" uppercase");
        if (lower) f.append(" lowercase");
        if (digits) f.append(" digits");
        if (other) f.append(" symbols");
        if (hex) f.append(" hex_alphabet");
        if (binary) f.append(" binary_alphabet");
        if (octal) f.append(" octal_alphabet");
        if (b64) f.append(" base64_alphabet");
        if (b32) f.append(" base32_alphabet");
        if (b58) f.append(" base58_alphabet");
        if (morse) f.append(" dots_dashes_slashes");
        if (s.contains("+")) f.append(" plus");
        if (s.contains("/") || s.contains("-") || s.contains("_")) f.append(" slash_dash_underscore");
        if (s.contains(",") || s.contains(";") || s.contains(":")) f.append(" delimiters");
        if (s.contains("0x") || s.contains("0X")) f.append(" hex_prefix");
        if (PERCENT.matcher(s).find()) f.append(" percent_byte");
        if (QUOTED.matcher(s).find()) f.append(" equals_byte");
        if (s.contains("\\") || s.contains("U+") || s.contains("%u")) f.append(" escapes");
        if (s.contains("&") && s.contains(";")) f.append(" entity_markers");
        if (s.contains("=?") && s.contains("?=")) f.append(" mime_markers");
        if (s.startsWith("<~") && s.endsWith("~>")) f.append(" ascii85_markers");
        if (s.regionMatches(true, 0, "data:", 0, 5) && s.contains(",")) f.append(" data_uri_header");
        return new FormatHints(f.toString());
    }

    static FormatHints test() { return from("Hello+World", Source.WEB_FORM); }

    // An exact allowlist keeps model output out of URLs, actions, UI text and cipher settings.
    static Mode parse(String answer) {
        if (answer == null || answer.length() > 64) throw new IllegalArgumentException();
        String name = answer.trim().toUpperCase(Locale.ROOT);
        if ("NONE".equals(name)) return null;
        for (String allowed : ALLOWED.split(" ")) {
            if (allowed.equals(name)) return Mode.valueOf(allowed);
        }
        throw new IllegalArgumentException();
    }
}
