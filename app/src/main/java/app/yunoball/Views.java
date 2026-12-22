package app.yunoball;

import android.animation.ValueAnimator;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import org.json.JSONObject;

/** App icon / screenshot. Icons are rounded squares (Material "large" shape); screenshots use a fixed corner radius. */
class Pic extends View {
  static final int ICON = 0, COVER = 1;
  final Main m; final int mode; final float cornerDp; final boolean auto;
  volatile String url = ""; String name = "";
  Runnable onBmp, onFail; Bitmap bmp; BitmapShader shader; int plate; float reveal = 1f; ValueAnimator fade;
  final Paint fillP = new Paint(Paint.ANTI_ALIAS_FLAG), bmpP = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG),
      ringP = new Paint(Paint.ANTI_ALIAS_FLAG), txtP = new Paint(Paint.ANTI_ALIAS_FLAG);
  final Path path = new Path(); final RectF rf = new RectF(), dst = new RectF(); final Matrix mx = new Matrix();
  int tileColor;
  static final int[] TILE_DARK = {0xFF262626, 0xFF2D2D2D, 0xFF343434, 0xFF202020};
  static final int[] TILE_LIGHT = {0xFFE8E8E8, 0xFFE1E1E1, 0xFFEEEEEE, 0xFFDBDBDB};

  /** auto = width follows the picture's aspect (screenshots). */
  Pic(Main m, int mode, float cornerDp, boolean auto) {
    super(m);
    this.m = m; this.mode = mode; this.cornerDp = cornerDp; this.auto = auto;
    ringP.setStyle(Paint.Style.STROKE);
    ringP.setStrokeWidth(Math.max(1f, m.dp(.5f)));
    ringP.setColor(m.dark ? 0x22FFFFFF : 0x14000000);
    txtP.setTextAlign(Paint.Align.CENTER);
    txtP.setColor(m.dim);
    txtP.setTypeface(m.tfB);
  }

  void bind(String u, String nm) {
    url = u == null ? "" : u; name = nm == null ? "" : nm;
    if (fade != null) fade.cancel();
    bmp = null; shader = null; reveal = 1f; plate = 0;
    int[] pal = m.dark ? TILE_DARK : TILE_LIGHT;
    tileColor = pal[(name.hashCode() & 0x7FFFFFFF) % pal.length];
    if (auto) requestLayout();
    invalidate();
  }

  void setBmp(Bitmap b, int plateColor, boolean animate) {
    bmp = b; plate = plateColor;
    shader = new BitmapShader(b, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
    bmpP.setShader(shader);
    fit();
    if (auto) requestLayout();
    if (animate) {
      reveal = 0f;
      if (fade != null) fade.cancel();
      fade = Fx.tween(0, 1, 220, null, new ValueAnimator.AnimatorUpdateListener() {
        @Override public void onAnimationUpdate(ValueAnimator v) { reveal = (Float) v.getAnimatedValue(); invalidate(); }
      });
    } else reveal = 1f;
    invalidate();
    if (onBmp != null) onBmp.run();
  }

  @Override protected void onMeasure(int wSpec, int hSpec) {
    int h = MeasureSpec.getSize(hSpec), w = MeasureSpec.getSize(wSpec);
    if (auto) {
      float asp = bmp != null ? (float) bmp.getWidth() / bmp.getHeight() : .5f;
      w = (int) (h * asp);
      int maxW = getResources().getDisplayMetrics().widthPixels - m.dp(40);
      if (w > maxW) { w = maxW; h = (int) (w / asp); }
    }
    setMeasuredDimension(w, h);
  }

  @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
    path.reset();
    rf.set(0, 0, w, h);
    float r = mode == ICON ? Math.min(w, h) * .27f : m.dp(cornerDp);
    path.addRoundRect(rf, r, r, Path.Direction.CW);
    fit();
  }

  void fit() {
    if (bmp == null || getWidth() == 0) return;
    float s = Math.max((float) getWidth() / bmp.getWidth(), (float) getHeight() / bmp.getHeight());
    mx.setScale(s, s);
    mx.postTranslate((getWidth() - bmp.getWidth() * s) / 2f, (getHeight() - bmp.getHeight() * s) / 2f);
    shader.setLocalMatrix(mx);
  }

  @Override protected void onDraw(Canvas c) {
    int w = getWidth(), h = getHeight();
    if (w == 0) return;
    if (bmp == null) {
      if (mode == ICON) {
        fillP.setColor(tileColor); c.drawPath(path, fillP);
        String l = name.isEmpty() ? "?" : name.substring(0, 1).toUpperCase();
        txtP.setTextSize(h * .44f);
        c.drawText(l, w / 2f, h / 2f + txtP.getTextSize() * .35f, txtP);
      } else {
        fillP.setColor(m.sch); c.drawPath(path, fillP);
      }
    } else {
      fillP.setColor(plate != 0 ? plate : (m.dark ? 0xFF1E1E1E : 0xFFFFFFFF));
      if (mode == ICON) c.drawPath(path, fillP);
      bmpP.setShader(null); bmpP.setAlpha((int) (255 * reveal));
      float k = Math.min((float) w / bmp.getWidth(), (float) h / bmp.getHeight()), bw = bmp.getWidth() * k, bh = bmp.getHeight() * k;
      c.save(); c.clipPath(path);
      dst.set((w - bw) / 2, (h - bh) / 2, (w + bw) / 2, (h + bh) / 2); c.drawBitmap(bmp, null, dst, bmpP);
      c.restore();
    }
    c.drawPath(path, ringP);
  }
}

