package app.yunoball;

import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageInstaller;
import android.content.pm.PackageManager;
import android.net.ConnectivityManager;
import android.os.Build;
import android.os.PowerManager;
import java.io.*;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;
import java.util.*;
import java.util.concurrent.*;
import org.json.JSONObject;

/**
 * Downloads and installs, one at a time. This belongs to the app process and not to a screen, so changing the theme,
 * turning the phone or leaving the app never disturbs a download. DownloadService keeps the process alive meanwhile.
 */
final class Installer {
  private Installer() {}

  static Context app; static SharedPreferences prefs;
  /** id -> -1 queued, 0..100 downloading, 101 installing. */
  static final Map<String, Integer> prog = new ConcurrentHashMap<>();
  /** id -> {bytes done, bytes in total}. */
  static final Map<String, long[]> size = new ConcurrentHashMap<>();
  static final Set<String> cancelled = Collections.newSetFromMap(new ConcurrentHashMap<String, Boolean>());
  /** Listing id -> installed package, kept current by Main. */
  static volatile Map<String, String> have = new HashMap<>();

  private static final ExecutorService queue = Main.pool(1, new LinkedBlockingQueue<Runnable>());
  private static final Map<String, Future<?>> tasks = new HashMap<>(); // also the lock for `running`
  private static String running;
  private static volatile HttpURLConnection live;

  /** The install Android is working on now. */
  static volatile int session = -1; static volatile boolean installDone; static volatile long lastActive;
  /** Android's "do you want to install?" window, waiting for Yunoball to be in front. */
  static volatile Intent confirm;
  private static volatile String curId, curName, curPkg; private static volatile File curFile;
  /** A message or a conflict that arrived while no screen was there to show it. */
  static volatile String later, conflict;

  static synchronized void init(Context c) {
    if (app != null) return;
    app = c.getApplicationContext(); prefs = app.getSharedPreferences("y", 0);
    Main.token = prefs.getString("ghtoken", "");
  }

  static boolean busy() { synchronized (tasks) { return !tasks.isEmpty(); } }

  interface Work { void run() throws Exception; }

