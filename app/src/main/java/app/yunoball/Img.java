package app.yunoball;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Many listings link to a thumbnail. This asks the same server for a picture big enough for a phone. */
final class Img {
  static final Pattern SIZE = Pattern.compile("=(?:s|w|h)(\\d+)[^/=]*$");
  static String sharp(String u, boolean shot) {
    if (u.startsWith("http://")) u = "https://" + u.substring(7); // Android blocks plain http
    if (u.contains("googleusercontent.com/")) {
      Matcher m = SIZE.matcher(u);
      if (!m.find()) return u;
      return Integer.parseInt(m.group(1)) < (shot ? 1600 : 200) ? u.substring(0, m.start()) + (shot ? "=s2048-rw" : "=s384-rw") : u;
    }
    // Wikimedia serves a PNG rendering of its SVG logos, which Android can draw.
    if (u.matches("https://upload\\.wikimedia\\.org/wikipedia/commons/\\w/\\w\\w/[^/]+\\.svg"))
      return u.replace("/commons/", "/commons/thumb/") + "/500px-" + u.substring(u.lastIndexOf('/') + 1) + ".png";
    return u;
  }
}
