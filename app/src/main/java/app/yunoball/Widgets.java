package app.yunoball;

import android.app.ActivityManager;
import android.app.PendingIntent;
import android.app.job.JobInfo;
import android.app.job.JobScheduler;
import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.*;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.StatFs;
import android.os.SystemClock;
import android.util.LruCache;
import android.util.SizeF;
import android.widget.RemoteViews;
import java.io.File;
import java.io.InputStream;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * The Yunoball Live widget: one widget that shows whatever matters right now. A download while one is running,
 * "N apps need an update" only when there are updates, and how the phone is doing the rest of the time.
 * It reads a small snapshot the app saves, so it never waits on the network.
 */
final class Widgets {
  static final String[] LOOKS = {"Match app", "Dynamic", "Mono", "Cocoa", "Clay", "Forest", "Ocean", "Yellow"};
  static final int MATCH = 0, DYNAMIC = 1, FIRST_THEME = 2;

  static SharedPreferences prefs(Context c) { return c.getSharedPreferences("y", 0); }
  static boolean night(Context c) { return (c.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES; }
  /** The app's own Light / Dark setting wins when the widget matches the app. */
  static boolean night(Context c, int look) { int mode = prefs(c).getInt("mode", 0); return look == MATCH && mode != 0 ? mode == 2 : night(c); }

  // ---------- looks ----------
  static int lookIndex(Context c) {
    int i = prefs(c).getInt("wlook2", MATCH);
    return i == DYNAMIC && Build.VERSION.SDK_INT < 31 || i < 0 || i >= LOOKS.length ? MATCH : i;
  }
  private static Art.Look mk(int bg, int tile, int fg, int dim, int a, int onA, int b) {
    Art.Look l = new Art.Look(); l.bg = bg; l.tile = tile; l.fg = fg; l.dim = dim; l.a = a; l.onA = onA; l.b = b; return l;
  }
  static Art.Look look(Context c, int idx, boolean night) {
    if (idx == DYNAMIC && Build.VERSION.SDK_INT >= 31) { // colours from the wallpaper, resolved now
      if (night) return mk(c.getColor(android.R.color.system_neutral1_900), c.getColor(android.R.color.system_neutral1_800), c.getColor(android.R.color.system_accent1_50),
          c.getColor(android.R.color.system_neutral2_200), c.getColor(android.R.color.system_accent1_200), c.getColor(android.R.color.system_accent1_800), c.getColor(android.R.color.system_accent2_700));
      return mk(c.getColor(android.R.color.system_accent1_50), c.getColor(android.R.color.system_neutral1_10), c.getColor(android.R.color.system_accent1_900),
          c.getColor(android.R.color.system_neutral2_700), c.getColor(android.R.color.system_accent1_600), c.getColor(android.R.color.system_accent1_0), c.getColor(android.R.color.system_accent2_200));
    }
    int theme = idx >= FIRST_THEME ? idx - FIRST_THEME : prefs(c).getInt("theme", 0);
    int[] p = Main.PAL[Math.max(0, Math.min(Main.PAL.length - 1, theme))][night ? 1 : 0];
    return mk(p[1], night ? p[3] : p[0], p[4], p[5], p[8], p[9], p[10]); // the same hand-picked colours as the app
  }

  // ---------- what the widget is about right now ----------
  static Art.State state(Context c) {
    Art.State s = new Art.State();
    String run = Installer.runningId(); Integer p = run == null ? null : Installer.prog.get(run);
    if (p != null) {
      s.kind = Art.State.DOWNLOAD; String nm = Installer.names.get(run); s.name = nm == null ? "Downloading" : nm;
      s.frac = p > 100 ? 1f : Math.max(0, p) / 100f; s.waiting = p < 0 || Installer.size.get(run) == null && p <= 100;
      String ln = Installer.line(run); s.line = ln == null ? "" : ln; s.others = Math.max(0, Installer.prog.size() - 1); return s;
    }
    JSONArray up = stillDue(c);
    if (up.length() > 0) {
      s.kind = Art.State.UPDATES; s.count = up.length(); int n = Math.min(3, up.length()); s.names = new String[n]; s.keys = new String[n];
      for (int i = 0; i < n; i++) { JSONObject a = up.optJSONObject(i); s.names[i] = a.optString("n"); s.keys[i] = a.optString("k"); }
      return s;
    }
    s.kind = Art.State.IDLE; stats(c, s); return s;
  }
  private static String gb(long b) { return b >= 1073741824L ? String.format(Locale.US, "%.1f GB free", b / 1073741824.0) : (b / 1048576L) + " MB free"; }
  static void stats(Context c, Art.State s) {
    try {
      Intent b = c.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
      if (b != null) {
        int lv = b.getIntExtra("level", -1), sc = b.getIntExtra("scale", 100), st = b.getIntExtra("status", 0);
        s.battery = lv < 0 ? -1 : Math.round(lv * 100f / Math.max(1, sc)); s.charging = st == 2 || st == 5 && s.battery < 100; s.tempC = b.getIntExtra("temperature", -1) / 10f; if (s.tempC < 0) s.tempC = -1;
      }
    } catch (Throwable e) { }
    try {
      ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo(); ((ActivityManager) c.getSystemService(Context.ACTIVITY_SERVICE)).getMemoryInfo(mi);
      s.ram = mi.totalMem <= 0 ? 0 : 100 - (int) (mi.availMem * 100 / mi.totalMem); s.ramSub = gb(mi.availMem);
    } catch (Throwable e) { }
    try {
      StatFs f = new StatFs(Environment.getDataDirectory().getPath()); long t = f.getTotalBytes(), a = f.getAvailableBytes();
      s.disk = t <= 0 ? 0 : 100 - (int) (a * 100 / t); s.diskSub = gb(a);
    } catch (Throwable e) { }
    long m = SystemClock.elapsedRealtime() / 60000L, d = m / 1440, h = m / 60 % 24, mm = m % 60;
    s.uptime = d > 0 ? d + "d " + h + "h" : h > 0 ? h + "h " + mm + "m" : mm + "m";
  }

  // ---------- data the app saves ----------
  private static long code(Context c, String pkg) {
    try { android.content.pm.PackageInfo p = c.getPackageManager().getPackageInfo(pkg, 0); return Build.VERSION.SDK_INT >= 28 ? p.getLongVersionCode() : p.versionCode; }
    catch (Exception e) { return -1; }
  }
  /** Saved updates that are still true now: not skipped or pinned since, and the installed copy has not changed. */
  static JSONArray stillDue(Context c) {
    JSONArray out = new JSONArray(), up = snap(c).optJSONArray("up"); SharedPreferences pr = prefs(c);
    for (int i = 0; up != null && i < up.length(); i++) {
      JSONObject a = up.optJSONObject(i); String id = a.optString("id"), v = a.optString("v");
      if (pr.getBoolean("pin_" + id, false) || !v.isEmpty() && v.equals(pr.getString("skip_" + id, ""))) continue;
      long now = code(c, a.optString("p")); if (now < 0 || now != a.optLong("c")) continue;
      out.put(a);
    }
    return out;
  }
  static void save(Context c, List<JSONObject> up, Map<String, String> have) {
    try {
      JSONArray u = new JSONArray();
      for (JSONObject a : up) { if (u.length() >= 50) break; u.put(new JSONObject().put("id", a.optString("id")).put("n", a.optString("name")).put("k", a.optString("_k")).put("v", a.optString("ver")).put("p", have.get(a.optString("id"))).put("c", code(c, have.get(a.optString("id"))))); }
      prefs(c).edit().putString("wsnap2", new JSONObject().put("up", u).put("t", System.currentTimeMillis()).toString()).apply();
    } catch (Exception e) { }
    refreshAll(c);
  }
  static JSONObject snap(Context c) { try { return new JSONObject(prefs(c).getString("wsnap2", "{}")); } catch (Exception e) { return new JSONObject(); } }

  private static final LruCache<String, Bitmap> cache = new LruCache<>(24);
  static Bitmap icon(Context c, String key, String name, int px) {
    String ck = key + "@" + px + name; Bitmap hit = cache.get(ck); if (hit != null) return hit;
    Bitmap src = null;
    try {
      if (!key.isEmpty()) {
        File f = new File(new File(c.getCacheDir(), "ic"), key);
        BitmapFactory.Options d = new BitmapFactory.Options(); d.inSampleSize = 2;
        if (f.exists()) src = BitmapFactory.decodeFile(f.getPath(), d);
        else { InputStream in = c.getAssets().open("icons/" + key + ".png"); src = BitmapFactory.decodeStream(in, null, d); in.close(); }
      }
    } catch (Throwable e) { src = null; }
    Bitmap out = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888); Canvas cv = new Canvas(out); Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG); float r = px * .26f;
    if (src != null) { p.setShader(new BitmapShader(Bitmap.createScaledBitmap(src, px, px, true), Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)); cv.drawRoundRect(new RectF(0, 0, px, px), r, r, p); }
    else {
      p.setColor(night(c) ? 0xFF3A3A3A : 0xFFD6D6D6); cv.drawRoundRect(new RectF(0, 0, px, px), r, r, p);
      p.setColor(night(c) ? 0xFFEDEDED : 0xFF222222); p.setTextAlign(Paint.Align.CENTER); p.setTextSize(px * .5f); p.setTypeface(Typeface.DEFAULT_BOLD);
      cv.drawText(name.isEmpty() ? "?" : name.substring(0, 1).toUpperCase(), px / 2f, px / 2f - (p.ascent() + p.descent()) / 2f, p);
    }
    cache.put(ck, out); return out;
  }

  // ---------- taps ----------
  static final int PI = Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT : PendingIntent.FLAG_UPDATE_CURRENT;
  static PendingIntent openApp(Context c, String tag, int tab, boolean updateAll, String openId) {
    Intent i = new Intent(c, Main.class).setAction("app.yunoball.WIDGET").setData(Uri.parse("yunoball://w/" + tag)).setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
    if (tab >= 0) i.putExtra("tab", tab);
    if (updateAll) i.putExtra("updateAll", 1);
    if (openId != null) i.putExtra("open", openId);
    return PendingIntent.getActivity(c, tag.hashCode() + tab, i, PI);
  }

  // ---------- putting it on the screen ----------
  private static RemoteViews one(Context c, float w, float h, Art.Look lk, Art.State st) {
    RemoteViews rv = new RemoteViews(c.getPackageName(), R.layout.w_live);
    rv.setImageViewBitmap(R.id.w_img, Art.render(c, w, h, lk, st));
    rv.setContentDescription(R.id.w_img, st.describe());
    rv.setOnClickPendingIntent(R.id.w_root, openApp(c, "live", st.kind == Art.State.UPDATES ? 1 : -1, false, null));
    return rv;
  }
  static void push(Context c, AppWidgetManager m, int id) {
    try {
      Art.State st = state(c); int li = lookIndex(c); Art.Look lk = look(c, li, night(c, li)); RemoteViews rv = null;
      Bundle o = m.getAppWidgetOptions(id);
      if (Build.VERSION.SDK_INT >= 31 && o != null) {
        List<SizeF> sizes = o.getParcelableArrayList(AppWidgetManager.OPTION_APPWIDGET_SIZES);
        if (sizes != null && !sizes.isEmpty()) {
          Map<SizeF, RemoteViews> map = new HashMap<>();
          for (int i = 0; i < Math.min(3, sizes.size()); i++) map.put(sizes.get(i), one(c, sizes.get(i).getWidth(), sizes.get(i).getHeight(), lk, st));
          rv = new RemoteViews(map);
        }
      }
      if (rv == null) {
        boolean land = c.getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE;
        int w = o == null ? 0 : o.getInt(land ? AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH : AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0), h = o == null ? 0 : o.getInt(land ? AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT : AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0);
        rv = one(c, w <= 0 ? 250 : w, h <= 0 ? 110 : h, lk, st);
      }
      m.updateAppWidget(id, rv);
    } catch (Throwable e) { /* a widget must never take the app down */ }
  }
  private static final java.util.concurrent.ExecutorService DRAW = Main.pool(1, new java.util.concurrent.LinkedBlockingQueue<Runnable>());
  private static final java.util.concurrent.atomic.AtomicBoolean queued = new java.util.concurrent.atomic.AtomicBoolean();
  /** Redraws soon, on a background thread. Several requests close together become one. */
  static void refreshAll(Context context) {
    if (context == null || !queued.compareAndSet(false, true)) return;
    final Context c = context.getApplicationContext();
    DRAW.execute(new Runnable() { public void run() { queued.set(false); refreshNow(c); } });
  }
  static void refreshNow(Context c) {
    try { AppWidgetManager m = AppWidgetManager.getInstance(c); for (int id : m.getAppWidgetIds(new ComponentName(c, LiveWidget.class))) push(c, m, id); } catch (Throwable e) { }
  }

  /** An app was just installed: drop it from the saved update list and redraw now, without waiting for a full rescan. */
  static void installed(final Context c, final String id) {
    if (c == null) return;
    new Thread() { public void run() {
      try {
        JSONObject s = snap(c); JSONArray up = s.optJSONArray("up"), keep = new JSONArray();
        if (up != null) for (int i = 0; i < up.length(); i++) if (!id.equals(up.optJSONObject(i).optString("id"))) keep.put(up.optJSONObject(i));
        prefs(c).edit().putString("wsnap2", s.put("up", keep).toString()).apply();
      } catch (Exception e) { }
      refreshAll(c);
    } }.start();
  }

  // ---------- keeping the phone stats fresh, cheaply ----------
  /** One light job every 15 minutes, only while a widget is on the home screen. */
  static void schedule(Context c) {
    try { JobScheduler s = (JobScheduler) c.getSystemService(Context.JOB_SCHEDULER_SERVICE); if (s.getPendingJob(2) == null) s.schedule(new JobInfo.Builder(2, new ComponentName(c, Updates.class)).setPeriodic(15 * 60000L).setPersisted(true).build()); } catch (Throwable e) { }
  }
  /** Jobs are dropped when the app updates, so bring this one back if a widget is still on the home screen. */
  static void scheduleIfAny(Context c) {
    try { if (AppWidgetManager.getInstance(c).getAppWidgetIds(new ComponentName(c, LiveWidget.class)).length > 0) schedule(c); } catch (Throwable e) { }
  }
  static void unschedule(Context c) { try { ((JobScheduler) c.getSystemService(Context.JOB_SCHEDULER_SERVICE)).cancel(2); } catch (Throwable e) { } }

  private static long lastDl; private static boolean wasBusy;
  /** Called whenever a download moves. Throttled, and nearly free when no widget is on the screen. */
  static void downloads(Context c) {
    if (c == null) return;
    long now = System.currentTimeMillis(); boolean busy = !Installer.prog.isEmpty();
    if (busy == wasBusy && now - lastDl < 800) return;
    wasBusy = busy; lastDl = now; refreshAll(c);
  }
}
