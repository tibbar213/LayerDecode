package app.layerdecode;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipDescription;
import android.content.ClipboardManager;
import android.content.res.ColorStateList;
import android.graphics.Insets;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Build;
import android.os.PersistableBundle;
import android.text.InputType;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import app.layerdecode.core.Decoder;
import java.util.Locale;

/** Small, framework-only widgets shared by the launcher and the text action. */
abstract class Screen extends Activity {
    static final int MATCH = ViewGroup.LayoutParams.MATCH_PARENT;
    static final int WRAP = ViewGroup.LayoutParams.WRAP_CONTENT;
    private static final String SETTINGS = "layerdecode.settings";
    private static final String LANGUAGE = "language";
    private AiRequest request;

    @Override protected void onCreate(android.os.Bundle state) {
        super.onCreate(state);
        configureLanguage();
    }

    private void configureLanguage() {
        android.content.res.Configuration config = getResources().getConfiguration();
        Locale locale = Build.VERSION.SDK_INT >= 24 ? config.getLocales().get(0) : config.locale;
        String choice = getSharedPreferences(SETTINGS, MODE_PRIVATE)
                .getString(LANGUAGE, "system");
        Decoder.setEnglish("en".equals(choice)
                || ("system".equals(choice) && !"zh".equals(locale.getLanguage())));
    }

    final String tr(String chinese, String english) {
        return Decoder.text(chinese, english);
    }

    final String characterCount(int count) {
        return count + tr(" 字符", count == 1 ? " char" : " chars");
    }

    final String languageButtonLabel() {
        return Decoder.isEnglish() ? "中文" : "English";
    }

    final void chooseLanguage() {
        String choice = getSharedPreferences(SETTINGS, MODE_PRIVATE)
                .getString(LANGUAGE, "system");
        String[] choices = {
                tr("跟随系统", "Follow system"), "中文", "English"
        };
        int checked = "zh".equals(choice) ? 1 : "en".equals(choice) ? 2 : 0;
        dialog().setTitle(tr("应用语言", "App language"))
                .setSingleChoiceItems(choices, checked, (dialog, which) -> {
                    String selected = which == 1 ? "zh" : which == 2 ? "en" : "system";
                    getSharedPreferences(SETTINGS, MODE_PRIVATE).edit()
                            .putString(LANGUAGE, selected).apply();
                    dialog.dismiss();
                    recreate();
                })
                .setNegativeButton(tr("取消", "Cancel"), null)
                .show();
    }

    final int dp(int n) {
        return Math.round(n * getResources().getDisplayMetrics().density);
    }

    final boolean light() { return getResources().getBoolean(R.bool.light_bars); }

