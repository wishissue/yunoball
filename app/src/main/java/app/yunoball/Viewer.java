package app.yunoball;

import android.graphics.*;
import android.view.*;

/** Full-screen screenshots: swipe between, pinch or double-tap to zoom, drag down to close. */
class Viewer extends View {
  final Main m; final Pic[] pics; final Runnable close;
  int i; float s = 1, x, y, sx, sy; int axis;
  final Paint p = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG);
  final ScaleGestureDetector pinch; final GestureDetector g;

  Viewer(final Main m, String[] urls, int start, Runnable close) {
    super(m); this.m = m; this.close = close; i = start; u = urls; pics = new Pic[urls.length];
    for (int k = 0; k < urls.length; k++) {
      pics[k] = new Pic(m, Pic.COVER, 0, false);
      pics[k].onBmp = new Runnable() { public void run() { invalidate(); } };
    }
    pinch = new ScaleGestureDetector(m, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
      public boolean onScale(ScaleGestureDetector d) { s = Math.max(1, Math.min(5, s * d.getScaleFactor())); clamp(); invalidate(); return true; }
    });
    g = new GestureDetector(m, new GestureDetector.SimpleOnGestureListener() {
      public boolean onDoubleTap(MotionEvent e) {
        if (s > 1) { s = 1; x = y = 0; } else { s = 2.5f; x = (getWidth() / 2f - e.getX()) * 1.5f; y = (getHeight() / 2f - e.getY()) * 1.5f; clamp(); }
        invalidate(); return true;
      }
      public boolean onScroll(MotionEvent a, MotionEvent b, float dx, float dy) {
        if (pinch.isInProgress() || b.getPointerCount() > 1) return true;
        if (s > 1) { x -= dx; y -= dy; clamp(); }
        else {
          if (axis == 0) axis = Math.abs(dx) > Math.abs(dy) ? 1 : 2;
          if (axis == 1) sx -= dx; else sy = Math.max(0, sy - dy);
        }
        invalidate(); return true;
      }
    });
    load();
  }
  void load() {
    for (int k = Math.max(0, i - 1); k <= Math.min(pics.length - 1, i + 1); k++)
      if (pics[k].bmp == null) m.loadPic(pics[k], urls(k), 1440, "", k == i ? 0 : 1);
  }
  String[] u; String urls(int k) { return u[k]; }
  void clamp() { float mx = getWidth() * (s - 1) / 2, my = getHeight() * (s - 1) / 2; x = Math.max(-mx, Math.min(mx, x)); y = Math.max(-my, Math.min(my, y)); }

  @Override public boolean onTouchEvent(MotionEvent e) {
    pinch.onTouchEvent(e); g.onTouchEvent(e);
    int a = e.getActionMasked();
    if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) {
      boolean dismiss = a == MotionEvent.ACTION_UP && sy > getHeight() * .18f;
      if (dismiss) { sx = sy = 0; axis = 0; close.run(); return true; }
      if (a == MotionEvent.ACTION_UP && Math.abs(sx) > getWidth() * .2f) {
        int n = i + (sx < 0 ? 1 : -1);
        if (n >= 0 && n < pics.length) { i = n; load(); }
      }
      sx = sy = 0; axis = 0; invalidate();
    }
    return true;
  }
  void one(Canvas c, int k, float dx) {
    if (k < 0 || k >= pics.length || pics[k].bmp == null) return;
    Bitmap b = pics[k].bmp; float f = Math.min((float) getWidth() / b.getWidth(), (float) getHeight() / b.getHeight()) * (k == i ? s : 1);
    Matrix t = new Matrix(); t.setScale(f, f);
    t.postTranslate((getWidth() - b.getWidth() * f) / 2 + dx + (k == i ? x : 0), (getHeight() - b.getHeight() * f) / 2 + (k == i ? y + sy : 0));
    c.drawBitmap(b, t, p);
  }
  @Override protected void onDraw(Canvas c) {
    c.drawColor(Color.argb((int) (255 * Math.max(.3f, 1 - sy / Math.max(1, getHeight()) * 2)), 0, 0, 0));
    one(c, i - 1, sx - getWidth()); one(c, i, sx); one(c, i + 1, sx + getWidth());
    Paint t = new Paint(Paint.ANTI_ALIAS_FLAG); t.setColor(0xCCFFFFFF); t.setTextSize(m.dp(14)); t.setTextAlign(Paint.Align.CENTER);
    c.drawText((i + 1) + " / " + pics.length, getWidth() / 2f, getHeight() - m.bot - m.dp(20), t);
  }
}
