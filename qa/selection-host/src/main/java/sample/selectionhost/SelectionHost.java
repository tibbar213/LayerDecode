package sample.selectionhost;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.util.Base64;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.nio.charset.StandardCharsets;

/** A separate test app. Long press real TextView and EditText widgets for PROCESS_TEXT. */
public final class SelectionHost extends Activity {
    static final String READ = "ZThhN2EzZTdhMDgxZTY4ODkwZTU4YTlm";
    static final String EDIT = "JUU0JUJEJUEwJUU1JUE1JUJE";
    static final String BATCH = "问候：5L2g5aW9，设备：JUU4JTkzJTlEJUU3JTg5JTk5。\n缩写：UVE=";
    private EditText editable;
    private TextView report;
    private LinearLayout page;
    private String large;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR);
        ScrollView scroll = new ScrollView(this);
        scroll.setFitsSystemWindows(true);
        page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(20), dp(36), dp(20), dp(24));
        page.setFocusableInTouchMode(true);
        page.requestFocus();
        scroll.addView(page);
        setContentView(scroll);
        text("选文测试", 23);
        text("只读文本", 14);
        TextView readOnly = text(READ, 17);
        readOnly.setId(View.generateViewId());
        readOnly.setTextIsSelectable(true);
        text("可编辑文本", 14);
        editable = new EditText(this);
        editable.setId(View.generateViewId());
        editable.setText(EDIT);
        editable.setTextSize(17);
        page.addView(editable);
        report = text("尚未粘贴", 16);
        button("粘贴并核对", v -> {
            ClipData clip = getSystemService(ClipboardManager.class).getPrimaryClip();
            CharSequence value = clip == null ? "" : clip.getItemAt(0).getText();
            String s = String.valueOf(value);
            String result = s.length() > 80 ? (s.equals(large) ? "全文一致 " + s.length() : "全文不一致") : s;
            report.setText("粘贴结果「" + result + "」  " +
                    (EDIT.contentEquals(editable.getText()) ? "原文未变" : "原文变动"));
        });
        button("分享纯文本", v -> send("SGVsbG8sIOS4lueVjO%2B8gQ%3D%3D"));
        button("分享长文本", v -> {
            StringBuilder s = new StringBuilder();
            for (int i = 0; i < 1200; i++) s.append("第").append(i).append("行 👋 你好\n");
            large = s.toString();
            send(Base64.encodeToString(large.getBytes(StandardCharsets.UTF_8), Base64.NO_WRAP));
        });
        button("分享普通文本", v -> send("这是一段普通文字。"));
        button("分享超长输入", v -> send(new String(new char[66000]).replace('\0', 'A')));
        button("分享选文片段", v -> send("这是一段测试：JUU4JTkzJTlEJUU3JTg5JTk5。"));
        button("分享多种结果", v -> send("UVE="));
        button("分享批量示例", v -> send(BATCH));
        button("分享多行编码", v -> send("SGVsbG8=\r\n5L2g5aW9"));
        button("分享歧义字节", v -> send("41 42"));
        button("分享大量片段", v -> {
            StringBuilder lines = new StringBuilder();
            for (int i = 0; i < 40; i++) lines.append("SGVsbG8=\n");
            send(lines.toString());
        });
        text("批量选文 · 长按后全选", 14);
        TextView batch = text(BATCH, 17);
        batch.setId(View.generateViewId());
        batch.setTextIsSelectable(true);
    }

    private int dp(int n) { return Math.round(n * getResources().getDisplayMetrics().density); }

    private TextView text(String text, int sp) {
        TextView label = new TextView(this);
        label.setTextSize(sp);
        label.setTextColor(Color.rgb(28, 43, 43));
        label.setText(text);
        label.setPadding(0, dp(12), 0, dp(12));
        page.addView(label);
        return label;
    }

    private void button(String label, View.OnClickListener listener) {
        Button button = new Button(this);
        button.setText(label);
        button.setOnClickListener(listener);
        page.addView(button);
    }

    private void send(String value) {
        startActivity(new Intent(Intent.ACTION_SEND).setType("text/plain")
                .setPackage("app.layerdecode").putExtra(Intent.EXTRA_TEXT, value));
    }
}
