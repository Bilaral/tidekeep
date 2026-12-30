package app.tidekeep;

import android.Manifest;
import android.app.Activity;
import android.app.NotificationManager;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Insets;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.util.Base64;
import android.view.View;
import android.view.WindowInsets;
import android.webkit.JavascriptInterface;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import org.json.JSONObject;

/** The app itself: Tidekeep's own page, kept on the phone after the first visit. */
public class MainActivity extends Activity {
  private static final int PICK = 1, SAVE = 2, NOTIFY = 3;
  private WebView web;
  private String home;
  private ValueCallback<Uri[]> picking;
  private byte[] saving;
  private String wanted;

  @Override protected void onCreate(Bundle b) {
    super.onCreate(b);
    home = getString(R.string.home);
    FrameLayout box = new FrameLayout(this);
    box.setBackgroundColor(Color.rgb(31, 19, 15));
    web = new WebView(this);
    web.setBackgroundColor(Color.rgb(241, 230, 216));
    box.addView(web, new FrameLayout.LayoutParams(-1, -1));
    setContentView(box);
    box.setOnApplyWindowInsetsListener((v, in) -> {
      if (Build.VERSION.SDK_INT >= 30) {
        Insets i = in.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout() | WindowInsets.Type.ime());
        v.setPadding(i.left, i.top, i.right, i.bottom);
        return WindowInsets.CONSUMED;
      }
      return v.onApplyWindowInsets(in);
    });
    WebSettings s = web.getSettings();
    s.setJavaScriptEnabled(true);
    s.setDomStorageEnabled(true);
    s.setAllowFileAccess(false);
    s.setAllowContentAccess(false);
    s.setMediaPlaybackRequiresUserGesture(true);
    web.addJavascriptInterface(new Bridge(), "TidekeepApp");
    web.setWebViewClient(new WebViewClient() {
      // only Tidekeep opens in here. Any other link goes to the browser
      @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
        if (ours(r.getUrl())) return false;
        String k = r.getUrl().getScheme();
        if ("https".equals(k) || "http".equals(k) || "tel".equals(k) || "mailto".equals(k)) try { startActivity(new Intent(Intent.ACTION_VIEW, r.getUrl())); } catch (ActivityNotFoundException e) { /* nothing opens it */ }
        return true;
      }
      @Override public void onReceivedError(WebView v, WebResourceRequest r, WebResourceError e) {
        if (r.isForMainFrame()) v.loadDataWithBaseURL(null, "<meta name=viewport content='width=device-width'><body style='font:18px sans-serif;background:#F1E6D8;color:#17100E;padding:15vh 28px'><h2>Tidekeep needs internet once</h2><p>Connect to download it. After that it opens without internet.</p><p><a href='" + home + "' style='display:inline-block;background:#B5202B;color:#fff;padding:14px 22px;border-radius:12px;text-decoration:none;font-weight:700'>Try again</a></p>", "text/html", "utf-8", null);
      }
      @Override public void onPageFinished(WebView v, String u) { openWanted(); }
    });
    web.setWebChromeClient(new WebChromeClient() {
      @Override public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> cb, FileChooserParams p) {
        if (picking != null) picking.onReceiveValue(null);
        picking = cb;
        Intent i = new Intent(Intent.ACTION_GET_CONTENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*");
        String[] t = p.getAcceptTypes();
        if (t != null && t.length > 0 && t[0].startsWith("image/")) i.setType("image/*");
        try { startActivityForResult(i, PICK); } catch (ActivityNotFoundException e) { picking = null; return false; }
        return true;
      }
    });
    if (b != null) web.restoreState(b);
    if (web.getUrl() == null) web.loadUrl(home);
    take(getIntent());
    Clock.next(this);
  }

  private boolean ours(Uri u) { Uri h = Uri.parse(home); return "https".equals(u.getScheme()) && h.getHost().equals(u.getHost()) && u.getPath() != null && u.getPath().startsWith(h.getPath()); }

  private void take(Intent i) {
    String id = i.getStringExtra("task");
    if (Store.safe(id) || "#mind".equals(id)) wanted = id;
    if (i.getBooleanExtra("tank", false)) wanted = "#tank";
    openWanted();
  }

  private void openWanted() {
    if (wanted == null || web.getUrl() == null || !web.getUrl().startsWith(home)) return;
    String w = wanted; wanted = null;
    String js = w.startsWith("#") ? "location.hash='" + w.substring(1) + "'" : "(function f(n){try{if(window.TK_open&&window.TK_ready)return TK_open('" + w + "')}catch(e){}if(n)setTimeout(f,250,n-1)})(60)";
    web.evaluateJavascript(js, null);
  }

  @Override protected void onNewIntent(Intent i) { super.onNewIntent(i); setIntent(i); take(i); }
  @Override protected void onSaveInstanceState(Bundle b) { super.onSaveInstanceState(b); web.saveState(b); }
  @Override protected void onResume() { super.onResume(); web.onResume(); if (RingService.ringing != null) startActivity(new Intent(this, RingActivity.class)); }
  @Override protected void onPause() { super.onPause(); web.onPause(); }
  @Override protected void onDestroy() { web.destroy(); super.onDestroy(); }

  @SuppressWarnings("deprecation")
  @Override public void onBackPressed() {
    web.evaluateJavascript("(()=>{const d=[...document.querySelectorAll('dialog[open]')].pop();if(d){d.close();return 1}if(document.body.classList.contains('tankview')){dispatchEvent(new KeyboardEvent('keydown',{key:'Escape'}));return 1}return 0})()", r -> { if (!"1".equals(r)) { if (web.canGoBack()) web.goBack(); else moveTaskToBack(true); } });
  }

  @Override protected void onActivityResult(int q, int r, Intent d) {
    super.onActivityResult(q, r, d);
    if (q == PICK && picking != null) { picking.onReceiveValue(r == RESULT_OK && d != null && d.getData() != null ? new Uri[] {d.getData()} : null); picking = null; }
    if (q == SAVE) {
      boolean ok = false;
      if (r == RESULT_OK && d != null && d.getData() != null && saving != null) try (OutputStream o = getContentResolver().openOutputStream(d.getData(), "wt")) { o.write(saving); ok = true; } catch (Exception e) { /* said below */ }
      if (r == RESULT_OK) android.widget.Toast.makeText(this, ok ? "Backup saved." : "The backup didn't save.", android.widget.Toast.LENGTH_LONG).show();
      saving = null;
    }
  }

  @Override public void onRequestPermissionsResult(int q, String[] p, int[] r) { super.onRequestPermissionsResult(q, p, r); if (q == NOTIFY) web.evaluateJavascript("window.offBox&&offBox();window.TK_box&&TK_box()", null); }

  /** The page's side door to the phone. Only Tidekeep's own page ever loads in this window. */
  private final class Bridge {
    @JavascriptInterface public void publish(String json) {
      try { new JSONObject(json).getJSONArray("tasks"); } catch (Exception e) { return; }
      Store.prefs(MainActivity.this).edit().putString("data", json).commit();
      Store.tidy(MainActivity.this);
      TankWidget.redraw(MainActivity.this);
      Clock.next(MainActivity.this);
    }
    @JavascriptInterface public void sprite(String id, String png) { if (Store.safe(id)) keep(id + ".png", png); }
    @JavascriptInterface public void scene(String jpg) { keep("reef.jpg", jpg); TankWidget.redraw(MainActivity.this); }
    private void keep(String n, String b) { try { Store.art(MainActivity.this, n, Base64.decode(b, Base64.DEFAULT)); } catch (Exception e) { /* the widget keeps the older picture */ } }
    @JavascriptInterface public String ticks() { return Store.ticks(MainActivity.this).toString(); }
    @JavascriptInterface public void tickDone(String id) { Store.untick(MainActivity.this, id); }
    @JavascriptInterface public void saveFile(String name, String text) {
      saving = text.getBytes(StandardCharsets.UTF_8);
      runOnUiThread(() -> { try { startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("application/json").putExtra(Intent.EXTRA_TITLE, name), SAVE); } catch (ActivityNotFoundException e) { saving = null; } });
    }
    @JavascriptInterface public String canNotify() {
      if (getSystemService(NotificationManager.class).areNotificationsEnabled()) return "granted";
      return Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED && !Store.prefs(MainActivity.this).getBoolean("asked", false) ? "prompt" : "denied";
    }
    /** What still stands between an alarm and waking you: "ok", or the first thing to allow. */
    @JavascriptInterface public String alarmState() {
      NotificationManager m = getSystemService(NotificationManager.class);
      if (!m.areNotificationsEnabled()) return "notify";
      if (!Alarms.allowed(MainActivity.this)) return "exact";
      return Build.VERSION.SDK_INT >= 34 && !m.canUseFullScreenIntent() ? "full" : "ok";
    }
    @JavascriptInterface public void askAlarm() {
      String s = alarmState();
      if (s.equals("ok")) return;
      if (s.equals("notify") && canNotify().equals("prompt")) { askNotify(); return; }
      Intent i = s.equals("exact") && Build.VERSION.SDK_INT >= 31 ? new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:" + getPackageName()))
          : s.equals("full") && Build.VERSION.SDK_INT >= 34 ? new Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, Uri.parse("package:" + getPackageName()))
          : new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName());
      runOnUiThread(() -> { try { startActivity(i); } catch (ActivityNotFoundException e) { /* this phone has no such page */ } });
    }
    /** Rings in ten seconds, to try it with the screen off. */
    @JavascriptInterface public void tryAlarm() { Alarms.snooze(MainActivity.this, "This is what your alarms sound like", 10_000L); }
    @JavascriptInterface public void askNotify() {
      Store.prefs(MainActivity.this).edit().putBoolean("asked", true).apply();
      if (Build.VERSION.SDK_INT >= 33) runOnUiThread(() -> requestPermissions(new String[] {Manifest.permission.POST_NOTIFICATIONS}, NOTIFY));
    }
  }
}
