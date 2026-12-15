package app.yunoball;

import java.io.IOException;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Finds an app's icon, screenshots and short description by reading its own repository, and keeps checking that they
 * still work. Every picture must really be a picture of a sensible size before it is used. No Android classes here, so the
 * rules can be tested on any computer. A network failure never removes anything: only a clear "not found" does.
 */
final class Media {
  private Media() {}

  /** Network access. size() gives {width, height}, or null when the address is gone or is not a picture; other trouble throws. */
  interface Web { String text(String url) throws IOException; int[] size(String url) throws IOException; }

  static final class Found { String icon = "", desc = "", title = ""; final List<String> shots = new ArrayList<>(); }

  static final long STALE = 3 * 86400000L;

  static boolean okShot(int[] s) {
    if (s == null) return false;
    int lo = Math.min(s[0], s[1]), hi = Math.max(s[0], s[1]);
    return lo >= 240 && hi <= 8000 && hi <= lo * 3.6;
  }
  static boolean okIcon(int[] s) {
    if (s == null || s[0] < 48 || s[1] < 48 || s[0] > 2048 || s[1] > 2048) return false;
    double r = (double) s[0] / s[1];
    return r >= .8 && r <= 1.25;
  }

  /** {host, owner, repo} of a project link, or null. */
  static String[] repoOf(String link) {
    Matcher m = Pattern.compile("^https://(github\\.com|gitlab\\.com|codeberg\\.org)/([^/#?]+)/([^/#?]+)$").matcher(link == null ? "" : link);
    return m.find() ? new String[]{m.group(1), m.group(2), m.group(3)} : null;
  }

  /** Where a file in the repository can be downloaded from, or null for hosts we can't read files from. */
  static String raw(String[] r, String path) {
    if (r[0].equals("github.com")) return "https://raw.githubusercontent.com/" + r[1] + "/" + r[2] + "/HEAD/" + path;
    if (r[0].equals("gitlab.com")) return "https://gitlab.com/" + r[1] + "/" + r[2] + "/-/raw/HEAD/" + path;
    return null;
  }

  static final String[] LOCALES = {"fastlane/metadata/android/en-US", "fastlane/metadata/android/en", "metadata/en-US", "metadata/en"};
  static final String[] ICONS = {"images/icon.png", "images/icon.webp"};
  static final String[] ICON_FILES = {"app/src/main/ic_launcher-playstore.png", "app/src/main/res/mipmap-xxxhdpi/ic_launcher.png", "app/src/main/res/mipmap-xxhdpi/ic_launcher.png"};

  /** The picture file names inside one repository folder, as listed by the host's own pages. */
  static List<String> parseTree(String body, String dir) {
    Set<String> names = new TreeSet<>(NATURAL);
    if (body == null) return new ArrayList<>(names);
    String ext = "(?:png|jpe?g|webp)";
    Matcher a = Pattern.compile("\"path\":\"" + Pattern.quote(dir) + "/([^\"/\\\\]+\\." + ext + ")\"", Pattern.CASE_INSENSITIVE).matcher(body);
    while (a.find()) names.add(a.group(1));
    Matcher b = Pattern.compile("href=\"/[^/\"]+/[^/\"]+/blob/[^/\"]+/" + Pattern.quote(dir) + "/([^\"/?#]+\\." + ext + ")\"", Pattern.CASE_INSENSITIVE).matcher(body);
    while (b.find()) try { names.add(URLDecoder.decode(b.group(1).replace("+", "%2B"), "UTF-8")); } catch (Exception e) { }
    Matcher c = Pattern.compile("\"name\":\"([^\"/\\\\]+\\." + ext + ")\"[^{}]*\"type\":\"blob\"", Pattern.CASE_INSENSITIVE).matcher(body); // GitLab's tree API
    while (c.find()) names.add(c.group(1));
    return new ArrayList<>(names);
  }
  /** 1.png before 2.png before 10.png. */
  static final Comparator<String> NATURAL = new Comparator<String>() { public int compare(String x, String y) { return pad(x).compareToIgnoreCase(pad(y)); }
    private String pad(String s) { Matcher m = Pattern.compile("\\d+").matcher(s); StringBuffer b = new StringBuffer(); while (m.find()) m.appendReplacement(b, String.format("%08d", Long.parseLong(m.group().length() > 8 ? "99999999" : m.group()))); m.appendTail(b); return b.toString(); } };

