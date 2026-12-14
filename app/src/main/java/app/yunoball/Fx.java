package app.yunoball;

import android.animation.ValueAnimator;
import android.view.MotionEvent;
import android.view.View;
import android.view.animation.Interpolator;

/** Motion helpers. One spring curve, used everywhere, so the app moves consistently. */
final class Fx {
  private Fx() {}

  /** Damped spring from 0 to 1 with a small overshoot. */
  static final class Spring implements Interpolator {
    final float decay, freq;
    Spring(float decay, float freq) { this.decay = decay; this.freq = freq; }
    @Override public float getInterpolation(float t) {
      if (t >= 1f) return 1f;
      return (float) (1 - Math.exp(-decay * t) * Math.cos(freq * t));
    }
  }

  static final Interpolator SOFT = new Spring(7.5f, 8.5f);    // gentle settle
  static final Interpolator SNAP = new Spring(9f, 9f);        // almost no overshoot
  static final Interpolator PILL = new Spring(6f, 9.5f);      // tab pill: visibly liquid

  /** Press feedback: shrinks a little while a finger is down, springs back on release. */
  static void press(View v, final boolean motion, final float scale) {
    v.setOnTouchListener(new View.OnTouchListener() {
      @Override public boolean onTouch(View x, MotionEvent e) {
        int a = e.getActionMasked();
        if (a == MotionEvent.ACTION_DOWN) {
          x.animate().cancel();
          x.animate().scaleX(scale).scaleY(scale).setDuration(motion ? 90 : 0).setInterpolator(null).start();
        } else if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) {
          x.animate().cancel();
          x.animate().scaleX(1).scaleY(1).setDuration(motion ? 360 : 0).setInterpolator(SOFT).start();
        }
        return false;
      }
    });
  }

  static int blend(int a, int b, float t) {
    int r = 0;
    for (int s = 24; s >= 0; s -= 8) {
      int x = (a >> s) & 255, y = (b >> s) & 255;
      r |= (((int) (x + (y - x) * t)) & 255) << s;
    }
    return r;
  }

  static int alpha(int c, float a) { return (Math.min(255, Math.max(0, (int) (a * 255))) << 24) | (c & 0xFFFFFF); }

  static float clamp(float x) { return Math.max(0, Math.min(1, x)); }

  static ValueAnimator tween(float from, float to, int ms, Interpolator ip, ValueAnimator.AnimatorUpdateListener l) {
    ValueAnimator a = ValueAnimator.ofFloat(from, to);
    a.setDuration(ms);
    a.setInterpolator(ip);
    a.addUpdateListener(l);
    a.start();
    return a;
  }
}
