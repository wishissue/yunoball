package app.yunoball;

import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Build;
import android.util.JsonReader;
import android.util.JsonToken;
import java.io.*;
import java.net.*;
import org.json.*;

/** App sources. To ship another one, add a line to BUILT_IN. */
final class Sources {
  static final java.util.concurrent.atomic.AtomicInteger found = new java.util.concurrent.atomic.AtomicInteger();
  private static final java.util.Map<String, Object> locks = new java.util.concurrent.ConcurrentHashMap<>();
  static final String[][] BUILT_IN = {
    {Main.CATALOG, "Orion Store", ""},
    {"https://f-droid.org/repo", "F-Droid", ""},
    {"https://apt.izzysoft.de/fdroid/repo", "IzzyOnDroid", ""},
  };
  static boolean builtIn(String u) { for (String[] x : BUILT_IN) if (x[0].equals(u)) return true; return false; }
  static String name(String u) { if (isLink(u)) return Uri.parse(u).getPathSegments().get(1); for (String[] x : BUILT_IN) if (x[0].equals(u)) return x[1]; String h = Uri.parse(u).getHost(); return h == null ? u : h; }

  static java.util.List<String> enabled(SharedPreferences p) {
    java.util.Set<String> on = p.getStringSet("on", new java.util.HashSet<String>()); java.util.List<String> l = new java.util.ArrayList<>();
    for (String[] x : BUILT_IN) if (on.contains(x[0])) l.add(x[0]);
    for (String u : p.getStringSet("repos", new java.util.HashSet<String>())) if (on.contains(u)) l.add(u);
    return l;
  }
  static boolean isLink(String u) { Uri x = Uri.parse(u); String h = x.getHost(); return ("github.com".equals(h) || "gitlab.com".equals(h) || "codeberg.org".equals(h)) && x.getPathSegments().size() >= 2 && !u.endsWith(".json"); }
  static String get(String u) throws IOException { ByteArrayOutputStream o = new ByteArrayOutputStream(); Main.copy(Main.open(u), o); return o.toString("UTF-8"); }
  /**
   * GitHub's API allows only 60 requests an hour per network, which a few taps can use up. The normal github.com pages have no
   * such limit, so releases are read from those first and the API is only the fallback.
   */
  static String webTag(String repo) throws IOException {
    HttpURLConnection c = (HttpURLConnection) new URL("https://github.com/" + repo + "/releases/latest").openConnection();
    c.setInstanceFollowRedirects(false); c.setConnectTimeout(15000); c.setReadTimeout(30000); c.setRequestProperty("User-Agent", "Yunoball (Android)");
    int code = c.getResponseCode(); String loc = c.getHeaderField("Location"); c.disconnect();
    int i = loc == null ? -1 : loc.indexOf("/releases/tag/");
    if (code < 300 || code >= 400 || i < 0) throw new FileNotFoundException("no release");
    return loc.substring(i + 14); // still URL-encoded, as the site writes it
  }
  /** Recent release tags, newest first, from the repository's release feed. */
  static java.util.List<String> webTags(String repo) throws IOException {
    java.util.List<String> out = new java.util.ArrayList<>();
    java.util.regex.Matcher m = java.util.regex.Pattern.compile("<link[^>]*href=\"[^\"]*/releases/tag/([^\"]+)\"").matcher(get("https://github.com/" + repo + "/releases.atom"));
    while (m.find() && out.size() < 15) if (!out.contains(m.group(1))) out.add(m.group(1));
    return out;
  }
  /** The .apk files attached to one release, as {name, browser_download_url}. */
  static JSONArray webAssets(String repo, String tag) throws Exception {
    JSONArray out = new JSONArray(); java.util.Set<String> seen = new java.util.HashSet<>();
    java.util.regex.Matcher m = java.util.regex.Pattern.compile("href=\"(/[^\"]+/releases/download/[^\"]+?/([^\"/]+\\.apk))\"", java.util.regex.Pattern.CASE_INSENSITIVE).matcher(get("https://github.com/" + repo + "/releases/expanded_assets/" + tag));
    while (m.find()) if (seen.add(m.group(1))) out.put(new JSONObject().put("name", Uri.decode(m.group(2))).put("browser_download_url", "https://github.com" + m.group(1)));
    return out;
  }
  static JSONObject latest(String url) throws Exception {
    Uri u = Uri.parse(url); String path = u.getPath().substring(1);
    if ("github.com".equals(u.getHost())) try {
      JSONObject r = new JSONObject().put("tag_name", Uri.decode(webTag(path))).put("published_at", "").put("body", "");
      try { // date and notes of this release: nice to have, never required
        String[] e = entry(get("https://github.com/" + path + "/releases.atom"), r.optString("tag_name"));
        r.put("published_at", e[0]).put("body", e[1]);
      } catch (Exception e) { /* tag alone is enough */ }
      return r;
    } catch (Exception e) { /* fall back to the API */ }
    if ("gitlab.com".equals(u.getHost())) return new JSONArray(get("https://gitlab.com/api/v4/projects/" + Uri.encode(path) + "/releases")).getJSONObject(0);
    return new JSONObject(get(("codeberg.org".equals(u.getHost()) ? "https://codeberg.org/api/v1/repos/" : "https://api.github.com/repos/") + path + "/releases/latest"));
  }
  /** {date, notes as Markdown} of one tag's entry in a GitHub release feed; the newest entry when the tag isn't there. */
  static String[] entry(String feed, String tag) {
    String found = null;
    for (String e : feed.split("<entry>")) {
      if (!e.contains("</entry>")) continue;
      java.util.regex.Matcher l = java.util.regex.Pattern.compile("/releases/tag/([^\"]+)\"").matcher(e);
      if (l.find() && Markdown.unescape(java.net.URLDecoder.decode(l.group(1).replace("+", "%2B"))).equals(tag)) { found = e; break; }
      if (found == null) found = e;
    }
    if (found == null) return new String[]{"", ""};
    java.util.regex.Matcher d = java.util.regex.Pattern.compile("<updated>([^<]+)</updated>").matcher(found);
    java.util.regex.Matcher n = java.util.regex.Pattern.compile("<content type=\"html\">(.*?)</content>", java.util.regex.Pattern.DOTALL).matcher(found);
    return new String[]{d.find() ? d.group(1) : "", n.find() ? Markdown.fromHtml(Markdown.unescape(n.group(1))) : ""};
  }
  static String day(String s) { return s.length() < 10 ? "" : s.substring(0, 10); }
  static String day(long ms) { return ms <= 0 ? "" : new java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(new java.util.Date(ms)); }