  static String treeUrl(String[] r, String dir) throws java.io.UnsupportedEncodingException {
    if (r[0].equals("github.com")) return "https://github.com/" + r[1] + "/" + r[2] + "/tree/HEAD/" + dir;
    if (r[0].equals("gitlab.com")) return "https://gitlab.com/api/v4/projects/" + URLEncoder.encode(r[1] + "/" + r[2], "UTF-8") + "/repository/tree?per_page=50&path=" + URLEncoder.encode(dir, "UTF-8");
    return null;
  }

  static final Pattern README_SKIP = Pattern.compile("(?i)badge|shields\\.io|logo|icon|banner|sponsor|licen[cs]e|build|status|download|get-?it-?on|google-?play|play-?store|app-?store|f-?droid|workflow|coffee|ko-?fi|patreon|discord|donat|star-?history|contrib|translat|weblate|crowdin|\\.svg|\\.gif|\\.ico");
  /** Pictures a README shows, in order: ![alt](path) and <img src="path">. Badges, logos and banners are left out. */
  static List<String> readmeImages(String[] r, String readme) {
    List<String> out = new ArrayList<>(); if (readme == null) return out;
    Matcher m = Pattern.compile("!\\[([^\\]]*)\\]\\(\\s*<?([^)\\s>]+)|<img[^>]*?\\bsrc=[\"']([^\"']+)[\"']([^>]*)>", Pattern.CASE_INSENSITIVE).matcher(readme);
    while (m.find()) {
      String alt = m.group(1) != null ? m.group(1) : m.group(4) == null ? "" : m.group(4), u = m.group(2) != null ? m.group(2) : m.group(3);
      u = u.replace("&amp;", "&");
      if (README_SKIP.matcher(u + " " + alt).find()) continue;
      String full;
      if (u.startsWith("https://")) {
        Matcher b = Pattern.compile("^https://github\\.com/([^/]+)/([^/]+)/(?:blob|raw)/([^/]+)/(.+?)(?:\\?raw=true)?$").matcher(u);
        full = b.find() ? "https://raw.githubusercontent.com/" + b.group(1) + "/" + b.group(2) + "/" + b.group(3) + "/" + b.group(4) : u;
      } else if (u.startsWith("http:") || u.startsWith("//") || u.startsWith("data:") || u.contains("..")) continue;
      else { full = raw(r, u.replaceFirst("^\\./", "").replaceFirst("^/", "")); if (full == null) continue; }
      if (!out.contains(full)) out.add(full);
    }
    return out;
  }

  // ---------- searching the repository for look-alikes ----------

