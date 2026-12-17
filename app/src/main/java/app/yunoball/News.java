package app.yunoball;

import org.json.JSONObject;

/** The one-line "What's new" for the Updates screen, cut from release notes a listing already carries. */
final class News {
  private News() {}

  /** "" when there are no notes, or the notes belong to another version than the one on offer. */
  static String of(JSONObject a) {
    // Catalog stamps _nv with the version the notes arrived with; Live may have raised ver since.
    if (!same(a.optString("_nv"), a.optString("ver"))) return "";
    return line(a.optString("notes"));
  }

  static boolean same(String a, String b) { return a.replaceFirst("^[vV]", "").equals(b.replaceFirst("^[vV]", "")); }

  /** The first line of Markdown notes that says something: no headings, links-only lines, images or boilerplate. */
  static String line(String notes) {
    for (String raw : notes.replaceAll("(?s)<!--.*?-->", "").split("\\r?\\n")) {
      String s = raw.trim();
      if (s.isEmpty() || s.startsWith("#") || s.startsWith("|") || s.startsWith("```")) continue;
      s = s.replaceAll("!\\[[^\\]]*\\]\\([^)]*\\)", "").replaceAll("\\[([^\\]]*)\\]\\([^)]*\\)", "$1")
          .replaceAll("<[^>]+>", "").replaceAll("https?://\\S+", "")
          .replaceFirst("^(?:>\\s*)*(?:[-*+•]\\s+|\\d+[.)]\\s+)?", "").replaceAll("\\*\\*|__|`", "").replaceAll("\\s+", " ").trim();
      if (!s.matches(".*[\\p{L}].*")) continue;
      if (s.matches("(?i)(what[’']?s (new|changed)|changelog|change log|release notes|changes|highlights|full changelog)\\W*") || s.matches("(?i)full changelog.*")) continue;
      return s.length() > 140 ? s.substring(0, 139).trim() + "…" : s;
    }
    return "";
  }
}
