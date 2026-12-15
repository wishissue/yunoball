package app.yunoball;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Release notes are written in GitHub's Markdown. This turns them into clean text plus a list of styled ranges
 * (Md draws them). No Android classes here, so it can be tested on any computer.
 */
final class Markdown {
  private Markdown() {}

  static final int BOLD = 0, ITALIC = 1, CODE = 2, LINK = 3, STRIKE = 4, H1 = 5, H2 = 6, H3 = 7, QUOTE = 8, ITEM = 9, BLOCK = 10;

  static final class Span {
    final int type, start, end; final String link; final int indent;
    Span(int type, int start, int end, String link, int indent) { this.type = type; this.start = start; this.end = end; this.link = link; this.indent = indent; }
  }
  static final class Doc {
    final StringBuilder text = new StringBuilder(); final List<Span> spans = new ArrayList<>();
    private void span(int type, int start, String link, int indent) { if (text.length() > start) spans.add(new Span(type, start, text.length(), link, indent)); }
  }

  private static final Pattern COMMENT = Pattern.compile("(?s)<!--.*?-->"), IMAGE = Pattern.compile("!\\[[^\\]]*\\]\\([^)]*\\)|(?i)<img[^>]*>"),
      BR = Pattern.compile("(?i)<br\\s*/?>"), TAG = Pattern.compile("</?(?:a|p|div|span|details|summary|sub|sup|b|i|em|strong|u|h[1-6]|ul|ol|li|table|tr|td|th|thead|tbody|picture|source|kbd|blockquote|code|pre|hr|center|video)\\b[^>]*>", Pattern.CASE_INSENSITIVE),
      HEADING = Pattern.compile("^(#{1,6})\\s+(.*?)\\s*#*$"), RULE = Pattern.compile("^\\s*([-*_])(\\s*\\1){2,}\\s*$"),
      ITEM_LINE = Pattern.compile("^(\\s*)([-*+]|\\d{1,3}[.)])\\s+(.*)$"), TABLE_RULE = Pattern.compile("^\\s*\\|?\\s*:?-{2,}:?\\s*(\\|\\s*:?-{2,}:?\\s*)*\\|?\\s*$"),
      MD_LINK = Pattern.compile("\\[((?:[^\\[\\]]|\\[[^\\[\\]]*\\])*)\\]\\(\\s*<?((?:[^()\\s]|\\([^()\\s]*\\))+?)>?(?:\\s+\"[^\"]*\")?\\s*\\)"),
      URL = Pattern.compile("https?://[^\\s<>\\[\\]\"`]+");

