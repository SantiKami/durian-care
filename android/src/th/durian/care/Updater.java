package th.durian.care;

import android.app.AlertDialog;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageInstaller;
import android.content.pm.PackageManager;
import android.os.Build;
import android.widget.Toast;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;
import org.json.JSONObject;

/** Reads version.json from the newest GitHub release, asks, downloads, checks SHA-256, then hands the file to Android. */
final class Updater {
  private static final String BASE = "https://github.com/" + Config.REPO + "/releases/latest/download/";
  private final MainActivity app;
  private boolean busy;

  Updater(MainActivity a) { app = a; }

  private PackageInfo info() throws PackageManager.NameNotFoundException { return app.getPackageManager().getPackageInfo(app.getPackageName(), 0); }
  String version() { try { return info().versionName; } catch (Exception e) { return ""; } }

  private void ui(Runnable r) { app.runOnUiThread(() -> { if (!app.isFinishing() && !app.isDestroyed()) r.run(); }); }
  private void say(String t) { ui(() -> Toast.makeText(app, t, Toast.LENGTH_LONG).show()); }

  /** loud = the person pressed the button, so also report "up to date" and errors. */
  void check(boolean loud) {
    if (Config.REPO.isEmpty()) { if (loud) say("ตัวนี้ยังไม่ได้ตั้งที่อัปเดต"); return; }
    if (busy) return;
    busy = true;
    new Thread(() -> {
      try {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        get("version.json", b, 100_000);
        JSONObject v = new JSONObject(b.toString("UTF-8"));
        if (v.getInt("code") <= info().versionCode) { if (loud) say("เป็นเวอร์ชันล่าสุดแล้ว"); return; }
        ui(() -> new AlertDialog.Builder(app).setTitle("มีเวอร์ชันใหม่ " + v.optString("name")).setMessage(v.optString("notes"))
            .setPositiveButton("อัปเดตเลย", (d, w) -> download(v)).setNegativeButton("ไว้ทีหลัง", null).show());
      } catch (Exception e) {
        if (loud) say("เช็กอัปเดตไม่ได้ ลองดูอินเทอร์เน็ตแล้วกดใหม่");
      } finally { busy = false; }
    }).start();
  }

  private void download(JSONObject v) {
    if (busy) return;
    busy = true;
    say("กำลังโหลดเวอร์ชันใหม่");
    new Thread(() -> {
      File f = new File(app.getCacheDir(), "update.apk");
      try {
        try (OutputStream o = new FileOutputStream(f)) { get(v.getString("file"), o, 100_000_000); }
        MessageDigest d = MessageDigest.getInstance("SHA-256");
        try (InputStream i = new FileInputStream(f)) { byte[] b = new byte[65536]; for (int n; (n = i.read(b)) > 0;) d.update(b, 0, n); }
        StringBuilder h = new StringBuilder();
        for (byte x : d.digest()) h.append(String.format("%02x", x));
        if (!h.toString().equalsIgnoreCase(v.getString("sha256"))) throw new SecurityException("sha256");
        install(f);
      } catch (SecurityException e) { say("ไฟล์อัปเดตไม่ตรงกับที่ประกาศไว้ จึงไม่ติดตั้ง");
      } catch (Exception e) { say("โหลดอัปเดตไม่สำเร็จ ลองใหม่อีกครั้ง");
      } finally { f.delete(); busy = false; }
    }).start();
  }

  private void install(File f) throws Exception {
    PackageInstaller pi = app.getPackageManager().getPackageInstaller();
    PackageInstaller.SessionParams p = new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
    p.setAppPackageName(app.getPackageName());
    p.setSize(f.length());
    if (Build.VERSION.SDK_INT >= 31) p.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED);
    int id = pi.createSession(p);
    try (PackageInstaller.Session s = pi.openSession(id)) {
      try (InputStream i = new FileInputStream(f); OutputStream o = s.openWrite("app", 0, f.length())) {
        byte[] b = new byte[65536];
        for (int n; (n = i.read(b)) > 0;) o.write(b, 0, n);
        s.fsync(o);
      }
      int flags = PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0);
      s.commit(PendingIntent.getBroadcast(app, id, new Intent(app, InstallReceiver.class), flags).getIntentSender());
    }
  }

  /** https only, also after GitHub's redirects. */
  private static void get(String name, OutputStream out, long max) throws Exception {
    if (!name.matches("[A-Za-z0-9._-]+")) throw new IllegalArgumentException(name);
    HttpURLConnection c = (HttpURLConnection) new URL(BASE + name).openConnection();
    c.setConnectTimeout(10_000);
    c.setReadTimeout(30_000);
    try {
      if (c.getResponseCode() != 200 || !"https".equals(c.getURL().getProtocol())) throw new java.io.IOException("HTTP " + c.getResponseCode());
      try (InputStream i = c.getInputStream()) {
        byte[] b = new byte[65536];
        long sum = 0;
        for (int n; (n = i.read(b)) > 0;) { if ((sum += n) > max) throw new java.io.IOException("too big"); out.write(b, 0, n); }
      }
    } finally { c.disconnect(); }
  }
}
