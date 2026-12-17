package app.yunoball;

import android.content.Context;
import android.graphics.*;
import java.util.List;

/**
 * Draws the Live widget. The whole widget is one picture painted at the exact size the launcher gives it, so it never
 * stretches or squeezes. Everything is in dp. Shapes and type follow Material 3 Expressive: big soft containers,
 * scalloped "cookie" shapes, wavy progress, and bold display numbers.
 */
final class Art {
  /** What the widget is about right now. */
  static final class State {
    static final int IDLE = 0, DOWNLOAD = 1, UPDATES = 2;
    int kind;
    // download
    String name = "", line = ""; float frac; boolean waiting; int others;
    // updates
    int count; String[] names = new String[0], keys = new String[0];
    // idle
    int battery = -1; boolean charging; float tempC = -1; int ram, disk; String ramSub = "", diskSub = "", uptime = "";
    String describe() {
      if (kind == DOWNLOAD) return name + ", " + Math.round(frac * 100) + " percent. " + line;
      if (kind == UPDATES) return count + (count == 1 ? " app needs an update" : " apps need an update");
      return "Battery " + battery + " percent, memory " + ram + " percent used, storage " + disk + " percent used";
    }
  }
  /** One colour set. a = the main shape, b = the second shape, tile = quiet panels. */
  static final class Look { int bg, fg, dim, a, onA, b, tile; }

  private static Typeface bagel, bold, extra, medium;
  private static void fonts(Context c) {
    if (bagel != null) return;
    try {
      bagel = Typeface.createFromAsset(c.getAssets(), "fonts/bagel.ttf"); bold = Typeface.createFromAsset(c.getAssets(), "fonts/jakarta-bold.ttf");
      extra = Typeface.createFromAsset(c.getAssets(), "fonts/jakarta-extrabold.ttf"); medium = Typeface.createFromAsset(c.getAssets(), "fonts/jakarta-medium.ttf");
    } catch (Throwable e) { bagel = Typeface.DEFAULT_BOLD; bold = Typeface.DEFAULT_BOLD; extra = Typeface.DEFAULT_BOLD; medium = Typeface.DEFAULT; }
  }

  private final Canvas c; private final float W, H; private final Look k; private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
  private Art(Canvas c, float w, float h, Look k) { this.c = c; W = w; H = h; this.k = k; p.setStrokeCap(Paint.Cap.ROUND); p.setStrokeJoin(Paint.Join.ROUND); }

  /** Paints one widget of wdp x hdp (dp) and returns the picture. */
  static Bitmap render(Context ctx, float wdp, float hdp, Look look, State s) {
    fonts(ctx);
    wdp = Math.max(110, wdp); hdp = Math.max(110, hdp);
    float u = Math.min(ctx.getResources().getDisplayMetrics().density, 900f / wdp);
    Bitmap b = Bitmap.createBitmap(Math.max(1, Math.round(wdp * u)), Math.max(1, Math.round(hdp * u)), Bitmap.Config.ARGB_8888);
    Canvas cv = new Canvas(b); cv.scale(u, u);
    new Art(cv, wdp, hdp, look).draw(ctx, s);
    return b;
  }

  private void draw(Context ctx, State s) {
    Path box = new Path(); box.addRoundRect(new RectF(0, 0, W, H), 28, 28, Path.Direction.CW);
    c.save(); c.clipPath(box);
    p.setStyle(Paint.Style.FILL); p.setColor(k.bg); c.drawRect(0, 0, W, H, p);
    // a big soft shape peeking in from the corner gives every state some life
    p.setColor(alpha(k.b, .55f)); c.drawPath(cookie(W - 8, H * .08f, Math.min(H, W) * .62f, 8, .07f, 14), p);
    boolean wide = W >= 200, tall = H >= 190;
    if (s.kind == State.DOWNLOAD) { if (wide) downloadWide(s); else downloadSmall(s); }
    else if (s.kind == State.UPDATES) { if (wide) updatesWide(ctx, s, tall); else updatesSmall(s); }
    else { if (wide && tall) idleGrid(s); else if (wide) idleRow(s); else idleSmall(s); }
    c.restore();
  }