  private static void add(final String id, final String name, final Work work) {
    synchronized (tasks) {
      if (tasks.containsKey(id)) return;
      cancelled.remove(id); prog.put(id, -1);
      tasks.put(id, queue.submit(new Runnable() { public void run() {
        synchronized (tasks) { if (!tasks.containsKey(id)) return; running = id; }
        PowerManager.WakeLock awake = ((PowerManager) app.getSystemService(Context.POWER_SERVICE)).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "yunoball:install");
        try { awake.acquire(30 * 60000L); work.run(); }
        catch (Exception e) {
          if (cancelled.contains(id) || "cancelled".equals(e.getMessage())) tell("Cancelled. Nothing was changed.");
          else fail(name + " failed: " + Sources.reason(e));
        } finally {
          synchronized (tasks) { running = null; tasks.remove(id); }
          prog.remove(id); size.remove(id); cancelled.remove(id);
          if (awake.isHeld()) awake.release();
          changed(); DownloadService.settle();
        }
      } }));
    }
    DownloadService.start(app); changed();
  }

  /** A queued item leaves at once; the running one stops as soon as its connection closes. */
  static void cancel(String id) {
    synchronized (tasks) {
      Future<?> f = tasks.get(id); if (f == null) return;
      if (id.equals(running)) {
        cancelled.add(id);
        final HttpURLConnection c = live;
        if (c != null) new Thread() { public void run() { try { c.disconnect(); } catch (Exception e) { } } }.start();
      } else { f.cancel(false); tasks.remove(id); prog.remove(id); size.remove(id); }
    }
    changed(); DownloadService.settle();
  }

  static void install(final JSONObject a) {
    final String id = a.optString("id");
    add(id, a.optString("name"), new Work() { public void run() throws Exception {
      if (cancelled.contains(id)) throw new Exception("cancelled");
      JSONObject b = Main.build(a); String url, sha;
      if (b != null) { url = b.optString("url"); sha = b.optString("sha"); }
      else { String[] r = Releases.resolve(a); url = r[0]; sha = r[1]; }
      pipeline(id, a.optString("name"), url, sha, a.optString("ver"), a);
    } });
  }

  static void self(final String url, final String sha, final String ver) {
    add("self", "Yunoball", new Work() { public void run() throws Exception {
      if (cancelled.contains("self")) throw new Exception("cancelled");
      pipeline("self", "Yunoball", url, sha, ver, null);
    } });
  }

  private static void changed() { Main m = Main.current; if (m != null) m.tick(true); }

  /** Shown in the app, or kept until the app is opened again. */
  static void tell(final String s) {
    final Main m = Main.current;
    if (m != null && m.resumed) m.ui.post(new Runnable() { public void run() { Snack.show(m, s); } });
    else later = s;
  }
  private static void fail(String s) { tell(s); Main m = Main.current; if (m == null || !m.resumed) Notes.message(app, s); }

  private static PackageInfo installed(String pkg, int flags) {
    try { return app.getPackageManager().getPackageInfo(pkg, flags); } catch (PackageManager.NameNotFoundException e) { return null; }
  }

  private static String sha256(File f) throws Exception {
    MessageDigest md = MessageDigest.getInstance("SHA-256");
    try (InputStream in = new FileInputStream(f)) { byte[] b = new byte[65536]; for (int n; (n = in.read(b)) > 0; ) md.update(b, 0, n); }
    StringBuilder h = new StringBuilder(); for (byte x : md.digest()) h.append(String.format(Locale.US, "%02x", x));
    return h.toString();
  }

  @SuppressWarnings("deprecation")
  private static void pipeline(String id, String name, String url, String sha, String ver, JSONObject entry) throws Exception {
    // The version and checksum are part of the name: a "latest.apk" address must never hand back last week's file.
    File f = new File(app.getCacheDir(), Integer.toHexString((url + "\n" + ver + "\n" + sha).hashCode()) + "_" + url.length() + ".apk");
    File part = new File(f.getPath() + ".part"); boolean bad = true;
    try {
      if (!url.startsWith("https://")) throw new Exception("insecure download link");
      if (f.exists() && !sha.isEmpty() && !sha.equalsIgnoreCase(sha256(f))) f.delete();
      if (!f.exists()) {
        download(id, name, url, part);
        if (!sha.isEmpty() && !sha.equalsIgnoreCase(sha256(part))) { part.delete(); throw new Exception("checksum mismatch"); }
        if (!part.renameTo(f)) throw new Exception("could not save");
      }
      PackageManager pm = app.getPackageManager();
      PackageInfo p = pm.getPackageArchiveInfo(f.getPath(), 0); if (p == null) throw new Exception("not a valid APK");
      String want = entry == null ? app.getPackageName() : entry.optString("pkg"); JSONObject bb = entry == null ? null : Main.build(entry);
      if (!want.isEmpty() && (entry == null || bb != null && bb.optLong("code") > 0) && !want.equals(p.packageName)) throw new Exception("wrong package");
      if (entry != null && !want.equals(p.packageName) && installed(want, 0) != null) throw new Exception("wrong package");
      String mine = entry == null ? null : have.get(id);
      if (mine != null && !mine.equals(p.packageName)) throw new Exception("this download is a different app than your installed copy (" + p.packageName + ")");
      PackageInfo now = installed(p.packageName, PackageManager.GET_SIGNATURES);
      if (now != null) {
        PackageInfo next = pm.getPackageArchiveInfo(f.getPath(), PackageManager.GET_SIGNATURES);
        if (next != null && next.signatures != null && now.signatures != null && !Arrays.equals(now.signatures, next.signatures)) {
          // This download can never install over that copy, so stop offering it as an update.
          if (entry != null) { prefs.edit().putString("skip_" + id, entry.optString("ver")).apply(); refresh(); }
          throw new Exception("signed by someone else than your installed copy. Uninstall it first to switch");
        }
      }
      bad = false; prefs.edit().putString("dl_" + id, f.getPath()).apply();
      // Remember what this entry installs only once the file has passed every check.
      if (entry != null) {
        SharedPreferences.Editor ed = prefs.edit().putString("tag_" + id, entry.optString("ver") + "\n" + p.versionName).putString(id, p.packageName);
        String signer = Updates.signer(pm.getPackageArchiveInfo(f.getPath(), PackageManager.GET_SIGNATURES)); if (!signer.isEmpty()) ed.putString("sig_" + id, signer);
        ed.apply();
      }
      if (cancelled.contains(id)) throw new Exception("cancelled");
      prog.put(id, 101); size.remove(id); changed(); Notes.installing(app, id, name);
      curId = id; curName = name; curPkg = p.packageName; curFile = f;
      await(id, commit(f, p.packageName));
    } finally {
      if (bad) f.delete();
      if (cancelled.contains(id)) { part.delete(); new File(part.getPath() + ".tag").delete(); }
    }
  }

  static boolean metered() { try { return ((ConnectivityManager) app.getSystemService(Context.CONNECTIVITY_SERVICE)).isActiveNetworkMetered(); } catch (Exception e) { return false; } }

  private static void checkCancel(String id) throws Exception { if (cancelled.contains(id)) throw new Exception("cancelled"); }

  /**
   * Continues a partial file where it stopped. The server is told which copy the partial file came from (If-Range), so a
   * file that changed in between starts again instead of being glued together. Gives up only after five tries in a row
   * that got no further.
   */
  private static void download(String id, String name, String url, File part) throws Exception {
    File tag = new File(part.getPath() + ".tag");
    long best = part.length();
    for (int attempt = 0; ; ) {
      checkCancel(id);
      if (!"self".equals(id) && prefs.getBoolean("wifi", false) && metered()) throw new Exception("Wi-Fi only is on. The download continues from here next time");
      try {
        long done = part.length();
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection(); live = c;
        c.setConnectTimeout(15000); c.setReadTimeout(30000);
        c.setRequestProperty("User-Agent", "Yunoball (Android)");
        c.setRequestProperty("Accept-Encoding", "identity"); // byte counts and ranges must mean the file itself
        if (done > 0) {
          c.setRequestProperty("Range", "bytes=" + done + "-");
          String etag = read(tag); if (!etag.isEmpty()) c.setRequestProperty("If-Range", etag);
        }
        int code = c.getResponseCode();
        if (code == 416) { part.delete(); tag.delete(); best = 0; throw new IOException("restarting"); }
        if (code == 408 || code == 429 || code >= 500) throw new IOException("server said " + code);
        if (code != 200 && code != 206) throw new Exception("server said " + code);
        if (code == 200) done = 0;
        else {
          String range = c.getHeaderField("Content-Range");
          if (range != null && !range.startsWith("bytes " + done + "-")) { part.delete(); tag.delete(); best = 0; throw new IOException("restarting"); }
        }
        long len = c.getContentLengthLong(), total = len > 0 ? len + done : -1, got = done;
        if (total > 0 && app.getCacheDir().getUsableSpace() < total - done + total) throw new Exception("not enough free space");
        if (code == 200) { String etag = c.getHeaderField("ETag"); if (etag == null || etag.startsWith("W/")) tag.delete(); else write(tag, etag); }
        long shown = 0;
        try (InputStream in = c.getInputStream(); OutputStream o = new FileOutputStream(part, code == 206)) {
          byte[] b = new byte[65536]; prog.put(id, 0); changed();
          for (int r; (r = in.read(b)) > 0; ) {
            checkCancel(id);
            o.write(b, 0, r); got += r;
            long t = System.currentTimeMillis();
            if (total > 0) { prog.put(id, (int) Math.min(100, got * 100 / total)); size.put(id, new long[]{got, total}); }
            Main m = Main.current; if (m != null) m.tick(false);
            if (t - shown >= 600) { shown = t; Notes.downloading(app, id, name, got, total); }
          }
        }
        if (total > 0 && got < total) throw new IOException("connection dropped");
        tag.delete();
        return;
      } catch (IOException e) {
        checkCancel(id);
        if (part.length() > best) { best = part.length(); attempt = 0; }
        if (++attempt >= 5) throw e;
        for (int i = 0; i < attempt * 4; i++) { Thread.sleep(500); checkCancel(id); }
      } finally { live = null; }
    }
  }

  private static String read(File f) {
    try (BufferedReader r = new BufferedReader(new InputStreamReader(new FileInputStream(f), "UTF-8"))) { String s = r.readLine(); return s == null ? "" : s; }
    catch (IOException e) { return ""; }
  }
  private static void write(File f, String s) { try (Writer w = new OutputStreamWriter(new FileOutputStream(f), "UTF-8")) { w.write(s); } catch (IOException e) { } }

  private static int commit(File f, String pkg) throws IOException {
    PackageInstaller pi = app.getPackageManager().getPackageInstaller();
    for (PackageInstaller.SessionInfo old : pi.getMySessions()) try { pi.abandonSession(old.getSessionId()); } catch (Exception e) { } // an old, forgotten install must never pop up again
    PackageInstaller.SessionParams sp = new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
    sp.setAppPackageName(pkg); sp.setSize(f.length());
    if (Build.VERSION.SDK_INT >= 26) sp.setInstallReason(PackageManager.INSTALL_REASON_USER);
    // Android 12+: updating an app Yunoball installed itself needs no second question.
    if (Build.VERSION.SDK_INT >= 31 && prefs.getBoolean("quiet", true)) sp.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED);
    int id = pi.createSession(sp);
    session = id; installDone = false; confirm = null; lastActive = System.currentTimeMillis();
    boolean sent = false;
    try (PackageInstaller.Session s = pi.openSession(id)) {
      try (OutputStream o = s.openWrite("apk", 0, f.length()); InputStream in = new FileInputStream(f)) { byte[] b = new byte[65536]; for (int n; (n = in.read(b)) > 0; ) o.write(b, 0, n); s.fsync(o); }
      Intent back = new Intent(app, InstallReceiver.class).setAction(InstallReceiver.RESULT);
      int flags = PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 31 ? 0x02000000 /* mutable: Android fills in the result */ : 0);
      s.commit(PendingIntent.getBroadcast(app, id, back, flags).getIntentSender());
      sent = true;
    } finally { if (!sent) try { pi.abandonSession(id); } catch (Exception e) { } }
    return id;
  }

  /**
   * Waits for Android to finish this install, and never for ever: a cancel tap ends it at once, a window that never shows
   * (or was dismissed) ends it after 20 seconds with you in the app, and ten minutes is the most it will wait.
   */
  private static void await(String id, int sid) throws Exception {
    PackageInstaller pi = app.getPackageManager().getPackageInstaller();
    long start = System.currentTimeMillis();
    while (!installDone) {
      long now = System.currentTimeMillis();
      if (cancelled.contains(id)) { try { pi.abandonSession(sid); } catch (Exception e) { } throw new Exception("cancelled"); }
      PackageInstaller.SessionInfo si = null; try { si = pi.getSessionInfo(sid); } catch (Exception e) { }
      if (si == null) { // Android has closed the session; give its answer a moment to arrive before starting the next one
        for (int i = 0; i < 20 && !installDone; i++) Thread.sleep(250);
        refresh(); return;
      }
      Main m = Main.current;
      if (m != null && m.resumed && confirm == null && !si.isActive() && now - lastActive > 20000) {
        try { pi.abandonSession(sid); } catch (Exception e) { }
        throw new Exception("Android did not show its install window. Tap Get to try again");
      }
      if (now - start > 600000) { try { pi.abandonSession(sid); } catch (Exception e) { } throw new Exception("Android took too long to answer. Tap Get to try again"); }
      Thread.sleep(250);
    }
  }

  private static void refresh() { final Main m = Main.current; if (m != null) m.ui.post(new Runnable() { public void run() { m.refreshInstalled(); } }); }

  private static void drop() { File f = curFile; if (f != null) f.delete(); if (curId != null) prefs.edit().remove("dl_" + curId).apply(); }

  /** Android's answer, delivered to InstallReceiver. */
  @SuppressWarnings("deprecation")
  static void result(Intent i) {
    int st = i.getIntExtra(PackageInstaller.EXTRA_STATUS, -99), sid = i.getIntExtra(PackageInstaller.EXTRA_SESSION_ID, -1);
    if (st == -99) return;
    if (sid != session) { // an install we are no longer waiting for: never show its window again
      if (st == PackageInstaller.STATUS_PENDING_USER_ACTION) try { app.getPackageManager().getPackageInstaller().abandonSession(sid); } catch (Exception e) { }
      return;
    }
    final Main m = Main.current;
    if (st == PackageInstaller.STATUS_PENDING_USER_ACTION) {
      confirm = (Intent) i.getParcelableExtra(Intent.EXTRA_INTENT); lastActive = System.currentTimeMillis();
      if (m != null && m.resumed) m.ui.post(new Runnable() { public void run() { m.showConfirm(); } });
      else Notes.finish(app, curName); // Android does not let a background app open windows
      return;
    }
    confirm = null; Notes.cancel(app, Notes.FINISH);
    String msg = String.valueOf(i.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE));
    boolean selfInstall = "self".equals(curId);
    if (st == PackageInstaller.STATUS_SUCCESS) {
      if (!selfInstall && curId != null) {
        String signer = Updates.signer(installed(curPkg, PackageManager.GET_SIGNATURES));
        if (!signer.isEmpty()) prefs.edit().putString("sig_" + curId, signer).apply();
      }
      cleanApks(); tell(curName + " is installed."); refresh();
      if (!selfInstall && (m == null || !m.resumed)) Notes.installed(app, curName, curPkg);
    }
    else if (st == PackageInstaller.STATUS_FAILURE_ABORTED) tell("Cancelled. The download is kept, so you can try again.");
    else if (st == PackageInstaller.STATUS_FAILURE_BLOCKED) fail("Your phone blocked this install (" + msg + "). Check Play Protect or your security settings, then try again.");
    else if (st == PackageInstaller.STATUS_FAILURE_STORAGE) fail("Not enough storage. Free some space and tap Get again; the download is kept.");
    else if (st == PackageInstaller.STATUS_FAILURE_INCOMPATIBLE) { drop(); fail("This build does not work on your phone (" + msg + "). It was deleted."); }
    else if (st == PackageInstaller.STATUS_FAILURE_INVALID) { drop(); fail("The file was damaged, so it was deleted. Tap Get to download it again."); }
    else if (st == PackageInstaller.STATUS_FAILURE_CONFLICT) {
      drop(); conflict = selfInstall ? "" : curPkg;
      if (m != null && m.resumed) m.ui.post(new Runnable() { public void run() { m.showConflict(); } });
      else Notes.message(app, "Couldn't replace " + curName + ". Open Yunoball to see why.");
    }
    else fail("Install failed: " + msg);
    installDone = true;
  }

  /** Removes saved installers once that version is on the phone. */
  @SuppressWarnings("deprecation")
  static void cleanApks() {
    PackageManager pm = app.getPackageManager();
    for (String k : new ArrayList<>(prefs.getAll().keySet())) if (k.startsWith("dl_")) {
      String path = prefs.getString(k, ""); PackageInfo a = pm.getPackageArchiveInfo(path, 0);
      try { if (a != null && pm.getPackageInfo(a.packageName, 0).versionCode < a.versionCode) continue; } catch (Exception e) { continue; }
      new File(path).delete(); prefs.edit().remove(k).apply();
    }
  }
}
