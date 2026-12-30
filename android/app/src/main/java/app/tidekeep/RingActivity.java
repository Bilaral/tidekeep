package app.tidekeep;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextClock;
import android.widget.TextView;

/** What you see when an alarm goes off, over the lock screen too. */
public class RingActivity extends Activity {
  private TextView title;
  private final Runnable close = this::finish;

  @SuppressWarnings("deprecation")
  @Override protected void onCreate(Bundle b) {
    super.onCreate(b);
    if (Build.VERSION.SDK_INT >= 27) { setShowWhenLocked(true); setTurnScreenOn(true); }
    else getWindow().addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED | WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON);
    getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    LinearLayout box = new LinearLayout(this);
    box.setOrientation(LinearLayout.VERTICAL);
    box.setGravity(Gravity.CENTER);
    box.setPadding(dp(28), dp(48), dp(28), dp(48));
    box.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[] {Color.rgb(47, 143, 163), Color.rgb(16, 52, 74), Color.rgb(18, 10, 8)}));
    TextClock clock = new TextClock(this);
    clock.setFormat12Hour("h:mm");
    clock.setFormat24Hour("H:mm");
    clock.setTextSize(84);
    clock.setTextColor(Color.WHITE);
    clock.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
    clock.setGravity(Gravity.CENTER);
    box.addView(clock, row(0));
    title = new TextView(this);
    title.setTextSize(26);
    title.setTextColor(Color.WHITE);
    title.setGravity(Gravity.CENTER);
    title.setMaxLines(5);
    box.addView(title, row(12));
    box.addView(button(R.string.alarm_stop, Color.rgb(181, 32, 43), Color.WHITE, RingService.STOP), row(56));
    box.addView(button(R.string.alarm_snooze, Color.rgb(241, 230, 216), Color.rgb(23, 16, 14), RingService.SNOOZE), row(14));
    setContentView(box);
    RingService.ended = close;
  }

  @Override protected void onNewIntent(Intent i) { super.onNewIntent(i); setIntent(i); }

  @Override protected void onResume() {
    super.onResume();
    String t = RingService.ringing;
    if (t == null) { finish(); return; }
    title.setText(t);
  }

  @Override protected void onDestroy() { if (RingService.ended == close) RingService.ended = null; super.onDestroy(); }

  private Button button(int words, int ground, int ink, String what) {
    Button x = new Button(this);
    x.setText(words);
    x.setTextSize(20);
    x.setAllCaps(false);
    x.setTextColor(ink);
    x.setMinHeight(dp(68));
    GradientDrawable g = new GradientDrawable();
    g.setColor(ground);
    g.setCornerRadius(dp(18));
    x.setBackground(g);
    x.setOnClickListener(v -> { startService(new Intent(this, RingService.class).setAction(what)); finish(); });
    return x;
  }

  private LinearLayout.LayoutParams row(int top) { LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2); p.topMargin = dp(top); return p; }
  private int dp(int n) { return Math.round(n * getResources().getDisplayMetrics().density); }
}