  // ---------------------------------------------------------------- download
  private void downloadSmall(State s) {
    float R = Math.min(W - 36, H - (H >= 135 ? 62 : 36)) / 2f, cx = W / 2f, cy = H >= 135 ? 16 + R : H / 2f;
    wavyRing(cx, cy, R, s.frac, 9);
    text(s.waiting ? "…" : Math.round(s.frac * 100) + "%", cx, cy, R * .62f, Art.bagel, k.fg, Paint.Align.CENTER, R * 1.5f);
    if (H >= 135) text(s.name, cx, H - 20, 12.5f, bold, k.dim, Paint.Align.CENTER, W - 28);
  }
  private void downloadWide(State s) {
    float size = Math.min(H - 28, 96), cx = 16 + size / 2f, cy = H / 2f;
    p.setStyle(Paint.Style.FILL); p.setColor(k.a); c.drawPath(cookie(cx, cy, size / 2f, 9, .06f, 4), p);
    text(s.waiting ? "…" : Math.round(s.frac * 100) + "%", cx, cy, size * .3f, bagel, k.onA, Paint.Align.CENTER, size * .72f);
    float x = 16 + size + 18, w = W - x - 18;
    text(s.name, x, cy - Math.min(24, H * .2f), 19, extra, k.fg, Paint.Align.LEFT, w);
    wavyBar(x, cy + 2, w, s.frac, 9);
    text(s.line + (s.others > 0 ? "  ·  +" + s.others : ""), x, cy + Math.min(26, H * .22f), 12.5f, medium, k.dim, Paint.Align.LEFT, w);
  }

  // ---------------------------------------------------------------- updates
  private void updatesSmall(State s) {
    float size = Math.min(W - 40, H - (H >= 135 ? 56 : 28)), cx = W / 2f, cy = 14 + size / 2f - (H >= 135 ? 0 : -(H - 28 - size) / 2f);
    if (H < 135) cy = H / 2f;
    p.setStyle(Paint.Style.FILL); p.setColor(k.a); c.drawPath(cookie(cx, cy, size / 2f, 9, .06f, 4), p);
    text(String.valueOf(s.count), cx, cy, size * .46f, bagel, k.onA, Paint.Align.CENTER, size * .8f);
    if (H >= 135) text(s.count == 1 ? "app to update" : "apps to update", cx, H - 20, 12.5f, bold, k.fg, Paint.Align.CENTER, W - 24);
  }
  private void updatesWide(Context ctx, State s, boolean tall) {
    float size = Math.min(tall ? 84 : H - 28, 96), cx = 16 + size / 2f, cy = tall ? 16 + size / 2f : H / 2f;
    p.setStyle(Paint.Style.FILL); p.setColor(k.a); c.drawPath(cookie(cx, cy, size / 2f, 9, .06f, 4), p);
    arrowUp(cx, cy, size * .26f, k.onA);
    float x = 16 + size + 18, w = W - x - 62;
    text(s.count == 1 ? "1 app" : s.count + " apps", x, cy - 12, 27, bagel, k.fg, Paint.Align.LEFT, w);
    text(s.count == 1 ? "needs an update" : "need an update", x, cy + 15, 14.5f, bold, k.dim, Paint.Align.LEFT, w);
    if (!tall && s.names.length > 0 && H >= 130) text(join(s.names, 3, s.count), x, cy + 38, 12, medium, k.dim, Paint.Align.LEFT, w);
    // a quiet chevron says "tap me" without being a button
    p.setColor(k.b); c.drawCircle(W - 34, cy, 18, p);
    p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(3); p.setColor(k.fg);
    Path ch = new Path(); ch.moveTo(W - 38, cy - 7); ch.lineTo(W - 30, cy); ch.lineTo(W - 38, cy + 7); c.drawPath(ch, p); p.setStyle(Paint.Style.FILL);
    if (tall) {
      float y = 16 + size + 16;
      for (int i = 0; i < Math.min(3, s.names.length) && y + 30 <= H - 10; i++, y += 36) {
        p.setColor(k.tile); c.drawRoundRect(new RectF(16, y, W - 16, y + 30), 15, 15, p);
        Bitmap ic = Widgets.icon(ctx, s.keys[i], s.names[i], 48);
        c.drawBitmap(ic, null, new RectF(22, y + 4, 44, y + 26), p);
        text(s.names[i], 54, y + 15, 13.5f, bold, k.fg, Paint.Align.LEFT, W - 80);
      }
    }
  }

