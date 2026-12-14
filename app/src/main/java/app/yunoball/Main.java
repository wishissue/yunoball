package app.yunoball;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.PendingIntent;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageInstaller;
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
import android.net.ConnectivityManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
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
import android.widget.Toast;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;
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
  final ExecutorService bg = Executors.newFixedThreadPool(3);
  // Downloads outlive the screen (changing theme or light/dark recreates it), so their state is shared.
  static final ExecutorService dlx = Executors.newSingleThreadExecutor();
  static volatile Main current; static volatile CountDownLatch latch; static volatile String[] installing;
  /** The install Android is working on now: its session, whether it has finished, the file, and a confirm window waiting to be shown. */
  static volatile int session = -1; static volatile boolean installDone; static volatile File installFile; static volatile long lastActive; static volatile Intent confirm;
  static final Map<String, Integer> prog = new ConcurrentHashMap<>();
  static final Set<String> cancelled = Collections.newSetFromMap(new ConcurrentHashMap<String, Boolean>());
  boolean resumed; Snack snack;
  static final AtomicLong SEQ = new AtomicLong();
  /** Image jobs: visible things first (priority), newest request first within a priority. */
  static abstract class Job implements Runnable, Comparable<Job> {
    final int pri; final long seq = SEQ.incrementAndGet();
    Job(int p) { pri = p; }
    public int compareTo(Job o) { return pri != o.pri ? pri - o.pri : (seq < o.seq ? 1 : -1); }
  }
  final ThreadPoolExecutor img = new ThreadPoolExecutor(6, 6, 0, TimeUnit.MILLISECONDS, new PriorityBlockingQueue<Runnable>());
  final ThreadPoolExecutor shotPool = new ThreadPoolExecutor(3, 3, 0, TimeUnit.MILLISECONDS, new PriorityBlockingQueue<Runnable>());
  String libSig = "";
  final Handler ui = new Handler(Looper.getMainLooper());
  final List<JSONObject> all = new ArrayList<>(), shown = new ArrayList<>(), upList = new ArrayList<>(), libList = new ArrayList<>();
  final Set<String> upIds = new HashSet<>(), libIds = new HashSet<>(), ready = Collections.newSetFromMap(new ConcurrentHashMap<String, Boolean>());
  final Map<String, Integer> plates = new ConcurrentHashMap<>(), catCount = new HashMap<>();
  final List<String> cats = new ArrayList<>();
  final List<BaseAdapter> adapters = new ArrayList<>();
  final List<ListView> lists = new ArrayList<>();
  final Set<Action> actions = Collections.newSetFromMap(new WeakHashMap<Action, Boolean>());
  Map<String, PackageInfo> inst = new HashMap<>();
  volatile Map<String, String> have = new HashMap<>(); // listing id -> installed package
  final android.util.LruCache<String, Bitmap> bmps = new android.util.LruCache<String, Bitmap>((int) Math.min(48 << 20, Runtime.getRuntime().maxMemory() / 6)) {
    @Override protected int sizeOf(String k, Bitmap b) { return b.getByteCount(); }
  };

  SharedPreferences prefs;
  FrameLayout rootF, content, detailLayer, secret; NavBar nav;
  final View[] pages = new View[4];
  int tab, top, bot;
  // theme tokens (Dinoy: neutral black and white, tonal surfaces)
  boolean dark, anim, tv, dataReady;
  int bg0, sc, sch, schh, fg, dim, line, outline, pri, onPri, secC;
  Typeface tfR, tfM, tfB, tfX, tfD;
  String cat = "All", query = ""; JSONObject sel;
  LinearLayout dyn, upHead, libHead, chipRow; HorizontalScrollView chipScroll;
  Btn detailBtn; TextView stateLine; View detailTrash; EditText search; ImageView clearBtn;
  int taps; long lastTap, lastTick;
  ListView storeList;

  // ---------- tiny UI toolkit ----------
  int dp(float v) { return (int) (v * getResources().getDisplayMetrics().density + .5f); }
  int dur(int ms) { return anim ? ms : 0; }

  static final String[] TN = {"Mono", "Brown", "Cream", "Green", "Blue"};
  /** light background, light primary, dark background, dark primary */
  static final int[][] TC = {{0xFFFFFFFF, 0xFF0D0D0D, 0xFF000000, 0xFFF2F2F2}, {0xFFF4ECE4, 0xFF6B4430, 0xFF17110D, 0xFFD9A67E},
      {0xFFFAF9F5, 0xFFC15F3C, 0xFF1F1E1D, 0xFFD97757}, {0xFFF1F6F0, 0xFF2F6B45, 0xFF0C130E, 0xFF8FD0A3}, {0xFFF0F4FA, 0xFF2456A6, 0xFF0B1019, 0xFF9BC0F5}};
  static int mix(int a, int b, float k) { return Color.rgb((int) (Color.red(a) + (Color.red(b) - Color.red(a)) * k), (int) (Color.green(a) + (Color.green(b) - Color.green(a)) * k), (int) (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * k)); }
  /** The smiling ball, in the theme's colours. */
  android.graphics.drawable.Drawable smile(int ball, int face) {
    android.graphics.drawable.Drawable b = getDrawable(R.drawable.logo).mutate(), f = getDrawable(R.drawable.face).mutate();
    b.setTint(ball); f.setTint(face);
    return new android.graphics.drawable.LayerDrawable(new android.graphics.drawable.Drawable[]{b, f});
  }
  int theme() { return Math.max(0, Math.min(TC.length - 1, prefs.getInt("theme", 0))); }
  /** How round each theme likes its corners: paper is crisp, the ocean is soft. */
  static final float[] ROUND = {1f, .8f, .5f, 1f, 1.2f};
  void corners(GradientDrawable g, float r) {
    if (r >= 100) { g.setCornerRadius(dp(r)); return; } // pills stay pills
    int t = theme();
    if (t == 3 && r >= 16) { float a = dp(r * 1.3f), b = dp(r * .4f); g.setCornerRadii(new float[]{a, a, b, b, a, a, b, b}); } // leaf shaped
    else g.setCornerRadius(dp(r * ROUND[t]));
  }
  void tokens(boolean d) {
    mono(d); int t = theme(); if (t == 0) return;
    bg0 = TC[t][d ? 2 : 0]; pri = TC[t][d ? 3 : 1]; onPri = d ? bg0 : 0xFFFFFFFF;
    int ink = mix(pri, d ? 0xFFFFFFFF : 0xFF000000, .82f);
    fg = ink; dim = mix(bg0, ink, .65f); sc = mix(bg0, pri, .07f); sch = mix(bg0, pri, .11f); schh = mix(bg0, pri, .16f);
    line = mix(bg0, pri, .16f); outline = mix(bg0, pri, .34f); secC = mix(bg0, pri, .22f);
    if (t == 2) { // paper: warm neutral sheets and near-black ink, with terracotta only as the accent
      fg = d ? 0xFFF0EEE6 : 0xFF1F1E1D; dim = d ? 0xFFB0ADA3 : 0xFF66635C;
      sc = d ? 0xFF2A2927 : 0xFFF0EEE6; sch = d ? 0xFF32312E : 0xFFE9E6DB; schh = d ? 0xFF3D3B37 : 0xFFE0DCCF;
      line = d ? 0xFF3A3834 : 0xFFE5E1D5; outline = d ? 0xFF55524B : 0xFFCBC6B8;
    }
  }
  void mono(boolean d) {
    dark = d;
    if (d) {
      bg0 = 0xFF000000; sc = 0xFF141414; sch = 0xFF1C1C1C; schh = 0xFF262626;
      fg = 0xFFF2F2F2; dim = 0xFFA0A0A0; line = 0xFF262626; outline = 0xFF4A4A4A;
      pri = 0xFFF2F2F2; onPri = 0xFF0A0A0A; secC = 0xFF333333;
    } else {
      bg0 = 0xFFFFFFFF; sc = 0xFFF4F4F4; sch = 0xFFEDEDED; schh = 0xFFE5E5E5;
      fg = 0xFF0D0D0D; dim = 0xFF5F5F5F; line = 0xFFE6E6E6; outline = 0xFFC4C4C4;
      pri = 0xFF0D0D0D; onPri = 0xFFFFFFFF; secC = 0xFFE3E3E3;
    }
  }
  Typeface font(String f, Typeface fallback) { try { return Typeface.createFromAsset(getAssets(), "fonts/" + f); } catch (Exception e) { return fallback; } }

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
      if (m != null && m.resumed) Snack.show(m, s); else Toast.makeText(getApplicationContext(), s, Toast.LENGTH_LONG).show();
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
    if (prog.containsKey(id)) { cancelled.add(id); toast(prog.get(id) > 100 ? "Cancelling the install…" : "Cancelling…"); return; }
    if (libIds.contains(id) && !upIds.contains(id)) { openApp(a); return; }
    askThenInstall(a);
  }
  boolean canInstall() { return Build.VERSION.SDK_INT < 26 || getPackageManager().canRequestPackageInstalls(); }
  /** One clear "install this?" question before anything downloads (can be switched off in Settings). */
  void askThenInstall(final JSONObject a) {
    if (!canInstall() || !prefs.getBoolean("askinstall", true)) { enqueue(a); return; } // without the permission, enqueue asks for it first
    boolean up = upIds.contains(a.optString("id")); String v = a.optString("ver");
    new AlertDialog.Builder(this).setTitle((up ? "Update " : "Install ") + a.optString("name") + "?")
        .setMessage("Yunoball will download " + (v.isEmpty() ? "the latest version" : "version " + v) + ", then Android asks you to confirm. You can cancel at any point.")
        .setPositiveButton(up ? "Update" : "Install", new DialogInterface.OnClickListener() { public void onClick(DialogInterface d, int w) { enqueue(a); } })
        .setNegativeButton("Cancel", null).show();
  }
  /** Before anything downloads: explain the one switch Android needs, send the person there, and carry on when they come back. */
  void permissionDialog(final String pend, String what) {
    new AlertDialog.Builder(this).setTitle("Allow installing apps")
        .setMessage("Android needs your OK before Yunoball can install " + what + ".\n\nTap Continue, switch on \u201cAllow from this source\u201d, then press Back. Yunoball carries on by itself.")
        .setPositiveButton("Continue", new DialogInterface.OnClickListener() { public void onClick(DialogInterface d, int w) {
          prefs.edit().putString("pend", pend).apply();
          try { startActivity(new Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + getPackageName()))); }
          catch (Exception e) { try { startActivity(new Intent(android.provider.Settings.ACTION_SECURITY_SETTINGS)); } catch (Exception x) { prefs.edit().remove("pend").apply(); toast("Open Settings > Apps > Special access > Install unknown apps."); } } } })
        .setNegativeButton("Not now", null).show();
  }
  /** Back from the settings page: if the switch is on, reopen the app and start where the person left off. */
  void resumePending() {
    final String p = prefs.getString("pend", ""); if (p.isEmpty() || !dataReady) return;
    prefs.edit().remove("pend").apply();
    if (!canInstall()) { toast("Installing is still switched off, so nothing was downloaded."); return; }
    if (p.equals("*")) { updateAllNow(); return; }
    if (p.equals("self")) { selfUpdate(true); return; }
    for (JSONObject a : all) if (a.optString("id").equals(p)) { if (sel == null || !p.equals(sel.optString("id"))) openDetail(a); enqueue(a); return; }
  }

  // ---------- image loading ----------
  void loadPic(final Pic v, String raw, final int px, String name, final int pri) {
    final String u = raw == null ? "" : raw.trim().replaceFirst("^http://", "https://");
    v.bind(u, name);
    if (u.isEmpty()) return;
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
            if (dead.exists() && System.currentTimeMillis() - dead.lastModified() < 3600000L) return; // the server said no a moment ago
            File t = File.createTempFile("img", ".t", f.getParentFile());
            try {
              InputStream in = null;
              try { in = getAssets().open("icons/" + key(u) + ".png"); } catch (IOException none) { }
              if (in == null) in = fetchImage(u, shot, dead);
              if (in == null) return;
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
        catch (Exception e) { /* keeps the placeholder */ }
      }
    });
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
    prefs = getSharedPreferences("y", 0);
    token = prefs.getString("ghtoken", "");
    bg.execute(new Runnable() { public void run() { purgeOld(); } });
    final File crash = new File(getFilesDir(), "crash.txt");
    final Thread.UncaughtExceptionHandler old = Thread.getDefaultUncaughtExceptionHandler();
    CrashLog.ver = buildInfo();
    if (!(old instanceof CrashLog)) Thread.setDefaultUncaughtExceptionHandler(new CrashLog(crash, old));
    img.setRejectedExecutionHandler(new ThreadPoolExecutor.DiscardPolicy()); shotPool.setRejectedExecutionHandler(new ThreadPoolExecutor.DiscardPolicy());
    int mode = prefs.getInt("mode", 0); // 0 system, 1 light, 2 dark
    boolean night = (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
    tokens(mode == 2 || (mode == 0 && night));
    anim = prefs.getBoolean("anim", true);
    tfR = font("jakarta-regular.ttf", Typeface.create("sans-serif", Typeface.NORMAL));
    tfM = font("jakarta-medium.ttf", Typeface.create("sans-serif-medium", Typeface.NORMAL));
    tfB = font("jakarta-bold.ttf", Typeface.create("sans-serif", Typeface.BOLD));
    tfX = font("jakarta-extrabold.ttf", tfB);
    tfD = font("bagel.ttf", tfX);
    tv = getPackageManager().hasSystemFeature("android.software.leanback"); if (tv) cat = "TV";
    getWindow().setBackgroundDrawable(new ColorDrawable(bg0)); getWindow().setStatusBarColor(0); getWindow().setNavigationBarColor(0);
    getWindow().getDecorView().setSystemUiVisibility(1792 | (dark ? 0 : (8192 | 16)));

    rootF = new FrameLayout(this); rootF.setBackgroundColor(bg0);
    rootF.setOnHierarchyChangeListener(new ViewGroup.OnHierarchyChangeListener() { // keep D-pad focus inside the top-most screen
      public void onChildViewAdded(View p, View c) { rootF.post(trap); }
      public void onChildViewRemoved(View p, View c) { rootF.post(trap); }
    });
    content = new FrameLayout(this); rootF.addView(content, -1, -1);
    setContentView(rootF);
    rootF.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
      public WindowInsets onApplyWindowInsets(View v, WindowInsets i) { top = i.getSystemWindowInsetTop(); bot = i.getSystemWindowInsetBottom(); insets(); if (repos != null) repos.setPadding(0, top, 0, 0); if (terms != null) terms.setPadding(0, top, 0, 0); return i; }
    });
    buildNav();
    tab = resumeTab;
    int want = getIntent().getIntExtra("tab", -1); // the "updates ready" notification opens the Updates tab
    if (want >= 0 && want < 4) { tab = want; getIntent().removeExtra("tab"); }
    for (int i = 0; i < 4; i++) page(i);
    showTab(tab, false);
    new File(getCacheDir(), "ic").mkdirs();
    bg.execute(new Runnable() { public void run() { String[] l = new File(getCacheDir(), "ic").list(); if (l != null) for (String x : l) if (!x.endsWith(".t")) ready.add(x); } });
    load(false); selfUpdate(false);
    if (!prefs.getBoolean("onboarded", false)) openRepos(); else askNotify();
    Updates.schedule(this);
    bg.execute(new Runnable() { public void run() { trimIcons(); } });
    if (crash.exists()) try {
      final String log = read(crash); crash.delete();
      new AlertDialog.Builder(this, dark ? R.style.DlgDark : R.style.DlgLight).setTitle("Yunoball closed unexpectedly").setMessage("Share the error report so it can be fixed?")
        .setPositiveButton("Share", new DialogInterface.OnClickListener() { public void onClick(DialogInterface d, int w) { startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, log), "Share report")); } })
        .setNegativeButton("No", null).show();
    } catch (Exception e) { }
    rootF.requestApplyInsets();
    if (tv) rootF.post(new Runnable() { public void run() { if (rootF.findFocus() == null && nav != null) nav.getChildAt(tab).requestFocus(); } }); // a remote has nothing to tap: start on the tab bar
  }
  @Override protected void onResume() {
    super.onResume(); resumed = true; current = this; lastActive = System.currentTimeMillis();
    ((android.app.NotificationManager) getSystemService(NOTIFICATION_SERVICE)).cancel(3);
    Intent c = confirm; if (c != null) { confirm = null; try { startActivity(c); } catch (Exception e) { toast("Could not open the installer."); } }
    if (dataReady) { refreshInstalled(); resumePending(); selfUpdate(false); }
  }
  @Override protected void onPause() { super.onPause(); resumed = false; }
  @Override protected void onDestroy() { super.onDestroy(); if (current == this) current = null; img.shutdownNow(); shotPool.shutdownNow(); }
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
    nav.select(k, animate);
    for (int i = 0; i < 4; i++) {
      final View v = pages[i];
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
    final FrameLayout v; final Pic pic; final TextView name, sub; final Action action; JSONObject a;
    Row() {
      v = new FrameLayout(Main.this); v.setPadding(dp(10), dp(1), dp(10), dp(1)); v.setTag(this);
      LinearLayout in = box(0); in.setGravity(Gravity.CENTER_VERTICAL); in.setPadding(dp(14), dp(10), dp(6), dp(10)); in.setMinimumHeight(dp(76));
      in.setBackground(ripple(null, 22));
      pic = new Pic(Main.this, Pic.ICON, 0, false); in.addView(pic, dp(52), dp(52));
      LinearLayout col = box(1); col.setGravity(Gravity.CENTER_VERTICAL);
      name = tx("", 16, 2); name.setSingleLine(); name.setEllipsize(TextUtils.TruncateAt.END); col.addView(name);
      sub = dimTx("", 13, 0); sub.setSingleLine(); sub.setEllipsize(TextUtils.TruncateAt.END); col.addView(sub, lp(-1, -2, 0, 3, 0, 0));
      in.addView(col, lp(0, -2, 14, 0, 6, 0)); ((LinearLayout.LayoutParams) col.getLayoutParams()).weight = 1;
      action = new Action(Main.this); in.addView(action, dp(88), dp(48));
      tap(in, new Runnable() { public void run() { if (a != null) openDetail(a); } });
      v.addView(in, new FrameLayout.LayoutParams(-1, -2));
    }
    void bind(JSONObject app, int mode) {
      a = app; String nm = app.optString("name");
      loadPic(pic, app.optString("icon"), dp(52), nm, 0);
      name.setText(nm); pic.setContentDescription(nm);
      String id = app.optString("id"), ver = app.optString("ver"); PackageInfo pi = inst.get(pkg(app)); String s;
      if (mode == 1 && pi != null && pi.versionName != null) s = "v" + pi.versionName + (ver.isEmpty() ? "" : "  →  v" + ver.replaceAll("^[vV]", ""));
      else if (mode == 2 && pi != null && pi.versionName != null) s = "v" + pi.versionName + (upIds.contains(id) ? "  ·  update ready" : "");
      else s = !app.optString("sum").isEmpty() ? app.optString("sum") : app.optString("cat");
      if (app.optBoolean("mod")) s = "Mod  ·  " + s; else if (app.optBoolean("custom") && mode == 0) s = "Your source  ·  " + s;
      sub.setText(s);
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

    dyn = box(1);
    storeList = list(new Rows(shown, 0), dyn); pg.addView(storeList, new LinearLayout.LayoutParams(-1, 0, 1));
    search.addTextChangedListener(new TextWatcher() {
      public void beforeTextChanged(CharSequence a, int b, int c, int d) {}
      public void afterTextChanged(Editable e) {}
      public void onTextChanged(CharSequence a, int b, int c, int d) {
        query = a.toString(); clearBtn.setVisibility(query.isEmpty() ? View.GONE : View.VISIBLE);
        ui.removeCallbacks(searchRun); ui.postDelayed(searchRun, 200);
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
    section(dyn, fv ? getString(R.string.cat_favorites) : c, "See all", new Runnable() { public void run() { setCat(c); } });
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
    dyn.addView(hscroll(row));
  }

  /** Home: greeting, updates banner, featured carousel, browse tiles, shelves. */
  void homeSections() {
    if (upList.size() > 0) {
      LinearLayout c = box(0); c.setGravity(Gravity.CENTER_VERTICAL); c.setBackground(surf(pri, 28)); c.setPadding(dp(22), dp(18), dp(16), dp(18));
      c.addView(tx(upList.size() + "", 44, 4, onPri));
      LinearLayout utx = box(1);
      utx.addView(tx(upList.size() == 1 ? "update" : "updates", 16, 2, onPri));
      utx.addView(tx("ready to install", 13, 1, Fx.alpha(onPri, .7f)), lp(-2, -2, 0, 2, 0, 0));
      c.addView(utx, lp(0, -2, 16, 0, 8, 0)); ((LinearLayout.LayoutParams) utx.getLayoutParams()).weight = 1;
      c.addView(new Btn(this, "Update all", Btn.INV, 0, false, new Runnable() { public void run() { updateAll(); } }));
      tap(c, new Runnable() { public void run() { showTab(1, true); } }); lift(c);
      dyn.addView(c, lp(-1, -2, 16, 18, 16, 0));
    }

    if (dataReady && all.isEmpty() && loading == null) {
      dyn.addView(dimTx(enabled().isEmpty() ? "No sources are on, so there are no apps yet." : "Nothing loaded. Check your connection.", 15, 1), lp(-1, -2, 24, 32, 24, 16));
      dyn.addView(new Btn(this, "Choose sources", Btn.FILLED, 0, true, new Runnable() { public void run() { openRepos(); } }), lp(-1, -2, 24, 0, 24, 0));
    }
    if (!all.isEmpty()) {
      List<JSONObject> pool = new ArrayList<>();
      for (JSONObject a : all) { JSONArray s = a.optJSONArray("shots"); if (!a.optBoolean("mod") && s != null && s.length() > 0 && !a.optString("icon").isEmpty() && !a.optString("icon").endsWith(".svg") && !a.optString("sum").isEmpty()) pool.add(a); }
      Collections.sort(pool, new Comparator<JSONObject>() { public int compare(JSONObject x, JSONObject y) { return y.optString("updated").compareTo(x.optString("updated")); } });
      if (pool.size() >= 2) {
        section(dyn, pool.get(0).optString("updated").isEmpty() ? "Featured" : "Recently updated", null, null);
        LinearLayout row = box(0); row.setPadding(dp(16), 0, dp(16), 0);
        int cw = Math.min(dp(420), getResources().getDisplayMetrics().widthPixels - dp(56)), k = 0;
        for (final JSONObject a : pool) {
          if (k >= 5) break;
          View bn = banner(a); bn.setMinimumHeight(dp(156)); row.addView(bn, lp(cw, -1, 0, 0, 10, 0)); k++;
        }
        Snap sn = new Snap(this, cw + dp(10)); sn.addView(row); dyn.addView(sn);
      }

      shelf("Favorites");
      if (!cats.isEmpty()) {
        section(dyn, "Browse", null, null);
        LinearLayout grid = box(1); grid.setPadding(dp(12), 0, dp(12), 0);
        List<String> tiles = new ArrayList<>(cats); if (hasMods) tiles.add(0, "Mods");
        int shownCats = Math.min(12, tiles.size());
        for (int i = 0; i < shownCats; i += 2) {
          LinearLayout r = box(0);
          for (int j = 0; j < 2; j++) {
            if (i + j >= shownCats) { r.addView(new View(this), lp(0, 1, 4, 0, 4, 0)); ((LinearLayout.LayoutParams) r.getChildAt(r.getChildCount() - 1).getLayoutParams()).weight = 1; continue; }
            final String c = tiles.get(i + j);
            LinearLayout t = box(0); t.setGravity(Gravity.CENTER_VERTICAL); t.setPadding(dp(10), dp(12), dp(8), dp(12)); t.setBackground(surf(sc, 24));
            FrameLayout badge = new FrameLayout(this); badge.setBackground(rr(bg0, 100));
            badge.addView(iconView(catIcon(c), fg), new FrameLayout.LayoutParams(dp(22), dp(22), Gravity.CENTER));
            t.addView(badge, dp(40), dp(40));
            TextView nm = fit(c, 15, 2, fg, 11);
            t.addView(nm, lp(0, -2, 10, 0, 0, 0)); ((LinearLayout.LayoutParams) nm.getLayoutParams()).weight = 1;
            tap(t, new Runnable() { public void run() { setCat(c); } }); lift(t);
            LinearLayout.LayoutParams p = lp(0, -2, 4, 4, 4, 4); p.weight = 1; r.addView(t, p);
          }
          grid.addView(r);
        }
        dyn.addView(grid);
        if (tiles.size() > shownCats) dyn.addView(new Btn(this, "All categories", Btn.TONAL, 0, true, new Runnable() { public void run() { categorySheet(); } }), lp(-1, -2, 16, 8, 16, 0));
      }
      for (int i = 0; i < cats.size() && i < 5; i++) shelf(cats.get(i));
      dyn.addView(gap(16));
    }
  }

  /** Category or search results: a title, then rows (the adapter) underneath. */
  void listHeader() {
    String title = !query.isEmpty() ? "Results" : cat;
    String sub = !query.isEmpty() ? shown.size() + " for “" + query.trim() + "”" : (dataReady ? n(shown.size()) + " apps" : "");
    LinearLayout t = box(1); t.setPadding(dp(24), dp(10), dp(24), dp(8));
    t.addView(tx(title, 30, 3)); if (!sub.isEmpty()) t.addView(dimTx(sub, 14, 1), lp(-2, -2, 0, 6, 0, 0));
    dyn.addView(t);
    if (shown.size() > 1) dyn.addView(new Btn(this, getString(R.string.sort_label, sortName(prefs.getInt("sort", 0))), Btn.OUTLINE, R.drawable.ic_tune, false, new Runnable() { public void run() { sortSheet(); } }), lp(-2, -2, 24, 4, 24, 8));
    if (dataReady && shown.isEmpty()) {
      final List<String> off = query.isEmpty() ? new ArrayList<String>() : moreSources();
      if (off.isEmpty()) emptyState(dyn, R.drawable.ic_search, "Nothing found", "", null, null);
      else emptyState(dyn, R.drawable.ic_search, "Nothing found", "F-Droid and IzzyOnDroid list many more open-source apps. The first download is large.", "Search them too", new Runnable() { public void run() { addSources(off); } });
    }
  }
  /** The built-in repositories that are still switched off. */
  List<String> moreSources() {
    List<String> l = new ArrayList<>(); Set<String> on = pref("on");
    for (String[] x : Sources.BUILT_IN) if (!x[0].equals(CATALOG) && !on.contains(x[0])) l.add(x[0]);
    return l;
  }
  void addSources(List<String> more) {
    if (prefs.getBoolean("wifi", false) && metered()) { toast("Wi-Fi only is on."); return; }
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
    dyn.removeAllViews();
    boolean home = query.isEmpty() && cat.equals("All");
    if (chipScroll != null) chipScroll.setVisibility(home ? View.GONE : View.VISIBLE);
    statusCard();
    if (loading != null && all.isEmpty()) dyn.addView(new Skeleton(this, 6), new LinearLayout.LayoutParams(-1, -2));
    if (home) homeSections(); else listHeader();
    if (!dataReady) dyn.addView(new Skeleton(this, 7), new LinearLayout.LayoutParams(-1, -2));
    if (home && dataReady && !homeAnimated && anim) {
      homeAnimated = true;
      for (int i = 0; i < dyn.getChildCount(); i++) {
        View v = dyn.getChildAt(i); v.setAlpha(0); v.setTranslationY(dp(18));
        v.animate().alpha(1).translationY(0).setStartDelay(60L * Math.min(i, 6)).setDuration(520).setInterpolator(new DecelerateInterpolator(2.4f)).start();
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
        if (so == 0 && !qq.isEmpty()) { int p = x.optString("name").toLowerCase().startsWith(qq) ? 0 : 1, r = y.optString("name").toLowerCase().startsWith(qq) ? 0 : 1; if (p != r) return p - r; }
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
      c.setBackground(rr(pri, 32));
      c.addView(tx("Available", 13, 2, Fx.alpha(onPri, .7f)));
      c.addView(tx(n + "", 64, 4, onPri), lp(-2, -2, 0, 6, 0, 0));
      c.addView(tx(n == 1 ? "app is ready to update" : "apps are ready to update", 15, 1, onPri), lp(-2, -2, 0, 6, 0, 0));
      if (t != 0) c.addView(tx("Checked " + ago(t), 13, 1, Fx.alpha(onPri, .65f)), lp(-2, -2, 0, 4, 0, 0));
      Wrap b = new Wrap(this, dp(10), dp(10));
      b.addView(new Btn(this, "Update all", Btn.INV, R.drawable.ic_download, true, new Runnable() { public void run() { updateAll(); } }));
      b.addView(new Btn(this, "Check again", Btn.INV_TONAL, 0, true, new Runnable() { public void run() { load(true); } }));
      c.addView(b, lp(-2, -2, 0, 22, 0, 0));
    } else {
      c.setBackground(rr(sc, 32));
      FrameLayout ck = new FrameLayout(this); ck.setBackground(rr(pri, 100)); ck.addView(iconView(R.drawable.ic_check, onPri), new FrameLayout.LayoutParams(dp(26), dp(26), Gravity.CENTER));
      c.addView(ck, dp(52), dp(52));
      c.addView(tx("You're all caught up", 22, 3), lp(-2, -2, 0, 18, 0, 0));
      c.addView(dimTx(t != 0 ? "Checked " + ago(t) + ". Everything you installed is current." : "Everything you installed is current.", 14, 1), lp(-2, -2, 0, 6, 0, 0));
      c.addView(new Btn(this, "Check again", Btn.TONAL, R.drawable.ic_refresh, false, new Runnable() { public void run() { load(true); } }), lp(-2, -2, 0, 18, 0, 0));
    }
    upHead.addView(c, lp(-1, -2, 16, 8, 16, 0));
    if (n > 0) section(upHead, "Ready to update", null, null);
    else upHead.addView(gap(8));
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
    ImageView logo = new ImageView(this); logo.setImageDrawable(smile(pri, onPri)); logo.setScaleType(ImageView.ScaleType.FIT_CENTER);
    id.addView(logo, dp(52), dp(52));
    LinearLayout idc = box(1);
    idc.addView(tx("Yunoball", 20, 3)); idc.addView(dimTx("By Wishissue  ·  v" + buildInfo(), 13, 1), lp(-2, -2, 0, 3, 0, 0));
    id.addView(idc, lp(0, -2, 16, 0, 0, 0)); ((LinearLayout.LayoutParams) idc.getLayoutParams()).weight = 1;
    tap(id, new Runnable() { public void run() { yunoSheet(); } });
    c.addView(id, lp(-1, -2, 16, 8, 16, 0));

    LinearLayout g = grp(c, getString(R.string.group_appearance));
    row(g, R.drawable.ic_contrast, getString(R.string.set_theme), null, null, null, null);
    LinearLayout segBox = box(0); segBox.setPadding(dp(16), dp(0), dp(16), dp(16));
    LinearLayout sw = box(0); sw.setPadding(dp(12), dp(4), dp(12), dp(12));
    for (int i = 0; i < TN.length; i++) {
      final int t = i; LinearLayout one = box(1); one.setGravity(Gravity.CENTER_HORIZONTAL); one.setPadding(0, dp(8), 0, dp(8));
      GradientDrawable dot = rr(TC[i][dark ? 3 : 1], 100); if (theme() == i) dot.setStroke(dp(4), mix(bg0, fg, .35f));
      View v = new View(this); v.setBackground(dot); one.addView(v, dp(40), dp(40));
      one.addView(tx(TN[i], 12, theme() == i ? 3 : 1), lp(-2, -2, 0, 6, 0, 0));
      one.setContentDescription(TN[i] + " theme"); tap(one, new Runnable() { public void run() { prefs.edit().putInt("theme", t).apply(); recreate(); } });
      sw.addView(one, new LinearLayout.LayoutParams(0, -2, 1));
    }
    g.addView(sw);
    segBox.addView(new Seg(this, new String[]{getString(R.string.mode_system), getString(R.string.mode_light), getString(R.string.mode_dark)}, prefs.getInt("mode", 0), new Seg.Pick() { public void on(int i) { prefs.edit().putInt("mode", i).apply(); recreate(); } }), new LinearLayout.LayoutParams(-1, -2));
    g.addView(segBox);
    flag(g, R.drawable.ic_bolt, getString(R.string.set_animations), getString(R.string.set_animations_sub), "anim", true, new Runnable() { public void run() { recreate(); } });

    g = grp(c, getString(R.string.group_updates));
    row(g, R.drawable.ic_refresh, getString(R.string.set_refresh), getString(R.string.set_refresh_sub), null, null, new Runnable() { public void run() { load(true); } });
    flag(g, R.drawable.ic_refresh, getString(R.string.set_autocheck), getString(R.string.set_autocheck_sub), "autocheck", true, null);
    flag(g, R.drawable.ic_wifi, getString(R.string.set_bgdata), getString(R.string.set_bgdata_sub), "bgany", false, new Runnable() { public void run() { Updates.reschedule(Main.this); } });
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
    h[0] = (float) ((Math.toDegrees(Math.atan2(cy, cx)) + 360) % 360); h[1] = dark ? .48f : .2f; h[2] = dark ? .26f : .97f;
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
    focusMode(true); rootF.addView(sheet, -1, -1);
    if (anim) { sheet.setAlpha(0); sheet.animate().alpha(1).setDuration(180).start(); sv.setTranslationY(dp(120)); sv.animate().translationY(0).setDuration(300).setInterpolator(new DecelerateInterpolator(2.4f)).start(); }
    return c;
  }
  void closeSheet() { final View v = sheet; if (v == null) return; sheet = null; focusMode(false); rootF.removeView(v); }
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
    final TextView dl = row(g, R.drawable.ic_trash, "Delete downloaded installers", "Kept when an install is cancelled or fails", "", null, new Runnable() { public void run() { long n = deleteDownloads(); toast("Deleted " + (n / 1048576) + " MB."); closeSheet(); } });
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
    link(g, R.drawable.ic_plus, "Request an app", "Open an issue on GitHub", "https://github.com/" + REPO + "/issues/new?template=app.yml");
    g = grp(c, "THIS APP");
    row(g, R.drawable.ic_external, "Share Yunoball", null, null, null, new Runnable() { public void run() {
      Intent i = new Intent(Intent.ACTION_SEND); i.setType("text/plain"); i.putExtra(Intent.EXTRA_TEXT, "Yunoball, a light store for open-source apps: https://github.com/" + REPO + "/releases/latest");
      try { startActivity(Intent.createChooser(i, "Share Yunoball")); } catch (Exception e) { toast("Can't share from here."); } } });
    row(g, R.drawable.ic_refresh, "Check for a Yunoball update", null, null, null, new Runnable() { public void run() { closeSheet(); selfUpdate(true); } });
  }
  void communitySheet() {
    LinearLayout g = grp(openSheet("Help and community"), null);
    link(g, R.drawable.ic_plus, "Request an app", "Open an issue on GitHub", "https://github.com/" + REPO + "/issues/new?template=app.yml");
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
    File[] g = getCacheDir().listFiles(); if (g != null) for (File x : g) if (x.getName().contains(".apk")) x.delete();
    bmps.evictAll(); ready.clear(); toast("Cleared.");
  }
  // ---------- secret ----------
  void secretTap() { long t = System.currentTimeMillis(); taps = t - lastTap < 600 ? taps + 1 : 1; lastTap = t; if (taps >= 7) { taps = 0; secretShow(); } }
  void secretShow() {
    if (secret != null) return;
    secret = new FrameLayout(this); secret.setBackgroundColor(0xFF000000); secret.setAlpha(0); secret.setClickable(true);
    ImageView f = new ImageView(this); f.setImageDrawable(smile(TC[theme()][3], TC[theme()][2])); secret.addView(f, new FrameLayout.LayoutParams(dp(240), dp(240), Gravity.CENTER));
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
    sel = a; if (search != null) search.clearFocus(); hideKb();
    detailLayer = new FrameLayout(this); detailLayer.setBackgroundColor(bg0); detailLayer.setClickable(true); detailLayer.setPadding(0, top, 0, 0);
    final ScrollView sv = new ScrollView(this); sv.setVerticalScrollBarEnabled(false); sv.setOverScrollMode(View.OVER_SCROLL_NEVER);
    LinearLayout c = box(1); c.setPadding(0, dp(64), 0, dp(40) + bot); sv.addView(c); detailLayer.addView(sv, new FrameLayout.LayoutParams(colW(), -1, Gravity.CENTER_HORIZONTAL));
    buildDetail(c, a);
    FrameLayout bk = iconBtn(R.drawable.ic_back, 0, "Back", new Runnable() { public void run() { closeDetail(); } });
    FrameLayout.LayoutParams bp = new FrameLayout.LayoutParams(dp(48), dp(48)); bp.leftMargin = dp(8); bp.topMargin = dp(8); detailLayer.addView(bk, bp);
    final JSONObject aa = a;
    FrameLayout sh = iconBtn(R.drawable.ic_share, 0, "Share", new Runnable() { public void run() { Intent i = new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, aa.optString("name") + " — " + aa.optString("id")); startActivity(Intent.createChooser(i, "Share")); } });
    FrameLayout.LayoutParams sp = new FrameLayout.LayoutParams(dp(48), dp(48), Gravity.RIGHT); sp.rightMargin = dp(8); sp.topMargin = dp(8); detailLayer.addView(sh, sp);
    rootF.addView(detailLayer, -1, -1);
    detailLayer.setTranslationY(getResources().getDisplayMetrics().heightPixels);
    if (anim) detailLayer.animate().translationY(0).setDuration(420).setInterpolator(new DecelerateInterpolator(2.6f)).start(); else detailLayer.setTranslationY(0);
  }
  void closeDetail() {
    if (detailLayer == null) return;
    final View d = detailLayer; sel = null; detailLayer = null; detailBtn = null; stateLine = null; detailTrash = null;
    d.animate().translationY(getResources().getDisplayMetrics().heightPixels).setDuration(dur(320)).setInterpolator(new android.view.animation.AccelerateInterpolator(1.7f)).withEndAction(new Runnable() { public void run() { rootF.removeView(d); } }).start();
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
    if (a.optBoolean("mod")) {
      c.addView(dimTx("Mod: a third-party build. Use at your own risk.", 13, 1), lp(-1, -2, 28, 8, 24, 0));
    }

    String when = ago(a.optString("updated")), lic = a.optString("license");
    if (!when.isEmpty() || !lic.isEmpty()) c.addView(dimTx(when + (when.isEmpty() || lic.isEmpty() ? "" : "  ·  ") + lic, 13, 1), lp(-2, -2, 28, 6, 24, 0));
    Wrap extra = new Wrap(this, dp(8), dp(8)); extra.setPadding(dp(24), dp(12), dp(24), 0);
    extra.addView(new Btn(this, "What’s new", Btn.OUTLINE, 0, false, new Runnable() { public void run() { whatsNew(a); } }));
    extra.addView(new Btn(this, getString(isFav(a.optString("id")) ? R.string.fav_remove : R.string.fav_add), Btn.OUTLINE, R.drawable.ic_heart, false, new Runnable() { public void run() {
      boolean on = toggleFav(a.optString("id")); toast(getString(on ? R.string.fav_added : R.string.fav_removed)); closeDetail(); } }));
    if (apk(a.optString("id")) != null && !prog.containsKey(a.optString("id"))) extra.addView(new Btn(this, "Delete download", Btn.OUTLINE, 0, false, new Runnable() { public void run() {
      File f = apk(a.optString("id")); if (f != null) f.delete(); prefs.edit().remove("dl_" + a.optString("id")).apply(); toast("Deleted the downloaded file."); refreshDetail(); } }));
    if (inst.get(pkg(a)) != null) {
      final String id = a.optString("id");
      extra.addView(new Btn(this, prefs.getBoolean("pin_" + id, false) ? "Unpin" : "Pin", Btn.OUTLINE, 0, false, new Runnable() { public void run() {
        boolean on = !prefs.getBoolean("pin_" + id, false); prefs.edit().putBoolean("pin_" + id, on).apply(); toast(on ? "Pinned. No updates for this app." : "Unpinned."); refreshInstalled(); closeDetail(); } }));
      if (upIds.contains(id)) extra.addView(new Btn(this, "Skip version", Btn.OUTLINE, 0, false, new Runnable() { public void run() {
        prefs.edit().putString("skip_" + id, a.optString("ver")).apply(); toast("Skipped."); refreshInstalled(); closeDetail(); } }));
      else if (!a.optString("ver").isEmpty() && a.optString("ver").equals(prefs.getString("skip_" + id, ""))) extra.addView(new Btn(this, "Undo skip", Btn.OUTLINE, 0, false, new Runnable() { public void run() {
        prefs.edit().remove("skip_" + id).apply(); toast("This version is offered again."); refreshInstalled(); closeDetail(); } }));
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
      ui.post(new Runnable() { public void run() { if (sel == a) openSheet("What’s new").addView(tx(out, 14, 0), lp(-1, -2, 24, 12, 24, 0)); } });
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
  static final String[] BOOL_KEYS = {"mods", "autocheck", "wifi", "askinstall", "proxy", "anim", "bgany"}, SET_KEYS = {"on", "repos", "fav"};
  static boolean has(String[] a, String k) { for (String x : a) if (x.equals(k)) return true; return false; }
  /** Only these settings are saved: never download paths, tokens or anything tied to this one phone. */
  JSONObject exportPrefs() throws JSONException {
    JSONObject o = new JSONObject();
    for (Map.Entry<String, ?> e : prefs.getAll().entrySet()) {
      String k = e.getKey(); Object v = e.getValue();
      if (v instanceof Boolean && (has(BOOL_KEYS, k) || k.startsWith("pin_"))) o.put(k, v);
      else if (v instanceof Integer && (k.equals("theme") || k.equals("mode") || k.equals("sort"))) o.put(k, v);
      else if (v instanceof String && k.startsWith("skip_")) o.put(k, v);
      else if (v instanceof Set && has(SET_KEYS, k)) o.put(k, new JSONArray((Set<?>) v));
    }
    return new JSONObject().put("app", "yunoball").put("format", 1).put("version", buildInfo()).put("prefs", o);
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
        if (k.equals("theme") && n >= 0 && n < TC.length) ed.putInt(k, n); else if (k.equals("mode") && n >= 0 && n <= 2) ed.putInt(k, n); else if (k.equals("sort") && n >= 0 && n <= 3) ed.putInt(k, n);
      }
      else if (v instanceof String && k.startsWith("skip_") && ((String) v).length() < 200) ed.putString(k, (String) v);
      else if (v instanceof JSONArray && has(SET_KEYS, k)) {
        Set<String> s = new HashSet<>(); JSONArray a = (JSONArray) v;
        for (int i = 0; i < a.length() && i < 2000; i++) { String x = a.optString(i); if (x.length() > 400 || !k.equals("fav") && !x.startsWith("https://")) continue; s.add(x); }
        ed.putStringSet(k, s);
      }
    }
    if (p.has("on")) ed.putBoolean("onboarded", true);
    ed.commit();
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
          ui.post(new Runnable() { public void run() { Toast.makeText(getApplicationContext(), R.string.restore_done, Toast.LENGTH_SHORT).show(); recreate(); } });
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
    String id = sel.optString("id"); Integer p = prog.get(id); PackageInfo pi = inst.get(pkg(sel)); boolean has = libIds.contains(id);
    if (p != null) detailBtn.set(p < 0 ? "Queued · tap to cancel" : p > 100 ? "Installing… · tap to cancel" : "Cancel  ·  " + p + "%", Btn.TONAL, 0);
    else if (apk(id) != null && (!has || upIds.contains(id))) detailBtn.set("Install", Btn.FILLED, R.drawable.ic_download);
    else if (upIds.contains(id)) detailBtn.set("Update", Btn.FILLED, R.drawable.ic_arrow_up);
    else if (has) detailBtn.set("Open", Btn.OUTLINE, R.drawable.ic_open);
    else detailBtn.set("Get", Btn.FILLED, R.drawable.ic_download);
    detailTrash.setVisibility(has && p == null ? View.VISIBLE : View.GONE);
    boolean other = sel.optBoolean("mod") && pi != null && !has;
    stateLine.setText(other ? "The official app is installed. Uninstall it before installing this mod." : has && pi != null ? "Installed v" + pi.versionName + (upIds.contains(id) ? "  ·  update ready" : "  ·  up to date") : pi != null ? "Another version of this app is installed" : "Not installed");
  }

  // ---------- data ----------
  void add(List<JSONObject> to, String json, boolean custom) throws JSONException {
    JSONArray a = new JSONArray(json);
    for (int i = 0; i < a.length(); i++) addOne(to, a.getJSONObject(i), custom);
  }
  /** Reads a saved list one app at a time, so the whole file is never in memory as bytes and text on top of the apps. */
  void addFile(List<JSONObject> to, File f, boolean custom) throws Exception {
    try (android.util.JsonReader r = new android.util.JsonReader(new java.io.InputStreamReader(new java.io.BufferedInputStream(new FileInputStream(f), 65536), "UTF-8"))) {
      r.beginArray();
      while (r.hasNext()) addOne(to, (JSONObject) Sources.value(r), custom);
      r.endArray();
    }
  }
  void addOne(List<JSONObject> to, JSONObject o, boolean custom) throws JSONException {
    o.put("custom", custom); o.put("cat", normCat(o.optString("cat")));
    o.put("icon", Img.sharp(o.optString("icon"), false));
    JSONArray s = o.optJSONArray("shots"); for (int j = 0; s != null && j < s.length(); j++) s.put(j, Img.sharp(s.optString(j), true));
    JSONArray ix = o.optJSONArray("iconx");
    if (ix != null && ix.length() > 0) { String[] x = new String[ix.length()]; for (int j = 0; j < x.length; j++) x[j] = ix.optString(j); alt.put(o.optString("icon"), x); }
    o.put("_k", key(o.optString("icon")));
    o.put("_p", Match.clean(o.optString("pkg")));
    String notes = o.optString("notes"); if (notes.length() > 6000) o.put("notes", notes.substring(0, 6000)); // release notes are the biggest text in a listing
    o.put("_h", (o.optString("name") + " " + o.optString("sum") + " " + o.optString("cat") + " " + o.optString("by") + " " + o.optString("pkg")).toLowerCase());
    to.add(o);
  }
  void show(final List<JSONObject> got, final boolean manual) {
    ui.post(new Runnable() {
      public void run() {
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
  final ExecutorService loader = Executors.newSingleThreadExecutor();
  volatile int gen;
  String loading; int step, steps; final Map<String, String> failed = new ConcurrentHashMap<>(); final Map<String, Integer> counts = new ConcurrentHashMap<>();
  void status(final String s) { ui.post(new Runnable() { public void run() { loading = s; dynamic(); if (repos != null) drawRepos(); } }); }
  boolean isFav(String id) { return pref("fav").contains(id); }
  /** Flips the favorite flag and returns the new state. */
  boolean toggleFav(String id) {
    Set<String> s = pref("fav"); boolean on = s.add(id); if (!on) s.remove(id);
    prefs.edit().putStringSet("fav", s).apply();
    if (cat.equals("Favorites") && s.isEmpty()) cat = "All";
    chips(); filter(); dynamic(); return on;
  }
  String sortName(int s) { return getString(s == 1 ? R.string.sort_recent : s == 2 ? R.string.sort_az : s == 3 ? R.string.sort_za : R.string.sort_match); }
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
  File cacheOf(String u) { return new File(getFilesDir(), "src_" + Integer.toHexString(u.hashCode()) + ".json"); }
  List<JSONObject> cached(List<String> urls) {
    List<JSONObject> out = new ArrayList<>(); Set<String> seen = new HashSet<>();
    for (String u : urls) try {
      List<JSONObject> l = new ArrayList<>(); File f = cacheOf(u);
      if (f.exists()) addFile(l, f, !Sources.builtIn(u));
      else if (u.equals(CATALOG)) { ByteArrayOutputStream o = new ByteArrayOutputStream(); copy(getAssets().open("seed.json"), o); add(l, o.toString("UTF-8"), false); }
      if (u.equals(CATALOG)) { List<JSONObject> own = new ArrayList<>(); add(own, Own.read(this), false); Own.merge(l, own); }
      if (!prefs.getBoolean("mods", false)) for (int i = l.size() - 1; i >= 0; i--) if (l.get(i).optBoolean("mod")) l.remove(i);
      if (f.exists() || u.equals(CATALOG)) counts.put(u, l.size());
      for (JSONObject a : l) {
        String id = a.optString("id"), p = a.optString("pkg");
        if (!seen.contains(id) && (p.isEmpty() || !seen.contains(p))) out.add(a);
      }
      for (JSONObject a : l) { seen.add(a.optString("id")); if (!a.optString("pkg").isEmpty()) seen.add(a.optString("pkg")); }
    } catch (Exception e) { cacheOf(u).delete(); prefs.edit().remove("etag_" + u).apply(); }
    return out;
  }
  void load(final boolean manual) {
    if (manual) toast("Checking…");
    final int g = ++gen; final List<String> urls = enabled();
    loader.execute(new Runnable() {
      public void run() {
        if (g != gen) return;
        List<JSONObject> got = cached(urls);
        if (urls.isEmpty() || !manual && !got.isEmpty()) show(got, false);
        boolean auto = manual || prefs.getBoolean("autocheck", true);
        int n = 0;
        for (String u : urls) {
          n++;
          if (g != gen) return;
          if (!auto && cacheOf(u).exists()) continue;
          Sources.found = 0; step = n; steps = urls.size(); status(Sources.name(u));
          if (u.equals(CATALOG)) try { Own.refresh(Main.this); } catch (Exception e) { /* the copy we have still works */ }
          for (int attempt = 1; attempt <= 2; attempt++) try { Sources.refresh(u, cacheOf(u), prefs); failed.remove(u); break; }
          catch (Exception e) { failed.put(u, Sources.reason(e)); if (!(e instanceof IOException)) break; }
          if (g == gen) show(cached(urls), false);
        }
        if (g != gen) return;
        status(null);
        if (urls.isEmpty()) return;
        prefs.edit().putLong("last", System.currentTimeMillis()).apply(); show(cached(urls), manual);
      }
    });
  }
  void statusCard() {
    List<String> on = enabled(); String bad = "";
    for (String u : on) if (failed.containsKey(u)) bad += (bad.isEmpty() ? "" : "\n") + Sources.name(u) + ": " + failed.get(u) + (cacheOf(u).exists() || u.equals(CATALOG) ? " (showing saved apps)" : "");
    if (loading == null && bad.isEmpty()) return;
    LinearLayout c = box(1); c.setBackground(rr(sc, 24)); c.setPadding(dp(20), dp(16), dp(20), dp(16));
    c.addView(tx(loading != null ? "Fetching apps" : "Some sources didn’t load", loading != null ? 22 : 15, loading != null ? 3 : 2));
    if (loading != null) {
      final TextView live = dimTx(loading, 14, 1); c.addView(live, lp(-2, -2, 0, 4, 0, 14));
      final String who = loading;
      live.post(new Runnable() { public void run() { if (!live.isAttachedToWindow() || loading == null) return;
        live.setText(who + (Sources.found > 0 ? "  ·  " + n(Sources.found) + " apps read" : "  ·  connecting")); live.postDelayed(this, 400); } });
      LinearLayout bar = box(0);
      for (int i = 1; i <= steps; i++) {
        View seg = new View(this); seg.setBackground(rr(i <= step ? fg : outline, 4));
        LinearLayout.LayoutParams q = lp(0, dp(6), i == 1 ? 0 : 6, 0, 0, 0); q.weight = 1; bar.addView(seg, q);
        if (i == step && anim) { android.animation.ObjectAnimator o = android.animation.ObjectAnimator.ofFloat(seg, "alpha", 1f, .25f); o.setDuration(700); o.setRepeatMode(2); o.setRepeatCount(-1); o.start(); }
      }
      c.addView(bar, lp(-1, -2, 0, 0, 0, 0));
    }
    else {
      c.addView(dimTx(bad, 13, 0), lp(-2, -2, 0, 6, 0, 12));
      c.addView(new Btn(this, "Try again", Btn.FILLED, 0, false, new Runnable() { public void run() { failed.clear(); load(true); } }), lp(-2, -2, 0, 0, 0, 0));
    }
    dyn.addView(c, lp(-1, -2, 16, 16, 16, 0));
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
        ui.post(new Runnable() {
          public void run() {
            inst = m; have = found; libList.clear(); libList.addAll(lib); upList.clear(); upList.addAll(up); libIds.clear(); upIds.clear();
            for (JSONObject a : lib) libIds.add(a.optString("id")); for (JSONObject a : up) upIds.add(a.optString("id"));
            if (nav != null) nav.setBadge(1, upList.size());
            String sig = libIds.toString() + upIds + (all.isEmpty() ? 0 : System.identityHashCode(all.get(0)));
            if (!sig.equals(libSig)) { libSig = sig; filter(); dynamic(); upHeader(); libHeader(); }
            refreshDetail();
          }
        });
      }
    });
  }
  void tick(boolean force) {
    long t = System.currentTimeMillis(); if (!force && t - lastTick < 200) return; lastTick = t;
    ui.post(new Runnable() { public void run() { Main m = current; if (m == null) return; for (Action b : new ArrayList<>(m.actions)) b.refresh(); m.refreshDetail(); } });
  }

  // ---------- install pipeline ----------
  boolean metered() { try { return ((ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE)).isActiveNetworkMetered(); } catch (Exception e) { return false; } }
  void updateAll() {
    if (upList.isEmpty()) { toast("Nothing to update."); return; }
    if (!canInstall()) { permissionDialog("*", "your updates"); return; }
    if (!prefs.getBoolean("askinstall", true)) { updateAllNow(); return; }
    new AlertDialog.Builder(this).setTitle("Update " + upList.size() + " apps?")
        .setMessage("One at a time. Android asks you to confirm each one, and you can cancel any of them.")
        .setPositiveButton("Update", new DialogInterface.OnClickListener() { public void onClick(DialogInterface d, int w) { updateAllNow(); } })
        .setNegativeButton("Cancel", null).show();
  }
  void updateAllNow() {
    toast("Updating " + upList.size() + " apps, one at a time.");
    for (JSONObject a : new ArrayList<>(upList)) enqueue(a);
  }
  void enqueue(final JSONObject a) {
    final String id = a.optString("id"); if (prog.containsKey(id)) return;
    if (!canInstall()) { permissionDialog(id, a.optString("name")); return; }
    if (prefs.getBoolean("wifi", false) && metered()) { toast("Wi-Fi only is on."); return; }
    if (build(a) == null && id.startsWith("http") && !Sources.isLink(id)) { web(id); return; }
    prog.put(id, -1); tick(true);
    dlx.execute(new Runnable() {
      public void run() {
        try {
          if (cancelled.remove(id)) throw new Exception("cancelled");
          JSONObject b = build(a); String url, sha;
          if (b != null) { url = b.optString("url"); sha = b.optString("sha"); } else { String[] r = release(a); url = r[0]; sha = r[1]; }
          pipeline(id, a.optString("name"), url, sha, a);
        } catch (Exception e) { if ("cancelled".equals(e.getMessage())) toast("Cancelled. Nothing was changed."); else toast(a.optString("name") + " failed: " + Sources.reason(e)); }
        finally { prog.remove(id); cancelled.remove(id); tick(true); }
      }
    });
  }
  /** GitHub releases without the API (see Sources.webTag): the newest tag first, then older ones, never a pre-release past the first. */
  String[] releaseWeb(JSONObject a, String repo) throws Exception {
    String kw = a.optString("kw").toLowerCase();
    boolean strict = (a.optBoolean("mod") || a.optString("id").contains("#")) && !kw.isEmpty() && !kw.equals("apk");
    List<String> tags = new ArrayList<>();
    if (!strict) try { tags.add(Sources.webTag(repo)); } catch (IOException e) { /* the feed below still works */ }
    for (String t : Sources.webTags(repo)) if (!tags.contains(t) && (tags.isEmpty() || !Uri.decode(t).matches("(?i).*(alpha|beta|rc\\d*|pre|nightly|dev|snapshot).*"))) tags.add(t);
    for (String t : tags) {
      JSONArray as = Sources.webAssets(repo, t); if (as.length() == 0) continue;
      String[] r = pick(new JSONObject().put("assets", as), false, kw, strict); if (r != null) return r;
    }
    return null;
  }
  String[] release(JSONObject a) throws Exception {
    Uri u = Uri.parse(a.optString("id")); String path = u.getPath().substring(1);
    if ("github.com".equals(u.getHost())) try { String[] r = releaseWeb(a, path); if (r != null) return r; } catch (Exception e) { /* try the API below */ }
    boolean gitlab = "gitlab.com".equals(u.getHost());
    String base = (gitlab ? "https://gitlab.com/api/v4/projects/" + Uri.encode(path) : ("codeberg.org".equals(u.getHost()) ? "https://codeberg.org/api/v1/repos/" : "https://api.github.com/repos/") + path) + "/releases";
    String kw = a.optString("kw").toLowerCase();
    // A repository that builds many apps must give the APK with this app's keyword, never just any APK.
    boolean strict = (a.optBoolean("mod") || a.optString("id").contains("#")) && !kw.isEmpty() && !kw.equals("apk");
    if (!strict && !gitlab) try { String[] r = pick(new JSONObject(fetch(base + "/latest")), false, kw, false); if (r != null) return r; }
    catch (IOException e) { if (!String.valueOf(e.getMessage()).contains("404")) throw e; }
    // Otherwise walk back through older releases until one has a matching APK.
    JSONArray all = new JSONArray(fetch(base + "?per_page=100&limit=50"));
    for (int i = 0; i < all.length(); i++) {
      JSONObject x = all.getJSONObject(i); if (x.optBoolean("draft") || x.optBoolean("prerelease") || x.optBoolean("upcoming_release")) continue;
      String[] r = pick(x, gitlab, kw, strict); if (r != null) return r;
    }
    throw new Exception("no matching APK in recent releases");
  }
  static String[] pick(JSONObject release, boolean gitlab, String kw, boolean strict) throws JSONException {
    JSONArray files = gitlab ? release.getJSONObject("assets").getJSONArray("links") : release.getJSONArray("assets");
    String best = null, sha = ""; int score = -1; boolean hit = strict;
    for (int i = 0; i < files.length(); i++) hit |= !kw.isEmpty() && files.getJSONObject(i).getString("name").toLowerCase().contains(kw);
    for (int i = 0; i < files.length(); i++) {
      JSONObject x = files.getJSONObject(i); String nm = x.getString("name").toLowerCase(), link = gitlab ? x.optString("direct_asset_url", x.optString("url")) : x.optString("browser_download_url");
      if (!nm.endsWith(".apk") && !link.toLowerCase().endsWith(".apk") || hit && !nm.contains(kw)) continue;
      int p = abiScore(nm, Build.SUPPORTED_ABIS);
      if (p > score) { score = p; best = link; sha = x.isNull("digest") ? "" : x.optString("digest").replace("sha256:", ""); }
    }
    return best == null ? null : new String[]{best, sha};
  }
  /** Higher is better for this device; -1 means the file was built for a different processor. */
  static int abiScore(String name, String[] device) {
    String[][] marks = {{"arm64-v8a", "arm64[-_]?(v8a)?|aarch64|armv8"}, {"armeabi-v7a", "armeabi|armv7|v7a|arm32"}, {"x86_64", "x86[-_]64|x64"}, {"x86", "x86(?![-_]64)"}};
    boolean named = false; int best = -1;
    for (String[] mk : marks) {
      if (!java.util.regex.Pattern.compile(mk[1]).matcher(name).find()) continue;
      named = true;
      for (int i = 0; i < device.length; i++) if (device[i].equals(mk[0])) best = Math.max(best, 10 - i);
    }
    return named ? best : name.contains("universal") ? 3 : 2;
  }
  File apk(String id) { String p = prefs.getString("dl_" + id, ""); File f = new File(p); return p.isEmpty() || !f.exists() ? null : f; }
  void pipeline(String id, String name, String url, String sha, JSONObject app) throws Exception {
    File f = new File(getCacheDir(), Math.abs(url.hashCode()) + ".apk");
    File part = new File(f.getPath() + ".part"); boolean bad = true;
    try {
      if (!url.startsWith("https://")) throw new Exception("insecure download link");
      if (!f.exists()) {
        download(id, name, url, part);
        if (!sha.isEmpty()) {
          MessageDigest md = MessageDigest.getInstance("SHA-256");
          try (InputStream in = new FileInputStream(part)) { byte[] b = new byte[65536]; for (int n; (n = in.read(b)) > 0; ) md.update(b, 0, n); }
          StringBuilder h = new StringBuilder(); for (byte x : md.digest()) h.append(String.format("%02x", x));
          if (!sha.equalsIgnoreCase(h.toString())) { part.delete(); throw new Exception("checksum mismatch"); }
        }
        if (!part.renameTo(f)) throw new Exception("could not save");
      }
      PackageInfo p = getPackageManager().getPackageArchiveInfo(f.getPath(), 0); if (p == null) throw new Exception("not a valid APK");
      String want = app == null ? getPackageName() : app.optString("pkg"); JSONObject bb = app == null ? null : build(app);
      if (!want.isEmpty() && (app == null || bb != null && bb.optLong("code") > 0) && !want.equals(p.packageName)) throw new Exception("wrong package");
      if (app != null && !want.equals(p.packageName) && inst.containsKey(want)) throw new Exception("wrong package");
      String mine = app == null ? null : have.get(id);
      if (mine != null && !mine.equals(p.packageName)) throw new Exception("this download is a different app than your installed copy (" + p.packageName + ")");
      if (inst.containsKey(p.packageName)) {
        PackageInfo now = getPackageManager().getPackageInfo(p.packageName, 64), next = getPackageManager().getPackageArchiveInfo(f.getPath(), 64);
        if (next != null && next.signatures != null && now.signatures != null && !java.util.Arrays.equals(now.signatures, next.signatures))
        {
          // This download can never install over that copy, so stop offering it as an update.
          if (app != null) { prefs.edit().putString("skip_" + id, app.optString("ver")).apply(); ui.post(new Runnable() { public void run() { refreshInstalled(); } }); }
          throw new Exception("signed by someone else than your installed copy. Uninstall it first to switch");
        }
      }
      bad = false; prefs.edit().putString("dl_" + id, f.getPath()).apply();
      // Remember what this entry installs only once the file has passed every check.
      if (app != null) {
        SharedPreferences.Editor ed = prefs.edit().putString("tag_" + id, app.optString("ver") + "\n" + p.versionName).putString(id, p.packageName);
        String signer = Updates.signer(getPackageManager().getPackageArchiveInfo(f.getPath(), 64)); if (!signer.isEmpty()) ed.putString("sig_" + id, signer);
        ed.apply();
      }
      installing = app == null ? null : new String[]{id, p.packageName};
      prog.put(id, 101); tick(true); installDone = false; installFile = f; confirm = null;
      int sid = install(f); awaitInstall(id, sid);
    } finally { if (bad) f.delete(); if (cancelled.contains(id)) part.delete(); ((android.app.NotificationManager) getSystemService(NOTIFICATION_SERVICE)).cancel(2); }
  }
  /** Continues a partial file where it stopped, with three tries. */
  void download(String id, String name, String url, File part) throws Exception {
    for (int attempt = 1; ; attempt++) try {
      long have = part.length();
      HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection(); c.setConnectTimeout(15000); c.setReadTimeout(30000);
      if (have > 0) c.setRequestProperty("Range", "bytes=" + have + "-");
      int code = c.getResponseCode();
      if (code == 416) { part.delete(); throw new IOException("restarting"); }
      if (code != 200 && code != 206) throw new Exception("server said " + code);
      if (code == 200) have = 0;
      long len = c.getContentLength(), total = len + have, got = have; int shownPct = -5;
      if (len > 0 && getCacheDir().getUsableSpace() < total * 2) throw new Exception("not enough free space");
      try (InputStream in = c.getInputStream(); OutputStream o = new FileOutputStream(part, code == 206)) {
        byte[] b = new byte[65536]; prog.put(id, 0); tick(true);
        for (int r; (r = in.read(b)) > 0; ) {
          if (cancelled.contains(id)) throw new Exception("cancelled");
          o.write(b, 0, r); got += r; if (len <= 0) continue;
          int pct = (int) (got * 100 / total); prog.put(id, pct); tick(false);
          if (pct >= shownPct + 5) { shownPct = pct; Updates.note(this, 2, name, "Downloading", pct); }
        }
      }
      if (len > 0 && got < total) throw new IOException("connection dropped");
      return;
    } catch (IOException e) { if (attempt == 3) throw e; Thread.sleep(2000); }
  }
  int install(File f) throws IOException {
    PackageInstaller pi = getPackageManager().getPackageInstaller();
    for (PackageInstaller.SessionInfo old : pi.getMySessions()) try { pi.abandonSession(old.getSessionId()); } catch (Exception e) { } // an old, forgotten install must never pop up again
    PackageInstaller.SessionParams sp = new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
    int id = pi.createSession(sp);
    session = id; lastActive = System.currentTimeMillis();
    try (PackageInstaller.Session s = pi.openSession(id)) {
      try (OutputStream o = s.openWrite("apk", 0, f.length()); InputStream in = new FileInputStream(f)) { byte[] b = new byte[65536]; for (int n; (n = in.read(b)) > 0; ) o.write(b, 0, n); s.fsync(o); }
      s.commit(PendingIntent.getActivity(this, id, new Intent(Main.this, Main.class), Build.VERSION.SDK_INT >= 31 ? 0x02000000 : 0).getIntentSender());
    }
    return id;
  }
  /**
   * Waits for Android to finish this install, and never for ever: a cancel tap ends it at once, a window that never shows
   * (or was dismissed) ends it after 20 seconds with you in the app, and ten minutes is the most it will wait.
   */
  void awaitInstall(String id, int sid) throws Exception {
    PackageInstaller pi = getPackageManager().getPackageInstaller();
    long start = System.currentTimeMillis(); boolean told = false;
    while (!installDone) {
      long now = System.currentTimeMillis();
      if (cancelled.contains(id)) { try { pi.abandonSession(sid); } catch (Exception e) { } throw new Exception("cancelled"); }
      PackageInstaller.SessionInfo si = null; try { si = pi.getSessionInfo(sid); } catch (Exception e) { }
      if (si == null) { ui.post(new Runnable() { public void run() { refreshInstalled(); } }); return; } // Android has closed the session: done, or dismissed
      if (confirm != null && !resumed && !told) { told = true; Updates.note(this, 3, "Finish installing", "Tap to continue", -1); }
      Main m = current;
      if (m != null && m.resumed && confirm == null && !si.isActive() && now - lastActive > 20000) {
        try { pi.abandonSession(sid); } catch (Exception e) { }
        throw new Exception("Android did not show its install window. Tap Get to try again");
      }
      if (now - start > 600000) { try { pi.abandonSession(sid); } catch (Exception e) { } throw new Exception("Android took too long to answer. Tap Get to try again"); }
      Thread.sleep(500);
    }
  }
  void dropInstaller(String id) { File f = installFile; if (f != null) f.delete(); if (id != null) prefs.edit().remove("dl_" + id).apply(); }
  @Override protected void onNewIntent(Intent i) {
    int want = i.getIntExtra("tab", -1);
    if (want >= 0 && want < 4) { if (sel != null) closeDetail(); showTab(want, true); i.removeExtra("tab"); }
    int st = i.getIntExtra(PackageInstaller.EXTRA_STATUS, -99), sid = i.getIntExtra(PackageInstaller.EXTRA_SESSION_ID, -1);
    if (st == -99) return;
    if (sid != session) { // an install we are no longer waiting for: never show its window again
      if (st == PackageInstaller.STATUS_PENDING_USER_ACTION) try { getPackageManager().getPackageInstaller().abandonSession(sid); } catch (Exception e) { }
      return;
    }
    if (st == PackageInstaller.STATUS_PENDING_USER_ACTION) {
      Intent go = (Intent) i.getParcelableExtra(Intent.EXTRA_INTENT); if (go == null) return;
      lastActive = System.currentTimeMillis();
      try { startActivity(go); } catch (Exception e) { confirm = go; } // shown the next time Yunoball is in front (a notification points there)
      return;
    }
    confirm = null; ((android.app.NotificationManager) getSystemService(NOTIFICATION_SERVICE)).cancel(3);
    String msg = String.valueOf(i.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)); final String[] in = installing;
    String id = in == null ? null : in[0];
    if (st == PackageInstaller.STATUS_SUCCESS) {
      if (in != null && !in[0].equals("self")) try { prefs.edit().putString("sig_" + in[0], Updates.signer(getPackageManager().getPackageInfo(in[1], 64))).apply(); } catch (Exception e) { }
      cleanApks(); say("Installed. It's yours now."); refreshInstalled();
    }
    else if (st == PackageInstaller.STATUS_FAILURE_ABORTED) say("Cancelled. The download is kept, so you can try again.");
    else if (st == PackageInstaller.STATUS_FAILURE_BLOCKED) say("Your phone blocked this install (" + msg + "). Check Play Protect or your security settings, then try again.");
    else if (st == PackageInstaller.STATUS_FAILURE_STORAGE) say("Not enough storage. Free some space and tap Get again; the download is kept.");
    else if (st == PackageInstaller.STATUS_FAILURE_INCOMPATIBLE) { dropInstaller(id); say("This build does not work on your phone (" + msg + "). It was deleted."); }
    else if (st == PackageInstaller.STATUS_FAILURE_INVALID) { dropInstaller(id); say("The file was damaged, so it was deleted. Tap Get to download it again."); }
    else if (st == PackageInstaller.STATUS_FAILURE_CONFLICT) {
      dropInstaller(id);
      AlertDialog.Builder b = new AlertDialog.Builder(this).setTitle("Can't replace the installed copy")
          .setMessage("Android says the installed app was signed by someone else, or is newer than this download. To switch to this one, uninstall the current copy first. Its data will be removed.")
          .setNegativeButton("Keep it", null);
      if (in != null && !in[0].equals("self")) b.setPositiveButton("Uninstall it", new DialogInterface.OnClickListener() { public void onClick(DialogInterface d, int w) { try { startActivity(new Intent(Intent.ACTION_DELETE, Uri.parse("package:" + in[1]))); } catch (Exception e) { toast("Can't uninstall from here."); } } });
      b.show();
    }
    else say("Install failed: " + msg);
    installDone = true;
  }
  void say(String s) { Snack.show(this, s); }
  /** Installers kept after a cancelled or failed install, and half-finished downloads. */
  long downloadsSize() { long n = 0; File[] g = getCacheDir().listFiles(); if (g != null) for (File x : g) if (x.getName().endsWith(".apk") || x.getName().endsWith(".part")) n += x.length(); return n; }
  long deleteDownloads() {
    long n = 0; File[] g = getCacheDir().listFiles();
    if (g != null) for (File x : g) if (x.getName().endsWith(".apk") || x.getName().endsWith(".part")) { n += x.length(); x.delete(); }
    SharedPreferences.Editor ed = prefs.edit(); for (String k : new ArrayList<>(prefs.getAll().keySet())) if (k.startsWith("dl_")) ed.remove(k); ed.apply();
    return n;
  }
  /** Leftovers don't pile up: kept installers go after three days, half downloads after one. */
  void purgeOld() {
    long now = System.currentTimeMillis(); File[] g = getCacheDir().listFiles(); if (g == null) return;
    for (File x : g) { String n = x.getName(); if (n.endsWith(".apk") && now - x.lastModified() > 3 * 86400000L || n.endsWith(".part") && now - x.lastModified() > 86400000L) x.delete(); }
  }
  /** Removes saved installers once that version is on the phone. */
  void cleanApks() {
    for (String k : new ArrayList<>(prefs.getAll().keySet())) if (k.startsWith("dl_")) {
      String path = prefs.getString(k, ""); PackageInfo a = getPackageManager().getPackageArchiveInfo(path, 0);
      try { if (a != null && getPackageManager().getPackageInfo(a.packageName, 0).versionCode < a.versionCode) continue; } catch (Exception e) { continue; }
      new File(path).delete(); prefs.edit().remove(k).apply();
    }
  }
  void selfUpdate(final boolean manual) {
    if (!manual && (!prefs.getBoolean("autocheck", true) || System.currentTimeMillis() - prefs.getLong("selfchk", 0) < 1800000L)) return; // at most every 30 minutes
    if (prog.containsKey("self")) return;
    prefs.edit().putLong("selfchk", System.currentTimeMillis()).apply();
    bg.execute(new Runnable() {
      public void run() {
        try {
          JSONObject r = null; JSONArray as = null;
          try { String tag = Sources.webTag(REPO); r = new JSONObject().put("tag_name", Uri.decode(tag)); as = Sources.webAssets(REPO, tag); } // no rate limit
          catch (Exception e) { r = new JSONObject(fetch("https://api.github.com/repos/" + REPO + "/releases/latest")); as = r.getJSONArray("assets"); }
          if (!newer(r.getString("tag_name"), getPackageManager().getPackageInfo(getPackageName(), 0).versionName)) { if (manual) toast("Yunoball is up to date."); return; }
          JSONObject apk = null;
          for (int i = 0; as != null && i < as.length(); i++) if (as.getJSONObject(i).getString("name").endsWith(".apk")) { apk = as.getJSONObject(i); break; }
          if (apk == null) return; final JSONObject a = apk; final String tag = r.optString("tag_name");
          if (!manual && tag.equals(prefs.getString("self_no", "")) && System.currentTimeMillis() - prefs.getLong("self_no_t", 0) < 86400000L) return; // "Not now" lasts a day
          ui.post(new Runnable() { public void run() { askSelfUpdate(tag, a); } });
        } catch (Exception e) { if (manual) toast("Could not check."); }
      }
    });
  }

  AlertDialog selfAsk;
  /** Yunoball never updates itself without a yes. */
  void askSelfUpdate(final String tag, final JSONObject a) {
    if (!resumed || isFinishing() || prog.containsKey("self") || selfAsk != null && selfAsk.isShowing()) return;
    selfAsk = new AlertDialog.Builder(this, dark ? R.style.DlgDark : R.style.DlgLight).setTitle("Update Yunoball?")
        .setMessage("Version " + tag.replaceFirst("^[vV]", "") + " is available. Nothing is downloaded unless you choose Update.")
        .setPositiveButton("Update", new DialogInterface.OnClickListener() { public void onClick(DialogInterface d, int w) {
          if (!canInstall()) { permissionDialog("self", "updates to Yunoball itself"); return; }
          startSelfUpdate(a); } })
        .setNegativeButton("Not now", new DialogInterface.OnClickListener() { public void onClick(DialogInterface d, int w) {
          prefs.edit().putString("self_no", tag).putLong("self_no_t", System.currentTimeMillis()).apply(); } })
        .show();
  }
  /** Downloads and installs the update, with a progress window that has a Cancel button. */
  void startSelfUpdate(final JSONObject a) {
    if (prog.containsKey("self")) return;
    cancelled.remove("self"); prog.put("self", -1);
    final AlertDialog box = new AlertDialog.Builder(this, dark ? R.style.DlgDark : R.style.DlgLight).setTitle("Updating Yunoball")
        .setMessage("Waiting to download\u2026").setCancelable(false)
        .setNegativeButton("Cancel", new DialogInterface.OnClickListener() { public void onClick(DialogInterface d, int w) { cancelled.add("self"); toast("Cancelling\u2026"); } })
        .show();
    ui.post(new Runnable() { public void run() {
      if (!box.isShowing()) return;
      Integer p = prog.get("self");
      if (p == null || isFinishing()) { box.dismiss(); return; }
      box.setMessage(p < 0 ? "Waiting to download\u2026" : p > 100 ? "Installing\u2026" : "Downloading  " + p + "%");
      ui.postDelayed(this, 300);
    } });
    dlx.execute(new Runnable() { public void run() {
      try {
        if (cancelled.contains("self")) throw new Exception("cancelled");
        pipeline("self", "Yunoball", a.optString("browser_download_url"), a.optString("digest").replace("sha256:", ""), null);
      } catch (Exception e) { if ("cancelled".equals(e.getMessage())) toast("Update cancelled."); else toast("Yunoball update failed: " + e.getMessage()); }
      finally { prog.remove("self"); cancelled.remove("self"); }
    } });
  }

  // ---------- helpers ----------
  void openApp(JSONObject a) {
    Intent i = getPackageManager().getLaunchIntentForPackage(pkg(a)); if (i == null) i = getPackageManager().getLeanbackLaunchIntentForPackage(pkg(a));
    try { if (i != null) startActivity(i); else toast("Can't open that one."); } catch (Exception e) { toast("Can't open that one."); }
  }
  void uninstall(JSONObject a) { try { startActivity(new Intent(Intent.ACTION_DELETE, Uri.parse("package:" + pkg(a)))); } catch (Exception e) { toast("Can't uninstall from here."); } }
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
