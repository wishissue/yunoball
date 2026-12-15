package app.yunoball;

import android.graphics.BitmapFactory;
import java.io.IOException;
import java.io.InputStream;

/** Media.Web for the phone. Only a picture's first 64 KB is read: enough to know it is a picture and how big it is. */
final class MediaWeb implements Media.Web {
  private static boolean gone(IOException e) { String m = String.valueOf(e.getMessage()); return m.equals("server said 404") || m.equals("server said 410"); }

  @Override public String text(String u) throws IOException {
    try { return Sources.get(u); } catch (IOException e) { if (gone(e)) return null; throw e; }
  }
  @Override public int[] size(String u) throws IOException {
    try (InputStream in = Main.open(u)) {
      byte[] b = new byte[65536]; int n = 0;
      for (int r; n < b.length && (r = in.read(b, n, b.length - n)) > 0; ) n += r;
      BitmapFactory.Options o = new BitmapFactory.Options(); o.inJustDecodeBounds = true;
      BitmapFactory.decodeByteArray(b, 0, n, o);
      return o.outWidth > 0 && o.outHeight > 0 && o.outMimeType != null && o.outMimeType.startsWith("image/") ? new int[]{o.outWidth, o.outHeight} : null;
    } catch (IOException e) { if (gone(e)) return null; throw e; }
  }
}
