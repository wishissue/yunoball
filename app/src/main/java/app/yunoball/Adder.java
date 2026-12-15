package app.yunoball;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.text.InputType;
import android.view.View;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import org.json.JSONObject;

/** "Add an app": paste a link, and Yunoball finds the rest and prepares the request. */
final class Adder {
  private final Main m; private AddApp.Result res; private String cat; private boolean tv;
  private LinearLayout out; private EditText et; private Pic icon;

  private Adder(Main m) { this.m = m; }

  static void open(Main m, String prefill) { new Adder(m).show(prefill); }

  private void show(String prefill) {
    LinearLayout c = m.openSheet("Add an app");
    c.addView(m.dimTx("Paste a GitHub, GitLab or Codeberg link. Yunoball checks it and finds the icon, screenshots, version and category itself.", 14, 0), m.lp(-1, -2, 24, 4, 24, 0));
    String start = AddApp.parseLink(prefill);
    if (start == null) try { // a link already copied is offered, never sent anywhere
      ClipData d = ((ClipboardManager) m.getSystemService(Context.CLIPBOARD_SERVICE)).getPrimaryClip();
      if (d != null && d.getItemCount() > 0 && d.getItemAt(0).getText() != null) start = AddApp.parseLink(d.getItemAt(0).getText().toString());
    } catch (Exception e) { }
    et = new EditText(m); et.setSingleLine(); et.setTextColor(m.fg); et.setHintTextColor(m.dim); et.setTextSize(15); et.setHint("https://github.com/owner/app");
    et.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI); et.setImeOptions(2 /* go */); et.setBackground(m.rr(m.sc, 100)); et.setPadding(m.dp(20), m.dp(16), m.dp(20), m.dp(16));
    if (start != null) et.setText(start);
    et.setOnEditorActionListener(new TextView.OnEditorActionListener() { public boolean onEditorAction(TextView v, int a, android.view.KeyEvent e) { go(); return true; } });
    c.addView(et, m.lp(-1, -2, 24, 16, 24, 0));
    c.addView(new Btn(m, "Check", Btn.FILLED, 0, true, new Runnable() { public void run() { go(); } }), m.lp(-1, -2, 24, 12, 24, 0));
    out = m.box(1); c.addView(out, m.lp(-1, -2, 0, 4, 0, 0));
    if (prefill != null && start != null) go();
  }

  private void note(String s) { out.removeAllViews(); out.addView(m.dimTx(s, 14, 1), m.lp(-1, -2, 24, 16, 24, 0)); }

  private void go() {
    final String link = AddApp.parseLink(et.getText().toString());
    m.hideKb();
    if (link == null) { note("That isn't a GitHub, GitLab or Codeberg project link."); return; }
    et.setText(link);
    for (JSONObject a : m.all) if (a.optString("id").replaceAll("#.*", "").equalsIgnoreCase(link)) {
      final JSONObject app = a; out.removeAllViews();
      out.addView(m.tx(a.optString("name") + " is already in Yunoball.", 16, 2), m.lp(-1, -2, 24, 20, 24, 0));
      out.addView(new Btn(m, "Open it", Btn.TONAL, 0, true, new Runnable() { public void run() { m.closeSheet(); m.openDetail(app); } }), m.lp(-1, -2, 24, 14, 24, 0));
      return;
    }
    note("Checking the project…");
    Main.bg.execute(new Runnable() { public void run() {
      final AddApp.Result r = AddApp.check(link);
      m.ui.post(new Runnable() { public void run() { if (m.sheet != null && out.isAttachedToWindow()) render(r); } });
    } });
  }

  private void render(AddApp.Result r) {
    res = r; out.removeAllViews();
    if (!r.error.isEmpty()) { note(r.error); return; }
    cat = r.cat; tv = r.tv;
    LinearLayout card = m.box(0); card.setGravity(android.view.Gravity.CENTER_VERTICAL); card.setBackground(m.rr(m.sc, 24)); card.setPadding(m.dp(16), m.dp(14), m.dp(16), m.dp(14));
    final Pic ic = new Pic(m, Pic.ICON, 0, false); icon = ic; m.loadPic(ic, r.icon, m.dp(56), r.name, 0); card.addView(ic, m.dp(56), m.dp(56));
    LinearLayout t = m.box(1); t.addView(m.tx(r.name, 18, 3));
    t.addView(m.dimTx(r.by + (r.ver.isEmpty() ? "" : "  ·  v" + r.ver), 13, 1), m.lp(-2, -2, 0, 2, 0, 0));
    if (!r.desc.isEmpty()) { TextView d = m.dimTx(r.desc, 13, 0); d.setMaxLines(2); d.setEllipsize(android.text.TextUtils.TruncateAt.END); t.addView(d, m.lp(-2, -2, 0, 4, 0, 0)); }
    card.addView(t, m.lp(0, -2, 14, 0, 0, 0)); ((LinearLayout.LayoutParams) t.getLayoutParams()).weight = 1;
    out.addView(card, m.lp(-1, -2, 20, 18, 20, 0));
    line(r.apk.isEmpty() ? "⚠  No APK in the latest release yet" : "✓  APK found: " + r.apk);
    if (!r.warn.isEmpty() && !r.apk.isEmpty()) line("⚠  " + r.warn);
    out.addView(m.tx("Icon", 15, 3), m.lp(-2, -2, 24, 20, 24, 2));
    final LinearLayout iconBox = m.box(1); out.addView(iconBox, new LinearLayout.LayoutParams(-1, -2)); drawIcon(iconBox);
    out.addView(m.tx("Screenshots", 15, 3), m.lp(-2, -2, 24, 20, 24, 2));
    final LinearLayout shotBox = m.box(1); out.addView(shotBox, new LinearLayout.LayoutParams(-1, -2)); drawShots(shotBox);
    out.addView(m.tx("Category", 15, 3), m.lp(-2, -2, 24, 20, 24, 8));
    final Wrap chips = new Wrap(m, m.dp(8), m.dp(8)); chips.setPadding(m.dp(24), 0, m.dp(24), 0); out.addView(chips, new LinearLayout.LayoutParams(-1, -2));
    chips(chips);
    final LinearLayout buttons = m.box(1); out.addView(buttons, m.lp(-1, -2, 24, 22, 24, 0));
    buttons.addView(new Btn(m, "Send request", Btn.FILLED, R.drawable.ic_external, true, new Runnable() { public void run() { m.closeSheet(); m.web(AddApp.issueUrl(res, cat, tv, m.buildInfo())); } }));
    buttons.addView(new Btn(m, "Add just for me", Btn.TONAL, R.drawable.ic_plus, true, new Runnable() { public void run() { m.addLocal(res.link, cat, res.icon, res.shots); } }), m.lp(-1, -2, 0, 8, 0, 0));
    out.addView(m.dimTx("Send request opens GitHub with everything filled in. Just press Submit. Add just for me puts it in your own list on this phone.", 12, 1), m.lp(-1, -2, 28, 12, 24, 8));
  }

  /** What was found, with a way to change it before anything is sent. */
  private void drawIcon(final LinearLayout box) {
    box.removeAllViews();
    box.addView(m.dimTx(res.icon.isEmpty() ? "No app icon was found in the project. Add a link to one, or the first letter of its name is shown." : "Found in the project. Is that the right picture?", 13, 1), m.lp(-1, -2, 24, 0, 24, 8));
    LinearLayout row = m.box(0); row.setGravity(android.view.Gravity.CENTER_VERTICAL);
    Pic p = new Pic(m, Pic.ICON, 0, false); m.loadPic(p, res.icon, m.dp(64), res.name, 0); row.addView(p, m.dp(64), m.dp(64));
    if (!res.icon.isEmpty()) row.addView(new Btn(m, "Remove", Btn.OUTLINE, 0, false, new Runnable() { public void run() { res.icon = ""; refreshIcon(); drawIcon(box); } }), m.lp(-2, -2, 14, 0, 0, 0));
    box.addView(row, m.lp(-2, -2, 24, 0, 24, 0));
    linkRow(box, res.icon.isEmpty() ? "Icon link" : "Use another icon link", true, new Link() { public void got(String u) { res.icon = u; refreshIcon(); drawIcon(box); } });
  }
  private void refreshIcon() { if (icon != null) m.loadPic(icon, res.icon, m.dp(56), res.name, 0); }
  private void drawShots(final LinearLayout box) {
    box.removeAllViews();
    box.addView(m.dimTx(res.shots.isEmpty() ? "No screenshots were found. You can add links, or send without." : "Tap \u2715 to remove any that don\u2019t belong.", 13, 1), m.lp(-1, -2, 24, 0, 24, 8));
    if (!res.shots.isEmpty()) {
      LinearLayout row = m.box(0); row.setPadding(m.dp(24), 0, m.dp(14), 0);
      for (int i = 0; i < res.shots.size(); i++) {
        final int at = i; FrameLayout cell = new FrameLayout(m);
        Pic p = new Pic(m, Pic.COVER, 14, false); m.loadPic(p, res.shots.get(i), 480, "", i < 3 ? 0 : 1); cell.addView(p, new FrameLayout.LayoutParams(m.dp(96), m.dp(200)));
        FrameLayout x = new FrameLayout(m); x.setBackground(m.rr(m.pri, 100)); x.addView(m.iconView(R.drawable.ic_close, m.onPri), new FrameLayout.LayoutParams(m.dp(14), m.dp(14), android.view.Gravity.CENTER));
        x.setContentDescription("Remove screenshot " + (i + 1)); m.tap(x, new Runnable() { public void run() { res.shots.remove(at); drawShots(box); } });
        FrameLayout.LayoutParams xp = new FrameLayout.LayoutParams(m.dp(28), m.dp(28), android.view.Gravity.TOP | android.view.Gravity.RIGHT); xp.setMargins(0, m.dp(6), m.dp(6), 0); cell.addView(x, xp);
        row.addView(cell, m.lp(m.dp(96), m.dp(200), 0, 0, 10, 0));
      }
      box.addView(m.hscroll(row));
    }
    if (res.shots.size() < 8) linkRow(box, "Screenshot link", false, new Link() { public void got(String u) { if (!res.shots.contains(u)) res.shots.add(u); drawShots(box); } });
  }
  private interface Link { void got(String url); }
  /** A link box that checks the picture is real before it is accepted. */
  private void linkRow(final LinearLayout box, String hint, final boolean isIcon, final Link ok) {
    final EditText e = new EditText(m); e.setSingleLine(); e.setTextColor(m.fg); e.setHintTextColor(m.dim); e.setTextSize(14); e.setHint(hint + "  (https://\u2026)");
    e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI); e.setBackground(m.rr(m.sc, 100)); e.setPadding(m.dp(18), m.dp(12), m.dp(18), m.dp(12));
    final TextView msg = m.dimTx("", 12, 1); msg.setVisibility(View.GONE);
    LinearLayout row = m.box(0); row.setGravity(android.view.Gravity.CENTER_VERTICAL);
    row.addView(e, new LinearLayout.LayoutParams(0, -2, 1));
    row.addView(new Btn(m, "Add", Btn.TONAL, 0, false, new Runnable() { public void run() {
      final String u = Media.normalize(e.getText().toString());
      if (u.isEmpty()) return;
      if (!Media.usableLink(u)) { say(msg, "Use a link that starts with https:// and has no spaces or commas."); return; }
      say(msg, "Checking the picture\u2026");
      Main.bg.execute(new Runnable() { public void run() {
        boolean good = false, net = false;
        try { int[] s = new MediaWeb().size(u); good = isIcon ? Media.okIcon(s) : Media.okShot(s); } catch (java.io.IOException x) { net = true; }
        final boolean g = good, n = net;
        m.ui.post(new Runnable() { public void run() { if (g) ok.got(u); else say(msg, n ? "Couldn\u2019t reach that link. Check your connection." : isIcon ? "That isn\u2019t a square picture of at least 48 px." : "That isn\u2019t a picture, or it is too small (at least 240 px)."); } });
      } });
    } }), m.lp(-2, -2, 8, 0, 0, 0));
    box.addView(row, m.lp(-1, -2, 24, 10, 24, 0)); box.addView(msg, m.lp(-1, -2, 28, 6, 24, 0));
  }
  private void say(TextView t, String s) { t.setText(s); t.setVisibility(View.VISIBLE); }

  private void line(String s) { out.addView(m.dimTx(s, 13, 1), m.lp(-1, -2, 24, 8, 24, 0)); }

  private void chips(final Wrap w) {
    w.removeAllViews();
    java.util.List<String> all = new java.util.ArrayList<>(java.util.Arrays.asList(Main.CN));
    for (final String c : all) w.addView(chip(c, c.equals(cat), new Runnable() { public void run() { cat = c; chips(w); } }));
    w.addView(chip("TV app", tv, new Runnable() { public void run() { tv = !tv; chips(w); } }));
  }
  private View chip(String label, boolean on, Runnable r) {
    TextView t = m.tx(label, 14, on ? 2 : 1, on ? m.onPri : m.fg); t.setGravity(17); t.setPadding(m.dp(16), 0, m.dp(16), 0); t.setMinHeight(m.dp(36));
    android.graphics.drawable.GradientDrawable g = m.rr(on ? m.pri : 0, 100); if (!on) g.setStroke(Math.max(1, m.dp(1)), m.outline);
    t.setBackground(m.ripple(g, 100, Fx.alpha(on ? m.onPri : m.fg, .14f)));
    t.setContentDescription(on ? m.getString(R.string.a11y_selected, label) : label); m.tap(t, r);
    return t;
  }
}
