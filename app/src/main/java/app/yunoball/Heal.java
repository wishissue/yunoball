package app.yunoball;

import android.content.Context;
import java.io.*;
import java.util.*;
import org.json.*;

/**
 * Repairs that were found on this phone for apps whose pictures don't load, kept in a small file and laid over the app lists.
 * An app is looked at again every three days at most, whether or not anything was wrong.
 */
final class Heal {
  private Heal() {}
  static final java.util.concurrent.ExecutorService POOL = Main.pool(1, new java.util.concurrent.LinkedBlockingQueue<Runnable>());
  private static JSONObject db; private static final Set<String> running = new HashSet<>();

  private static synchronized JSONObject db(Context c) {
    if (db == null) try { File f = new File(c.getFilesDir(), "heal.json"); db = f.exists() ? new JSONObject(Own.text(new FileInputStream(f))) : new JSONObject(); } catch (Exception e) { db = new JSONObject(); }
    return db;
  }
  private static void save(Context c) {
    try { File f = new File(c.getFilesDir(), "heal.json"), part = new File(f.getPath() + ".part");
      try (Writer w = new OutputStreamWriter(new FileOutputStream(part), "UTF-8")) { w.write(db(c).toString()); } part.renameTo(f); } catch (Exception e) { }
  }

  /** Lays repairs over freshly loaded lists. */
  static synchronized void apply(Context c, List<JSONObject> apps) {
    JSONObject d = db(c); if (d.length() == 0) return;
    for (JSONObject a : apps) { JSONObject h = d.optJSONObject(a.optString("id")); if (h == null) continue; try {
      if (h.optString("icon").length() > 0) a.put("icon", h.optString("icon")).put("_k", Main.key(h.optString("icon")));
      if (h.optJSONArray("shots") != null) a.put("shots", h.optJSONArray("shots"));
    } catch (JSONException e) { } }
  }

  /** Looks at one app's pictures in the background if it has not been looked at lately. done runs on the screen's thread when something changed. */
  static void check(final Context c, final JSONObject app, final Runnable done) {
    final String id = app.optString("id");
    if (Media.repoOf(id.replaceAll("#.*", "")) == null) return;
    synchronized (Heal.class) {
      JSONObject h = db(c).optJSONObject(id);
      if (running.contains(id) || h != null && System.currentTimeMillis() - h.optLong("at") < Media.STALE) return;
      running.add(id);
    }
    POOL.execute(new Runnable() { public void run() {
      try {
        JSONObject copy = new JSONObject().put("id", id).put("icon", app.optString("icon")).put("shots", app.optJSONArray("shots") == null ? new JSONArray() : new JSONArray(app.optJSONArray("shots").toString()));
        boolean changed = Media.heal(new MediaWeb(), copy);
        synchronized (Heal.class) {
          JSONObject h = new JSONObject().put("at", System.currentTimeMillis());
          if (changed) { h.put("icon", copy.optString("icon")).put("shots", copy.optJSONArray("shots")); app.put("icon", copy.optString("icon")).put("shots", copy.optJSONArray("shots")).put("_k", Main.key(copy.optString("icon"))); }
          else if (db(c).optJSONObject(id) != null) { h = db(c).optJSONObject(id).put("at", System.currentTimeMillis()); }
          db(c).put(id, h); save(c);
        }
        Main m = Main.current; if (changed && done != null && m != null) m.ui.post(done);
      } catch (Exception e) { /* offline or blocked: nothing changed, tried again later */ }
      finally { synchronized (Heal.class) { running.remove(id); } }
    } });
  }
}
