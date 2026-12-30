package app.tidekeep;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

/** Wakes up for the next thing only: a task's time, the daily summary, or midnight, when "Tomorrow" becomes "Today". */
public class Clock extends BroadcastReceiver {
  @Override public void onReceive(Context c, Intent i) {
    if (Alarms.RING.equals(i.getAction())) { Alarms.ring(c); return; }
    if ("app.tidekeep.TICK".equals(i.getAction())) say(c);
    TankWidget.redraw(c);
    next(c);
  }

  private static long ms(LocalDateTime t) { return t.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(); }

  static void next(Context c) {
    LocalDateTime now = LocalDateTime.now(), at = now.toLocalDate().plusDays(1).atTime(0, 0, 5), d = now.toLocalDate().atTime(Store.daily(c));
    if (d.isAfter(now) && d.isBefore(at)) at = d;
    for (Store.Task t : Store.open(c)) if (Store.day(t) != null && Store.clock(t) != null) { LocalDateTime x = Store.day(t).atTime(Store.clock(t)); if (x.isAfter(now) && x.isBefore(at)) at = x; }
    LocalDateTime k = Alarms.nextCheck(c, now);
    if (k != null && k.isBefore(at)) at = k;
    PendingIntent p = PendingIntent.getBroadcast(c, 1, new Intent(c, Clock.class).setAction("app.tidekeep.TICK"), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    c.getSystemService(AlarmManager.class).setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, ms(at), p);
    Alarms.set(c);
  }

  /** Everything that came up since the last wake, but never older than six hours. */
  private static void say(Context c) {
    long now = System.currentTimeMillis(), last = Math.max(Store.prefs(c).getLong("said", now), now - 6 * 3600_000L);
    if (!Store.prefs(c).contains("said")) last = now - 60_000L;
    Store.prefs(c).edit().putLong("said", now).commit();
    LocalDate today = LocalDate.now();
    List<Store.Task> all = Store.open(c), due = new ArrayList<>();
    for (Store.Task t : all) {
      LocalDate d = Store.day(t);
      if (d != null && !d.isAfter(today)) due.add(t);
      if (d != null && Store.clock(t) != null) { long x = ms(d.atTime(Store.clock(t))); if (x > last && x <= now && !Alarms.has(c, t.id, d.atTime(Store.clock(t)))) post(c, t.id.hashCode(), t.title, "Due now", t.id); }
    }
    for (LocalTime k : Alarms.checks(c)) { long x = ms(today.atTime(k)); if (x > last && x <= now) { post(c, 3, "Time to check in", "How are you doing?", "#mind"); break; } }
    long d = ms(today.atTime(Store.daily(c)));
    if (d > last && d <= now && !due.isEmpty()) {
      StringBuilder s = new StringBuilder();
      for (int i = 0; i < Math.min(5, due.size()); i++) s.append(i > 0 ? "\n" : "").append(due.get(i).title);
      if (due.size() > 5) s.append("\nand ").append(due.size() - 5).append(" more");
      post(c, 1, due.size() == 1 ? "1 task for today" : due.size() + " tasks for today", s.toString(), null);
    }
  }

  private static void post(Context c, int n, String title, String text, String task) {
    NotificationManager m = c.getSystemService(NotificationManager.class);
    if (!m.areNotificationsEnabled()) return;
    m.createNotificationChannel(new NotificationChannel("tasks", "Task reminders", NotificationManager.IMPORTANCE_DEFAULT));
    m.notify(n, new Notification.Builder(c, "tasks").setSmallIcon(R.drawable.note).setColor(0xFF117A70).setContentTitle(title).setContentText(text.replace('\n', ',')).setStyle(new Notification.BigTextStyle().bigText(text)).setAutoCancel(true)
        .setVisibility(Notification.VISIBILITY_PRIVATE)
        .setContentIntent(PendingIntent.getActivity(c, n, new Intent(c, MainActivity.class).putExtra("task", task), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE)).build());
  }
}