  static String reason(Throwable e) {
    String m = String.valueOf(e.getMessage());
    if (e instanceof UnknownHostException || e instanceof ConnectException) return "no internet connection";
    if (e instanceof SocketTimeoutException) return "the server is too slow";
    if (m.contains("403") || m.contains("429")) return "the website is slowing down requests from your network. Try again in a few minutes";
    if (e instanceof FileNotFoundException || m.contains("404")) return "nothing found at this address";
    if (e instanceof JSONException) return "this is not a repository or app list";
    return m;
  }

  /** Downloads a source into the cache file, skipping it when the server says nothing changed. */
  static void refresh(String url, File cache, SharedPreferences prefs) throws Exception {
    Object lock; // different sources load side by side; one source never twice at once
    synchronized (locks) { lock = locks.get(url); if (lock == null) locks.put(url, lock = new Object()); }
    synchronized (lock) { fetch(url, cache, prefs); }
  }
  /** IzzyOnDroid's official mirrors, tried in this order when the main server can't be reached. */
  static final String[] IZZY = {"https://apt.izzysoft.de/fdroid/repo", "https://izzy.zw.is/fdroid/repo",
      "https://packages.codeberg.org/~izzy/fdroid/repo", "https://izzy.katastima.org/fdroid/repo"};
  static String[] hosts(String base) { return base.equals(IZZY[0]) ? IZZY : new String[]{base}; }
  private static void fetch(String url, File cache, SharedPreferences prefs) throws Exception {
    if (url.equals(Main.CATALOG)) { orion(cache, prefs); return; }
    if (isLink(url)) {
      if (cache.exists() && System.currentTimeMillis() - cache.lastModified() < 3600000) return;
      JSONObject x = latest(url); Uri u = Uri.parse(url);
      JSONObject a = new JSONObject().put("id", url).put("pkg", "").put("name", u.getPathSegments().get(1)).put("sum", "From " + u.getHost() + u.getPath())
          .put("by", u.getPathSegments().get(0)).put("cat", prefs.getString("lcat_" + url, "Other")).put("icon", "github.com".equals(u.getHost()) ? "https://github.com/" + u.getPathSegments().get(0) + ".png?size=128" : "")
          .put("ver", x.optString("tag_name").replaceFirst("^[vV]", "")).put("updated", day(x.optString("published_at", x.optString("released_at")))).put("notes", x.optString("body", x.optString("description"))).put("builds", new JSONArray());
      try { // what was found and verified last time is kept, and checked again when it is old
        if (cache.exists()) { JSONObject p = new JSONArray(Own.text(new FileInputStream(cache))).optJSONObject(0);
          if (p != null) for (String k : new String[]{"shots", "icon_v", "media_at", "sum"}) if (p.has(k) && !(k.equals("sum") && p.optString(k).startsWith("From "))) a.put(k, p.get(k)); }
        if (a.has("icon_v") && !a.optString("icon_v").isEmpty()) a.put("icon", a.optString("icon_v"));
        String mine = prefs.getString("lmed_" + url, ""); // pictures the person chose when adding it
        if (!mine.isEmpty()) { JSONObject c = new JSONObject(mine); if (!c.optString("icon").isEmpty()) a.put("icon", c.optString("icon")); if (c.optJSONArray("shots") != null && c.optJSONArray("shots").length() > 0) a.put("shots", c.optJSONArray("shots")); a.put("fixed", true); }
        Media.refresh(new MediaWeb(), a, System.currentTimeMillis());
      } catch (Exception e) { /* pictures are a bonus */ }
      try (Writer w = new OutputStreamWriter(new FileOutputStream(cache), "UTF-8")) { w.write(new JSONArray().put(a).toString()); }
      return;
    }
    boolean plain = url.endsWith(".json") && !url.endsWith("/index-v2.json");
    String base = url.replaceAll("/index-v2\\.json$", "").replaceAll("/+$", "");
    String saved = prefs.getString("etag_" + url, ""); // "server\netag": an ETag only means something to the server that sent it
    String[] hosts = plain ? new String[]{url} : hosts(base);
    HttpURLConnection c = null; int code = 0; IOException fail = null;
    for (String h : hosts) {
      try {
        c = (HttpURLConnection) new URL(plain ? h : h + "/index-v2.json").openConnection();
        c.setConnectTimeout(15000); c.setReadTimeout(60000);
        c.setRequestProperty("User-Agent", "Yunoball (Android)");
        if (cache.exists() && saved.startsWith(h + "\n")) c.setRequestProperty("If-None-Match", saved.substring(h.length() + 1));
        code = c.getResponseCode();
        if (code != 200 && code != 304) throw new IOException("server said " + code);
        if (!plain) base = h; // apps, icons and APKs then come from the server that answered
        fail = null; break;
      } catch (IOException e) { fail = e; c.disconnect(); }
    }
    if (fail != null) throw fail;
    if (code == 304) return;
    File part = new File(cache.getPath() + ".part");
    try {
      if (plain) {
        try (InputStream in = c.getInputStream()) { Main.copy(in, new FileOutputStream(part)); }
        ByteArrayOutputStream o = new ByteArrayOutputStream(); Main.copy(new FileInputStream(part), o);
        JSONArray list = new JSONArray(o.toString("UTF-8")); JSONObject first = list.optJSONObject(0);
        if (first != null && first.has("downloadUrl") && first.has("platform")) // an Orion-style list
          try (Writer w = new OutputStreamWriter(new FileOutputStream(part), "UTF-8")) { w.write(convert(list).toString()); }
      } else try (JsonReader r = new JsonReader(new InputStreamReader(c.getInputStream(), "UTF-8")); Writer w = new OutputStreamWriter(new FileOutputStream(part), "UTF-8")) {
        fdroid(r, w, base);
      }
      if (!part.renameTo(cache)) throw new IOException("could not save");
      String e = c.getHeaderField("ETag"); prefs.edit().putString("etag_" + url, e == null ? "" : (plain ? url : base) + "\n" + e).apply();
    } finally { part.delete(); }
  }

