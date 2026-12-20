package app.layerdecode.core;

import java.io.ByteArrayOutputStream;
import java.util.Arrays;
import java.util.Locale;

/** Strict decoders, including padding and unused-bit checks. Works on Android 6. */
final class Packed {
    private static final String B64 = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/";
    private static final String B32 = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567";
    private static final String B58 = "123456789ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz";

    private Packed() {}

    static Decoder.Step read(Decoder.Mode mode, String input, boolean auto) {
        switch (mode) {
            case BASE64: {
                boolean url = input.indexOf('-') >= 0 || input.indexOf('_') >= 0;
                Decoder.Step result = TextBytes.fromBytes(url ? "Base64URL" : "Base64",
                        base64(input, auto), !auto || input.endsWith("="));
                if (auto && input.length() < 4 && result != null) {
                    // Canonical two- and three-character unpadded values such as TQ and SGk.
                    for (int i = 0; i < result.text.length(); i++) {
                        if (!Character.isLetterOrDigit(result.text.charAt(i))) return null;
                    }
                }
                return result;
            }
            case BASE32: {
                if (auto && input.length() < 4) return null;
                String s = compact(input);
                if (s == null) return null;
                // Unpadded alphabetic words also fit Base32. Demand stronger evidence for them.
                boolean word = auto && !s.endsWith("=") && !hasNumber(s);
                if (word
                        && (s.length() < 8 || !s.equals(s.toUpperCase(Locale.ROOT)))) return null;
                Decoder.Step result = TextBytes.fromBytes("Base32",
                        unpack(s.toUpperCase(Locale.ROOT), B32, 5), !auto);
                if (word && result != null && letterCount(result.text) * 2 < result.text.length()) return null;
                return result;
            }
            case BASE58:
                return TextBytes.fromBytes("Base58", base58(input, auto), !auto);
            case ASCII85:
                return TextBytes.fromBytes("Ascii85", ascii85(input, auto), !auto);
            case BINARY:
                return TextBytes.fromBytes(Decoder.text("二进制", "Binary"), bitString(input), true);
            case OCTAL:
                return TextBytes.fromBytes(Decoder.text("八进制", "Octal"), numbers(input, 8, auto), true);
            case DECIMAL: {
                Decoder.Step decimal = TextBytes.fromBytes(Decoder.text("十进制", "Decimal"),
                        numbers(input, 10, auto), true);
                if (auto && decimal != null) {
                    // Two-digit byte groups can mean either base. Prefer words over punctuation.
                    Decoder.Step hex = TextBytes.fromBytes("Hex", hex(input, true), false);
                    if (hex != null && letterCount(hex.text) > letterCount(decimal.text)) {
                        return hex.via(Decoder.Mode.HEX);
                    }
                }
                return decimal;
            }
            case HEX:
                Decoder.Step result = TextBytes.fromBytes("Hex", hex(input, auto),
                        !auto || hasNumber(input) || input.length() >= 12);
                if (auto && result != null && input.length() == 4
                        && result.text.length() == 2 && result.text.trim().length() < 2) return null;
                return result;
            default: return null;
        }
    }

    static byte[] base64(String input, boolean auto) {
        String s = compact(input);
        if (s == null || s.length() < 2 || auto && s.length() < 4 && s.length() != input.length()) return null;
        if (s.indexOf('-') >= 0 || s.indexOf('_') >= 0) {
            if (s.indexOf('+') >= 0 || s.indexOf('/') >= 0) return null;
            s = s.replace('-', '+').replace('_', '/');
        }
        return unpack(s, B64, 6);
    }

    private static byte[] unpack(String s, String alphabet, int bits) {
        int len = s.length();
        while (len > 0 && s.charAt(len - 1) == '=') len--;
        int quantum = bits == 6 ? 4 : 8;
        int tail = len * bits % 8;
        if (len == 0 || tail >= bits) return null;
        if (len < s.length() && (s.length() % quantum != 0
                || s.length() - len >= quantum || len % quantum == 0)) return null;
        byte[] out = new byte[len * bits / 8];
        int buffer = 0, pending = 0, cursor = 0;
        for (int i = 0; i < len; i++) {
            int digit = alphabet.indexOf(s.charAt(i));
            if (digit < 0) return null;
            buffer = (buffer << bits) | digit;
            pending += bits;
            if (pending >= 8) {
                pending -= 8;
                out[cursor++] = (byte) (buffer >>> pending);
            }
        }
        return (buffer & ((1 << pending) - 1)) == 0 ? out : null;
    }

