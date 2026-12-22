package app.yunoball;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;
import android.os.Build;
import java.util.Locale;
import java.util.Set;

/** Every notification Yunoball posts: its own status icon, theme colour, a clear title and, where useful, a button. */
final class Notes {
  private Notes() {}
  static final int UPDATES = 1, PROGRESS = 2, FINISH = 3, MESSAGE = 4;

  private static NotificationManager nm(Context c) { return (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE); }

  @SuppressWarnings("deprecation")
  private static Notification.Builder base(Context c, String channel, int name, int importance) {
    Notification.Builder b;
    if (Build.VERSION.SDK_INT >= 26) {
      nm(c).createNotificationChannel(new NotificationChannel(channel, c.getString(name), importance));
      b = new Notification.Builder(c, channel);
    } else b = new Notification.Builder(c).setPriority(importance >= 4 ? Notification.PRIORITY_HIGH : importance <= 2 ? Notification.PRIORITY_LOW : Notification.PRIORITY_DEFAULT);
    int theme = Math.max(0, Math.min(Main.PAL.length - 1, c.getSharedPreferences("y", 0).getInt("theme", 0)));
    return b.setSmallIcon(R.drawable.ic_stat).setColor(Main.PAL[theme][0][8]).setOnlyAlertOnce(true);
  }

  private static PendingIntent open(Context c, int request, String extra, int value) {
    Intent i = new Intent(c, Main.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
    if (extra != null) i.putExtra(extra, value);
    return PendingIntent.getActivity(c, request, i, PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0));
  }

  private static Bitmap icon(Context c, String pkg) {
    try {
      Drawable d = c.getPackageManager().getApplicationIcon(pkg);
      int s = (int) (48 * c.getResources().getDisplayMetrics().density);
      Bitmap b = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888); d.setBounds(0, 0, s, s); d.draw(new Canvas(b)); return b;
    } catch (Exception e) { return null; }
  }

  private static void post(Context c, int id, Notification.Builder b) { try { nm(c).notify(id, b.build()); } catch (Exception e) { /* notifications are off */ } }
  static void cancel(Context c, int id) { nm(c).cancel(id); }

  private static Notification.Builder progress(Context c, String title, String text) {
    return base(c, "u2", R.string.channel_downloads, 2).setContentTitle(title).setContentText(text).setOngoing(true)
        .setCategory(Notification.CATEGORY_PROGRESS).setContentIntent(open(c, PROGRESS, null, 0));
  }
  static Notification starting(Context c) { return progress(c, "Yunoball", "Getting ready…").setProgress(100, 0, true).build(); }

  static String mb(long bytes) { return String.format(Locale.US, "%.1f MB", bytes / 1048576.0); }

  @SuppressWarnings("deprecation")
  static void downloading(Context c, String id, String name, long got, long total) {
    int pct = total > 0 ? (int) (got * 100 / total) : 0;
    Intent stop = new Intent(c, InstallReceiver.class).setAction(InstallReceiver.CANCEL).putExtra("id", id);
    PendingIntent pi = PendingIntent.getBroadcast(c, PROGRESS, stop, PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0));
    Notification.Builder b = progress(c, "Downloading " + name, total > 0 ? mb(got) + " of " + mb(total) : mb(got)).setProgress(100, pct, total <= 0)
        .addAction(new Notification.Action.Builder(R.drawable.ic_close, "Cancel", pi).build());
    if (total > 0) b.setSubText(pct + "%");
    post(c, PROGRESS, b);
  }
  static void installing(Context c, String id, String name) { post(c, PROGRESS, progress(c, "Installing " + name, "Almost done").setProgress(0, 0, true)); }

  static void finish(Context c, String name) {
    post(c, FINISH, base(c, "finish", R.string.channel_finish, 4).setContentTitle("Finish installing " + name).setContentText("Tap, then confirm in Android’s window.")
        .setAutoCancel(true).setContentIntent(open(c, FINISH, null, 0)));
  }

  static void installed(Context c, String name, String pkg) {
    Intent run = c.getPackageManager().getLaunchIntentForPackage(pkg);
    Notification.Builder b = base(c, "done", R.string.channel_done, 3).setContentTitle(name + " is installed").setContentText(run == null ? "Ready to use." : "Tap to open it.")
        .setAutoCancel(true).setContentIntent(run == null ? open(c, MESSAGE, "tab", 2)
            : PendingIntent.getActivity(c, pkg.hashCode(), run, PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0)));
    Bitmap big = icon(c, pkg); if (big != null) b.setLargeIcon(big);
    try { nm(c).notify(pkg, MESSAGE, b.build()); } catch (Exception e) { }
  }

  static void message(Context c, String text) {
    post(c, MESSAGE, base(c, "done", R.string.channel_done, 3).setContentTitle("Yunoball").setContentText(text).setStyle(new Notification.BigTextStyle().bigText(text))
        .setAutoCancel(true).setContentIntent(open(c, MESSAGE, null, 0)));
  }

  static void selfUpdated(Context c) {
    String v = ""; try { v = c.getPackageManager().getPackageInfo(c.getPackageName(), 0).versionName; } catch (Exception e) { }
    post(c, MESSAGE, base(c, "done", R.string.channel_done, 3).setContentTitle("Yunoball is up to date").setContentText("Now on version " + v + ". Tap to see what’s new.")
        .setAutoCancel(true).setContentIntent(open(c, MESSAGE, null, 0)));
  }

  @SuppressWarnings("deprecation")
  static void updates(Context c, Set<String> names) {
    int n = names.size();
    StringBuilder list = new StringBuilder(); int k = 0;
    for (String s : names) { if (k++ == 6) { list.append("\n+ ").append(n - 6).append(" more"); break; } if (k > 1) list.append('\n'); list.append("• ").append(s); }
    String title = n == 1 ? c.getString(R.string.notif_one_update) : c.getString(R.string.notif_n_updates, n);
    post(c, UPDATES, base(c, "u1", R.string.channel_updates, 3).setContentTitle(title).setContentText(android.text.TextUtils.join(", ", names))
        .setStyle(new Notification.BigTextStyle().bigText(list)).setCategory(Notification.CATEGORY_RECOMMENDATION).setAutoCancel(true).setContentIntent(open(c, UPDATES, "tab", 1))
        .addAction(new Notification.Action.Builder(R.drawable.ic_download, c.getString(R.string.notif_update_all), open(c, 10, "updateAll", 1)).build()));
  }
}