  static final String ORION = "https://raw.githubusercontent.com/RookieEnough/Orion-Data/data/apps.json";
  /**
   * Patched copies of other people's apps. Those in CLIENTS (alternative or ad-free builds of free services) are kept and
   * flagged "mod", and only show when the person turns Mods on. Patches that unlock paid features, and piracy
   * downloaders or streamers, are left out. OPEN lists open-source apps the name filter would catch by mistake.
   */
  static final java.util.regex.Pattern COPIES = java.util.regex.Pattern.compile("\\s(morphe|re-?vanced?|mod|piko|prem)\\b|community-builds|crack|netmirror|streamflix|cncverse|refreezer", 2);
  static final java.util.regex.Pattern OPEN = java.util.regex.Pattern.compile("crackededed/xtra|delwarcracker/gamedialer|rushiranpise/helper-for-morphe|morpheapp/microg-re|btimofeev/unipatcher|rookieenough/orion-store", 2);
  static final java.util.List<String> CLIENTS = java.util.Arrays.asList("com.instagram.android", "com.twitter.android", "com.reddit.frontpage", "tv.twitch.android.app",
      "com.zhiliaoapp.musically", "com.facebook.katana", "com.facebook.orca", "com.tumblr", "app.morphe.android.youtube", "com.discord", "com.pinterest",
      "com.google.android.apps.magazines", "com.kakao.talk", "com.dcinside.app.android", "com.alensw.picfolder");
  static void orion(File cache, SharedPreferences prefs) throws Exception {
    HttpURLConnection c = (HttpURLConnection) new URL(ORION).openConnection(); c.setConnectTimeout(15000); c.setReadTimeout(60000);
    String tag = prefs.getString("etag_orion2", "");
    if (cache.exists() && !tag.isEmpty()) c.setRequestProperty("If-None-Match", tag);
    int code = c.getResponseCode(); if (code == 304) return;
    if (code != 200) throw new IOException("server said " + code);
    ByteArrayOutputStream o = new ByteArrayOutputStream(); Main.copy(c.getInputStream(), o);
    JSONArray out = convert(new JSONArray(o.toString("UTF-8")));
    if (out.length() == 0) throw new IOException("the list came back empty");
    File part = new File(cache.getPath() + ".part");
    try (Writer w = new OutputStreamWriter(new FileOutputStream(part), "UTF-8")) { w.write(out.toString()); }
    if (!part.renameTo(cache)) throw new IOException("could not save");
    String e = c.getHeaderField("ETag"); prefs.edit().putString("etag_orion2", e == null ? "" : e).apply();
  }
  /** Turns an Orion-style apps.json (platform, downloadUrl, githubRepo…) into Yunoball's own shape. */
  static JSONArray convert(JSONArray in) throws JSONException {
    JSONArray out = new JSONArray(); java.util.Set<String> ids = new java.util.HashSet<>();
    for (int i = 0; i < in.length(); i++) {
      JSONObject a = in.getJSONObject(i); String os = a.optString("platform").toLowerCase();
      String gh = str(a, "githubRepo"), gl = str(a, "gitlabRepo"), repo = str(a, "repoUrl"), dl = str(a, "downloadUrl");
      if (!os.equals("android") && !os.equals("tv")) continue;
      String where = a.optString("name") + " " + gh + " " + gl + " " + repo;
      boolean mod = COPIES.matcher(where).find() && !OPEN.matcher(where).find();
      if (mod && !CLIENTS.contains(str(a, "packageName").toLowerCase())) continue;
      String link = !gh.isEmpty() ? (gh.startsWith("http") ? gh : "https://github.com/" + gh) : !gl.isEmpty() ? (gl.startsWith("http") ? gl : "https://gitlab.com/" + gl) : repo.startsWith("http") ? repo : dl;
      if (!link.startsWith("http")) continue;
      link = link.replaceAll("/+$", "").replaceAll("\\.git$", "");
      String id = ids.add(link) ? link : link + "#" + a.optString("id", "" + i);
      JSONArray builds = new JSONArray(), shots = str(a, "screenshots").isEmpty() ? new JSONArray() : a.optJSONArray("screenshots");
      if (dl.startsWith("https://") && dl.toLowerCase().endsWith(".apk")) builds.put(new JSONObject().put("abi", new JSONArray()).put("url", dl).put("sha", "").put("code", 0));
      String v = str(a, "version");
      out.put(new JSONObject().put("id", id).put("pkg", str(a, "packageName")).put("name", a.optString("name").trim()).put("by", str(a, "author")).put("sum", str(a, "description"))
          .put("cat", a.optString("category", "Utility")).put("tv", os.equals("tv")).put("icon", str(a, "icon")).put("shots", shots == null ? new JSONArray() : shots)
          .put("ver", v.equals("Latest") ? "" : v.replaceFirst("^[vV]", "")).put("size", str(a, "size")).put("kw", str(a, "releaseKeyword")).put("mod", mod).put("builds", builds));
    }
    return out;
  }
  static String str(JSONObject a, String k) { return a.isNull(k) ? "" : a.optString(k); }

