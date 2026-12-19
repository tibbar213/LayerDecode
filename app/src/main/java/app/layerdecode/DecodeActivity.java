package app.layerdecode;

import android.app.AlertDialog;
import android.content.ClipData;
import android.content.Intent;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import app.layerdecode.core.Decoder;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/** A normal translucent Activity, owned by the caller's task. No overlay or service. */
public final class DecodeActivity extends Screen {
    static final String LOCAL = "app.layerdecode.LOCAL";
    static final String FORMAT = "app.layerdecode.FORMAT";
    private static final int PAGE_SIZE = 2400;
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private Future<?> pending;
    private int generation;
    private String source = "";
    private Decoder.Mode first = Decoder.Mode.AUTO;
    private LinearLayout sheet;
    private boolean expanded;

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
            expanded = state.getBoolean("expanded");
        }
        startDecode();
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
            }
        } catch (RuntimeException invalidIntent) {
            first = Decoder.Mode.AUTO;
        }
    }

    private void startDecode() {
        int request = ++generation;
        if (pending != null) pending.cancel(true);
        final Decoder.Mode choice = first;
        sheet.removeAllViews();
        TextView loading = label("正在识别…", 16, R.color.secondary, false);
        pad(loading, 6, 24);
        sheet.addView(loading);
        pending = worker.submit(() -> {
            Decoder.Result result = Decoder.decode(source, choice);
            runOnUiThread(() -> {
                if (request == generation && !isFinishing() && !isDestroyed()) display(result);
            });
        });
    }

    private void display(Decoder.Result result) {
        sheet.removeAllViews();
        boolean decoded = !result.steps.isEmpty();
        boolean available = !result.input.isEmpty();
        LinearLayout header = row();
        header.setPadding(0, dp(4), 0, dp(12));
        header.addView(symbol(R.drawable.mark, 0), dp(34), dp(34));
        space(header, 11);
        TextView title = label(decoded ? "解码结果" : "解码", 20, R.color.ink, true);
        if (Build.VERSION.SDK_INT >= 28) title.setAccessibilityHeading(true);
        header.addView(title, WRAP, WRAP);
        if (decoded) {
            space(header, 11);
            TextView badge = label(result.steps.size() + " 层", 12, R.color.accent, true);
            badge.setBackground(rounded(R.color.accent_tint, 10, false));
            pad(badge, 9, 4);
            header.addView(badge);
        }
        header.addView(new android.widget.Space(this), grow());
        header.addView(iconButton(R.drawable.ic_close, "关闭并返回", v -> finish()), dp(46), dp(46));
        sheet.addView(header, MATCH, WRAP);
        ScrollView scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(true);
        LinearLayout body = column();
        scroll.addView(body, MATCH, WRAP);
        sheet.addView(scroll, new LinearLayout.LayoutParams(MATCH, WRAP, 1));
        if (!result.message.isEmpty()) {
            TextView notice = label(result.message, 14, R.color.warning, false);
            notice.setBackground(rounded(R.color.warning_tint, 15, false));
            pad(notice, 15, 13);
            body.addView(notice, MATCH, WRAP);
            space(body, 12);
        }
        if (available) {
            body.addView(outputCard(result.output(), decoded), MATCH, WRAP);
            if (decoded) body.addView(history(result), MATCH, WRAP);
        }
        space(sheet, 12);
        if (available) {
            sheet.addView(actions(result.output(), decoded), MATCH, WRAP);
        } else {
            sheet.addView(button("关闭", 0, true, v -> finish()), MATCH, WRAP);
        }
    }

    private LinearLayout outputCard(String text, boolean decoded) {
        LinearLayout card = column();
        card.setBackground(rounded(R.color.result, 18, false));
        pad(card, 17, 16);
        LinearLayout bar = row();
        int end = previewEnd(text, 480, 10);
        String heading = decoded ? "结果文本" : "原文";
        if (end < text.length()) heading += "预览";
        bar.addView(label(heading, 13, R.color.accent, true), grow());
        bar.addView(label(getString(R.string.character_count, text.codePointCount(0, text.length())),
                12, R.color.secondary, false));
        card.addView(bar, MATCH, WRAP);
        space(card, 10);
        boolean blank = text.trim().isEmpty();
        TextView value = label(blank ? "（仅含空白字符）" : text.substring(0, end),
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
            card.addView(button("查看全文", R.drawable.ic_expand, false, v -> readFull("全文", text)), WRAP, WRAP);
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
        toggle.addView(label("解码过程", 14, R.color.ink, true), WRAP, WRAP);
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
            toggle.setContentDescription((expanded ? "收起" : "展开") + "解码过程，" + path);
            arrow.setRotation(expanded ? 180 : 0);
            if (expanded && list.getChildCount() == 0) {
                addStep(list, "原文", result.input);
                for (int i = 0; i < result.steps.size(); i++) {
                    Decoder.Step item = result.steps.get(i);
                    String name = (i + 1) + "  ·  " + item.name;
                    if (!item.note.isEmpty()) name += "  ·  " + item.note;
                    addStep(list, name, item.text);
                }
            }
            list.setVisibility(expanded ? View.VISIBLE : View.GONE);
        };
        toggle.setOnClickListener(v -> {
            expanded = !expanded;
            update.run();
        });
        update.run();
        return section;
    }

    private void addStep(LinearLayout list, String name, String text) {
        divider(list);
        LinearLayout line = row();
        line.setPadding(dp(3), dp(11), 0, dp(11));
        LinearLayout detail = column();
        detail.addView(label(name, 13, R.color.accent, true), MATCH, WRAP);
        space(detail, 5);
        String preview = text.substring(0, previewEnd(text, 240, 3));
        TextView val = label(preview + (text.length() > preview.length() ? "…" : ""),
                14, R.color.ink, false);
        val.setMaxLines(3);
        val.setEllipsize(TextUtils.TruncateAt.END);
        val.setTypeface(Typeface.MONOSPACE);
        detail.addView(val, MATCH, WRAP);
        detail.setOnClickListener(v -> readFull(name, text));
        detail.setBackground(touch(0, 10, false));
        line.addView(detail, grow());
        space(line, 6);
        ImageButton copy = iconButton(R.drawable.ic_copy, "复制" + name, v -> {
            if (copy(text)) {
                ImageButton b = (ImageButton) v;
                b.setImageResource(R.drawable.ic_check);
                b.postDelayed(() -> b.setImageResource(R.drawable.ic_copy), 1600);
                if (Build.VERSION.SDK_INT < 33) notifyUser("已复制");
            }
        });
        line.addView(copy, dp(46), dp(46));
        list.addView(line, MATCH, WRAP);
    }

    private LinearLayout actions(String text, boolean decoded) {
        LinearLayout bar = row();
        Button adjust = button("指定格式", 0, false, v -> chooseMode(first, choice -> {
            first = choice;
            expanded = false;
            startDecode();
        }));
        adjust.setMinimumHeight(dp(54));
        adjust.setMinHeight(dp(54));
        pad(adjust, 18, 10);
        bar.addView(adjust, WRAP, WRAP);
        space(bar, 12);
        LinearLayout copy = row();
        copy.setGravity(Gravity.CENTER);
        copy.setMinimumHeight(dp(54));
        pad(copy, 8, 10);
        copy.setBackground(touch(R.color.accent, 15, false));
        ImageView icon = symbol(R.drawable.ic_copy, R.color.on_accent);
        String normal = decoded ? "复制结果" : "复制原文";
        TextView title = label(normal, 16, R.color.on_accent, true);
        copy.addView(icon, dp(20), dp(20));
        space(copy, 9);
        copy.addView(title);
        Runnable reset = () -> {
            icon.setImageResource(R.drawable.ic_copy);
            title.setText(normal);
        };
        copy.setOnClickListener(v -> {
            if (copy(text)) {
                icon.setImageResource(R.drawable.ic_check);
                title.setText("已复制");
                v.removeCallbacks(reset);
                v.postDelayed(reset, 1600);
                if (Build.VERSION.SDK_INT < 33) v.announceForAccessibility("已复制");
            }
        });
        bar.addView(copy, grow());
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
        Button prev = button("上一页", 0, false, null);
        Button next = button("下一页", 0, false, null);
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
        AlertDialog d = dialog().setTitle(name).setView(layout).setNegativeButton("关闭", null)
                .setPositiveButton("复制全文", null).show();
        d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            if (copy(text)) {
                if (Build.VERSION.SDK_INT < 33) notifyUser("已复制全文");
                d.dismiss();
            }
        });
    }

    @Override protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putString("mode", first.name());
        out.putBoolean("expanded", expanded);
    }

    @Override protected void onDestroy() {
        generation++;
        worker.shutdownNow();
        super.onDestroy();
    }
}
