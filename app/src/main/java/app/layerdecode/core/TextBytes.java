package app.layerdecode.core;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.zip.GZIPInputStream;
import java.util.zip.InflaterInputStream;

/** Only emit complete, displayable text. Binary data is never converted with replacement chars. */
final class TextBytes {
    private TextBytes() {}

    static Decoder.Step fromBytes(String name, byte[] bytes, boolean legacy) {
        if (bytes == null || bytes.length == 0) return null;
        StringBuilder description = new StringBuilder();
        int uncompressed = 0;
        while (bytes.length >= 6) {
            boolean gzip = bytes[0] == 0x1f && bytes[1] == (byte) 0x8b && bytes[2] == 8;
            int first = bytes[0] & 255;
            boolean zlib = (first & 15) == 8 && first <= 120
                    && (first * 256 + (bytes[1] & 255)) % 31 == 0 && (bytes[1] & 32) == 0;
            if (!gzip && !zlib) break;
            if (uncompressed >= 3) throw new Decoder.DecodeLimit(Decoder.text(
                    "压缩层数过多，已停止展开。", "Too many compressed layers. Expansion stopped."));
            byte[] expanded = inflate(bytes, gzip);
            if (expanded == null) break;  // Header-like bytes can also occur in ordinary text.
            uncompressed++;
            if (description.length() != 0) description.append(" → ");
            description.append(gzip ? "Gzip" : "Zlib");
            bytes = expanded;
        }
        String charset = null;
        int offset = 0;
        if (prefix(bytes, 0, 0, 254, 255)) { charset = "UTF-32BE"; offset = 4; }
        else if (prefix(bytes, 255, 254, 0, 0)) { charset = "UTF-32LE"; offset = 4; }
        else if (prefix(bytes, 254, 255)) { charset = "UTF-16BE"; offset = 2; }
        else if (prefix(bytes, 255, 254)) { charset = "UTF-16LE"; offset = 2; }
        else if (prefix(bytes, 239, 187, 191)) offset = 3;
        else if ((bytes.length & 1) == 0 && bytes.length >= 4) {
            int evenZeros = 0, oddZeros = 0;
            for (int i = 0; i < bytes.length; i += 2) {
                if (bytes[i] == 0) evenZeros++;
                if (bytes[i + 1] == 0) oddZeros++;
            }
            if (evenZeros * 3 >= bytes.length && oddZeros == 0) charset = "UTF-16BE";
            else if (oddZeros * 3 >= bytes.length && evenZeros == 0) charset = "UTF-16LE";
        }
        String text = strict(bytes, offset, charset == null ? "UTF-8" : charset);
        if (text == null && charset == null && legacy) {
            text = chinese(bytes);
            if (text != null) charset = "GB18030";
        }
        if (!readable(text)) return null;
        if (charset != null) {
            if (description.length() != 0) description.append(" · ");
            description.append(charset);
        }
        return new Decoder.Step(name, text, description.toString());
    }

    private static boolean prefix(byte[] data, int... values) {
        if (data.length < values.length) return false;
        for (int i = 0; i < values.length; i++) if ((data[i] & 255) != values[i]) return false;
        return true;
    }

    static String strict(byte[] data, int offset, String charset) {
        try {
            Charset cs = charset.equals("UTF-8") ? StandardCharsets.UTF_8 : Charset.forName(charset);
            return cs.newDecoder().decode(ByteBuffer.wrap(data, offset, data.length - offset)).toString();
        } catch (CharacterCodingException | IllegalArgumentException failure) {
            return null;
        }
    }

    static String chinese(byte[] data) {
        if (data.length < 4) return null;
        String text = strict(data, 0, "GB18030");
        if (text == null) return null;
        int han = 0;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c >= 0x4e00 && c <= 0x9fff) han++;
        }
        return han >= 2 && han * 2 >= text.length() ? text : null;
    }

    static boolean readable(String text) {
        if (text == null || text.length() == 0 || text.length() > Decoder.MAX_BYTES) return false;
        for (int i = 0; i < text.length();) {
            int cp = text.codePointAt(i);
            if ((Character.isISOControl(cp) && cp != '\r' && cp != '\n' && cp != '\t')
                    || (cp >= 0xd800 && cp <= 0xdfff) || cp == 0xfffd
                    || (cp & 0xffff) >= 0xfffe) return false;
            i += Character.charCount(cp);
        }
        return true;
    }

    private static byte[] inflate(byte[] bytes, boolean gzip) {
        ByteArrayInputStream source = new ByteArrayInputStream(bytes);
        try (InputStream in = gzip ? new GZIPInputStream(source) : new InflaterInputStream(source)) {
            ByteArrayOutputStream buffer = new ByteArrayOutputStream();
            byte[] chunk = new byte[4096];
            for (int read; (read = in.read(chunk)) != -1;) {
                if (read > Decoder.MAX_BYTES - buffer.size()) {
                    throw new Decoder.DecodeLimit(Decoder.text(
                            "解压后的数据超过 128 KiB，已停止展开。",
                            "Decompressed data exceeds 128 KiB. Expansion stopped."));
                }
                buffer.write(chunk, 0, read);
            }
            return buffer.toByteArray();
        } catch (IOException e) {
            return null;
        }
    }
}
