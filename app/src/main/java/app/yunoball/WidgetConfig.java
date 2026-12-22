package app.yunoball;

import android.app.Activity;
import android.appwidget.AppWidgetManager;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.*;

/** Pick the widget's colors. Opens when a widget is added (older Android), from the widget's Reconfigure option, and from Settings. */
public class WidgetConfig extends Activity {
  final View[] cards = new View[Widgets.LOOKS.length];
  int dp(float v) { return (int) (v * getResources().getDisplayMetrics().density + .5f); }

  @Override protected void onCreate(Bundle b) {
    super.onCreate(b);
    int id = getIntent().getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID);
    if (id != AppWidgetManager.INVALID_APPWIDGET_ID) setResult(RESULT_OK, new Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)); // backing out still adds the widget
    final boolean dark = Widgets.night(this); final int bg = dark ? 0xFF0B0B0B : 0xFFFAFAFA, fg = dark ? 0xFFF2F2F2 : 0xFF111111, dim = dark ? 0xFF9A9A9A : 0xFF6B6B6B;
    getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(bg));
    if (Build.VERSION.SDK_INT >= 21) { getWindow().setStatusBarColor(bg); getWindow().setNavigationBarColor(bg); }
    if (Build.VERSION.SDK_INT >= 23 && !dark) getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR);

    ScrollView sv = new ScrollView(this); LinearLayout col = new LinearLayout(this); col.setOrientation(LinearLayout.VERTICAL); col.setPadding(dp(20), dp(36), dp(20), dp(28)); sv.addView(col);
    TextView h = new TextView(this); h.setText("Widget look"); h.setTextSize(28); h.setTypeface(Typeface.DEFAULT_BOLD); h.setTextColor(fg); col.addView(h);
    TextView s = new TextView(this); s.setText("The widget shows downloads, updates, or how your phone is doing. Pick its colors."); s.setTextSize(14); s.setTextColor(dim); s.setPadding(0, dp(4), 0, dp(14)); col.addView(s);

    Art.State sample = new Art.State(); sample.kind = Art.State.UPDATES; sample.count = 4; sample.names = new String[]{"Signal", "Fennec", "Organic Maps"}; sample.keys = new String[]{"", "", ""};
    int sel = Widgets.lookIndex(this); LinearLayout rowL = null;
    for (int i = 0; i < Widgets.LOOKS.length; i++) {
      if (i == Widgets.DYNAMIC && Build.VERSION.SDK_INT < 31) continue;
      if (rowL == null || rowL.getChildCount() == 2) { rowL = new LinearLayout(this); rowL.setOrientation(LinearLayout.HORIZONTAL); col.addView(rowL, new LinearLayout.LayoutParams(-1, -2)); }
      LinearLayout card = new LinearLayout(this); card.setOrientation(LinearLayout.VERTICAL); card.setPadding(dp(4), dp(4), dp(4), dp(8));
      ImageView img = new ImageView(this); img.setAdjustViewBounds(true);
      img.setImageBitmap(Art.render(this, 220, 120, Widgets.look(this, i, Widgets.night(this, i)), sample));
      card.addView(img, new LinearLayout.LayoutParams(-1, -2));
      TextView nm = new TextView(this); nm.setText(Widgets.LOOKS[i]); nm.setTextSize(13); nm.setTypeface(Typeface.DEFAULT_BOLD); nm.setTextColor(fg); nm.setGravity(Gravity.CENTER); nm.setPadding(0, dp(6), 0, 0); card.addView(nm);
      cards[i] = card; mark(card, i == sel, fg);
      LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1); lp.setMargins(dp(4), dp(4), dp(4), dp(4)); rowL.addView(card, lp);
      final int pick = i, fgc = fg;
      card.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) {
        getSharedPreferences("y", 0).edit().putInt("wlook2", pick).apply();
        for (int k = 0; k < cards.length; k++) if (cards[k] != null) mark(cards[k], k == pick, fgc);
        Widgets.refreshAll(WidgetConfig.this);
      } });
    }
    if (rowL != null && rowL.getChildCount() == 1) { View pad = new View(this); LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, 1, 1); lp.setMargins(dp(4), 0, dp(4), 0); rowL.addView(pad, lp); }

    TextView done = new TextView(this); done.setText("Done"); done.setGravity(Gravity.CENTER); done.setTextSize(16); done.setTypeface(Typeface.DEFAULT_BOLD); done.setTextColor(dark ? 0xFF111111 : 0xFFFFFFFF);
    GradientDrawable pill = new GradientDrawable(); pill.setColor(fg); pill.setCornerRadius(dp(28)); done.setBackground(pill);
    LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(-1, dp(52)); dl.topMargin = dp(18); col.addView(done, dl);
    done.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { finish(); } });
    setContentView(sv);
  }
  void mark(View card, boolean on, int fg) {
    GradientDrawable ring = new GradientDrawable(); ring.setCornerRadius(dp(24)); ring.setStroke(dp(2), on ? fg : Color.TRANSPARENT); card.setBackground(ring);
    card.animate().scaleX(on ? 1.02f : 1f).scaleY(on ? 1.02f : 1f).setDuration(220).start();
  }
}
