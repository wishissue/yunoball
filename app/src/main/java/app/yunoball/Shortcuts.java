package app.yunoball;

import android.content.Context;
import android.content.Intent;
import android.content.pm.ShortcutInfo;
import android.content.pm.ShortcutManager;
import android.graphics.drawable.Icon;
import java.util.ArrayList;
import java.util.List;

/** The two entries under a long-press on Yunoball's launcher icon. Android 7.1 and newer. */
final class Shortcuts {
  private Shortcuts() {}

  static void set(Context c) {
    try {
      ShortcutManager sm = (ShortcutManager) c.getSystemService(Context.SHORTCUT_SERVICE); if (sm == null) return;
      List<ShortcutInfo> l = new ArrayList<ShortcutInfo>();
      l.add(one(c, "updates", c.getString(R.string.nav_updates), R.drawable.ic_shortcut_updates, 0, new Intent(c, Main.class).setAction(Intent.ACTION_VIEW).putExtra("tab", 1)));
      l.add(one(c, "search", c.getString(R.string.shortcut_search), R.drawable.ic_shortcut_search, 1, new Intent(c, Main.class).setAction(Intent.ACTION_VIEW).putExtra("search", 1)));
      sm.setDynamicShortcuts(l);
    } catch (RuntimeException e) { /* a launcher without shortcuts, or a locked user: nothing to add */ }
  }
  private static ShortcutInfo one(Context c, String id, String label, int icon, int rank, Intent i) {
    return new ShortcutInfo.Builder(c, id).setShortLabel(label).setIcon(Icon.createWithResource(c, icon)).setRank(rank).setIntent(i).build();
  }
}
