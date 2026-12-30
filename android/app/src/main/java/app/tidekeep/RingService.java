package app.tidekeep;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.media.AudioAttributes;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.media.RingtoneManager;
import android.media.ToneGenerator;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.os.VibrationEffect;
import android.os.Vibrator;

/** Rings until it is stopped or snoozed, or for ten minutes. */
public class RingService extends Service {
  static final String STOP = "app.tidekeep.STOP", SNOOZE = "app.tidekeep.SNOOZE";
  static final long NAP = 9 * 60_000L;
  private static final long LIMIT = 10 * 60_000L;
  static volatile String ringing;
  static volatile Runnable ended;

  private final Handler hand = new Handler(Looper.getMainLooper());
  private MediaPlayer player;
  private ToneGenerator tone;
  private PowerManager.WakeLock awake;
  private float loud = 0.25f;

  @Override public IBinder onBind(Intent i) { return null; }

  @Override public int onStartCommand(Intent i, int flags, int id) {
    String what = i == null ? STOP : i.getAction();
    if (Alarms.RING.equals(what)) {
      String t = i.getStringExtra("title");
      start(t == null || t.isEmpty() ? "Alarm" : t);
      return START_NOT_STICKY;
    }
    if (SNOOZE.equals(what) && ringing != null) Alarms.snooze(this, ringing, NAP);
    stopSelf();
    return START_NOT_STICKY;
  }

  private void start(String title) {
    ringing = title;
    show(title);
    if (awake == null) {
      awake = getSystemService(PowerManager.class).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "tidekeep:alarm");
      awake.acquire(LIMIT + 5000);
    }
    hand.removeCallbacksAndMessages(null);
    hand.postDelayed(this::stopSelf, LIMIT);
    quiet();
    loud = 0.25f;
    sound();
    getSystemService(Vibrator.class).vibrate(VibrationEffect.createWaveform(new long[] {0, 600, 500, 600, 1100}, 0), new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build());
  }

  private void show(String title) {
    NotificationManager m = getSystemService(NotificationManager.class);
    NotificationChannel ch = new NotificationChannel("alarms", "Alarms", NotificationManager.IMPORTANCE_HIGH);
    ch.setSound(null, null);
    ch.enableVibration(false);
    ch.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
    m.createNotificationChannel(ch);
    PendingIntent full = PendingIntent.getActivity(this, 4, new Intent(this, RingActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_USER_ACTION), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    Notification n = new Notification.Builder(this, "alarms").setSmallIcon(R.drawable.note).setColor(0xFFB5202B).setContentTitle(title).setContentText("Alarm").setCategory(Notification.CATEGORY_ALARM).setVisibility(Notification.VISIBILITY_PUBLIC).setOngoing(true)
        .setContentIntent(full).setFullScreenIntent(full, true)
        .addAction(new Notification.Action.Builder(null, "Snooze", act(this, SNOOZE)).build())
        .addAction(new Notification.Action.Builder(null, "Stop", act(this, STOP)).build()).build();
    if (Build.VERSION.SDK_INT >= 29) startForeground(2, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK); else startForeground(2, n);
  }

  static PendingIntent act(Context c, String what) {
    return PendingIntent.getService(c, 5, new Intent(c, RingService.class).setAction(what), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
  }

  private void sound() {
    for (int kind : new int[] {RingtoneManager.TYPE_ALARM, RingtoneManager.TYPE_RINGTONE, RingtoneManager.TYPE_NOTIFICATION}) {
      Uri u = RingtoneManager.getActualDefaultRingtoneUri(this, kind);
      if (u == null) u = RingtoneManager.getDefaultUri(kind);
      if (u == null) continue;
      MediaPlayer p = new MediaPlayer();
      try {
        p.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build());
        p.setDataSource(this, u);
        p.setLooping(true);
        p.setVolume(loud, loud);
        p.prepare();
        p.start();
        player = p;
        hand.postDelayed(this::louder, 2500);
        return;
      } catch (Exception e) { p.release(); }
    }
    // no sound of the phone's own could be opened, so it beeps
    try { tone = new ToneGenerator(AudioManager.STREAM_ALARM, ToneGenerator.MAX_VOLUME); beep(); } catch (RuntimeException e) { /* the buzz is still going */ }
  }

  private void beep() { if (tone == null) return; tone.startTone(ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD, 900); hand.postDelayed(this::beep, 1500); }

  /** Starts soft and is at full volume after about fifteen seconds. */
  private void louder() {
    if (player == null || loud >= 1f) return;
    loud = Math.min(1f, loud + 0.15f);
    try { player.setVolume(loud, loud); } catch (IllegalStateException e) { return; }
    hand.postDelayed(this::louder, 2500);
  }

  private void quiet() {
    if (player != null) { try { player.stop(); } catch (IllegalStateException e) { /* already quiet */ } player.release(); player = null; }
    if (tone != null) { tone.release(); tone = null; }
  }

  @Override public void onDestroy() {
    hand.removeCallbacksAndMessages(null);
    quiet();
    getSystemService(Vibrator.class).cancel();
    if (awake != null && awake.isHeld()) awake.release();
    ringing = null;
    Runnable r = ended;
    if (r != null) r.run();
    super.onDestroy();
  }
}
