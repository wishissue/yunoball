package app.yunoball;

import android.content.Context;
import android.content.SharedPreferences;
import java.io.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import org.json.*;

/**
 * The saved app lists, merged. Each file is read once and remembered until it changes on disk: reading every list again
 * after each step of a refresh, and again after a theme change, was what made loading slow.
 */
final class Catalog {
  private Catalog() {}

  private static final class Read { final String stamp; final List<JSONObject> apps; Read(String s, List<JSONObject> a) { stamp = s; apps = a; } }
  private static final Map<String, Read> memory = new ConcurrentHashMap<>();

  static File cacheOf(Context c, String url) { return new File(c.getFilesDir(), "src_" + Integer.toHexString(url.hashCode()) + ".json"); }
  private static String stamp(File f) { return f.lastModified() + ":" + f.length(); }
  static void forget() { memory.clear(); }

  /** Enabled sources in priority order: the first one to list an app wins. counts gets each source's size. */
  static synchronized List<JSONObject> load(Context c, SharedPreferences prefs, List<String> urls, Map<String, Integer> counts) {
    List<JSONObject> out = new ArrayList<>(); Set<String> seen = new HashSet<>();
    for (String u : urls) try {
      File f = cacheOf(c, u); boolean main = u.equals(Main.CATALOG);
      String now = stamp(f) + (main ? "/" + stamp(Own.file(c)) : "");
      Read r = memory.get(u);
      if (r == null || !r.stamp.equals(now)) {
        List<JSONObject> l = new ArrayList<>();
        if (f.exists()) addFile(l, f, !Sources.builtIn(u));
        else if (main) add(l, Own.text(c.getAssets().open("seed.json")), false);
        if (main) { List<JSONObject> own = new ArrayList<>(); add(own, Own.read(c), false); Own.merge(l, own); }
        r = new Read(now, l); memory.put(u, r);
      }
      List<JSONObject> l = r.apps;
      if (!prefs.getBoolean("mods", false)) { l = new ArrayList<>(l.size()); for (JSONObject a : r.apps) if (!a.optBoolean("mod")) l.add(a); }
      if (counts != null && (f.exists() || main)) counts.put(u, l.size());
      for (JSONObject a : l) {
        String id = a.optString("id"), p = a.optString("pkg");
        if (!seen.contains(id) && (p.isEmpty() || !seen.contains(p))) out.add(a);
      }
      for (JSONObject a : l) { seen.add(a.optString("id")); if (!a.optString("pkg").isEmpty()) seen.add(a.optString("pkg")); }
    } catch (Exception e) { cacheOf(c, u).delete(); memory.remove(u); prefs.edit().remove("etag_" + u).apply(); }
    Heal.apply(c, out); Live.apply(c, out);
    return out;
  }

  private static void add(List<JSONObject> to, String json, boolean custom) throws JSONException {
    JSONArray a = new JSONArray(json);
    for (int i = 0; i < a.length(); i++) addOne(to, a.getJSONObject(i), custom);
  }
  /** Reads a saved list one app at a time, so the whole file is never in memory as bytes and text on top of the apps. */
  private static void addFile(List<JSONObject> to, File f, boolean custom) throws Exception {
    try (android.util.JsonReader r = new android.util.JsonReader(new InputStreamReader(new BufferedInputStream(new FileInputStream(f), 65536), "UTF-8"))) {
      r.beginArray();
      while (r.hasNext()) addOne(to, (JSONObject) Sources.value(r), custom);
      r.endArray();
    }
  }
  private static void addOne(List<JSONObject> to, JSONObject o, boolean custom) throws JSONException {
    o.put("custom", custom); o.put("cat", Main.normCat(o.optString("cat")));
    o.put("icon", Img.sharp(o.optString("icon"), false));
    JSONArray s = o.optJSONArray("shots"); for (int j = 0; s != null && j < s.length(); j++) s.put(j, Img.sharp(s.optString(j), true));
    JSONArray ix = o.optJSONArray("iconx");
    if (ix != null && ix.length() > 0) { String[] x = new String[ix.length()]; for (int j = 0; j < x.length; j++) x[j] = ix.optString(j); Main.alt.put(o.optString("icon"), x); }
    o.put("_k", Main.key(o.optString("icon")));
    o.put("_p", Match.clean(o.optString("pkg")));
    o.put("_n", o.optString("name").toLowerCase(Locale.ROOT)); // sorting and searching use this many times over
    o.put("_nv", o.optString("ver")); // the version these notes describe; Live may raise "ver" later
    String notes = o.optString("notes"); if (notes.length() > 6000) o.put("notes", notes.substring(0, 6000)); // release notes are the biggest text in a listing
    o.put("_h", (o.optString("name") + " " + o.optString("sum") + " " + o.optString("cat") + " " + o.optString("by") + " " + o.optString("pkg")).toLowerCase(Locale.ROOT));
    to.add(o);
  }
}