  static Doc parse(String source) {
    Doc d = new Doc();
    if (source == null) return d;
    String s = source.replace("\r\n", "\n").replace('\r', '\n');
    s = COMMENT.matcher(s).replaceAll("");
    s = IMAGE.matcher(s).replaceAll("");
    s = BR.matcher(s).replaceAll("\n");
    boolean fence = false; int fenceStart = 0; boolean blank = true;
    for (String raw : s.split("\n", -1)) {
      String trimmed = raw.trim();
      if (trimmed.startsWith("```") || trimmed.startsWith("~~~")) {
        if (fence) d.span(BLOCK, fenceStart, null, 0);
        else { newline(d); fenceStart = d.text.length(); }
        fence = !fence; blank = false; continue;
      }
      if (fence) { newline(d, fenceStart); d.text.append(raw); continue; }
      String line = TAG.matcher(raw).replaceAll("");
      trimmed = line.trim();
      if (trimmed.isEmpty() || RULE.matcher(line).matches() || TABLE_RULE.matcher(line).matches() && line.indexOf('-') >= 0 && line.indexOf('|') >= 0) {
        if (trimmed.isEmpty() && !raw.trim().isEmpty()) continue; // a line that was only HTML
        if (!blank && !(TABLE_RULE.matcher(line).matches() && line.indexOf('|') >= 0)) { d.text.append('\n'); blank = true; }
        continue;
      }
      if (d.text.length() > 0) d.text.append('\n');
      blank = false;
      int start = d.text.length();
      Matcher h = HEADING.matcher(trimmed), li = ITEM_LINE.matcher(line);
      if (h.matches()) {
        inline(d, h.group(2), 0);
        int level = h.group(1).length();
        d.span(level == 1 ? H1 : level == 2 ? H2 : H3, start, null, 0);
      } else if (li.matches()) {
        int depth = Math.min(3, li.group(1).replace("\t", "  ").length() / 2);
        String mark = li.group(2), body = li.group(3);
        if (body.startsWith("[ ] ")) { d.text.append("☐  "); body = body.substring(4); }
        else if (body.startsWith("[x] ") || body.startsWith("[X] ")) { d.text.append("☑  "); body = body.substring(4); }
        else d.text.append(Character.isDigit(mark.charAt(0)) ? mark.substring(0, mark.length() - 1) + ".  " : depth == 0 ? "•  " : "◦  ");
        inline(d, body, 0);
        d.span(ITEM, start, null, depth);
      } else if (trimmed.startsWith(">")) {
        String q = trimmed.replaceFirst("^(>\\s?)+", "").replaceFirst("^\\[!(NOTE|TIP|IMPORTANT|WARNING|CAUTION)\\]", "**$1**");
        inline(d, q, 0);
        d.span(QUOTE, start, null, 0);
      } else if (trimmed.startsWith("|") && trimmed.endsWith("|") && trimmed.length() > 1) {
        String[] cells = trimmed.substring(1, trimmed.length() - 1).split("\\|");
        for (int i = 0; i < cells.length; i++) { if (i > 0) d.text.append("  ·  "); inline(d, cells[i].trim(), 0); }
      } else inline(d, trimmed, 0);
    }
    if (fence) d.span(BLOCK, fenceStart, null, 0);
    while (d.text.length() > 0 && d.text.charAt(d.text.length() - 1) == '\n') d.text.setLength(d.text.length() - 1);
    // a span may have covered a trailing blank line that was just removed
    for (int i = d.spans.size() - 1; i >= 0; i--) {
      Span x = d.spans.get(i);
      if (x.start >= d.text.length()) d.spans.remove(i);
      else if (x.end > d.text.length()) d.spans.set(i, new Span(x.type, x.start, d.text.length(), x.link, x.indent));
    }
    return d;
  }

  private static void newline(Doc d) { if (d.text.length() > 0) d.text.append('\n'); }
  private static void newline(Doc d, int blockStart) { if (d.text.length() > blockStart) d.text.append('\n'); }

  private static boolean word(String s, int i) { return i >= 0 && i < s.length() && Character.isLetterOrDigit(s.charAt(i)); }
  private static boolean space(String s, int i) { return i < 0 || i >= s.length() || Character.isWhitespace(s.charAt(i)); }

  /** The closing mark that matches the one at `from`, or -1. */
  private static int close(String s, String mark, int from) {
    char c = mark.charAt(0);
    for (int j = from + 1; (j = s.indexOf(mark, j)) >= 0; j++) {
      if (space(s, j - 1) || s.charAt(j - 1) == '\\') continue;
      if (c == '_' && word(s, j + mark.length())) continue;
      if (mark.length() == 1 && (j + 1 < s.length() && s.charAt(j + 1) == c || s.charAt(j - 1) == c)) continue;
      while (mark.length() > 1 && j + mark.length() < s.length() && s.charAt(j + mark.length()) == c) j++; // ***both***
      return j;
    }
    return -1;
  }