/**
 * The install button at the end of every list row. One tap = download + install.
 * Get = tonal, Update = filled, Open = outlined. While working it becomes a liquid progress pill (tap to cancel):
 * Queued (only when another app is first), Getting (starting up), a percentage that fills smoothly, then Installing.
 * Colours and labels morph between states instead of jumping.
 */
class Action extends View {
  static final int GET = 0, UPDATE = 1, OPEN = 2, WAIT = 3, PROG = 4, INSTALLING = 5, GETTING = 6;
  final Main m; JSONObject app; int st = -1, prog;
  /** The grey line under the app name; shows size and speed while working, `idle` otherwise. */
  TextView detail; CharSequence idle = "";
  final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG), stroke = new Paint(Paint.ANTI_ALIAS_FLAG), txt = new Paint(Paint.ANTI_ALIAS_FLAG), focus = new Paint(Paint.ANTI_ALIAS_FLAG), liquid = new Paint(Paint.ANTI_ALIAS_FLAG), shine = new Paint(Paint.ANTI_ALIAS_FLAG);
  final RectF rf = new RectF(), rs = new RectF(), rb = new RectF(); final Path clip = new Path(), front = new Path(); final Drawable icStop;
  int fFill, fStroke, fTxt, tFill, tStroke, tTxt; float morph = 1, shown, target; String label = "", oldLabel = ""; ValueAnimator mv; long last;

  Action(Main m) {
    super(m);
    this.m = m;
    stroke.setStyle(Paint.Style.STROKE); stroke.setStrokeWidth(Math.max(1f, m.dp(1f)));
    focus.setStyle(Paint.Style.STROKE); focus.setStrokeWidth(m.dp(2f)); focus.setColor(m.fg);
    txt.setTextAlign(Paint.Align.CENTER); txt.setTypeface(m.tfB);
    txt.setTextSize(android.util.TypedValue.applyDimension(android.util.TypedValue.COMPLEX_UNIT_SP, 14, m.getResources().getDisplayMetrics()));
    icStop = m.ico(R.drawable.ic_close, m.fg);
    setForeground(m.ripple(null, 100));
    setClickable(true); setFocusable(true);
    setOnClickListener(new OnClickListener() { @Override public void onClick(View v) { if (app != null) m.act(app); } });
    m.actions.add(this);
  }

  void bind(JSONObject a) { app = a; refresh(); }

  /** Fill, outline and text colour for a state; "none" is the same colour fully transparent so it can fade. */
  int[] colors(int s) {
    int noFill = Fx.alpha(m.secC, 0), noStroke = Fx.alpha(m.outline, 0);
    switch (s) {
      case GET: return new int[]{m.secC, noStroke, m.fg};
      case UPDATE: return new int[]{m.pri, noStroke, m.onPri};
      case OPEN: return new int[]{noFill, m.outline, m.fg};
      case WAIT: return new int[]{noFill, m.outline, m.dim};
      default: return new int[]{noFill, m.outline, m.fg};
    }
  }

  int[] now() {
    float t = Fx.clamp(morph);
    return new int[]{Fx.blend(fFill, tFill, t), Fx.blend(fStroke, tStroke, t), Fx.blend(fTxt, tTxt, t)};
  }

  void go(int s, String lab) {
    boolean first = st < 0, wasWorking = st == PROG || st == INSTALLING || st == GETTING;
    int[] cur = first ? colors(s) : now(), to = colors(s);
    fFill = cur[0]; fStroke = cur[1]; fTxt = cur[2]; tFill = to[0]; tStroke = to[1]; tTxt = to[2];
    oldLabel = first ? "" : label; label = lab;
    boolean working = s == PROG || s == INSTALLING || s == GETTING;
    if (working && !wasWorking) shown = 0;
    st = s;
    if (mv != null) mv.cancel();
    if (first || !m.anim) { morph = 1; oldLabel = ""; }
    else {
      morph = 0;
      mv = Fx.tween(0, 1, 260, Fx.SOFT, new ValueAnimator.AnimatorUpdateListener() {
        @Override public void onAnimationUpdate(ValueAnimator v) { morph = (Float) v.getAnimatedValue(); if (morph >= .999f) oldLabel = ""; invalidate(); }
      });
      if (wasWorking && s == OPEN) { setScaleX(1.12f); setScaleY(1.12f); animate().cancel(); animate().scaleX(1).scaleY(1).setDuration(520).setInterpolator(Fx.SOFT).start(); }
    }
    invalidate();
  }

  void refresh() {
    if (app == null) return;
    String id = app.optString("id"); Integer p = Installer.prog.get(id); int s;
    if (p != null) {
      s = Installer.waiting(id) ? WAIT : p > 100 ? INSTALLING : Installer.size.get(id) != null ? PROG : GETTING;
      prog = Math.max(0, p); target = p > 100 ? 1f : prog / 100f;
    } else if (m.upIds.contains(id)) s = UPDATE; else if (m.libIds.contains(id)) s = OPEN; else s = GET;
    if (s != st) go(s, new String[]{"Get", "Update", "Open", "Queued", "", "Installing", "Getting"}[s]);
    invalidate();
    if (detail != null) { String l = p == null ? null : Installer.line(id); detail.setText(l != null ? l : idle); }
    int[] say = {R.string.a11y_get_app, R.string.a11y_update_app, R.string.a11y_open_app, R.string.a11y_queued_app, R.string.a11y_downloading_app, R.string.a11y_installing_app, R.string.a11y_getting_app};
    setContentDescription(m.getString(say[st], app.optString("name")));
  }

  @Override protected void onMeasure(int w, int h) { setMeasuredDimension(m.dp(88), m.dp(48)); }

  @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
    int base = m.secC;
    liquid.setShader(new android.graphics.LinearGradient(0, 0, w, 0, Fx.blend(base, m.fg, .05f), Fx.blend(base, m.fg, .17f), Shader.TileMode.CLAMP));
    float seg = w * .55f;
    shine.setShader(new android.graphics.LinearGradient(0, 0, seg, 0, new int[]{Fx.alpha(m.fg, 0), Fx.alpha(m.fg, .10f), Fx.alpha(m.fg, 0)}, null, Shader.TileMode.CLAMP));
  }

  @Override protected void onDraw(Canvas c) {
    long t = android.os.SystemClock.uptimeMillis(); float dt = last == 0 ? 16 : Math.min(48, t - last); last = t;
    float w = getWidth(), h = getHeight(), ph = m.dp(36), r = ph / 2f, top = (h - ph) / 2f, sw = stroke.getStrokeWidth();
    boolean working = st == PROG || st == INSTALLING || st == GETTING, again = morph < 1f;
    if (working) {
      if (!m.anim) shown = target; else shown += (target - shown) * (1f - (float) Math.exp(-dt / 120f)); // eases like liquid catching up
      if (Math.abs(target - shown) < .002f) shown = target; else again = true;
    }
    int[] col = now();
    rf.set(0, top, w, top + ph);
    if (Color.alpha(col[0]) > 0) { fill.setColor(col[0]); c.drawRoundRect(rf, r, r, fill); }
    if (working) {
      c.save(); clip.reset(); clip.addRoundRect(rf, r, r, Path.Direction.CW); c.clipPath(clip);
      if (st != GETTING && shown > 0f) {
        float x = Math.max(ph * .25f, w * shown);
        float amp = shown >= .999f ? 0 : m.dp(3), phase = m.anim ? (t % 900) / 900f : 0;
        Wave.edge(front, x, top, ph, amp, phase + .5f); fill.setColor(Fx.alpha(m.fg, .08f)); c.drawPath(front, fill); // the wave behind
        Wave.edge(front, x, top, ph, amp, phase); c.drawPath(front, liquid);
        again |= m.anim && shown < .999f;
      }
      if (m.anim && st != PROG || m.anim && prog < 100) {
        float seg = w * .55f, x = -seg + ((t % 1500) / 1500f) * (w + seg);
        c.save(); c.translate(x, 0); c.drawRect(0, top, seg, top + ph, shine); c.restore(); again = true;
      }
      c.restore();
    }
    if (Color.alpha(col[1]) > 0) { rs.set(rf); rs.inset(sw / 2f, sw / 2f); stroke.setColor(col[1]); c.drawRoundRect(rs, r - sw / 2f, r - sw / 2f, stroke); }
    String lab = st == PROG ? Math.round(shown * 100) + "%" : label;
    float pulse = st == GETTING && m.anim ? .72f + .28f * (float) Math.sin(t / 260.0) : 1f;
    float size = txt.getTextSize(), tx = w / 2f + (st == PROG || st == GETTING ? m.dp(8) : 0), room = w - m.dp(st == PROG || st == GETTING ? 40 : 14);
    float by = (-(txt.ascent() + txt.descent())) / 2f;
    if (morph < 1f && !oldLabel.isEmpty()) {
      txt.setColor(Fx.alpha(col[2], 1f - Fx.clamp(morph) * 1.4f)); drawLabel(c, oldLabel, w / 2f, rf.centerY() + by - m.dp(7) * Fx.clamp(morph), room, size);
    }
    float inA = oldLabel.isEmpty() ? 1f : Fx.clamp(morph * 1.2f - .1f);
    txt.setColor(Fx.alpha(col[2], inA * pulse)); drawLabel(c, lab, tx, rf.centerY() + by + (oldLabel.isEmpty() ? 0 : m.dp(7) * (1f - Fx.clamp(morph))), room, size);
    txt.setTextSize(size);
    if (st == PROG || st == GETTING) { int s = m.dp(14), l = (int) rf.left + m.dp(12), tp = (int) (rf.centerY() - s / 2f); icStop.setBounds(l, tp, l + s, tp + s); icStop.draw(c); }
    if (isFocused()) { rs.set(rf); rs.inset(-m.dp(1.5f), -m.dp(1.5f)); c.drawRoundRect(rs, r, r, focus); }
    if (again) postInvalidateOnAnimation();
  }

  private void drawLabel(Canvas c, String s, float x, float y, float room, float size) {
    float need = txt.measureText(s);
    txt.setTextSize(need > room ? size * room / need : size); // large system fonts must still fit the pill
    c.drawText(s, x, y, txt); txt.setTextSize(size);
  }
}

