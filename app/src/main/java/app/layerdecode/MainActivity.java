package app.layerdecode;

import android.app.ActivityOptions;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.ComponentName;
import android.content.Intent;
import android.graphics.Typeface;
import android.net.Uri;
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
    private static final int PICK_APP = 40;
    private static final int OPEN_APP = 41;
    private static final String REPOSITORY = "https://github.com/tibbar213/LayerDecode";
    private EditText input;
    private TextView modeName;
    private TextView aiStatus;
    private Decoder.Mode mode = Decoder.Mode.AUTO;
    private int shift;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        if (state != null) {
            mode = Decoder.Mode.valueOf(state.getString("mode", "AUTO"));
            shift = state.getInt("shift");
        }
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
        header.addView(label(tr("解码", "Decode"), 25, R.color.ink, true), grow());
        Button language = button(languageButtonLabel(), 0, false, v -> chooseLanguage());
        language.setBackground(touch(0, 12, false));
        language.setContentDescription(tr("切换语言", "Switch language"));
        pad(language, 5, 6);
        header.addView(language, WRAP, WRAP);
        ImageButton help = iconButton(R.drawable.ic_help, tr("使用说明", "Help"), v -> showHelp());
        header.addView(help, dp(46), dp(46));
        page.addView(header, MATCH, WRAP);
        space(page, 3);
        LinearLayout lead = row();
        lead.addView(label(tr("选中文字，在菜单里点「解码」。",
                "Select text and tap “Decode” in the menu."), 15, R.color.secondary, false), grow());
        Button missing = button(tr("找不到？", "Can’t find it?"), 0, false, v -> showSelectionHelp());
        missing.setBackground(touch(0, 12, false));
        missing.setMinHeight(dp(48));
        pad(missing, 5, 6);
        lead.addView(missing, WRAP, WRAP);
        page.addView(lead, MATCH, WRAP);
        space(page, 7);
        page.addView(editor(), MATCH, WRAP);
        space(page, 14);
        Button go = button(tr("开始解码", "Decode"), 0, true, v -> run(input.getText().toString(), mode));
        page.addView(go, MATCH, WRAP);
        space(page, 10);
        LinearLayout ai = row();
        ai.setBackground(touch(R.color.surface, 16, true));
        pad(ai, 15, 15);
        ai.addView(symbol(R.drawable.ic_ai, R.color.accent), dp(22), dp(22));
        space(ai, 10);
        ai.addView(label(tr("AI 辅助识别", "AI format assistant"), 15, R.color.ink, true), grow());
        aiStatus = label("", 14, R.color.secondary, false);
        ai.addView(aiStatus);
        space(ai, 8);
        ai.addView(symbol(R.drawable.ic_right, R.color.secondary), dp(18), dp(18));
        ai.setOnClickListener(v -> startActivity(new Intent(this, AiSettingsActivity.class)));
        page.addView(ai, MATCH, WRAP);
        space(page, 21);
        LinearLayout heading = row();
        heading.addView(label(tr("试试示例", "Try an example"), 18, R.color.ink, true), grow());
        heading.addView(label(tr("点按查看结果", "Tap to see the result"), 13, R.color.secondary, false));
        page.addView(heading, MATCH, WRAP);
        space(page, 12);
        LinearLayout samples = column();
        samples.setBackground(rounded(R.color.surface, 20, true));
        samples.addView(example(R.drawable.ic_link, tr("URL  →  Base64", "URL  →  Base64"),
                "SGVsbG8sIOS4lueVjO%2B8gQ%3D%3D"), MATCH, WRAP);
        divider(samples);
        samples.addView(example(R.drawable.ic_layers, tr("整段选文 · 批量解码", "Full selection · batch decode"),
                "问候：5L2g5aW9，设备：JUU4JTkzJTlEJUU3JTg5JTk5。"), MATCH, WRAP);
        divider(samples);
        samples.addView(example(R.drawable.ic_code, tr("选择结果 · QQ 或 A", "Choose a result · QQ or A"),
                "UVE="), MATCH, WRAP);
        page.addView(samples, MATCH, WRAP);
        space(page, 24);
        LinearLayout privacy = row();
        privacy.setGravity(Gravity.CENTER);
        privacy.addView(symbol(R.drawable.ic_shield, R.color.secondary), dp(16), dp(16));
        space(privacy, 6);
        privacy.addView(label(tr("本地解码，不保存历史。AI 仅在确认后联网。",
                "Local decoding, no history. AI connects only on confirmation."), 13, R.color.secondary, false));
        page.addView(privacy, MATCH, WRAP);
        setContentView(root);
        fitWindow(root, null);
        Object retained = getLastNonConfigurationInstance();
        if (retained instanceof String) setInput((String) retained);
    }

    @Override protected void onResume() {
        super.onResume();
        boolean enabled = AiStore.enabled(this);
        aiStatus.setText(enabled ? tr("已开启", "On") : tr("已关闭", "Off"));
        aiStatus.setTextColor(getColor(enabled ? R.color.accent : R.color.secondary));
    }

    private String modeTitle() {
        return mode == Decoder.Mode.CAESAR ? tr("凯撒密码 · 位移 ", "Caesar · shift ") + shift : mode.title();
    }

    private View editor() {
        LinearLayout card = column();
        card.setBackground(rounded(R.color.surface, 22, true));
        card.setPadding(dp(17), dp(10), dp(13), dp(9));
        LinearLayout bar = row();
        bar.addView(label(tr("输入文本", "Input text"), 17, R.color.ink, true), grow());
        ImageButton clear = iconButton(R.drawable.ic_close, tr("清空输入", "Clear input"), v -> input.setText(""));
        clear.setVisibility(View.GONE);
        bar.addView(clear, dp(44), dp(44));
        Button paste = button(tr("粘贴", "Paste"), R.drawable.ic_paste, false, v -> paste());
        paste.setBackground(touch(0, 14, false));
        pad(paste, 6, 6);
        bar.addView(paste, WRAP, WRAP);
        card.addView(bar, MATCH, WRAP);
        input = new EditText(this);
        input.setId(R.id.source_input);
        input.setContentDescription(tr("待解码文本", "Text to decode"));
        input.setTextSize(16);
        input.setTextColor(getColor(R.color.ink));
        input.setHintTextColor(getColor(R.color.hint));
        input.setHint(tr("在这里输入或粘贴编码文本…", "Type or paste encoded text here…"));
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
            notifyUser(tr("输入过长，请分段粘贴，每段最多 65,536 个字符。",
                    "Input is too long. Paste it in sections of at most 65,536 characters."));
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
        modeName = label(modeTitle(), 14, R.color.accent, true);
        modeName.setMaxLines(2);
        picker.addView(modeName, WRAP, WRAP);
        space(picker, 5);
        picker.addView(symbol(R.drawable.ic_down, R.color.accent), dp(16), dp(16));
        picker.setOnClickListener(v -> chooseMode(mode, (choice, amount) -> {
            mode = choice;
            shift = amount;
            modeName.setText(modeTitle());
        }));
        controls.addView(picker, grow());
        TextView count = label(characterCount(0), 13, R.color.secondary, false);
        pad(count, 5, 0);
        controls.addView(count, WRAP, WRAP);
        card.addView(controls, MATCH, WRAP);
        input.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int n, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int n) {
                clear.setVisibility(s.length() == 0 ? View.GONE : View.VISIBLE);
                count.setText(characterCount(Character.codePointCount(s, 0, s.length())));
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
                notifyUser(tr("剪贴板中没有纯文本.", "The clipboard has no plain text."));
            } else if (text.length() > Decoder.MAX_INPUT) {
                notifyUser(tr("剪贴板文字过长，请分段粘贴。",
                        "Clipboard text is too long. Paste it in sections."));
            } else {
                setInput(text.toString());
            }
        } catch (RuntimeException denied) {
            notifyUser(tr("无法读取剪贴板，请长按输入框粘贴。",
                    "Could not read the clipboard. Long-press the input to paste."));
        }
    }

    private void run(String text, Decoder.Mode first) {
        InputMethodManager keyboard = getSystemService(InputMethodManager.class);
        if (text.trim().isEmpty()) {
            input.requestFocus();
            keyboard.showSoftInput(input, InputMethodManager.SHOW_IMPLICIT);
            notifyUser(tr("请先输入或粘贴文本.", "Enter or paste text first."));
            return;
        }
        keyboard.hideSoftInputFromWindow(input.getWindowToken(), 0);
        Intent intent = new Intent(this, DecodeActivity.class).setAction(DecodeActivity.LOCAL)
                .putExtra(Intent.EXTRA_TEXT, text).putExtra(DecodeActivity.FORMAT, first.name());
        if (first == Decoder.Mode.CAESAR) intent.putExtra(DecodeActivity.SHIFT, shift);
        startActivity(intent);
    }

    private void showHelp() {
        dialog().setTitle(tr("如何使用解码", "How to use Decode"))
                .setMessage(tr(
                        "在其他应用长按选中文字，点「解码」。菜单放不下时，展开「更多」查找。\n\n"
                                + "如果菜单没有这项，可以把选中的文字分享到「解码」，也可以在这里粘贴。\n\n"
                                + "可以选中一整段话。识别出多段编码时，点某一行查看过程或切换结果。右侧图标只复制这一段，底部按钮按顺序复制全部并返回。\n\n"
                                + "有多种解法时，点选想要的结果。展开解码过程可复制任意一层。点「指定格式」可对完整选文指定第一层，后续自动识别，最多 12 层。\n\n"
                                + "凯撒密码需要在「指定格式」中输入已知位移量。解码在本机完成，不改写选区，不保存历史。只有点粘贴时才读取剪贴板。\n\n"
                                + "AI 辅助识别默认关闭。启用后，每次确认才向你的接口发送格式特征，原文和结果保留在本机。\n\n"
                                + "点击首页标题旁的语言按钮，可以选择跟随系统、中文或 English。",
                        "In another app, long-press selected text and tap “Decode”. If the menu is full, expand “More”.\n\n"
                                + "If it is missing, share the selected text to “Decode”, or paste it here.\n\n"
                                + "You can select a whole paragraph. When several fragments are found, tap a row to inspect its steps or choose a result. The copy icon copies only that row, while the bottom button copies all rows and returns.\n\n"
                                + "When more than one interpretation is available, choose the one you want. Expand the decoding steps to copy any layer. “Choose format” fixes the first layer for the full selection, then detection continues for up to 12 layers.\n\n"
                                + "For Caesar, enter the known shift under “Choose format”. Decoding stays local, never rewrites the selection and saves no history. The clipboard is read only when you tap Paste.\n\n"
                                + "AI is off by default. Once enabled, it sends format features to your provider only after you confirm each request. Text and results stay on this device.\n\n"
                                + "Use the language button beside the title to choose Follow system, 中文, or English."))
                .setNeutralButton(tr("找不到菜单？", "Can’t find the menu?"),
                        (d, i) -> showSelectionHelp())
                .setPositiveButton(tr("知道了", "Got it"), null).show();
    }

    private void showSelectionHelp() {
        String hint = tr("先展开选文菜单的「更多」。如果没有「解码」，可以用选区的「分享」→「解码」，或复制后回来粘贴。",
                "First expand “More” in the text-selection menu. If “Decode” is missing, use the selection’s “Share” → “Decode”, or copy the text and paste it here.");
        AlertDialog.Builder builder = dialog().setTitle(tr("找不到「解码」？", "Can’t find “Decode”?"))
                .setNegativeButton(tr("关闭", "Close"), null);
        if (Build.VERSION.SDK_INT < 30) {
            builder.setMessage(hint).show();
            return;
        }
        ScrollView scroll = new ScrollView(this);
        LinearLayout body = column();
        body.setPadding(dp(22), dp(13), dp(22), dp(4));
        scroll.addView(body, MATCH, WRAP);
        body.addView(label(hint, 15, R.color.secondary, false), MATCH, WRAP);
        space(body, 18);
        body.addView(label(tr("让其他应用识别「解码」", "Help another app discover “Decode”"),
                17, R.color.ink, true), MATCH, WRAP);
        space(body, 8);
        body.addView(label(tr("从这里打开应用，再长按选中文字试试。对方会知道是「解码」打开了它。不会发送输入框或剪贴板里的文字。",
                "Open an app from here, then try selecting text again. It will know that “Decode” opened it. Your input and clipboard are not sent."),
                15, R.color.secondary, false), MATCH, WRAP);
        space(body, 16);
        AlertDialog popup = builder.setView(scroll).create();
        body.addView(button(tr("选择应用", "Choose an app"), 0, true, v -> {
            popup.dismiss();
            pickApp();
        }), MATCH, WRAP);
        space(body, 10);
        body.addView(button(tr("在 GitHub 打开本项目", "Open this project on GitHub"), 0, false, v -> {
            popup.dismiss();
            openForSelection(new Intent(Intent.ACTION_VIEW, Uri.parse(REPOSITORY))
                    .setPackage("com.github.android"));
        }), MATCH, WRAP);
        space(body, 13);
        body.addView(label(tr("部分应用会自定义菜单，仍可能不显示。手机重启后可能需要再操作一次。",
                "Some apps customize their menus, so the action may still be hidden. You may need to repeat this after a reboot."),
                13, R.color.secondary, false), MATCH, WRAP);
        popup.show();
    }

    private void pickApp() {
        // Android builds the list. We only receive the user's choice.
        Intent launcher = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        try {
            startActivityForResult(new Intent(Intent.ACTION_PICK_ACTIVITY)
                    .putExtra(Intent.EXTRA_INTENT, launcher), PICK_APP);
        } catch (ActivityNotFoundException | SecurityException unavailable) {
            notifyUser(tr("系统不支持选择应用，请试试选中文字后分享给「解码」。",
                    "App selection is not supported. Try sharing selected text to “Decode”."));
        }
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request != PICK_APP || result != RESULT_OK || data == null) return;
        ComponentName component = data.getComponent();
        if (component == null || getPackageName().equals(component.getPackageName())) {
            notifyUser(tr("请选择需要长按选中文字的其他应用。",
                    "Choose another app where you can select text."));
            return;
        }
        // Never forward a returned intent's data, flags, extras or URI grants.
        openForSelection(Intent.makeMainActivity(component));
    }

    private void openForSelection(Intent target) {
        try {
            // Package visibility is directional. The selected app needs to see us
            // when querying PROCESS_TEXT, not the other way around.
            if (Build.VERSION.SDK_INT >= 34) {
                startActivity(target, ActivityOptions.makeBasic().setShareIdentityEnabled(true).toBundle());
            } else {
                // Android 11–13 exposes the caller to an activity started for a result.
                // No result data from the target is used.
                startActivityForResult(target, OPEN_APP);
            }
        } catch (ActivityNotFoundException | SecurityException unavailable) {
            notifyUser(target.getData() == null
                    ? tr("无法打开所选应用，请用选区里的「分享」。",
                            "Could not open the selected app. Use the selection’s “Share”.")
                    : tr("无法打开 GitHub 项目，请用「选择应用」手动打开 GitHub。",
                            "Could not open the GitHub project. Use “Choose an app” to open GitHub manually."));
        }
    }

    @Override public Object onRetainNonConfigurationInstance() {
        return input.getText().toString();
    }

    @Override protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putString("mode", mode.name());
        out.putInt("shift", shift);
    }
}
