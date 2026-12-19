package app.layerdecode;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.graphics.Typeface;
import android.os.Build;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputFilter;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import app.layerdecode.core.Decoder;

/** Launcher fallback for apps without a system selection menu. Never reads the clipboard on launch. */
public final class MainActivity extends Screen {
    private EditText input;
    private TextView modeName;
    private Decoder.Mode mode = Decoder.Mode.AUTO;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        if (state != null) mode = Decoder.Mode.valueOf(state.getString("mode", "AUTO"));
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(getColor(R.color.canvas));
        ScrollView scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setFillViewport(true);
        LinearLayout page = column();
        page.setPadding(dp(20), dp(22), dp(20), dp(24));
        page.setFocusableInTouchMode(true);
        page.requestFocus();
        scroll.addView(page, MATCH, WRAP);
        int width = getResources().getConfiguration().screenWidthDp > 600 ? dp(580) : MATCH;
        root.addView(scroll, new FrameLayout.LayoutParams(width, MATCH, Gravity.CENTER_HORIZONTAL));

        LinearLayout header = row();
        header.addView(symbol(R.drawable.mark, 0), dp(42), dp(42));
        space(header, 12);
        header.addView(label("解码", 25, R.color.ink, true), grow());
        ImageButton help = iconButton(R.drawable.ic_help, "使用说明", v -> showHelp());
        header.addView(help, dp(46), dp(46));
        page.addView(header, MATCH, WRAP);
        space(page, 14);
        TextView lead = label("选中文字，在系统菜单中点「解码」即可。", 15, R.color.secondary, false);
        page.addView(lead, MATCH, WRAP);
        space(page, 22);
        page.addView(editor(), MATCH, WRAP);
        space(page, 14);
        Button go = button("开始解码", 0, true, v -> run(input.getText().toString(), mode));
        page.addView(go, MATCH, WRAP);
        space(page, 27);
        LinearLayout heading = row();
        heading.addView(label("试试示例", 18, R.color.ink, true), grow());
        heading.addView(label("点按查看结果", 13, R.color.secondary, false));
        page.addView(heading, MATCH, WRAP);
        space(page, 12);
        LinearLayout samples = column();
        samples.setBackground(rounded(R.color.surface, 20, true));
        samples.addView(example(R.drawable.ic_link, "URL  →  Base64",
                "SGVsbG8sIOS4lueVjO%2B8gQ%3D%3D"), MATCH, WRAP);
        divider(samples);
        samples.addView(example(R.drawable.ic_code, "Unicode 转义",
                "\\u4F60\\u597D\\uFF0C\\u4E16\\u754C\\uFF01"), MATCH, WRAP);
        divider(samples);
        samples.addView(example(R.drawable.ic_layers, "URL  →  Base64  →  Hex",
                "NGY0Yg%3D%3D"), MATCH, WRAP);
        page.addView(samples, MATCH, WRAP);
        space(page, 24);
        LinearLayout privacy = row();
        privacy.setGravity(Gravity.CENTER);
        privacy.addView(symbol(R.drawable.ic_shield, R.color.secondary), dp(16), dp(16));
        space(privacy, 6);
        privacy.addView(label("本机离线处理，不保存历史", 13, R.color.secondary, false));
        page.addView(privacy, MATCH, WRAP);
        setContentView(root);
        fitWindow(root, null);
        Object retained = getLastNonConfigurationInstance();
        if (retained instanceof String) setInput((String) retained);
    }

    private View editor() {
        LinearLayout card = column();
        card.setBackground(rounded(R.color.surface, 22, true));
        card.setPadding(dp(17), dp(10), dp(13), dp(9));
        LinearLayout bar = row();
        bar.addView(label("输入文本", 17, R.color.ink, true), grow());
        ImageButton clear = iconButton(R.drawable.ic_close, "清空输入", v -> input.setText(""));
        clear.setVisibility(View.GONE);
        bar.addView(clear, dp(44), dp(44));
        Button paste = button("粘贴", R.drawable.ic_paste, false, v -> paste());
        paste.setBackground(touch(0, 14, false));
        pad(paste, 6, 6);
        bar.addView(paste, WRAP, WRAP);
        card.addView(bar, MATCH, WRAP);
        input = new EditText(this);
        input.setId(R.id.source_input);
        input.setContentDescription("待解码文本");
        input.setTextSize(16);
        input.setTextColor(getColor(R.color.ink));
        input.setHintTextColor(getColor(R.color.hint));
        input.setHint("在这里输入或粘贴编码文本…");
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE
                | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        input.setTypeface(Typeface.MONOSPACE);
        input.setGravity(Gravity.TOP | Gravity.START);
        input.setBackground(null);
        input.setPadding(0, dp(9), dp(4), dp(12));
        input.setMinLines(5);
        input.setMaxLines(9);
        input.setLineSpacing(dp(3), 1f);
        input.setHorizontallyScrolling(false);
        input.setSaveEnabled(false);
        input.setFilters(new InputFilter[]{(source, start, end, dest, dstart, dend) -> {
            if (end - start + dest.length() - (dend - dstart) <= Decoder.MAX_INPUT) return null;
            notifyUser("输入过长，请分段粘贴，每段最多 65,536 个字符。");
            return dest.subSequence(dstart, dend);
        }});
        if (Build.VERSION.SDK_INT >= 26) {
            input.setTextClassifier(android.view.textclassifier.TextClassifier.NO_OP);
            input.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS);
            input.setImeOptions(EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);
        }
        card.addView(input, MATCH, WRAP);
        divider(card);
        space(card, 4);
        LinearLayout controls = row();
        LinearLayout picker = row();
        picker.setBackground(touch(0, 12, false));
        picker.setMinimumHeight(dp(46));
        picker.addView(symbol(R.drawable.ic_tune, R.color.accent), dp(19), dp(19));
        space(picker, 8);
        modeName = label(mode.title, 14, R.color.accent, true);
        modeName.setMaxLines(2);
        picker.addView(modeName, WRAP, WRAP);
        space(picker, 5);
        picker.addView(symbol(R.drawable.ic_down, R.color.accent), dp(16), dp(16));
        picker.setOnClickListener(v -> chooseMode(mode, choice -> {
            mode = choice;
            modeName.setText(mode.title);
        }));
        controls.addView(picker, grow());
        TextView count = label("0 字符", 13, R.color.secondary, false);
        pad(count, 5, 0);
        controls.addView(count, WRAP, WRAP);
        card.addView(controls, MATCH, WRAP);
        input.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int n, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int n) {
                clear.setVisibility(s.length() == 0 ? View.GONE : View.VISIBLE);
                count.setText(getString(R.string.character_count, Character.codePointCount(s, 0, s.length())));
            }
            @Override public void afterTextChanged(Editable s) {}
        });
        return card;
    }

    private View example(int glyph, String title, String sample) {
        LinearLayout item = row();
        item.setBackground(touch(0, 19, false));
        pad(item, 16, 15);
        ImageView icon = symbol(glyph, R.color.accent);
        icon.setBackground(rounded(R.color.accent_tint, 12, false));
        pad(icon, 9, 9);
        item.addView(icon, dp(40), dp(40));
        space(item, 13);
        LinearLayout detail = column();
        detail.addView(label(title, 15, R.color.ink, true), MATCH, WRAP);
        space(detail, 5);
        TextView preview = label(sample, 12, R.color.secondary, false);
        preview.setTypeface(Typeface.MONOSPACE);
        preview.setMaxLines(1);
        preview.setEllipsize(TextUtils.TruncateAt.END);
        detail.addView(preview, MATCH, WRAP);
        item.addView(detail, grow());
        space(item, 10);
        item.addView(symbol(R.drawable.ic_right, R.color.hint), dp(18), dp(18));
        item.setOnClickListener(v -> run(sample, Decoder.Mode.AUTO));
        return item;
    }

    private void setInput(String text) {
        input.setText(text);
        input.setSelection(input.length());
    }

    private void paste() {
        try {
            ClipData clip = getSystemService(ClipboardManager.class).getPrimaryClip();
            CharSequence text = clip == null || clip.getItemCount() == 0 ? null : clip.getItemAt(0).getText();
            if (text == null || text.length() == 0) {
                notifyUser("剪贴板中没有纯文本。");
            } else if (text.length() > Decoder.MAX_INPUT) {
                notifyUser("剪贴板文字过长，请分段粘贴。");
            } else {
                setInput(text.toString());
            }
        } catch (RuntimeException denied) {
            notifyUser("无法读取剪贴板，请长按输入框粘贴。");
        }
    }

    private void run(String text, Decoder.Mode first) {
        InputMethodManager keyboard = getSystemService(InputMethodManager.class);
        if (text.trim().isEmpty()) {
            input.requestFocus();
            keyboard.showSoftInput(input, InputMethodManager.SHOW_IMPLICIT);
            notifyUser("请先输入或粘贴文本。");
            return;
        }
        keyboard.hideSoftInputFromWindow(input.getWindowToken(), 0);
        startActivity(new Intent(this, DecodeActivity.class).setAction(DecodeActivity.LOCAL)
                .putExtra(Intent.EXTRA_TEXT, text).putExtra(DecodeActivity.FORMAT, first.name()));
    }

    private void showHelp() {
        dialog().setTitle("如何使用解码")
                .setMessage("在其他应用长按选中文字，点「解码」。菜单放不下时，展开「更多」查找。\n\n"
                        + "如果应用自带的菜单没有这项，可以把纯文本分享到「解码」，也可以在这里粘贴。\n\n"
                        + "默认逐层识别，最多 12 步。点开解码过程可复制中间结果。若识别有误，点「指定格式」选择第一层。\n\n"
                        + "解码全程离线，不改写选区，不保存历史。只有点粘贴时才读取剪贴板。")
                .setPositiveButton("知道了", null).show();
    }

    @Override public Object onRetainNonConfigurationInstance() {
        return input.getText().toString();
    }

    @Override protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putString("mode", mode.name());
    }
}