/** Material 3 button. Kinds: filled, tonal, outlined, text, and two for sitting on an inverted (black/white) card. */
class Btn extends LinearLayout {
  static final int FILLED = 0, TONAL = 1, OUTLINE = 2, TEXT = 3, INV = 4, INV_TONAL = 5;
  final Main m; final ImageView ic; final TextView tv; final boolean big;

  Btn(Main m, String label, int kind, int icon, boolean big, final Runnable r) {
    super(m);
    this.m = m; this.big = big;
    setOrientation(HORIZONTAL); setGravity(Gravity.CENTER);
    ic = new ImageView(m); ic.setScaleType(ImageView.ScaleType.FIT_CENTER);
    addView(ic, new LinearLayout.LayoutParams(m.dp(18), m.dp(18)));
    tv = m.tx(label, big ? 16 : 14, 2); tv.setGravity(Gravity.CENTER);
    LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(-2, -2); tp.leftMargin = 0;
    addView(tv, tp);
    setMinimumHeight(m.dp(big ? 52 : 40)); setWillNotDraw(false);
    setClickable(true); setFocusable(true);
    if (r != null) setOnClickListener(new OnClickListener() { @Override public void onClick(View v) { v.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY); r.run(); } });
    set(label, kind, icon);
  }

  float pShow = -1, pTo = -1; ValueAnimator pa; final Paint pp = new Paint(Paint.ANTI_ALIAS_FLAG); final Path pc = new Path(), front = new Path(); final RectF pr = new RectF();
  /** A soft fill that rises inside the button while working. -1 hides it. */
  void progress(float to) {
    if (to == pTo) return;
    boolean was = pTo < 0; pTo = to; if (pa != null) pa.cancel();
    if (to < 0) { pShow = -1; invalidate(); return; }
    if (was) pShow = 0;
    pa = Fx.tween(pShow, to, m.anim ? 450 : 0, new android.view.animation.DecelerateInterpolator(2f), new ValueAnimator.AnimatorUpdateListener() {
      @Override public void onAnimationUpdate(ValueAnimator v) { pShow = (Float) v.getAnimatedValue(); invalidate(); }
    });
  }
  @Override protected void dispatchDraw(Canvas c) {
    if (pShow >= 0 && getWidth() > 0) {
      float w = getWidth(), h = getHeight(), r = h / 2f;
      pr.set(0, 0, w, h); pc.reset(); pc.addRoundRect(pr, r, r, Path.Direction.CW);
      c.save(); c.clipPath(pc);
      pp.setColor(Fx.alpha(m.fg, .13f));
      Wave.edge(front, Math.max(r * .5f, w * pShow), 0, h, pShow >= .999f ? 0 : m.dp(4), m.anim ? (android.os.SystemClock.uptimeMillis() % 900) / 900f : 0); c.drawPath(front, pp);
      c.restore();
      if (m.anim && pShow < .999f) postInvalidateOnAnimation();
    }
    super.dispatchDraw(c);
  }

  void set(String label, int kind, int icon) {
    int fill = 0, stroke = 0, col = m.fg;
    switch (kind) {
      case FILLED: fill = m.pri; col = m.onPri; break;
      case TONAL: fill = m.secC; break;
      case OUTLINE: stroke = m.outline; break;
      case INV: fill = m.onPri; col = m.pri; break;
      case INV_TONAL: fill = Fx.alpha(m.onPri, .16f); col = m.onPri; break;
      default: break;
    }
    GradientDrawable g = new GradientDrawable(); g.setColor(fill); g.setCornerRadius(m.dp(100));
    if (stroke != 0) g.setStroke(Math.max(1, m.dp(1)), stroke);
    setBackground(m.ripple(g, 100, Fx.alpha(col, .14f)));
    tv.setText(label); tv.setTextColor(col);
    int pad = m.dp(kind == TEXT ? 12 : big ? 28 : 22);
    if (icon != 0) {
      ic.setVisibility(View.VISIBLE); ic.setImageDrawable(m.ico(icon, col));
      ((LinearLayout.LayoutParams) tv.getLayoutParams()).leftMargin = m.dp(8);
      setPadding(pad - m.dp(4), m.dp(8), pad, m.dp(8));
    } else {
      ic.setVisibility(View.GONE); ((LinearLayout.LayoutParams) tv.getLayoutParams()).leftMargin = 0;
      setPadding(pad, m.dp(8), pad, m.dp(8));
    }
  }
}

