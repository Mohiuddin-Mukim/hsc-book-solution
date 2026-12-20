package bd.hscsolution.student.ui;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Color;
import android.util.AttributeSet;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.webkit.WebSettings;
import android.os.Handler;
import android.os.Looper;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import bd.hscsolution.student.R;

public final class SafeMathWebView extends WebView {
    private static final String MATHJAX = "file:///android_asset/mathjax/tex-chtml.js";
    private boolean disposed;
    private boolean previewMode;
    private int previewLines = 4;

    public SafeMathWebView(@NonNull Context c) { super(c); init(); }
    public SafeMathWebView(@NonNull Context c, @Nullable AttributeSet a) { super(c, a); init(); }

    @SuppressLint("SetJavaScriptEnabled")
    private void init() {
        setBackgroundColor(Color.TRANSPARENT);
        setVerticalScrollBarEnabled(false);
        setHorizontalScrollBarEnabled(false);
        WebSettings settings = getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(false);
        settings.setAllowFileAccess(true);
        settings.setAllowContentAccess(false);
        settings.setAllowFileAccessFromFileURLs(false);
        settings.setAllowUniversalAccessFromFileURLs(false);
        settings.setBuiltInZoomControls(false);
        settings.setDisplayZoomControls(false);
        setWebChromeClient(new WebChromeClient());
        setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                return true;
            }

            @Override public void onPageFinished(WebView view, String url) {
                super.onPageFinished(view, url);
                if (disposed) return;
                new Handler(Looper.getMainLooper()).postDelayed(() ->
                        view.evaluateJavascript("(function(){var e=document.getElementById('content');"
                                + "if(!e)return 24;var h=e.getBoundingClientRect().height||e.scrollHeight;"
                                + (previewMode ? "h=Math.min(h," + (previewLines * 25) + ");" : "")
                                + "return Math.ceil(Math.max(24,h+4));})()", value -> {
                            if (disposed || value == null) return;
                            try {
                                int cssPx = Integer.parseInt(value.replaceAll("[^0-9]", ""));
                                int maxCssPx = previewMode ? previewLines * 25 : 1800;
                                int minCssPx = previewMode ? 34 : 120;
                                int heightPx = Math.round(Math.max(minCssPx, Math.min(maxCssPx, cssPx))
                                        * getResources().getDisplayMetrics().density);
                                if (getLayoutParams() != null && getLayoutParams().height != heightPx) {
                                    getLayoutParams().height = heightPx;
                                    requestLayout();
                                }
                            } catch (Exception ignored) { }
                        }), 500);
            }
        });
    }

    public void render(String text) {
        renderInternal(text, false, 0);
    }

    /** Compact, MathJax-rendered preview for RecyclerView rows. */
    public void renderPreview(String text, int maxLines) {
        renderInternal(text, true, Math.max(1, Math.min(maxLines, 6)));
    }

    private void renderInternal(String text, boolean preview, int lines) {
        if (disposed) return;
        previewMode = preview;
        previewLines = lines;
        String safe = ReaderHtml.escapeAndFormat(text == null ? "" : text);
        String hex = String.format("#%06X", 0xFFFFFF & getContext().getColor(R.color.text_primary));
        int fontSize = preview ? 15 : 17;
        String previewCss = preview
                ? "#content{display:-webkit-box;-webkit-box-orient:vertical;-webkit-line-clamp:" + lines
                    + ";overflow:hidden;max-height:calc(1.5em * " + lines + ");}"
                : "";
        String bodyOverflow = preview ? "hidden" : "auto";
        String html = "<!doctype html><html><head>"
                + "<meta name='viewport' content='width=device-width, initial-scale=1, maximum-scale=1'>"
                + "<script>window.MathJax={startup:{typeset:false},tex:{inlineMath:[['$','$'],['\\\\(','\\\\)']],displayMath:[['$$','$$'],['\\\\[','\\\\]']],processEscapes:true},svg:{fontCache:'global'}};</script>"
                + "<script src='" + MATHJAX + "'></script>"
                + "<style>html,body{margin:0;padding:0;background:transparent}"
                + "body{overflow-x:" + bodyOverflow + ";overflow-y:hidden;font-family:sans-serif;color:" + hex + ";font-size:" + fontSize + "px;line-height:1.5;word-wrap:break-word}"
                + "#content{padding:1px 2px 2px}.math{overflow-x:auto}mjx-container{max-width:100%;}"
                + "mjx-container[display='true']{overflow-x:auto;overflow-y:hidden;}"
                + previewCss + "</style></head><body><div id='content'>" + safe + "</div>"
                + "<script>if(window.MathJax&&MathJax.startup){MathJax.startup.promise.then(function(){return MathJax.typesetPromise?MathJax.typesetPromise():null;});}</script>"
                + "</body></html>";
        loadDataWithBaseURL("file:///android_asset/mathjax/", html, "text/html", "UTF-8", null);
    }

    /** Explicit cleanup from the owning Fragment/Adapter, not on RecyclerView detach. */
    public void dispose() {
        if (disposed) return;
        disposed = true;
        stopLoading();
        setWebChromeClient(null);
        setWebViewClient(null);
        removeAllViews();
        destroy();
    }
}
