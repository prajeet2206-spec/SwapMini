package in.swapmini.prints;

import static org.junit.Assert.*;

import android.graphics.*;
import android.view.*;
import android.widget.*;
import java.io.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.*;

@Config(
    sdk = {34, 35},
    qualifiers = "w360dp-h760dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@RunWith(RobolectricTestRunner.class)
public class UITest {
  void snap(Main a, String name) throws Exception {
    View v = a.root;
    int w = 720, h = 1520;
    v.measure(
        View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
        View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
    v.layout(0, 0, w, h);
    Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
    v.draw(new Canvas(b));
    if (Boolean.getBoolean("recordUI"))
      try (FileOutputStream out =
          new FileOutputStream("ui-" + name + "-" + android.os.Build.VERSION.SDK_INT + ".png")) {
        b.compress(Bitmap.CompressFormat.PNG, 100, out);
      }
  }

  TextView find(View v, String s) {
    if (v instanceof TextView && ((TextView) v).getText().toString().equals(s)) return (TextView) v;
    if (v instanceof ViewGroup) {
      ViewGroup g = (ViewGroup) v;
      for (int i = 0; i < g.getChildCount(); i++) {
        TextView t = find(g.getChildAt(i), s);
        if (t != null) return t;
      }
    }
    return null;
  }

  @Test
  public void launch() throws Exception {
    try (ActivityController<Main> ctl = Robolectric.buildActivity(Main.class).setup()) {
      Main a = ctl.get();
      assertTrue(a.plan.sample);
      snap(a, "home");
      find(a.root, "Try next swap").performClick();
      find(a.root, "Try next swap").performClick();
      assertEquals(2, a.plan.done);
      assertEquals(21, a.plan.next().layer);
      snap(a, "next");
      a.nav.getChildAt(1).performClick();
      snap(a, "swaps");
      a.nav.getChildAt(2).performClick();
      snap(a, "printer");
      a.connect.performClick();
      assertNotNull(a.ip.getError());
      a.nav.getChildAt(3).performClick();
      snap(a, "guide");
      assertTrue(a.getResources().openRawResource(R.raw.bbl_ca).read() > 0);
      a.io.submit(() -> {}).get();
    }
    try (ActivityController<Main> ctl = Robolectric.buildActivity(Main.class).setup()) {
      Main a = ctl.get();
      assertEquals(2, a.plan.done);
      a.advance(1);
      assertEquals(1, a.plan.done);
      a.advance(5);
      snap(a, "end");
    }
  }

  @Test
  public void alerts() throws Exception {
    try (ActivityController<Main> ctl = Robolectric.buildActivity(Main.class).setup()) {
      Main a = ctl.get();
      Plan p =
          Plan.parse(
              new ByteArrayInputStream(
                  "T1\n; layer num/total_layer_count: 14/20\nT0\nT1".getBytes("UTF-8")));
      p.file = "Test.gcode";
      p.names[0] = "Orange";
      a.replace(p);
      Watch w = Robolectric.setupService(Watch.class);
      try {
        w.apply(
            new org.json.JSONObject()
                .put("layer_num", 12)
                .put("total_layer_num", 20)
                .put("gcode_state", "RUNNING"));
        a.show(2);
        assertTrue(a.linkButton.isEnabled());
        Watch.pair(p);
        w.apply(new org.json.JSONObject().put("layer_num", 13));
        a.refresh();
        assertTrue(a.details.getText().toString().contains("1 layer"));
        android.app.NotificationManager manager =
            a.getSystemService(android.app.NotificationManager.class);
        org.robolectric.shadows.ShadowNotificationManager shadow =
            org.robolectric.Shadows.shadowOf(manager);
        assertTrue(
            shadow
                .getNotification(32)
                .extras
                .getCharSequence("android.title")
                .toString()
                .contains("Orange"));
        w.apply(new org.json.JSONObject().put("layer_num", 14).put("gcode_state", "PAUSE"));
        a.refresh();
        snap(a, "pause");
        assertTrue(
            shadow
                .getNotification(32)
                .extras
                .getCharSequence("android.title")
                .toString()
                .contains("paused"));
        assertTrue(a.details.getText().toString().contains("Orange"));
        assertEquals(0, p.done);
        w.apply(new org.json.JSONObject().put("total_layer_num", 27));
        assertFalse(Watch.linked());
      } finally {
        w.onDestroy();
      }
    }
  }
}
