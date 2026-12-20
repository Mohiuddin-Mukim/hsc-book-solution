package bd.hscsolution.student.ui;

import android.content.Context;
import android.util.AttributeSet;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.TextView;

import androidx.annotation.Nullable;

import bd.hscsolution.student.R;

/** Text-first question preview; a MathJax WebView is created only for formula rows. */
public final class QuestionPreviewView extends FrameLayout {
    private TextView textView;
    private SafeMathWebView mathView;

    public QuestionPreviewView(Context context) { super(context); init(); }
    public QuestionPreviewView(Context context, @Nullable AttributeSet attrs) { super(context, attrs); init(); }

    private void init() {
        textView = new TextView(getContext());
        textView.setTextSize(14);
        textView.setTextColor(getContext().getColor(R.color.text_secondary));
        textView.setMaxLines(2);
        textView.setEllipsize(android.text.TextUtils.TruncateAt.END);
        textView.setLineSpacing(0, 1.15f);
        addView(textView, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
    }

    public void bind(String raw) {
        String value = raw == null ? "" : raw.trim();
        if (value.isBlank()) { setVisibility(View.GONE); return; }
        setVisibility(View.VISIBLE);
        if (ReaderHtml.containsMath(value)) {
            textView.setVisibility(View.GONE);
            if (mathView == null) {
                mathView = new SafeMathWebView(getContext());
                addView(mathView, new LayoutParams(LayoutParams.MATCH_PARENT, dp(66)));
            }
            mathView.setVisibility(View.VISIBLE);
            mathView.renderPreview(value, 2);
        } else {
            if (mathView != null) mathView.setVisibility(View.GONE);
            textView.setVisibility(View.VISIBLE);
            textView.setText(value.replaceAll("<[^>]*>", " ").replaceAll("\\s+", " "));
        }
    }

    public void clear() {
        if (mathView != null) {
            removeView(mathView);
            mathView.dispose();
            mathView = null;
        }
        textView.setText("");
        setVisibility(View.GONE);
    }

    private int dp(int value) { return Math.round(value * getResources().getDisplayMetrics().density); }
}
