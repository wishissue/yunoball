package app.yunoball;

import android.content.Context;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.InsetDrawable;
import android.graphics.drawable.RippleDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.view.WindowInsets;
import android.view.animation.DecelerateInterpolator;
import android.view.inputmethod.InputMethodManager;
import android.widget.BaseAdapter;
import android.widget.CheckBox;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ScrollView;
import android.widget.TextView;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.PriorityBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * Yunoball. One theme: Dinoy (calm, black and white, Material 3 shapes).
 * Everything is built in code, so the whole look lives in the tokens and helpers below.
 */
public class Main extends Activity {
  static final String REPO = "wishissue/yunoball";
  /** Where the Donate buttons go. */
  static final String DONATE = "https://ko-fi.com/wishismachine";
  static final String CATALOG = "https://raw.githubusercontent.com/" + REPO + "/data/catalog.json";
  static int resumeTab;
  /** Optional GitHub personal access token (Settings). Sent only to api.github.com, to lift the anonymous rate limit. */
  static volatile String token = "";

  // ---------- categories: name, icon ----------
  static final String[] CN = {"Utility", "Media", "Productivity", "Music", "Customization", "Privacy", "Games", "Reading", "Social", "Development", "Anime", "Health", "Browsers", "Education", "Internet", "System", "Graphics", "Navigation", "Money", "Communication"};
  static final int[] CI = {R.drawable.ic_wrench, R.drawable.ic_play, R.drawable.ic_tasks, R.drawable.ic_music, R.drawable.ic_sparkle, R.drawable.ic_shield, R.drawable.ic_gamepad,
      R.drawable.ic_book, R.drawable.ic_chat, R.drawable.ic_code, R.drawable.ic_star, R.drawable.ic_heart, R.drawable.ic_globe, R.drawable.ic_cap,
      R.drawable.ic_globe, R.drawable.ic_wrench, R.drawable.ic_sparkle, R.drawable.ic_globe, R.drawable.ic_database, R.drawable.ic_chat};

  static int ci(String c) { for (int i = 0; i < CN.length; i++) if (CN[i].equalsIgnoreCase(c)) return i; return -1; }
  static int catIcon(String c) { if (c.equals("Mods")) return R.drawable.ic_flag; if (c.equals("TV")) return R.drawable.ic_tv; if (c.equals("All")) return R.drawable.ic_store; if (c.equals("Favorites")) return R.drawable.ic_heart; int i = ci(c); return i < 0 ? R.drawable.ic_apps : CI[i]; }
  static String normCat(String c) {
    String l = c == null ? "" : c.trim().toLowerCase();
    if (l.isEmpty()) return "Other";
    if (l.equals("educational")) return "Education";
    if (l.equals("tv") || l.equals("streaming")) return "Media";
    if (l.equals("tools")) return "Utility";
    if (l.contains("multimedia") || l.contains("video")) return "Media";
    if (l.contains("health")) return "Health";
    if (l.contains("education")) return "Education";
    if (l.equals("security") || l.contains("password")) return "Privacy";
    if (l.equals("theming") || l.contains("launcher")) return "Customization";
    if (l.equals("writing") || l.equals("time") || l.contains("note")) return "Productivity";
    if (l.contains("phone") || l.contains("messag") || l.contains("email")) return "Communication";
    if (l.equals("connectivity")) return "Internet";
    if (l.equals("browser")) return "Browsers";
    return Character.toUpperCase(l.charAt(0)) + l.substring(1);
  }

  // ---------- state ----------
  /** One set of pools for the whole process, never one per screen: a recreated screen must not leave threads behind. Idle threads end by themselves. */
  static ThreadPoolExecutor pool(int n, java.util.concurrent.BlockingQueue<Runnable> q) {
    ThreadPoolExecutor p = new ThreadPoolExecutor(n, n, 20, TimeUnit.SECONDS, q, new ThreadPoolExecutor.DiscardPolicy());
    p.allowCoreThreadTimeOut(true); return p;
  }
  static final ExecutorService bg = pool(2, new java.util.concurrent.LinkedBlockingQueue<Runnable>());
  static volatile Main current;
  boolean resumed; Snack snack; final List<Pop> pops = new ArrayList<>(); Pop conflictPop;
  static final AtomicLong SEQ = new AtomicLong();
  /** Image jobs: visible things first (priority), newest request first within a priority. */
  static abstract class Job implements Runnable, Comparable<Job> {
    final int pri; final long seq = SEQ.incrementAndGet();
    Job(int p) { pri = p; }
    public int compareTo(Job o) { return pri != o.pri ? pri - o.pri : (seq < o.seq ? 1 : -1); }
  }
  static final ThreadPoolExecutor img = pool(4, new PriorityBlockingQueue<Runnable>()), shotPool = pool(2, new PriorityBlockingQueue<Runnable>());
  String libSig = ""; int dataVersion;
  final Handler ui = new Handler(Looper.getMainLooper());
  final List<JSONObject> all = new ArrayList<>(), shown = new ArrayList<>(), upList = new ArrayList<>(), libList = new ArrayList<>();
  final Set<String> upIds = new HashSet<>(), libIds = new HashSet<>(); static final Set<String> ready = Collections.newSetFromMap(new ConcurrentHashMap<String, Boolean>());
  static final Map<String, Integer> plates = new ConcurrentHashMap<>(); final Map<String, Integer> catCount = new HashMap<>();
  final List<String> cats = new ArrayList<>();
  final List<BaseAdapter> adapters = new ArrayList<>();
  final List<ListView> lists = new ArrayList<>();
  final Set<Action> actions = Collections.newSetFromMap(new WeakHashMap<Action, Boolean>());
  final Set<Wave> waves = Collections.newSetFromMap(new WeakHashMap<Wave, Boolean>());
  Map<String, PackageInfo> inst = new HashMap<>();
  volatile Map<String, String> have = new HashMap<>(); // listing id -> installed package
  static final android.util.LruCache<String, Bitmap> bmps = new android.util.LruCache<String, Bitmap>((int) Math.min(48 << 20, Runtime.getRuntime().maxMemory() / 6)) {
    @Override protected int sizeOf(String k, Bitmap b) { return b.getByteCount(); }
  };

  SharedPreferences prefs;
  FrameLayout rootF, content, detailLayer, secret; NavBar nav; int side, sideR, keyboard;
  final View[] pages = new View[4];
  int tab, top, bot;
  // theme tokens (Dinoy: neutral black and white, tonal surfaces)
  boolean dark, anim, tv, dataReady;
  int bg0, sc, sch, schh, fg, dim, line, outline, pri, onPri, secC, ter, onTer;
  Typeface tfR, tfM, tfB, tfX, tfD;
  String cat = "All", query = ""; JSONObject sel;
  LinearLayout dyn, statusBox, body, upHead, libHead, chipRow; HorizontalScrollView chipScroll;
  Btn detailBtn; TextView stateLine; View detailTrash; EditText search; ImageView clearBtn;
  int taps; long lastTap, lastTick;
  ListView storeList;

  // ---------- tiny UI toolkit ----------
  int dp(float v) { return (int) (v * getResources().getDisplayMetrics().density + .5f); }
  int dur(int ms) { return anim ? ms : 0; }

  static final String[] TN = {"Mono", "Cocoa", "Clay", "Forest", "Ocean", "Yellow"};
  /** {light, dark} per theme: bg0, sc, sch, schh, fg, dim, line, outline, pri, onPri, secC, ter, onTer. Each one is picked by hand. */
  static final int[][][] PAL = {
      {{0xFFFFFFFF, 0xFFF4F4F4, 0xFFEDEDED, 0xFFE5E5E5, 0xFF0D0D0D, 0xFF5F5F5F, 0xFFE6E6E6, 0xFFC4C4C4, 0xFF0D0D0D, 0xFFFFFFFF, 0xFFE3E3E3, 0xFF0D0D0D, 0xFFFFFFFF},
       {0xFF000000, 0xFF141414, 0xFF1C1C1C, 0xFF262626, 0xFFF2F2F2, 0xFFA0A0A0, 0xFF262626, 0xFF4A4A4A, 0xFFF2F2F2, 0xFF0A0A0A, 0xFF333333, 0xFFF2F2F2, 0xFF0A0A0A}},
      {{0xFFFCFAF9, 0xFFF4F1EF, 0xFFEEEAE8, 0xFFE7E2DF, 0xFF201C1A, 0xFF655D59, 0xFFE9E4E1, 0xFFCCC4C0, 0xFF7B5E52, 0xFFFFFFFF, 0xFFEFE2DB, 0xFFDCE5D3, 0xFF2C3A25},
       {0xFF141211, 0xFF1E1B1A, 0xFF252220, 0xFF302C29, 0xFFEDE7E4, 0xFFADA39E, 0xFF2D2927, 0xFF4D4743, 0xFFD9B9AB, 0xFF3B2A22, 0xFF453631, 0xFF3B4634, 0xFFD8E6CC}},
      {{0xFFFAF9F5, 0xFFF0EEE6, 0xFFE9E6DB, 0xFFE0DCCF, 0xFF1F1E1D, 0xFF66635C, 0xFFE5E1D5, 0xFFCBC6B8, 0xFFB4532F, 0xFFFFFFFF, 0xFFF6DDD1, 0xFFB4532F, 0xFFFFFFFF},
       {0xFF1F1E1D, 0xFF2A2927, 0xFF32312E, 0xFF3D3B37, 0xFFF0EEE6, 0xFFB0ADA3, 0xFF3A3834, 0xFF55524B, 0xFFE58A6A, 0xFF3A1509, 0xFF55342A, 0xFFE58A6A, 0xFF3A1509}},
      {{0xFFF9FAF7, 0xFFF0F2EC, 0xFFEAEDE6, 0xFFE2E6DD, 0xFF1B1D19, 0xFF5C6158, 0xFFE4E7DF, 0xFFC4C9BD, 0xFF4C6B4F, 0xFFFFFFFF, 0xFFDEE8D8, 0xFFF0E4C8, 0xFF3F3417},
       {0xFF121411, 0xFF1B1E19, 0xFF222520, 0xFF2C3029, 0xFFE4E6DF, 0xFFA5AA9F, 0xFF292D26, 0xFF464C41, 0xFFA9C9A6, 0xFF16301A, 0xFF31402F, 0xFF4A422A, 0xFFEFE2BC}},
      {{0xFFFAFAFC, 0xFFF1F2F5, 0xFFEBECF0, 0xFFE3E5EA, 0xFF1A1C1F, 0xFF5B5F66, 0xFFE5E6EB, 0xFFC4C7CF, 0xFF49648C, 0xFFFFFFFF, 0xFFDFE5F0, 0xFFF4E2D6, 0xFF4A2E1E},
       {0xFF121316, 0xFF1B1C20, 0xFF222327, 0xFF2C2E33, 0xFFE4E4E8, 0xFFA6A8AF, 0xFF292B30, 0xFF464950, 0xFFAFC3E3, 0xFF18304F, 0xFF333C4D, 0xFF4D3D32, 0xFFF5DECF}},
      {{0xFFFDFBF5, 0xFFF5F2E9, 0xFFEFECE1, 0xFFE8E4D7, 0xFF1E1C16, 0xFF625E52, 0xFFE9E5D8, 0xFFCAC5B3, 0xFF756222, 0xFFFFFFFF, 0xFFF3E8BF, 0xFFDAE7E0, 0xFF1F3A31},
       {0xFF14130F, 0xFF1D1C17, 0xFF24231D, 0xFF2F2D26, 0xFFEAE6DA, 0xFFACA797, 0xFF2C2A23, 0xFF4A473C, 0xFFD8C47C, 0xFF352C00, 0xFF453E22, 0xFF2D433B, 0xFFCFE6DC}},
  };
  static int mix(int a, int b, float k) { return Color.rgb((int) (Color.red(a) + (Color.red(b) - Color.red(a)) * k), (int) (Color.green(a) + (Color.green(b) - Color.green(a)) * k), (int) (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * k)); }
  int theme() { return Math.max(0, Math.min(PAL.length - 1, prefs.getInt("theme", 0))); }
  void corners(GradientDrawable g, float r) { shape(g, theme(), r); }
  void shape(GradientDrawable g, int t, float r) {
    if (r >= 100) { g.setCornerRadius(dp(r)); return; } // pills stay pills
    float[] q = Shapes.radii(t, r); for (int i = 0; i < q.length; i++) q[i] = dp(q[i]);
    g.setCornerRadii(q);
  }
  /** Mono and Clay keep their solid accent blocks; the other themes use quiet containers. */
  boolean soft() { int t = theme(); return t != 0 && t != 2; }
  void tokens(boolean d) {
    dark = d; int[] c = PAL[theme()][d ? 1 : 0];
    bg0 = c[0]; sc = c[1]; sch = c[2]; schh = c[3]; fg = c[4]; dim = c[5]; line = c[6]; outline = c[7]; pri = c[8]; onPri = c[9]; secC = c[10]; ter = c[11]; onTer = c[12];
  }
  private static final Map<String, Typeface> FONTS = new HashMap<>();
  Typeface font(String f, Typeface fallback) {
    Typeface t = FONTS.get(f);
    if (t == null) try { FONTS.put(f, t = Typeface.createFromAsset(getAssets(), "fonts/" + f)); } catch (Exception e) { return fallback; }
    return t;
  }