/** Material 3 switch: outlined small thumb when off, big thumb with a check when on. */
class Toggle extends View {
  final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG); boolean on; float t; Runnable change; final Main m; final Drawable chk;
  Toggle(Main m, boolean on, Runnable ch) {
    super(m);
    this.m = m; this.on = on; t = on ? 1 : 0; change = ch;
    chk = m.ico(R.drawable.ic_check, m.pri);
    setClickable(true); setFocusable(true);
    setOnClickListener(new OnClickListener() { @Override public void onClick(View v) { flip(); } });
  }
  void flip() {
    on = !on;
    Fx.tween(t, on ? 1 : 0, m.anim ? 320 : 0, Fx.SOFT, new ValueAnimator.AnimatorUpdateListener() {
      @Override public void onAnimationUpdate(ValueAnimator v) { t = (Float) v.getAnimatedValue(); invalidate(); }
    });
    if (change != null) change.run();
  }
  @Override protected void onMeasure(int w, int h) { setMeasuredDimension(m.dp(52), m.dp(32)); }
  @Override protected void onDraw(Canvas c) {
    float w = getWidth(), h = getHeight(), tt = Fx.clamp(t), sw = m.dp(2);
    p.setStyle(Paint.Style.FILL); p.setColor(Fx.blend(m.schh, m.pri, tt));
    c.drawRoundRect(0, 0, w, h, h / 2, h / 2, p);
    if (tt < 1f) {
      p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(sw); p.setColor(Fx.alpha(m.outline, 1f - tt));
      c.drawRoundRect(sw / 2, sw / 2, w - sw / 2, h - sw / 2, h / 2, h / 2, p);
    }
    float rr = m.dp(8) + m.dp(4) * Math.max(0f, Math.min(1.15f, t)), cx = h / 2 + (w - h) * t;
    p.setStyle(Paint.Style.FILL); p.setColor(Fx.blend(m.dim, m.onPri, tt)); c.drawCircle(cx, h / 2, rr, p);
    if (tt > .3f) {
      int s = m.dp(14); chk.setAlpha((int) (255 * Fx.clamp((tt - .3f) / .7f)));
      chk.setBounds((int) cx - s / 2, (int) (h / 2) - s / 2, (int) cx + s / 2, (int) (h / 2) + s / 2); chk.draw(c);
    }
    if (isFocused()) { p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(sw); p.setColor(m.fg); c.drawRoundRect(-sw, -sw, w + sw, h + sw, h / 2 + sw, h / 2 + sw, p); }
  }
}

