package app.tidekeep;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** The alarms that wake you up. Only the next one is handed to the phone. It hands over the one after that when it rings. */
final class Alarms {
  static final String RING = "app.tidekeep.RING";
  private static final long FRESH = 10 * 60_000L;

  static final class Next { long at; final Set<String> titles = new LinkedHashSet<>(); String title() { return String.join(", ", titles); } }

  static long ms(String on) {
    try { return LocalDateTime.parse(on).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(); } catch (Exception e) { return 0; }
  }

  private static JSONObject data(Context c) {
    try { return new JSONObject(Store.prefs(c).getString("data", "{}")); } catch (JSONException e) { return new JSONObject(); }
  }

  /** Has this task's turn already been ticked from the widget? */
  private static boolean ticked(JSONArray ticks, String id, String on) {
    for (int i = 0; i < ticks.length(); i++) {
      JSONObject t = ticks.optJSONObject(i);
      if (t != null && t.optString("id").equals(id) && on.compareTo(t.optString("due") + "U") < 0) return true;
    }
    return false;
  }

  /** The first alarm after this moment, with everything that rings in the same minute. */
  static Next after(Context c, long from) {
    Next n = new Next();
    JSONArray a = data(c).optJSONArray("alarms"), ticks = Store.ticks(c);
    if (a != null) for (int i = 0; i < a.length(); i++) {
      JSONObject o = a.optJSONObject(i);
      if (o != null && !ticked(ticks, o.optString("id"), o.optString("on"))) add(n, ms(o.optString("on")), o.optString("title"), from);
    }
    add(n, Store.prefs(c).getLong("snoozeAt", 0), Store.prefs(c).getString("snooze", "Alarm"), from);
    return n.at == 0 ? null : n;
  }

  private static void add(Next n, long at, String title, long from) {
    if (at <= from || n.at != 0 && at > n.at) return;
    if (at != n.at) n.titles.clear();
    n.at = at;
    n.titles.add(title);
  }

  /** Task alarms that ring by themselves don't also need the ordinary reminder. */
  static boolean has(Context c, String id, LocalDateTime at) {
    JSONArray a = data(c).optJSONArray("alarms");
    long x = at.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
    if (a != null) for (int i = 0; i < a.length(); i++) { JSONObject o = a.optJSONObject(i); if (o != null && o.optString("id").equals(id) && ms(o.optString("on")) == x) return true; }
    return false;
  }

  static List<LocalTime> checks(Context c) {
    List<LocalTime> out = new ArrayList<>();
    JSONArray a = data(c).optJSONArray("checks");
    if (a != null) for (int i = 0; i < a.length(); i++) try { out.add(LocalTime.parse(a.optString(i))); } catch (Exception e) { /* not a time */ }
    return out;
  }

  static boolean allowed(Context c) {
    return Build.VERSION.SDK_INT < 31 || c.getSystemService(AlarmManager.class).canScheduleExactAlarms();
  }

  static void set(Context c) {
    AlarmManager m = c.getSystemService(AlarmManager.class);
    Intent i = new Intent(c, Clock.class).setAction(RING);
    // the same button is reused, so setting a new time takes the old one away
    PendingIntent p = PendingIntent.getBroadcast(c, 2, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    long rung = Store.prefs(c).getLong("rung", 0), now = System.currentTimeMillis();
    // one that just came up but hasn't rung yet still counts, and the phone then delivers it at once
    Next n = after(c, Math.max(rung > now ? 0 : rung, now - FRESH));
    m.cancel(p);
    Store.prefs(c).edit().putLong("nextAt", n == null ? 0 : n.at).putString("next", n == null ? "" : n.title()).commit();
    if (n == null || !allowed(c)) return;
    PendingIntent open = PendingIntent.getActivity(c, 3, new Intent(c, MainActivity.class), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    try { m.setAlarmClock(new AlarmManager.AlarmClockInfo(n.at, open), p); } catch (SecurityException e) { /* turned off in the phone's settings. The app says so */ }
  }

  /** The phone just woke up for an alarm. */
  static void ring(Context c) {
    long at = Store.prefs(c).getLong("nextAt", 0), now = System.currentTimeMillis();
    String title = Store.prefs(c).getString("next", "");
    if (at != 0 && at <= now + 1000 && now - at < FRESH) {
      Store.prefs(c).edit().putLong("rung", at).commit();
      c.startForegroundService(new Intent(c, RingService.class).setAction(RING).putExtra("title", title));
    }
    set(c);
  }

  static void snooze(Context c, String title, long wait) {
    Store.prefs(c).edit().putLong("snoozeAt", System.currentTimeMillis() + wait).putString("snooze", title).commit();
    set(c);
  }

  static LocalDateTime nextCheck(Context c, LocalDateTime now) {
    LocalDateTime best = null;
    for (LocalTime t : checks(c)) { LocalDateTime x = LocalDate.now().atTime(t); if (x.isAfter(now) && (best == null || x.isBefore(best))) best = x; }
    return best;
  }

  private Alarms() {}
}
