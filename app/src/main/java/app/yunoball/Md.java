package app.yunoball;

import android.graphics.Typeface;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.method.LinkMovementMethod;
import android.text.style.*;
import android.widget.TextView;

/** Draws Markdown with the app's own fonts and colours. */
final class Md {
  private Md() {}

  private static final class Font extends MetricAffectingSpan {
    final Typeface f; Font(Typeface f) { this.f = f; }
    @Override public void updateDrawState(android.text.TextPaint p) { p.setTypeface(f); }
    @Override public void updateMeasureState(android.text.TextPaint p) { p.setTypeface(f); }
  }

  static TextView view(final Main m, String markdown, float sp) {
    Markdown.Doc d = Markdown.parse(markdown);
    SpannableStringBuilder s = new SpannableStringBuilder(d.text);
    int f = Spanned.SPAN_EXCLUSIVE_EXCLUSIVE; boolean links = false;
    for (final Markdown.Span x : d.spans) {
      int a = x.start, b = x.end;
      switch (x.type) {
        case Markdown.BOLD: s.setSpan(new Font(m.tfB), a, b, f); break;
        case Markdown.ITALIC: s.setSpan(new StyleSpan(Typeface.ITALIC), a, b, f); break;
        case Markdown.STRIKE: s.setSpan(new StrikethroughSpan(), a, b, f); break;
        case Markdown.CODE:
        case Markdown.BLOCK:
          s.setSpan(new TypefaceSpan("monospace"), a, b, f); s.setSpan(new RelativeSizeSpan(.92f), a, b, f); s.setSpan(new BackgroundColorSpan(m.sch), a, b, f); break;
        case Markdown.H1: case Markdown.H2: case Markdown.H3:
          s.setSpan(new Font(m.tfX), a, b, f); s.setSpan(new RelativeSizeSpan(x.type == Markdown.H1 ? 1.35f : x.type == Markdown.H2 ? 1.22f : 1.08f), a, b, f); break;
        case Markdown.QUOTE: s.setSpan(new LeadingMarginSpan.Standard(m.dp(14)), a, b, f); s.setSpan(new ForegroundColorSpan(m.dim), a, b, f); break;
        case Markdown.ITEM: s.setSpan(new LeadingMarginSpan.Standard(m.dp(4 + 14 * x.indent), m.dp(20 + 14 * x.indent)), a, b, f); break;
        case Markdown.LINK:
          links = true;
          s.setSpan(new ClickableSpan() {
            @Override public void onClick(android.view.View v) { m.web(x.link); }
            @Override public void updateDrawState(android.text.TextPaint p) { p.setColor(m.pri); p.setUnderlineText(true); }
          }, a, b, f);
          break;
      }
    }
    TextView t = m.tx("", sp, 0); t.setText(s); t.setLineSpacing(m.dp(3), 1f);
    if (links) { t.setMovementMethod(LinkMovementMethod.getInstance()); t.setHighlightColor(Fx.alpha(m.fg, .12f)); }
    return t;
  }
}
