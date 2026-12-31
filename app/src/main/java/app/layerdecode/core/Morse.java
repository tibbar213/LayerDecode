package app.layerdecode.core;

/** Spaced International Morse. Manual only, since punctuation is common in ordinary selections. */
final class Morse {
    private static final String SYMBOLS = "ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789.,?'/-:()=+@\"";
    private static final String[] CODES = {
            ".-", "-...", "-.-.", "-..", ".", "..-.", "--.", "....", "..", ".---", "-.-", ".-..",
            "--", "-.", "---", ".--.", "--.-", ".-.", "...", "-", "..-", "...-", ".--", "-..-", "-.--", "--..",
            "-----", ".----", "..---", "...--", "....-", ".....", "-....", "--...", "---..", "----.",
            ".-.-.-", "--..--", "..--..", ".----.", "-..-.", "-....-", "---...", "-.--.", "-.--.-",
            "-...-", ".-.-.", ".--.-.", ".-..-."
    };

    private Morse() {}

    static Decoder.Step read(String input) {
        StringBuilder text = new StringBuilder();
        boolean word = false;
        for (int i = 0; i < input.length();) {
            char c = input.charAt(i);
            if (c == '/' || Character.isWhitespace(c)) {
                if (c == '/' || c == '\n') word = true;
                i++;
                continue;
            }
            int start = i;
            while (i < input.length() && (input.charAt(i) == '.' || input.charAt(i) == '-')) i++;
            if (i == start || i - start > 6) return null;
            String token = input.substring(start, i);
            int index = 0;
            while (index < CODES.length && !CODES[index].equals(token)) index++;
            if (index == CODES.length) return null;
            if (word && text.length() > 0) text.append(' ');
            text.append(SYMBOLS.charAt(index));
            word = false;
        }
        return text.length() == 0 ? null : new Decoder.Step(Decoder.text("摩尔斯电码", "Morse"), text.toString());
    }
}
