package app.yunoball;

import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * In-app messages. Android's own toast cuts text after two lines, so this wraps as far as it needs to, stays longer for longer messages and goes away when tapped.
 */
class Snack extends LinearLayout {
  private final Main m;
  private final Runnable hide = new Runnable() { public void run() { dismiss(); } };

  private Snack(Main m, String text) {
    super(m); this.m = m;
    setOrientation(HORIZONTAL); setGravity(Gravity.CENTER_VERTICAL);
    setBackground(m.surf(m.pri, 16)); setElevation(m.dp(6));
    setPadding(m.dp(18), m.dp(14), m.dp(18), m.dp(14)); setMinimumHeight(m.dp(52));
    TextView t = m.tx(text, 14, 1, m.onPri); t.setLineSpacing(m.dp(2), 1f);
    t.setMaxLines(8); t.setEllipsize(TextUtils.TruncateAt.END);
    LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -2, 1);
    addView(t, p);
    setOnClickListener(new OnClickListener() { public void onClick(View v) { dismiss(); } });
  }

  static void show(Main m, String text) {
    if (m.rootF == null) return;
    if (m.snack != null) { m.ui.removeCallbacks(m.snack.hide); m.rootF.removeView(m.snack); }
    Snack s = new Snack(m, text); m.snack = s;
    FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM);
    lp.setMargins(m.dp(12), 0, m.dp(12), m.bot + m.dp(92));
    m.rootF.addView(s, lp);
    s.announceForAccessibility(text);
    if (m.anim) { s.setAlpha(0); s.animate().alpha(1).setDuration(160).start(); }
    m.ui.postDelayed(s.hide, Math.min(9000, 2200 + text.length() * 45L));
  }

  void dismiss() {
    if (m.snack != this) return;
    m.snack = null; m.ui.removeCallbacks(hide);
    animate().alpha(0).setDuration(m.dur(160))
        .withEndAction(new Runnable() { public void run() { m.rootF.removeView(Snack.this); } }).start();
  }
}
