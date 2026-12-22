package app.yunoball;

import android.app.Dialog;
import android.graphics.drawable.ColorDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/**
 * Yunoball's own pop-up, used instead of Android's alert box: a rounded card in the theme's colours with an icon,
 * a title, text that scrolls when it is long, and full-width buttons. It is still a real window, so Back, a remote and
 * TalkBack work as they do everywhere.
 */
class Pop extends Dialog {
  private final Main m; final LinearLayout body, buttons;
  private final TextView title, sub; private boolean deep; private final View card;

  Pop(Main m, int icon, String heading, String under) {
    super(m, m.dark ? R.style.PopDark : R.style.PopLight);
    this.m = m;
    requestWindowFeature(Window.FEATURE_NO_TITLE);
    LinearLayout card = m.box(1); this.card = card; card.setBackground(m.rr(m.dark ? m.sc : m.bg0, 28)); card.setPadding(m.dp(24), m.dp(24), m.dp(24), m.dp(18));
    FrameLayout badge = new FrameLayout(m); if (icon != 0) badge.setBackground(Shapes.badge(m.theme(), m.pri));
    ImageView ic = new ImageView(m);
    if (icon == 0) { ic.setImageResource(R.drawable.ball); badge.addView(ic, new FrameLayout.LayoutParams(m.dp(52), m.dp(52), Gravity.CENTER)); }
    else { ic.setImageDrawable(m.ico(icon, m.onPri)); badge.addView(ic, new FrameLayout.LayoutParams(m.dp(26), m.dp(26), Gravity.CENTER)); }
    card.addView(badge, m.dp(52), m.dp(52));
    title = m.head(m.tx(heading, 22, 3)); title.setLineSpacing(m.dp(2), 1f); card.addView(title, m.lp(-1, -2, 0, 18, 0, 0));
    sub = m.dimTx(under == null ? "" : under, 14, 1); sub.setLineSpacing(m.dp(3), 1f); sub.setVisibility(under == null ? View.GONE : View.VISIBLE);
    card.addView(sub, m.lp(-1, -2, 0, 8, 0, 0));
    body = m.box(1);
    final int max = (int) (m.getResources().getDisplayMetrics().heightPixels * .38f);
    ScrollView sv = new ScrollView(m) { @Override protected void onMeasure(int w, int h) { super.onMeasure(w, View.MeasureSpec.makeMeasureSpec(max, View.MeasureSpec.AT_MOST)); } };
    sv.setVerticalFadingEdgeEnabled(true); sv.setFadingEdgeLength(m.dp(24)); sv.addView(body);
    card.addView(sv, m.lp(-1, -2, 0, 0, 0, 0));
    buttons = m.box(1); card.addView(buttons, m.lp(-1, -2, 0, 20, 0, 0));
    FrameLayout outer = new FrameLayout(m); outer.addView(card, new FrameLayout.LayoutParams(-1, -2));
    setContentView(outer);
  }

  void text(String heading, String under) { title.setText(heading); sub.setText(under); sub.setVisibility(View.VISIBLE); }

  /** The first button is the main action; later ones are quieter. Pressing any closes the card. */
  Pop button(String label, final Runnable r) {
    int kind = buttons.getChildCount() == 0 ? Btn.FILLED : Btn.TEXT;
    buttons.addView(new Btn(m, label, kind, 0, true, new Runnable() { public void run() { dismiss(); if (r != null) r.run(); } }), m.lp(-1, -2, 0, kind == Btn.FILLED ? 0 : 4, 0, 0));
    return this;
  }

  @Override public void dismiss() {
    if (deep) { deep = false; m.depth(false); }
    super.dismiss();
  }

  Pop open() {
    if (m.isFinishing()) return this;
    show();
    if (!deep) { deep = true; m.depth(true); } // what is behind softly blurs, so the card has the attention
    if (m.anim) { card.setAlpha(0); card.setScaleX(.92f); card.setScaleY(.92f); card.animate().alpha(1).scaleX(1).scaleY(1).setDuration(420).setInterpolator(Fx.SNAP).start(); }
    Window w = getWindow();
    if (w != null) {
      w.setBackgroundDrawable(new ColorDrawable(0));
      WindowManager.LayoutParams p = w.getAttributes();
      p.width = Math.min(m.getResources().getDisplayMetrics().widthPixels - m.dp(40), m.dp(420));
      p.height = ViewGroup.LayoutParams.WRAP_CONTENT; p.dimAmount = android.os.Build.VERSION.SDK_INT >= 31 && m.anim ? .4f : .6f;
      w.setAttributes(p);
    }
    m.pops.add(this);
    return this;
  }
}
