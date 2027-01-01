package in.swapmini.prints;

import android.app.*;
import android.content.*;
import android.os.*;
import java.io.*;
import java.util.concurrent.atomic.AtomicBoolean;
import javax.net.ssl.*;
import org.json.*;

public final class Watch extends Service {
  static final String MAIN = "monitor", ALERTS = "changes";
  static final String EXIT = "in.swapmini.prints.EXIT";
  static Watch active;
  static String note = "Disconnected";
  static volatile String pending;
  static boolean starting;

  static boolean running() {
    return active != null || starting;
  }

  static boolean live() {
    return active != null && active.online;
  }

  static Report data() {
    return live() ? active.last : null;
  }

  static boolean linked() {
    return live() && active.plan != null;
  }

  static void pair(Plan p) {
    if (active != null) {
      active.plan = p;
      active.alertFor = -1;
      active.notifications.cancel(32);
    }
  }

  static void updatePlan(Plan p) {
    if (linked()) active.plan = p;
  }

  private final Handler main = new Handler(Looper.getMainLooper());
  private NotificationManager notifications;
  private volatile PrinterLink link;
  private boolean online;
  private Plan plan;
  private int alertFor = -1;
  private final AtomicBoolean cancel = new AtomicBoolean();
  private Thread worker;
  private Report last = new Report();
  private long lastUI;
  private String lastText = "";
  private Runnable timeout =
      () -> {
        if (active == this && !cancel.get()) {
          connection("No recent status. Checking connection…");
          PrinterLink l = link;
          if (l != null) l.cancel();
        }
      };

  static void channels(Context c) {
    NotificationManager nm = c.getSystemService(NotificationManager.class);
    nm.createNotificationChannel(
        new NotificationChannel(MAIN, "Printer connection", NotificationManager.IMPORTANCE_LOW));
    NotificationChannel alert =
        new NotificationChannel(
            ALERTS, "Layer and pause alerts", NotificationManager.IMPORTANCE_HIGH);
    alert.enableVibration(true);
    nm.createNotificationChannel(alert);
  }

  private static Notification.Builder base(Context c, String channel, String title, String msg) {
    Intent open =
        new Intent(c, Main.class)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
    return new Notification.Builder(c, channel)
        .setSmallIcon(R.drawable.notice)
        .setContentTitle(title)
        .setContentText(msg)
        .setStyle(new Notification.BigTextStyle().bigText(msg))
        .setColor(0xff13745b)
        .setVisibility(Notification.VISIBILITY_PRIVATE)
        .setContentIntent(
            PendingIntent.getActivity(
                c, 0, open, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT));
  }

  static void alert(Context c, String title, String msg) {
    channels(c);
    c.getSystemService(NotificationManager.class)
        .notify(32, base(c, ALERTS, title, msg).setAutoCancel(true).build());
  }

  private Notification ongoing(String s) {
    PendingIntent stop =
        PendingIntent.getService(
            this, 1, new Intent(this, Watch.class).setAction(EXIT), PendingIntent.FLAG_IMMUTABLE);
    return base(this, MAIN, "Swap Mini   •   A1 mini", s)
        .setOnlyAlertOnce(true)
        .setOngoing(true)
        .addAction(
            new Notification.Action.Builder(
                    android.graphics.drawable.Icon.createWithResource(this, R.drawable.notice),
                    "Disconnect",
                    stop)
                .build())
        .build();
  }

  @Override
  public void onCreate() {
    super.onCreate();
    channels(this);
    active = this;
    starting = false;
    notifications = getSystemService(NotificationManager.class);
  }

  @Override
  public int onStartCommand(Intent i, int flags, int id) {
    if (i == null || EXIT.equals(i.getAction())) {
      shutdown("Disconnected");
      return START_NOT_STICKY;
    }
    if (worker != null) return START_NOT_STICKY;
    String secret = pending;
    pending = null;
    if (secret == null) {
      shutdown("Enter the access code to reconnect.");
      return START_NOT_STICKY;
    }
    SharedPreferences prefs = getSharedPreferences("device", 0);
    String addr = prefs.getString("ip", ""), serial = prefs.getString("sn", "");
    note = "Connecting…";
    startForeground(31, ongoing(note));
    worker = new Thread(() -> work(addr, serial, secret), "printer-reports");
    worker.start();
    return START_NOT_STICKY;
  }

