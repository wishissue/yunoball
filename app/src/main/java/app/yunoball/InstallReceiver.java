package app.yunoball;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Android's answers about installs, the Cancel button on the download notification, and "Yunoball was just updated". */
public class InstallReceiver extends BroadcastReceiver {
  static final String RESULT = "app.yunoball.INSTALL_RESULT", CANCEL = "app.yunoball.CANCEL";
  @Override public void onReceive(Context c, Intent i) {
    Installer.init(c);
    String a = i.getAction();
    if (RESULT.equals(a)) Installer.result(i);
    else if (CANCEL.equals(a)) { String id = i.getStringExtra("id"); if (id != null) Installer.cancel(id); }
    else if (Intent.ACTION_MY_PACKAGE_REPLACED.equals(a)) { Updates.schedule(c); Widgets.scheduleIfAny(c); Widgets.refreshAll(c); Notes.selfUpdated(c); }
  }
}
