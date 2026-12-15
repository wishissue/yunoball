package app.yunoball;

import android.net.Uri;
import java.io.IOException;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.json.JSONObject;

/** Checks a project link the way a person would, then writes the request for them. */
final class AddApp {
  private AddApp() {}

  static final class Result {
    String link = "", name = "", by = "", ver = "", date = "", icon = "", desc = "", cat = "Utility", apk = "", warn = "", error = "";
    boolean tv; final List<String> shots = new ArrayList<>(); List<String> topics = new ArrayList<>();
  }

  static final Set<String> RESERVED = new HashSet<>(Arrays.asList("orgs", "topics", "sponsors", "settings", "marketplace", "features", "about", "login", "explore",
      "notifications", "collections", "trending", "pricing", "enterprise", "search", "users", "apps", "pulls", "issues", "organizations", "site", "-"));

  /** The project link inside any text a person pastes or shares: "https://github.com/owner/repo", or null. */
  static String parseLink(String text) {
    if (text == null) return null;
    Matcher m = Pattern.compile("https?://(?:www\\.)?(github\\.com|gitlab\\.com|codeberg\\.org)/([\\w.\\-]+)/([\\w.\\-]+)", Pattern.CASE_INSENSITIVE).matcher(text);
    while (m.find()) {
      String owner = m.group(2), repo = m.group(3).replaceFirst("\\.git$", "");
      if (RESERVED.contains(owner.toLowerCase(Locale.ROOT)) || repo.isEmpty()) continue;
      return "https://" + m.group(1).toLowerCase(Locale.ROOT) + "/" + owner + "/" + repo;
    }
    return null;
  }

  static final String[][] GUESS = {
      {"Browsers", "browser|web ?view|chromium|firefox|gecko"}, {"Music", "music|podcast|audio ?player|radio|lyrics|spotify"},
      {"Games", "game|emulator|retro|arcade|chess|puzzle"}, {"Privacy", "vpn|privacy|password|2fa|otp|authenticator|encrypt|tracker|firewall|adblock|ad ?block"},
      {"Reading", "e-?book|reader|manga|comic|epub|pdf|rss|news"}, {"Communication", "messag|chat|matrix|email|e-?mail|sms|xmpp|telegram|mastodon|fediverse"},
      {"Navigation", "navigation|maps?\\b|gps|openstreetmap|osm|transit"}, {"Development", "developer|terminal|ssh|git\\b|code editor|ide\\b|debug|adb|api client"},
      {"Customization", "launcher|keyboard|icon pack|theme|wallpaper|widget|customi[sz]"}, {"Media", "video|stream|player|youtube|movie|tv show|torrent|jellyfin|plex|camera|gallery|photo"},
      {"Health", "health|fitness|workout|sleep|meditation|period|medic"}, {"Education", "learn|flashcard|dictionary|language|study|education"},
      {"Money", "budget|finance|expense|wallet|bitcoin|crypto|money"}, {"Productivity", "notes?\\b|to-?do|task|calendar|journal|office|markdown|clipboard|timer"},
      {"Utility", "file ?manager|files?\\b|tool|clean|backup|sync|calculator|scanner|compass|flashlight|system"}};
  /** A category from what the project says about itself. */
  static String guessCat(String text) {
    String t = " " + (text == null ? "" : text.toLowerCase(Locale.ROOT)) + " ";
    for (String[] g : GUESS) if (Pattern.compile("(?<![a-z])(?:" + g[1] + ")").matcher(t).find()) return g[0];
    return "Utility";
  }
  static boolean guessTv(String text) { return text != null && Pattern.compile("(?i)android ?tv|leanback|fire ?tv|google tv|tv app|for tv").matcher(text).find(); }

  /** The line the approval workflow reads, then what the app found, so a maintainer needs no second look. */
  static String issueBody(Result r, String cat, boolean tv, String appVersion) {
    StringBuilder b = new StringBuilder();
    b.append("### Add this app\n\n").append(r.link).append(" | ").append(cat).append(tv ? " | tv" : "");
    if (Media.usableLink(r.icon)) b.append(" | icon=").append(r.icon);
    StringBuilder s = new StringBuilder(); for (String u : r.shots) if (Media.usableLink(u) && s.length() + u.length() < 1500) s.append(s.length() > 0 ? "," : "").append(u);
    if (s.length() > 0) b.append(" | shots=").append(s);
    b.append("\n\n");
    b.append("*Checked by Yunoball ").append(appVersion).append(" before sending. Please leave the line above as it is.*\n\n");
    b.append("- **").append(r.name).append("**").append(r.by.isEmpty() ? "" : " by " + r.by).append(r.ver.isEmpty() ? "" : ", latest " + r.ver).append("\n");
    b.append(r.apk.isEmpty() ? "- No APK in the latest release\n" : "- APK found: `" + r.apk + "`\n");
    b.append("- Icon: ").append(r.icon.isEmpty() ? "none (the first letter is shown)" : r.icon).append(", screenshots: ").append(r.shots.size()).append("\n");
    if (!r.warn.isEmpty()) b.append("- Note: ").append(r.warn).append("\n");
    return b.toString();
  }
  static String issueUrl(Result r, String cat, boolean tv, String appVersion) {
    return "https://github.com/" + Main.REPO + "/issues/new?title=" + Uri.encode("Add app: " + r.name) + "&body=" + Uri.encode(issueBody(r, cat, tv, appVersion));
  }

  /** Does the work, on a background thread. The result has either an error or everything found. */
  static Result check(String link) {
    Result r = new Result(); r.link = link;
    String[] p = Media.repoOf(link);
    if (p == null) { r.error = "That isn't a GitHub, GitLab or Codeberg project link."; return r; }
    r.name = p[2]; r.by = p[1];
    try {
      JSONObject rel = Sources.latest(link);
      r.ver = rel.optString("tag_name").replaceFirst("^[vV]", ""); r.date = Sources.day(rel.optString("published_at", rel.optString("released_at")));
    } catch (Exception e) { r.error = "Couldn't read releases for this project: " + Sources.reason(e) + "."; return r; }
    try { r.apk = Releases.resolve(new JSONObject().put("id", link))[0].replaceFirst("^.*/", ""); }
    catch (Exception e) { r.warn = "The latest releases have no APK file, so Get won't work until the developer publishes one."; }
    StringBuilder about = new StringBuilder(r.name);
    if (p[0].equals("github.com")) try {
      JSONObject j = new JSONObject(Sources.get("https://api.github.com/repos/" + p[1] + "/" + p[2]));
      if (j.optBoolean("archived")) r.warn += (r.warn.isEmpty() ? "" : " ") + "This project is archived.";
      if (!j.isNull("description")) about.append(' ').append(j.optString("description"));
      org.json.JSONArray t = j.optJSONArray("topics"); for (int i = 0; t != null && i < t.length(); i++) { r.topics.add(t.optString(i)); about.append(' ').append(t.optString(i).replace('-', ' ')); }
      if (!j.isNull("description")) r.desc = j.optString("description");
    } catch (Exception e) { /* extras only */ }
    try {
      Media.Found f = Media.discover(new MediaWeb(), p);
      r.icon = f.icon; r.shots.addAll(f.shots);
      if (!f.desc.isEmpty()) r.desc = f.desc;
      if (!f.title.isEmpty()) r.name = f.title;
      about.append(' ').append(f.desc);
    } catch (IOException e) { /* pictures are a bonus */ }
    r.cat = guessCat(about.toString()); r.tv = guessTv(about.toString());
    return r;
  }
}
