package app.yunoball;

import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.Context;
import android.os.Bundle;

/** The one Yunoball widget. See Widgets. */
public class LiveWidget extends AppWidgetProvider {
  @Override public void onUpdate(Context c, AppWidgetManager m, int[] ids) { for (int id : ids) Widgets.push(c, m, id); }
  @Override public void onAppWidgetOptionsChanged(Context c, AppWidgetManager m, int id, Bundle o) { Widgets.push(c, m, id); }
  @Override public void onEnabled(Context c) { Widgets.schedule(c); }
  @Override public void onDisabled(Context c) { Widgets.unschedule(c); }
}
