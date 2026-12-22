package app.yunoball;

import android.content.Context;
import android.graphics.*;
import java.util.List;

/**
 * Draws the Live widget. The whole widget is one picture painted at the exact size the launcher gives it, so it never
 * stretches or squeezes. Everything is in dp. Flat Material surfaces, big type, slim rounded bars; a download is
 * the same wave line the app uses.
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
  /** One colour set. a = accent, b = a soft accent, tile = quiet panels. */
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
    wdp = Math.max(110, wdp); hdp = Math.max(100, hdp);
    float u = Math.min(ctx.getResources().getDisplayMetrics().density, 900f / wdp);
    Bitmap b = Bitmap.createBitmap(Math.max(1, Math.round(wdp * u)), Math.max(1, Math.round(hdp * u)), Bitmap.Config.ARGB_8888);
    Canvas cv = new Canvas(b); cv.scale(u, u);
    new Art(cv, wdp, hdp, look).draw(ctx, s);
    return b;
  }

  private void draw(Context ctx, State s) {
    c.save(); c.clipPath(round(0, 0, W, H, 28));
    p.setStyle(Paint.Style.FILL); p.setColor(k.bg); c.drawRect(0, 0, W, H, p);
    if (s.kind == State.DOWNLOAD) download(s);
    else if (s.kind == State.UPDATES) updates(ctx, s);
    else idle(s);
    c.restore();
  }

  // ---------------------------------------------------------------- download
  private void download(State s) {
    float phase = (System.currentTimeMillis() % 2400) / 2400f, level = s.waiting ? 0 : s.frac;
    String pct = s.waiting ? "…" : Math.round(s.frac * 100) + "%";
    if (W < 200) {
      text(pct, W / 2, H * .42f, Math.min(W, H) * .28f, bagel, k.fg, Paint.Align.CENTER, W - 24);
      waveLine(18, H >= 130 ? H - 46 : H - 22, W - 36, level, phase);
      if (H >= 130) text(s.name, W / 2, H - 22, 13, bold, k.dim, Paint.Align.CENTER, W - 24);
    } else {
      float size = Math.max(26, Math.min(56, H * .28f));
      text(s.name, 20, H < 140 ? 24 : 30, 18, extra, k.fg, Paint.Align.LEFT, W - 40);
      text(s.line + (s.others > 0 ? "  ·  +" + s.others : ""), 20, H < 140 ? 46 : 54, 12.5f, medium, k.dim, Paint.Align.LEFT, W - 40);
      if (H < 140) { waveLine(20, H - 28, W - 40 - 62, level, phase); text(pct, W - 20, H - 28, 22, bagel, k.fg, Paint.Align.RIGHT, 56); }
      else { text(pct, 20, H - 46 - size * .5f, size, bagel, k.fg, Paint.Align.LEFT, W - 40); waveLine(20, H - 28, W - 40, level, phase); }
    }
  }

  // ---------------------------------------------------------------- updates
  private void updates(Context ctx, State s) {
    boolean wide = W >= 200, tall = H >= 190;
    String apps = s.count == 1 ? "app to update" : "apps to update";
    if (!wide) {
      float size = Math.min(W, H) * .42f;
      text(String.valueOf(s.count), W / 2, H * .44f, size, bagel, k.fg, Paint.Align.CENTER, W - 24);
      text(s.count == 1 ? "update" : "updates", W / 2, H - 22, 13, extra, k.fg, Paint.Align.CENTER, W - 24);
      return;
    }
    float head = tall ? 44 : H / 2 - (H >= 130 ? 10 : 0), size = tall ? 44 : Math.min(56, H * .42f);
    String n = String.valueOf(s.count);
    p.setTypeface(bagel); p.setTextSize(size); float nw = Math.min(W * .34f, p.measureText(n));
    text(n, 20, head, size, bagel, k.fg, Paint.Align.LEFT, W * .34f);
    float x = 20 + nw + 14, room = W - x - 66;
    text(apps, x, head - 10, 17, extra, k.fg, Paint.Align.LEFT, room);
    text("Tap to review", x, head + 12, 12.5f, medium, k.dim, Paint.Align.LEFT, room);
    p.setStyle(Paint.Style.FILL); p.setColor(k.a); c.drawPath(cookie(W - 38, head, 23, 9, .07f, 0), p);
    arrowUp(W - 38, head, 8, k.onA);
    if (tall) {
      float y = 82;
      for (int i = 0; i < s.names.length && y + 38 <= H - 12; i++, y += 44) {
        p.setStyle(Paint.Style.FILL); p.setColor(k.tile); c.drawRoundRect(new RectF(14, y, W - 14, y + 38), 19, 19, p);
        c.drawBitmap(Widgets.icon(ctx, s.keys[i], s.names[i], 56), null, new RectF(22, y + 6, 48, y + 32), p);
        text(s.names[i], 58, y + 19, 14, bold, k.fg, Paint.Align.LEFT, W - 86);
      }
    } else if (H >= 130) {
      float y = H - 22, ix = 20;
      for (int i = 0; i < s.names.length; i++, ix += 30) c.drawBitmap(Widgets.icon(ctx, s.keys[i], s.names[i], 56), null, new RectF(ix, y - 12, ix + 24, y + 12), p);
      if (s.count > s.names.length) text("+" + (s.count - s.names.length), ix + 4, y, 13, extra, k.fg, Paint.Align.LEFT, 60);
    }
  }

  // ---------------------------------------------------------------- idle: how the phone is doing
  private void idle(State s) {
    float pad = 10, gap = 8;
    String bat = s.charging ? "Charging" : "Battery";
    String batSub = s.tempC >= 0 ? Math.round(s.tempC) + "°C" : "";
    float level = s.battery < 0 ? 0 : s.battery / 100f;
    String batVal = s.battery < 0 ? "–" : s.battery + "%";
    if (W < 200 && H < 220) { // one tile is the whole widget
      tile(0, 0, W, H, 28, level, bat, batVal, batSub);
    } else if (W < 200) {
      float th = (H - 2 * pad - 2 * gap) / 3;
      tile(pad, pad, W - 2 * pad, th, 20, level, bat, batVal, "");
      tile(pad, pad + th + gap, W - 2 * pad, th, 20, s.ram / 100f, "Memory", s.ram + "%", "");
      tile(pad, pad + 2 * (th + gap), W - 2 * pad, th, 20, s.disk / 100f, "Storage", s.disk + "%", "");
    } else if (H < 190) {
      int cols = W >= 340 ? 4 : 3; float tw = (W - 2 * pad - (cols - 1) * gap) / cols, th = H - 2 * pad;
      tile(pad, pad, tw, th, 20, level, bat, batVal, batSub);
      tile(pad + tw + gap, pad, tw, th, 20, s.ram / 100f, "Memory", s.ram + "%", s.ramSub);
      tile(pad + 2 * (tw + gap), pad, tw, th, 20, s.disk / 100f, "Storage", s.disk + "%", s.diskSub);
      if (cols == 4) tile(pad + 3 * (tw + gap), pad, tw, th, 20, -1, "Uptime", s.uptime, "");
    } else {
      float tw = (W - 2 * pad - gap) / 2, th = (H - 2 * pad - gap) / 2;
      tile(pad, pad, tw, th, 22, level, bat, batVal, batSub);
      tile(pad + tw + gap, pad, tw, th, 22, s.ram / 100f, "Memory", s.ram + "%", s.ramSub);
      tile(pad, pad + th + gap, tw, th, 22, s.disk / 100f, "Storage", s.disk + "%", s.diskSub);
      tile(pad + tw + gap, pad + th + gap, tw, th, 22, -1, "Uptime", s.uptime, "since restart");
    }
  }
  /** A flat panel: name on top, the number, and a slim bar. level < 0 means there is nothing to measure. */
  private void tile(float x, float y, float w, float h, float r, float level, String label, String value, String sub) {
    p.setStyle(Paint.Style.FILL); p.setColor(k.tile); c.drawRoundRect(new RectF(x, y, x + w, y + h), r, r, p);
    float in = Math.max(10, Math.min(16, w * .12f)), size = Math.max(16, Math.min(Math.min(h * .27f, w * .28f), 48));
    boolean showSub = !sub.isEmpty() && h >= 96;
    text(label, x + in, y + in + 6, 12.5f, bold, k.dim, Paint.Align.LEFT, w - 2 * in);
    float bar = y + h - in - 3, by = bar - 3 - size * .5f - (showSub ? 18 : 6);
    text(value, x + in, by, size, bagel, k.fg, Paint.Align.LEFT, w - 2 * in);
    if (showSub) text(sub, x + in, bar - 14, 11, medium, k.dim, Paint.Align.LEFT, w - 2 * in);
    if (level >= 0) bar(x + in, bar, w - 2 * in, level);
  }

  // ---------------------------------------------------------------- shapes
  private static Path round(float x, float y, float w, float h, float r) {
    Path path = new Path(); path.addRoundRect(new RectF(x, y, x + w, y + h), r, r, Path.Direction.CW); return path;
  }
  private void line(float x1, float x2, float y, int color) {
    p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(6); p.setColor(color); c.drawLine(x1, y, x2, y, p); p.setStyle(Paint.Style.FILL);
  }
  /** A rounded progress bar. */
  private void bar(float x, float y, float w, float level) {
    line(x + 3, x + w - 3, y, alpha(k.fg, .12f));
    if (level > 0) line(x + 3, x + 3 + (w - 6) * Math.min(1, level), y, k.a);
  }
  /** The app's download line: the finished part waves, the rest is a flat track. */
  private void waveLine(float x, float y, float w, float level, float phase) {
    float start = x + 3, end = start + (w - 6) * Math.max(0, Math.min(1, level));
    if (end + 9 < x + w - 3) line(level > 0 ? end + 9 : start, x + w - 3, y, alpha(k.fg, .12f));
    if (level <= 0) return;
    Path path = new Path(); path.moveTo(start, y + 4 * (float) Math.sin(-phase * 2 * Math.PI));
    for (float at = start; at < end; ) { at = Math.min(end, at + 2); path.lineTo(at, y + 4 * (float) Math.sin(((at - start) / 28 - phase) * 2 * Math.PI)); }
    p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(5); p.setColor(k.a); c.drawPath(path, p); p.setStyle(Paint.Style.FILL);
  }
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
  private void arrowUp(float cx, float cy, float s, int color) {
    p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(Math.max(3, s * .36f)); p.setColor(color);
    c.drawLine(cx, cy + s, cx, cy - s, p);
    Path h = new Path(); h.moveTo(cx - s * .85f, cy - s * .15f); h.lineTo(cx, cy - s); h.lineTo(cx + s * .85f, cy - s * .15f); c.drawPath(h, p);
    p.setStyle(Paint.Style.FILL);
  }
  /** A small rounded label ending at (right, middle cy). */
  private void pill(String s, float right, float cy) {
    p.setTypeface(bold); p.setTextSize(12); float w = p.measureText(s) + 20;
    p.setStyle(Paint.Style.FILL); p.setColor(k.tile); c.drawRoundRect(new RectF(right - w, cy - 13, right, cy + 13), 13, 13, p);
    text(s, right - w / 2, cy, 12, bold, k.fg, Paint.Align.CENTER, w - 12);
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
  private static int alpha(int color, float a) { return (color & 0x00FFFFFF) | ((int) (255 * a) << 24); }
}
