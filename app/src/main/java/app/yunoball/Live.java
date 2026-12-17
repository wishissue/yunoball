package app.yunoball;

import android.content.Context;
import android.net.Uri;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import org.json.*;

/**
 * The newest version of each app you have installed, asked straight from its project instead of trusting a list that may
 * be hours old. Only installed apps are checked (a short list), over the plain release pages that have no rate limit.
 * A new version is only believed when that release really has an APK for it, so "update" never leads nowhere.
 * Mods and shared multi-app repositories are left to the catalog: their release tags are not the app's version.
 */
final class Live {
  private Live() {}
  static final AtomicBoolean busy = new AtomicBoolean();
  /** Set by pull-to-refresh: the next check ignores how recently each app was looked at. */
  static volatile boolean force;
  /** Run once when the next check finishes, changed or not (pull-to-refresh says its result then). */
  static volatile Runnable whenDone;
  static final long FRESH = 20 * 60000L;
  private static JSONObject db;

  private static synchronized JSONObject db(Context c) {
    if (db == null) try { File f = new File(c.getFilesDir(), "live.json"); db = f.exists() ? new JSONObject(Own.text(new FileInputStream(f))) : new JSONObject(); } catch (Exception e) { db = new JSONObject(); }
    return db;
  }
  private static synchronized void save(Context c) {
    try { File f = new File(c.getFilesDir(), "live.json"), part = new File(f.getPath() + ".part");
      try (Writer w = new OutputStreamWriter(new FileOutputStream(part), "UTF-8")) { w.write(db(c).toString()); } part.renameTo(f); } catch (Exception e) { }
  }

  /** Lays what was found over freshly loaded lists: a version is only ever raised, never lowered. */
  static synchronized void apply(Context c, List<JSONObject> apps) {
    JSONObject d = db(c); if (d.length() == 0) return;
    for (JSONObject a : apps) {
      JSONObject h = d.optJSONObject(a.optString("id")); if (h == null) continue;
      String v = h.optString("v"), cur = a.optString("ver");
      if (!v.isEmpty() && (cur.isEmpty() || Main.newer(v, cur))) try { a.put("ver", v); } catch (JSONException e) { }
    }
  }

  /** Looks up each of these apps (skipping ones looked at within maxAge), and returns true if any got a newer version. */
  static boolean check(final Context c, List<JSONObject> apps, long maxAge) {
    final long now = System.currentTimeMillis(); final boolean all = force; force = false;
    final JSONObject d = db(c); final Map<String, String> got = new ConcurrentHashMap<>(), byRepo = new ConcurrentHashMap<>();
    List<Callable<Void>> jobs = new ArrayList<>(); final List<JSONObject> todo = new ArrayList<>();
    for (final JSONObject a : apps) {
      String id = a.optString("id"); if (!id.startsWith("https://") || !Sources.isLink(id.replaceAll("#.*", ""))) continue;
      if (a.optBoolean("mod") || id.contains("#")) continue; // patched builds and repositories that hold many apps number their versions their own way: their list stays the authority
      JSONObject h; synchronized (Live.class) { h = d.optJSONObject(id); }
      if (!all && h != null && now - h.optLong("at") < maxAge) continue;
      todo.add(a);
      jobs.add(new Callable<Void>() { public Void call() { try { String v = one(a, byRepo); if (v != null) got.put(a.optString("id"), v); } catch (Exception e) { /* offline or blocked: the saved version stands */ } return null; } });
    }
    if (jobs.isEmpty()) return false;
    ExecutorService ex = Executors.newFixedThreadPool(6);
    try { ex.invokeAll(jobs, 40, TimeUnit.SECONDS); } catch (InterruptedException e) { Thread.currentThread().interrupt(); } finally { ex.shutdownNow(); }
    boolean changed = false;
    synchronized (Live.class) {
      for (JSONObject a : todo) {
        String id = a.optString("id"), v = got.get(id); if (v == null) continue;
        JSONObject old = d.optJSONObject(id); String was = old == null ? "" : old.optString("v");
        try { d.put(id, new JSONObject().put("v", v).put("at", now)); } catch (JSONException e) { continue; }
        String cur = a.optString("ver"); if (!v.equals(was) && (cur.isEmpty() || Main.newer(v, cur))) changed = true;
      }
    }
    save(c); apply(c, todo);
    return changed;
  }

  /** The newest version string of one app, or null if it can't be told or has no installable file yet. */
  private static String one(JSONObject a, Map<String, String> byRepo) throws Exception {
    String id = a.optString("id").replaceAll("#.*", ""); Uri u = Uri.parse(id); String repo = u.getPath().substring(1), raw, v;
    if ("github.com".equals(u.getHost())) {
      raw = byRepo.get(repo); if (raw == null) { raw = Sources.webTag(repo); byRepo.put(repo, raw); } // several apps from one repository ask once
      v = Uri.decode(raw).replaceFirst("^[vV]", "");
    } else { raw = null; v = Sources.latest(id).optString("tag_name").replaceFirst("^[vV]", ""); }
    if (v.isEmpty()) return null;
    String cur = a.optString("ver");
    if (raw != null && (cur.isEmpty() || Main.newer(v, cur)) && !hasApk(a, repo, raw)) return null; // announced, but the file is not up yet
    return v;
  }
  private static boolean hasApk(JSONObject a, String repo, String rawTag) throws Exception {
    String kw = a.optString("kw").toLowerCase(Locale.US);
    boolean strict = (a.optBoolean("mod") || a.optString("id").contains("#")) && !kw.isEmpty() && !kw.equals("apk");
    JSONArray as = Sources.webAssets(repo, rawTag);
    for (int i = 0; i < as.length(); i++) { String n = as.getJSONObject(i).optString("name").toLowerCase(Locale.US); if (n.endsWith(".apk") && (!strict || n.contains(kw))) return true; }
    return false;
  }

  /** Runs a check for the installed apps on its own thread and calls done (on any thread) if something newer turned up. */
  static void later(final Context c, final List<JSONObject> installed, final long maxAge, final Runnable done) {
    if (installed.isEmpty() || !busy.compareAndSet(false, true)) { finish(); return; }
    new Thread() { public void run() {
      try { if (check(c, installed, maxAge) && done != null) done.run(); } catch (Throwable e) { } finally { busy.set(false); finish(); }
    } }.start();
  }
  private static void finish() { Runnable w = whenDone; whenDone = null; if (w != null) w.run(); }
}
