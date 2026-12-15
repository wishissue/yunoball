package app.yunoball;

import android.content.Context;
import java.io.*;
import java.util.*;
import org.json.*;

/**
 * Our own additions, catalog/sources.txt:  link | Category | tv | name=… | pkg=… | kw=…
 * The APK carries a copy; the one on GitHub replaces it when it can be reached.
 */
final class Own {
  static final String LIST = "https://raw.githubusercontent.com/" + Main.REPO + "/main/catalog/sources.txt";

  static JSONArray parse(String text) throws JSONException {
    JSONArray out = new JSONArray();
    for (String line : text.split("\n")) {
      String[] p = line.trim().split("\\s*\\|\\s*");
      String link = p[0].replaceAll("/+$", "");
      if (!link.startsWith("https://") || !Sources.isLink(link)) continue;
      String[] path = link.substring(link.indexOf('/', 8) + 1).split("/");
      JSONObject a = new JSONObject().put("id", link).put("pkg", "").put("name", path[path.length - 1]).put("by", path[0])
          .put("sum", "From " + link.substring(8)).put("cat", p.length > 1 ? p[1] : "Other").put("ver", "").put("kw", "").put("builds", new JSONArray())
          .put("icon", link.startsWith("https://github.com/") ? "https://github.com/" + path[0] + ".png?size=256#" + path[path.length - 1] : "");
      if (link.startsWith("https://github.com/") && path.length >= 2) { // the app's own icon first, the owner's picture last
        String raw = "https://raw.githubusercontent.com/" + path[0] + "/" + path[1] + "/HEAD/";
        a.put("iconx", new JSONArray().put(raw + "fastlane/metadata/android/en-US/images/icon.png").put(raw + "metadata/en-US/images/icon.png")
            .put(raw + "app/src/main/ic_launcher-playstore.png").put(raw + "app/src/main/res/mipmap-xxxhdpi/ic_launcher.png"));
      }
      for (int i = 2; i < p.length; i++) {
        int eq = p[i].indexOf('=');
        if (p[i].equals("tv")) a.put("tv", true);
        else if (eq > 0 && p[i].startsWith("shots=")) { JSONArray s = new JSONArray(); for (String u : p[i].substring(6).split(",")) if (Media.usableLink(u)) s.put(Media.normalize(u)); a.put("shots", s).put("fixed", true); }
        else if (eq > 0 && p[i].startsWith("icon=") && Media.usableLink(p[i].substring(5))) { a.put("icon", Media.normalize(p[i].substring(5))).put("fixed", true); a.remove("iconx"); }
        else if (eq > 0) a.put(p[i].substring(0, eq), p[i].substring(eq + 1));
      }
      out.put(a);
    }
    return out;
  }
  /** Shared by every refresh and never shut down; idle threads end by themselves. */
  static final java.util.concurrent.ExecutorService VERSIONS = Main.pool(4, new java.util.concurrent.LinkedBlockingQueue<Runnable>());
  static File file(Context c) { return new File(c.getFilesDir(), "own.json"); }
  static String text(InputStream in) throws IOException { ByteArrayOutputStream o = new ByteArrayOutputStream(); Main.copy(in, o); return o.toString("UTF-8"); }

  static String read(Context c) {
    try { return file(c).exists() ? text(new FileInputStream(file(c))) : parse(text(c.getAssets().open("sources.txt"))).toString(); }
    catch (Exception e) { return "[]"; }
  }
  /** Fetches the list and each app's newest version number, asking GitHub at most every six hours per app. */
  static synchronized void refresh(Context c) throws Exception {
    String list;
    try { list = text(Main.open(LIST)); } catch (IOException e) { list = text(c.getAssets().open("sources.txt")); }
    Map<String, JSONObject> old = new HashMap<>();
    JSONArray before = new JSONArray(read(c));
    for (int i = 0; i < before.length(); i++) old.put(before.getJSONObject(i).optString("id"), before.getJSONObject(i));
    JSONArray now = parse(list);
    final java.util.List<java.util.concurrent.Future<?>> jobs = new ArrayList<>();
    for (int i = 0; i < now.length(); i++) {
      final JSONObject a = now.getJSONObject(i); JSONObject o = old.get(a.optString("id"));
      if (o != null) for (String k : new String[]{"ver", "updated", "notes", "checked", "shots", "icon_v", "media_at"}) if (o.has(k) && !(a.optBoolean("fixed") && (k.equals("shots") || k.equals("icon_v") || k.equals("media_at")))) a.put(k, o.get(k));
      if (o != null && !o.optString("sum").startsWith("From ") && a.optString("sum").startsWith("From ")) a.put("sum", o.optString("sum"));
      if (a.optString("icon_v").length() > 0 && !a.optBoolean("fixed")) a.put("icon", a.optString("icon_v"));
      jobs.add(VERSIONS.submit(new Runnable() { public void run() {
        Media.refresh(new MediaWeb(), a, System.currentTimeMillis()); // checks pictures and finds new ones, at most every three days
        if (System.currentTimeMillis() - a.optLong("checked") < 6 * 3600000L) return;
        try {
          JSONObject r = Sources.latest(a.optString("id"));
          a.put("ver", r.optString("tag_name").replaceFirst("^[vV]", "")).put("updated", Sources.day(r.optString("published_at", r.optString("released_at"))))
              .put("notes", r.optString("body", r.optString("description"))).put("checked", System.currentTimeMillis());
        } catch (Exception e) { /* keep what we knew */ }
      } }));
    }
    for (java.util.concurrent.Future<?> j : jobs) try { j.get(2, java.util.concurrent.TimeUnit.MINUTES); } catch (Exception e) { /* keep what we knew */ }
    String next = now.toString();
    // Unchanged: leave the file alone, so the merged list doesn't have to be read again.
    if (file(c).exists() && next.equals(text(new FileInputStream(file(c))))) return;
    File part = new File(file(c).getPath() + ".part");
    try (Writer w = new OutputStreamWriter(new FileOutputStream(part), "UTF-8")) { w.write(next); }
    if (!part.renameTo(file(c))) throw new IOException("could not save");
  }
  /** Adds our entries that the main catalog doesn't already list. */
  static void merge(List<JSONObject> catalog, List<JSONObject> own) {
    Set<String> have = new HashSet<>();
    for (JSONObject a : catalog) {
      have.add(a.optString("id").toLowerCase(Locale.US).replaceAll("#.*", ""));
      have.add("n:" + Match.plain(a.optString("name")));
      String p = Match.clean(a.optString("pkg")); if (!p.isEmpty()) have.add("p:" + p);
    }
    for (JSONObject a : own)
      if (!have.contains(a.optString("id").toLowerCase(Locale.US)) && !have.contains("n:" + Match.plain(a.optString("name"))) && !have.contains("p:" + a.optString("pkg"))) catalog.add(a);
  }
}
