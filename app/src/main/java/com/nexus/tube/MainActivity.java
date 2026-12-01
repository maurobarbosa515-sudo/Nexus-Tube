package com.nexus.tube;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.PictureInPictureParams;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Message;
import android.util.Rational;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.webkit.CookieManager;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;
import java.io.ByteArrayInputStream;

public final class MainActivity extends Activity {
    private static final String HOME = "https://m.youtube.com/";
    private static final String THEME_SCRIPT = """
        (() => {
          if (window.__nexusTheme) return;
          window.__nexusTheme = true;
          const style = document.createElement('style');
          style.textContent = 'html[dark],html[dark] body,html[dark] ytm-app {background-color:#000!important;}'
            + 'html[dark] {--yt-spec-base-background:#000;--yt-spec-raised-background:#101010;}'
            + 'ytm-promoted-sparkles-web-renderer,ytm-promoted-video-renderer,ytm-ad-slot-renderer,ytm-display-ad-renderer {display:none!important;}';
          (document.head || document.documentElement).appendChild(style);
          let scheduled = false;
          const skip = () => {
            scheduled = false;
            const b = document.querySelector('.ytp-ad-skip-button, .ytp-ad-skip-button-modern, .ytp-skip-ad-button');
            if (b && !b.disabled && b.getClientRects().length) b.click();
          };
          new MutationObserver(() => {
            if (!scheduled) { scheduled = true; requestAnimationFrame(skip); }
          }).observe(document.documentElement,{childList:true,subtree:true});
          skip();
        })()
        """;
    private FrameLayout root;
    private WebView web;
    private ProgressBar progress;
    private LinearLayout errorPanel;
    private View fullScreen;
    private WebChromeClient.CustomViewCallback fullScreenCallback;
    private String lastUrl = HOME;
    private boolean failed;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(Color.BLACK);
        getWindow().setNavigationBarColor(Color.BLACK);
        root = new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);
        web = new WebView(this);
        web.setBackgroundColor(Color.BLACK);
        root.addView(web, new FrameLayout.LayoutParams(-1,-1));
        progress = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        progress.setMax(100);
        root.addView(progress, new FrameLayout.LayoutParams(-1,dp(2),Gravity.TOP));
        setupErrorPanel();
        setContentView(root);

        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(false);
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        s.setSafeBrowsingEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(true);
        s.setSupportMultipleWindows(false);
        s.setJavaScriptCanOpenWindowsAutomatically(false);
        if (Build.VERSION.SDK_INT >= 33) s.setAlgorithmicDarkeningAllowed(true);
        CookieManager cookies = CookieManager.getInstance();
        cookies.setAcceptCookie(true);
        cookies.setAcceptThirdPartyCookies(web,false);
        if (cookies.getCookie(HOME) == null) {
            cookies.setCookie("https://www.youtube.com", "PREF=f6=400; Domain=.youtube.com; Path=/; Secure; SameSite=Lax");
        }
        web.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                if (!request.isForMainFrame()) return false;
                Uri u = request.getUrl();
                if ("https".equalsIgnoreCase(u.getScheme()) && DomainPolicy.youtube(u.getHost())) return false;
                if ("https".equalsIgnoreCase(u.getScheme()) && DomainPolicy.within(u.getHost(),"accounts.google.com")) {
                    new AlertDialog.Builder(MainActivity.this)
                        .setMessage(R.string.login_notice)
                        .setNegativeButton(R.string.cancel,null)
                        .setPositiveButton(R.string.continue_browser,(d,w)->openExternal(u)).show();
                    return true;
                }
                if ("https".equalsIgnoreCase(u.getScheme()) || "http".equalsIgnoreCase(u.getScheme())) openExternal(u);
                return true;
            }
            @Override public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
                if (!request.isForMainFrame() && DomainPolicy.ad(request.getUrl().getHost()))
                    return new WebResourceResponse("text/plain","UTF-8",new ByteArrayInputStream(new byte[0]));
                return null;
            }
            @Override public void onPageStarted(WebView view,String url,android.graphics.Bitmap icon) {
                failed=false; errorPanel.setVisibility(View.GONE); progress.setVisibility(View.VISIBLE);
                Uri u=Uri.parse(url);
                if (DomainPolicy.youtube(u.getHost())) lastUrl=url;
            }
            @Override public void onPageFinished(WebView view,String url) {
                progress.setVisibility(View.GONE);
                if (!failed && DomainPolicy.youtube(Uri.parse(url).getHost())) view.evaluateJavascript(THEME_SCRIPT,null);
                CookieManager.getInstance().flush();
            }
            @Override public void onReceivedError(WebView view,WebResourceRequest request,WebResourceError error) {
                if (request.isForMainFrame()) showError();
            }
            @Override public void onReceivedHttpError(WebView view,WebResourceRequest request,WebResourceResponse response) {
                if (request.isForMainFrame() && response.getStatusCode() >= 500) showError();
            }
        });
        web.setWebChromeClient(new WebChromeClient() {
            @Override public void onProgressChanged(WebView view,int value) {
                progress.setProgress(value);
                progress.setVisibility(value>=100 || failed ? View.GONE:View.VISIBLE);
            }
            @Override public void onShowCustomView(View view, CustomViewCallback callback) {
                if (fullScreen!=null) { callback.onCustomViewHidden(); return; }
                fullScreen=view; fullScreenCallback=callback;
                web.setVisibility(View.INVISIBLE);
                root.addView(view,new FrameLayout.LayoutParams(-1,-1));
                getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
                getWindow().getDecorView().setSystemUiVisibility(
                    View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
            }
            @Override public void onHideCustomView() { exitFullscreen(); }
        });
        if (state==null || web.restoreState(state)==null) web.loadUrl(HOME);
    }

    private int dp(int x) { return Math.round(x*getResources().getDisplayMetrics().density); }
    private void setupErrorPanel() {
        errorPanel=new LinearLayout(this);
        errorPanel.setOrientation(LinearLayout.VERTICAL);
        errorPanel.setGravity(Gravity.CENTER);
        errorPanel.setPadding(dp(24),dp(24),dp(24),dp(24));
        errorPanel.setBackgroundColor(Color.BLACK);
        TextView title=new TextView(this); title.setText(R.string.error_title); title.setTextColor(Color.WHITE); title.setTextSize(20); title.setGravity(Gravity.CENTER);
        TextView body=new TextView(this); body.setText(R.string.error_body); body.setTextColor(0xffbbbbbb); body.setTextSize(15); body.setGravity(Gravity.CENTER); body.setPadding(0,dp(12),0,dp(16));
        Button retry=new Button(this); retry.setText(R.string.retry); retry.setOnClickListener(v->{errorPanel.setVisibility(View.GONE); web.loadUrl(lastUrl);});
        errorPanel.addView(title); errorPanel.addView(body); errorPanel.addView(retry);
        root.addView(errorPanel,new FrameLayout.LayoutParams(-1,-1));
        errorPanel.setVisibility(View.GONE);
    }
    private void showError() { failed=true; progress.setVisibility(View.GONE); errorPanel.setVisibility(View.VISIBLE); }
    private void openExternal(Uri uri) {
        try { startActivity(Intent.createChooser(new Intent(Intent.ACTION_VIEW,uri),null)); }
        catch (Exception e) { Toast.makeText(this,R.string.external_error,Toast.LENGTH_SHORT).show(); }
    }
    private void exitFullscreen() {
        if (fullScreen==null) return;
        root.removeView(fullScreen); fullScreen=null;
        web.setVisibility(View.VISIBLE);
        getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        getWindow().getDecorView().setSystemUiVisibility(0);
        WebChromeClient.CustomViewCallback cb=fullScreenCallback; fullScreenCallback=null;
        if(cb!=null) cb.onCustomViewHidden();
    }
    @Override public void onBackPressed() {
        if (fullScreen!=null) { exitFullscreen(); return; }
        if (web.canGoBack()) { web.goBack(); return; }
        super.onBackPressed();
    }
    @Override protected void onUserLeaveHint() {
        super.onUserLeaveHint();
        if (fullScreen!=null && getPackageManager().hasSystemFeature("android.software.picture_in_picture")) {
            try { enterPictureInPictureMode(new PictureInPictureParams.Builder().setAspectRatio(new Rational(16,9)).build()); } catch (IllegalStateException | IllegalArgumentException ignored) {}
        }
    }
    @Override protected void onSaveInstanceState(Bundle out) { super.onSaveInstanceState(out); if(web!=null) web.saveState(out); }
    @Override protected void onDestroy() {
        exitFullscreen();
        if(web!=null) { root.removeView(web); web.stopLoading(); web.destroy(); web=null; }
        super.onDestroy();
    }
}
