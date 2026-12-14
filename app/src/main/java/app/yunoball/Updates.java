package app.yunoball;

import android.app.*;
import android.app.job.*;
import android.content.*;
import android.content.pm.*;
import android.os.Build;
import java.io.*;
import java.security.MessageDigest;
import org.json.*;

/** Background update check, notifications, and the one rule for what counts as an update. */
public class Updates extends JobService {
  static boolean outdated(SharedPreferences prefs, JSONObject a, PackageInfo p) {
    if (p == null) return false;
    String id = a.optString("id"), v = a.optString("ver");
    if (prefs.getBoolean("pin_" + id, false) || !v.isEmpty() && v.equals(prefs.getString("skip_" + id, ""))) return false;
    JSONObject b = Main.build(a);
    if (b != null && b.optLong("code") > 0) return b.optLong("code") > p.versionCode;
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
    boolean any = c.getSharedPreferences("y", 0).getBoolean("bgany", false); // "Check on mobile data"
    if (s.getPendingJob(1) == null) s.schedule(new JobInfo.Builder(1, new ComponentName(c, Updates.class))
        .setPeriodic(12 * 3600000L).setRequiredNetworkType(any ? JobInfo.NETWORK_TYPE_ANY : JobInfo.NETWORK_TYPE_UNMETERED).build());
  }
  /** Applies a changed network rule: the old job is replaced. */
  static void reschedule(Context c) {
    ((JobScheduler) c.getSystemService(Context.JOB_SCHEDULER_SERVICE)).cancel(1);
    schedule(c);
  }
  /** pct below 0 shows a plain message; otherwise a progress bar. */
  static void note(Context c, int id, String title, String text, int pct) {
    NotificationManager n = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
    Notification.Builder b;
    if (Build.VERSION.SDK_INT >= 26) {
      n.createNotificationChannel(new NotificationChannel("u" + id, c.getString(id == 1 ? R.string.channel_updates : R.string.channel_downloads), id == 1 ? NotificationManager.IMPORTANCE_DEFAULT : NotificationManager.IMPORTANCE_LOW));
      b = new Notification.Builder(c, "u" + id);
    } else b = new Notification.Builder(c);
    b.setSmallIcon(R.drawable.ic_download).setContentTitle(title).setContentText(text).setOnlyAlertOnce(true).setAutoCancel(true)
        // one request code per notification, so the "updates" one can carry its own extra: tapping it opens the Updates tab
        .setContentIntent(PendingIntent.getActivity(c, id, new Intent(c, Main.class).putExtra("tab", id == 1 ? 1 : -1), Build.VERSION.SDK_INT >= 23 ? 0x04000000 : 0));
    if (pct >= 0) b.setProgress(100, pct, false);
    else b.setStyle(new Notification.BigTextStyle().bigText(text)); // a long list of names expands instead of being cut
    b.setColor(Main.TC[Math.max(0, Math.min(Main.TC.length - 1, c.getSharedPreferences("y", 0).getInt("theme", 0)))][1]);
    n.notify(id, b.build());
  }
  @Override public boolean onStartJob(final JobParameters job) {
    final SharedPreferences prefs = getSharedPreferences("y", 0);
    Main.token = prefs.getString("ghtoken", "");
    if (!prefs.getBoolean("autocheck", true)) return false;
    new Thread() { public void run() {
      java.util.Set<String> found = new java.util.TreeSet<>(String.CASE_INSENSITIVE_ORDER), seen = new java.util.HashSet<>();
      java.util.List<JSONObject> apps = new java.util.ArrayList<>();
      for (String u : Sources.enabled(prefs)) try {
        File f = new File(getFilesDir(), "src_" + Integer.toHexString(u.hashCode()) + ".json");
        try { Sources.refresh(u, f, prefs); } catch (Exception e) { /* check against the saved copy */ }
        ByteArrayOutputStream o = new ByteArrayOutputStream(); Main.copy(!f.exists() && u.equals(Main.CATALOG) ? getAssets().open("seed.json") : new FileInputStream(f), o);
        JSONArray l = new JSONArray(o.toString("UTF-8"));
        for (int i = 0; i < l.length(); i++) {
          JSONObject a = l.getJSONObject(i);
          if ((!a.optBoolean("mod") || prefs.getBoolean("mods", false)) && seen.add(a.optString("id"))) apps.add(a);
        }
        if (u.equals(Main.CATALOG)) {
          try { Own.refresh(Updates.this); } catch (Exception e) { /* use the copy we have */ }
          JSONArray more = new JSONArray(Own.read(Updates.this));
          java.util.List<JSONObject> own = new java.util.ArrayList<>(); for (int i = 0; i < more.length(); i++) own.add(more.getJSONObject(i));
          Own.merge(apps, own);
        }
      } catch (Exception e) { /* next source */ }
      java.util.Map<String, PackageInfo> installed = new java.util.HashMap<>();
      for (PackageInfo p : getPackageManager().getInstalledPackages(0)) installed.put(p.packageName, p);
      java.util.Map<String, String> have = Match.find(Updates.this, prefs, apps, installed);
      for (JSONObject a : apps) {
        String p = have.get(a.optString("id"));
        if (p != null && outdated(prefs, a, installed.get(p))) found.add(a.optString("name"));
      }
      if (!found.isEmpty()) note(Updates.this, 1, found.size() == 1 ? getString(R.string.notif_one_update) : getString(R.string.notif_n_updates, found.size()), android.text.TextUtils.join(", ", found), -1);
      jobFinished(job, false);
    } }.start();
    return true;
  }
  @Override public boolean onStopJob(JobParameters job) { return true; }
}