/** Material 3 segmented button with text labels. The selected segment is tonal and shows a check. */
class Seg extends LinearLayout {
  interface Pick { void on(int i); }
  final Main m; final String[] names; int sel; final Pick cb; final LinearLayout[] cell; final ImageView[] chk; final TextView[] lab;

  Seg(Main m, String[] names, int sel, Pick cb) {
    super(m);
    this.m = m; this.names = names; this.sel = sel; this.cb = cb;
    setOrientation(HORIZONTAL);
    int pad = Math.max(1, m.dp(1));
    GradientDrawable o = new GradientDrawable(); o.setColor(0); o.setCornerRadius(m.dp(100)); o.setStroke(pad, m.outline); setBackground(o);
    setPadding(pad, pad, pad, pad);
    cell = new LinearLayout[names.length]; chk = new ImageView[names.length]; lab = new TextView[names.length];
    for (int i = 0; i < names.length; i++) {
      final int k = i;
      if (i > 0) { View d = new View(m); d.setBackgroundColor(m.outline); addView(d, new LinearLayout.LayoutParams(pad, -1)); }
      LinearLayout c = new LinearLayout(m); c.setGravity(Gravity.CENTER); c.setClickable(true); c.setFocusable(true);
      chk[i] = new ImageView(m); chk[i].setImageDrawable(m.ico(R.drawable.ic_check, m.fg)); c.addView(chk[i], new LinearLayout.LayoutParams(m.dp(16), m.dp(16)));
      lab[i] = m.tx(names[i], 14, 1); LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2); lp.leftMargin = m.dp(6); c.addView(lab[i], lp);
      c.setOnClickListener(new OnClickListener() { @Override public void onClick(View v) { if (k != Seg.this.sel) { Seg.this.sel = k; paint(); Seg.this.cb.on(k); } } });
      cell[i] = c; addView(c, new LinearLayout.LayoutParams(0, m.dp(42), 1));
    }
    paint();
  }

  void paint() {
    float r = m.dp(21), n = names.length;
    for (int i = 0; i < names.length; i++) {
      boolean on = i == sel;
      float[] rad = i == 0 ? new float[]{r, r, 0, 0, 0, 0, r, r} : i == names.length - 1 ? new float[]{0, 0, r, r, r, r, 0, 0} : new float[8];
      GradientDrawable g = new GradientDrawable(); g.setColor(on ? m.secC : 0); g.setCornerRadii(rad);
      GradientDrawable mask = new GradientDrawable(); mask.setColor(0xFF000000); mask.setCornerRadii(rad);
      cell[i].setBackground(new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(Fx.alpha(m.fg, .12f)), g, mask));
      chk[i].setVisibility(on ? View.VISIBLE : View.GONE);
      lab[i].setTypeface(on ? m.tfB : m.tfM);
    }
  }
}