  static final class Listing { final List<String> files, dirs; Listing(List<String> f, List<String> d) { files = f; dirs = d; } }
  static String treeUrlAt(String[] r, String ref, String dir) throws java.io.UnsupportedEncodingException {
    if (r[0].equals("github.com")) return "https://github.com/" + r[1] + "/" + r[2] + "/tree/" + ref + (dir.isEmpty() ? "" : "/" + dir);
    return treeUrl(r, dir);
  }
  /** Sub-folders of one folder (empty dir = the top), from the same pages and the same shapes as parseTree. */
  static List<String> parseDirs(String body, String dir) {
    Set<String> out = new TreeSet<>(NATURAL); if (body == null) return new ArrayList<>(out);
    String pre = dir.isEmpty() ? "" : Pattern.quote(dir) + "/";
    String[] ps = {"\"path\":\"" + pre + "([^\"/\\\\]+)\"[^{}]*?\"contentType\":\"directory\"", "\"contentType\":\"directory\"[^{}]*?\"path\":\"" + pre + "([^\"/\\\\]+)\"",
        "\"name\":\"([^\"/\\\\]+)\"[^{}]*?\"type\":\"tree\"", "href=\"/[^/\"]+/[^/\"]+/tree/[^/\"]+/" + pre + "([^\"/?#]+)\""};
    for (String p : ps) { Matcher m = Pattern.compile(p).matcher(body); while (m.find()) out.add(m.group(1)); }
    return new ArrayList<>(out);
  }
  static Listing list(Web w, String[] r, String ref, String dir, int[] budget) throws IOException {
    if (budget[0]-- <= 0) return new Listing(new ArrayList<String>(), new ArrayList<String>());
    String body = text(w, treeUrlAt(r, ref, dir));
    return new Listing(parseTree(body, dir), parseDirs(body, dir));
  }
  private static final Pattern PICK = Pattern.compile("(?i)screen|shot|preview|home|main|phone|player|library|detail");
  /** Look-alikes first: names with screenshot-like words, then the rest in order. */
  private static List<String> ranked(List<String> names) {
    List<String> a = new ArrayList<>(), b = new ArrayList<>();
    for (String n : names) if (!README_SKIP.matcher(n).find()) (PICK.matcher(n).find() ? a : b).add(n);
    a.addAll(b); return a;
  }
  private static final Pattern SHOT_DIRS = Pattern.compile("(?i)screen ?shots?|screens|previews?|images?|assets|docs?|art|media|graphics|pictures?|metadata|fastlane|\\.github|resources?|res");
  /** Screenshots anywhere the project keeps pictures: other languages' store folders, then folders with telling names at the top. */
  static List<String> searchShots(Web w, String[] r, int[] budget, int cap) throws IOException {
    List<String> out = new ArrayList<>(); if (raw(r, "x") == null) return out;
    List<String> dirs = new ArrayList<>();
    Listing loc = list(w, r, "HEAD", "fastlane/metadata/android", budget);
    for (String d : loc.dirs) { dirs.add("fastlane/metadata/android/" + d + "/images/phoneScreenshots"); }
    Listing top = list(w, r, "HEAD", "", budget);
    for (String d : top.dirs) if (SHOT_DIRS.matcher(d).matches()) dirs.add(d);
    for (int i = 0; i < dirs.size() && out.size() < cap && budget[0] > 0; i++) {
      String dir = dirs.get(i); Listing l = list(w, r, "HEAD", dir, budget);
      for (String d : l.dirs) if (Pattern.compile("(?i)screen|shot|preview|phone").matcher(d).find() && dirs.size() < 24) dirs.add(dir + "/" + d);
      for (String n : ranked(l.files)) { if (out.size() >= cap || budget[0]-- <= 0) break; String u = raw(r, dir + "/" + n); if (okShot(size(w, u))) out.add(u); }
    }
    return out;
  }
  private static final Pattern ICON_NAME = Pattern.compile("(?i)^(ic_launcher(?!_(?:round|foreground|background|monochrome))|app_?icon|icon|logo|launcher)[^/]*\\.(?:png|webp)$");
  /** An app icon: store folders, launcher icons of the app module, then picture folders with icon-like names. */
  static String searchIcon(Web w, String[] r, int[] budget) throws IOException {
    if (raw(r, "x") == null) return "";
    List<String> dirs = new ArrayList<>(); Listing top = list(w, r, "HEAD", "", budget);
    for (String loc : LOCALES) dirs.add(loc + "/images");
    for (String mod : new String[]{"app", "mobile", "android", "androidApp", "composeApp", "phone", "client"}) if (top.dirs.contains(mod))
      for (String d : new String[]{"mipmap-xxxhdpi", "mipmap-xxhdpi", "mipmap-xhdpi"}) dirs.add(mod + "/src/main/res/" + d);
    for (String d : top.dirs) if (SHOT_DIRS.matcher(d).matches()) dirs.add(d);
    for (String dir : dirs) {
      if (budget[0] <= 0) break;
      Listing l = list(w, r, "HEAD", dir, budget);
      List<String> names = new ArrayList<>(); for (String n : l.files) if (ICON_NAME.matcher(n).matches()) names.add(n);
      Collections.sort(names, new Comparator<String>() { public int compare(String x, String y) { return x.length() - y.length(); } }); // icon.png before icon_old_copy.png
      for (String n : names) { if (budget[0]-- <= 0) break; String u = raw(r, dir + "/" + n); if (okIcon(size(w, u))) return u; }
    }
    return "";
  }

