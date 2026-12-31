package app.layerdecode;

import android.app.AlertDialog;
import android.content.ClipData;
import android.content.Intent;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.ContextThemeWrapper;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;

import app.layerdecode.core.Decoder;
import app.layerdecode.core.Selection;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/** A normal translucent Activity, owned by the caller's task. No overlay or service. */
public final class DecodeActivity extends Screen {
    static final String LOCAL = "app.layerdecode.LOCAL";
    static final String FORMAT = "app.layerdecode.FORMAT";
    static final String SHIFT = "app.layerdecode.SHIFT";
    private static final int PAGE_SIZE = 2400;
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private Future<?> pending;
    private int generation;
    private String source = "";
    private Decoder.Mode first = Decoder.Mode.AUTO;
    private int shift;
    private boolean aiEnabled;
    private boolean inForeground;
    private LinearLayout sheet;
    private boolean expanded;
    private Selection selection;
    private int[] selected = new int[0];
    private boolean[] open = new boolean[0];

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        // Even for an editable selection the host must never replace or delete it.
        setResult(RESULT_CANCELED);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        getWindow().setDimAmount(0.40f);
        FrameLayout root = new FrameLayout(this);
        root.setOnClickListener(v -> finish());
        root.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        sheet = column();
        sheet.setClickable(true);
        sheet.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        sheet.setPadding(dp(20), dp(10), dp(20), dp(16));
        GradientDrawable bg = rounded(R.color.surface, 28, false);
        float radius = dp(28);
        bg.setCornerRadii(new float[]{radius, radius, radius, radius, 0, 0, 0, 0});
        sheet.setBackground(bg);
        int width = getResources().getConfiguration().screenWidthDp > 600 ? dp(560) : MATCH;
        root.addView(sheet, new FrameLayout.LayoutParams(width, WRAP, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL));
        setContentView(root);
        fitWindow(root, sheet);
        readIntent(getIntent());
        if (state != null) {
            first = Decoder.Mode.valueOf(state.getString("mode", "AUTO"));
            shift = state.getInt("shift");
            expanded = state.getBoolean("expanded");
            int[] previous = state.getIntArray("selected");
            boolean[] visible = state.getBooleanArray("open");
            if (previous != null) selected = previous;
            if (visible != null) open = visible;
        }
        aiEnabled = AiStore.enabled(this);
        startDecode();
    }

    @Override protected void onResume() {
        super.onResume();
        inForeground = true;
        boolean enabled = AiStore.enabled(this);
        if (aiEnabled != enabled) {
            aiEnabled = enabled;
            if (selection != null) display(selection);
        }
    }

    @Override protected void onPause() {
        inForeground = false;
        super.onPause();
    }

    private void readIntent(Intent intent) {
        try {
            String action = intent.getAction();
            CharSequence raw;
            if (Intent.ACTION_PROCESS_TEXT.equals(action)) {
                raw = intent.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT);
            } else if (Intent.ACTION_SEND.equals(action) || LOCAL.equals(action)) {
                raw = intent.getCharSequenceExtra(Intent.EXTRA_TEXT);
                if (raw == null) {
                    ClipData clip = intent.getClipData();
                    if (clip != null && clip.getItemCount() > 0) raw = clip.getItemAt(0).getText();
                }
            } else return;
            // Drop spans, links, and any behavior supplied by the other application.
            if (raw != null) source = raw.toString();
            if (LOCAL.equals(action)) {
                String requested = intent.getStringExtra(FORMAT);
                if (requested != null) first = Decoder.Mode.valueOf(requested);
                if (first == Decoder.Mode.CAESAR) shift = intent.getIntExtra(SHIFT, 0);
            }
        } catch (RuntimeException invalidIntent) {
            first = Decoder.Mode.AUTO;
        }
    }

    private void startDecode() {
        int request = ++generation;
        if (pending != null) pending.cancel(true);
        final Decoder.Mode choice = first;
        final int amount = shift;
        selection = null;
        sheet.removeAllViews();
        TextView loading = label(tr("正在识别…", "Recognizing…"), 16, R.color.secondary, false);
        pad(loading, 6, 24);
        sheet.addView(loading);
        pending = worker.submit(() -> {
            Selection result = Selection.analyze(source, choice, amount);
            runOnUiThread(() -> {
                if (request == generation && !isFinishing() && !isDestroyed()) display(result);
            });
        });
    }

    private void display(Selection model) {
        sheet.removeAllViews();
        selection = model;
        int count = model.items.size();
        if (selected.length != count) selected = new int[count];
        if (open.length != count) open = new boolean[count];
        Decoder.Result result = current(0);
        boolean batch = count > 1;
        int alternatives = model.items.get(0).choices.size();
        boolean decoded = !result.steps.isEmpty();
        boolean available = !result.input.isEmpty();
        LinearLayout header = row();
        header.setPadding(0, dp(4), 0, dp(12));
        header.addView(symbol(R.drawable.mark, 0), dp(34), dp(34));
        space(header, 11);
        String heading = batch ? tr("批量解码", "Batch decode")
                : alternatives > 1 ? tr("选择结果", "Choose a result")
                : decoded ? tr("解码结果", "Decoded result") : tr("解码", "Decode");
        TextView title = label(heading, 20, R.color.ink, true);
        if (Build.VERSION.SDK_INT >= 28) title.setAccessibilityHeading(true);
        header.addView(title, WRAP, WRAP);
        if (decoded) {
            space(header, 11);
            String info = batch ? count + tr(" 段", " fragments")
                    : alternatives > 1 ? alternatives + tr(" 种", " choices")
                    : result.steps.size() + tr(" 层", result.steps.size() == 1 ? " layer" : " layers");
            TextView badge = label(info, 12, R.color.accent, true);
            badge.setBackground(rounded(R.color.accent_tint, 10, false));
            pad(badge, 9, 4);
            header.addView(badge);
        }
        header.addView(new android.widget.Space(this), grow());
        header.addView(iconButton(R.drawable.ic_close, tr("关闭并返回", "Close and return"),
                v -> finish()), dp(46), dp(46));
        sheet.addView(header, MATCH, WRAP);
        ScrollView scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(true);
        LinearLayout body = column();
        scroll.addView(body, MATCH, WRAP);
        sheet.addView(scroll, new LinearLayout.LayoutParams(MATCH, WRAP, 1));
        if (!model.notice.isEmpty()) warning(body, model.notice);
        if (model.extracted) {
            LinearLayout bar = row();
            bar.addView(label(batch ? tr("按选文顺序排列", "In selection order")
                    : tr("已提取编码片段", "Encoded fragments found"), 14, R.color.secondary, false), grow());
            Button original = button(tr("查看选文", "View selection"), 0, false,
                    v -> readFull(tr("完整选文", "Full selection"), model.original));
            original.setBackground(touch(0, 12, false));
            pad(original, 7, 6);
            bar.addView(original, WRAP, WRAP);
            body.addView(bar, MATCH, WRAP);
            space(body, 7);
        }
        if (available) {
            if (model.extracted && aiEnabled) addTools(body, true);
            for (int i = 0; i < count; i++) {
                if (i > 0) space(body, 10);
                LinearLayout block = column();
                body.addView(block, MATCH, WRAP);
                renderItem(block, i);
            }
            if (!model.extracted && (!decoded || aiEnabled)) addTools(body, decoded);
        } else {
            warning(body, result.message);
        }
        space(sheet, 12);
        if (available) {
            sheet.addView(actions(decoded, batch), MATCH, WRAP);
        } else {
            sheet.addView(button(tr("关闭", "Close"), 0, true, v -> finish()), MATCH, WRAP);
        }
    }

    private Decoder.Result current(int index) {
        return selection.items.get(index).choice(selected[index]);
    }

    private void warning(LinearLayout parent, String message) {
        TextView notice = label(message, 14, R.color.warning, false);
        notice.setBackground(rounded(R.color.warning_tint, 15, false));
        pad(notice, 15, 13);
        parent.addView(notice, MATCH, WRAP);
        space(parent, 12);
    }

    /** Only rebuild the item that changed. All other choices and the list's scroll position survive. */
    private void renderItem(LinearLayout block, int index) {
        block.removeAllViews();
        Decoder.Result result = current(index);
        boolean batch = selection.items.size() > 1;
        boolean hasChoices = selection.items.get(index).choices.size() > 1;
        if (!result.message.isEmpty()) warning(block, result.message);
        if (batch) {
            block.setBackground(rounded(R.color.surface, 18, true));
            pad(block, 10, 8);
            block.addView(batchRow(block, index, result, hasChoices), MATCH, WRAP);
            if (!open[index]) return;
            space(block, 8);
        }
        if (hasChoices) {
            addChoices(block, index);
        } else if (!batch) {
            block.addView(outputCard(result.output(), !result.steps.isEmpty()), MATCH, WRAP);
        }
        if (batch) {
            space(block, 5);
            addHistory(block, result);
        } else if (!result.steps.isEmpty()) {
            block.addView(history(result), MATCH, WRAP);
        }
    }

    private LinearLayout batchRow(LinearLayout block, int index, Decoder.Result result, boolean hasChoices) {
        LinearLayout line = row();
        LinearLayout toggle = row();
        toggle.setBackground(touch(0, 11, false));
        pad(toggle, 3, 5);
        TextView number = label(Integer.toString(index + 1), 14, R.color.accent, true);
        number.setGravity(Gravity.CENTER);
        number.setBackground(rounded(R.color.accent_tint, 10, false));
        toggle.addView(number, dp(32), dp(32));
        space(toggle, 10);
        LinearLayout text = column();
        String value = result.output();
        int end = previewEnd(value, 96, 2);
        TextView preview = label(visible(value, end), 17, R.color.ink, true);
        preview.setMaxLines(2);
        preview.setEllipsize(TextUtils.TruncateAt.END);
        text.addView(preview, MATCH, WRAP);
        space(text, 4);
        String status = hasChoices ? selection.items.get(index).choices.size()
                + tr(" 种结果  ·  ", " choices ·  ") : "";
        TextView path = label(status + result.path(), 12, R.color.secondary, false);
        path.setMaxLines(1);
        path.setEllipsize(TextUtils.TruncateAt.END);
        text.addView(path, MATCH, WRAP);
        toggle.addView(text, grow());
        ImageView arrow = symbol(R.drawable.ic_down, R.color.secondary);
        arrow.setRotation(open[index] ? 180 : 0);
        toggle.addView(arrow, dp(18), dp(18));
        toggle.setContentDescription((open[index] ? tr("收起", "Collapse")
                : tr("展开", "Expand")) + tr("第 ", " fragment ") + (index + 1)
                + tr(" 段，", ": ") + preview.getText() + ", " + path.getText());
        toggle.setOnClickListener(v -> {
            open[index] = !open[index];
            renderItem(block, index);
        });
        line.addView(toggle, grow());
        line.addView(copyIcon(tr("第 ", "Fragment ") + (index + 1), value), dp(46), dp(46));
        return line;
    }

    private void addChoices(LinearLayout block, int index) {
        List<Decoder.Result> choices = selection.items.get(index).choices;
        for (int i = 0; i < choices.size(); i++) {
            boolean checked = selected[index] == i;
            Decoder.Result option = choices.get(i);
            String value = option.output();
            int end = previewEnd(value, checked ? 360 : 96, checked ? 7 : 2);
            if (i != 0) space(block, 8);
            LinearLayout item = row();
            item.setSelected(checked);
            item.setBackground(checked ? rounded(R.color.accent_tint, 15, false)
                    : touch(R.color.surface, 15, true));
            pad(item, 14, 12);
            ImageView check = symbol(R.drawable.ic_check, checked ? R.color.on_accent : R.color.surface);
            check.setBackground(rounded(checked ? R.color.accent : R.color.surface, 12, !checked));
            pad(check, 3, 3);
            item.addView(check, dp(22), dp(22));
            space(item, 12);
            LinearLayout detail = column();
            TextView preview = label(visible(value, end), checked ? 20 : 17, R.color.ink, checked);
            if (!checked) {
                preview.setMaxLines(2);
                preview.setEllipsize(TextUtils.TruncateAt.END);
            } else {
                preview.setTextIsSelectable(true);
                if (Build.VERSION.SDK_INT >= 26) preview.setTextClassifier(android.view.textclassifier.TextClassifier.NO_OP);
            }
            detail.addView(preview, MATCH, WRAP);
            space(detail, 4);
            TextView path = label(option.path(), 13, checked ? R.color.accent : R.color.secondary, false);
            detail.addView(path, MATCH, WRAP);
            item.addView(detail, grow());
            if (!checked) {
                final int position = i;
                item.setContentDescription(tr("选择结果 ", "Choice ") + (i + 1) + ", "
                        + preview.getText() + ", " + option.path());
                item.setOnClickListener(v -> {
                    selected[index] = position;
                    renderItem(block, index);
                });
            }
            block.addView(item, MATCH, WRAP);
            if (checked && end < value.length()) {
                space(block, 6);
                block.addView(button(tr("查看全文", "View full text"), R.drawable.ic_expand, false,
                        v -> readFull(tr("全文", "Full text"), value)), WRAP, WRAP);
            }
        }
    }

    private static String visible(String text, int end) {
        if (text.trim().isEmpty()) return Decoder.text("（仅含空白字符）", "(whitespace only)");
        return text.substring(0, end) + (end < text.length() ? "…" : "");
    }

    private LinearLayout outputCard(String text, boolean decoded) {
        LinearLayout card = column();
        card.setBackground(rounded(R.color.result, 18, false));
        pad(card, 17, 16);
        LinearLayout bar = row();
        int end = previewEnd(text, 480, 10);
        String heading = decoded ? tr("结果文本", "Result") : tr("原文", "Original");
        if (end < text.length()) heading += tr("预览", " preview");
        bar.addView(label(heading, 13, R.color.accent, true), grow());
        bar.addView(label(characterCount(text.codePointCount(0, text.length())),
                12, R.color.secondary, false));
        card.addView(bar, MATCH, WRAP);
        space(card, 10);
        boolean blank = text.trim().isEmpty();
        TextView value = label(blank ? tr("（仅含空白字符）", "(whitespace only)") : text.substring(0, end),
                text.length() <= 100 ? 21 : 16, R.color.ink, false);
        value.setTextIsSelectable(!blank);
        if (Build.VERSION.SDK_INT >= 26) value.setTextClassifier(android.view.textclassifier.TextClassifier.NO_OP);
        value.setLineSpacing(dp(5), 1f);
        if (Build.VERSION.SDK_INT >= 29) {
            value.setBreakStrategy(android.graphics.text.LineBreaker.BREAK_STRATEGY_SIMPLE);
        }
        card.addView(value, MATCH, WRAP);
        if (end < text.length()) {
            space(card, 10);
            card.addView(button(tr("查看全文", "View full text"), R.drawable.ic_expand, false,
                    v -> readFull(tr("全文", "Full text"), text)), WRAP, WRAP);
        }
        return card;
    }

    private LinearLayout history(Decoder.Result result) {
        LinearLayout section = column();
        space(section, 6);
        LinearLayout toggle = row();
        toggle.setPadding(dp(2), dp(13), dp(4), dp(13));
        toggle.setMinimumHeight(dp(52));
        toggle.setBackground(touch(0, 12, false));
        toggle.addView(symbol(R.drawable.ic_layers, R.color.secondary), dp(19), dp(19));
        space(toggle, 8);
        toggle.addView(label(tr("解码过程", "Decoding steps"), 14, R.color.ink, true), WRAP, WRAP);
        space(toggle, 12);
        StringBuilder path = new StringBuilder();
        for (Decoder.Step step : result.steps) {
            if (path.length() != 0) path.append(" → ");
            path.append(step.name);
            if (!step.note.isEmpty()) path.append(" · ").append(step.note);
        }
        TextView summary = label(path.toString(), 13, R.color.secondary, false);
        summary.setGravity(Gravity.END);
        summary.setMaxLines(2);
        summary.setEllipsize(TextUtils.TruncateAt.END);
        toggle.addView(summary, grow());
        space(toggle, 7);
        ImageView arrow = symbol(R.drawable.ic_down, R.color.secondary);
        toggle.addView(arrow, dp(18), dp(18));
        section.addView(toggle, MATCH, WRAP);
        LinearLayout list = column();
        section.addView(list, MATCH, WRAP);
        Runnable update = () -> {
            toggle.setContentDescription((expanded ? tr("收起", "Collapse")
                    : tr("展开", "Expand")) + tr("解码过程，", " decoding steps, ") + path);
            arrow.setRotation(expanded ? 180 : 0);
            if (expanded && list.getChildCount() == 0) addHistory(list, result);
            list.setVisibility(expanded ? View.VISIBLE : View.GONE);
        };
        toggle.setOnClickListener(v -> {
            expanded = !expanded;
            update.run();
        });
        update.run();
        return section;
    }

    private void addHistory(LinearLayout list, Decoder.Result result) {
        addStep(list, selection.extracted ? tr("原文片段", "Original fragment")
                : tr("原文", "Original"), result.input);
        for (int i = 0; i < result.steps.size(); i++) {
            Decoder.Step item = result.steps.get(i);
            String name = (i + 1) + "  ·  " + item.name;
            if (!item.note.isEmpty()) name += "  ·  " + item.note;
            addStep(list, name, item.text);
        }
    }

    private void addStep(LinearLayout list, String name, String text) {
        divider(list);
        LinearLayout line = row();
        line.setPadding(dp(3), dp(11), 0, dp(11));
        LinearLayout detail = column();
        detail.addView(label(name, 13, R.color.accent, true), MATCH, WRAP);
        space(detail, 5);
        TextView val = label(visible(text, previewEnd(text, 240, 3)), 14, R.color.ink, false);
        val.setMaxLines(3);
        val.setEllipsize(TextUtils.TruncateAt.END);
        val.setTypeface(Typeface.MONOSPACE);
        detail.addView(val, MATCH, WRAP);
        detail.setOnClickListener(v -> readFull(name, text));
        detail.setBackground(touch(0, 10, false));
        line.addView(detail, grow());
        space(line, 6);
            line.addView(copyIcon(name, text), dp(46), dp(46));
        list.addView(line, MATCH, WRAP);
    }

    private ImageButton copyIcon(String name, String text) {
        return iconButton(R.drawable.ic_copy, tr("复制", "Copy") + name, v -> {
            if (copy(text)) {
                ImageButton b = (ImageButton) v;
                b.setImageResource(R.drawable.ic_check);
                b.postDelayed(() -> b.setImageResource(R.drawable.ic_copy), 1600);
                if (Build.VERSION.SDK_INT < 33) notifyUser(tr("已复制", "Copied"));
            }
        });
    }

    private void setFormat(Decoder.Mode choice, int amount) {
        first = choice;
        shift = amount;
        expanded = false;
        selected = new int[0];
        open = new boolean[0];
    }

    private void changeFormat(Decoder.Mode choice, int amount) {
        setFormat(choice, amount);
        startDecode();
    }

    private void addTools(LinearLayout body, boolean decoded) {
        LinearLayout tools = row();
        if (!decoded) {
            space(body, 12);
            tools.addView(button(tr("凯撒密码", "Caesar cipher"), 0, false,
                    v -> requestShift(this::changeFormat)), grow());
            space(tools, 10);
        }
        String title = !aiEnabled ? tr("AI 设置", "AI settings")
                : decoded ? tr("AI 识别完整选文", "Ask AI about the full selection") : tr("AI 识别", "Ask AI");
        Button ai = button(title, R.drawable.ic_ai, false, v -> {
            AiConfig config = AiStore.config(this);
            if (config == null || !AiStore.enabled(this)) openAiSettings();
            else confirmAi(config);
        });
        if (decoded) ai.setBackground(touch(0, 12, false));
        tools.addView(ai, grow());
        body.addView(tools, MATCH, WRAP);
    }

    private void openAiSettings() {
        startActivity(new Intent(this, AiSettingsActivity.class));
    }

    private void confirmAi(AiConfig config) {
        ScrollView scroll = new ScrollView(this);
        LinearLayout panel = column();
        pad(panel, 22, 12);
        scroll.addView(panel, MATCH, WRAP);
        LinearLayout provider = row();
        provider.addView(label(config.endpoint + "\n" + config.model, 14, R.color.accent, true), grow());
        AlertDialog confirm = dialog().setTitle(tr("AI 识别格式", "Suggest a format")).setView(scroll)
                .setNegativeButton(tr("取消", "Cancel"), null)
                .setPositiveButton(tr("发送特征", "Send features"), null).create();
        provider.addView(iconButton(R.drawable.ic_tune, tr("AI 设置", "AI settings"), v -> {
            confirm.dismiss();
            openAiSettings();
        }), dp(46), dp(46));
        panel.addView(provider, MATCH, WRAP);
        space(panel, 12);
        panel.addView(label(tr("仅发送整段选文的长度、字符类型等特征，请 AI 建议第一层编码。短文本的特征可能透露内容。服务商可能收费。",
                "Send length and character types for the full selection to suggest a first format. Features may reveal details of short text. Fees may apply."),
                15, R.color.ink, false));
        space(panel, 14);
        TextView sourceLabel = label(tr("文字来源（可选）", "Source (optional)"), 14, R.color.secondary, true);
        panel.addView(sourceLabel);
        FormatHints.Source[] sources = FormatHints.Source.values();
        String[] names = new String[sources.length];
        for (int i = 0; i < names.length; i++) names[i] = sources[i].label();
        ContextThemeWrapper theme = new ContextThemeWrapper(this, light()
                ? android.R.style.Theme_Material_Light : android.R.style.Theme_Material);
        Spinner from = new Spinner(theme);
        from.setId(View.generateViewId());
        sourceLabel.setLabelFor(from.getId());
        ArrayAdapter<String> adapter = new ArrayAdapter<>(theme, android.R.layout.simple_spinner_item, names);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        from.setAdapter(adapter);
        panel.addView(from, MATCH, dp(48));
        TextView details = label(FormatHints.from(source, sources[0]).features, 13, R.color.secondary, false);
        details.setTypeface(Typeface.MONOSPACE);
        details.setVisibility(View.GONE);
        details.setBackground(rounded(R.color.canvas, 10, false));
        pad(details, 10, 9);
        from.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(android.widget.AdapterView<?> parent, View view, int index, long id) {
                details.setText(FormatHints.from(source, sources[index]).features);
            }
            @Override public void onNothingSelected(android.widget.AdapterView<?> parent) {}
        });
        Button preview = button(tr("查看发送的特征", "Preview features"), 0, false, v -> {
            boolean show = details.getVisibility() != View.VISIBLE;
            details.setVisibility(show ? View.VISIBLE : View.GONE);
            ((Button) v).setText(show ? tr("收起特征", "Hide features") : tr("查看发送的特征", "Preview features"));
        });
        preview.setBackground(touch(0, 12, false));
        panel.addView(preview, MATCH, WRAP);
        panel.addView(details, MATCH, WRAP);
        confirm.show();
        confirm.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            int index = Math.max(0, from.getSelectedItemPosition());
            confirm.dismiss();
            aiRequest().recognize(config, FormatHints.from(source, sources[index]), this::previewSuggestion);
        });
    }

    private void previewSuggestion(Decoder.Mode mode) {
        if (mode == null) {
            dialog().setTitle(tr("没有格式建议", "No format suggestion"))
                    .setMessage(tr("AI 无法从格式特征判断编码。可以手动指定格式。",
                            "AI could not determine the encoding from the features. You can choose a format manually."))
                    .setPositiveButton(tr("知道了", "OK"), null).show();
            return;
        }
        int request = ++generation;
        pending = worker.submit(() -> {
            Selection local = Selection.analyze(source, mode);
            Decoder.Result result = local.items.get(0).choice(0);
            runOnUiThread(() -> {
                if (request != generation || isFinishing() || isDestroyed() || !inForeground) return;
                AlertDialog.Builder prompt = dialog().setTitle(tr("AI 建议 · ", "AI suggests · ") + mode.title());
                if (result.steps.isEmpty()) {
                    prompt.setMessage(tr("本机按该格式未得到可读文本，已保留原结果。",
                            "No readable text in that format. Your result is unchanged."))
                            .setPositiveButton(tr("知道了", "OK"), null).show();
                    return;
                }
                prompt.setMessage(tr("本地解码预览\n\n", "Local decoding preview\n\n")
                                + visible(result.output(), previewEnd(result.output(), 320, 6)))
                        .setNegativeButton(tr("取消", "Cancel"), null)
                        .setPositiveButton(tr("采用结果", "Use result"), (d, i) -> {
                            setFormat(mode, 0);
                            display(local);
                        }).show();
            });
        });
    }

    private LinearLayout actions(boolean decoded, boolean batch) {
        LinearLayout bar = row();
        Button adjust = button(tr("指定格式", "Choose format"), 0, false,
                v -> chooseMode(first, this::changeFormat));
        adjust.setMinimumHeight(dp(54));
        adjust.setMinHeight(dp(54));
        pad(adjust, 13, 10);
        bar.addView(adjust, WRAP, WRAP);
        space(bar, 12);
        String action = batch ? tr("复制全部并返回", "Copy all and return")
                : decoded ? tr("复制并返回", "Copy and return")
                : tr("复制原文并返回", "Copy original and return");
        Button done = button(action, 0, true, v -> {
            if (!copy(selection.copyText(selected))) return;
            if (Build.VERSION.SDK_INT < 33) notifyUser(tr("已复制", "Copied"));
            finish();
        });
        pad(done, 7, 9);
        bar.addView(done, grow());
        return bar;
    }

    private static int previewEnd(String text, int max, int lines) {
        int end = Math.min(max, text.length());
        for (int i = 0; i < end; i++) if (text.charAt(i) == '\n' && --lines == 0) return i;
        if (end < text.length() && end > 0 && Character.isHighSurrogate(text.charAt(end - 1))) end--;
        return end;
    }

    /** Bounded pages avoid shaping a whole multi-kilobyte line on the main thread. */
    private void readFull(String name, String text) {
        List<Integer> pages = new ArrayList<>();
        for (int i = 0; i < text.length();) {
            pages.add(i);
            i = Math.min(i + PAGE_SIZE, text.length());
            if (i < text.length()) {
                int lineEnd = text.lastIndexOf('\n', i - 1);
                if (lineEnd >= i - 200) i = lineEnd + 1;
                if (Character.isHighSurrogate(text.charAt(i - 1))) i--;
            }
        }
        pages.add(text.length());
        int count = pages.size() - 1;
        LinearLayout layout = column();
        pad(layout, 22, 10);
        ScrollView scroll = new ScrollView(this);
        TextView value = label("", 16, R.color.ink, false);
        value.setTextIsSelectable(true);
        if (Build.VERSION.SDK_INT >= 26) value.setTextClassifier(android.view.textclassifier.TextClassifier.NO_OP);
        scroll.addView(value, MATCH, WRAP);
        layout.addView(scroll, new LinearLayout.LayoutParams(MATCH, WRAP, 1));
        LinearLayout navigation = row();
        navigation.setGravity(Gravity.CENTER);
        Button prev = button(tr("上一页", "Previous"), 0, false, null);
        Button next = button(tr("下一页", "Next"), 0, false, null);
        TextView position = label("", 14, R.color.secondary, false);
        position.setGravity(Gravity.CENTER);
        navigation.addView(prev);
        navigation.addView(position, grow());
        navigation.addView(next);
        if (count > 1) {
            space(layout, 12);
            layout.addView(navigation, MATCH, WRAP);
        }
        int[] page = {0};
        Runnable update = () -> {
            int i = page[0];
            value.setText(text.substring(pages.get(i), pages.get(i + 1)));
            scroll.scrollTo(0, 0);
            position.setText(getString(R.string.page_number, i + 1, count));
            prev.setEnabled(i > 0);
            next.setEnabled(i + 1 < count);
            prev.setAlpha(i > 0 ? 1 : 0.4f);
            next.setAlpha(i + 1 < count ? 1 : 0.4f);
        };
        prev.setOnClickListener(v -> { page[0]--; update.run(); });
        next.setOnClickListener(v -> { page[0]++; update.run(); });
        update.run();
        AlertDialog d = dialog().setTitle(name).setView(layout)
                .setNegativeButton(tr("关闭", "Close"), null)
                .setPositiveButton(tr("复制全文", "Copy full text"), null).show();
        d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            if (copy(text)) {
                if (Build.VERSION.SDK_INT < 33) notifyUser(tr("已复制全文", "Copied full text"));
                d.dismiss();
            }
        });
    }

    @Override protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putString("mode", first.name());
        out.putInt("shift", shift);
        out.putBoolean("expanded", expanded);
        out.putIntArray("selected", selected);
        out.putBooleanArray("open", open);
    }

    @Override protected void onDestroy() {
        generation++;
        worker.shutdownNow();
        super.onDestroy();
    }
}
