package app.yunoball;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;

/** Each theme's own corner and badge shapes. Indices follow Main.TN. */
final class Shapes {
  private static final int MONO = 0, COCOA = 1, CLAY = 2, FOREST = 3, OCEAN = 4, YELLOW = 5;

  /** Corner radii for theme t, from the radius the layout asked for: top-left, top-right, bottom-right, bottom-left (x,y pairs). */
  static float[] radii(int t, float r) {
    float tl = r, tr = r, br = r, bl = r;
    boolean card = r >= 16; // small things stay even, so they still read as buttons and fields
    if (t == COCOA) { // a mug: neat rim, round base
      if (card) { tl = tr = r * .45f; br = bl = r * 1.3f; } else tl = tr = br = bl = r * .7f;
    } else if (t == CLAY) tl = tr = br = bl = r * .7f;
    else if (t == FOREST && card) { tl = br = r * 1.3f; tr = bl = r * .4f; } // a leaf
    else if (t == OCEAN) { // a swell: high round crest, flatter base
      if (card) { tl = tr = r * 1.5f; br = bl = r * .55f; } else tl = tr = br = bl = r * 1.15f;
    } else if (t == YELLOW) tl = tr = br = bl = r * (card ? 1.3f : 1.15f); // soft and sunny
    return new float[]{tl, tl, tr, tr, br, br, bl, bl};
  }

  /** The shape behind a lone icon: circle, squircle, leaf, drop or scalloped sun. */
  static Drawable badge(final int t, final int color) {
    return new Drawable() {
      private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
      { p.setColor(color); }
      @Override public void draw(Canvas c) {
        Rect b = getBounds(); float w = b.width(), h = b.height(), s = Math.min(w, h) / 2f;
        RectF box = new RectF(b.centerX() - s, b.centerY() - s, b.centerX() + s, b.centerY() + s);
        Path path = new Path();
        if (t == COCOA) path.addRoundRect(box, s * .7f, s * .7f, Path.Direction.CW);
        else if (t == FOREST) { float n = s * .3f; path.addRoundRect(box, new float[]{s, s, n, n, s, s, n, n}, Path.Direction.CW); }
        else if (t == OCEAN) { float n = s * .2f; path.addRoundRect(box, new float[]{n, n, s, s, s, s, s, s}, Path.Direction.CW); }
        else if (t == YELLOW) path = Art.cookie(box.centerX(), box.centerY(), s * .95f, 9, .07f, 0);
        else path.addOval(box, Path.Direction.CW);
        c.drawPath(path, p);
      }
      @Override public void getOutline(Outline o) { if (t == MONO || t == CLAY) o.setOval(getBounds()); }
      @Override public void setAlpha(int a) { p.setAlpha(a); }
      @Override public void setColorFilter(ColorFilter f) { p.setColorFilter(f); }
      @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    };
  }
}
