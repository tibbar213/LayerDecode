package app.layerdecode;

import android.app.AlertDialog;
import android.os.Handler;
import android.os.Looper;

import app.layerdecode.core.Decoder.Mode;
import org.json.JSONException;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.SocketTimeoutException;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import javax.net.ssl.HttpsURLConnection;
import javax.net.ssl.SSLException;

import static app.layerdecode.core.Decoder.text;

/** One user-confirmed, cancellable request. No redirects, automatic retry, logs or remote UI text. */
final class AiRequest {
    interface Done { void accept(Mode suggestion); }

    private static final int MAX_RESPONSE = 65_536;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Screen screen;
    private final AlertDialog progress;
    private volatile HttpsURLConnection active;
    private volatile boolean finished;
    private final Runnable deadline = () -> finish(null, timeout(), null);

    AiRequest(Screen screen) {
        this.screen = screen;
        progress = screen.dialog().setMessage(text("正在请求 AI…", "Contacting AI…"))
                .setNegativeButton(text("取消", "Cancel"), (d, i) -> cancel())
                .setOnCancelListener(d -> cancel()).create();
    }

    void recognize(AiConfig config, FormatHints hints, Done callback) {
        start(config, hints, null, callback);
    }

    void test(AiConfig config, String key, Done callback) {
        start(config, FormatHints.test(), key, callback);
    }

    private void start(AiConfig config, FormatHints hints, String testKey, Done callback) {
        progress.show();
        main.postDelayed(deadline, 45_000);
        new Thread(() -> {
            String key;
            try {
                key = AiStore.credential(screen.getApplicationContext(), config,
                        testKey == null ? "" : testKey, testKey != null);
            } catch (IOException | GeneralSecurityException | RuntimeException error) {
                post(null, text("设置已更改或密钥不可用，请检查 AI 设置并重新保存。",
                        "Settings changed or the key is unavailable. Review and save your AI settings."), callback);
                return;
            }
            if (finished) return;
            try {
                post(send(config, hints, key), null, callback);
            } catch (HttpFailure e) {
                post(null, e.notice, callback);
            } catch (SocketTimeoutException e) {
                post(null, timeout(), callback);
            } catch (SSLException e) {
                post(null, text("无法验证 HTTPS 连接，请检查地址和证书。",
                        "Could not verify HTTPS. Check the address and certificate."), callback);
            } catch (IOException e) {
                post(null, text("连接失败，请检查网络和服务地址。",
                        "Connection failed. Check your network and API address."), callback);
            } catch (JSONException | RuntimeException e) {
                post(null, text("没有收到有效的格式建议，请检查协议和模型设置。",
                        "Invalid format suggestion. Check the protocol and model settings."), callback);
            }
        }, "layerdecode-ai").start();
    }

    private Mode send(AiConfig config, FormatHints hints, String key)
            throws IOException, HttpFailure, JSONException {
        byte[] body = AiProtocol.request(config, hints);
        HttpsURLConnection connection = (HttpsURLConnection) new URL(config.endpoint).openConnection();
        active = connection;
        try {
            if (finished) throw new IOException();
            connection.setRequestMethod("POST");
            connection.setConnectTimeout(10_000);
            connection.setReadTimeout(30_000);
            connection.setInstanceFollowRedirects(false);
            connection.setUseCaches(false);
            connection.setDoOutput(true);
            connection.setFixedLengthStreamingMode(body.length);
            connection.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            connection.setRequestProperty("Accept", "application/json");
            if (!key.isEmpty()) connection.setRequestProperty("Authorization", "Bearer " + key);
            if (finished) throw new IOException();
            try (OutputStream out = connection.getOutputStream()) {
                if (finished) throw new IOException();
                out.write(body);
            }
            int code = connection.getResponseCode();
            if (code < 200 || code >= 300) throw new HttpFailure(code);
            try (InputStream in = connection.getInputStream()) {
                ByteArrayOutputStream bytes = new ByteArrayOutputStream();
                byte[] buffer = new byte[4096];
                for (int n; (n = in.read(buffer)) != -1;) {
                    if (finished) throw new IOException();
                    if (bytes.size() + n > MAX_RESPONSE) throw new HttpFailure(0);
                    bytes.write(buffer, 0, n);
                }
                return AiProtocol.response(config.protocol, new String(bytes.toByteArray(), StandardCharsets.UTF_8));
            }
        } finally {
            active = null;
            connection.disconnect();
        }
    }

    private void post(Mode mode, String error, Done callback) {
        main.post(() -> finish(mode, error, callback));
    }

    void cancel() { finish(null, null, null); }

    private void finish(Mode mode, String error, Done callback) {
        if (finished) return;
        finished = true;
        main.removeCallbacks(deadline);
        progress.dismiss();
        HttpsURLConnection connection = active;
        if (connection != null) new Thread(connection::disconnect, "layerdecode-cancel").start();
        if (screen.isFinishing() || screen.isDestroyed()) return;
        if (error != null) {
            screen.dialog().setTitle(text("AI 请求失败", "AI request failed")).setMessage(error)
                    .setPositiveButton(text("确定", "OK"), null).show();
        } else if (callback != null) callback.accept(mode);
    }

    private static String timeout() {
        return text("请求超时，请稍后再试。", "Request timed out. Try again later.");
    }

    private static final class HttpFailure extends Exception {
        final String notice;
        HttpFailure(int code) {
            String detail;
            if (code == 0) detail = text("响应超过 64 KiB，已停止读取。", "Response exceeded 64 KiB.");
            else if (code >= 300 && code < 400) detail = text("已阻止重定向，请填写最终地址。",
                    "Redirect blocked. Enter the final API address.");
            else if (code == 401 || code == 403) detail = text("请检查 API Key 和模型访问权限。",
                    "Check your API key and model access.");
            else if (code == 429) detail = text("超过调用频率或额度限制。", "Rate limit or quota exceeded.");
            else if (code >= 500) detail = text("服务暂时不可用。", "Service temporarily unavailable.");
            else detail = text("请检查地址、协议和模型名。", "Check the address, protocol and model name.");
            notice = code == 0 ? detail : "HTTP " + code + " · " + detail;
        }
    }
}
