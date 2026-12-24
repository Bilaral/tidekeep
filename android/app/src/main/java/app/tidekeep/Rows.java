package app.tidekeep;

import android.content.Context;
import android.content.Intent;
import android.widget.RemoteViews;
import android.widget.RemoteViewsService;
import java.util.ArrayList;
import java.util.List;

/** The widget's scrolling list. */
public class Rows extends RemoteViewsService {
  @Override public RemoteViewsFactory onGetViewFactory(Intent i) { return new Factory(getApplicationContext()); }

  private static final class Factory implements RemoteViewsFactory {
    private final Context c;
    private List<Store.Task> all = new ArrayList<>();
    Factory(Context c) { this.c = c; }
    @Override public void onCreate() {}
    @Override public void onDataSetChanged() { all = Store.open(c); }
    @Override public void onDestroy() {}
    @Override public int getCount() { return Math.min(24, all.size()); }
    @Override public RemoteViews getViewAt(int n) {
      if (n >= all.size()) return null;
      Store.Task t = all.get(n);
      RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.widget_row);
      TankWidget.fill(c, v, t);
      v.setOnClickFillInIntent(R.id.row, new Intent().putExtra("id", t.id));
      v.setOnClickFillInIntent(R.id.tick, new Intent().putExtra("id", t.id).putExtra("due", t.due).putExtra("tick", true));
      return v;
    }
    @Override public RemoteViews getLoadingView() { return null; }
    @Override public int getViewTypeCount() { return 1; }
    @Override public long getItemId(int n) { return n < all.size() ? all.get(n).id.hashCode() : n; }
    @Override public boolean hasStableIds() { return true; }
  }
}