  /** Reads index-v2 one package at a time, so a large index never sits in memory whole. */
  static void fdroid(JsonReader r, Writer w, String base) throws Exception {
    int n = 0; w.write('[');
    r.beginObject();
    while (r.hasNext()) {
      if (!r.nextName().equals("packages")) { r.skipValue(); continue; }
      r.beginObject();
      while (r.hasNext()) {
        String pkg = r.nextName(); Object raw = value(r); JSONObject a = null;
        try { a = app(pkg, (JSONObject) raw, base); } catch (Exception e) { /* one bad entry must not lose the source */ }
        if (a != null) { if (n++ > 0) w.write(','); w.write(a.toString()); found.incrementAndGet(); }
      }
      r.endObject();
    }
    r.endObject(); w.write(']');
    if (n == 0) throw new IOException("no apps in this repository");
  }
  static JSONObject app(String pkg, JSONObject a, String base) throws JSONException {
    JSONObject m = a.getJSONObject("metadata"), vs = a.getJSONObject("versions");
    java.util.List<JSONObject> list = new java.util.ArrayList<>();
    for (java.util.Iterator<String> k = vs.keys(); k.hasNext(); ) {
      JSONObject v = vs.getJSONObject(k.next()), mf = v.getJSONObject("manifest"), sdk = mf.optJSONObject("usesSdk");
      JSONArray ch = v.optJSONArray("releaseChannels");
      if (ch != null && ch.length() > 0 || sdk != null && sdk.optInt("minSdkVersion") > Build.VERSION.SDK_INT) continue;
      list.add(v);
    }
    if (list.isEmpty()) return null;
    java.util.Collections.sort(list, new java.util.Comparator<JSONObject>() { public int compare(JSONObject x, JSONObject y) {
      long p = x.optJSONObject("manifest").optLong("versionCode"), q = y.optJSONObject("manifest").optLong("versionCode"); return p > q ? -1 : p < q ? 1 : 0; } });
    JSONArray builds = new JSONArray(); java.util.Set<String> seen = new java.util.HashSet<>();
    for (JSONObject v : list) {
      JSONObject mf = v.getJSONObject("manifest"), f = v.getJSONObject("file"); JSONArray abi = mf.optJSONArray("nativecode"); if (abi == null) abi = new JSONArray();
      if (seen.add(abi.toString())) builds.put(new JSONObject().put("abi", abi).put("url", base + f.getString("name")).put("sha", f.optString("sha256")).put("code", mf.optLong("versionCode")));
    }
    Object news = en(list.get(0).optJSONObject("whatsNew"));
    JSONObject top = list.get(0).getJSONObject("manifest"), icon = (JSONObject) en(m.optJSONObject("icon"));
    Object name = en(m.optJSONObject("name")), sum = en(m.optJSONObject("summary"));
    JSONArray cats = m.optJSONArray("categories"), shots = new JSONArray();
    JSONObject sh = m.optJSONObject("screenshots"); JSONArray ph = sh == null ? null : (JSONArray) en(sh.optJSONObject("phone"));
    for (int i = 0; ph != null && i < Math.min(3, ph.length()); i++) shots.put(base + ph.getJSONObject(i).getString("name"));
    return new JSONObject().put("id", pkg).put("pkg", pkg).put("name", name == null ? pkg : name).put("sum", sum == null ? "" : sum)
        .put("by", m.optString("authorName")).put("cat", cats == null ? "Other" : cats.optString(0, "Other"))
        .put("tv", top.toString().contains("android.software.leanback")).put("icon", icon == null ? "" : base + icon.optString("name"))
        .put("shots", shots).put("updated", day(m.optLong("lastUpdated"))).put("license", m.optString("license")).put("notes", news == null ? "" : news).put("ver", top.optString("versionName")).put("builds", builds);
  }
  static Object en(JSONObject o) { if (o == null) return null; Object v = o.opt("en-US"); return v != null || !o.keys().hasNext() ? v : o.opt(o.keys().next()); }
  static Object value(JsonReader r) throws Exception {
    JsonToken t = r.peek();
    if (t == JsonToken.BEGIN_OBJECT) { JSONObject o = new JSONObject(); r.beginObject(); while (r.hasNext()) { String k = r.nextName(); o.put(k, value(r)); } r.endObject(); return o; }
    if (t == JsonToken.BEGIN_ARRAY) { JSONArray a = new JSONArray(); r.beginArray(); while (r.hasNext()) a.put(value(r)); r.endArray(); return a; }
    if (t == JsonToken.BOOLEAN) return r.nextBoolean();
    if (t == JsonToken.NULL) { r.nextNull(); return JSONObject.NULL; }
    String s = r.nextString(); if (t == JsonToken.NUMBER) try { return Long.parseLong(s); } catch (NumberFormatException e) { return Double.parseDouble(s); }
    return s;
  }
}