    final LinearLayout column() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        return box;
    }

    final LinearLayout row() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.HORIZONTAL);
        box.setGravity(Gravity.CENTER_VERTICAL);
        return box;
    }

    final LinearLayout.LayoutParams size(int width, int height) {
        return new LinearLayout.LayoutParams(width, height);
    }

    final LinearLayout.LayoutParams grow() { return new LinearLayout.LayoutParams(0, WRAP, 1); }

    final void space(LinearLayout box, int distance) {
        box.addView(new android.widget.Space(this), dp(distance), dp(distance));
    }

    final void pad(View v, int x, int y) { v.setPadding(dp(x), dp(y), dp(x), dp(y)); }

    final void divider(LinearLayout box) {
        View line = new View(this);
        line.setBackgroundColor(getColor(R.color.line));
        box.addView(line, MATCH, Math.max(1, dp(1) / 2));
    }

    final GradientDrawable rounded(int fill, int radius, boolean stroke) {
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(radius));
        bg.setColor(getColor(fill));
        if (stroke) bg.setStroke(Math.max(1, Math.round(dp(1) * 0.65f)), getColor(R.color.line));
        return bg;
    }

    final RippleDrawable touch(int fill, int radius, boolean stroke) {
        GradientDrawable mask = rounded(R.color.surface, radius, false);
        return new RippleDrawable(ColorStateList.valueOf(light() ? 0x20006151 : 0x32C5FFF0),
                fill == 0 ? null : rounded(fill, radius, stroke), mask);
    }

    final TextView label(String text, int sp, int color, boolean bold) {
        TextView v = new TextView(this);
        v.setTextColor(getColor(color));
        v.setTextSize(sp);
        v.setText(text);
        v.setIncludeFontPadding(false);
        v.setLineSpacing(dp(3), 1f);
        v.setTextDirection(View.TEXT_DIRECTION_FIRST_STRONG_LTR);
        if (bold) v.setTypeface(Typeface.DEFAULT_BOLD);
        v.setSaveEnabled(false);
        return v;
    }

    final Drawable icon(int id, int color, int side) {
        Drawable d = getDrawable(id).mutate();
        d.setTint(getColor(color));
        d.setBounds(0, 0, dp(side), dp(side));
        return d;
    }

    final ImageView symbol(int resource, int color) {
        ImageView v = new ImageView(this);
        v.setImageResource(resource);
        if (color != 0) v.setColorFilter(getColor(color));
        v.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        return v;
    }

    final ImageButton iconButton(int resource, String description, View.OnClickListener listener) {
        ImageButton b = new ImageButton(this);
        b.setImageResource(resource);
        b.setColorFilter(getColor(R.color.secondary));
        b.setContentDescription(description);
        b.setBackground(touch(0, 24, false));
        b.setScaleType(ImageView.ScaleType.FIT_CENTER);
        pad(b, 12, 12);
        b.setOnClickListener(listener);
        b.setMinimumWidth(dp(46));
        b.setMinimumHeight(dp(46));
        return b;
    }

    final Button button(String title, int image, boolean primary, View.OnClickListener action) {
        Button b = new Button(this);
        int fg = primary ? R.color.on_accent : R.color.accent;
        b.setText(title);
        b.setTextSize(primary ? 16 : 14);
        b.setAllCaps(false);
        b.setLetterSpacing(0);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setGravity(Gravity.CENTER);
        b.setTextColor(getColor(fg));
        b.setBackgroundTintList(null);
        b.setBackground(touch(primary ? R.color.accent : R.color.accent_tint, 15, false));
        b.setStateListAnimator(null);
        b.setMinWidth(0);
        b.setMinimumWidth(0);
        b.setMinHeight(dp(primary ? 54 : 44));
        b.setMinimumHeight(dp(primary ? 54 : 44));
        b.setMaxLines(2);
        b.setEllipsize(TextUtils.TruncateAt.END);
        pad(b, 14, 9);
        if (image != 0) b.setCompoundDrawables(icon(image, fg, 19), null, null, null);
        b.setCompoundDrawablePadding(dp(7));
        b.setOnClickListener(action);
        return b;
    }

    final void chooseMode(Decoder.Mode current, ModeChange change) {
        Decoder.Mode[] modes = Decoder.Mode.values();
        String[] titles = new String[modes.length];
        for (int i = 0; i < modes.length; i++) titles[i] = modes[i].title();
        AlertDialog.Builder formats = dialog().setTitle(tr("选择第一层的解码方式", "Choose the first decoding format"))
                .setSingleChoiceItems(titles, current.ordinal(), (d, i) -> {
                    d.dismiss();
                    if (modes[i] == Decoder.Mode.CAESAR) requestShift(change);
                    else change.select(modes[i], 0);
                }).setNegativeButton(tr("取消", "Cancel"), null);
        // The system list scrolls to the checked format. Keep automatic detection in reach.
        if (current != Decoder.Mode.AUTO) {
            formats.setNeutralButton(tr("恢复自动识别", "Restore auto detect"),
                    (d, i) -> change.select(Decoder.Mode.AUTO, 0));
        }
        formats.show();
    }

    interface ModeChange { void select(Decoder.Mode mode, int shift); }

    private void requestShift(ModeChange change) {
        LinearLayout body = column();
        pad(body, 24, 12);
        body.addView(label(tr("输入加密时向右移动的位数。仅处理 A–Z 和 a–z，其他字符保持原样。",
                "Enter the right shift used to encode the text. Only A–Z and a–z are shifted."),
                15, R.color.secondary, false));
        space(body, 10);
        EditText input = new EditText(this);
        input.setHint(tr("位移量（1–25）", "Shift (1–25)"));
        input.setInputType(InputType.TYPE_CLASS_NUMBER);
        input.setSaveEnabled(false);
        input.setImeOptions(EditorInfo.IME_ACTION_DONE);
        body.addView(input, MATCH, WRAP);
        AlertDialog prompt = dialog().setTitle(tr("凯撒密码", "Caesar cipher")).setView(body)
                .setNegativeButton(tr("取消", "Cancel"), null)
                .setPositiveButton(tr("确定", "OK"), null).show();
        Button accept = prompt.getButton(AlertDialog.BUTTON_POSITIVE);
        accept.setOnClickListener(v -> {
            int shift = 0;
            try {
                shift = Integer.parseInt(input.getText().toString());
            } catch (NumberFormatException ignored) {}
            if (shift < 1 || shift > 25) {
                input.setError(tr("请输入 1–25 的整数", "Enter a number from 1 to 25"));
                return;
            }
            prompt.dismiss();
            change.select(Decoder.Mode.CAESAR, shift);
        });
        input.setOnEditorActionListener((v, action, event) ->
                action == EditorInfo.IME_ACTION_DONE && accept.performClick());
        input.requestFocus();
        input.post(() -> getSystemService(InputMethodManager.class)
                .showSoftInput(input, InputMethodManager.SHOW_IMPLICIT));
    }

    final AlertDialog.Builder dialog() {
        return new AlertDialog.Builder(this, light() ? R.style.LightDialog : R.style.DarkDialog);
    }

    final AiRequest aiRequest() {
        if (request != null) request.cancel();
        request = new AiRequest(this);
        return request;
    }

    @Override protected void onStop() {
        if (request != null) {
            request.cancel();
            request = null;
        }
        super.onStop();
    }

    final void notifyUser(String notice) { Toast.makeText(this, notice, Toast.LENGTH_SHORT).show(); }

    final boolean copy(String text) {
        try {
            ClipData clip = ClipData.newPlainText(tr("解码", "Decode"), text);
            if (Build.VERSION.SDK_INT >= 24) {
                PersistableBundle extras = new PersistableBundle();
                String key = Build.VERSION.SDK_INT >= 33
                        ? ClipDescription.EXTRA_IS_SENSITIVE : "android.content.extra.IS_SENSITIVE";
                extras.putBoolean(key, true);
                clip.getDescription().setExtras(extras);
            }
            getSystemService(ClipboardManager.class).setPrimaryClip(clip);
            return true;
        } catch (RuntimeException e) {
            notifyUser(tr("无法写入剪贴板，请长按文字复制。",
                    "Could not write to the clipboard. Long-press the text to copy it."));
            return false;
        }
    }

    /** On Android 15+ edge-to-edge is mandatory. Reserve cutouts, gesture bars and the IME. */
    @SuppressWarnings("deprecation")
    final void fitWindow(View root, View sheet) {
        Window window = getWindow();
        if (Build.VERSION.SDK_INT >= 33) setRecentsScreenshotEnabled(false);
        if (Build.VERSION.SDK_INT >= 30) {
            window.setDecorFitsSystemWindows(false);
            WindowInsetsController bars = window.getInsetsController();
            if (bars != null) {
                int status = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS;
                int nav = WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
                bars.setSystemBarsAppearance(light() ? (sheet == null ? status | nav : nav) : 0,
                        status | nav);
            }
            root.setOnApplyWindowInsetsListener((v, insets) -> {
                Insets i = insets.getInsets(WindowInsets.Type.systemBars()
                        | WindowInsets.Type.displayCutout() | WindowInsets.Type.ime());
                root.setPadding(i.left, i.top, i.right, sheet == null ? i.bottom : 0);
                if (sheet != null) sheet.setPadding(dp(20), dp(10), dp(20), dp(16) + i.bottom);
                return WindowInsets.CONSUMED;
            });
            root.requestApplyInsets();
        } else {
            int color = getColor(sheet == null ? R.color.canvas : R.color.surface);
            window.setStatusBarColor(sheet == null ? color : 0x55000000);
            window.setNavigationBarColor(Build.VERSION.SDK_INT < 26 ? 0xff182523 : color);
            int flags = light() && sheet == null ? View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR : 0;
            if (Build.VERSION.SDK_INT >= 26 && light()) flags |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
            window.getDecorView().setSystemUiVisibility(flags);
        }
    }
}
