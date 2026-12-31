package app.layerdecode;

import android.os.Build;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;

/** Not exported. No intent extras, QR codes, or remote defaults can configure a destination. */
public final class AiSettingsActivity extends Screen {
    private Switch enabled;
    private RadioButton responses;
    private EditText address, model, key;
    private LinearLayout fields;
    private TextView status;
    private boolean saving;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(getColor(R.color.canvas));
        LinearLayout panel = column();
        int width = getResources().getConfiguration().screenWidthDp > 600 ? dp(580) : MATCH;
        root.addView(panel, new FrameLayout.LayoutParams(width, MATCH, Gravity.CENTER_HORIZONTAL));

        LinearLayout top = row();
        pad(top, 12, 8);
        top.addView(iconButton(R.drawable.ic_close, tr("取消并返回", "Cancel and return"),
                v -> finish()), dp(46), dp(46));
        space(top, 5);
        top.addView(label(tr("AI 辅助识别", "AI format assistant"), 20, R.color.ink, true), grow());
        top.addView(button(tr("保存", "Save"), 0, false, v -> save(false)));
        panel.addView(top, MATCH, WRAP);

        ScrollView scroll = new ScrollView(this);
        panel.addView(scroll, MATCH, MATCH);
        LinearLayout page = column();
        page.setPadding(dp(18), dp(5), dp(18), dp(24));
        page.setFocusableInTouchMode(true);
        page.requestFocus();
        scroll.addView(page, MATCH, WRAP);

        AiConfig saved = AiStore.config(this);
        boolean hasKey = AiStore.hasKey(this);
        enabled = new Switch(this);
        enabled.setText(tr("启用 AI 辅助识别", "Enable AI assistance"));
        enabled.setTextColor(getColor(R.color.ink));
        enabled.setTextSize(16);
        enabled.setChecked(AiStore.enabled(this));
        enabled.setBackground(rounded(R.color.surface, 16, true));
        pad(enabled, 16, 15);
        page.addView(enabled, MATCH, WRAP);
        space(page, 13);
        status = label("", 14, R.color.secondary, false);
        page.addView(status, MATCH, WRAP);
        space(page, 14);

