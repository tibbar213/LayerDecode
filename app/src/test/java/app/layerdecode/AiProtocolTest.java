package app.layerdecode;

import app.layerdecode.core.Decoder.Mode;
import org.json.JSONException;
import org.json.JSONObject;
import org.junit.Test;

import static app.layerdecode.AiConfig.Protocol.*;
import static java.nio.charset.StandardCharsets.UTF_8;
import static org.junit.Assert.*;

public class AiProtocolTest {
    @Test public void chatAndResponsesUseDifferentEnvelopes() throws Exception {
        FormatHints hints = FormatHints.from("Personal+Data", FormatHints.Source.WEB_FORM);
        for (AiConfig.Protocol protocol : AiConfig.Protocol.values()) {
            AiConfig config = new AiConfig(protocol, "https://example.org/v1", "vendor/model");
            String json = new String(AiProtocol.request(config, hints), UTF_8);
            assertFalse(json.contains("Personal"));
            assertFalse(json.contains("example.org"));
            assertFalse(json.contains("Authorization"));
            JSONObject body = new JSONObject(json);
            assertEquals(config.model, body.getString("model"));
            assertFalse(body.getBoolean("stream"));
            assertFalse(body.getBoolean("store"));
            if (protocol == CHAT) {
                assertFalse(body.has("input"));
                assertEquals(2, body.getJSONArray("messages").length());
                JSONObject system = body.getJSONArray("messages").getJSONObject(0);
                assertEquals("system", system.getString("role"));
                assertEquals(FormatHints.INSTRUCTIONS, system.getString("content"));
                JSONObject user = body.getJSONArray("messages").getJSONObject(1);
                assertEquals("user", user.getString("role"));
                assertEquals(hints.features, user.getString("content"));
            } else {
                assertFalse(body.has("messages"));
                assertEquals(hints.features, body.getString("input"));
                assertEquals(FormatHints.INSTRUCTIONS, body.getString("instructions"));
            }
        }
    }

    @Test public void readsOnlyTextAndIgnoresReasoning() throws Exception {
        assertEquals(Mode.FORM, AiProtocol.response(CHAT,
                "{\"choices\":[{\"message\":{\"content\":\"FORM\\n\",\"tool_calls\":[]},\"finish_reason\":\"stop\"}]}"));
        assertEquals(Mode.MORSE, AiProtocol.response(RESPONSES, """
                {"status":"completed","output":[
                    {"type":"reasoning","summary":[]},
                    {"type":"message","role":"assistant","content":[
                        {"type":"output_text","text":"MORSE"}]}]}
                """));
        assertEquals(Mode.HEX, AiProtocol.response(RESPONSES, "{\"output_text\":\"HEX\"}"));
        assertNull(AiProtocol.response(CHAT, "{\"choices\":[{\"message\":{\"content\":\"NONE\"}}]}"));
    }

    @Test public void rejectsUntrustedPartialAndNonTextResponses() {
        invalid(CHAT, "{\"error\":{\"message\":\"FORM\"}}");
        invalid(CHAT, "{\"choices\":[{\"message\":{\"content\":\"HEX\"},\"finish_reason\":\"length\"}]}");
        invalid(CHAT, "{\"choices\":[{\"message\":{\"content\":\"HEX\",\"tool_calls\":[{}]}}]}");
        invalid(CHAT, "{\"choices\":[{\"message\":{\"role\":\"tool\",\"content\":\"HEX\"}}]}");
        invalid(CHAT, "{\"choices\":[{\"message\":{\"content\":\"URL\", \"refusal\":\"no\"}}]}");
        invalid(CHAT, "{\"choices\":[]}");
        invalid(RESPONSES, "{\"status\":\"incomplete\",\"output_text\":\"BASE64\"}");
        invalid(RESPONSES, "{\"output\":[{\"type\":\"message\",\"content\":[{\"type\":\"refusal\"}]}]}");
        invalid(RESPONSES, "{\"output_text\":\"Open https://example.org\"}");
        invalid(RESPONSES, "{\"output_text\":\"CAESAR\"}");
        invalid(RESPONSES, "{\"output_text\":\"HEX\"}{}");
        invalid(RESPONSES, "{\"output_text\":\"FORM\",\"other\":" + "[".repeat(1500) + "]".repeat(1500) + "}");
        invalid(RESPONSES, "not JSON");
    }

    private static void invalid(AiConfig.Protocol protocol, String body) {
        try {
            AiProtocol.response(protocol, body);
            fail("Unexpectedly accepted response");
        } catch (IllegalArgumentException | JSONException expected) {
            // Only a complete response with an allowed identifier is actionable.
        }
    }
}
