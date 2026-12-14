package app.yunoball;

import android.graphics.*;
import android.view.MotionEvent;
import android.widget.ListView;

/** A list you can drag down from the top to refresh, like a browser. */
class Pull extends ListView {
  private final Main m; private float startX, startY, pull; private boolean armed, pulling;
  private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG); private final RectF r = new RectF();
  Pull(Main m) { super(m); this.m = m; }
  private boolean atTop() { return getChildCount() == 0 || getFirstVisiblePosition() == 0 && getChildAt(0).getTop() >= getPaddingTop(); }
  @Override public boolean dispatchTouchEvent(MotionEvent e) {
    int act = e.getActionMasked();
    if (act == MotionEvent.ACTION_DOWN) { armed = atTop(); pulling = false; startX = e.getX(); startY = e.getY(); }
    else if (act == MotionEvent.ACTION_MOVE && armed) {
      float dy = e.getY() - startY, dx = Math.abs(e.getX() - startX);
      if (!pulling && dx > m.dp(16) && dx > dy) armed = false; // a sideways swipe on a carousel
      else if (!pulling && dy > m.dp(16) && atTop()) {
        pulling = true; MotionEvent c = MotionEvent.obtain(e); c.setAction(MotionEvent.ACTION_CANCEL); super.dispatchTouchEvent(c); c.recycle();
      }
      if (pulling) { pull = Math.max(0, Math.min(m.dp(120), (dy - m.dp(16)) * .5f)); invalidate(); return true; }
    } else if (pulling && (act == MotionEvent.ACTION_UP || act == MotionEvent.ACTION_CANCEL)) {
      boolean go = act == MotionEvent.ACTION_UP && pull >= m.dp(72);
      pulling = false; pull = 0; invalidate(); if (go) m.load(true); return true;
    }
    return pulling || super.dispatchTouchEvent(e);
  }
  @Override protected void dispatchDraw(Canvas c) {
    super.dispatchDraw(c); if (pull <= 0) return;
    float x = getWidth() / 2f, y = pull - m.dp(24), k = Math.min(1, pull / m.dp(72));
    p.setStyle(Paint.Style.FILL); p.setColor(k >= 1 ? m.pri : m.schh); c.drawCircle(x, y, m.dp(20), p);
    p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(m.dp(2.5f)); p.setStrokeCap(Paint.Cap.ROUND); p.setColor(k >= 1 ? m.onPri : m.fg);
    r.set(x - m.dp(9), y - m.dp(9), x + m.dp(9), y + m.dp(9)); c.drawArc(r, -90, 300 * k, false, p);
  }
}
