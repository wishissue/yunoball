package app.yunoball;

import android.app.job.*;
import android.content.*;
import android.content.pm.*;
import android.os.Build;
import java.security.MessageDigest;
import org.json.JSONObject;

/** Background update check, notifications, and the one rule for what counts as an update. */
public class Updates extends JobService {
  static boolean outdated(SharedPreferences prefs, JSONObject a, PackageInfo p) {
    if (p == null) return false;
    String id = a.optString("id"), v = a.optString("ver");
    if (prefs.getBoolean("pin_" + id, false) || !v.isEmpty() && v.equals(prefs.getString("skip_" + id, ""))) return false;
    JSONObject b = Main.build(a);
    if (b != null && b.optLong("code") > 0) return b.optLong("code") > (Build.VERSION.SDK_INT >= 28 ? p.getLongVersionCode() : p.versionCode);
    if ((v + "\n" + p.versionName).equals(prefs.getString("tag_" + id, ""))) return false;
    return !v.isEmpty() && p.versionName != null && Main.newer(v, p.versionName);
  }
  /** Full SHA-256 of the signing certificate as AB:CD:..., or "" if it can't be read. This is what developers publish. */
  static String fingerprint(PackageInfo p) {
    if (p == null || p.signatures == null || p.signatures.length == 0) return "";
    try {
      byte[] d = MessageDigest.getInstance("SHA-256").digest(p.signatures[0].toByteArray());
      StringBuilder b = new StringBuilder();
      for (int i = 0; i < d.length; i++) { if (i > 0) b.append(':'); b.append(String.format("%02X", d[i])); }
      return b.toString();
    } catch (Exception e) { return ""; }
  }
  /** A short stored fingerprint of whoever signed a package (first 16 hex digits of SHA-256), or "" if it can't be read. */
  static String signer(PackageInfo p) { String f = fingerprint(p); return f.isEmpty() ? "" : f.replace(":", "").substring(0, 16).toLowerCase(java.util.Locale.US); }
  /** What 0.19 and earlier stored. Still accepted, so mods installed before the upgrade keep matching. */
  static String legacySigner(PackageInfo p) { return p == null || p.signatures == null || p.signatures.length == 0 ? "" : Integer.toHexString(p.signatures[0].hashCode()); }
  /** A mod shares its package name with the official app, so only the copy we installed counts as installed. */
  static boolean ours(Context c, SharedPreferences prefs, JSONObject a, String pkg) {
    String want = prefs.getString("sig_" + a.optString("id"), "");
    try { PackageInfo p = c.getPackageManager().getPackageInfo(pkg, 64); return !want.isEmpty() && (want.equals(signer(p)) || want.equals(legacySigner(p))); } catch (PackageManager.NameNotFoundException e) { return false; }
  }
  static void schedule(Context c) {
    JobScheduler s = (JobScheduler) c.getSystemService(Context.JOB_SCHEDULER_SERVICE);
    SharedPreferences prefs = c.getSharedPreferences("y", 0);
    boolean charging = prefs.getBoolean("charging", false); // "Only while charging on Wi-Fi" wins over the next one
    boolean any = prefs.getBoolean("bgany", false) && !charging; // "Check on mobile data"
    JobInfo old = s.getPendingJob(1);
    // persisted, so the check still runs after the phone restarts
    if (old == null || !old.isPersisted()) s.schedule(new JobInfo.Builder(1, new ComponentName(c, Updates.class))
        .setPeriodic(6 * 3600000L).setPersisted(true).setRequiresCharging(charging).setRequiredNetworkType(any ? JobInfo.NETWORK_TYPE_ANY : JobInfo.NETWORK_TYPE_UNMETERED).build());
  }
  /** Applies a changed network rule: the old job is replaced. */
  static void reschedule(Context c) {
    ((JobScheduler) c.getSystemService(Context.JOB_SCHEDULER_SERVICE)).cancel(1);
    schedule(c);
  }
  /** The widget's job has no constraints of its own, so it applies the same rules as job 1 by hand. */
  static boolean lightMayCheck(boolean chargingOnly, boolean mobileOk, boolean metered, boolean charging) {
    if (chargingOnly) return charging && !metered;
    return mobileOk || !metered;
  }
  @Override public boolean onStartJob(final JobParameters job) {
    final SharedPreferences prefs = getSharedPreferences("y", 0);
    if (job.getJobId() == 2) { // the light job that keeps the widget fresh, and every couple of hours looks for updates too
      Widgets.refreshNow(this);
      boolean metered = ((android.net.ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE)).isActiveNetworkMetered();
      boolean charging = ((android.os.BatteryManager) getSystemService(BATTERY_SERVICE)).isCharging();
      if (!prefs.getBoolean("autocheck", true) || System.currentTimeMillis() - prefs.getLong("lastcheck", 0) < 2 * 3600000L || !lightMayCheck(prefs.getBoolean("charging", false), prefs.getBoolean("bgany", false), metered, charging)) return false;
    }
    Main.token = prefs.getString("ghtoken", "");
    if (!prefs.getBoolean("autocheck", true)) return false;
    Installer.init(this);
    new Thread() { public void run() {
      java.util.Set<String> found = new java.util.TreeSet<>(String.CASE_INSENSITIVE_ORDER);
      try { // Yunoball's own new version: said once per release, the update card appears when the app is opened
        String tag = android.net.Uri.decode(Sources.webTag(Main.REPO));
        String mine = getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        if (!Main.testBuild(Updates.this) && Main.newer(tag, mine) && !tag.equals(prefs.getString("self_told", ""))) {
          Notes.message(Updates.this, "Yunoball " + tag.replaceFirst("^[vV]", "") + " is ready. Open Yunoball to update.");
          prefs.edit().putString("self_told", tag).apply();
        }
      } catch (Exception e) { /* offline: the next check tries again */ }
      java.util.List<String> urls = Sources.enabled(prefs);
      for (String u : urls) try {
        if (u.equals(Main.CATALOG)) try { Own.refresh(Updates.this); } catch (Exception e) { /* use the copy we have */ }
        Sources.refresh(u, Catalog.cacheOf(Updates.this, u), prefs);
      } catch (Exception e) { /* check against the saved copy */ }
      // the same phone-or-TV filter as the screen: otherwise the widget counts listings the app never shows
      java.util.List<JSONObject> apps = Main.fit(Catalog.load(Updates.this, prefs, urls, null), Main.tvMode(Updates.this, prefs));
      java.util.Map<String, PackageInfo> installed = new java.util.HashMap<>();
      for (PackageInfo p : getPackageManager().getInstalledPackages(0)) installed.put(p.packageName, p);
      java.util.Map<String, String> have = Match.find(Updates.this, prefs, apps, installed);
      java.util.List<JSONObject> mine = new java.util.ArrayList<>(); for (JSONObject a : apps) if (have.containsKey(a.optString("id"))) mine.add(a);
      try { Live.check(Updates.this, mine, 0); } catch (Throwable e) { /* the list we have still counts */ }
      java.util.List<JSONObject> ups = new java.util.ArrayList<>();
      for (JSONObject a : apps) {
        String p = have.get(a.optString("id"));
        if (p != null && outdated(prefs, a, installed.get(p))) { found.add(a.optString("name")); ups.add(a); }
      }
      Widgets.save(Updates.this, ups, have); prefs.edit().putLong("lastcheck", System.currentTimeMillis()).apply();
      if (!found.isEmpty()) Notes.updates(Updates.this, found);
      jobFinished(job, false);
    } }.start();
    return true;
  }
  @Override public boolean onStopJob(JobParameters job) { return true; }
}
