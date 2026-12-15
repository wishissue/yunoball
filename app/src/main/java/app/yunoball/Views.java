package app.yunoball;

import android.animation.ValueAnimator;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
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
 * Get = tonal, Update = filled, Open = outlined, while working it becomes a progress pill (tap to cancel).
 */
class Action extends View {
  static final int GET = 0, UPDATE = 1, OPEN = 2, QUEUED = 3, PROG = 4, INSTALLING = 5;
  final Main m; JSONObject app; int st = -1, prog;
  final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG), stroke = new Paint(Paint.ANTI_ALIAS_FLAG), txt = new Paint(Paint.ANTI_ALIAS_FLAG), focus = new Paint(Paint.ANTI_ALIAS_FLAG);
  final RectF rf = new RectF(), rs = new RectF(); final Path clip = new Path(); final Drawable icStop;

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

  void refresh() {
    if (app == null) return;
    String id = app.optString("id"); Integer p = Installer.prog.get(id); int s;
    if (p != null) { s = p < 0 ? QUEUED : p > 100 ? INSTALLING : PROG; prog = Math.max(0, p); }
    else if (m.upIds.contains(id)) s = UPDATE; else if (m.libIds.contains(id)) s = OPEN; else s = GET;
    if (s != st || s == PROG) { st = s; invalidate(); }
    int[] say = {R.string.a11y_get_app, R.string.a11y_update_app, R.string.a11y_open_app, R.string.a11y_queued_app, R.string.a11y_downloading_app, R.string.a11y_installing_app};
    setContentDescription(m.getString(say[st], app.optString("name")));
  }

  @Override protected void onMeasure(int w, int h) { setMeasuredDimension(m.dp(88), m.dp(48)); }

  @Override protected void onDraw(Canvas c) {
    float w = getWidth(), h = getHeight(), ph = m.dp(36), r = ph / 2f, top = (h - ph) / 2f, sw = stroke.getStrokeWidth();
    rf.set(0, top, w, top + ph);
    String label = ""; int fillC = 0, strokeC = 0, txtC = m.fg;
    switch (st) {
      case GET: label = "Get"; fillC = m.secC; break;
      case UPDATE: label = "Update"; fillC = m.pri; txtC = m.onPri; break;
      case OPEN: label = "Open"; strokeC = m.outline; break;
      case QUEUED: label = "Queued"; strokeC = m.outline; txtC = m.dim; break;
      case PROG: label = prog + "%"; strokeC = m.outline; break;
      default: label = "Installing"; strokeC = m.outline; txtC = m.dim;
    }
    if (fillC != 0) { fill.setColor(fillC); c.drawRoundRect(rf, r, r, fill); }
    if (st == PROG || st == INSTALLING) {
      c.save(); clip.reset(); clip.addRoundRect(rf, r, r, Path.Direction.CW); c.clipPath(clip);
      fill.setColor(m.secC);
      if (st == PROG) c.drawRect(0, rf.top, w * prog / 100f, rf.bottom, fill);
      else {
        float seg = w * .45f, x = -seg + ((System.currentTimeMillis() % 1100) / 1100f) * (w + seg);
        c.drawRect(x, rf.top, x + seg, rf.bottom, fill); postInvalidateOnAnimation();
      }
      c.restore();
    }
    if (strokeC != 0) { rs.set(rf); rs.inset(sw / 2f, sw / 2f); stroke.setColor(strokeC); c.drawRoundRect(rs, r - sw / 2f, r - sw / 2f, stroke); }
    txt.setColor(txtC);
    float tx = w / 2f + (st == PROG ? m.dp(8) : 0);
    float size = txt.getTextSize(), room = w - m.dp(st == PROG ? 40 : 14), need = txt.measureText(label);
    if (need > room) txt.setTextSize(size * room / need); // large system fonts must still fit the pill
    c.drawText(label, tx, rf.centerY() - (txt.ascent() + txt.descent()) / 2f, txt);
    txt.setTextSize(size);
    if (st == PROG) { int s = m.dp(14), l = (int) rf.left + m.dp(12), t = (int) (rf.centerY() - s / 2f); icStop.setBounds(l, t, l + s, t + s); icStop.draw(c); }
    if (isFocused()) { rs.set(rf); rs.inset(-m.dp(1.5f), -m.dp(1.5f)); c.drawRoundRect(rs, r, r, focus); }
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
    setMinimumHeight(m.dp(big ? 52 : 40));
    setClickable(true); setFocusable(true);
    if (r != null) setOnClickListener(new OnClickListener() { @Override public void onClick(View v) { v.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY); r.run(); } });
    set(label, kind, icon);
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
