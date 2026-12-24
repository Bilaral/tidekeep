package app.tidekeep;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;

/** A tap on a row of the widget. Never shows anything itself: it ticks the task, or opens it in the app. */
public class Tap extends Activity {
  @Override protected void onCreate(Bundle b) {
    super.onCreate(b);
    Intent i = getIntent();
    String id = i.getStringExtra("id");
    if (Store.safe(id)) {
      if (i.getBooleanExtra("tick", false)) { Store.tick(this, id, i.getStringExtra("due")); TankWidget.redraw(this); Clock.next(this); }
      else startActivity(new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).putExtra("task", id));
    }
    finish();
  }
}