  /** Github's "blob" page links are not pictures; their raw twins are. */
  static String normalize(String u) {
    u = u == null ? "" : u.trim();
    Matcher b = Pattern.compile("^https://github\\.com/([^/]+)/([^/]+)/(?:blob|raw)/([^/]+)/(.+?)(?:\\?raw=true)?$").matcher(u);
    return b.find() ? "https://raw.githubusercontent.com/" + b.group(1) + "/" + b.group(2) + "/" + b.group(3) + "/" + b.group(4) : u;
  }
  /** Something a person typed: https, one piece, nothing that could break the request line. */
  static boolean usableLink(String u) { return u != null && u.startsWith("https://") && u.length() < 400 && !u.matches(".*[\\s,|<>\"].*"); }

  private static boolean weak(String icon) { return icon == null || icon.isEmpty() || icon.matches("^https://github\\.com/[^/]+\\.png.*"); }

  /**
   * Repairs a listing on this phone: pictures that no longer load are replaced by look-alikes from the same folder, then
   * from the rest of the repository. A profile picture as icon is treated as a missing icon. Returns true when it changed
   * something; throws on network trouble and then changes nothing.
   */
  static boolean heal(Web w, JSONObject a) throws Exception {
    String[] r = repoOf(a.optString("id").replaceAll("#.*", "")); if (r == null || raw(r, "x") == null) return false;
    int[] budget = {20}; boolean changed = false, searched = false; String found = "";
    JSONArray old = a.optJSONArray("shots"); List<String> keep = new ArrayList<>(), dead = new ArrayList<>();
    for (int i = 0; old != null && i < old.length(); i++) (okShot(size(w, old.optString(i))) ? keep : dead).add(old.optString(i));
    if (keep.isEmpty() || !dead.isEmpty()) {
      List<String> now = new ArrayList<>(keep); int want = Math.max(3, Math.min(6, (old == null ? 0 : old.length())));
      for (String d : dead) { // the folder where the lost picture used to be
        Matcher m = Pattern.compile("^(https://raw\\.githubusercontent\\.com/[^/]+/[^/]+/[^/]+/)(.+)/([^/]+)$").matcher(d);
        if (!m.find() || !m.group(1).startsWith("https://raw.githubusercontent.com/" + r[1] + "/" + r[2] + "/")) continue;
        String ref = m.group(1).replaceAll("/$", "").replaceFirst("^.*/", "");
        Listing l = list(w, r, ref, m.group(2), budget); final String lost = m.group(3);
        List<String> names = ranked(l.files); Collections.sort(names, new Comparator<String>() { public int compare(String x, String y) { return gap(x, lost) - gap(y, lost); } });
        for (String n : names) { String u = m.group(1) + m.group(2) + "/" + n; if (now.size() >= want || budget[0]-- <= 0) break; if (!now.contains(u) && !dead.contains(u) && okShot(size(w, u))) now.add(u); }
      }
      if (now.isEmpty()) { Found f = discover(w, r); now.addAll(f.shots); searched = true; found = f.icon; }
      if (!now.equals(keep) || !dead.isEmpty()) { a.put("shots", new JSONArray(now)); changed = true; }
    }
    String icon = a.optString("icon");
    if (weak(icon) || !okIcon(size(w, icon))) {
      String u = searched ? found : searchIcon(w, r, budget); // discover has just looked: don't look twice
      if (!u.isEmpty()) { a.put("icon", u); changed = true; }
    }
    return changed;
  }
  /** How different two file names are: shared start counts, so 03.png finds 04.png before intro.png. */
  static int gap(String x, String y) { int i = 0; while (i < x.length() && i < y.length() && x.charAt(i) == y.charAt(i)) i++; return Math.abs(x.length() - y.length()) + (Math.max(x.length(), y.length()) - i); }

