package app.yunoball;

import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;

/** While something is downloading or installing, this keeps Android from shutting Yunoball down. */
public class DownloadService extends Service {
  private static DownloadService live;

  static void start(Context c) {
    try {
      Intent i = new Intent(c, DownloadService.class);
      if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(i); else c.startService(i);
    } catch (Exception e) { /* not allowed from the background: the download still runs */ }
  }
  /** Stops once the queue is empty. Always through the service itself, so it can't stop before it has started. */
  static void settle() {
    new Handler(Looper.getMainLooper()).post(new Runnable() { public void run() {
      if (Installer.busy()) return;
      if (live != null) live.end(); else if (Installer.app != null) Notes.cancel(Installer.app, Notes.PROGRESS);
    } });
  }
  private void end() { stopForeground(true); stopSelf(); Notes.cancel(this, Notes.PROGRESS); }

  @Override public void onCreate() { super.onCreate(); live = this; Installer.init(this); }
  @Override public void onDestroy() { super.onDestroy(); live = null; }
  @Override public IBinder onBind(Intent i) { return null; }
  @Override public int onStartCommand(Intent i, int flags, int startId) {
    try {
      if (Build.VERSION.SDK_INT >= 29) startForeground(Notes.PROGRESS, Notes.starting(this), ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC);
      else startForeground(Notes.PROGRESS, Notes.starting(this));
    } catch (Exception e) { stopSelf(); }
    if (!Installer.busy()) end();
    return START_NOT_STICKY;
  }
}