/** Material 3 navigation bar: tonal surface, pill indicator that springs open behind the active icon. */
class NavBar extends LinearLayout {
  interface Pick { void on(int i); }
  final Main m; final View[] ind; final ImageView[] icon; final TextView[] lab; final TextView[] badge; final int[] res, resF, cnt; int sel = -1; Pick pick;

  NavBar(Main m, String[] names, int[] icons, int[] iconsF) {
    super(m);
    this.m = m; res = icons; resF = iconsF; cnt = new int[names.length];
    setOrientation(HORIZONTAL); setBackgroundColor(m.sc); setClipChildren(false); setClipToPadding(false);
    ind = new View[names.length]; icon = new ImageView[names.length]; lab = new TextView[names.length]; badge = new TextView[names.length];
    for (int i = 0; i < names.length; i++) {
      final int k = i;
      LinearLayout it = new LinearLayout(m); it.setOrientation(VERTICAL); it.setGravity(Gravity.CENTER_HORIZONTAL);
      it.setPadding(0, m.dp(12), 0, m.dp(16)); it.setClickable(true); it.setFocusable(true); it.setContentDescription(names[i]);
      FrameLayout fr = new FrameLayout(m); fr.setClipChildren(false); it.setClipChildren(false); it.setClipToPadding(false);
      fr.setBackground(m.ripple(null, 16));
      ind[i] = new View(m); ind[i].setBackground(m.rr(m.secC, 16)); fr.addView(ind[i], new FrameLayout.LayoutParams(-1, -1));
      icon[i] = new ImageView(m); fr.addView(icon[i], new FrameLayout.LayoutParams(m.dp(24), m.dp(24), Gravity.CENTER));
      badge[i] = m.tx("", 10, 2, m.onPri); badge[i].setGravity(Gravity.CENTER); badge[i].setBackground(m.rr(m.pri, 8));
      badge[i].setPadding(m.dp(5), 0, m.dp(5), 0); badge[i].setMinWidth(m.dp(16)); badge[i].setMinHeight(m.dp(16)); badge[i].setVisibility(View.GONE);
      FrameLayout.LayoutParams bp = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.RIGHT); bp.topMargin = m.dp(-4); bp.rightMargin = m.dp(10);
      fr.addView(badge[i], bp);
      it.addView(fr, new LinearLayout.LayoutParams(m.dp(64), m.dp(32)));
      lab[i] = m.tx(names[i], 12, 1, m.dim);
      LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2); lp.topMargin = m.dp(5); it.addView(lab[i], lp);
      it.setOnClickListener(new OnClickListener() { @Override public void onClick(View v) { if (pick != null) pick.on(k); } });
      addView(it, new LinearLayout.LayoutParams(0, -2, 1));
    }
  }

  void setBadge(int i, int n) { badge[i].setText(n > 99 ? "99+" : n + ""); badge[i].setVisibility(n > 0 ? View.VISIBLE : View.GONE); cnt[i] = n; describe(i); }
  /** What TalkBack reads: the tab name, its badge count, and whether it is the current tab. */
  void describe(int j) { String s = lab[j].getText() + (cnt[j] > 0 ? ", " + cnt[j] : ""); getChildAt(j).setContentDescription(j == sel ? m.getString(R.string.a11y_selected, s) : s); }

  void select(int i, boolean animate) {
    for (int j = 0; j < ind.length; j++) {
      boolean on = j == i;
      icon[j].setImageDrawable(m.ico(on ? resF[j] : res[j], on ? m.fg : m.dim));
      lab[j].setTextColor(on ? m.fg : m.dim); lab[j].setTypeface(on ? m.tfB : m.tfM);
      float s = on ? 1f : .35f, a = on ? 1f : 0f;
      ind[j].animate().cancel();
      if (!animate || !m.anim) { ind[j].setScaleX(s); ind[j].setAlpha(a); }
      else ind[j].animate().scaleX(s).alpha(a).setDuration(on ? 420 : 160).setInterpolator(on ? Fx.SOFT : null).start();
    }
    sel = i;
    for (int j = 0; j < ind.length; j++) describe(j);
  }
}