  private static int[] size(Web w, String u) throws IOException { return u == null ? null : w.size(u); }
  private static String text(Web w, String u) throws IOException { return u == null ? null : w.text(u); }
  private static String oneLine(String s, int max) {
    if (s == null) return ""; s = s.trim().replaceAll("\\s+", " ");
    return s.length() > max || s.contains("<") ? "" : s;
  }

  /** Looks through the repository. Throws only on network trouble, never because something simply isn't there. */
  static Found discover(Web w, String[] r) throws IOException {
    Found f = new Found();
    for (String loc : LOCALES) {
      if (f.desc.isEmpty()) f.desc = oneLine(text(w, raw(r, loc + "/short_description.txt")), 200);
      if (f.title.isEmpty()) f.title = oneLine(text(w, raw(r, loc + "/title.txt")), 60);
      if (!f.desc.isEmpty() && !f.title.isEmpty()) break;
    }
    for (String loc : LOCALES) { // the app's own icon
      for (String i : ICONS) if (f.icon.isEmpty()) { String u = raw(r, loc + "/" + i); if (okIcon(size(w, u))) f.icon = u; }
      if (!f.icon.isEmpty()) break;
    }
    for (String i : ICON_FILES) if (f.icon.isEmpty()) { String u = raw(r, i); if (okIcon(size(w, u))) f.icon = u; }
    for (String loc : LOCALES) { // screenshots the developer published for stores
      String dir = loc + "/images/phoneScreenshots", t = treeUrl(r, dir);
      for (String n : parseTree(text(w, t), dir)) {
        if (f.shots.size() >= 6) break;
        String u = raw(r, dir + "/" + n);
        if (okShot(size(w, u))) f.shots.add(u);
      }
      if (!f.shots.isEmpty()) break;
    }
    if (f.shots.isEmpty()) f.shots.addAll(searchShots(w, r, new int[]{14}, 6));
    if (f.shots.isEmpty()) { // otherwise, pictures from the README, held to the same size rules
      String readme = null;
      for (String n : new String[]{"README.md", "readme.md", "Readme.md"}) if (readme == null) readme = text(w, raw(r, n));
      int tried = 0;
      for (String u : readmeImages(r, readme)) {
        if (f.shots.size() >= 4 || tried++ >= 10) break;
        if (okShot(size(w, u))) f.shots.add(u);
      }
    }
    if (f.icon.isEmpty()) f.icon = searchIcon(w, r, new int[]{12});
    return f;
  }

  /**
   * Keeps a listing's picture fields true. Checked again every three days: pictures that no longer work are dropped and the
   * repository is searched afresh. Fields: shots, icon_v (the verified icon), media_at.
   * Returns false, changing nothing, when the network got in the way.
   */
  static boolean refresh(Web w, JSONObject a, long now) {
    String[] r = repoOf(a.optString("id")); if (r == null || a.optBoolean("fixed")) return true; // pictures chosen by hand are not replaced
    long at = a.optLong("media_at");
    if (at > 0 && now - at < STALE) return true;
    try {
      JSONArray old = a.optJSONArray("shots"); List<String> keep = new ArrayList<>();
      for (int i = 0; old != null && i < old.length(); i++) if (okShot(size(w, old.optString(i)))) keep.add(old.optString(i));
      String iconV = a.optString("icon_v");
      boolean iconOk = !iconV.isEmpty() && okIcon(size(w, iconV));
      boolean plain = a.optString("sum").startsWith("From ");
      boolean complete = old != null && old.length() > 0 && keep.size() == old.length() && iconOk && !plain;
      if (!complete) {
        Found f = discover(w, r);
        if (!f.shots.isEmpty()) keep = f.shots;
        if (!f.icon.isEmpty()) { iconV = f.icon; iconOk = true; } else if (!iconOk) iconV = "";
        if (plain && !f.desc.isEmpty()) a.put("sum", f.desc);
      }
      a.put("shots", new JSONArray(keep)).put("icon_v", iconV).put("media_at", now);
      if (!iconV.isEmpty()) a.put("icon", iconV);
      return true;
    } catch (Exception e) { return false; }
  }
}
