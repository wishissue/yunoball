package app.yunoball;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.View;

/** A waveform progress line: the finished part is a solid wave, the rest a faint flat track. */
class Wave extends View {
  static final float REST = -2, BUSY = -1;
  interface Source { float fraction(); }

  private final Main m; private final Source src; private final int color;
  private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG); private final Path path = new Path();

  Wave(Main m, int color, Source src) {
    super(m);
    this.m = m; this.color = color; this.src = src;
    p.setStyle(Paint.Style.STROKE); p.setStrokeCap(Paint.Cap.ROUND); p.setStrokeJoin(Paint.Join.ROUND);
    setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO); // the text beside it says the same
    m.waves.add(this);
  }

  /** A shape filled from the left up to x, whose right edge is a wave. phase runs 0..1. */
  static void edge(Path out, float x, float top, float h, float amp, float phase) {
    out.reset(); out.moveTo(-h, top);
    for (int i = 0; i <= 16; i++) {
      float y = h * i / 16f;
      out.lineTo(x + amp * (float) Math.sin((i / 16f + phase) * 2 * Math.PI), top + y);
    }
    out.lineTo(-h, top + h); out.close();
  }

  // start moving again when the screen comes back
  @Override protected void onVisibilityChanged(View v, int visibility) { super.onVisibilityChanged(v, visibility); if (visibility == VISIBLE) invalidate(); }
  @Override protected void onWindowVisibilityChanged(int visibility) { super.onWindowVisibilityChanged(visibility); if (visibility == VISIBLE) invalidate(); }

  @Override protected void onDraw(Canvas c) {
    float f = src.fraction(), w = getWidth(), mid = getHeight() / 2f, stroke = m.dp(3), pad = stroke;
    if (w <= 2 * pad) return;
    float phase = m.anim && f != REST ? (android.os.SystemClock.uptimeMillis() % 1100) / 1100f : 0;
    p.setStrokeWidth(stroke);
    if (f == REST) { // a quiet, still waveform that swells in the middle
      p.setColor(Fx.alpha(color, .35f));
      float step = m.dp(7), reach = mid - stroke;
      int n = (int) ((w - 2 * pad) / step);
      for (int i = 0; i <= n; i++) {
        float k = n == 0 ? 0 : (float) i / n, swell = (float) Math.sin(Math.PI * k);
        float half = Math.max(.5f, reach * swell * (.35f + .65f * (float) Math.abs(Math.sin(i * 1.7f))));
        c.drawLine(pad + i * step, mid - half, pad + i * step, mid + half, p);
      }
    } else {
      float end = f == BUSY ? w - pad : pad + (w - 2 * pad) * Fx.clamp(f);
      float amp = Math.min(m.dp(4), mid - stroke), len = m.dp(28);
      path.reset();
      for (float x = pad; ; x += m.dp(2)) {
        float at = Math.min(x, end), y = mid + amp * (float) Math.sin((at / len - phase) * 2 * Math.PI);
        if (x == pad) path.moveTo(at, y); else path.lineTo(at, y);
        if (at >= end) break;
      }
      p.setColor(color); c.drawPath(path, p);
      if (end + m.dp(8) < w - pad) { p.setColor(Fx.alpha(color, .25f)); c.drawLine(end + m.dp(8), mid, w - pad, mid, p); }
    }
    if (!isShown()) return;
    if (m.anim && f != REST) postInvalidateOnAnimation(); // at rest nothing redraws; Main.tick wakes it when work starts
  }
}
