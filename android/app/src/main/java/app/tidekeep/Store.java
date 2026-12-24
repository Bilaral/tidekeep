package app.tidekeep;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** What the app last handed over, kept in private storage so the widget and reminders work with no internet and the app closed. */
final class Store {
  static final class Task { String id, title, due, time; }

  static SharedPreferences prefs(Context c) { return c.getSharedPreferences("tank", Context.MODE_PRIVATE); }

  static JSONArray ticks(Context c) {
    try { return new JSONArray(prefs(c).getString("ticks", "[]")); } catch (JSONException e) { return new JSONArray(); }
  }

  /** A tick waits here until the app opens and finishes the task for real. */
  static synchronized void tick(Context c, String id, String due) {
    JSONArray a = ticks(c);
    try {
      for (int i = 0; i < a.length(); i++) if (a.getJSONObject(i).getString("id").equals(id)) return;
      a.put(new JSONObject().put("id", id).put("due", due));
    } catch (JSONException e) { return; }
    prefs(c).edit().putString("ticks", a.toString()).commit();
  }

  static synchronized void untick(Context c, String id) {
    JSONArray a = ticks(c), b = new JSONArray();
    for (int i = 0; i < a.length(); i++) { JSONObject o = a.optJSONObject(i); if (o != null && !id.equals(o.optString("id"))) b.put(o); }
    prefs(c).edit().putString("ticks", b.toString()).commit();
  }

  static List<Task> open(Context c) {
    List<Task> out = new ArrayList<>();
    String gone = ticks(c).toString();
    try {
      JSONArray a = new JSONObject(prefs(c).getString("data", "{\"tasks\":[]}")).getJSONArray("tasks");
      for (int i = 0; i < a.length(); i++) {
        JSONObject o = a.getJSONObject(i);
        Task t = new Task();
        t.id = o.getString("id"); t.title = o.getString("title"); t.due = o.optString("due"); t.time = o.optString("time");
        if (!gone.contains("\"id\":" + JSONObject.quote(t.id))) out.add(t);
      }
    } catch (JSONException e) { /* nothing handed over yet */ }
    return out;
  }

  static LocalTime daily(Context c) {
    try { return LocalTime.parse(new JSONObject(prefs(c).getString("data", "{}")).optString("daily", "09:00")); } catch (Exception e) { return LocalTime.of(9, 0); }
  }

  static LocalDate day(Task t) { try { return LocalDate.parse(t.due); } catch (Exception e) { return null; } }
  static LocalTime clock(Task t) { try { return LocalTime.parse(t.time); } catch (Exception e) { return null; } }

  static boolean late(Task t) { LocalDate d = day(t); return d != null && d.isBefore(LocalDate.now()); }

  static String when(Context c, Task t) {
    LocalDate d = day(t);
    LocalTime h = clock(t);
    String at = h == null ? "" : " " + h.format(DateTimeFormatter.ofPattern(android.text.format.DateFormat.is24HourFormat(c) ? "H:mm" : "h:mm a", Locale.getDefault()));
    if (d == null) return "Any time";
    long n = ChronoUnit.DAYS.between(LocalDate.now(), d);
    if (n < 0) return n == -1 ? "1 day late" : -n + " days late";
    if (n == 0) return "Today" + at;
    if (n == 1) return "Tomorrow" + at;
    return d.format(DateTimeFormatter.ofPattern(n < 7 ? "EEEE" : "MMM d", Locale.getDefault())) + at;
  }

  static File dir(Context c) { File f = new File(c.getFilesDir(), "art"); f.mkdirs(); return f; }
  static boolean safe(String id) { return id != null && id.matches("[A-Za-z0-9_-]{1,80}"); }

  static void art(Context c, String name, byte[] b) throws IOException {
    File to = new File(dir(c), name), tmp = new File(dir(c), name + ".new");
    try (FileOutputStream o = new FileOutputStream(tmp)) { o.write(b); }
    if (!tmp.renameTo(to)) throw new IOException("could not keep " + name);
  }

  static Bitmap art(Context c, String name) { return BitmapFactory.decodeFile(new File(dir(c), name).getPath()); }

  /** Pictures of tasks that no longer exist are dropped. */
  static void tidy(Context c) {
    String all = prefs(c).getString("data", "");
    File[] fs = dir(c).listFiles();
    if (fs != null) for (File f : fs) { String n = f.getName(); if (n.endsWith(".png") && !all.contains("\"" + n.substring(0, n.length() - 4) + "\"")) f.delete(); }
  }

  private Store() {}
}