  // ---------------------------------------------------------------- idle: how the phone is doing
  private void idleSmall(State s) {
    float R = Math.min(W - 36, H - (H >= 135 ? 62 : 36)) / 2f, cx = W / 2f, cy = H >= 135 ? 16 + R : H / 2f;
    ring(cx, cy, R, s.battery < 0 ? 0 : s.battery / 100f, 9, k.a);
    text(s.battery < 0 ? "–" : s.battery + "%", cx, cy, R * .6f, bagel, k.fg, Paint.Align.CENTER, R * 1.5f);
    if (H >= 135) text(s.charging ? "Charging" : "Battery", cx, H - 20, 12.5f, bold, k.dim, Paint.Align.CENTER, W - 28);
  }
  private void idleRow(State s) {
    float pad = 12, gap = 8, tw = (W - 2 * pad - 2 * gap) / 3f, th = H - 2 * pad;
    tile(pad, pad, tw, th, s.battery < 0 ? 0 : s.battery, s.charging ? "Charging" : "Battery", "", k.a, false);
    tile(pad + tw + gap, pad, tw, th, s.ram, "Memory", "", k.b == k.bg ? k.a : k.fg, false);
    tile(pad + 2 * (tw + gap), pad, tw, th, s.disk, "Storage", "", k.a, false);
  }
  private void idleGrid(State s) {
    float pad = 12, gap = 8, tw = (W - 2 * pad - gap) / 2f, th = (H - 2 * pad - gap) / 2f;
    tile(pad, pad, tw, th, s.battery < 0 ? 0 : s.battery, s.charging ? "Charging" : "Battery", s.tempC >= 0 ? Math.round(s.tempC) + "° " + (s.tempC >= 40 ? "warm" : "cool") : "", k.a, true);
    tile(pad + tw + gap, pad, tw, th, s.ram, "Memory", s.ramSub, k.fg, true);
    tile(pad, pad + th + gap, tw, th, s.disk, "Storage", s.diskSub, k.fg, true);
    tile(pad + tw + gap, pad + th + gap, tw, th, -1, "Uptime", s.uptime, k.a, true);
  }
  /** One stat panel. pct < 0 shows the sub text as the value instead of a ring. */
  private void tile(float x, float y, float w, float h, int pct, String label, String sub, int ring, boolean horizontal) {
    p.setStyle(Paint.Style.FILL); p.setColor(k.tile); c.drawRoundRect(new RectF(x, y, x + w, y + h), 22, 22, p);
    if (horizontal && w > h * 1.25f) {
      float d = Math.min(h - 20, 58), cx = x + 12 + d / 2f, cy = y + h / 2f;
      if (pct >= 0) { ring(cx, cy, d / 2f - 4, pct / 100f, 6, ring); text(pct + "%", cx, cy, d * .23f, bagel, k.fg, Paint.Align.CENTER, d * .6f); }
      else { p.setColor(k.b); c.drawPath(cookie(cx, cy, d / 2f - 2, 8, .07f, 3), p); text(sub.isEmpty() ? "–" : sub.split(" ")[0], cx, cy, d * .24f, bagel, k.fg, Paint.Align.CENTER, d * .8f); }
      float tx = x + 12 + d + 12, tw = w - (tx - x) - 10;
      text(label, tx, cy - (sub.isEmpty() || pct < 0 ? 0 : 9), 15, extra, k.fg, Paint.Align.LEFT, tw);
      if (!sub.isEmpty() && pct >= 0) text(sub, tx, cy + 11, 12, medium, k.dim, Paint.Align.LEFT, tw);
      else if (pct < 0 && sub.contains(" ")) text(sub.substring(sub.indexOf(' ') + 1), tx, cy + 15, 12, medium, k.dim, Paint.Align.LEFT, tw);
      return;
    }
    float d = Math.min(w - 18, h - 34), cx = x + w / 2f, cy = y + 8 + d / 2f;
    ring(cx, cy, d / 2f - 4, pct / 100f, 5.5f, ring);
    text(pct + "%", cx, cy, d * .23f, bagel, k.fg, Paint.Align.CENTER, d * .6f);
    text(label, cx, y + h - 13, 11.5f, bold, k.dim, Paint.Align.CENTER, w - 10);
  }

