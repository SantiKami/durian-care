package th.durian.care;

import android.Manifest;
import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Bundle;
import android.webkit.JavascriptInterface;
import android.webkit.MimeTypeMap;
import android.webkit.PermissionRequest;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import java.io.ByteArrayInputStream;
import java.io.IOException;

/** Shows the bundled page. Files are served from assets on an https origin, so the camera and storage work offline. */
public class MainActivity extends Activity {
  static final String HOST = "appassets.androidplatform.net", HOME = "https://" + HOST + "/index.html";
  private static final int CAMERA = 1, FILES = 2;
  private WebView web;
  private PermissionRequest waiting;
  private ValueCallback<Uri[]> chooser;
  Updater updater;

  @Override protected void onCreate(Bundle state) {
    super.onCreate(state);
    web = new WebView(this);
    setContentView(web);
    WebSettings s = web.getSettings();
    s.setJavaScriptEnabled(true);
    s.setDomStorageEnabled(true);
    s.setMediaPlaybackRequiresUserGesture(false);
    s.setAllowFileAccess(false);
    s.setAllowContentAccess(false);
    s.setTextZoom(100);
    updater = new Updater(this);
    web.addJavascriptInterface(new Bridge(), "DurianApp");
    web.setWebViewClient(new WebViewClient() {
      @Override public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest r) {
        Uri u = r.getUrl();
        if (!HOST.equals(u.getHost())) return null;
        String p = u.getPath() == null ? "" : u.getPath().substring(1), ext = p.substring(p.lastIndexOf('.') + 1);
        String type = ext.equals("ttf") ? "font/ttf" : MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext);
        try {
          return new WebResourceResponse(type == null ? "application/octet-stream" : type, "utf-8", getAssets().open(p));
        } catch (IOException e) {
          return new WebResourceResponse("text/plain", "utf-8", 404, "Not found", null, new ByteArrayInputStream(new byte[0]));
        }
      }
      @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
        Uri u = r.getUrl();
        if (HOST.equals(u.getHost())) return false;
        if ("https".equals(u.getScheme()) || "http".equals(u.getScheme())) open(u);
        return true;
      }
    });
    web.setWebChromeClient(new WebChromeClient() {
      @Override public void onPermissionRequest(PermissionRequest r) {
        boolean video = false;
        for (String x : r.getResources()) video |= PermissionRequest.RESOURCE_VIDEO_CAPTURE.equals(x);
        if (!video || !HOST.equals(r.getOrigin().getHost())) { r.deny(); return; }
        if (checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) { allow(r); return; }
        waiting = r;
        requestPermissions(new String[] {Manifest.permission.CAMERA}, CAMERA);
      }
      @Override public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> cb, FileChooserParams p) {
        if (chooser != null) chooser.onReceiveValue(null);
        chooser = cb;
        Intent i = new Intent(Intent.ACTION_GET_CONTENT).addCategory(Intent.CATEGORY_OPENABLE).setType("image/*")
            .putExtra(Intent.EXTRA_ALLOW_MULTIPLE, p.getMode() == FileChooserParams.MODE_OPEN_MULTIPLE);
        try { startActivityForResult(i, FILES); } catch (ActivityNotFoundException e) { chooser = null; return false; }
        return true;
      }
    });
    if (state == null || web.restoreState(state) == null) web.loadUrl(HOME);
    updater.check(false);
  }

  private void allow(PermissionRequest r) { r.grant(new String[] {PermissionRequest.RESOURCE_VIDEO_CAPTURE}); }

  void open(Uri u) {
    try { startActivity(new Intent(Intent.ACTION_VIEW, u)); } catch (ActivityNotFoundException e) { /* no browser on this device */ }
  }

  @Override public void onRequestPermissionsResult(int code, String[] names, int[] ok) {
    if (code != CAMERA || waiting == null) return;
    PermissionRequest r = waiting;
    waiting = null;
    if (ok.length > 0 && ok[0] == PackageManager.PERMISSION_GRANTED) allow(r); else r.deny();
  }

  @Override protected void onActivityResult(int code, int result, Intent data) {
    if (code != FILES || chooser == null) return;
    Uri[] out = null;
    if (result == RESULT_OK && data != null) {
      ClipData c = data.getClipData();
      if (c != null) { out = new Uri[c.getItemCount()]; for (int i = 0; i < out.length; i++) out[i] = c.getItemAt(i).getUri(); }
      else if (data.getData() != null) out = new Uri[] {data.getData()};
    }
    chooser.onReceiveValue(out);
    chooser = null;
  }

  @Override protected void onSaveInstanceState(Bundle b) { super.onSaveInstanceState(b); web.saveState(b); }
  @Override protected void onPause() { web.onPause(); super.onPause(); }
  @Override protected void onResume() { super.onResume(); web.onResume(); }
  @Override public void onBackPressed() { if (web.canGoBack()) web.goBack(); else super.onBackPressed(); }
  @Override protected void onDestroy() { web.destroy(); super.onDestroy(); }

  final class Bridge {
    @JavascriptInterface public String version() { return updater.version(); }
    @JavascriptInterface public void update() { runOnUiThread(() -> updater.check(true)); }
    /** The user's own Claude API key. Kept in this app's private storage and left out of backups (res/xml). */
    @JavascriptInterface public String key() { return getSharedPreferences("ai", MODE_PRIVATE).getString("key", ""); }
    @JavascriptInterface public void setKey(String k) { getSharedPreferences("ai", MODE_PRIVATE).edit().putString("key", k).commit(); }
    @JavascriptInterface public void copy(String t) {
      runOnUiThread(() -> getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("list", t)));
    }
  }
}