    private static String compact(String s) {
        StringBuilder b = null;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (Character.isWhitespace(c) || Character.isSpaceChar(c) || c == '\u200b' || c == '\ufeff') {
                if (b == null) b = new StringBuilder(s.length()).append(s, 0, i);
            } else if (c > 127) return null;
            else if (b != null) b.append(c);
        }
        return b == null ? s : b.toString();
    }

    private static boolean hasNumber(String s) {
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c >= '0' && c <= '9') return true;
        }
        return false;
    }

    private static int letterCount(String s) {
        int count = 0;
        for (int i = 0; i < s.length(); i++) if (Character.isLetter(s.charAt(i))) count++;
        return count;
    }

    static int digit(char c) {
        if (c >= '0' && c <= '9') return c - '0';
        if (c >= 'a' && c <= 'f') return c - 'a' + 10;
        if (c >= 'A' && c <= 'F') return c - 'A' + 10;
        return -1;
    }

    static int pair(String s, int i) {
        if (i + 1 >= s.length()) return -1;
        int high = digit(s.charAt(i)), low = digit(s.charAt(i + 1));
        return high < 0 || low < 0 ? -1 : high * 16 + low;
    }

    private static boolean separator(char c) {
        return c == ',' || c == ':' || c == '-' || c == ';' || Character.isWhitespace(c);
    }

    private static byte[] hex(String s, boolean auto) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        boolean prefixed = false;
        for (int i = 0; i < s.length();) {
            if (out.size() != 0 && separator(s.charAt(i))) {
                while (i < s.length() && separator(s.charAt(i))) i++;
                if (i >= s.length()) return null;
            }
            if (s.regionMatches(true, i, "0x", 0, 2)) {
                prefixed = true;
                i += 2;
            }
            int value = pair(s, i);
            if (value < 0) return null;
            out.write(value);
            i += 2;
        }
        if (auto && !prefixed && out.size() < 2) return null;
        return out.toByteArray();
    }

    private static byte[] bitString(String s) {
        if (s.length() < 8) return null;
        int count = 0, value = 0;
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '0' && count == 0 && s.regionMatches(true, i, "0b", 0, 2)) {
                i++;
            } else if (c == '0' || c == '1') {
                value = value * 2 + c - '0';
                if (++count == 8) {
                    out.write(value);
                    count = 0;
                    value = 0;
                }
            } else if (!separator(c) || count != 0) return null;
        }
        return count == 0 ? out.toByteArray() : null;
    }

    private static byte[] numbers(String s, int radix, boolean auto) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        boolean explicit = false;
        for (int i = 0; i < s.length();) {
            if (radix == 8 && s.charAt(i) == '\\') {
                i++;
                explicit = true;
            }
            int start = i, value = 0;
            while (i < s.length() && s.charAt(i) >= '0' && s.charAt(i) <= '9') {
                int d = s.charAt(i++) - '0';
                value = value * radix + d;
                if (d >= radix || value > 255 || i - start > 3) return null;
            }
            if (i == start) return null;
            out.write(value);
            if (i == s.length()) break;
            if (radix == 8 && s.charAt(i) == '\\') continue;
            if (!separator(s.charAt(i)) || s.charAt(i) == '-' || s.charAt(i) == ':') return null;
            while (i < s.length() && (Character.isWhitespace(s.charAt(i))
                    || s.charAt(i) == ',' || s.charAt(i) == ';')) i++;
            if (i == s.length()) return null;
        }
        if (auto && (radix == 8 && !explicit || !explicit && out.size() < 2)) return null;
        return out.toByteArray();
    }

    // Base58 conversion is quadratic. Keep it for short tokens, never for large pastes.
    private static byte[] base58(String s, boolean auto) {
        if (s.length() > 1024 || s.length() < (auto ? 7 : 1)) return null;
        byte[] digits = new byte[s.length()];
        boolean upper = false, lower = false, number = false;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            int d = B58.indexOf(c);
            if (d < 0) return null;
            if (c <= '9') number = true;
            else if (c <= 'Z') upper = true;
            else lower = true;
            digits[i] = (byte) d;
        }
        if (auto && !(upper && lower && number)) return null;
        int start = 0, pos = s.length();
        while (start < digits.length && digits[start] == 0) start++;
        int zeros = start;
        byte[] result = new byte[s.length()];
        while (start < digits.length) {
            int carry = 0;
            for (int i = start; i < digits.length; i++) {
                int n = carry * 58 + digits[i];
                digits[i] = (byte) (n / 256);
                carry = n % 256;
            }
            result[--pos] = (byte) carry;
            while (start < digits.length && digits[start] == 0) start++;
        }
        return Arrays.copyOfRange(result, pos - zeros, result.length);
    }

    private static byte[] ascii85(String input, boolean auto) {
        String s = compact(input);
        if (s == null) return null;
        if (s.startsWith("<~") && s.endsWith("~>") && s.length() >= 4) {
            s = s.substring(2, s.length() - 2);
        } else if (auto) return null;
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        for (int i = 0; i < s.length();) {
            if (s.charAt(i) == 'z') {
                for (int j = 0; j < 4; j++) out.write(0);
                i++;
                continue;
            }
            int len = Math.min(5, s.length() - i);
            if (len == 1) return null;
            long value = 0;
            for (int j = 0; j < 5; j++) {
                int d = j < len ? s.charAt(i++) - '!' : 84;
                if (d < 0 || d > 84) return null;
                value = value * 85 + d;
            }
            if (value > 0xffffffffL) return null;
            for (int j = 0; j < len - 1; j++) out.write((int) (value >>> (24 - j * 8)));
        }
        return out.toByteArray();
    }
}
