package app.yunoball;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import java.util.*;
import java.util.regex.Pattern;
import org.json.JSONObject;

/**
 * Which installed app belongs to which listing. Lists often carry a missing or garbled package name, and apps may
 * have been installed by another store, so the listed name alone is not enough. One installed app gets one listing.
 */
final class Match {
  static final String ORION = "com.orion.store";
  static final Pattern ID = Pattern.compile("[A-Za-z]\\w*(?:\\.[A-Za-z]\\w*)+");
  /** Endings that preview, beta and F-Droid builds add to the package name. */
  static final String[] ENDS = {".debug", ".beta", ".dev", ".alpha", ".nightly", ".preview", ".canary", ".release", ".prerelease", ".rc", ".fdroid", ".foss", ".libre", ".github"};

  /** The package name inside a listing's field, or "" when there is none worth trusting. */
  static final Pattern DOT_SPACE = Pattern.compile("\\.\\s+"), URL = Pattern.compile("https?://\\S+");
  static String clean(String s) {
    if (s.isEmpty()) return "";
    java.util.regex.Matcher m = ID.matcher(URL.matcher(DOT_SPACE.matcher(s).replaceAll(".")).replaceAll(""));
    while (m.find()) { String p = m.group(); if (!p.toLowerCase(Locale.US).endsWith(".apk") && !p.equals("com.example")) return p; }
    return "";
  }
  /** The cleaned package name of a listing; worked out once when the list is loaded (see Main.addOne). */
  static String pkgOf(JSONObject a) { String p = a.optString("_p", null); return p != null ? p : clean(a.optString("pkg")); }
  static String plain(CharSequence s) { return s.toString().toLowerCase(Locale.US).replaceAll("[^\\p{L}\\p{N}+]", ""); }

  /** Returns listing id -> installed package. */
  static Map<String, String> find(Context c, SharedPreferences prefs, List<JSONObject> apps, Map<String, PackageInfo> installed) {
    PackageManager pm = c.getPackageManager();
    Map<String, String> real = new HashMap<>(), label = new HashMap<>(), byName = new HashMap<>();
    Set<String> orion = new HashSet<>(), listed = new HashSet<>();
    for (PackageInfo p : installed.values()) {
      String k = p.packageName;
      real.put(k.toLowerCase(Locale.US), k);
      ApplicationInfo ai = p.applicationInfo;
      if (ai == null || (ai.flags & ApplicationInfo.FLAG_SYSTEM) != 0 || k.equals(c.getPackageName())) continue;
      String by = null;
      try { by = pm.getInstallerPackageName(k); } catch (Exception e) { }
      if ("com.android.vending".equals(by)) continue; // Play Store apps are matched by package name only
      if (ORION.equals(by)) orion.add(k);
      String n = plain(ai.loadLabel(pm));
      label.put(k, n);
      byName.put(n, byName.containsKey(n) ? "" : k); // two apps with one name: don't guess
    }
    Map<String, Integer> names = new HashMap<>();
    for (JSONObject a : apps) {
      listed.add(pkgOf(a).toLowerCase(Locale.US));
      String n = plain(a.optString("name")); Integer v = names.get(n); names.put(n, v == null ? 1 : v + 1);
    }

    Map<String, String> owner = new HashMap<>(); // package -> listing id
    Map<String, Integer> best = new HashMap<>();
    for (JSONObject a : apps) {
      String id = a.optString("id"), n = plain(a.optString("name")), listedPkg = pkgOf(a), low = listedPkg.toLowerCase(Locale.US);
      boolean linked = prefs.getBoolean("link_" + id, false);
      String saved = prefs.getString(id, ""), hit = installed.containsKey(saved) ? saved : null;
      int score = linked ? 5 : 4; // chosen by the person, then installed by us
      if (hit == null && !low.isEmpty()) {
        hit = real.get(low); score = 2;
        for (int i = 0; hit == null && i < ENDS.length; i++) if (!listed.contains(low + ENDS[i])) hit = real.get(low + ENDS[i]);
      }
      if (hit == null && !n.isEmpty() && names.get(n) == 1) {
        String k = byName.get(n);
        // By name alone: only for Orion installs, or when the list gives no package name at all.
        if (k != null && !k.isEmpty() && (orion.contains(k) || low.isEmpty()) && !listed.contains(k.toLowerCase(Locale.US))) { hit = k; score = 1; }
      }
      if (hit == null) continue;
      // A mod shares its package name with the official app: it must be our copy, an Orion install, or linked by hand.
      if (a.optBoolean("mod") && !linked && !orion.contains(hit) && !Updates.ours(c, prefs, a, hit)) continue;
      if (score == 2 && n.equals(label.get(hit))) score = 3;
      Integer old = best.get(hit);
      if (old == null || score > old) { best.put(hit, score); owner.put(hit, id); }
    }
    Map<String, String> out = new HashMap<>();
    for (Map.Entry<String, String> e : owner.entrySet()) out.put(e.getValue(), e.getKey());
    return out;
  }
}