        fields = column();
        fields.setBackground(rounded(R.color.surface, 18, true));
        pad(fields, 16, 14);
        page.addView(fields, MATCH, WRAP);
        fields.addView(label(tr("接口协议", "API protocol"), 15, R.color.ink, true));
        RadioGroup protocols = new RadioGroup(this);
        RadioButton chat = radio("Chat Completions");
        responses = radio("Responses API");
        protocols.addView(chat, MATCH, WRAP);
        protocols.addView(responses, MATCH, WRAP);
        protocols.check(saved != null && saved.protocol == AiConfig.Protocol.RESPONSES
                ? responses.getId() : chat.getId());
        fields.addView(protocols, MATCH, WRAP);
        address = field(tr("服务地址", "API address"), "https://api.example.com/v1",
                InputType.TYPE_TEXT_VARIATION_URI);
        fields.addView(label(tr("仅限可信 HTTPS 服务。可填基础地址或完整接口地址，路径会随协议调整。",
                "Use a trusted HTTPS service. Enter a base URL or full endpoint. The path follows the protocol."),
                13, R.color.secondary, false), MATCH, WRAP);
        model = field(tr("模型名", "Model"), tr("服务商提供的模型 ID", "Model ID from your provider"), 0);
        key = field("API Key", hasKey ? tr("已保存，留空沿用", "Saved · leave blank to reuse")
                : tr("免密服务可留空", "Optional for keyless services"), InputType.TYPE_TEXT_VARIATION_PASSWORD);
        fields.addView(label(tr("密钥由 Android Keystore 保护。请勿把密钥填入地址或模型名。",
                "Android Keystore protects saved keys. Keep keys out of the address and model name."),
                13, R.color.secondary, false), MATCH, WRAP);
        space(fields, 16);
        fields.addView(button(tr("测试连接", "Test connection"), 0, false,
                v -> test()), MATCH, WRAP);
        if (saved != null) {
            address.setText(saved.endpoint);
            model.setText(saved.model);
        }
        if (saved != null || hasKey) {
            space(page, 12);
            Button clear = button(tr("清除 AI 配置", "Clear AI settings"), 0, false, v ->
                    dialog().setTitle(tr("清除 AI 配置？", "Clear AI settings?"))
                            .setMessage(tr("这会关闭 AI 并删除本机保存的服务地址、模型名和 API Key。",
                                    "This turns AI off and deletes the saved address, model and API key."))
                            .setNegativeButton(tr("取消", "Cancel"), null)
                            .setPositiveButton(tr("清除", "Clear"), (d, i) -> save(true)).show());
            clear.setTextColor(getColor(R.color.warning));
            clear.setBackground(touch(0, 12, false));
            page.addView(clear, MATCH, WRAP);
        }
        Object retained = getLastNonConfigurationInstance();
        if (retained instanceof Draft) {
            Draft draft = (Draft) retained;
            enabled.setChecked(draft.enabled);
            protocols.check(draft.responses ? responses.getId() : chat.getId());
            address.setText(draft.address);
            model.setText(draft.model);
            key.setText(draft.key);
        }
        enabled.setOnCheckedChangeListener((b, on) -> refresh());
        refresh();
        setContentView(root);
        fitWindow(root, null);
    }

    private void refresh() {
        fields.setVisibility(enabled.isChecked() ? View.VISIBLE : View.GONE);
        status.setText(enabled.isChecked()
                ? tr("保存后，在解码结果页点「AI 识别」。每次确认后才发送格式特征，不发送选文或结果。服务商可能收费。",
                        "After saving, tap Ask AI on the result screen. Confirm each request to send format features only. Text and results stay local. Provider fees may apply.")
                : tr("关闭时仅使用本地解码。开启并保存后，可在结果页手动请求 AI 建议编码格式。关闭后保存会保留已有配置。",
                        "When off, decoding is local only. Enable and save to request format suggestions from the result screen. Saving with AI off keeps your existing settings."));
    }

    private RadioButton radio(String title) {
        RadioButton b = new RadioButton(this);
        b.setId(View.generateViewId());
        b.setSaveEnabled(false);
        b.setText(title);
        b.setTextColor(getColor(R.color.ink));
        b.setTextSize(15);
        b.setMinimumHeight(dp(44));
        return b;
    }

    private EditText field(String title, String hint, int variation) {
        space(fields, 15);
        TextView name = label(title, 15, R.color.ink, true);
        fields.addView(name);
        EditText input = new EditText(this);
        input.setId(View.generateViewId());
        name.setLabelFor(input.getId());
        input.setTextColor(getColor(R.color.ink));
        input.setHintTextColor(getColor(R.color.hint));
        input.setTextSize(15);
        input.setHint(hint);
        input.setSingleLine(true);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS | variation);
        input.setMinimumHeight(dp(48));
        input.setSaveEnabled(false);
        if (Build.VERSION.SDK_INT >= 26) {
            input.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS);
            input.setTextClassifier(android.view.textclassifier.TextClassifier.NO_OP);
            input.setImeOptions(EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING | EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        }
        fields.addView(input, MATCH, WRAP);
        return input;
    }

    private AiConfig validate(String replacement) {
        AiConfig config;
        try {
            config = new AiConfig(responses.isChecked() ? AiConfig.Protocol.RESPONSES : AiConfig.Protocol.CHAT,
                    address.getText().toString(), model.getText().toString());
        } catch (IllegalArgumentException e) {
            if ("model".equals(e.getMessage())) {
                invalid(model, tr("请输入模型名，最长 192 个字符。", "Enter a model ID of up to 192 characters."));
            } else {
                invalid(address, tr("请填写 HTTPS 地址，不含账号、查询参数或片段。",
                        "Enter an HTTPS URL without credentials, a query or a fragment."));
            }
            return null;
        }
        if (!AiConfig.validKey(replacement)) {
            invalid(key, tr("请检查 API Key，不要包含空格或换行。", "Check the key for spaces or line breaks."));
            return null;
        }
        if (replacement.isEmpty() && !AiStore.canReuse(this, config)) {
            invalid(key, tr("服务地址已变更。请重新输入密钥，或先清除原配置。",
                    "Address changed. Enter a new key or clear the old settings first."));
            return null;
        }
        return config;
    }

    private void invalid(EditText input, String message) {
        input.requestFocus();
        input.setError(message);
    }

    private void test() {
        if (saving || !enabled.isChecked()) return;
        String replacement = key.getText().toString().trim();
        AiConfig config = validate(replacement);
        if (config == null) return;
        dialog().setTitle(tr("测试连接？", "Test connection?"))
                .setMessage(config.endpoint + "\n" + config.model + "\n\n"
                        + tr("将用固定示例的格式特征发送一次请求，可能产生费用。不会保存更改。",
                                "Send one request using features of a fixed example. Fees may apply. This does not save changes."))
                .setNegativeButton(tr("取消", "Cancel"), null)
                .setPositiveButton(tr("发送测试", "Send test"), (d, i) ->
                        aiRequest().test(config, replacement, mode -> dialog()
                                .setTitle(tr("连接成功", "Connected"))
                                .setMessage(mode == null ? tr("接口已响应，模型未选出格式。",
                                                "The provider responded without a format suggestion.")
                                        : tr("示例的建议格式为 ", "Suggested format for the sample · ") + mode.title())
                                .setPositiveButton(tr("确定", "OK"), null).show())).show();
    }

    private void save(boolean clear) {
        if (saving) return;
        boolean on = !clear && enabled.isChecked();
        String replacement = on ? key.getText().toString().trim() : "";
        AiConfig target = on ? validate(replacement) : null;
        if (on && target == null) return;
        saving = true;
        new Thread(() -> {
            try {
                if (clear) AiStore.clear(getApplicationContext());
                else AiStore.save(getApplicationContext(), target, replacement);
                runOnUiThread(() -> {
                    if (!isDestroyed() && !isFinishing()) finish();
                });
            } catch (java.security.GeneralSecurityException | java.io.IOException | RuntimeException e) {
                runOnUiThread(() -> {
                    saving = false;
                    if (!isDestroyed() && !isFinishing()) notifyUser(tr("无法更新本机配置，请检查设备密钥存储。",
                            "Could not update settings. Check device key storage."));
                });
            }
        }, "layerdecode-settings").start();
    }

    // Rotate without putting credentials into the saved-state bundle.
    @Override public Object onRetainNonConfigurationInstance() {
        return new Draft(enabled.isChecked(), responses.isChecked(), address.getText().toString(),
                model.getText().toString(), key.getText().toString());
    }

    private static final class Draft {
        final boolean enabled, responses;
        final String address, model, key;
        Draft(boolean enabled, boolean responses, String address, String model, String key) {
            this.enabled = enabled;
            this.responses = responses;
            this.address = address;
            this.model = model;
            this.key = key;
        }
    }
}