  private static void inline(Doc d, String s, int depth) {
    if (depth > 6) { d.text.append(s); return; }
    int n = s.length();
    for (int i = 0; i < n; ) {
      char c = s.charAt(i);
      if (c == '\\' && i + 1 < n && "\\`*_{}[]()<>#+-.!|~".indexOf(s.charAt(i + 1)) >= 0) { d.text.append(s.charAt(i + 1)); i += 2; continue; }
      if (c == '`') {
        int ticks = 1; while (i + ticks < n && s.charAt(i + ticks) == '`') ticks++;
        int end = s.indexOf(s.substring(i, i + ticks), i + ticks);
        if (end > 0) { int at = d.text.length(); d.text.append(s.substring(i + ticks, end).trim()); d.span(CODE, at, null, 0); i = end + ticks; continue; }
        d.text.append(s, i, i + ticks); i += ticks; continue;
      }
      if (c == '[') {
        Matcher m = MD_LINK.matcher(s).region(i, n);
        if (m.lookingAt()) {
          int at = d.text.length(); String to = m.group(2), label = m.group(1);
          if (URL.matcher(label).matches()) d.text.append(label); else inline(d, label, depth + 1);
          if (to.startsWith("https://") || to.startsWith("http://")) d.span(LINK, at, to, 0); // web links only
          i = m.end(); continue;
        }
      }
      if (c == 'h' && !word(s, i - 1)) {
        Matcher m = URL.matcher(s).region(i, n);
        if (m.lookingAt()) {
          String u = m.group();
          while (u.length() > 8 && (".,;:!?'*_~".indexOf(u.charAt(u.length() - 1)) >= 0 || u.endsWith(")") && u.indexOf('(') < 0)) u = u.substring(0, u.length() - 1);
          int at = d.text.length(); d.text.append(shorten(u)); d.span(LINK, at, u, 0); i += u.length(); continue;
        }
      }
      if (c == '*' || c == '_' || c == '~') {
        boolean two = i + 1 < n && s.charAt(i + 1) == c;
        String mark = two ? "" + c + c : "" + c;
        if ((c != '~' || two) && !space(s, i + mark.length()) && !(c == '_' && word(s, i - 1))) {
          int end = close(s, mark, i + mark.length() - 1);
          if (end > i + mark.length() - 1 && end >= i + mark.length()) {
            int at = d.text.length(); inline(d, s.substring(i + mark.length(), end), depth + 1);
            d.span(c == '~' ? STRIKE : two ? BOLD : ITALIC, at, null, 0); i = end + mark.length(); continue;
          }
        }
        d.text.append(mark); i += mark.length(); continue;
      }
      d.text.append(c); i++;
    }
  }

  /** GitHub writes pull request and compare addresses as short links; so do we. */
  static String shorten(String u) {
    Matcher m = Pattern.compile("https://github\\.com/[^/]+/[^/]+/(?:pull|issues)/(\\d+)").matcher(u);
    if (m.matches()) return "#" + m.group(1);
    m = Pattern.compile("https://github\\.com/[^/]+/[^/]+/(?:compare|commit)/([^/?#]+)").matcher(u);
    if (m.matches()) return m.group(1).matches("[0-9a-f]{40}") ? m.group(1).substring(0, 7) : m.group(1);
    return u.replaceFirst("^https?://(www\\.)?", "");
  }

  /** GitHub's release feed carries the notes as rendered web page text; back to Markdown, so one renderer does both. */
  static String fromHtml(String h) {
    h = h.replaceAll("(?is)<(script|style)[^>]*>.*?</\\1>", "");
    h = h.replaceAll("(?i)<h1[^>]*>", "\n# ").replaceAll("(?i)<h2[^>]*>", "\n## ").replaceAll("(?i)<h[3-6][^>]*>", "\n### ").replaceAll("(?i)</h[1-6]>", "\n");
    h = h.replaceAll("(?i)</?(strong|b)(\\s[^>]*)?>", "**").replaceAll("(?i)</?(em|i)(\\s[^>]*)?>", "*").replaceAll("(?i)</?(del|s)(\\s[^>]*)?>", "~~");
    h = h.replaceAll("(?is)<pre[^>]*>(.*?)</pre>", "\n```\n$1\n```\n").replaceAll("(?i)</?(code|tt)(\\s[^>]*)?>", "`").replaceAll("```\\n`|`\\n```", "```");
    h = h.replaceAll("(?i)<li[^>]*>\\s*", "\n- ").replaceAll("(?i)</(p|ul|ol|div|blockquote|table)>", "\n\n").replaceAll("(?i)</tr>|<br\\s*/?>", "\n");
    h = h.replaceAll("(?is)<a\\s[^>]*href=\"(https?://[^\"]+)\"[^>]*>(.*?)</a>", "[$2]($1)");
    h = h.replaceAll("<[^>]+>", "");
    h = h.replace("&nbsp;", " ").replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"").replace("&#39;", "'").replace("&amp;", "&");
    return h.replaceAll("[ \\t]+\\n", "\n").replaceAll("\\n{3,}", "\n\n").trim();
  }

  static String unescape(String s) { return s.replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"").replace("&#39;", "'").replace("&amp;", "&"); }

  /** The section of CHANGELOG.md for one version ("0.21" or "0.21.7"), or "". */
  static String section(String changelog, String version) {
    String[] v = version.split("\\.");
    if (v.length < 2) return "";
    Matcher m = Pattern.compile("(?ms)^## " + Pattern.quote(v[0] + "." + v[1]) + "(?:\\.\\d+)?[^\\n]*\\n(.*?)(?=^## |\\z)").matcher(changelog);
    return m.find() ? m.group(1).trim() : "";
  }
}
