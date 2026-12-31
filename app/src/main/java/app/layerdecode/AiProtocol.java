package app.layerdecode;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import org.json.JSONTokener;

import app.layerdecode.core.Decoder.Mode;
import java.nio.charset.StandardCharsets;

final class AiProtocol {
    private AiProtocol() {}

    static byte[] request(AiConfig config, FormatHints hints) throws JSONException {
        JSONObject body = new JSONObject().put("model", config.model)
                .put("stream", false).put("store", false);
        if (config.protocol == AiConfig.Protocol.CHAT) {
            JSONArray messages = new JSONArray()
                    .put(new JSONObject().put("role", "system").put("content", FormatHints.INSTRUCTIONS))
                    .put(new JSONObject().put("role", "user").put("content", hints.features));
            body.put("messages", messages).put("max_completion_tokens", 768);
        } else {
            body.put("instructions", FormatHints.INSTRUCTIONS).put("input", hints.features)
                    .put("max_output_tokens", 768);
        }
        return body.toString().getBytes(StandardCharsets.UTF_8);
    }

    static Mode response(AiConfig.Protocol protocol, String json) throws JSONException {
        // Bound recursion in Android's JSON parser independently of the transport byte limit.
        int depth = 0;
        boolean quoted = false;
        for (int i = 0; i < json.length(); i++) {
            char c = json.charAt(i);
            if (quoted && c == '\\') i++;
            else if (c == '"') quoted = !quoted;
            else if (!quoted && (c == '/' || c == '#' || c == '\'')) throw new IllegalArgumentException();
            else if (!quoted && (c == '{' || c == '[')) {
                if (++depth > 32) throw new IllegalArgumentException();
            } else if (!quoted && (c == '}' || c == ']') && --depth < 0) {
                throw new IllegalArgumentException();
            }
        }
        if (depth != 0 || quoted) throw new IllegalArgumentException();
        JSONTokener tokens = new JSONTokener(json);
        JSONObject body = new JSONObject(tokens);
        if (tokens.nextClean() != 0) throw new IllegalArgumentException();
        if (!body.isNull("error")) throw new IllegalArgumentException();
        if (protocol == AiConfig.Protocol.CHAT) {
            JSONObject choice = body.getJSONArray("choices").getJSONObject(0);
            if (!"stop".equals(choice.optString("finish_reason", "stop"))) throw new IllegalArgumentException();
            JSONObject message = choice.getJSONObject("message");
            if (!"assistant".equals(message.optString("role", "assistant"))
                    || !message.isNull("refusal") || !message.isNull("tool_calls")
                    && message.getJSONArray("tool_calls").length() != 0) throw new IllegalArgumentException();
            return FormatHints.parse(message.getString("content"));
        }
        if (!"completed".equals(body.optString("status", "completed"))) throw new IllegalArgumentException();
        if (!body.has("output")) return FormatHints.parse(body.getString("output_text"));
        JSONArray output = body.getJSONArray("output");
        StringBuilder result = new StringBuilder();
        for (int i = 0; i < output.length(); i++) {
            JSONObject item = output.getJSONObject(i);
            if (!"message".equals(item.optString("type"))) continue;
            if (!"assistant".equals(item.optString("role", "assistant"))
                    || !"completed".equals(item.optString("status", "completed"))) throw new IllegalArgumentException();
            JSONArray parts = item.getJSONArray("content");
            for (int j = 0; j < parts.length(); j++) {
                JSONObject part = parts.getJSONObject(j);
                if (!"output_text".equals(part.getString("type"))) throw new IllegalArgumentException();
                result.append(part.getString("text"));
            }
        }
        return FormatHints.parse(result.toString());
    }
}
