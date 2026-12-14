package app.yunoball;

import android.content.Context;
import android.view.MotionEvent;
import android.widget.HorizontalScrollView;

/** Horizontal row that settles on one banner at a time. */
class Snap extends HorizontalScrollView {
  final int step; int from;
  Snap(Context c, int step) { super(c); this.step = step; setHorizontalScrollBarEnabled(false); setOverScrollMode(OVER_SCROLL_NEVER); }
  @Override public boolean onInterceptTouchEvent(MotionEvent e) { if (e.getActionMasked() == MotionEvent.ACTION_DOWN) from = Math.round((float) getScrollX() / step); return super.onInterceptTouchEvent(e); }
  @Override public void fling(int v) { smoothScrollTo((from + (v > 0 ? 1 : -1)) * step, 0); from = -99; }
  @Override public boolean onTouchEvent(MotionEvent e) {
    if (e.getActionMasked() == MotionEvent.ACTION_DOWN) from = Math.round((float) getScrollX() / step);
    boolean r = super.onTouchEvent(e);
    if (e.getActionMasked() == MotionEvent.ACTION_UP && from != -99) smoothScrollTo(Math.round((float) getScrollX() / step) * step, 0);
    return r;
  }
}
