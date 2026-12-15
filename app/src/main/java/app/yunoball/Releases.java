package app.yunoball;

import android.net.Uri;
import android.os.Build;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import org.json.*;

/** Picks the right APK for this phone from a project's releases on GitHub, GitLab or Codeberg. */
final class Releases {
  private Releases() {}

  private static String fetch(String u) throws IOException { return Sources.get(u); }

  /** GitHub releases without the API (see Sources.webTag): the newest tag first, then older ones, never a pre-release past the first. */
  private static String[] web(JSONObject a, String repo) throws Exception {
    String kw = a.optString("kw").toLowerCase(java.util.Locale.US);
    boolean strict = (a.optBoolean("mod") || a.optString("id").contains("#")) && !kw.isEmpty() && !kw.equals("apk");
    List<String> tags = new ArrayList<>();
    if (!strict) try { tags.add(Sources.webTag(repo)); } catch (IOException e) { /* the feed below still works */ }
    // The newest release usually has the file: only read the whole feed when it doesn't.
    for (String t : tags) { String[] r = of(repo, t, kw, strict); if (r != null) return r; }
    for (String t : Sources.webTags(repo)) if (!tags.contains(t) && !Uri.decode(t).matches("(?i).*(alpha|beta|rc\\d*|pre|nightly|dev|snapshot).*")) {
      String[] r = of(repo, t, kw, strict); if (r != null) return r;
    }
    return null;
  }
  private static String[] of(String repo, String tag, String kw, boolean strict) throws Exception {
    JSONArray as = Sources.webAssets(repo, tag); if (as.length() == 0) return null;
    return pick(new JSONObject().put("assets", as), false, kw, strict);
  }

  /** {download link, sha256 or ""} */
  static String[] resolve(JSONObject a) throws Exception {
    Uri u = Uri.parse(a.optString("id")); String path = u.getPath().substring(1);
    if ("github.com".equals(u.getHost())) try { String[] r = web(a, path); if (r != null) return r; } catch (Exception e) { /* try the API below */ }
    boolean gitlab = "gitlab.com".equals(u.getHost());
    String base = (gitlab ? "https://gitlab.com/api/v4/projects/" + Uri.encode(path) : ("codeberg.org".equals(u.getHost()) ? "https://codeberg.org/api/v1/repos/" : "https://api.github.com/repos/") + path) + "/releases";
    String kw = a.optString("kw").toLowerCase(java.util.Locale.US);
    // A repository that builds many apps must give the APK with this app's keyword, never just any APK.
    boolean strict = (a.optBoolean("mod") || a.optString("id").contains("#")) && !kw.isEmpty() && !kw.equals("apk");
    if (!strict && !gitlab) try { String[] r = pick(new JSONObject(fetch(base + "/latest")), false, kw, false); if (r != null) return r; }
    catch (IOException e) { if (!String.valueOf(e.getMessage()).contains("404")) throw e; }
    // Otherwise walk back through older releases until one has a matching APK.
    JSONArray all = new JSONArray(fetch(base + "?per_page=100&limit=50"));
    for (int i = 0; i < all.length(); i++) {
      JSONObject x = all.getJSONObject(i); if (x.optBoolean("draft") || x.optBoolean("prerelease") || x.optBoolean("upcoming_release")) continue;
      String[] r = pick(x, gitlab, kw, strict); if (r != null) return r;
    }
    throw new Exception("no matching APK in recent releases");
  }

  static String[] pick(JSONObject release, boolean gitlab, String kw, boolean strict) throws JSONException {
    JSONArray files = gitlab ? release.getJSONObject("assets").getJSONArray("links") : release.getJSONArray("assets");
    String best = null, sha = ""; int score = -1; boolean hit = strict;
    for (int i = 0; i < files.length(); i++) hit |= !kw.isEmpty() && files.getJSONObject(i).getString("name").toLowerCase(java.util.Locale.US).contains(kw);
    for (int i = 0; i < files.length(); i++) {
      JSONObject x = files.getJSONObject(i); String nm = x.getString("name").toLowerCase(java.util.Locale.US), link = gitlab ? x.optString("direct_asset_url", x.optString("url")) : x.optString("browser_download_url");
      if (!nm.endsWith(".apk") && !link.toLowerCase(java.util.Locale.US).endsWith(".apk") || hit && !nm.contains(kw)) continue;
      int p = abiScore(nm, Build.SUPPORTED_ABIS);
      if (p > score) { score = p; best = link; sha = x.isNull("digest") ? "" : x.optString("digest").replace("sha256:", ""); }
    }
    return best == null ? null : new String[]{best, sha};
  }

  /** Higher is better for this device; -1 means the file was built for a different processor. */
  static int abiScore(String name, String[] device) {
    String[][] marks = {{"arm64-v8a", "arm64[-_]?(v8a)?|aarch64|armv8"}, {"armeabi-v7a", "armeabi|armv7|v7a|arm32"}, {"x86_64", "x86[-_]64|x64"}, {"x86", "x86(?![-_]64)"}};
    boolean named = false; int best = -1;
    for (String[] mk : marks) {
      if (!java.util.regex.Pattern.compile(mk[1]).matcher(name).find()) continue;
      named = true;
      for (int i = 0; i < device.length; i++) if (device[i].equals(mk[0])) best = Math.max(best, 10 - i);
    }
    return named ? best : name.contains("universal") ? 3 : 2;
  }
}