  private void work(String addr, String serial, String secret) {
    SSLSocketFactory factory;
    try (InputStream ca = getResources().openRawResource(R.raw.bbl_ca)) {
      factory = PrinterLink.trust(ca);
    } catch (Exception e) {
      finish("Unable to load the printer trust store.");
      return;
    }
    int tries = 0;
    while (!cancel.get()) {
      PrinterLink attempt = new PrinterLink();
      link = attempt;
      final AtomicBoolean saw = new AtomicBoolean();
      if (cancel.get()) return;
      try {
        attempt.monitor(
            addr,
            serial,
            secret,
            factory,
            json -> {
              try {
                JSONObject v = new JSONObject(json).optJSONObject("print");
                if (v == null
                    || !(v.has("gcode_state")
                        || v.has("layer_num")
                        || v.has("mc_percent")
                        || v.has("nozzle_temper")
                        || v.has("mc_remaining_time"))) return;
                saw.set(true);
                main.post(
                    () -> {
                      if (!cancel.get() && link == attempt) apply(v);
                    });
              } catch (JSONException ignored) {
              }
            });
      } catch (PrinterLink.Rejected e) {
        finish(e.getMessage());
        return;
      } catch (SSLHandshakeException | java.security.cert.CertificateException e) {
        finish("Printer certificate verification failed. Check the IP, serial and device date.");
        return;
      } catch (Exception e) {
        if (cancel.get()) return;
      }
      if (cancel.get()) return;
      if (saw.get()) tries = 0;
      if (++tries >= 3) {
        finish("No live reports. Check Wi-Fi, printer IP, serial and LAN access.");
        return;
      }
      main.post(
          () -> {
            if (!cancel.get()) connection("Connection lost. Retrying…");
          });
      try {
        Thread.sleep(5000L * tries);
      } catch (InterruptedException e) {
        return;
      }
    }
  }

  private void finish(String message) {
    main.post(
        () -> {
          if (!cancel.get()) shutdown(message);
        });
  }

  private void connection(String text) {
    main.removeCallbacks(timeout);
    online = false;
    plan = null;
    alertFor = -1;
    last = new Report();
    note = text;
    notifications.cancel(32);
    notifications.notify(31, ongoing(note));
  }

  void apply(JSONObject v) {
    main.removeCallbacks(timeout);
    main.postDelayed(timeout, 70000);
    Report r = last.merge(v);
    if (plan != null && (r.changed(last) || !r.compatible(plan))) {
      plan = null;
      alertFor = -1;
      notifications.cancel(32);
    }
    if (r.paused() && !last.paused()) {
      alert(this, "A1 mini paused  ·  " + r.layers(), r.pauseNote(plan));
    } else if (plan != null
        && plan.next() != null
        && !r.paused()
        && r.layer == plan.next().layer - 1
        && alertFor != plan.done) {
      alertFor = plan.done;
      alert(
          this,
          "Get " + plan.label(plan.next().tool) + " ready",
          "Planned on layer " + plan.next().layer + ". Wait for the printer’s prompt.");
    } else if (!r.paused() && last.paused()) notifications.cancel(32);
    boolean update = !r.state.equals(last.state) || !online;
    online = true;
    note = "Receiving reports";
    last = r;
    long now = SystemClock.elapsedRealtime();
    String text = r.summary();
    if (update || !text.equals(lastText) && now - lastUI >= 6000) {
      notifications.notify(31, ongoing(text));
      lastUI = now;
      lastText = text;
    }
  }

  void shutdown(String s) {
    note = s;
    cleanup();
    stopForeground(STOP_FOREGROUND_REMOVE);
    stopSelf();
  }

  private void cleanup() {
    cancel.set(true);
    main.removeCallbacksAndMessages(null);
    plan = null;
    pending = null;
    starting = false;
    if (active == this) active = null;
    PrinterLink l = link;
    if (l != null) l.cancel();
    if (worker != null) worker.interrupt();
    if (notifications != null) notifications.cancel(32);
  }

  @Override
  public void onDestroy() {
    cleanup();
    super.onDestroy();
  }

  @Override
  public IBinder onBind(Intent i) {
    return null;
  }
}