  GradientDrawable rr(int c, float r) { GradientDrawable g = new GradientDrawable(); g.setColor(c); corners(g, r); return g; }
  Drawable ripple(Drawable content, float r, int rc) {
    GradientDrawable mask = new GradientDrawable(); mask.setColor(0xFF000000); corners(mask, r);
    return new RippleDrawable(ColorStateList.valueOf(rc), content, mask);
  }
  Drawable ripple(Drawable content, float r) { return ripple(content, r, Fx.alpha(fg, .12f)); }
  /** A tonal surface that responds to touch. */
  Drawable surf(int fill, float r) { return ripple(rr(fill, r), r); }
  Drawable ico(int res, int color) { Drawable d = getResources().getDrawable(res, null).mutate(); d.setTint(color); return d; }
  ImageView iconView(int res, int color) { ImageView v = new ImageView(this); v.setImageDrawable(ico(res, color)); v.setScaleType(ImageView.ScaleType.FIT_CENTER); return v; }
  /** w: 0 regular, 1 medium, 2 bold, 3 extra bold, 4 display (Bagel Fat One). */
  TextView tx(String s, float size, int w, int color) {
    TextView t = new TextView(this); t.setText(s); t.setTextSize(size); t.setTextColor(color);
    t.setTypeface(w == 0 ? tfR : w == 1 ? tfM : w == 2 ? tfB : w == 3 ? tfX : tfD); t.setIncludeFontPadding(false); return t;
  }
  TextView tx(String s, float size, int w) { return tx(s, size, w, fg); }
  /** Like tx, but shrinks down to min before it would ever be cut off. */
  TextView fit(String s, float size, int w, int color, float min) {
    TextView t = new FitText(this, min); t.setText(s); t.setTextSize(size); t.setTextColor(color); t.setTypeface(w == 1 ? tfM : w == 2 ? tfB : tfX); t.setIncludeFontPadding(false); return t;
  }
  TextView dimTx(String s, float size, int w) { return tx(s, size, w, dim); }
  LinearLayout box(int o) { LinearLayout l = new LinearLayout(this); l.setOrientation(o); return l; }
  LinearLayout.LayoutParams lp(int w, int h, float l, float t, float r, float b) {
    LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(w, h); p.setMargins(dp(l), dp(t), dp(r), dp(b)); return p;
  }
  View gap(float h) { View v = new View(this); v.setLayoutParams(new LinearLayout.LayoutParams(1, dp(h))); return v; }
  /** Clickable with a gentle press. The ripple is on the background; this only adds the click. */
  void askNotify() { if (Build.VERSION.SDK_INT >= 33) requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 1); }
  /** Keeps the icon cache under 100 MB, dropping the oldest first. */
  void trimIcons() {
    File[] f = new File(getCacheDir(), "ic").listFiles(); if (f == null) return;
    java.util.Arrays.sort(f, new Comparator<File>() { public int compare(File x, File y) { return Long.valueOf(y.lastModified()).compareTo(x.lastModified()); } });
    long total = 0; for (File x : f) { total += x.length(); if (total > 100L << 20) { x.delete(); ready.remove(x.getName()); } }
  }
  void tap(View v, final Runnable r) {
    if (Build.VERSION.SDK_INT >= 23) { // visible focus for D-pad and keyboard
      GradientDrawable ring = new GradientDrawable(); ring.setCornerRadius(dp(24)); ring.setStroke(dp(2), fg);
      android.graphics.drawable.StateListDrawable sl = new android.graphics.drawable.StateListDrawable(); sl.addState(new int[]{android.R.attr.state_focused}, ring); v.setForeground(sl);
    }
    v.setFocusable(true); v.setClickable(true);
    v.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View x) { r.run(); } });
  }
  void lift(View v) { Fx.press(v, anim, .97f); }
  /** 48dp touch target, 40dp circle. kind 0 plain, 1 tonal, 2 filled. */
  FrameLayout iconBtn(int res, int kind, String desc, final Runnable r) {
    FrameLayout f = new FrameLayout(this); f.setLayoutParams(new ViewGroup.LayoutParams(dp(48), dp(48)));
    int fill = kind == 1 ? secC : kind == 2 ? pri : 0;
    Drawable d = ripple(rr(fill, 100), 100, Fx.alpha(kind == 2 ? onPri : fg, .14f));
    f.setBackground(new InsetDrawable(d, dp(4)));
    f.addView(iconView(res, kind == 2 ? onPri : fg), new FrameLayout.LayoutParams(dp(22), dp(22), Gravity.CENTER));
    f.setContentDescription(desc); tap(f, r); return f;
  }
  void toast(final String s) {
    ui.post(new Runnable() { public void run() {
      Main m = current;
      if (m != null && m.resumed) Snack.show(m, s); else Installer.later = s; // shown when Yunoball is in front again
    } });
  }
  void web(String u) { try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(u))); } catch (Exception e) { toast(u); } }
  String n(int v) { return NumberFormat.getInstance().format(v); }
  static String key(String u) { return u.isEmpty() ? "" : Integer.toHexString(u.hashCode()) + "_" + u.length(); }
  HorizontalScrollView hscroll(View child) {
    HorizontalScrollView h = new HorizontalScrollView(this); h.setHorizontalScrollBarEnabled(false); h.setOverScrollMode(View.OVER_SCROLL_NEVER); h.setClipChildren(false); h.addView(child); return h;
  }

  void act(JSONObject a) {
    String id = a.optString("id");
    if (Installer.prog.containsKey(id)) { toast("Cancelling…"); Installer.cancel(id); return; }
    if (libIds.contains(id) && !upIds.contains(id)) { openApp(a); return; }
    askThenInstall(a);
  }
  boolean canInstall() { return Build.VERSION.SDK_INT < 26 || getPackageManager().canRequestPackageInstalls(); }
  /** One clear "install this?" question before anything downloads (can be switched off in Settings). */
  void askThenInstall(final JSONObject a) {
    if (!canInstall() || !prefs.getBoolean("askinstall", true)) { enqueue(a); return; } // without the permission, enqueue asks for it first
    boolean up = upIds.contains(a.optString("id")); String v = a.optString("ver"), size = a.optString("size");
    new Pop(this, up ? R.drawable.ic_arrow_up : R.drawable.ic_download, (up ? "Update " : "Install ") + a.optString("name") + "?",
        (v.isEmpty() ? "Latest version" : "Version " + v) + (size.isEmpty() ? "" : "  ·  " + size) + "\nYou can cancel at any point.")
        .button(up ? "Update" : "Install", new Runnable() { public void run() { enqueue(a); } })
        .button("Cancel", null).open();
  }
  /** Before anything downloads: explain the one switch Android needs, send the person there, and carry on when they come back. */
  void permissionDialog(final String pend, String what) {
    new Pop(this, R.drawable.ic_shield, "Allow installing apps",
        "Android needs your OK before Yunoball can install " + what + ".\n\nTap Continue, switch on \u201cAllow from this source\u201d, then press Back. Yunoball carries on by itself.")
        .button("Continue", new Runnable() { public void run() {
          prefs.edit().putString("pend", pend).apply();
          try { startActivity(new Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + getPackageName()))); }
          catch (Exception e) { try { startActivity(new Intent(android.provider.Settings.ACTION_SECURITY_SETTINGS)); } catch (Exception x) { prefs.edit().remove("pend").apply(); toast("Open Settings > Apps > Special access > Install unknown apps."); } } } })
        .button("Not now", null).open();
  }
  /** Back from the settings page: if the switch is on, reopen the app and start where the person left off. */
  void resumePending() {
    final String p = prefs.getString("pend", ""); if (p.isEmpty() || !dataReady) return;
    prefs.edit().remove("pend").apply();
    if (!canInstall()) { toast("Installing is still switched off, so nothing was downloaded."); return; }
    if (p.equals("*")) { updateAllNow(); return; }
    if (p.equals("self")) { selfUpdate(true); return; }
    if (p.equals("restore")) { offerRestore(); return; }
    for (JSONObject a : all) if (a.optString("id").equals(p)) { if (sel == null || !p.equals(sel.optString("id"))) openDetail(a); enqueue(a); return; }
  }

  // ---------- image loading ----------
  void loadPic(final Pic v, String raw, final int px, String name, final int pri) {
    final String u = raw == null ? "" : raw.trim().replaceFirst("^http://", "https://");
    v.bind(u, name);
    if (u.isEmpty()) { if (v.onFail != null) ui.post(v.onFail); return; }
    final String ck = u + "@" + px;
    Bitmap c = bmps.get(ck);
    if (c != null) { Integer pl = plates.get(ck); v.setBmp(c, pl == null ? 0 : pl, false); return; }
    final boolean shot = v.mode == Pic.COVER;
    (shot ? shotPool : img).execute(new Job(pri) {
      public void run() {
        File f = new File(new File(getCacheDir(), "ic"), key(u)), dead = new File(f.getPath() + ".x");
        try {
          if (!u.equals(v.url)) return;
          if (!f.exists()) {
            f.getParentFile().mkdirs();
            if (dead.exists() && System.currentTimeMillis() - dead.lastModified() < 3600000L) { failed(v, u); return; } // the server said no a moment ago
            File t = File.createTempFile("img", ".t", f.getParentFile());
            try {
              InputStream in = null;
              try { in = getAssets().open("icons/" + key(u) + ".png"); } catch (IOException none) { }
              if (in == null) in = fetchImage(u, shot, dead);
              if (in == null) { failed(v, u); return; }
              copy(in, new FileOutputStream(t)); t.renameTo(f);
            } finally { t.delete(); }
          }
          BitmapFactory.Options o = new BitmapFactory.Options(); o.inJustDecodeBounds = true; BitmapFactory.decodeFile(f.getPath(), o);
          long max = (long) px * px * (shot ? 4 : 3);
          int s = 1; while ((long) (o.outWidth / s) * (o.outHeight / s) > max || Math.max(o.outWidth, o.outHeight) / s > 4096) s *= 2;
          o.inSampleSize = s; o.inJustDecodeBounds = false;
          if (shot && px < 1440) o.inPreferredConfig = Bitmap.Config.RGB_565; // full colour in the full-screen viewer
          final Bitmap b = BitmapFactory.decodeFile(f.getPath(), o);
          if (b == null) { f.delete(); return; }
          final int plate = shot ? 0 : plateOf(b);
          bmps.put(ck, b); plates.put(ck, plate); ready.add(key(u));
          ui.post(new Runnable() { public void run() { if (u.equals(v.url)) v.setBmp(b, plate, anim); } });
        } catch (OutOfMemoryError e) { bmps.evictAll(); }
        catch (Throwable e) { /* keeps the placeholder; a failed picture must never kill its worker thread */ }
      }
    });
  }
  void failed(final Pic v, final String u) { ui.post(new Runnable() { public void run() { if (u.equals(v.url) && v.onFail != null) v.onFail.run(); } }); }
  /** Looks for look-alike pictures in the project's files, once in a while, when this app's pictures are missing or broken. */
  void healApp(final JSONObject a) {
    Heal.check(this, a, new Runnable() { public void run() { for (BaseAdapter b : adapters) b.notifyDataSetChanged(); if (sel != null && sel.optString("id").equals(a.optString("id"))) rebuildDetail(); } });
  }
  /** Other places to look for a listing's picture, tried before the listed one. Keyed by the listed icon address. */
  static final Map<String, String[]> alt = new ConcurrentHashMap<>();
  /** Tries the other addresses and then the listed one, twice each when the network hiccups. Marks the picture "dead" for an hour when a server answers with an error. */
  InputStream fetchImage(String u, boolean shot, File dead) {
    boolean proxy = prefs.getBoolean("proxy", false), server = false;
    List<String> tries = new ArrayList<>(); String[] x = alt.get(u); if (x != null) tries.addAll(java.util.Arrays.asList(x)); tries.add(u);
    for (String c : tries) {
      boolean svg = c.split("\\?")[0].toLowerCase().endsWith(".svg");
      if (svg && !proxy) continue;
      String go = proxy && (shot || svg) ? "https://wsrv.nl/?w=" + (shot ? 1440 : 384) + "&output=" + (shot ? "webp" : "png") + "&url=" + Uri.encode(c) : c;
      for (int n = 0; n < 2; n++) try { return open(go); } catch (IOException e) { if (String.valueOf(e.getMessage()).startsWith("server said")) { server = true; break; } }
    }
    if (server) try { dead.createNewFile(); dead.setLastModified(System.currentTimeMillis()); } catch (Exception e) { }
    return null;
  }
  /** Icons with a transparent background get a plate so a dark logo is still visible on a dark screen. 0 = default plate. */
  static int plateOf(Bitmap b) {
    if (!b.hasAlpha()) return 0;
    Bitmap s = Bitmap.createScaledBitmap(b, 12, 12, true);
    int opaque = 0; double luma = 0;
    for (int y = 0; y < 12; y++) for (int x = 0; x < 12; x++) {
      int p = s.getPixel(x, y);
      if (Color.alpha(p) > 140) { opaque++; luma += (0.299 * Color.red(p) + 0.587 * Color.green(p) + 0.114 * Color.blue(p)) / 255.0; }
    }
    if (s != b) s.recycle();
    if (opaque > 135) return 0;
    if (opaque == 0) return 0;
    luma /= opaque;
    return luma < .28 ? 0xFFEDEDF2 : luma > .82 ? 0xFF1C1C1F : 0;
  }

  // ---------- lifecycle ----------
  @Override public void onCreate(Bundle s) {
    super.onCreate(s);
    current = this;
    Installer.init(this);
    prefs = getSharedPreferences("y", 0);
    token = prefs.getString("ghtoken", "");
    bg.execute(new Runnable() { public void run() { purgeOld(); } });
    final File crash = new File(getFilesDir(), "crash.txt");
    final Thread.UncaughtExceptionHandler old = Thread.getDefaultUncaughtExceptionHandler();
    CrashLog.ver = buildInfo();
    if (!(old instanceof CrashLog)) Thread.setDefaultUncaughtExceptionHandler(new CrashLog(crash, old));
    int mode = prefs.getInt("mode", 0); // 0 system, 1 light, 2 dark
    boolean night = (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
    tokens(mode == 2 || (mode == 0 && night));
    anim = prefs.getBoolean("anim", true);
    tfR = font("jakarta-regular.ttf", Typeface.create("sans-serif", Typeface.NORMAL));
    tfM = font("jakarta-medium.ttf", Typeface.create("sans-serif-medium", Typeface.NORMAL));
    tfB = font("jakarta-bold.ttf", Typeface.create("sans-serif", Typeface.BOLD));
    tfX = font("jakarta-extrabold.ttf", tfB);
    tfD = font("bagel.ttf", tfX);
    tv = tvMode(this, prefs); if (tv) cat = "TV";
    getWindow().setBackgroundDrawable(new ColorDrawable(bg0)); getWindow().setStatusBarColor(0); getWindow().setNavigationBarColor(0);
    getWindow().getDecorView().setSystemUiVisibility(1792 | (dark ? 0 : (8192 | 16)));
    if (Build.VERSION.SDK_INT >= 30) getWindow().setDecorFitsSystemWindows(false); // so the keyboard height reaches us

    rootF = new FrameLayout(this); rootF.setBackgroundColor(bg0);
    rootF.setOnHierarchyChangeListener(new ViewGroup.OnHierarchyChangeListener() { // keep D-pad focus inside the top-most screen
      public void onChildViewAdded(View p, View c) { rootF.post(trap); }
      public void onChildViewRemoved(View p, View c) { rootF.post(trap); }
    });
    content = new FrameLayout(this); rootF.addView(content, -1, -1);
    setContentView(rootF);
    rootF.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
      @SuppressWarnings("deprecation")
      public WindowInsets onApplyWindowInsets(View v, WindowInsets i) {
        if (Build.VERSION.SDK_INT >= 30) {
          android.graphics.Insets b = i.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
          top = b.top; bot = b.bottom; side = b.left; sideR = b.right; keyboard = Math.max(0, i.getInsets(WindowInsets.Type.ime()).bottom - b.bottom);
        } else {
          top = i.getSystemWindowInsetTop(); bot = i.getStableInsetBottom(); side = i.getSystemWindowInsetLeft(); sideR = i.getSystemWindowInsetRight();
          keyboard = Math.max(0, i.getSystemWindowInsetBottom() - bot);
        }
        rootF.setPadding(side, 0, sideR, keyboard); // nothing hides behind the keyboard or a camera cut-out
        if (nav != null) nav.setVisibility(keyboard > 0 ? View.GONE : View.VISIBLE);
        insets(); if (repos != null) repos.setPadding(0, top, 0, 0); if (terms != null) terms.setPadding(0, top, 0, 0); return i; }
    });
    buildNav();
    tab = resumeTab;
    int want = getIntent().getIntExtra("tab", -1); // the "updates ready" notification opens the Updates tab
    if (want >= 0 && want < 4) { tab = want; getIntent().removeExtra("tab"); }
    showTab(tab, false); // other tabs are built the first time they are opened
    new File(getCacheDir(), "ic").mkdirs();
    bg.execute(new Runnable() { public void run() { String[] l = new File(getCacheDir(), "ic").list(); if (l != null) for (String x : l) if (!x.endsWith(".t")) ready.add(x); } });
    load(false); selfUpdate(false); justUpdated(); wantUpdateAll(getIntent()); wantOpen(getIntent()); sharedLink(getIntent());
    if (!prefs.getBoolean("onboarded", false)) openRepos(); else askNotify();
    Updates.schedule(this);
    if (Build.VERSION.SDK_INT >= 25) bg.execute(new Runnable() { public void run() { Shortcuts.set(getApplicationContext()); } });
    wantSearch(getIntent());
    bg.execute(new Runnable() { public void run() { trimIcons(); } });
    if (crash.exists()) try {
      final String log = read(crash); crash.delete();
      new Pop(this, R.drawable.ic_info, "Yunoball closed unexpectedly", "Share the error report so it can be fixed?")
          .button("Share report", new Runnable() { public void run() { startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, log), "Share report")); } })
          .button("No thanks", null).open();
    } catch (Exception e) { }
    rootF.requestApplyInsets();
    if (tv) rootF.post(new Runnable() { public void run() { if (rootF.findFocus() == null && nav != null) nav.getChildAt(tab).requestFocus(); } }); // a remote has nothing to tap: start on the tab bar
  }
  @Override protected void onResume() {
    super.onResume(); resumed = true; current = this; Installer.lastActive = System.currentTimeMillis();
    Notes.cancel(this, Notes.FINISH); bg.execute(new Runnable() { public void run() { Widgets.refreshAll(Main.this); } }); // phone stats and colors catch up when you come back
    showConfirm(); showConflict(); showSigner();
    final String late = Installer.later; if (late != null) { Installer.later = null; rootF.post(new Runnable() { public void run() { Snack.show(Main.this, late); } }); }
    if (dataReady) { refreshInstalled(); resumePending(); selfUpdate(false); offerRestore(); }
  }
  @Override protected void onPause() { super.onPause(); resumed = false; }
  @Override protected void onDestroy() { super.onDestroy(); if (current == this) current = null; for (Pop d : pops) if (d.isShowing()) d.dismiss(); img.getQueue().clear(); shotPool.getQueue().clear(); }
  @Override public void onConfigurationChanged(Configuration c) {
    super.onConfigurationChanged(c);
    for (BaseAdapter b : adapters) b.notifyDataSetChanged();
    fitWidth(); dynamic(); // banner widths depend on the screen width
  }
  @Override public void onBackPressed() {
    if (viewer != null) closeViewer(); else if (sheet != null) closeSheet(); else if (terms != null) closeTerms(); else if (repos != null) { if (prefs.getBoolean("onboarded", false)) closeRepos(); else super.onBackPressed(); } else if (secret != null) closeSecret(); else if (sel != null) closeDetail(); else if (tab != 0) showTab(0, true);
    else if (!query.isEmpty() || !cat.equals("All")) { if (search != null) search.setText(""); setCat("All"); }
    else super.onBackPressed();
  }
  // ---------- gestures ----------
  float gx, gy; boolean edgeSwipe, edgeDrag, tabSwipe;
  boolean overlayOpen() { return detailLayer != null || sheet != null || viewer != null || terms != null || repos != null || secret != null; }
  /** True if the finger landed on something that scrolls sideways itself (shelves, chips, screenshots). */
  boolean inHScroll(View v, int x, int y) {
    if (v instanceof android.widget.HorizontalScrollView || v instanceof Viewer) return true;
    if (!(v instanceof ViewGroup)) return false;
    ViewGroup g = (ViewGroup) v; android.graphics.Rect r = new android.graphics.Rect();
    for (int i = 0; i < g.getChildCount(); i++) {
      View c = g.getChildAt(i);
      if (c.getVisibility() == View.VISIBLE && c.getGlobalVisibleRect(r) && r.contains(x, y) && inHScroll(c, x, y)) return true;
    }
    return false;
  }
  @Override public boolean dispatchTouchEvent(MotionEvent e) {
    int a = e.getActionMasked();
    if (a == MotionEvent.ACTION_DOWN) {
      gx = e.getRawX(); gy = e.getRawY(); edgeDrag = false;
      edgeSwipe = detailLayer != null && sheet == null && viewer == null && gx < dp(24);
      tabSwipe = !edgeSwipe && !tv && !overlayOpen() && rootF != null && !inHScroll(rootF, (int) gx, (int) gy);
    }
    if (edgeSwipe && detailLayer != null) {
      float dx = e.getRawX() - gx;
      if (a == MotionEvent.ACTION_MOVE && !edgeDrag && dx > dp(12) && dx > Math.abs(e.getRawY() - gy)) {
        edgeDrag = true; MotionEvent c = MotionEvent.obtain(e); c.setAction(MotionEvent.ACTION_CANCEL); super.dispatchTouchEvent(c); c.recycle();
      }
      if (edgeDrag) {
        if (a == MotionEvent.ACTION_MOVE) { detailLayer.setTranslationX(Math.max(0, dx)); return true; }
        if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) {
          edgeDrag = false; edgeSwipe = false;
          if (a == MotionEvent.ACTION_UP && dx > dp(100)) closeDetail();
          else detailLayer.animate().translationX(0).setDuration(dur(420)).setInterpolator(Fx.SOFT).start();
          return true;
        }
      }
    }
    if (tabSwipe && a == MotionEvent.ACTION_UP) {
      float dx = e.getRawX() - gx, dy = e.getRawY() - gy; tabSwipe = false;
      if (Math.abs(dx) > dp(96) && Math.abs(dx) > Math.abs(dy) * 2.2f && !overlayOpen()) {
        int k = tab + (dx < 0 ? 1 : -1);
        if (k >= 0 && k < 4) { MotionEvent c = MotionEvent.obtain(e); c.setAction(MotionEvent.ACTION_CANCEL); super.dispatchTouchEvent(c); c.recycle(); showTab(k, true); return true; }
      }
    }
    return super.dispatchTouchEvent(e);
  }

  // ---------- wide screens, D-pad and remote ----------
  /** Content never gets wider than 720dp: on tablets and TVs it is a centred column instead of a stretched phone. */
  int colW() { return Math.min(getResources().getDisplayMetrics().widthPixels, dp(720)); }
  void fitWidth() {
    if (content == null || nav == null) return;
    int full = getResources().getDisplayMetrics().widthPixels, want = colW() >= full ? -1 : colW();
    FrameLayout.LayoutParams c = (FrameLayout.LayoutParams) content.getLayoutParams(), n = (FrameLayout.LayoutParams) nav.getLayoutParams();
    if (c.width != want) { c.width = want; c.gravity = Gravity.CENTER_HORIZONTAL; content.setLayoutParams(c); }
    if (n.width != want) { n.width = want; n.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL; nav.setLayoutParams(n); }
  }
  View prevFocus;
  final Runnable trap = new Runnable() { public void run() { trapFocus(); } };
  /** With a remote or keyboard, focus must not wander to the screen behind a sheet or the detail page. */
  void trapFocus() {
    if (rootF == null) return;
    int n = rootF.getChildCount(), top = n - 1;
    while (top > 1 && rootF.getChildAt(top) instanceof Snack) top--;
    boolean over = top >= 2; // 0 is the pages, 1 the tab bar
    for (int i = 0; i < n; i++) { View v = rootF.getChildAt(i); if (v instanceof ViewGroup) ((ViewGroup) v).setDescendantFocusability(over && i < top ? ViewGroup.FOCUS_BLOCK_DESCENDANTS : ViewGroup.FOCUS_AFTER_DESCENDANTS); }
    if (rootF.isInTouchMode()) return;
    View f = rootF.findFocus(); int at = -1;
    if (f != null) { View c = f; while (c.getParent() != rootF && c.getParent() instanceof View) c = (View) c.getParent(); at = rootF.indexOfChild(c); }
    if (over && at < top) { if (prevFocus == null && f != null) prevFocus = f; rootF.getChildAt(top).requestFocus(); }
    else if (!over && prevFocus != null) { View p = prevFocus; prevFocus = null; if (p.isAttachedToWindow()) p.requestFocus(); }
  }
  @Override public boolean onKeyDown(int k, android.view.KeyEvent e) {
    boolean free = sheet == null && sel == null && repos == null && terms == null && viewer == null && secret == null;
    if (free && e.getRepeatCount() == 0) {
      if (k == android.view.KeyEvent.KEYCODE_BUTTON_R1) { showTab((tab + 1) % 4, true); return true; }
      if (k == android.view.KeyEvent.KEYCODE_BUTTON_L1) { showTab((tab + 3) % 4, true); return true; }
      if (k == android.view.KeyEvent.KEYCODE_SEARCH) { showTab(0, true); if (search != null) search.requestFocus(); return true; }
      if (k == android.view.KeyEvent.KEYCODE_MENU || k == android.view.KeyEvent.KEYCODE_SETTINGS) { showTab(3, true); return true; }
      if (k == android.view.KeyEvent.KEYCODE_F5 || k == android.view.KeyEvent.KEYCODE_BUTTON_Y) { load(true); return true; }
    }
    return super.onKeyDown(k, e);
  }
  /** Marks big titles as headings, so TalkBack users can jump between them. */
  TextView head(TextView t) { if (Build.VERSION.SDK_INT >= 28) t.setAccessibilityHeading(true); return t; }

  void insets() {
    fitWidth();
    for (int i = 0; i < 4; i++) if (pages[i] != null) pages[i].setPadding(0, top, 0, 0);
    int navH = dp(80) + bot;
    for (ListView l : lists) { l.setPadding(0, 0, 0, navH + dp(16)); l.setClipToPadding(false); }
    if (nav != null) nav.setPadding(0, 0, 0, bot);
    if (detailLayer != null) detailLayer.setPadding(0, top, 0, 0);
    if (pages[3] != null) ((ViewGroup) pages[3]).getChildAt(0).setPadding(0, 0, 0, navH + dp(16));
  }

  // ---------- navigation ----------
  static final int[] NAV_I = {R.drawable.ic_store, R.drawable.ic_updates, R.drawable.ic_library, R.drawable.ic_settings};
  static final int[] NAV_F = {R.drawable.ic_store_f, R.drawable.ic_updates_f, R.drawable.ic_library_f, R.drawable.ic_settings_f};
  void buildNav() {
    nav = new NavBar(this, new String[]{getString(R.string.nav_store), getString(R.string.nav_updates), getString(R.string.nav_library), getString(R.string.nav_settings)}, NAV_I, NAV_F);
    rootF.addView(nav, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));
    nav.pick = new NavBar.Pick() { public void on(int i) { if (sel != null) closeDetail(); if (i != tab) showTab(i, true); else if (i == 0 && storeList != null) storeList.smoothScrollToPosition(0); } };
  }
  void showTab(int k, boolean animate) {
    int old = tab; tab = k; resumeTab = k;
    if (k == 3 && old != 3 && pages[3] != null) { if (pages[3].getParent() != null) content.removeView(pages[3]); pages[3] = settingsPage(); pages[3].setPadding(0, top, 0, 0); }
    page(k);
    nav.select(k, animate);
    for (int i = 0; i < 4; i++) {
      final View v = pages[i];
      if (v == null) continue;
      if (i == k) {
        if (v.getParent() == null) content.addView(v, -1, -1);
        v.setVisibility(View.VISIBLE); v.animate().cancel();
        if (animate && old != k && anim) { v.setAlpha(0); v.setTranslationY(dp(14)); v.animate().alpha(1).translationY(0).setDuration(320).setInterpolator(new DecelerateInterpolator(2.2f)).start(); }
        else { v.setAlpha(1); v.setTranslationY(0); }
      } else if (v.getParent() != null) {
        v.animate().cancel();
        if (animate && i == old && anim) v.animate().alpha(0).setDuration(110).withEndAction(new Runnable() { public void run() { if (v != pages[tab]) v.setVisibility(View.GONE); } }).start();
        else v.setVisibility(View.GONE);
      }
    }
    insets();
  }
  View page(int i) {
    if (pages[i] != null) return pages[i];
    pages[i] = i == 0 ? storePage() : i == 1 ? updatesPage() : i == 2 ? libraryPage() : settingsPage();
    pages[i].setPadding(0, top, 0, 0);
    return pages[i];
  }

  // ---------- list plumbing ----------
  ListView list(BaseAdapter ad, View head) {
    ListView l = new Pull(this);
    l.setDivider(null); l.setSelector(new ColorDrawable(0)); l.setItemsCanFocus(true); l.setVerticalScrollBarEnabled(false);
    l.setOverScrollMode(View.OVER_SCROLL_NEVER); l.setCacheColorHint(0);
    if (head != null) l.addHeaderView(head, null, false);
    l.setAdapter(ad); adapters.add(ad); lists.add(l); return l;
  }
  /** Big page title with an optional supporting line and trailing view. */
  LinearLayout pageTitle(String title, String sub, View trailing) {
    LinearLayout r = box(0); r.setGravity(Gravity.CENTER_VERTICAL); r.setPadding(dp(24), dp(20), dp(12), dp(8));
    LinearLayout c = box(1); c.addView(head(tx(title, 32, 3)));
    if (sub != null) c.addView(dimTx(sub, 14, 1), lp(-2, -2, 0, 6, 0, 0));
    r.addView(c, new LinearLayout.LayoutParams(0, -2, 1));
    if (trailing != null) r.addView(trailing);
    return r;
  }
  TextView section(LinearLayout parent, String t, String right, final Runnable r) {
    LinearLayout row = box(0); row.setGravity(Gravity.CENTER_VERTICAL); row.setPadding(dp(24), 0, dp(14), 0);
    row.addView(head(tx(t, 20, 3)), new LinearLayout.LayoutParams(0, -2, 1));
    TextView c = null;
    if (right != null) {
      LinearLayout b = box(0); b.setGravity(Gravity.CENTER_VERTICAL); b.setPadding(dp(10), dp(8), dp(4), dp(8));
      b.setBackground(ripple(null, 100));
      c = tx(right, 14, 2); b.addView(c); b.addView(iconView(R.drawable.ic_chevron, fg), dp(18), dp(18));
      if (r != null) tap(b, r);
      row.addView(b);
    }
    parent.addView(row, lp(-1, dp(40), 0, 26, 0, 8));
    return c;
  }

  /** One list row: icon, name, one line of detail, and the action button. mode 0 store, 1 updates, 2 library. */
  class Rows extends BaseAdapter {
    final List<JSONObject> data; final int mode;
    Rows(List<JSONObject> d, int m) { data = d; mode = m; }
    public int getCount() { return data.size(); }
    public Object getItem(int i) { return null; }
    public long getItemId(int i) { return i; }
    public View getView(int pos, View cv, ViewGroup p) {
      Row r = cv == null ? new Row() : (Row) cv.getTag();
      r.bind(data.get(pos), mode);
      return r.v;
    }
  }
  class Row {
    final FrameLayout v; final Pic pic; final TextView name, sub, news; final Action action; JSONObject a;
    Row() {
      v = new FrameLayout(Main.this); v.setPadding(dp(10), dp(1), dp(10), dp(1)); v.setTag(this);
      LinearLayout in = box(0); in.setGravity(Gravity.CENTER_VERTICAL); in.setPadding(dp(14), dp(10), dp(6), dp(10)); in.setMinimumHeight(dp(76));
      in.setBackground(ripple(null, 22));
      pic = new Pic(Main.this, Pic.ICON, 0, false); in.addView(pic, dp(52), dp(52));
      LinearLayout col = box(1); col.setGravity(Gravity.CENTER_VERTICAL);
      name = tx("", 16, 2); name.setSingleLine(); name.setEllipsize(TextUtils.TruncateAt.END); col.addView(name);
      sub = dimTx("", 13, 0); sub.setSingleLine(); sub.setEllipsize(TextUtils.TruncateAt.END); col.addView(sub, lp(-1, -2, 0, 3, 0, 0));
      news = dimTx("", 13, 0); news.setSingleLine(); news.setEllipsize(TextUtils.TruncateAt.END); news.setVisibility(View.GONE); col.addView(news, lp(-1, -2, 0, 3, 0, 0));
      in.addView(col, lp(0, -2, 14, 0, 6, 0)); ((LinearLayout.LayoutParams) col.getLayoutParams()).weight = 1;
      action = new Action(Main.this); in.addView(action, dp(88), dp(48));
      tap(in, new Runnable() { public void run() { if (a != null) openDetail(a); } });
      in.setOnLongClickListener(new View.OnLongClickListener() { @Override public boolean onLongClick(View x) { if (a == null) return false; x.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS); quickSheet(a); return true; } });
      v.addView(in, new FrameLayout.LayoutParams(-1, -2));
    }
    void bind(JSONObject app, int mode) {
      a = app; String nm = app.optString("name");
      pic.onFail = new Runnable() { public void run() { healApp(a); } };
      loadPic(pic, app.optString("icon"), dp(52), nm, 0);
      name.setText(nm); pic.setContentDescription(nm);
      String id = app.optString("id"), ver = app.optString("ver"); PackageInfo pi = inst.get(pkg(app)); String s;
      if (mode == 1 && pi != null && pi.versionName != null) s = "v" + pi.versionName + (ver.isEmpty() ? "" : "  →  v" + ver.replaceAll("^[vV]", ""));
      else if (mode == 2 && pi != null && pi.versionName != null) s = "v" + pi.versionName + (upIds.contains(id) ? "  ·  update ready" : "");
      else s = !app.optString("sum").isEmpty() ? app.optString("sum") : app.optString("cat");
      if (app.optBoolean("mod")) s = "Mod  ·  " + s; else if (app.optBoolean("custom") && mode == 0) s = "Your source  ·  " + s;
      sub.setText(s); action.detail = sub; action.idle = s;
      String what = mode == 1 ? News.of(app) : "";
      news.setText(what.isEmpty() ? "" : getString(R.string.news_line, what)); news.setVisibility(what.isEmpty() ? View.GONE : View.VISIBLE);
      action.bind(app);
    }
  }

  // ---------- Store ----------
  final Runnable searchRun = new Runnable() { public void run() { eggs(query); filter(); dynamic(); chips(); storeList.setSelection(0); } };
  View storePage() {
    LinearLayout pg = box(1);
    LinearLayout sb = box(0); sb.setGravity(Gravity.CENTER_VERTICAL); sb.setBackground(rr(sc, 100)); sb.setPadding(dp(20), 0, dp(8), 0);
    sb.addView(iconView(R.drawable.ic_search, dim), dp(22), dp(22));
    search = new EditText(this); search.setHint("Search apps"); search.setSingleLine(); search.setTextColor(fg); search.setHintTextColor(dim); search.setTextSize(16);
    search.setBackground(null); search.setPadding(dp(14), dp(16), dp(6), dp(16)); search.setImeOptions(3); search.setTypeface(tfM);
    sb.addView(search, new LinearLayout.LayoutParams(0, -2, 1));
    clearBtn = iconView(R.drawable.ic_close, dim); clearBtn.setPadding(dp(10), dp(10), dp(10), dp(10)); clearBtn.setVisibility(View.GONE); clearBtn.setContentDescription("Clear");
    clearBtn.setBackground(ripple(null, 100));
    clearBtn.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { search.setText(""); } });
    sb.addView(clearBtn, dp(40), dp(40));
    pg.addView(sb, lp(-1, dp(56), 16, 10, 16, 6));

    chipRow = box(0); chipRow.setPadding(dp(16), dp(4), dp(8), dp(8));
    chipScroll = hscroll(chipRow); chipScroll.setVisibility(View.GONE);
    pg.addView(chipScroll, new LinearLayout.LayoutParams(-1, -2));

    dyn = box(1); statusBox = box(1); body = box(1); dyn.addView(statusBox); dyn.addView(body);
    storeList = list(new Rows(shown, 0), dyn); pg.addView(storeList, new LinearLayout.LayoutParams(-1, 0, 1));
    search.addTextChangedListener(new TextWatcher() {
      public void beforeTextChanged(CharSequence a, int b, int c, int d) {}
      public void afterTextChanged(Editable e) {}
      public void onTextChanged(CharSequence a, int b, int c, int d) {
        query = a.toString(); clearBtn.setVisibility(query.isEmpty() ? View.GONE : View.VISIBLE);
        ui.removeCallbacks(searchRun); ui.postDelayed(searchRun, 120);
      }
    });
    chips(); filter(); dynamic();
    return pg;
  }
  void eggs(String q) {
    q = q.toLowerCase().trim(); String m = null;
    if (q.equals("yuno")) m = "yes. i know."; else if (q.equals("badger") || q.equals("lucky")) m = "he's friendly. mostly.";
    else if (q.equals("hello") || q.equals("hi")) m = "hello. we've been waiting."; else if (q.equals("1999")) m = "you remember it too.";
    else if (q.equals("sun")) m = "it's not the sun.";
    if (m != null) toast(m);
  }
  void setCat(String c) {
    cat = c; chips(); filter(); dynamic(); storeList.setSelection(0);
    if (anim) { storeList.setAlpha(0); storeList.setTranslationY(dp(12)); storeList.animate().alpha(1).translationY(0).setDuration(320).setInterpolator(new DecelerateInterpolator(2.2f)).start(); }
  }
  /** Filter chips. Only visible once you leave the home layout (category or search). Selected = solid, others = outlined. */
  void chips() {
    if (chipRow == null) return;
    chipRow.removeAllViews();
    List<String> cl = new ArrayList<>(); cl.add("All"); if (tv) cl.add("TV"); if (!pref("fav").isEmpty()) cl.add("Favorites"); if (hasMods) cl.add("Mods"); cl.addAll(cats);
    for (final String c : cl) {
      boolean on = cat.equals(c);
      TextView t = tx(c, 14, on ? 2 : 1, on ? onPri : fg); t.setGravity(17); t.setPadding(dp(16), 0, dp(16), 0);
      GradientDrawable g = rr(on ? pri : 0, 100); if (!on) g.setStroke(Math.max(1, dp(1)), outline);
      t.setBackground(ripple(g, 100, Fx.alpha(on ? onPri : fg, .14f)));
      t.setContentDescription(on ? getString(R.string.a11y_selected, c) : c);
      tap(t, new Runnable() { public void run() { if (!cat.equals(c)) setCat(c); } });
      chipRow.addView(t, lp(-2, dp(36), 0, 0, 8, 0));
    }
  }
  boolean homeAnimated, hasMods;

  /** A shelf: title with "See all", then a row of tonal app cards. */
  void shelf(final String c) {
    List<JSONObject> items = new ArrayList<>();
    final boolean fv = c.equals("Favorites"); Set<String> fs = fv ? pref("fav") : null;
    for (JSONObject a : all) if (fv ? fs.contains(a.optString("id")) : !a.optBoolean("mod") && a.optString("cat").equalsIgnoreCase(c) && !a.optString("icon").isEmpty()) items.add(a);
    if (items.size() < (fv ? 1 : 3)) return;
    Collections.sort(items, new Comparator<JSONObject>() { public int compare(JSONObject x, JSONObject y) { return rank(x) - rank(y); } });
    section(body, fv ? getString(R.string.cat_favorites) : c, "See all", new Runnable() { public void run() { setCat(c); } });
    LinearLayout row = box(0); row.setPadding(dp(16), dp(2), dp(8), dp(4));
    for (int i = 0; i < items.size() && i < 14; i++) {
      final JSONObject a = items.get(i);
      LinearLayout t = box(1); t.setGravity(Gravity.CENTER_HORIZONTAL); t.setPadding(dp(10), dp(16), dp(10), dp(14));
      t.setBackground(surf(sc, 24));
      Pic ic = new Pic(this, Pic.ICON, 0, false); loadPic(ic, a.optString("icon"), dp(60), a.optString("name"), i < 5 ? 0 : 1); t.addView(ic, dp(60), dp(60));
      TextView nm = tx(a.optString("name"), 13, 1); nm.setMaxLines(2); nm.setEllipsize(TextUtils.TruncateAt.END); nm.setGravity(Gravity.CENTER_HORIZONTAL); nm.setMinLines(2);
      t.addView(nm, lp(-1, -2, 0, 12, 0, 0));
      tap(t, new Runnable() { public void run() { openDetail(a); } }); lift(t);
      row.addView(t, lp(dp(112), -2, 0, 0, 8, 0));
    }
    body.addView(hscroll(row));
  }

  /** Home: greeting, updates banner, featured carousel, browse tiles, shelves. */
  void homeSections() {
    if (upList.size() > 0) {
      boolean soft = soft(); int ink = soft ? fg : onPri;
      LinearLayout c = box(0); c.setGravity(Gravity.CENTER_VERTICAL); c.setBackground(surf(soft ? secC : pri, 28)); c.setPadding(dp(22), dp(18), dp(16), dp(18));
      c.addView(tx(upList.size() + "", 44, 4, ink));
      LinearLayout utx = box(1);
      utx.addView(tx(upList.size() == 1 ? "update" : "updates", 16, 2, ink));
      utx.addView(tx("ready to install", 13, 1, Fx.alpha(ink, .75f)), lp(-2, -2, 0, 2, 0, 0));
      c.addView(utx, lp(0, -2, 16, 0, 8, 0)); ((LinearLayout.LayoutParams) utx.getLayoutParams()).weight = 1;
      c.addView(new Btn(this, "Update all", soft ? Btn.FILLED : Btn.INV, 0, false, new Runnable() { public void run() { updateAll(); } }));
      tap(c, new Runnable() { public void run() { showTab(1, true); } }); lift(c);
      body.addView(c, lp(-1, -2, 16, 18, 16, 0));
    }

    if (dataReady && all.isEmpty() && loading == null) {
      body.addView(dimTx(enabled().isEmpty() ? "No sources are on, so there are no apps yet." : "Nothing loaded. Check your connection.", 15, 1), lp(-1, -2, 24, 32, 24, 16));
      body.addView(new Btn(this, "Choose sources", Btn.FILLED, 0, true, new Runnable() { public void run() { openRepos(); } }), lp(-1, -2, 24, 0, 24, 0));
    }
    if (!all.isEmpty()) {
      List<JSONObject> pool = new ArrayList<>();
      for (JSONObject a : all) { JSONArray s = a.optJSONArray("shots"); if (!a.optBoolean("mod") && s != null && s.length() > 0 && !a.optString("icon").isEmpty() && !a.optString("icon").endsWith(".svg") && !a.optString("sum").isEmpty()) pool.add(a); }
      Collections.sort(pool, new Comparator<JSONObject>() { public int compare(JSONObject x, JSONObject y) { return y.optString("updated").compareTo(x.optString("updated")); } });
      if (pool.size() >= 2) {
        section(body, pool.get(0).optString("updated").isEmpty() ? "Featured" : "Recently updated", null, null);
        LinearLayout row = box(0); row.setPadding(dp(16), 0, dp(16), 0);
        int cw = Math.min(dp(420), getResources().getDisplayMetrics().widthPixels - dp(56)), k = 0;
        for (final JSONObject a : pool) {
          if (k >= 5) break;
          View bn = banner(a); bn.setMinimumHeight(dp(156)); row.addView(bn, lp(cw, -1, 0, 0, 10, 0)); k++;
        }
        Snap sn = new Snap(this, cw + dp(10)); sn.addView(row); body.addView(sn);
      }

      shelf("Favorites");
      if (!cats.isEmpty()) {
        section(body, "Browse", null, null);
        LinearLayout grid = box(1); grid.setPadding(dp(12), 0, dp(12), 0);
        List<String> tiles = new ArrayList<>(cats); if (hasMods) tiles.add(0, "Mods");
        int shownCats = Math.min(12, tiles.size());
        for (int i = 0; i < shownCats; i += 2) {
          LinearLayout r = box(0);
          for (int j = 0; j < 2; j++) {
            if (i + j >= shownCats) { r.addView(new View(this), lp(0, 1, 4, 0, 4, 0)); ((LinearLayout.LayoutParams) r.getChildAt(r.getChildCount() - 1).getLayoutParams()).weight = 1; continue; }
            final String c = tiles.get(i + j);
            LinearLayout t = box(0); t.setGravity(Gravity.CENTER_VERTICAL); t.setPadding(dp(10), dp(12), dp(8), dp(12)); t.setBackground(surf(sc, 24));
            boolean warm = (i / 2 + j) % 2 == 1; // two quiet hues in a checker, so no single colour takes over
            FrameLayout badge = new FrameLayout(this); badge.setBackground(Shapes.badge(theme(), !soft() ? bg0 : warm ? ter : secC));
            badge.addView(iconView(catIcon(c), soft() && warm ? onTer : fg), new FrameLayout.LayoutParams(dp(22), dp(22), Gravity.CENTER));
            t.addView(badge, dp(40), dp(40));
            TextView nm = fit(c, 15, 2, fg, 11);
            t.addView(nm, lp(0, -2, 10, 0, 0, 0)); ((LinearLayout.LayoutParams) nm.getLayoutParams()).weight = 1;
            tap(t, new Runnable() { public void run() { setCat(c); } }); lift(t);
            LinearLayout.LayoutParams p = lp(0, -2, 4, 4, 4, 4); p.weight = 1; r.addView(t, p);
          }
          grid.addView(r);
        }
        body.addView(grid);
        if (tiles.size() > shownCats) body.addView(new Btn(this, "All categories", Btn.TONAL, 0, true, new Runnable() { public void run() { categorySheet(); } }), lp(-1, -2, 16, 8, 16, 0));
      }
      for (int i = 0; i < cats.size() && i < 5; i++) shelf(cats.get(i));
      body.addView(gap(16));
    }
  }

  /** Category or search results: a title, then rows (the adapter) underneath. */
  void listHeader() {
    String title = !query.isEmpty() ? "Results" : cat;
    String sub = !query.isEmpty() ? shown.size() + " for “" + query.trim() + "”" : (dataReady ? n(shown.size()) + " apps" : "");
    LinearLayout t = box(1); t.setPadding(dp(24), dp(10), dp(24), dp(8));
    t.addView(tx(title, 30, 3)); if (!sub.isEmpty()) t.addView(dimTx(sub, 14, 1), lp(-2, -2, 0, 6, 0, 0));
    body.addView(t);
    if (shown.size() > 1) body.addView(new Btn(this, getString(R.string.sort_label, sortName(prefs.getInt("sort", 0))), Btn.OUTLINE, R.drawable.ic_tune, false, new Runnable() { public void run() { sortSheet(); } }), lp(-2, -2, 24, 4, 24, 8));
    if (dataReady && shown.isEmpty()) {
      final List<String> off = query.isEmpty() ? new ArrayList<String>() : moreSources();
      if (off.isEmpty()) emptyState(body, R.drawable.ic_search, "Nothing found", query.isEmpty() ? "" : "Know where it lives? Paste its GitHub link and Yunoball adds it.", query.isEmpty() ? null : "Add an app", new Runnable() { public void run() { Adder.open(Main.this, null); } });
      else emptyState(body, R.drawable.ic_search, "Nothing found", "F-Droid and IzzyOnDroid list many more open-source apps. The first download is large.", "Search them too", new Runnable() { public void run() { addSources(off); } });
    }
  }
  /** The built-in repositories that are still switched off. */
  List<String> moreSources() {
    List<String> l = new ArrayList<>(); Set<String> on = pref("on");
    for (String[] x : Sources.BUILT_IN) if (!x[0].equals(CATALOG) && !on.contains(x[0])) l.add(x[0]);
    return l;
  }
  /** Puts one project link into this phone's own list, with the category that was chosen. */
  void addLocal(String link, String category, String icon, List<String> shots) {
    Set<String> r = pref("repos"), on = pref("on"); r.add(link); on.add(link);
    try { prefs.edit().putString("lmed_" + link, new JSONObject().put("icon", icon).put("shots", new JSONArray(shots)).toString()).apply(); } catch (JSONException e) { }
    prefs.edit().putStringSet("repos", r).putStringSet("on", on).putString("lcat_" + link, category).putBoolean("onboarded", true).apply();
    closeSheet(); toast("Added. Finding its details\u2026"); load(false);
  }
  void addSources(List<String> more) {
    if (prefs.getBoolean("wifi", false) && Installer.metered()) { toast("Wi-Fi only is on."); return; }
    Set<String> on = pref("on"); on.addAll(more); prefs.edit().putStringSet("on", on).apply();
    hideKb(); toast("Adding more apps…"); load(false);
  }
  void emptyState(LinearLayout parent, int icon, String title, String body, String btn, Runnable r) {
    LinearLayout e = box(1); e.setGravity(Gravity.CENTER_HORIZONTAL); e.setPadding(dp(32), dp(56), dp(32), dp(24));
    FrameLayout c = new FrameLayout(this); c.setBackground(rr(sc, 100)); c.addView(iconView(icon, dim), new FrameLayout.LayoutParams(dp(40), dp(40), Gravity.CENTER));
    e.addView(c, dp(96), dp(96));
    TextView t = tx(title, 20, 3); t.setGravity(Gravity.CENTER_HORIZONTAL); e.addView(t, lp(-2, -2, 0, 22, 0, 0));
    TextView b = dimTx(body, 14, 0); b.setGravity(Gravity.CENTER_HORIZONTAL); b.setLineSpacing(0, 1.15f); e.addView(b, lp(-2, -2, 0, 8, 0, 0));
    if (btn != null) e.addView(new Btn(this, btn, Btn.FILLED, 0, false, r), lp(-2, -2, 0, 22, 0, 0));
    parent.addView(e, new LinearLayout.LayoutParams(-1, -2));
  }

  void dynamic() {
    if (dyn == null) return;
    body.removeAllViews();
    boolean home = query.isEmpty() && cat.equals("All");
    if (chipScroll != null) chipScroll.setVisibility(home ? View.GONE : View.VISIBLE);
    statusCard();
    if (!dataReady || loading != null && all.isEmpty()) body.addView(new Skeleton(this, 7), new LinearLayout.LayoutParams(-1, -2));
    if (home) homeSections(); else listHeader();
    if (home && dataReady && !all.isEmpty() && !homeAnimated && anim) {
      homeAnimated = true;
      for (int i = 0; i < body.getChildCount(); i++) {
        View v = body.getChildAt(i); v.setAlpha(0); v.setTranslationY(dp(18));
        v.animate().alpha(1).translationY(0).setStartDelay(40L * Math.min(i, 5)).setDuration(320).setInterpolator(new DecelerateInterpolator(2.4f)).start();
      }
    }
  }
  void filter() {
    String q = query.toLowerCase().trim(); shown.clear();
    String[] words = q.isEmpty() ? new String[0] : q.split("\\s+"); // every word must appear somewhere: "video player" finds both
    Set<String> fv = cat.equals("Favorites") ? pref("fav") : null;
    for (JSONObject a : all) {
      boolean ok = cat.equals("All") || (fv != null ? fv.contains(a.optString("id")) : cat.equals("Mods") ? a.optBoolean("mod") : cat.equals("TV") ? a.optBoolean("tv") : a.optString("cat").equalsIgnoreCase(cat));
      if (!ok || (q.isEmpty() && cat.equals("All"))) continue;
      String h = a.optString("_h"); boolean hit = true;
      for (String w : words) if (!h.contains(w)) { hit = false; break; }
      if (hit) shown.add(a);
    }
    final String qq = q; final int so = prefs.getInt("sort", 0);
    Collections.sort(shown, new Comparator<JSONObject>() {
      public int compare(JSONObject x, JSONObject y) {
        if (so == 0 && !qq.isEmpty()) { int p = x.optString("_n").startsWith(qq) ? 0 : 1, r = y.optString("_n").startsWith(qq) ? 0 : 1; if (p != r) return p - r; }
        if (so == 1) { int d = y.optString("updated").compareTo(x.optString("updated")); if (d != 0) return d; }
        else if (so >= 2) { int d = x.optString("name").compareToIgnoreCase(y.optString("name")); if (d != 0) return so == 2 ? d : -d; }
        return rank(x) - rank(y);
      }
    });
    for (BaseAdapter b : adapters) b.notifyDataSetChanged();
  }
  /** Updates first, then things that already have pictures, then the rest, then apps with no icon at all. */
  int rank(JSONObject a) {
    if (upIds.contains(a.optString("id"))) return 0;
    if (a.optString("icon").isEmpty()) return 3;
    return ready.contains(a.optString("_k")) ? 1 : 2;
  }

  // ---------- Updates ----------
  View updatesPage() {
    LinearLayout pg = box(1);
    upHead = box(1); ListView l = list(new Rows(upList, 1), upHead); pg.addView(l, new LinearLayout.LayoutParams(-1, 0, 1)); upHeader(); return pg;
  }
  void upHeader() {
    if (upHead == null) return;
    upHead.removeAllViews();
    int n = upList.size(); long t = prefs.getLong("last", 0);
    upHead.addView(pageTitle("Updates", null, iconBtn(R.drawable.ic_refresh, 0, "Check for updates", new Runnable() { public void run() { load(true); } })));
    LinearLayout c = box(1); c.setPadding(dp(24), dp(22), dp(24), dp(22));
    if (n > 0) {
      boolean soft = soft(); int ink = soft ? fg : onPri;
      c.setBackground(rr(soft ? secC : pri, 32));
      c.addView(tx("Available", 13, 2, Fx.alpha(ink, .75f)));
      c.addView(tx(n + "", 64, 4, ink), lp(-2, -2, 0, 6, 0, 0));
      c.addView(tx(n == 1 ? "app is ready to update" : "apps are ready to update", 15, 1, ink), lp(-2, -2, 0, 6, 0, 0));
      if (t != 0) c.addView(tx("Checked " + ago(t), 13, 1, Fx.alpha(ink, .75f)), lp(-2, -2, 0, 4, 0, 0));
      Wrap b = new Wrap(this, dp(10), dp(10));
      b.addView(new Btn(this, "Update all", soft ? Btn.FILLED : Btn.INV, R.drawable.ic_download, true, new Runnable() { public void run() { updateAll(); } }));
      b.addView(new Btn(this, "Check again", soft ? Btn.OUTLINE : Btn.INV_TONAL, 0, true, new Runnable() { public void run() { load(true); } }));
      c.addView(updatesWave(soft ? pri : onPri), lp(-1, dp(28), 0, 18, 0, 0));
      c.addView(b, lp(-2, -2, 0, 14, 0, 0));
    } else {
      c.setBackground(rr(sc, 32));
      FrameLayout ck = new FrameLayout(this); ck.setBackground(Shapes.badge(theme(), ter)); ck.addView(iconView(R.drawable.ic_check, onTer), new FrameLayout.LayoutParams(dp(26), dp(26), Gravity.CENTER));
      c.addView(ck, dp(52), dp(52));
      c.addView(tx("You're all caught up", 22, 3), lp(-2, -2, 0, 18, 0, 0));
      c.addView(dimTx(t != 0 ? "Checked " + ago(t) + ". Everything you installed is current." : "Everything you installed is current.", 14, 1), lp(-2, -2, 0, 6, 0, 0));
      c.addView(new Btn(this, "Check again", Btn.TONAL, R.drawable.ic_refresh, false, new Runnable() { public void run() { load(true); } }), lp(-2, -2, 0, 18, 0, 0));
    }
    upHead.addView(c, lp(-1, -2, 16, 8, 16, 0));
    if (n > 0) section(upHead, "Ready to update", null, null);
    else upHead.addView(gap(8));
  }
  /** A calm waveform at rest; while something downloads it moves, and its solid part is how far along it is. */
  Wave updatesWave(int color) {
    return new Wave(this, color, new Wave.Source() { public float fraction() {
      String id = Installer.runningId(); Integer p = id == null ? null : Installer.prog.get(id);
      return p == null ? Wave.REST : p < 0 || p > 100 || Installer.size.get(id) == null ? Wave.BUSY : p / 100f;
    } });
  }
  String ago(long t) { long m = (System.currentTimeMillis() - t) / 60000; return m < 1 ? "just now" : m < 60 ? m + " min ago" : m < 1440 ? (m / 60) + " h ago" : (m / 1440) + " d ago"; }

  // ---------- Library ----------
  View libraryPage() {
    LinearLayout pg = box(1);
    libHead = box(1); ListView l = list(new Rows(libList, 2), libHead); pg.addView(l, new LinearLayout.LayoutParams(-1, 0, 1)); libHeader(); return pg;
  }
  void libHeader() {
    if (libHead == null) return;
    libHead.removeAllViews();
    int c = libList.size();
    libHead.addView(pageTitle("Library", dataReady ? (c == 0 ? "Nothing installed yet" : c + (c == 1 ? " app installed" : " apps installed")) : null, null));
    if (libList.isEmpty() && dataReady) emptyState(libHead, R.drawable.ic_inventory, "Your library is empty", "Apps you install from Yunoball show up here, ready to open or update.", "Browse the store", new Runnable() { public void run() { showTab(0, true); } });
    else libHead.addView(gap(8));
    if (dataReady) libHead.addView(dimTx("Installed one that isn’t here? Open its page and tap “Already installed?”.", 13, 1), lp(-1, -2, 28, 4, 24, 8));
  }

  // ---------- Settings ----------
  /** A labelled group: small heading, then one rounded tonal container the rows live in. */
  LinearLayout grp(LinearLayout parent, String label) {
    if (label != null) { TextView t = tx(label, 13, 2, dim); t.setLetterSpacing(.04f); parent.addView(t, lp(-2, -2, 28, 24, 24, 8)); }
    LinearLayout g = box(1); g.setBackground(rr(sc, 28)); g.setClipToOutline(true); g.setOutlineProvider(ViewOutlineProvider.BACKGROUND);
    parent.addView(g, lp(-1, -2, 16, label == null ? 16 : 0, 16, 0)); return g;
  }
  void sep(LinearLayout g) { if (g.getChildCount() > 0) { View s = new View(this); s.setBackgroundColor(line); g.addView(s, lp(-1, 1, 60, 0, 20, 0)); } }
  /** Icon left, title and supporting line, optional value / trailing view on the right. The row is the button when r != null. */
  TextView row(LinearLayout g, int res, String title, String subText, String value, View trailing, final Runnable r) {
    sep(g);
    LinearLayout row = box(0); row.setGravity(Gravity.CENTER_VERTICAL); row.setPadding(dp(20), dp(12), dp(18), dp(12)); row.setMinimumHeight(dp(68)); row.setContentDescription(subText == null ? title : title + ". " + subText);
    row.addView(iconView(res, fg), dp(24), dp(24));
    LinearLayout col = box(1);
    col.addView(tx(title, 16, 2));
    if (subText != null) col.addView(dimTx(subText, 13, 0), lp(-2, -2, 0, 3, 0, 0));
    row.addView(col, lp(0, -2, 16, 0, 8, 0)); ((LinearLayout.LayoutParams) col.getLayoutParams()).weight = 1;
    TextView val = dimTx(value == null ? "" : value, 14, 1); val.setSingleLine();
    if (value != null) row.addView(val);
    if (trailing != null) row.addView(trailing);
    else if (r != null) row.addView(iconView(R.drawable.ic_chevron, dim), lp(dp(20), dp(20), 6, 0, 0, 0));
    if (r != null) { row.setBackground(ripple(null, 0)); tap(row, r); }
    g.addView(row); return val;
  }
  void flag(LinearLayout g, int res, String title, String subText, final String k, boolean def, final Runnable after) {
    final Toggle[] tg = new Toggle[1];
    tg[0] = new Toggle(this, prefs.getBoolean(k, def), new Runnable() { public void run() { prefs.edit().putBoolean(k, tg[0].on).apply(); if (after != null) after.run(); } });
    tg[0].setClickable(false); tg[0].setFocusable(false);
    row(g, res, title, subText, null, tg[0], new Runnable() { public void run() { tg[0].flip(); } });
    g.getChildAt(g.getChildCount() - 1).setAccessibilityDelegate(new View.AccessibilityDelegate() { // announce it as a switch with its state
      @Override public void onInitializeAccessibilityNodeInfo(View h, android.view.accessibility.AccessibilityNodeInfo info) {
        super.onInitializeAccessibilityNodeInfo(h, info); info.setClassName("android.widget.Switch"); info.setCheckable(true); info.setChecked(tg[0].on);
      }
    });
  }
  View settingsPage() {
    ScrollView sv = new ScrollView(this); sv.setVerticalScrollBarEnabled(false); sv.setOverScrollMode(View.OVER_SCROLL_NEVER); sv.setClipToPadding(false);
    LinearLayout c = box(1); sv.addView(c); FrameLayout w = new FrameLayout(this);
    c.addView(pageTitle(getString(R.string.settings_title), null, null));

    // identity card
    LinearLayout id = box(0); id.setGravity(Gravity.CENTER_VERTICAL); id.setBackground(surf(sc, 28)); id.setPadding(dp(18), dp(16), dp(18), dp(16));
    ImageView logo = new ImageView(this); logo.setImageResource(R.drawable.ball); logo.setScaleType(ImageView.ScaleType.FIT_CENTER);
    id.addView(logo, dp(52), dp(52));
    LinearLayout idc = box(1);
    idc.addView(tx("Yunoball", 20, 3)); idc.addView(dimTx("By Wishissue  ·  v" + buildInfo(), 13, 1), lp(-2, -2, 0, 3, 0, 0));
    id.addView(idc, lp(0, -2, 16, 0, 0, 0)); ((LinearLayout.LayoutParams) idc.getLayoutParams()).weight = 1;
    tap(id, new Runnable() { public void run() { yunoSheet(); } });
    c.addView(id, lp(-1, -2, 16, 8, 16, 0));

    LinearLayout g = grp(c, getString(R.string.group_appearance));
    row(g, R.drawable.ic_contrast, getString(R.string.set_theme), null, null, null, null);
    LinearLayout segBox = box(0); segBox.setPadding(dp(16), dp(0), dp(16), dp(16));
    LinearLayout sw = box(1); sw.setPadding(dp(10), dp(0), dp(10), dp(8));
    LinearLayout line3 = null;
    final int[] order = {0, 5, 1, 2, 3, 4};
    for (int n = 0; n < order.length; n++) {
      final int i = order[n], t = i; if (n % 3 == 0) { line3 = box(0); sw.addView(line3, new LinearLayout.LayoutParams(-1, -2)); }
      int[] p = PAL[i][dark ? 1 : 0]; boolean on = theme() == i;
      LinearLayout one = box(1); one.setGravity(Gravity.CENTER_HORIZONTAL); one.setPadding(dp(6), dp(6), dp(6), dp(6));
      LinearLayout mini = box(1); mini.setPadding(dp(10), dp(10), dp(10), dp(10));
      GradientDrawable face = rr(p[0], 18); shape(face, i, 20); face.setStroke(dp(on ? 3 : 1), on ? fg : outline); mini.setBackground(face);
      View bar = new View(this); bar.setBackground(rr(p[4], 100)); mini.addView(bar, dp(34), dp(6));
      View card = new View(this); GradientDrawable cg = rr(p[2], 8); shape(cg, i, 16); card.setBackground(cg); mini.addView(card, lp(-1, dp(22), 0, 8, 0, 0));
      LinearLayout dots = box(0); dots.setGravity(Gravity.CENTER_VERTICAL);
      View pill = new View(this); pill.setBackground(rr(p[8], 100)); dots.addView(pill, lp(dp(32), dp(14), 0, 0, 0, 0));
      View two = new View(this); two.setBackground(Shapes.badge(i, p[10])); dots.addView(two, lp(dp(14), dp(14), 5, 0, 0, 0));
      View three = new View(this); three.setBackground(Shapes.badge(i, p[11])); dots.addView(three, lp(dp(14), dp(14), 4, 0, 0, 0));
      mini.addView(dots, lp(-2, -2, 0, 8, 0, 0));
      one.addView(mini, new LinearLayout.LayoutParams(-1, -2));
      one.addView(tx(TN[i], 12, on ? 3 : 1), lp(-2, -2, 0, 6, 0, 0));
      one.setContentDescription(TN[i] + " theme" + (on ? ", selected" : "")); tap(one, new Runnable() { public void run() { prefs.edit().putInt("theme", t).apply(); recreate(); } });
      line3.addView(one, new LinearLayout.LayoutParams(0, -2, 1));
    }
    g.addView(sw);
    segBox.addView(new Seg(this, new String[]{getString(R.string.mode_system), getString(R.string.mode_light), getString(R.string.mode_dark)}, prefs.getInt("mode", 0), new Seg.Pick() { public void on(int i) { prefs.edit().putInt("mode", i).apply(); recreate(); } }), new LinearLayout.LayoutParams(-1, -2));
    g.addView(segBox);
    row(g, R.drawable.ic_tv, getString(R.string.set_device), getString(R.string.set_device_sub), null, null, null);
    LinearLayout devBox = box(0); devBox.setPadding(dp(16), dp(0), dp(16), dp(16));
    devBox.addView(new Seg(this, new String[]{getString(R.string.mode_auto), getString(R.string.mode_mobile), getString(R.string.mode_tv)}, prefs.getInt("ui", 0), new Seg.Pick() { public void on(int i) { prefs.edit().putInt("ui", i).apply(); recreate(); } }), new LinearLayout.LayoutParams(-1, -2));
    g.addView(devBox);
    row(g, R.drawable.ic_contrast, getString(R.string.set_widget), getString(R.string.set_widget_sub), null, null, new Runnable() { public void run() { startActivity(new Intent(Main.this, WidgetConfig.class)); } });
    flag(g, R.drawable.ic_bolt, getString(R.string.set_animations), getString(R.string.set_animations_sub), "anim", true, new Runnable() { public void run() { recreate(); } });

    g = grp(c, getString(R.string.group_updates));
    row(g, R.drawable.ic_refresh, getString(R.string.set_refresh), getString(R.string.set_refresh_sub), null, null, new Runnable() { public void run() { load(true); } });
    flag(g, R.drawable.ic_refresh, getString(R.string.set_autocheck), getString(R.string.set_autocheck_sub), "autocheck", true, null);
    flag(g, R.drawable.ic_wifi, getString(R.string.set_bgdata), getString(R.string.set_bgdata_sub), "bgany", false, new Runnable() { public void run() { Updates.reschedule(Main.this); } });
    flag(g, R.drawable.ic_bolt, getString(R.string.set_charging), getString(R.string.set_charging_sub), "charging", false, new Runnable() { public void run() { Updates.reschedule(Main.this); } });
    flag(g, R.drawable.ic_wifi, getString(R.string.set_wifi), getString(R.string.set_wifi_sub), "wifi", false, null);
    flag(g, R.drawable.ic_download, getString(R.string.set_ask), getString(R.string.set_ask_sub), "askinstall", true, null);

    flag(g, R.drawable.ic_bolt, getString(R.string.set_proxy), getString(R.string.set_proxy_sub), "proxy", false, null);
    row(g, R.drawable.ic_shield, getString(R.string.token_title), getString(R.string.token_row_sub), getString(prefs.getString("ghtoken", "").isEmpty() ? R.string.state_off : R.string.state_on), null, new Runnable() { public void run() { tokenSheet(); } });

    g = grp(c, getString(R.string.group_more));
    row(g, R.drawable.ic_database, getString(R.string.set_storage), null, null, null, new Runnable() { public void run() { storageSheet(); } });
    row(g, R.drawable.ic_chat, getString(R.string.set_community), null, null, null, new Runnable() { public void run() { communitySheet(); } });
    row(g, R.drawable.ic_info, getString(R.string.set_about), null, null, null, new Runnable() { public void run() { aboutSheet(); } });
    w.addView(sv); return w;
  }

  // ---------- banners, focus sheets, image viewer ----------
  View banner(final JSONObject a) {
    final LinearLayout b = box(0); b.setGravity(Gravity.CENTER_VERTICAL); b.setPadding(dp(22), dp(18), dp(18), dp(18));
    b.setBackground(surf(sch, 28));
    LinearLayout t = box(1);
    t.addView(dimTx(a.optString("cat"), 12, 2));
    TextView nm = tx(a.optString("name"), 22, 3); nm.setSingleLine(); nm.setEllipsize(TextUtils.TruncateAt.END); t.addView(nm, lp(-2, -2, 0, 8, 0, 0));
    TextView sm = tx(a.optString("sum"), 13, 0); sm.setMaxLines(2); sm.setEllipsize(TextUtils.TruncateAt.END); t.addView(sm, lp(-2, -2, 0, 6, 0, 0));
    b.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
    final Pic ic = new Pic(this, Pic.ICON, 0, false);
    ic.onBmp = new Runnable() { public void run() { b.setBackground(surf(tone(ic.bmp), 28)); } };
    loadPic(ic, a.optString("icon"), dp(72), a.optString("name"), 0);
    b.addView(ic, lp(dp(72), dp(72), 14, 0, 0, 0));
    tap(b, new Runnable() { public void run() { openDetail(a); } }); lift(b);
    return b;
  }
  /** Container colour taken from the icon, softened for the current theme. Grey icons stay neutral. */
  int tone(Bitmap src) {
    Bitmap s = Bitmap.createScaledBitmap(src, 12, 12, true);
    float[] h = new float[3]; double cx = 0, cy = 0, w = 0;
    for (int y = 0; y < 12; y++) for (int x = 0; x < 12; x++) {
      int p = s.getPixel(x, y); if (Color.alpha(p) < 140) continue;
      Color.colorToHSV(p, h); double k = h[1] * h[2], r = Math.toRadians(h[0]);
      cx += Math.cos(r) * k; cy += Math.sin(r) * k; w += k;
    }
    if (w < 8) return sch;
    h[0] = (float) ((Math.toDegrees(Math.atan2(cy, cx)) + 360) % 360); h[1] = dark ? .3f : .14f; h[2] = dark ? .24f : .97f;
    return Color.HSVToColor(h);
  }

  FrameLayout sheet; Viewer viewer;
  /** Greys out and dims everything behind, so only the sheet or picture has attention. */
  void focusMode(boolean on) {
  }
  LinearLayout openSheet(String title) {
    closeSheet(); hideKb();
    sheet = new FrameLayout(this); sheet.setBackgroundColor(0x99000000); tap(sheet, new Runnable() { public void run() { closeSheet(); } });
    final int max = (int) (getResources().getDisplayMetrics().heightPixels * .75f);
    ScrollView sv = new ScrollView(this) { @Override protected void onMeasure(int w, int h) { super.onMeasure(w, View.MeasureSpec.makeMeasureSpec(max, View.MeasureSpec.AT_MOST)); } };
    GradientDrawable bgd = rr(bg0, 0); float r = dp(28); bgd.setCornerRadii(new float[]{r, r, r, r, 0, 0, 0, 0});
    sv.setBackground(bgd); sv.setClickable(true);
    LinearLayout c = box(1); c.setPadding(0, dp(12), 0, dp(24) + bot); sv.addView(c);
    View handle = new View(this); handle.setBackground(rr(outline, 4));
    LinearLayout.LayoutParams hp = lp(dp(32), dp(4), 0, 0, 0, 16); hp.gravity = Gravity.CENTER_HORIZONTAL; c.addView(handle, hp);
    c.addView(head(tx(title, 24, 3)), lp(-2, -2, 24, 0, 24, 4));
    sheet.addView(sv, new FrameLayout.LayoutParams(colW(), -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL));
    focusMode(true); rootF.addView(sheet, -1, -1); depth(true);
    if (Build.VERSION.SDK_INT >= 31 && anim) sheet.setBackgroundColor(0x55000000);
    dragToClose(sv);
    if (anim) { sheet.setAlpha(0); sheet.animate().alpha(1).setDuration(180).start(); sv.setTranslationY(dp(120)); sv.animate().translationY(0).setDuration(460).setInterpolator(Fx.SNAP).start(); }
    return c;
  }
  /** Pull a sheet down from its top to dismiss it; it follows the finger and springs back if let go early. */
  void dragToClose(final ScrollView sv) {
    final float[] g = new float[3];
    sv.setOnTouchListener(new View.OnTouchListener() {
      @Override public boolean onTouch(View v, MotionEvent e) {
        switch (e.getActionMasked()) {
          case MotionEvent.ACTION_DOWN: g[0] = e.getRawY(); g[1] = e.getRawX(); g[2] = 0; return false;
          case MotionEvent.ACTION_MOVE: {
            float dy = e.getRawY() - g[0];
            if (g[2] == 0 && dy > dp(10) && dy > Math.abs(e.getRawX() - g[1]) && sv.getScrollY() == 0) g[2] = 1;
            if (g[2] == 1) { v.setTranslationY(Math.max(0, dy - dp(10))); return true; }
            return false;
          }
          case MotionEvent.ACTION_UP: case MotionEvent.ACTION_CANCEL:
            if (g[2] == 1) {
              g[2] = 0;
              if (e.getActionMasked() == MotionEvent.ACTION_UP && v.getTranslationY() > dp(110)) closeSheet();
              else v.animate().translationY(0).setDuration(dur(420)).setInterpolator(Fx.SOFT).start();
              return true;
            }
            return false;
          default: return false;
        }
      }
    });
  }
  void closeSheet() {
    final View v = sheet; if (v == null) return; sheet = null; focusMode(false); depth(false);
    v.setOnClickListener(null); v.setClickable(false);
    if (!anim || !(v instanceof ViewGroup) || ((ViewGroup) v).getChildCount() == 0) { rootF.removeView(v); return; }
    View body = ((ViewGroup) v).getChildAt(0);
    body.animate().translationY(body.getHeight() + dp(40)).setDuration(260).setInterpolator(new android.view.animation.AccelerateInterpolator(1.5f)).start();
    v.animate().alpha(0).setDuration(260).withEndAction(new Runnable() { public void run() { rootF.removeView(v); } }).start();
  }

  // ---------- depth: what is behind a sheet or page softly blurs and steps back ----------
  int depthN; float depthT; ValueAnimator depthA;
  void depth(boolean on) {
    depthN = Math.max(0, depthN + (on ? 1 : -1));
    final float to = depthN > 0 ? 1f : 0f;
    if (depthA != null) depthA.cancel();
    depthA = Fx.tween(depthT, to, anim ? 420 : 0, new DecelerateInterpolator(2f), new ValueAnimator.AnimatorUpdateListener() {
      @Override public void onAnimationUpdate(ValueAnimator v) { depthT = (Float) v.getAnimatedValue(); applyDepth(); }
    });
  }
  void applyDepth() {
    if (content == null) return;
    float t = Fx.clamp(depthT), k = 1f - .05f * t;
    content.setScaleX(k); content.setScaleY(k); content.setAlpha(1f - .25f * t);
    if (Build.VERSION.SDK_INT >= 31) {
      android.graphics.RenderEffect fx = t < .02f ? null : android.graphics.RenderEffect.createBlurEffect(22f * t, 22f * t, android.graphics.Shader.TileMode.CLAMP);
      content.setRenderEffect(fx); if (nav != null) nav.setRenderEffect(fx);
    }
  }
  void openViewer(String[] urls, int at) {
    if (viewer != null) return;
    viewer = new Viewer(this, urls, at, new Runnable() { public void run() { closeViewer(); } });
    rootF.addView(viewer, -1, -1);
    if (anim) { viewer.setAlpha(0); viewer.animate().alpha(1).setDuration(180).start(); }
  }
  void closeViewer() { final View v = viewer; if (v == null) return; viewer = null; rootF.post(new Runnable() { public void run() { rootF.removeView(v); } }); }

  void categorySheet() {
    LinearLayout g = grp(openSheet("Categories"), null);
    for (final String x : cats) row(g, catIcon(x), x, null, null, null, new Runnable() { public void run() { closeSheet(); setCat(x); } });
  }
  void storageSheet() {
    LinearLayout g = grp(openSheet(getString(R.string.set_storage)), null);
    row(g, R.drawable.ic_database, "Repositories", null, enabled().size() + " on", null, new Runnable() { public void run() { closeSheet(); openRepos(); } });
    row(g, R.drawable.ic_download, getString(R.string.backup_title), getString(R.string.backup_sub), null, null, new Runnable() { public void run() { closeSheet(); backup(); } });
    row(g, R.drawable.ic_arrow_up, getString(R.string.restore_title), getString(R.string.restore_sub), null, null, new Runnable() { public void run() { closeSheet(); restore(); } });
    final TextView dl = row(g, R.drawable.ic_trash, "Delete downloaded installers", "Kept when an install is cancelled or fails", "", null, new Runnable() { public void run() { if (Installer.busy()) { toast("Wait for the current download to finish."); return; } long n = deleteDownloads(); toast("Deleted " + (n / 1048576) + " MB."); closeSheet(); } });
    bg.execute(new Runnable() { public void run() { final long b = downloadsSize(); ui.post(new Runnable() { public void run() { dl.setText(b / 1048576 + " MB"); } }); } });
    final TextView sz = row(g, R.drawable.ic_trash, "Clear cache", null, "", null, new Runnable() { public void run() { clearCache(); closeSheet(); } });
    bg.execute(new Runnable() { public void run() { final long b = size(new File(getCacheDir(), "ic")); ui.post(new Runnable() { public void run() { sz.setText(b / 1048576 + " MB"); } }); } });
  }
  /** What the Settings icon card opens: more from Wishissue, support, and ways to help. */
  void yunoSheet() {
    LinearLayout c = openSheet("Yunoball");
    TextView ver = dimTx("By Wishissue  \u00b7  version " + buildInfo(), 14, 1); tap(ver, new Runnable() { public void run() { secretTap(); } });
    c.addView(ver, lp(-2, -2, 24, 4, 24, 0));
    final List<JSONObject> mine = new ArrayList<>();
    for (JSONObject a : all) if ("wishissue".equalsIgnoreCase(a.optString("by")) || a.optString("id").toLowerCase().contains("github.com/wishissue/")) mine.add(a);
    if (!mine.isEmpty()) {
      LinearLayout g = grp(c, "MORE FROM WISHISSUE");
      for (int i = 0; i < Math.min(5, mine.size()); i++) {
        final JSONObject a = mine.get(i);
        row(g, R.drawable.ic_star, a.optString("name"), a.optString("cat"), null, null, new Runnable() { public void run() { closeSheet(); openDetail(a); } });
      }
      if (mine.size() > 5) row(g, R.drawable.ic_store, "See all " + mine.size() + " apps", null, null, null, new Runnable() { public void run() { closeSheet(); if (sel != null) closeDetail(); showTab(0, true); search.setText("wishissue"); } });
    }
    LinearLayout g = grp(c, "SUPPORT");
    link(g, R.drawable.ic_volunteer, "Donate", "Keep the project going on Ko-fi", DONATE);
    link(g, R.drawable.ic_star, "Star Yunoball on GitHub", "It helps other people find it", "https://github.com/" + REPO);
    link(g, R.drawable.ic_chat, "Join the Discord", "Talk to the people who make this", "https://discord.com/invite/B5scEa987Y");
    row(g, R.drawable.ic_plus, "Add an app", "Paste a link. Yunoball does the rest", null, null, new Runnable() { public void run() { closeSheet(); Adder.open(Main.this, null); } });
    g = grp(c, "THIS APP");
    row(g, R.drawable.ic_external, "Share Yunoball", null, null, null, new Runnable() { public void run() {
      Intent i = new Intent(Intent.ACTION_SEND); i.setType("text/plain"); i.putExtra(Intent.EXTRA_TEXT, "Yunoball, a light store for open-source apps: https://github.com/" + REPO + "/releases/latest");
      try { startActivity(Intent.createChooser(i, "Share Yunoball")); } catch (Exception e) { toast("Can't share from here."); } } });
    row(g, R.drawable.ic_refresh, "Check for a Yunoball update", null, null, null, new Runnable() { public void run() { closeSheet(); selfUpdate(true); } });
  }
  void communitySheet() {
    LinearLayout g = grp(openSheet("Help and community"), null);
    row(g, R.drawable.ic_plus, "Add an app", "Paste a link. Yunoball does the rest", null, null, new Runnable() { public void run() { closeSheet(); Adder.open(Main.this, null); } });
    link(g, R.drawable.ic_chat, "Join the Discord", "Talk to the people who make this", "https://discord.com/invite/B5scEa987Y");
    link(g, R.drawable.ic_volunteer, "Support the project", "ko-fi.com/wishismachine", "https://ko-fi.com/wishismachine");
  }
  void aboutSheet() {
    LinearLayout c = openSheet("About Yunoball");
    c.addView(dimTx("By Wishissue  \u00b7  version " + buildInfo(), 14, 1), lp(-2, -2, 24, 4, 24, 0));
    LinearLayout g = grp(c, "THIS APP");
    row(g, R.drawable.ic_refresh, "Check for a Yunoball update", null, null, null, new Runnable() { public void run() { closeSheet(); selfUpdate(true); } });
    g = grp(c, "CREDITS");
    link(g, R.drawable.ic_star, "Orion Store", "App catalog, and UX inspiration. By RookieEnough", "https://github.com/RookieEnough/Orion-Store");
    link(g, R.drawable.ic_code, "Material Symbols", "Icons by Google, Apache-2.0", "https://github.com/google/material-design-icons");
    link(g, R.drawable.ic_book, "Fonts", "Plus Jakarta Sans and Bagel Fat One, OFL 1.1", "https://fonts.google.com");
    row(g, R.drawable.ic_sparkle, "Design tokens", "Dinoy Raj's Material 3 kit, MIT", null, null, null);
  }
  void link(LinearLayout g, int res, String title, String subText, final String url) {
    row(g, res, title, subText, null, iconView(R.drawable.ic_external, dim), new Runnable() { public void run() { web(url); } });
  }
  String buildInfo() { try { return getPackageManager().getPackageInfo(getPackageName(), 0).versionName; } catch (Exception e) { return "?"; } }
  static long size(File d) { long s = 0; File[] f = d.listFiles(); if (f != null) for (File x : f) s += x.isDirectory() ? size(x) : x.length(); return s; }
  void clearCache() {
    File[] f = new File(getCacheDir(), "ic").listFiles(); if (f != null) for (File x : f) x.delete();
    File[] g = getCacheDir().listFiles(); if (g != null) for (File x : g) if (x.getName().contains(".apk") && !Installer.busy()) x.delete();
    bmps.evictAll(); ready.clear(); Catalog.forget(); toast("Cleared.");
  }
  // ---------- secret ----------
  void secretTap() { long t = System.currentTimeMillis(); taps = t - lastTap < 600 ? taps + 1 : 1; lastTap = t; if (taps >= 7) { taps = 0; secretShow(); } }
  void secretShow() {
    if (secret != null) return;
    secret = new FrameLayout(this); secret.setBackgroundColor(0xFF000000); secret.setAlpha(0); secret.setClickable(true);
    ImageView f = new ImageView(this); f.setImageDrawable(getDrawable(R.drawable.ball)); secret.addView(f, new FrameLayout.LayoutParams(dp(240), dp(240), Gravity.CENTER));
    final TextView t = tx("still here.", 16, 0, 0xCCFFFFFF); t.setAlpha(0); t.setLetterSpacing(.2f);
    FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER); p.topMargin = dp(210); secret.addView(t, p);
    secret.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { closeSecret(); } });
    rootF.addView(secret, -1, -1); secret.animate().alpha(1).setDuration(dur(700)).start(); t.animate().alpha(1).setStartDelay(dur(1200)).setDuration(dur(1200)).start();
    ui.postDelayed(new Runnable() { public void run() { if (secret != null) t.setText("you found me."); } }, 5000);
  }
  void closeSecret() { final View s = secret; secret = null; if (s == null) return; s.animate().alpha(0).setDuration(dur(400)).withEndAction(new Runnable() { public void run() { rootF.removeView(s); } }).start(); }

  // ---------- detail ----------
  void openDetail(JSONObject a) {
    if (sel != null) return;
    sel = a; if (search != null) search.clearFocus(); hideKb(); healApp(a);
    detailLayer = new FrameLayout(this); detailLayer.setBackgroundColor(bg0); detailLayer.setClickable(true); detailLayer.setPadding(0, top, 0, 0);
    final ScrollView sv = new ScrollView(this); sv.setVerticalScrollBarEnabled(false); sv.setOverScrollMode(View.OVER_SCROLL_NEVER);
    LinearLayout c = box(1); c.setPadding(0, dp(64), 0, dp(40) + bot); sv.addView(c); detailLayer.addView(sv, new FrameLayout.LayoutParams(colW(), -1, Gravity.CENTER_HORIZONTAL));
    buildDetail(c, a);
    FrameLayout bk = iconBtn(R.drawable.ic_back, 0, "Back", new Runnable() { public void run() { closeDetail(); } });
    FrameLayout.LayoutParams bp = new FrameLayout.LayoutParams(dp(48), dp(48)); bp.leftMargin = dp(8); bp.topMargin = dp(8); detailLayer.addView(bk, bp);
    final JSONObject aa = a;
    FrameLayout sh = iconBtn(R.drawable.ic_share, 0, "Share", new Runnable() { public void run() { String id = aa.optString("id"); Intent i = new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, aa.optString("name") + " — " + (id.startsWith("https://") ? id.replaceAll("#.*", "") : "https://f-droid.org/packages/" + id + "/")); startActivity(Intent.createChooser(i, "Share")); } });
    FrameLayout.LayoutParams sp = new FrameLayout.LayoutParams(dp(48), dp(48), Gravity.RIGHT); sp.rightMargin = dp(8); sp.topMargin = dp(8); detailLayer.addView(sh, sp);
    rootF.addView(detailLayer, -1, -1); depth(true);
    detailLayer.setTranslationY(getResources().getDisplayMetrics().heightPixels);
    if (anim) detailLayer.animate().translationY(0).setDuration(520).setInterpolator(Fx.SNAP).start(); else detailLayer.setTranslationY(0);
  }
  void closeDetail() {
    if (detailLayer == null) return;
    final View d = detailLayer; sel = null; detailLayer = null; detailBtn = null; stateLine = null; detailTrash = null; depth(false);
    Runnable gone = new Runnable() { public void run() { rootF.removeView(d); } };
    if (d.getTranslationX() > 0) d.animate().translationX(getResources().getDisplayMetrics().widthPixels).setDuration(dur(260)).setInterpolator(new android.view.animation.AccelerateInterpolator(1.4f)).withEndAction(gone).start(); // finished a sideways swipe
    else d.animate().translationY(getResources().getDisplayMetrics().heightPixels).setDuration(dur(320)).setInterpolator(new android.view.animation.AccelerateInterpolator(1.7f)).withEndAction(gone).start();
  }
  void buildDetail(LinearLayout c, final JSONObject a) {
    LinearLayout h = box(0); h.setGravity(Gravity.CENTER_VERTICAL);
    Pic ic = new Pic(this, Pic.ICON, 0, false); loadPic(ic, a.optString("icon"), dp(96), a.optString("name"), 0); h.addView(ic, dp(96), dp(96));
    LinearLayout col = box(1); col.setGravity(Gravity.CENTER_VERTICAL);
    TextView nm = tx(a.optString("name"), 26, 3); nm.setMaxLines(2); nm.setEllipsize(TextUtils.TruncateAt.END); col.addView(nm);
    if (!a.optString("by").isEmpty()) col.addView(dimTx(a.optString("by"), 14, 1), lp(-2, -2, 0, 6, 0, 0));
    h.addView(col, lp(0, -2, 18, 0, 0, 0)); ((LinearLayout.LayoutParams) col.getLayoutParams()).weight = 1;
    c.addView(h, lp(-1, -2, 24, 8, 24, 20));

    LinearLayout ar = box(0); ar.setGravity(Gravity.CENTER_VERTICAL);
    detailBtn = new Btn(this, "Get", Btn.FILLED, 0, true, new Runnable() { public void run() { act(a); } });
    ar.addView(detailBtn, new LinearLayout.LayoutParams(0, -2, 1));
    detailTrash = iconBtn(R.drawable.ic_trash, 1, "Uninstall", new Runnable() { public void run() { uninstall(a); } });
    ar.addView(detailTrash, lp(dp(48), dp(48), 10, 0, 0, 0));
    if (a.optString("id").startsWith("http")) ar.addView(iconBtn(R.drawable.ic_external, 1, "Open source page", new Runnable() { public void run() { web(a.optString("id")); } }), lp(dp(48), dp(48), 4, 0, 0, 0));
    c.addView(ar, lp(-1, -2, 24, 0, 20, 0));
    stateLine = dimTx("", 13, 1); stateLine.setPadding(dp(4), 0, 0, 0);
    c.addView(stateLine, lp(-2, -2, 24, 12, 24, 0));
    String label = appLabel(a);
    if (!label.isEmpty()) c.addView(dimTx(label, 13, 2), lp(-1, -2, 28, 6, 24, 0));
    if (a.optBoolean("mod")) {
      c.addView(dimTx("Mod: a third-party build. Use at your own risk.", 13, 1), lp(-1, -2, 28, 8, 24, 0));
    }

    String when = ago(a.optString("updated")), lic = a.optString("license");
    if (!when.isEmpty() || !lic.isEmpty()) c.addView(dimTx(when + (when.isEmpty() || lic.isEmpty() ? "" : "  ·  ") + lic, 13, 1), lp(-2, -2, 28, 6, 24, 0));
    Wrap extra = new Wrap(this, dp(8), dp(8)); extra.setPadding(dp(24), dp(12), dp(24), 0);
    extra.addView(new Btn(this, "What’s new", Btn.OUTLINE, 0, false, new Runnable() { public void run() { whatsNew(a); } }));
    extra.addView(new Btn(this, getString(isFav(a.optString("id")) ? R.string.fav_remove : R.string.fav_add), Btn.OUTLINE, R.drawable.ic_heart, false, new Runnable() { public void run() {
      boolean on = toggleFav(a.optString("id")); toast(getString(on ? R.string.fav_added : R.string.fav_removed)); rebuildDetail(); } }));
    if (apk(a.optString("id")) != null && !Installer.prog.containsKey(a.optString("id"))) extra.addView(new Btn(this, "Delete download", Btn.OUTLINE, 0, false, new Runnable() { public void run() {
      File f = apk(a.optString("id")); if (f != null) f.delete(); prefs.edit().remove("dl_" + a.optString("id")).apply(); toast("Deleted the downloaded file."); rebuildDetail(); } }));
    if (inst.get(pkg(a)) != null) {
      final String id = a.optString("id");
      extra.addView(new Btn(this, prefs.getBoolean("pin_" + id, false) ? "Unpin" : "Pin", Btn.OUTLINE, 0, false, new Runnable() { public void run() {
        boolean on = !prefs.getBoolean("pin_" + id, false); prefs.edit().putBoolean("pin_" + id, on).apply(); toast(on ? "Pinned. No updates for this app." : "Unpinned."); refreshInstalled(); rebuildDetail(); } }));
      if (upIds.contains(id)) extra.addView(new Btn(this, getString(R.string.skip_version), Btn.OUTLINE, 0, false, new Runnable() { public void run() {
        prefs.edit().putString("skip_" + id, a.optString("ver")).apply(); toast("Skipped."); refreshInstalled(); rebuildDetail(); } }));
      else if (!a.optString("ver").isEmpty() && a.optString("ver").equals(prefs.getString("skip_" + id, ""))) extra.addView(new Btn(this, "Undo skip", Btn.OUTLINE, 0, false, new Runnable() { public void run() {
        prefs.edit().remove("skip_" + id).apply(); toast("This version is offered again."); refreshInstalled(); rebuildDetail(); } }));
      extra.addView(new Btn(this, getString(R.string.sign_button), Btn.OUTLINE, 0, false, new Runnable() { public void run() { signingSheet(a); } }));
      extra.addView(new Btn(this, "App info", Btn.OUTLINE, 0, false, new Runnable() { public void run() { appInfo(a); } }));
    }
    if (prefs.getBoolean("link_" + a.optString("id"), false)) extra.addView(new Btn(this, "Unlink", Btn.OUTLINE, 0, false, new Runnable() { public void run() { link(a, null); } }));
    else if (!libIds.contains(a.optString("id"))) extra.addView(new Btn(this, "Already installed?", Btn.OUTLINE, 0, false, new Runnable() { public void run() { linkSheet(a); } }));
    c.addView(extra, new LinearLayout.LayoutParams(-1, -2));

    LinearLayout st = box(0);
    String cat = a.optString("cat"); String[] k = {"CATEGORY", "VERSION", "SIZE"};
    String[] vv = {cat, a.optString("ver").isEmpty() ? "Latest" : a.optString("ver"), a.optString("size").isEmpty() ? "—" : a.optString("size")};
    for (int i = 0; i < 3; i++) {
      LinearLayout x = box(1); x.setBackground(rr(sc, 20)); x.setPadding(dp(10), dp(14), dp(10), dp(14));
      TextView l = fit(k[i], 11, 2, dim, 8); l.setLetterSpacing(.04f); x.addView(l, new LinearLayout.LayoutParams(-1, -2));
      TextView t = fit(vv[i], 15, 2, fg, 11); t.setMaxLines(3); x.addView(t, lp(-1, -2, 0, 6, 0, 0));
      LinearLayout.LayoutParams p = lp(0, -1, i == 0 ? 0 : 4, 0, i == 2 ? 0 : 4, 0); p.weight = 1; st.addView(x, p);
    }
    c.addView(st, lp(-1, -2, 20, 20, 20, 0));

    JSONArray s = a.optJSONArray("shots");
    if (s != null && s.length() > 0) {
      LinearLayout row = box(0); row.setPadding(dp(20), 0, dp(10), 0);
      final String[] urls = new String[s.length()]; for (int i = 0; i < s.length(); i++) urls[i] = s.optString(i);
      for (int i = 0; i < s.length(); i++) { final int at = i; Pic v = new Pic(this, Pic.COVER, 24, true); loadPic(v, s.optString(i), 900, "", i == 0 ? 0 : 1); v.setContentDescription("Screenshot " + (i + 1)); tap(v, new Runnable() { public void run() { openViewer(urls, at); } }); row.addView(v, lp(dp(180), dp(380), 0, 0, 10, 0)); }
      c.addView(gap(24)); c.addView(hscroll(row));
    }
    if (!a.optString("sum").isEmpty()) {
      LinearLayout ac = box(1); ac.setBackground(surf(sc, 24)); ac.setPadding(dp(20), dp(18), dp(20), dp(16));
      ac.addView(tx("About", 18, 3));
      final TextView sum = tx(a.optString("sum"), 15, 0); sum.setMaxLines(4); sum.setEllipsize(TextUtils.TruncateAt.END); sum.setLineSpacing(0, 1.2f);
      ac.addView(sum, lp(-1, -2, 0, 10, 0, 0));
      if (a.optString("sum").length() > 140) {
        final TextView more = tx("Read more", 14, 2); ac.addView(more, lp(-2, -2, 0, 12, 0, 0));
        tap(ac, new Runnable() { public void run() { TextView full = tx(a.optString("sum"), 16, 0); full.setLineSpacing(0, 1.3f); openSheet(a.optString("name")).addView(full, lp(-1, -2, 24, 12, 24, 0)); } });
      }
      c.addView(ac, lp(-1, -2, 20, 24, 20, 0));
    }
    refreshDetail();
  }
  /** The small line under the install state: pinned or skipped, and whether there is a build for this device. */
  String appLabel(JSONObject a) {
    String id = a.optString("id"), v = a.optString("ver"); List<String> parts = new ArrayList<>();
    if (inst.get(pkg(a)) != null) {
      if (prefs.getBoolean("pin_" + id, false)) parts.add(getString(R.string.label_pinned));
      else if (!v.isEmpty() && v.equals(prefs.getString("skip_" + id, ""))) parts.add(getString(R.string.label_skipped, v.replaceFirst("^[vV]", "")));
    }
    if (fits(a)) parts.add(getString(tv ? R.string.label_fits_tv : R.string.label_fits));
    return TextUtils.join("  ·  ", parts);
  }
  /** Only claimed on real data: a build that names one of this device's ABIs, or an F-Droid build (those are filtered by minSdk) with no native code. */
  static boolean fits(JSONObject a) {
    JSONObject b = build(a); if (b == null) return false;
    JSONArray abi = b.optJSONArray("abi"); return abi != null && abi.length() > 0 || b.optLong("code") > 0;
  }
  /** Draws the open app page again in place, keeping the scroll position. */
  void rebuildDetail() {
    if (sel == null || detailLayer == null) return;
    ScrollView sv = (ScrollView) detailLayer.getChildAt(0); LinearLayout c = (LinearLayout) sv.getChildAt(0);
    c.removeAllViews(); buildDetail(c, sel);
  }
  static String ago(String day) {
    try { long d = (System.currentTimeMillis() - new java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).parse(day).getTime()) / 86400000L;
      return d < 1 ? "Updated today" : d == 1 ? "Updated yesterday" : "Updated " + d + " days ago"; } catch (Exception e) { return ""; }
  }
  void whatsNew(final JSONObject a) {
    bg.execute(new Runnable() { public void run() {
      String text = a.optString("notes"), meta = "";
      try {
        String id = a.optString("id");
        if (Sources.isLink(id)) {
          if (text.isEmpty()) { JSONObject r = Sources.latest(id); text = r.optString("body", r.optString("description")); }
          if (id.startsWith("https://github.com/")) try { JSONObject r = new JSONObject(fetch("https://api.github.com/repos/" + Uri.parse(id).getPath().substring(1)));
            JSONObject l = r.optJSONObject("license"); meta = r.optInt("stargazers_count") + " stars" + (l == null ? "" : "  ·  " + l.optString("spdx_id")) + "\n\n"; } catch (Exception e) { /* extras only */ }
        }
      } catch (Exception e) { if (text.isEmpty()) text = "Could not load release notes. Try again later."; }
      final String out = meta + (text.isEmpty() ? "No release notes for this version." : text);
      ui.post(new Runnable() { public void run() {
        if (sel != a) return;
        String v = a.optString("ver");
        LinearLayout c = openSheet("What’s new");
        c.addView(dimTx(a.optString("name") + (v.isEmpty() ? "" : "  ·  version " + v), 14, 1), lp(-1, -2, 24, 4, 24, 0));
        c.addView(Md.view(Main.this, out, 15), lp(-1, -2, 24, 16, 24, 0));
      } });
    } });
  }
  /** The SHA-256 fingerprint of the installed copy (and of a kept download), so it can be compared with the developer's. */
  void signingSheet(final JSONObject a) {
    final String pk = pkg(a);
    bg.execute(new Runnable() { public void run() {
      String i = "", d = "";
      try { i = Updates.fingerprint(getPackageManager().getPackageInfo(pk, 64)); } catch (Exception e) { }
      File f = apk(a.optString("id"));
      if (f != null) try { d = Updates.fingerprint(getPackageManager().getPackageArchiveInfo(f.getPath(), 64)); } catch (Exception e) { }
      final String fi = i, fd = d;
      ui.post(new Runnable() { public void run() {
        LinearLayout c = openSheet(getString(R.string.sign_title));
        c.addView(dimTx(getString(R.string.sign_about), 14, 0), lp(-1, -2, 24, 4, 24, 0));
        fpBlock(c, getString(R.string.sign_installed), fi);
        if (!fd.isEmpty()) {
          fpBlock(c, getString(R.string.sign_download), fd);
          c.addView(dimTx(getString(fd.equals(fi) ? R.string.sign_same : R.string.sign_mismatch), 13, 1), lp(-1, -2, 24, 12, 24, 0));
        }
      } });
    } });
  }
  void fpBlock(LinearLayout c, String label, final String fp) {
    TextView l = dimTx(label, 12, 2); l.setLetterSpacing(.04f); c.addView(l, lp(-2, -2, 24, 18, 24, 0));
    LinearLayout b = box(1); b.setBackground(surf(sc, 20)); b.setPadding(dp(16), dp(14), dp(16), dp(14));
    TextView t = tx(fp.length() < 95 ? getString(R.string.sign_unknown) : fp.substring(0, 47) + "\n" + fp.substring(48), 13, 1); t.setTypeface(Typeface.MONOSPACE); b.addView(t);
    if (fp.length() >= 95) {
      b.addView(dimTx(getString(R.string.sign_tap), 12, 1), lp(-2, -2, 0, 8, 0, 0));
      tap(b, new Runnable() { public void run() {
        ((android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(android.content.ClipData.newPlainText("SHA-256", fp)); toast(getString(R.string.sign_copied)); } });
    }
    c.addView(b, lp(-1, -2, 20, 6, 20, 0));
  }
  /** Settings > GitHub token: an optional token that lifts GitHub's anonymous rate limit. */
  void tokenSheet() {
    LinearLayout c = openSheet(getString(R.string.token_title));
    c.addView(dimTx(getString(R.string.token_about), 14, 0), lp(-1, -2, 24, 4, 24, 0));
    final EditText et = new EditText(this); et.setSingleLine(); et.setTextColor(fg); et.setHintTextColor(dim); et.setTextSize(15); et.setHint(getString(R.string.token_hint));
    et.setInputType(129); et.setTypeface(Typeface.MONOSPACE); et.setBackground(rr(sc, 100)); et.setPadding(dp(20), dp(16), dp(20), dp(16));
    c.addView(et, lp(-1, -2, 24, 16, 24, 0));
    c.addView(new Btn(this, getString(R.string.token_save), Btn.FILLED, 0, true, new Runnable() { public void run() {
      String v = et.getText().toString().trim();
      if (!v.matches("[A-Za-z0-9_\\-]{8,255}")) { toast(getString(R.string.token_invalid)); return; }
      prefs.edit().putString("ghtoken", v).apply(); token = v; closeSheet(); toast(getString(R.string.token_saved)); settingsRefresh(); } }), lp(-1, -2, 24, 14, 24, 0));
    if (!prefs.getString("ghtoken", "").isEmpty()) c.addView(new Btn(this, getString(R.string.token_clear), Btn.TONAL, 0, true, new Runnable() { public void run() {
      prefs.edit().remove("ghtoken").apply(); token = ""; closeSheet(); toast(getString(R.string.token_removed)); settingsRefresh(); } }), lp(-1, -2, 24, 8, 24, 0));
  }
  void settingsRefresh() {
    View old = pages[3]; if (old == null) return;
    boolean shown = old.getParent() != null; if (shown) content.removeView(old);
    pages[3] = settingsPage(); pages[3].setPadding(0, top, 0, 0); if (shown) content.addView(pages[3], -1, -1);
    insets();
  }

  // ---------- backup and restore ----------
  static final int REQ_BACKUP = 41, REQ_RESTORE = 42;
  static final String[] BOOL_KEYS = {"mods", "autocheck", "wifi", "askinstall", "proxy", "anim", "bgany", "charging", "quiet"}, SET_KEYS = {"on", "repos", "fav"};
  static boolean has(String[] a, String k) { for (String x : a) if (x.equals(k)) return true; return false; }
  /** Only these settings are saved: never download paths, tokens or anything tied to this one phone. */
  JSONObject exportPrefs() throws JSONException {
    JSONObject o = new JSONObject();
    for (Map.Entry<String, ?> e : prefs.getAll().entrySet()) {
      String k = e.getKey(); Object v = e.getValue();
      if (v instanceof Boolean && (has(BOOL_KEYS, k) || k.startsWith("pin_"))) o.put(k, v);
      else if (v instanceof Integer && (k.equals("theme") || k.equals("mode") || k.equals("sort") || k.equals("ui") || k.equals("wlook2"))) o.put(k, v);
      else if (v instanceof String && k.startsWith("skip_")) o.put(k, v);
      else if (v instanceof Set && has(SET_KEYS, k)) o.put(k, new JSONArray((Set<?>) v));
    }
    return new JSONObject().put("app", "yunoball").put("format", 1).put("version", buildInfo()).put("prefs", o).put("library", exportLibrary());
  }
  /** The installed apps Yunoball knows, worked out from scratch: the screen's own list may not be loaded, or may show only TV apps. */
  JSONArray exportLibrary() throws JSONException {
    List<JSONObject> apps = Catalog.load(this, prefs, enabled(), null);
    Map<String, PackageInfo> m = new HashMap<>();
    for (PackageInfo p : getPackageManager().getInstalledPackages(0)) m.put(p.packageName, p);
    Map<String, String> found = Match.find(this, prefs, apps, m);
    JSONArray out = new JSONArray();
    for (JSONObject a : apps) {
      String k = found.get(a.optString("id"));
      if (k != null) out.put(new JSONObject().put("id", a.optString("id")).put("pkg", k).put("name", a.optString("name")));
    }
    return out;
  }
  /** The library part of a backup, cleaned up. Backups from before 0.24 have none. */
  static JSONArray cleanLibrary(JSONArray in) throws JSONException {
    JSONArray out = new JSONArray();
    for (int i = 0; in != null && i < in.length() && out.length() < 2000; i++) {
      JSONObject x = in.optJSONObject(i); if (x == null) continue;
      String id = x.optString("id"), pk = x.optString("pkg"), nm = x.optString("name");
      if (id.isEmpty() || id.length() > 400 || pk.length() > 400 || nm.length() > 400) continue;
      out.put(new JSONObject().put("id", id).put("pkg", pk).put("name", nm));
    }
    return out;
  }
  /** Reads a backup defensively: known keys only, right types only, sane sizes, https sources only. */
  void importPrefs(JSONObject root) throws Exception {
    if (!"yunoball".equals(root.optString("app")) || root.optInt("format") != 1) throw new Exception("not a backup");
    JSONObject p = root.getJSONObject("prefs"); SharedPreferences.Editor ed = prefs.edit(); java.util.Iterator<String> it = p.keys();
    while (it.hasNext()) {
      String k = it.next(); Object v = p.get(k); if (k.length() > 400) continue;
      if (v instanceof Boolean && (has(BOOL_KEYS, k) || k.startsWith("pin_"))) ed.putBoolean(k, (Boolean) v);
      else if (v instanceof Integer) {
        int n = (Integer) v;
        if ((k.equals("ui") && n >= 0 && n <= 2) || (k.equals("wlook2") && n >= 0 && n < Widgets.LOOKS.length)) ed.putInt(k, n);
        if (k.equals("theme") && n >= 0 && n < PAL.length) ed.putInt(k, n); else if (k.equals("mode") && n >= 0 && n <= 2) ed.putInt(k, n); else if (k.equals("sort") && n >= 0 && n <= 3) ed.putInt(k, n);
      }
      else if (v instanceof String && k.startsWith("skip_") && ((String) v).length() < 200) ed.putString(k, (String) v);
      else if (v instanceof JSONArray && has(SET_KEYS, k)) {
        Set<String> s = new HashSet<>(); JSONArray a = (JSONArray) v;
        for (int i = 0; i < a.length() && i < 2000; i++) { String x = a.optString(i); if (x.length() > 400 || !k.equals("fav") && !x.startsWith("https://")) continue; s.add(x); }
        ed.putStringSet(k, s);
      }
    }
    if (p.has("on")) ed.putBoolean("onboarded", true);
    JSONArray lib = cleanLibrary(root.optJSONArray("library"));
    if (lib.length() > 0) ed.putString("restore_lib", lib.toString()); else ed.remove("restore_lib");
    ed.commit();
    Updates.reschedule(this); // the background check follows the restored Wi-Fi and charging choices
  }
  Pop restorePop; boolean restoreLooking;
  /** After a restore, once the restored sources have loaded: offer to install what was in the library and isn't on this phone. */
  void offerRestore() {
    final String saved = prefs.getString("restore_lib", "");
    if (saved.isEmpty() || restoreLooking || !resumed || isFinishing() || !dataReady || loading != null || repos != null || restorePop != null && restorePop.isShowing()) return;
    restoreLooking = true;
    bg.execute(new Runnable() { public void run() {
      final List<JSONObject> todo = new ArrayList<>(); int lost = 0;
      try {
        JSONArray lib = new JSONArray(saved);
        List<JSONObject> apps = fit(Catalog.load(Main.this, prefs, enabled(), null));
        Map<String, PackageInfo> m = new HashMap<>();
        for (PackageInfo p : getPackageManager().getInstalledPackages(0)) m.put(p.packageName, p);
        Map<String, String> found = Match.find(Main.this, prefs, apps, m);
        Set<String> seen = new HashSet<>();
        for (int i = 0; i < lib.length(); i++) {
          JSONObject want = lib.getJSONObject(i); String id = want.optString("id"), pk = want.optString("pkg");
          if (m.containsKey(pk) || found.containsKey(id)) continue;
          JSONObject hit = null;
          for (JSONObject a : apps) if (a.optString("id").equals(id)) { hit = a; break; }
          if (hit == null && !pk.isEmpty()) for (JSONObject a : apps) if (!a.optBoolean("mod") && pk.equals(Match.pkgOf(a))) { hit = a; break; }
          if (hit != null && (found.containsKey(hit.optString("id")) || m.containsKey(Match.pkgOf(hit)))) continue;
          String hid = hit == null ? "" : hit.optString("id");
          if (hit == null || build(hit) == null && !(hid.startsWith("http") && Sources.isLink(hid))) { lost++; continue; }
          if (seen.add(hid)) todo.add(hit);
        }
      } catch (Exception e) { todo.clear(); lost = -1; }
      final int missing = lost;
      ui.post(new Runnable() { public void run() {
        restoreLooking = false;
        if (current != Main.this || !resumed || isFinishing() || loading != null || !saved.equals(prefs.getString("restore_lib", ""))) return;
        if (missing < 0) { prefs.edit().remove("restore_lib").apply(); return; }
        if (todo.isEmpty()) {
          if (missing > 0 && !failed.isEmpty()) return; // a source didn't load: look again next time
          prefs.edit().remove("restore_lib").apply();
          toast(missing == 0 ? getString(R.string.restore_all_here) : getResources().getQuantityString(R.plurals.restore_missing, missing, missing));
          return;
        }
        restorePop = new Pop(Main.this, R.drawable.ic_download, getResources().getQuantityString(R.plurals.restore_ask, todo.size(), todo.size()),
            getString(R.string.restore_ask_sub) + (missing > 0 ? " " + getResources().getQuantityString(R.plurals.restore_missing, missing, missing) : ""));
        for (JSONObject a : todo) restorePop.body.addView(dimTx("•  " + a.optString("name") + (a.optBoolean("mod") ? "  ·  Mod" : ""), 14, 1), lp(-1, -2, 0, 10, 0, 0));
        restorePop.button(getString(R.string.restore_install), new Runnable() { public void run() {
          if (prefs.getString("restore_lib", "").isEmpty()) return; // a second tap
          if (!canInstall()) { permissionDialog("restore", getString(R.string.restore_what)); return; }
          if (prefs.getBoolean("wifi", false) && Installer.metered()) { toast("Wi-Fi only is on."); return; }
          prefs.edit().remove("restore_lib").apply();
          for (JSONObject a : todo) enqueue(a);
        } }).button(getString(R.string.restore_not_now), new Runnable() { public void run() { prefs.edit().remove("restore_lib").apply(); } }).open();
      } });
    } });
  }
  void backup() {
    try { startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("application/json").putExtra(Intent.EXTRA_TITLE, "yunoball-backup.json"), REQ_BACKUP); }
    catch (Exception e) { toast(getString(R.string.no_file_picker)); }
  }
  void restore() {
    try { startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"), REQ_RESTORE); }
    catch (Exception e) { toast(getString(R.string.no_file_picker)); }
  }
  @Override protected void onActivityResult(int req, int res, Intent d) {
    super.onActivityResult(req, res, d);
    if (res != RESULT_OK || d == null || d.getData() == null || req != REQ_BACKUP && req != REQ_RESTORE) return;
    final Uri u = d.getData(); final boolean save = req == REQ_BACKUP;
    bg.execute(new Runnable() { public void run() {
      try {
        if (save) {
          try (OutputStream o = getContentResolver().openOutputStream(u, "wt")) { o.write(exportPrefs().toString(2).getBytes("UTF-8")); }
          toast(getString(R.string.backup_done));
        } else {
          ByteArrayOutputStream o = new ByteArrayOutputStream();
          try (InputStream in = getContentResolver().openInputStream(u)) { byte[] b = new byte[8192]; for (int n; (n = in.read(b)) > 0; ) { o.write(b, 0, n); if (o.size() > 524288) throw new IOException("too big"); } }
          importPrefs(new JSONObject(o.toString("UTF-8")));
          Installer.later = getString(R.string.restore_done); ui.post(new Runnable() { public void run() { recreate(); } });
        }
      } catch (Exception e) { toast(getString(save ? R.string.backup_failed : R.string.restore_failed)); }
    } });
  }
  void appInfo(JSONObject a) {
    try { startActivity(new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + pkg(a)))); } catch (Exception e) { toast("Can't open that from here."); }
  }
  /** For apps we can't recognise by ourselves: the person points at the installed one. */
  void linkSheet(final JSONObject a) {
    LinearLayout c = openSheet("Which one is it?");
    c.addView(dimTx("Pick the installed app that is " + a.optString("name") + ".", 14, 1), lp(-1, -2, 24, 4, 24, 8));
    final Map<String, String> names = new HashMap<>(); List<String> list = new ArrayList<>();
    for (PackageInfo p : inst.values()) {
      if (p.applicationInfo == null || (p.applicationInfo.flags & android.content.pm.ApplicationInfo.FLAG_SYSTEM) != 0 || p.packageName.equals(getPackageName())) continue;
      names.put(p.packageName, p.applicationInfo.loadLabel(getPackageManager()).toString()); list.add(p.packageName);
    }
    Collections.sort(list, new Comparator<String>() { public int compare(String x, String y) { return names.get(x).compareToIgnoreCase(names.get(y)); } });
    for (final String k : list) {
      LinearLayout r = box(1); r.setPadding(dp(24), dp(12), dp(24), dp(12)); r.setBackground(surf(bg0, 0));
      r.addView(tx(names.get(k), 16, 2)); r.addView(dimTx(k, 12, 1));
      tap(r, new Runnable() { public void run() { link(a, k); } });
      c.addView(r, new LinearLayout.LayoutParams(-1, -2));
    }
  }
  /** Ties a listing to an installed package, or unties it when the package is null. */
  void link(JSONObject a, String k) {
    String id = a.optString("id"); SharedPreferences.Editor ed = prefs.edit();
    if (k == null) ed.remove(id).remove("link_" + id);
    else {
      for (JSONObject x : all) if (prefs.getBoolean("link_" + x.optString("id"), false) && k.equals(prefs.getString(x.optString("id"), ""))) ed.remove(x.optString("id")).remove("link_" + x.optString("id"));
      ed.putString(id, k).putBoolean("link_" + id, true);
    }
    ed.apply(); closeSheet(); closeDetail(); refreshInstalled(); toast(k == null ? "Unlinked." : "Linked. Find it in your Library.");
  }
  void refreshDetail() {
    if (sel == null || detailBtn == null) return;
    String id = sel.optString("id"); Integer p = Installer.prog.get(id); PackageInfo pi = inst.get(pkg(sel)); boolean has = libIds.contains(id);
    long[] sz = Installer.size.get(id); boolean wait = Installer.waiting(id);
    detailBtn.progress(p == null ? -1f : wait ? 0f : p > 100 ? 1f : Math.max(0, p) / 100f);
    if (p != null) detailBtn.set(wait ? "Queued · tap to cancel" : p > 100 ? "Installing…" : sz == null ? "Getting…  ·  tap to cancel" : "Cancel  ·  " + p + "%", Btn.TONAL, 0);
    else if (apk(id) != null && (!has || upIds.contains(id))) detailBtn.set("Install", Btn.FILLED, R.drawable.ic_download);
    else if (upIds.contains(id)) detailBtn.set("Update", Btn.FILLED, R.drawable.ic_arrow_up);
    else if (has) detailBtn.set("Open", Btn.OUTLINE, R.drawable.ic_open);
    else detailBtn.set("Get", Btn.FILLED, R.drawable.ic_download);
    detailTrash.setVisibility(has && p == null ? View.VISIBLE : View.GONE);
    boolean other = sel.optBoolean("mod") && pi != null && !has;
    stateLine.setText(p != null ? Installer.line(id)
        : other ? "The official app is installed. Uninstall it before installing this mod." : has && pi != null ? "Installed v" + pi.versionName + (upIds.contains(id) ? "  ·  update ready" : "  ·  up to date") : pi != null ? "Another version of this app is installed" : "Not installed");
  }

  // ---------- data ----------
  /** Mobile mode lists phone apps, TV mode lists TV apps. The two never mix. */
  List<JSONObject> fit(List<JSONObject> in) { return fit(in, tv); }
  static List<JSONObject> fit(List<JSONObject> in, boolean tv) { List<JSONObject> o = new ArrayList<>(); for (JSONObject a : in) if (a.optBoolean("tv") == tv) o.add(a); return o; }
  /** The side-by-side test copy: a release APK would install the real app, not replace this one. */
  static boolean testBuild(Context c) { return c.getPackageName().endsWith(".test"); }
  static boolean tvMode(Context c, SharedPreferences prefs) { int ui = prefs.getInt("ui", 0); return ui == 2 || ui == 0 && c.getPackageManager().hasSystemFeature("android.software.leanback"); }
  void show(final List<JSONObject> every, final boolean manual) {
    ui.post(new Runnable() {
      public void run() {
        final List<JSONObject> got = fit(every);
        boolean same = dataReady && got.size() == all.size();
        for (int i = 0; same && i < got.size(); i++) same = got.get(i) == all.get(i);
        if (same) { // nothing changed: don't rebuild the screen under the person's finger
          if (manual) { // ask each installed app's project itself, then say how it went
            Live.force = true;
            Live.whenDone = new Runnable() { public void run() { ui.postDelayed(new Runnable() { public void run() { toast(upList.isEmpty() ? "All up to date." : upList.size() + (upList.size() == 1 ? " update available." : " updates available.")); upHeader(); } }, 500); } };
          }
          refreshInstalled();
          return;
        }
        dataVersion++;
        all.clear(); all.addAll(got); catCount.clear();
        for (JSONObject a : all) { String c = a.optString("cat"); Integer v = catCount.get(c); catCount.put(c, v == null ? 1 : v + 1); }
        hasMods = false; for (JSONObject a : all) hasMods |= a.optBoolean("mod");
        cats.clear(); for (String c : catCount.keySet()) if (catCount.get(c) >= 3 && !c.equals("Other")) cats.add(c);
        Collections.sort(cats, new Comparator<String>() { public int compare(String x, String y) { return catCount.get(y) - catCount.get(x); } });
        if (cats.size() > 20) cats.subList(20, cats.size()).clear();
        if (!cat.equals("All") && !cat.equals("TV") && !(hasMods && cat.equals("Mods")) && !(cat.equals("Favorites") && !pref("fav").isEmpty()) && !cats.contains(cat)) cat = "All";
        dataReady = true; chips(); refreshInstalled(); resumePending();
        if (manual) ui.postDelayed(new Runnable() { public void run() { toast(upList.isEmpty() ? "All up to date." : upList.size() + " updates available."); } }, 400);
      }
    });
  }
  static final ExecutorService loader = pool(1, new java.util.concurrent.LinkedBlockingQueue<Runnable>()), net = pool(3, new java.util.concurrent.LinkedBlockingQueue<Runnable>());
  volatile int gen;
  String loading; int step, steps; final Map<String, String> failed = new ConcurrentHashMap<>(); final Map<String, Integer> counts = new ConcurrentHashMap<>();
  void status(final String s) { ui.post(new Runnable() { public void run() {
    boolean rebuild = all.isEmpty(); loading = s; // only the status card changes once apps are on screen
    if (rebuild) dynamic(); else statusCard();
    if (repos != null) drawRepos(); } }); }
  boolean isFav(String id) { return pref("fav").contains(id); }
  /** Flips the favorite flag and returns the new state. */
  boolean toggleFav(String id) {
    Set<String> s = pref("fav"); boolean on = s.add(id); if (!on) s.remove(id);
    prefs.edit().putStringSet("fav", s).apply();
    if (cat.equals("Favorites") && s.isEmpty()) cat = "All";
    chips(); filter(); dynamic(); return on;
  }
  String sortName(int s) { return getString(s == 1 ? R.string.sort_recent : s == 2 ? R.string.sort_az : s == 3 ? R.string.sort_za : R.string.sort_match); }
  /** Long-press on a row: the few things people do most, one tap away. */
  void quickSheet(final JSONObject a) {
    final String id = a.optString("id"), nm = a.optString("name");
    LinearLayout g = grp(openSheet(nm), null);
    row(g, R.drawable.ic_info, "Open page", null, null, null, new Runnable() { public void run() { closeSheet(); openDetail(a); } });
    row(g, R.drawable.ic_heart, isFav(id) ? "Remove from favorites" : "Add to favorites", null, null, null, new Runnable() { public void run() {
      closeSheet(); boolean on = toggleFav(id); toast(getString(on ? R.string.fav_added : R.string.fav_removed)); filter(); for (BaseAdapter b : adapters) b.notifyDataSetChanged(); } });
    row(g, R.drawable.ic_share, "Share", null, null, null, new Runnable() { public void run() {
      closeSheet(); Intent i = new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, nm + (id.startsWith("https://") ? " — " + id.replaceAll("#.*", "") : ""));
      try { startActivity(Intent.createChooser(i, null)); } catch (Exception e) { toast("Nothing to share with"); } } });
    if (libIds.contains(id)) row(g, R.drawable.ic_trash, "Uninstall", null, null, null, new Runnable() { public void run() { closeSheet(); uninstall(a); } });
  }
  void sortSheet() {
    LinearLayout g = grp(openSheet(getString(R.string.sort_title)), null);
    final int now = prefs.getInt("sort", 0);
    for (int i = 0; i < 4; i++) {
      final int k = i;
      row(g, i == now ? R.drawable.ic_check : R.drawable.ic_tune, sortName(i), null, null, null, new Runnable() { public void run() {
        prefs.edit().putInt("sort", k).apply(); closeSheet(); filter(); dynamic(); if (storeList != null) storeList.setSelection(0); } });
    }
  }
  Set<String> pref(String k) { return new HashSet<>(prefs.getStringSet(k, new HashSet<String>())); }
  /** Enabled sources in priority order: the first one to list an app wins. */
  List<String> enabled() { return Sources.enabled(prefs); }
  File cacheOf(String u) { return Catalog.cacheOf(this, u); }
  List<JSONObject> cached(List<String> urls) { return Catalog.load(this, prefs, urls, counts); }
  void load(final boolean manual) {
    if (manual) toast("Checking…");
    final int g = ++gen; final List<String> urls = enabled();
    loader.execute(new Runnable() {
      public void run() {
        if (g != gen) return;
        List<JSONObject> got = cached(urls);
        if (urls.isEmpty() || !manual && !got.isEmpty()) show(got, false);
        // While something is downloading, an automatic refresh waits: the connection and the phone are busy enough.
        boolean auto = manual || prefs.getBoolean("autocheck", true) && !Installer.busy();
        final List<String> todo = new ArrayList<>();
        for (String u : urls) if (auto || !cacheOf(u).exists()) todo.add(u);
        Sources.found.set(0); step = 0; steps = todo.size();
        if (!todo.isEmpty()) status(names(todo));
        // Every source at once, so one slow server no longer holds the others back.
        java.util.concurrent.CompletionService<String> done = new java.util.concurrent.ExecutorCompletionService<>(net);
        for (final String u : todo) done.submit(new java.util.concurrent.Callable<String>() { public String call() {
          if (u.equals(CATALOG)) try { Own.refresh(Main.this); } catch (Exception e) { /* the copy we have still works */ }
          for (int attempt = 1; attempt <= 2; attempt++) try { Sources.refresh(u, cacheOf(u), prefs); failed.remove(u); break; }
          catch (Exception e) { failed.put(u, Sources.reason(e)); if (!(e instanceof IOException)) break; }
          return u;
        } });
        List<String> left = new ArrayList<>(todo);
        for (int i = 0; i < todo.size(); i++) {
          try { left.remove(done.take().get()); } catch (Exception e) { }
          if (g != gen) return;
          step = i + 1;
          if (!left.isEmpty()) { status(names(left)); show(cached(urls), false); }
        }
        if (g != gen) return;
        status(null);
        if (urls.isEmpty()) return;
        if (auto) prefs.edit().putLong("last", System.currentTimeMillis()).apply();
        show(cached(urls), manual);
        ui.post(new Runnable() { public void run() { offerRestore(); } });
      }
    });
  }
  static String names(List<String> urls) { StringBuilder b = new StringBuilder(); for (String u : urls) { if (b.length() > 0) b.append(", "); b.append(Sources.name(u)); } return b.toString(); }
  void statusCard() {
    if (statusBox == null) return;
    statusBox.removeAllViews();
    List<String> on = enabled(); String bad = "";
    for (String u : on) if (failed.containsKey(u)) bad += (bad.isEmpty() ? "" : "\n") + Sources.name(u) + ": " + failed.get(u) + (cacheOf(u).exists() || u.equals(CATALOG) ? " (showing saved apps)" : "");
    if (loading == null && bad.isEmpty()) return;
    LinearLayout c = box(1); c.setBackground(rr(sc, 24)); c.setPadding(dp(20), dp(16), dp(20), dp(16));
    c.addView(tx(loading != null ? "Fetching apps" : "Some sources didn’t load", loading != null ? 22 : 15, loading != null ? 3 : 2));
    if (loading != null) {
      final TextView live = dimTx(loading, 14, 1); c.addView(live, lp(-2, -2, 0, 4, 0, 14));
      final String who = loading;
      live.post(new Runnable() { public void run() { if (!live.isAttachedToWindow() || loading == null) return;
        int read = Sources.found.get(); live.setText(who + (read > 0 ? "  ·  " + n(read) + " apps read" : "  ·  connecting")); live.postDelayed(this, 400); } });
      LinearLayout bar = box(0);
      for (int i = 1; i <= steps; i++) {
        View seg = new View(this); seg.setBackground(rr(i <= step + 1 ? fg : outline, 4));
        LinearLayout.LayoutParams q = lp(0, dp(6), i == 1 ? 0 : 6, 0, 0, 0); q.weight = 1; bar.addView(seg, q);
        if (i == step + 1 && anim) { android.animation.ObjectAnimator o = android.animation.ObjectAnimator.ofFloat(seg, "alpha", 1f, .25f); o.setDuration(700); o.setRepeatMode(2); o.setRepeatCount(-1); o.start(); }
      }
      c.addView(bar, lp(-1, -2, 0, 0, 0, 0));
    }
    else {
      c.addView(dimTx(bad, 13, 0), lp(-2, -2, 0, 6, 0, 12));
      c.addView(new Btn(this, "Try again", Btn.FILLED, 0, false, new Runnable() { public void run() { failed.clear(); load(true); } }), lp(-2, -2, 0, 0, 0, 0));
    }
    statusBox.addView(c, lp(-1, -2, 16, 16, 16, 0));
  }

  // ---------- sources screen (onboarding and settings) ----------
  FrameLayout repos; ScrollView reposScroll; Set<String> picked; boolean pickedMods; String typed = "";
  void openRepos() { pickedMods = prefs.getBoolean("mods", false); typed = ""; picked = pref("on"); if (!prefs.getBoolean("onboarded", false)) picked.addAll(pref("repos")); drawRepos(); }
  void drawRepos() {
    final int y = repos != null ? reposScroll.getScrollY() : 0;
    if (repos != null) rootF.removeView(repos);
    boolean first = !prefs.getBoolean("onboarded", false);
    repos = new FrameLayout(this); repos.setBackgroundColor(bg0); repos.setClickable(true);
    repos.setPadding(0, top, 0, 0);
    final ScrollView sv = new ScrollView(this); reposScroll = sv; LinearLayout c = box(1); c.setPadding(dp(20), dp(24), dp(20), bot + dp(24)); sv.addView(c); repos.addView(sv);
    c.addView(tx(first ? "Choose your sources" : "Repositories", 30, 4));
    c.addView(gap(16));
    for (String[] x : Sources.BUILT_IN) sourceRow(c, x[0], x[1], x[2], false);
    for (String u : pref("repos")) sourceRow(c, u, Sources.name(u), u, true);
    c.addView(tx("Add your own", 18, 3), lp(-2, -2, 0, 16, 0, 8));
    final EditText e = new EditText(this); e.setSingleLine(); e.setTextSize(14); e.setTextColor(dim); e.setHintTextColor(outline);
    e.setText(typed); e.addTextChangedListener(new TextWatcher() {
      public void beforeTextChanged(CharSequence a, int b, int d, int f) {}
      public void afterTextChanged(Editable x) { typed = x.toString(); }
      public void onTextChanged(CharSequence a, int b, int d, int f) {}
    });
    e.setHint("https://"); e.setBackground(rr(sc, 20)); e.setPadding(dp(16), dp(14), dp(16), dp(14));
    c.addView(e, lp(-1, -2, 0, 0, 0, 8));
    c.addView(new Btn(this, "Add repository", Btn.TONAL, 0, true, new Runnable() { public void run() {
      String u = e.getText().toString().trim();
      if (!u.startsWith("https://") || u.length() < 12) { toast("The link must start with https://"); return; }
      u = u.replaceAll("/+$", "").replaceAll("\\.git$", "");
      Set<String> r = pref("repos"); if (!Sources.builtIn(u)) r.add(u); prefs.edit().putStringSet("repos", r).apply(); picked.add(u); typed = ""; drawRepos();
    } }), lp(-1, -2, 0, 0, 0, 24));
    modsSection(c);
    c.addView(new Btn(this, first ? "Continue" : "Done", Btn.FILLED, 0, true, new Runnable() { public void run() {
      boolean changed = pickedMods != prefs.getBoolean("mods", false);
      prefs.edit().putStringSet("on", new HashSet<>(picked)).putBoolean("mods", pickedMods).putBoolean("onboarded", true).apply();
      closeRepos(); askNotify(); dataReady = false; dynamic(); load(changed);
    } }), lp(-1, -2, 0, 0, 0, 0));
    rootF.addView(repos, -1, -1);
    if (terms != null) terms.bringToFront();
    sv.post(new Runnable() { public void run() { sv.scrollTo(0, y); } });
  }
  void sourceRow(LinearLayout c, final String u, String name, String about, boolean mine) {
    LinearLayout r = box(0); r.setGravity(Gravity.CENTER_VERTICAL); r.setBackground(rr(sc, 24)); r.setPadding(dp(18), dp(16), dp(14), dp(16));
    LinearLayout t = box(1); t.addView(tx(name, 17, 2)); if (!about.isEmpty()) t.addView(dimTx(about, 13, 0), lp(-2, -2, 0, 4, 0, 0));
    String st = failed.containsKey(u) ? "Couldn’t load: " + failed.get(u) : counts.containsKey(u) && picked.contains(u) ? String.format("%,d apps", counts.get(u)) : "";
    if (!st.isEmpty()) t.addView(tx(st, 13, 2), lp(-2, -2, 0, 4, 0, 0));
    if (mine) { TextView rm = tx("Remove", 13, 2); rm.setPadding(0, dp(8), dp(16), 0); t.addView(rm); tap(rm, new Runnable() { public void run() {
      Set<String> s = pref("repos"); s.remove(u); picked.remove(u); Set<String> on = pref("on"); on.remove(u);
      prefs.edit().putStringSet("repos", s).putStringSet("on", on).remove("etag_" + u).apply(); cacheOf(u).delete(); drawRepos(); load(false);
    } }); }
    r.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
    final boolean on = picked.contains(u);
    r.addView(new Btn(this, on ? "On" : "Off", on ? Btn.FILLED : Btn.OUTLINE, 0, false, new Runnable() { public void run() { if (!picked.remove(u)) picked.add(u); drawRepos(); } }), lp(-2, -2, 12, 0, 0, 0));
    c.addView(r, lp(-1, -2, 0, 0, 0, 8));
  }
  void modsSection(LinearLayout c) {
    View rule = new View(this); rule.setBackgroundColor(line); c.addView(rule, lp(-1, Math.max(1, dp(1)), 4, 0, 4, 20));
    LinearLayout g = grp(c, null); g.setLayoutParams(lp(-1, -2, 0, 0, 0, 24));
    Toggle sw = new Toggle(this, pickedMods, null); sw.setClickable(false); sw.setFocusable(false);
    row(g, R.drawable.ic_flag, "Mods", null, null, sw, new Runnable() { public void run() {
      if (pickedMods) { pickedMods = false; drawRepos(); } else openTerms();
    } });
    g.getChildAt(0).setContentDescription("Mods, " + (pickedMods ? "on" : "off"));
  }

  static final String[][] MOD_TERMS = {
    {"Third-party software", "Mods are modified or alternative versions of apps, built by people who are not the original developers. Yunoball does not create, host or endorse them."},
    {"No review or guarantee", "Yunoball does not inspect these files. They may contain errors or harmful code, stop working, or go without updates."},
    {"Accounts and data", "Using a mod can break the terms of the original service. Your account may be restricted or banned, and your data may be exposed."},
    {"Installation", "A mod cannot install over the official app. You must uninstall the official app first, which can remove data stored on your device."},
    {"What is listed", "Mods come from the Orion Store catalog, which must be switched on. Patches that unlock paid features are not listed."},
    {"Your responsibility", "You choose whether to install a mod, and you accept the risk of using it. Follow the laws and service terms that apply to you."},
  };
  FrameLayout terms;
  /** The switch only turns on after this has been read and agreed to. */
  void openTerms() {
    if (terms != null) return;
    hideKb();
    terms = new FrameLayout(this); terms.setBackgroundColor(bg0); terms.setClickable(true); terms.setPadding(0, top, 0, 0);
    LinearLayout page = box(1); terms.addView(page);
    ScrollView sv = new ScrollView(this); LinearLayout c = box(1); c.setPadding(dp(24), dp(24), dp(24), dp(16)); sv.addView(c);
    page.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1));
    c.addView(tx("Terms for Mods", 26, 3));
    c.addView(dimTx("Please read before turning Mods on.", 14, 1), lp(-2, -2, 0, 8, 0, 8));
    for (int i = 0; i < MOD_TERMS.length; i++) {
      c.addView(tx((i + 1) + ". " + MOD_TERMS[i][0], 15, 2), lp(-1, -2, 0, 18, 0, 0));
      TextView body = dimTx(MOD_TERMS[i][1], 14, 0); body.setLineSpacing(0, 1.25f); c.addView(body, lp(-1, -2, 0, 6, 0, 0));
    }
    View rule = new View(this); rule.setBackgroundColor(line); page.addView(rule, new LinearLayout.LayoutParams(-1, Math.max(1, dp(1))));
    LinearLayout foot = box(1); foot.setPadding(dp(20), dp(8), dp(20), bot + dp(16)); page.addView(foot);
    final CheckBox agree = new CheckBox(this); agree.setText("I agree to these terms"); agree.setTextColor(fg); agree.setTextSize(15); agree.setTypeface(tfM);
    agree.setButtonTintList(ColorStateList.valueOf(pri)); agree.setPadding(dp(8), 0, 0, 0); agree.setMinHeight(dp(48));
    foot.addView(agree, new LinearLayout.LayoutParams(-1, -2));
    final Btn go = new Btn(this, "Continue", Btn.FILLED, 0, true, new Runnable() { public void run() { pickedMods = true; closeTerms(); drawRepos(); } });
    go.setEnabled(false); go.setAlpha(.4f);
    agree.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() { public void onCheckedChanged(CompoundButton b, boolean on) { go.setEnabled(on); go.setAlpha(on ? 1f : .4f); } });
    foot.addView(go, lp(-1, -2, 0, 8, 0, 0));
    foot.addView(new Btn(this, "Cancel", Btn.TEXT, 0, true, new Runnable() { public void run() { closeTerms(); } }), lp(-1, -2, 0, 4, 0, 0));
    rootF.addView(terms, -1, -1);
  }
  void closeTerms() { final View v = terms; if (v == null) return; terms = null; rootF.post(new Runnable() { public void run() { rootF.removeView(v); } }); }
  void closeRepos() { final View v = repos; if (v == null) return; repos = null; hideKb(); rootF.post(new Runnable() { public void run() { rootF.removeView(v); } }); }

  String fetch(String u) throws IOException { ByteArrayOutputStream o = new ByteArrayOutputStream(); copy(open(u), o); return o.toString("UTF-8"); }
  String read(File f) throws IOException { ByteArrayOutputStream o = new ByteArrayOutputStream(); copy(new FileInputStream(f), o); return o.toString("UTF-8"); }
  /** Right after a successful install: show Open straight away, and let the full scan confirm it in a moment. */
  void markInstalled(String id) {
    libIds.add(id); upIds.remove(id);
    for (java.util.Iterator<JSONObject> it = upList.iterator(); it.hasNext(); ) if (it.next().optString("id").equals(id)) it.remove();
    if (nav != null) nav.setBadge(1, upList.size());
    for (Action b : new ArrayList<>(actions)) b.refresh();
    refreshDetail(); refreshInstalled();
  }
  void refreshInstalled() {
    final List<JSONObject> snap = new ArrayList<>(all);
    bg.execute(new Runnable() {
      public void run() {
        final Map<String, PackageInfo> m = new HashMap<>();
        try { for (PackageInfo p : getPackageManager().getInstalledPackages(0)) m.put(p.packageName, p); } catch (Exception e) { }
        final List<JSONObject> lib = new ArrayList<>(), up = new ArrayList<>();
        final Map<String, String> found = Match.find(Main.this, prefs, snap, m);
        for (JSONObject a : snap) {
          String k = found.get(a.optString("id")); if (k == null) continue;
          lib.add(a); if (outdated(a, m.get(k))) up.add(a);
        }
        final List<JSONObject> mine = new ArrayList<>(lib);
        Live.later(Main.this, mine, Live.FRESH, new Runnable() { public void run() { ui.post(new Runnable() { public void run() { refreshInstalled(); } }); } }); // ask the projects themselves, then recount
        ui.post(new Runnable() {
          public void run() {
            inst = m; have = found; Installer.have = found; libList.clear(); libList.addAll(lib); upList.clear(); upList.addAll(up); libIds.clear(); upIds.clear();
            for (JSONObject a : lib) libIds.add(a.optString("id")); for (JSONObject a : up) upIds.add(a.optString("id"));
            if (nav != null) nav.setBadge(1, upList.size());
            String sig = libIds.toString() + upIds + dataVersion;
            if (!sig.equals(libSig)) { libSig = sig; filter(); dynamic(); upHeader(); libHeader(); }
            refreshDetail(); openPending();
            final List<JSONObject> ups = new ArrayList<>(up);
            bg.execute(new Runnable() { public void run() { Widgets.save(Main.this, ups, found); } }); // the widget learns what the app just learned
            if (updateAllWanted) { updateAllWanted = false; updateAll(true); }
          }
        });
      }
    });
  }

  // ---------- installing (the work itself is in Installer) ----------
  void updateAll() { updateAll(false); }
  void updateAll(boolean alwaysAsk) {
    if (upList.isEmpty()) { toast("Nothing to update."); return; }
    if (!canInstall()) { permissionDialog("*", "your updates"); return; }
    if (!alwaysAsk && !prefs.getBoolean("askinstall", true)) { updateAllNow(); return; }
    Pop ask = new Pop(this, R.drawable.ic_updates, "Update " + upList.size() + (upList.size() == 1 ? " app?" : " apps?"), "One at a time. You can cancel any of them.");
    for (JSONObject a : upList) ask.body.addView(dimTx("•  " + a.optString("name") + (a.optString("ver").isEmpty() ? "" : "  →  " + a.optString("ver")), 14, 1), lp(-1, -2, 0, 10, 0, 0));
    ask.button("Update all", new Runnable() { public void run() { updateAllNow(); } }).button("Cancel", null).open();
  }
  void updateAllNow() {
    if (prefs.getBoolean("wifi", false) && Installer.metered()) { toast("Wi-Fi only is on."); return; }
    toast("Updating " + upList.size() + " apps, one at a time.");
    for (JSONObject a : new ArrayList<>(upList)) enqueue(a);
  }
  void enqueue(final JSONObject a) {
    final String id = a.optString("id"); if (Installer.prog.containsKey(id)) return;
    if (!canInstall()) { permissionDialog(id, a.optString("name")); return; }
    if (prefs.getBoolean("wifi", false) && Installer.metered()) { toast("Wi-Fi only is on."); return; }
    if (build(a) == null && id.startsWith("http") && !Sources.isLink(id)) { web(id); return; }
    Installer.install(a);
  }
  /** Android's install window, once Yunoball is in front to open it. */
  void showConfirm() {
    Intent c = Installer.confirm; if (c == null) return;
    Installer.confirm = null; Installer.lastActive = System.currentTimeMillis();
    try { startActivity(c); } catch (Exception e) { toast("Could not open the installer."); }
  }
  void showConflict() {
    final String pkg = Installer.conflict; if (pkg == null || conflictPop != null && conflictPop.isShowing()) return;
    Installer.conflict = null;
    conflictPop = new Pop(this, R.drawable.ic_info, "Can't replace the installed copy", "Android says the installed app was signed by someone else, or is newer than this download. To switch to this one, uninstall the current copy first. Its data will be removed.");
    if (!pkg.isEmpty()) conflictPop.button("Uninstall it", new Runnable() { public void run() { uninstallPage(pkg); } });
    conflictPop.button("Keep it", null).open();
  }
  Pop signerPop;
  /** A download turned out to be signed with a different key. One card at a time; Cancel is the main button. */
  void showSigner() {
    if (!resumed || isFinishing() || signerPop != null && signerPop.isShowing()) return;
    String[] w = Signer.waiting.poll(); if (w == null) return;
    final String name = w[0], pkg = w[1];
    signerPop = new Pop(this, R.drawable.ic_shield, getString(R.string.signer_title, name),
        getString(R.string.signer_body, name) + (w[2].equals("skipped") ? "\n\n" + getString(R.string.signer_skipped) : ""));
    signerPop.button(getString(R.string.cancel), null);
    if (!w[2].equals("self")) signerPop.button(getString(R.string.signer_uninstall), new Runnable() { public void run() {
      uninstallPage(pkg); } });
    signerPop.setOnDismissListener(new android.content.DialogInterface.OnDismissListener() { public void onDismiss(android.content.DialogInterface d) {
      ui.post(new Runnable() { public void run() { showSigner(); } }); } });
    signerPop.open();
  }
  File apk(String id) { String p = prefs.getString("dl_" + id, ""); File f = new File(p); return p.isEmpty() || !f.exists() ? null : f; }
  @Override protected void onNewIntent(Intent i) {
    int want = i.getIntExtra("tab", -1);
    if (want >= 0 && want < 4) { if (sel != null) closeDetail(); showTab(want, true); i.removeExtra("tab"); }
    wantUpdateAll(i); wantOpen(i); sharedLink(i); wantSearch(i);
  }
  /** The Search launcher shortcut: the Store tab with the keyboard up. */
  void wantSearch(Intent i) {
    if (i.getIntExtra("search", 0) != 1) return;
    i.removeExtra("search");
    if (repos != null || !prefs.getBoolean("onboarded", false)) return; // first run: sources come first
    if (viewer != null) closeViewer();
    if (sheet != null) closeSheet();
    if (sel != null) closeDetail();
    showTab(0, false);
    ui.postDelayed(new Runnable() { public void run() {
      if (search == null || isFinishing() || overlayOpen()) return;
      search.requestFocus();
      ((InputMethodManager) getSystemService(INPUT_METHOD_SERVICE)).showSoftInput(search, 0);
    } }, 450);
  }
  /** A link shared to Yunoball from a browser or GitHub opens "Add an app" with the link already in. */
  void sharedLink(final Intent i) {
    if (!Intent.ACTION_SEND.equals(i.getAction())) return;
    final String link = AddApp.parseLink(i.getStringExtra(Intent.EXTRA_TEXT));
    i.setAction(Intent.ACTION_MAIN); i.removeExtra(Intent.EXTRA_TEXT); // a recreated screen must not open it again
    if (link == null) { toast("That isn\u2019t a GitHub, GitLab or Codeberg project link."); return; }
    rootF.post(new Runnable() { public void run() { if (sel != null) closeDetail(); Adder.open(Main.this, link); } });
  }
  /** The "Update all" button on the updates notification. It asks first, as everywhere. */
  boolean updateAllWanted;
  /** A widget asked for one app's page. Waits for the catalog if it is still loading. */
  String pendingOpen;
  void wantOpen(Intent i) { String id = i.getStringExtra("open"); if (id == null) return; i.removeExtra("open"); pendingOpen = id; openPending(); }
  void openPending() {
    if (pendingOpen == null || !dataReady) return;
    String id = pendingOpen; pendingOpen = null;
    for (JSONObject a : all) if (a.optString("id").equals(id)) { openDetail(a); return; }
  }
  void wantUpdateAll(Intent i) {
    if (i.getIntExtra("updateAll", 0) != 1) return;
    i.removeExtra("updateAll"); showTab(1, false); updateAllWanted = true;
    if (dataReady) refreshInstalled();
  }
  void tick(boolean force) {
    long t = System.currentTimeMillis(); if (!force && t - lastTick < 200) return; lastTick = t;
    ui.post(new Runnable() { public void run() { Main m = current; if (m == null) return; for (Action b : new ArrayList<>(m.actions)) b.refresh(); for (Wave w : new ArrayList<>(m.waves)) w.invalidate(); m.refreshDetail(); } });
  }
  /** Installers kept after a cancelled or failed install, and half-finished downloads. */
  long downloadsSize() { long n = 0; File[] g = getCacheDir().listFiles(); if (g != null) for (File x : g) if (leftover(x.getName())) n += x.length(); return n; }
  static boolean leftover(String n) { return n.endsWith(".apk") || n.endsWith(".part") || n.endsWith(".tag"); }
  long deleteDownloads() {
    long n = 0; File[] g = getCacheDir().listFiles();
    if (g != null) for (File x : g) if (leftover(x.getName())) { n += x.length(); x.delete(); }
    SharedPreferences.Editor ed = prefs.edit(); for (String k : new ArrayList<>(prefs.getAll().keySet())) if (k.startsWith("dl_")) ed.remove(k); ed.apply();
    return n;
  }
  /** Leftovers don't pile up: kept installers go after three days, half downloads after one. */
  void purgeOld() {
    long now = System.currentTimeMillis(); File[] g = getCacheDir().listFiles(); if (g == null) return;
    for (File x : g) { String n = x.getName(); if (n.endsWith(".apk") && now - x.lastModified() > 3 * 86400000L || (n.endsWith(".part") || n.endsWith(".tag")) && now - x.lastModified() > 86400000L) x.delete(); }
  }
  // ---------- Yunoball's own updates ----------
  void selfUpdate(final boolean manual) {
    if (testBuild(this)) { if (manual) toast("Test builds don't update themselves."); return; }
    if (!manual && (!prefs.getBoolean("autocheck", true) || Installer.busy() || System.currentTimeMillis() - prefs.getLong("selfchk", 0) < 60000L)) return; // every time the app comes to the front, at most once a minute
    if (Installer.prog.containsKey("self")) return;
    prefs.edit().putLong("selfchk", System.currentTimeMillis()).apply();
    bg.execute(new Runnable() {
      public void run() {
        try {
          String tag, body = ""; JSONArray as;
          try { String raw = Sources.webTag(REPO); tag = Uri.decode(raw); as = Sources.webAssets(REPO, raw); } // no rate limit
          catch (Exception e) { JSONObject r = new JSONObject(fetch("https://api.github.com/repos/" + REPO + "/releases/latest")); tag = r.getString("tag_name"); as = r.getJSONArray("assets"); body = r.optString("body"); }
          if (!newer(tag, buildInfo())) { if (manual) toast("Yunoball is up to date."); return; }
          JSONObject apk = null;
          for (int i = 0; as != null && i < as.length(); i++) if (as.getJSONObject(i).getString("name").endsWith(".apk")) { apk = as.getJSONObject(i); break; }
          if (apk == null) return;
          if (!manual && tag.equals(prefs.getString("self_no", "")) && System.currentTimeMillis() - prefs.getLong("self_no_t", 0) < 86400000L) return; // "Not now" lasts a day
          if (body.isEmpty()) try { body = Sources.entry(fetch("https://github.com/" + REPO + "/releases.atom"), tag)[1]; } catch (Exception e) { /* notes are a bonus */ }
          final String t = tag, notes = body.replaceAll("(?im)^.*Full Changelog.*$", "").trim(), url = apk.optString("browser_download_url"), sha = apk.optString("digest").replace("sha256:", "");
          ui.post(new Runnable() { public void run() { askSelfUpdate(t, url, sha, notes); } });
        } catch (Exception e) { if (manual) toast("Could not check."); }
      }
    });
  }

  Pop selfAsk;
  /** Yunoball never updates itself without a yes. The card shows what the new version brings. */
  void askSelfUpdate(final String tag, final String url, final String sha, String notes) {
    if (!resumed || isFinishing() || Installer.prog.containsKey("self") || selfAsk != null && selfAsk.isShowing()) return;
    final String ver = tag.replaceFirst("^[vV]", "");
    selfAsk = new Pop(this, 0, "Yunoball " + ver + " is ready", "You have " + buildInfo() + ". Nothing downloads unless you choose Update.");
    selfAsk.body.addView(tx("What’s new", 15, 3), lp(-1, -2, 0, 18, 0, 8));
    selfAsk.body.addView(Md.view(this, notes.isEmpty() ? "This release has no written notes." : notes, 14), lp(-1, -2, 0, 0, 0, 0));
    selfAsk.button("Update", new Runnable() { public void run() {
      if (!canInstall()) { permissionDialog("self", "updates to Yunoball itself"); return; }
      startSelfUpdate(url, sha, ver); } })
        .button("Not now", new Runnable() { public void run() { prefs.edit().putString("self_no", tag).putLong("self_no_t", System.currentTimeMillis()).apply(); } })
        .open();
  }
  /** Downloads and installs the update, with a progress card. It can be hidden; the download carries on. */
  void startSelfUpdate(String url, String sha, String ver) {
    if (Installer.prog.containsKey("self")) return;
    Installer.self(url, sha, ver);
    final Pop box = new Pop(this, R.drawable.ic_download, "Updating Yunoball", "Waiting to download…");
    box.body.addView(new Wave(this, pri, new Wave.Source() { public float fraction() {
      Integer p = Installer.prog.get("self");
      return p == null ? Wave.REST : p < 0 || p > 100 ? Wave.BUSY : p / 100f;
    } }), lp(-1, dp(20), 0, 18, 0, 0));
    box.button("Hide", null).button("Cancel", new Runnable() { public void run() { Installer.cancel("self"); } }).open();
    ui.post(new Runnable() { public void run() {
      if (!box.isShowing()) return;
      Integer p = Installer.prog.get("self"); long[] sz = Installer.size.get("self");
      if (p == null || isFinishing()) { box.dismiss(); return; }
      box.text("Updating Yunoball", p < 0 ? "Waiting to download…" : p > 100 ? "Installing…" : p + "%" + (sz == null ? "" : "  ·  " + Notes.mb(sz[0]) + " of " + Notes.mb(sz[1])));
      ui.postDelayed(this, 300);
    } });
  }
  /** The first start after an update: say what changed, from the notes that ship inside the app. */
  void justUpdated() {
    String now = buildInfo(), seen = prefs.getString("seen_ver", "");
    if (now.equals(seen)) return;
    prefs.edit().putString("seen_ver", now).apply();
    if (seen.isEmpty() && !prefs.getBoolean("onboarded", false)) return; // a new install, not an update
    try {
      String notes = Markdown.section(Own.text(getAssets().open("CHANGELOG.md")), now);
      if (notes.isEmpty() || notes.hashCode() == prefs.getInt("seen_notes", 0)) return; // the same notes are shown once
      prefs.edit().putInt("seen_notes", notes.hashCode()).apply();
      Pop p = new Pop(this, 0, "Yunoball is updated", "What’s new in version " + now);
      p.body.addView(Md.view(this, notes, 14), lp(-1, -2, 0, 16, 0, 0));
      p.button("Got it", null).open();
    } catch (IOException e) { /* a build without the notes */ }
  }

  // ---------- helpers ----------
  void openApp(JSONObject a) {
    Intent i = getPackageManager().getLaunchIntentForPackage(pkg(a)); if (i == null) i = getPackageManager().getLeanbackLaunchIntentForPackage(pkg(a));
    try { if (i != null) startActivity(i); else toast("Can't open that one."); } catch (Exception e) { toast("Can't open that one."); }
  }
  void uninstall(JSONObject a) { uninstallPage(pkg(a)); }
  /** Opens Android's own page for the app, where the person taps Uninstall. */
  void uninstallPage(String pkg) {
    try {
      startActivity(new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + pkg)));
      android.widget.Toast.makeText(this, "Tap Uninstall on this screen.", android.widget.Toast.LENGTH_LONG).show();
    } catch (Exception e) { toast("Can't uninstall from here."); }
  }
  void hideKb() { try { ((InputMethodManager) getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(rootF.getWindowToken(), 0); } catch (Exception e) { } }
  static InputStream open(String u) throws IOException {
    for (int hop = 0; hop < 6; hop++) {
      HttpURLConnection c = (HttpURLConnection) new URL(u).openConnection();
      c.setInstanceFollowRedirects(false); c.setConnectTimeout(15000); c.setReadTimeout(30000);
      c.setRequestProperty("User-Agent", "Yunoball (Android)");
      String tk = token; if (!tk.isEmpty() && "api.github.com".equals(c.getURL().getHost())) c.setRequestProperty("Authorization", "Bearer " + tk);
      int code = c.getResponseCode(), loc = code >= 300 && code < 400 && c.getHeaderField("Location") != null ? 1 : 0;
      if (loc == 1) { u = new URL(new URL(u), c.getHeaderField("Location")).toString(); if (u.startsWith("http://")) u = "https://" + u.substring(7); c.disconnect(); continue; }
      if (code >= 400) throw new IOException("server said " + code);
      return c.getInputStream();
    }
    throw new IOException("too many redirects");
  }
  static void copy(InputStream in, OutputStream out) throws IOException { byte[] b = new byte[65536]; for (int n; (n = in.read(b)) > 0; ) out.write(b, 0, n); in.close(); out.close(); }
  /** The installed app matched to this entry, else what we installed for it, else the one the listing names. */
  String pkg(JSONObject a) {
    String p = have.get(a.optString("id")); if (p != null) return p;
    p = prefs.getString(a.optString("id"), ""); return p.isEmpty() ? Match.clean(a.optString("pkg")) : p;
  }
  /** Compares version numbers first; labels such as -beta2 or -r2 only matter when the numbers are equal. */
  static boolean newer(String a, String b) {
    String cut = "[-+ _](?=[A-Za-z]).*", u = a.replaceAll("^\\D+", ""), v = b.replaceAll("^\\D+", "");
    String cu = u.replaceAll(cut, ""), cv = v.replaceAll(cut, "");
    int d = cmp(cu, cv); if (d != 0) return d > 0;
    String su = u.substring(cu.length()), sv = v.substring(cv.length());
    if (su.isEmpty()) return sv.matches("(?i).*(alpha|beta|rc|pre).*");
    return !sv.isEmpty() && cmp(su.replaceAll("^\\D+", ""), sv.replaceAll("^\\D+", "")) > 0;
  }
  static int cmp(String a, String b) {
    String[] x = a.split("\\D+"), y = b.split("\\D+");
    for (int i = 0; i < Math.max(x.length, y.length); i++) { long p = num(x, i), q = num(y, i); if (p != q) return p > q ? 1 : -1; }
    return 0;
  }
  static long num(String[] v, int i) { try { return Long.parseLong(v[i]); } catch (Exception e) { return 0; } }
  static JSONObject build(JSONObject a) {
    JSONArray b = a.optJSONArray("builds"); if (b == null) return null;
    for (String abi : Build.SUPPORTED_ABIS) for (int i = 0; i < b.length(); i++) if (b.optJSONObject(i).optJSONArray("abi").toString().contains("\"" + abi + "\"")) return b.optJSONObject(i);
    for (int i = 0; i < b.length(); i++) if (b.optJSONObject(i).optJSONArray("abi").length() == 0) return b.optJSONObject(i);
    return null;
  }
  boolean outdated(JSONObject a, PackageInfo p) { return Updates.outdated(prefs, a, p); }
}