/** Placeholder rows while the catalog loads. */
class Skeleton extends View {
  final Main m; final int rows; final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG); final RectF r = new RectF();
  Skeleton(Main m, int rows) { super(m); this.m = m; this.rows = rows; }
  @Override protected void onMeasure(int w, int h) { setMeasuredDimension(MeasureSpec.getSize(w), m.dp(76) * rows); }
  @Override protected void onDraw(Canvas c) {
    float a = m.anim ? .55f + .45f * (float) Math.sin(System.currentTimeMillis() / 380.0) : .8f;
    p.setColor(Fx.alpha(m.schh, Math.max(.3f, Math.min(1f, a))));
    for (int i = 0; i < rows; i++) {
      float y = i * m.dp(76) + m.dp(12), x = m.dp(24);
      r.set(x, y, x + m.dp(52), y + m.dp(52)); c.drawRoundRect(r, m.dp(14), m.dp(14), p);
      float bx = x + m.dp(68);
      r.set(bx, y + m.dp(8), bx + m.dp(140 + (i % 3) * 20), y + m.dp(22)); c.drawRoundRect(r, m.dp(7), m.dp(7), p);
      r.set(bx, y + m.dp(30), bx + m.dp(190 - (i % 2) * 30), y + m.dp(42)); c.drawRoundRect(r, m.dp(6), m.dp(6), p);
      r.set(getWidth() - m.dp(24) - m.dp(80), y + m.dp(8), getWidth() - m.dp(24), y + m.dp(44)); c.drawRoundRect(r, m.dp(18), m.dp(18), p);
    }
    if (m.anim) postInvalidateOnAnimation();
  }
}
