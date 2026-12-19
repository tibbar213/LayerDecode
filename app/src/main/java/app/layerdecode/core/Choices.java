package app.layerdecode.core;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import app.layerdecode.core.Decoder.Mode;
import app.layerdecode.core.Decoder.Result;
import app.layerdecode.core.Decoder.Step;

/** Rank a small number of distinct, fully traceable readings of a single fragment. */
final class Choices {
    private Choices() {}

    static List<Result> rank(Result full, boolean automatic) {
        if (full.steps.isEmpty() || !full.message.isEmpty()) return Collections.singletonList(full);
        List<Result> options = new ArrayList<>(3);
        // A second interpretation of a short label or a numeric ID needs user confirmation.
        // The exact selection still decodes directly, e.g. SGk -> Hi or 4869 -> Hi.
        int stop = full.steps.size();
        for (int i = 1; i < full.steps.size(); i++) {
            String value = full.steps.get(i - 1).text.trim();
            Mode mode = full.steps.get(i).mode;
            if (mode == Mode.BASE64 && value.length() < 4
                    || mode == Mode.HEX && value.length() <= 12 && numeric(value)) {
                stop = i;
                add(options, new Result(full.input, new ArrayList<>(full.steps.subList(0, i)), ""));
                break;
            }
        }
        add(options, full);
        // Try only plausible alternative interpretations. Never branch recursively.
        for (int i = stop - 1; i >= 0 && options.size() < 3; i--) {
            if (i == 0 && !automatic || Thread.currentThread().isInterrupted()) break;
            Step chosen = full.steps.get(i);
            String value = i == 0 ? full.input : full.steps.get(i - 1).text;
            Mode alternate = alternate(chosen.mode, value);
            if (alternate == null) continue;
            try {
                Step other = alternate == Mode.FORM ? Escapes.percent(value, true)
                        : Packed.read(alternate, value.trim(), alternate == Mode.BASE32 || alternate == Mode.BASE64);
                if (other == null || other.text.equals(chosen.text) || !TextBytes.readable(other.text)) continue;
                List<Step> path = new ArrayList<>(full.steps.subList(0, i));
                path.add(other.via(alternate));
                add(options, new Result(full.input, path, ""));
            } catch (Decoder.DecodeLimit ignored) {
                // A speculative interpretation may fail independently of the chosen path.
            }
        }
        return Collections.unmodifiableList(options);
    }

    private static void add(List<Result> options, Result result) {
        for (Result existing : options) if (existing.output().equals(result.output())) return;
        options.add(result);
    }

    private static Mode alternate(Mode chosen, String text) {
        if (chosen == Mode.URL && text.indexOf('+') >= 0) return Mode.FORM;
        if (chosen == Mode.BASE32) return Mode.BASE64;
        if (chosen == Mode.BASE64 && text.length() >= 8 && text.length() % 8 == 0) return Mode.BASE32;
        if (chosen != Mode.HEX && chosen != Mode.DECIMAL) return null;
        boolean groups = false;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == ',' || c == ';' || Character.isWhitespace(c)) groups = true;
            else if (c < '0' || c > '9') return null;
        }
        if (!groups) return null;
        return chosen == Mode.HEX ? Mode.DECIMAL : Mode.HEX;
    }

    private static boolean numeric(String value) {
        for (int i = 0; i < value.length(); i++) {
            if (value.charAt(i) < '0' || value.charAt(i) > '9') return false;
        }
        return !value.isEmpty();
    }
}
