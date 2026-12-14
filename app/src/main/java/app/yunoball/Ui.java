package app.yunoball;

import android.content.Context;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

/** A row that moves children to the next line instead of cutting them off. */
class Wrap extends ViewGroup {
  final int gx, gy; boolean centre;
  Wrap(Context c, int gapX, int gapY) { super(c); gx = gapX; gy = gapY; }
  @Override protected void onMeasure(int wSpec, int hSpec) {
    int max = MeasureSpec.getMode(wSpec) == MeasureSpec.UNSPECIFIED ? Integer.MAX_VALUE : MeasureSpec.getSize(wSpec) - getPaddingLeft() - getPaddingRight();
    int x = 0, y = 0, line = 0, widest = 0;
    for (int i = 0; i < getChildCount(); i++) {
      View v = getChildAt(i); if (v.getVisibility() == GONE) continue;
      int fixed = v.getLayoutParams().width; // a child with a set width keeps it
      int ws = fixed > 0 ? MeasureSpec.makeMeasureSpec(fixed, MeasureSpec.EXACTLY) : MeasureSpec.makeMeasureSpec(max, max == Integer.MAX_VALUE ? MeasureSpec.UNSPECIFIED : MeasureSpec.AT_MOST);
      v.measure(ws, MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
      int w = v.getMeasuredWidth(), h = v.getMeasuredHeight();
      if (x > 0 && x + gx + w > max) { y += line + gy; x = 0; line = 0; }
      x += (x > 0 ? gx : 0) + w; line = Math.max(line, h); widest = Math.max(widest, x);
    }
    setMeasuredDimension(resolveSize(widest + getPaddingLeft() + getPaddingRight(), wSpec), resolveSize(y + line + getPaddingTop() + getPaddingBottom(), hSpec));
  }
  @Override protected void onLayout(boolean ch, int l, int t, int r, int b) {
    int max = r - l - getPaddingLeft() - getPaddingRight(), y = getPaddingTop(), i = 0, n = getChildCount();
    while (i < n) {
      int j = i, w = 0, h = 0;
      for (; j < n; j++) {
        View v = getChildAt(j); if (v.getVisibility() == GONE) continue;
        int add = v.getMeasuredWidth() + (w > 0 ? gx : 0);
        if (w > 0 && w + add > max) break;
        w += add; h = Math.max(h, v.getMeasuredHeight());
      }
      int x = getPaddingLeft() + (centre ? Math.max(0, (max - w) / 2) : 0);
      for (; i < j; i++) { View v = getChildAt(i); if (v.getVisibility() == GONE) continue; v.layout(x, y, x + v.getMeasuredWidth(), y + v.getMeasuredHeight()); x += v.getMeasuredWidth() + gx; }
      y += h + gy;
    }
  }
}

/** Text that gets a little smaller to stay on one line, and only then wraps. It never ends in "…". */
class FitText extends TextView {
  private float full; private final float min;
  FitText(Context c, float minSp) { super(c); min = minSp; }
  @Override protected void onMeasure(int wSpec, int hSpec) {
    if (full == 0) full = getTextSize();
    int room = MeasureSpec.getSize(wSpec) - getPaddingLeft() - getPaddingRight();
    if (MeasureSpec.getMode(wSpec) != MeasureSpec.UNSPECIFIED && room > 0) {
      float low = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, min, getResources().getDisplayMetrics()), size = full;
      android.text.TextPaint tp = new android.text.TextPaint(getPaint()); tp.setTextSize(size);
      while (size > low && tp.measureText(getText().toString()) > room) { size -= 1; tp.setTextSize(size); }
      if (size != getTextSize()) setTextSize(TypedValue.COMPLEX_UNIT_PX, size);
    }
    super.onMeasure(wSpec, hSpec);
  }
}