  // ---------------------------------------------------------------- shapes
  /** A scalloped circle with n soft bumps: the "cookie". */
  static Path cookie(float cx, float cy, float R, int n, float amp, float rot) {
    Path path = new Path();
    for (int i = 0; i <= 180; i++) {
      double t = Math.toRadians(i * 2.0 + rot), r = R * (1 - amp + amp * Math.cos(n * t));
      float x = (float) (cx + r * Math.cos(t)), y = (float) (cy + r * Math.sin(t));
      if (i == 0) path.moveTo(x, y); else path.lineTo(x, y);
    }
    path.close(); return path;
  }
  private void ring(float cx, float cy, float R, float f, float stroke, int color) {
    p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(stroke); p.setColor(k.b); c.drawCircle(cx, cy, R, p);
    if (f > 0) { p.setColor(color); c.drawArc(new RectF(cx - R, cy - R, cx + R, cy + R), -90, 360f * Math.min(1f, f), false, p); }
    p.setStyle(Paint.Style.FILL);
  }
  /** Progress as a ring whose finished part gently waves. */
  private void wavyRing(float cx, float cy, float R, float f, float stroke) {
    p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(stroke); p.setColor(k.b); c.drawCircle(cx, cy, R, p);
    if (f > 0) {
      Path a = new Path(); float sweep = 360f * Math.min(1f, f); int steps = Math.max(2, (int) sweep);
      for (int i = 0; i <= steps; i++) {
        double ang = Math.toRadians(-90 + sweep * i / steps), r = R + 2.2 * Math.sin(Math.toRadians(-90 + sweep * i / steps) * 14);
        float x = (float) (cx + r * Math.cos(ang)), y = (float) (cy + r * Math.sin(ang));
        if (i == 0) a.moveTo(x, y); else a.lineTo(x, y);
      }
      p.setColor(k.a); c.drawPath(a, p);
    }
    p.setStyle(Paint.Style.FILL);
  }
  /** Linear progress: the finished part waves, the rest is a calm line ending in a dot. */
  private void wavyBar(float x, float y, float w, float f, float stroke) {
    float done = Math.max(0, Math.min(1, f)) * (w - stroke), end = x + stroke / 2f + done;
    p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(stroke);
    p.setColor(k.b); c.drawLine(Math.min(x + w - stroke / 2f, end + 8), y, x + w - stroke / 2f, y, p);
    if (done > 0) {
      Path a = new Path(); a.moveTo(x + stroke / 2f, y);
      for (float px = 0; px <= done; px += 2) a.lineTo(x + stroke / 2f + px, y + 2.2f * (float) Math.sin(px / 3.6f));
      p.setColor(k.a); c.drawPath(a, p);
    }
    p.setStyle(Paint.Style.FILL); p.setColor(k.a); c.drawCircle(x + w - stroke / 2f, y, 2.5f, p);
  }
  private void arrowUp(float cx, float cy, float s, int color) {
    p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(Math.max(4, s * .34f)); p.setColor(color);
    c.drawLine(cx, cy + s, cx, cy - s, p);
    Path h = new Path(); h.moveTo(cx - s * .85f, cy - s * .15f); h.lineTo(cx, cy - s); h.lineTo(cx + s * .85f, cy - s * .15f); c.drawPath(h, p);
    p.setStyle(Paint.Style.FILL);
  }

  // ---------------------------------------------------------------- text
  /** Draws s with its vertical middle at cy, shrinking until it fits maxW. */
  private void text(String s, float x, float cy, float size, Typeface tf, int color, Paint.Align al, float maxW) {
    if (s == null || s.isEmpty()) return;
    p.setStyle(Paint.Style.FILL); p.setTypeface(tf); p.setColor(color); p.setTextAlign(al); p.setTextSize(size);
    float need = p.measureText(s);
    if (need > maxW && maxW > 0) { p.setTextSize(Math.max(8, size * maxW / need)); if (p.measureText(s) > maxW) s = TextUtilsEllipsize(s, maxW); }
    c.drawText(s, x, cy - (p.ascent() + p.descent()) / 2f, p);
  }
  private String TextUtilsEllipsize(String s, float maxW) {
    int n = s.length(); while (n > 1 && p.measureText(s, 0, n) + p.measureText("…") > maxW) n--;
    return s.substring(0, n) + "…";
  }
  private static String join(String[] a, int max, int total) {
    StringBuilder b = new StringBuilder(); for (int i = 0; i < Math.min(max, a.length); i++) { if (i > 0) b.append(", "); b.append(a[i]); }
    if (total > max) b.append(" +").append(total - max); return b.toString();
  }
  private static int alpha(int color, float a) { return (color & 0x00FFFFFF) | ((int) (255 * a) << 24); }
}
