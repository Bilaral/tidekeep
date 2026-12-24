package app.tidekeep;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.RemoteViews;
import java.util.List;

/** Your reef on the Home screen, with the next tasks swimming over it. */
public class TankWidget extends AppWidgetProvider {
  static final String TAP = "app.tidekeep.TAP";

  static void redraw(Context c) {
    AppWidgetManager m = AppWidgetManager.getInstance(c);
    for (int id : m.getAppWidgetIds(new ComponentName(c, TankWidget.class))) draw(c, m, id);
  }

  @Override public void onUpdate(Context c, AppWidgetManager m, int[] ids) { for (int id : ids) draw(c, m, id); Clock.next(c); }
  @Override public void onAppWidgetOptionsChanged(Context c, AppWidgetManager m, int id, Bundle o) { draw(c, m, id); }

  @Override public void onReceive(Context c, Intent i) {
    if (!TAP.equals(i.getAction())) { super.onReceive(c, i); return; }
    String id = i.getStringExtra("id");
    if (!Store.safe(id)) return;
    Store.tick(c, id, i.getStringExtra("due"));
    redraw(c);
    Clock.next(c);
  }

  private static PendingIntent app(Context c, int n, boolean tank) { return PendingIntent.getActivity(c, n, new Intent(c, MainActivity.class).setAction(tank ? "tank" : "open").putExtra("tank", tank), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE); }

  private static void draw(Context c, AppWidgetManager m, int id) {
    Bundle o = m.getAppWidgetOptions(id);
    int w = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 250), h = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 250);
    List<Store.Task> all = Store.open(c);
    boolean small = w < 220 || h < 150;
    RemoteViews v = new RemoteViews(c.getPackageName(), small ? R.layout.widget_small : R.layout.widget);
    Bitmap reef = Store.art(c, "reef.jpg");
    if (reef != null) v.setImageViewBitmap(R.id.reef, reef);
    v.setOnClickPendingIntent(R.id.root, app(c, 11, false));
    int now = 0;
    for (Store.Task t : all) if (Store.late(t) || Store.when(c, t).startsWith("Today")) now++;
    if (small) {
      boolean any = !all.isEmpty();
      v.setViewVisibility(R.id.tick, any ? View.VISIBLE : View.GONE);
      v.setViewVisibility(R.id.pet, any && h >= 110 ? View.VISIBLE : View.GONE);
      if (any) {
        Store.Task t = all.get(0);
        fill(c, v, t);
        Intent tick = new Intent(c, TankWidget.class).setAction(TAP).setData(Uri.parse("tidekeep:" + t.id)).putExtra("id", t.id).putExtra("due", t.due);
        v.setOnClickPendingIntent(R.id.tick, PendingIntent.getBroadcast(c, 12, tick, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));
        v.setOnClickPendingIntent(R.id.root, PendingIntent.getActivity(c, 13, new Intent(c, MainActivity.class).setData(Uri.parse("tidekeep:" + t.id)).putExtra("task", t.id), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));
      } else { v.setTextViewText(R.id.title, "All clear"); v.setTextViewText(R.id.when, "Nothing waiting"); }
    } else {
      v.setTextViewText(R.id.head, now == 0 ? "Nothing due today" : now == 1 ? "1 task today" : now + " tasks today");
      v.setOnClickPendingIntent(R.id.tank, app(c, 14, true));
      v.setRemoteAdapter(R.id.list, new Intent(c, Rows.class).setData(Uri.parse("tidekeep:rows/" + id)));
      v.setEmptyView(R.id.list, R.id.empty);
      v.setPendingIntentTemplate(R.id.list, PendingIntent.getActivity(c, 15, new Intent(c, Tap.class), PendingIntent.FLAG_UPDATE_CURRENT | (android.os.Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0)));
    }
    m.updateAppWidget(id, v);
    if (!small) m.notifyAppWidgetViewDataChanged(id, R.id.list);
  }

  static void fill(Context c, RemoteViews v, Store.Task t) {
    v.setTextViewText(R.id.title, t.title);
    v.setTextViewText(R.id.when, Store.when(c, t));
    v.setTextColor(R.id.when, Store.late(t) ? 0xFFFFC9A6 : 0xFFD3E9EA);
    Bitmap b = Store.safe(t.id) ? Store.art(c, t.id + ".png") : null;
    if (b != null) v.setImageViewBitmap(R.id.pet, b); else v.setImageViewResource(R.id.pet, R.drawable.note);
    v.setContentDescription(R.id.tick, "Done, " + t.title);
  }
}
