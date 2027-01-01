package in.swapmini.prints;

import static in.swapmini.prints.Artwork.*;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.graphics.*;
import android.graphics.drawable.*;
import android.net.Uri;
import android.os.*;
import android.provider.OpenableColumns;
import android.provider.Settings;
import android.text.*;
import android.util.AtomicFile;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;

public final class Main extends Activity {
  static final int PAPER = 0xfff3f6f3,
      INK = 0xff142d28,
      SOFT = 0xff566b64,
      WHITE = Color.WHITE,
      PINE = 0xff103c34,
      MINT = 0xffc5f78a,
      GREEN = 0xff107356,
      LIGHT = 0xffe1f3e8,
      LINE = 0xffdfe8e2,
      AMBER = 0xff90410b,
      SAND = 0xffffeed9,
      PALER = 0xffb9d7cb;
  static final int W = -1, A = -2;
  LinearLayout root, top, nav, body;
  ScrollView scroll;
  TextView chip, status, details, connect, alertState, linkButton;
  EditText ip, serial, code;
  int tab, page;
  boolean lastRunning;
  SharedPreferences prefs;
  AtomicFile file;
  Plan plan;
  final Handler handler = new Handler(Looper.getMainLooper());
  final ExecutorService io = Executors.newSingleThreadExecutor();
  AlertDialog waitDialog;

  int dp(float n) {
    return Math.round(n * getResources().getDisplayMetrics().density);
  }

  int size(int n) {
    return n < 0 ? n : dp(n);
  }

  LinearLayout.LayoutParams lp(int w, int h, float weight) {
    return new LinearLayout.LayoutParams(size(w), size(h), weight);
  }

  <T extends View> T add(LinearLayout parent, T view, int w, int h, float wt) {
    parent.addView(view, lp(w, h, wt));
    return view;
  }

  <T extends View> T add(LinearLayout parent, T view) {
    return add(parent, view, W, A, 0);
  }

  LinearLayout layout(int orientation) {
    LinearLayout l = new LinearLayout(this);
    l.setOrientation(orientation);
    return l;
  }

  LinearLayout col() {
    return layout(LinearLayout.VERTICAL);
  }

  LinearLayout row() {
    LinearLayout r = layout(LinearLayout.HORIZONTAL);
    r.setGravity(Gravity.CENTER_VERTICAL);
    return r;
  }

  LinearLayout row(LinearLayout p) {
    return add(p, row());
  }

  LinearLayout flex(LinearLayout p) {
    return add(p, col(), 0, A, 1);
  }

  void pad(View v, int x, int y) {
    v.setPadding(dp(x), dp(y), dp(x), dp(y));
  }

  void gap(LinearLayout p, int n) {
    boolean h = p.getOrientation() == 0;
    add(p, new Space(this), h ? n : 1, h ? 1 : n, 0);
  }

  GradientDrawable bg(int c, int rad) {
    GradientDrawable d = new GradientDrawable();
    d.setCornerRadius(dp(rad));
    d.setColor(c);
    return d;
  }

  void click(View v, int c, int rad, Runnable run) {
    v.setBackground(
        new RippleDrawable(
            android.content.res.ColorStateList.valueOf(0x21398168), bg(c, rad), bg(WHITE, rad)));
    v.setOnClickListener(x -> run.run());
    v.setFocusable(true);
  }

  TextView text(String value, float sp, int color, boolean bold) {
    TextView t = new TextView(this);
    t.setText(value);
    t.setTextColor(color);
    t.setTextSize(sp);
    t.setTypeface(Typeface.create("sans-serif", bold ? Typeface.BOLD : Typeface.NORMAL));
    t.setIncludeFontPadding(false);
    t.setLineSpacing(dp(2), 1f);
    if (sp >= 20) t.setLetterSpacing(-.028f);
    return t;
  }

  TextView label(LinearLayout p, String txt, float sp, int color, boolean bold) {
    return add(p, text(txt, sp, color, bold));
  }

  TextView sub(LinearLayout p, String txt) {
    return label(p, txt, 14, SOFT, false);
  }

  TextView cap(LinearLayout p, String txt, int color) {
    TextView t = label(p, txt, 11, color, true);
    t.setLetterSpacing(.1f);
    return t;
  }

  TextView flat(LinearLayout r, String txt, Runnable action) {
    TextView t = add(r, text(txt, 14, GREEN, true), A, A, 0);
    click(t, 0, 12, action);
    pad(t, 8, 10);
    t.setMinHeight(dp(44));
    t.setGravity(Gravity.CENTER);
    return t;
  }

  TextView button(LinearLayout p, String txt, int c, int fg, Runnable action) {
    TextView t = text(txt, 15, fg, true);
    click(t, c, 15, action);
    pad(t, 12, 13);
    t.setGravity(Gravity.CENTER);
    t.setMinHeight(dp(48));
    if (p.getOrientation() == LinearLayout.HORIZONTAL) add(p, t, 0, A, 1);
    else add(p, t);
    return t;
  }

  Artwork icon(LinearLayout p, int type, int color, int n) {
    return add(p, new Artwork(this, type, color), n, n, 0);
  }

  void heading(LinearLayout p, String txt) {
    label(p, txt, 25, INK, true);
    gap(p, 12);
  }

  void section(LinearLayout p, String txt) {
    gap(p, 20);
    label(p, txt, 19, INK, true);
    gap(p, 11);
  }

  LinearLayout card(LinearLayout p) {
    LinearLayout b = add(p, col());
    b.setBackground(bg(WHITE, 20));
    pad(b, 17, 16);
    return b;
  }

  void divider(LinearLayout p) {
    gap(p, 12);
    add(p, new View(this), W, 1, 0).setBackgroundColor(LINE);
    gap(p, 12);
  }

  void roundInfo(LinearLayout p, String s) {
    TextView t = label(p, s, 14, AMBER, false);
    t.setBackground(bg(SAND, 14));
    pad(t, 14, 13);
    gap(p, 12);
  }

  void toast(String message) {
    Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
  }

  void prompt(String title, String message, String yes, Runnable run) {
    new AlertDialog.Builder(this)
        .setTitle(title)
        .setMessage(message)
        .setNegativeButton("Cancel", null)
        .setPositiveButton(yes, (d, w) -> run.run())
        .show();
  }

  void error(String s) {
    new AlertDialog.Builder(this)
        .setTitle("Couldn’t open that print")
        .setMessage(s + "\n\nYour previous schedule is unchanged.")
        .setPositiveButton("OK", null)
        .show();
  }

  int color(int t) {
    return plan.hex[t].isEmpty() ? 0xff92a39f : Color.parseColor(plan.hex[t]);
  }

  String slot(int t) {
    return "F" + (t + 1);
  }

  String material(int t) {
    return plan.materials[t].isEmpty() ? "" : plan.materials[t] + "   ·   ";
  }

  String counter() {
    return plan.done + " of " + plan.swaps() + " swaps";
  }

  @Override
  public void onCreate(Bundle saved) {
    super.onCreate(saved);
    prefs = getSharedPreferences("device", 0);
    file = new AtomicFile(new File(getFilesDir(), "plan"));
    try (DataInputStream stream = new DataInputStream(new BufferedInputStream(file.openRead()))) {
      plan = Plan.read(stream);
    } catch (Exception e) {
      plan = Plan.demo();
    }
    root = col();
    root.setBackgroundColor(PAPER);
    setContentView(root);
    if (Build.VERSION.SDK_INT >= 35) {
      root.setOnApplyWindowInsetsListener(
          (v, insets) -> {
            Insets n =
                insets.getInsets(
                    WindowInsets.Type.systemBars()
                        | WindowInsets.Type.ime()
                        | WindowInsets.Type.displayCutout());
            v.setPadding(n.left, n.top, n.right, n.bottom);
            return insets;
          });
      root.requestApplyInsets();
    }
    top = add(root, row());
    pad(top, 18, 11);
    ImageView brand = add(top, new ImageView(this), 36, 36, 0);
    brand.setImageResource(R.drawable.mark);
    brand.setBackground(bg(PINE, 12));
    gap(top, 10);
    add(top, text("Swap Mini", 21, INK, true), 0, A, 1);
    chip = add(top, text("Offline", 13, SOFT, true), A, A, 0);
    chip.setGravity(Gravity.CENTER);
    chip.setMinHeight(dp(36));
    scroll = add(root, new ScrollView(this), W, 0, 1);
    scroll.setVerticalScrollBarEnabled(false);
    scroll.setFillViewport(true);
    body = col();
    scroll.addView(body, new ScrollView.LayoutParams(W, A));
    body.setPadding(dp(17), dp(8), dp(17), dp(28));
    add(root, new View(this), W, 1, 0).setBackgroundColor(LINE);
    nav = add(root, row());
    nav.setBackgroundColor(WHITE);
    pad(nav, 6, 6);
    show(saved == null ? 0 : saved.getInt("tab", 0));
  }

  @Override
  protected void onSaveInstanceState(Bundle b) {
    super.onSaveInstanceState(b);
    b.putInt("tab", tab);
  }

  @Override
  protected void onResume() {
    super.onResume();
    handler.removeCallbacks(pulse);
    pulse.run();
  }

  @Override
  protected void onPause() {
    handler.removeCallbacks(pulse);
    super.onPause();
  }

  @Override
  protected void onDestroy() {
    io.shutdown();
    if (waitDialog != null) waitDialog.dismiss();
    super.onDestroy();
  }

  @Override
  public void onBackPressed() {
    if (tab != HOME) show(HOME);
    else super.onBackPressed();
  }

  final Runnable pulse =
      new Runnable() {
        public void run() {
          if (!isFinishing()) {
            refresh();
            handler.postDelayed(this, 1100);
          }
        }
      };

  void save() {
    Watch.updatePlan(plan);
    try {
      ByteArrayOutputStream bytes = new ByteArrayOutputStream();
      plan.write(new DataOutputStream(bytes));
      byte[] data = bytes.toByteArray();
      io.execute(
          () -> {
            FileOutputStream f = null;
            try {
              f = file.startWrite();
              f.write(data);
              file.finishWrite(f);
            } catch (IOException e) {
              if (f != null) file.failWrite(f);
              runOnUiThread(() -> toast("Couldn’t save progress. Check free space."));
            }
          });
    } catch (IOException e) {
      toast("Couldn’t save progress.");
    }
  }

  void show(int pos) {
    tab = pos;
    status = details = connect = alertState = linkButton = null;
    nav.removeAllViews();
    body.removeAllViews();
    for (int i = 0; i < 4; i++) {
      final int next = i;
      String name = new String[] {"Print", "Swaps", "Printer", "Guide"}[i];
      int c = i == tab ? GREEN : SOFT;
      LinearLayout item = flex(nav);
      item.setGravity(Gravity.CENTER);
      click(
          item,
          i == tab ? LIGHT : WHITE,
          16,
          () -> {
            if (next == QUEUE) page = Math.min(plan.done + 1, plan.swaps()) / 30;
            show(next);
          });
      item.setContentDescription(name + (tab == i ? ", selected" : ""));
      item.setSelected(tab == i);
      pad(item, 0, 7);
      icon(item, i, c, 22);
      gap(item, 3);
      label(item, name, 12, c, i == tab).setGravity(Gravity.CENTER);
    }
    if (pos == HOME) home();
    if (pos == QUEUE) queue();
    if (pos == PRINTER) printer();
    if (pos == HELP) guide();
    scroll.scrollTo(0, 0);
    refresh();
  }

  void refresh() {
    boolean live = Watch.live(), running = Watch.running();
    Report r = Watch.data();
    if (tab == PRINTER && lastRunning != running) {
      show(PRINTER);
      return;
    }
    String s = live ? "●  Live" : running ? "●  Linking" : "○  Offline";
    if (!chip.getText().toString().equals(s)) {
      chip.setText(s);
      chip.setTextColor(live ? GREEN : SOFT);
      click(chip, live ? LIGHT : 0xffe5ece7, 20, () -> show(PRINTER));
      pad(chip, 12, 7);
    }
    if (status != null) status.setText(live ? r.summary() : Watch.note);
    if (details != null) {
      if (live) {
        String msg = r.job.isEmpty() ? "A1 mini" : r.job;
        if (tab == PRINTER) {
          msg += "\nNozzle  " + degrees(r.nozzle) + "    Bed  " + degrees(r.bed);
          if (r.busy() && r.left >= 0) msg += "\nAbout " + Plan.time(r.left) + " left";
        }
        if (r.paused()) msg += "\n" + r.pauseNote(Watch.linked() ? plan : null);
        else if (Watch.linked() && plan.next() != null) {
          int delta = plan.next().layer - r.layer;
          msg +=
              "\n"
                  + (delta > 0
                      ? "Next change in " + delta + " layer" + (delta == 1 ? "" : "s")
                      : delta == 0
                          ? "Change layer reached. Wait for the printer’s prompt."
                          : "Past the planned layer. Check the swap log.");
          if (delta > 0 && r.left >= 0 && plan.next().minutes >= 0 && r.left > plan.next().minutes)
            msg += "  ·  ~" + Plan.time(r.left - plan.next().minutes);
        } else if (!Watch.linked()) msg += "\nSchedule unlinked";
        details.setText(msg);
      } else
        details.setText(
            running
                ? "Waiting for local status reports."
                : "Monitor layers and get pause alerts on your phone.");
    }
    if (linkButton != null) {
      boolean pair = live && r.compatible(plan);
      linkButton.setVisibility(live ? View.VISIBLE : View.GONE);
      linkButton.setText(
          Watch.linked()
              ? "Unlink schedule"
              : pair
                  ? "Link current schedule"
                  : plan.sample ? "Open your sliced file to link" : "Waiting for a matching print");
      linkButton.setEnabled(pair || Watch.linked());
      linkButton.setAlpha(pair || Watch.linked() ? 1 : .68f);
    }
    if (alertState != null)
      alertState.setText(notificationsOn() ? "Alerts enabled" : "Alerts are off");
  }

  static String degrees(int temp) {
    return temp < 0 ? "—" : temp + " °C";
  }

  void home() {
    LinearLayout heading = row(body);
    LinearLayout left = flex(heading);
    cap(left, plan.sample ? "DEMO PRINT" : "SLICED PLATE", GREEN);
    gap(left, 4);
    TextView fileName = label(left, plan.title(), 21, INK, true);
    fileName.setMaxLines(2);
    fileName.setEllipsize(TextUtils.TruncateAt.MIDDLE);
    gap(heading, 10);
    LinearLayout open = add(heading, row(), A, A, 0);
    click(open, PINE, 13, this::pick);
    pad(open, 13, 12);
    icon(open, ADD, WHITE, 19);
    gap(open, 4);
    add(open, text("Import", 14, WHITE, true), A, A, 0);
    gap(body, 15);
    if (plan.uncertain)
      roundInfo(
          body,
          "The starting filament is missing. Check the first change in Studio. Live linking is"
              + " disabled.");
    if (!plan.model.isEmpty() && !plan.model.toLowerCase(Locale.ROOT).contains("a1 mini"))
      roundInfo(body, "Sliced for " + plan.model + ". Re-slice for your A1 mini before printing.");
    LinearLayout hero = add(body, col());
    hero.setBackground(bg(PINE, 24));
    pad(hero, 18, 18);
    Plan.Step n = plan.next();
    int current = plan.current().tool;
    LinearLayout a = row(hero);
    LinearLayout msg = flex(a);
    cap(msg, n != null ? "NEXT SWAP" : plan.swaps() == 0 ? "ONE FILAMENT" : "ALL LOGGED", MINT);
    gap(msg, 7);
    label(
        msg,
        n != null ? "Layer " + n.layer : plan.swaps() > 0 ? "Complete" : "No swaps",
        29,
        WHITE,
        true);
    gap(msg, 7);
    int target = n == null ? current : n.tool;
    LinearLayout slot = row(msg);
    icon(slot, SWATCH, color(target), 19);
    gap(slot, 6);
    TextView nm = add(slot, text(plan.label(target), 15, WHITE, true), 0, A, 1);
    nm.setMaxLines(2);
    nm.setEllipsize(TextUtils.TruncateAt.END);
    gap(msg, 6);
    String info =
        n == null
            ? "End of schedule"
            : n.layer == plan.current().layer ? "Same layer" : "Of " + plan.total + " layers";
    if (n != null
        && n.layer != plan.current().layer
        && plan.duration >= 0
        && n.minutes >= 0
        && plan.duration > n.minutes)
      info = "~" + Plan.time(plan.duration - n.minutes) + " into print";
    label(msg, info, 13, PALER, false);
    int s = getResources().getConfiguration().screenWidthDp < 360 ? 102 : 128;
    add(a, new Artwork(this, REEL, color(target)), s, s, 0);
    gap(hero, 10);
    LinearLayout count = row(hero);
    add(count, text(counter(), 13, WHITE, true), 0, A, 1);
    add(count, text((plan.swaps() - plan.done) + " left", 13, PALER, false), A, A, 0);
    gap(hero, 9);
    LinearLayout track = row(hero);
    track.setBackground(bg(0xff385c51, 6));
    track.getLayoutParams().height = dp(6);
    if (plan.done > 0) add(track, new View(this), 0, 6, plan.done).setBackground(bg(MINT, 6));
    if (n != null) add(track, new View(this), 0, 6, plan.swaps() - plan.done);
    gap(hero, 15);
    LinearLayout actions = row(hero);
    if (n != null)
      button(
          actions,
          plan.sample ? "Try next swap" : "Log swap",
          MINT,
          INK,
          () -> advance(plan.done + 1));
    else
      button(
          actions,
          plan.swaps() == 0 ? "Import another print" : "Restart tracker",
          MINT,
          INK,
          () -> {
            if (plan.swaps() == 0) pick();
            else reset();
          });
    if (plan.done > 0) {
      gap(actions, 10);
      Artwork undo = icon(actions, UNDO, WHITE, 48);
      click(undo, 0xff30584e, 14, () -> advance(plan.done - 1));
      pad(undo, 12, 12);
      undo.setContentDescription("Undo last swap");
      undo.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
    }
    if (!plan.sample) {
      gap(hero, 10);
      label(hero, "Log only after swapping. Use the printer to resume.", 12, PALER, false);
    }
    gap(body, 14);
    LinearLayout loaded = add(body, row());
    click(loaded, WHITE, 17, () -> edit(current));
    pad(loaded, 15, 13);
    icon(loaded, SWATCH, color(current), 33);
    gap(loaded, 12);
    LinearLayout desc = flex(loaded);
    cap(desc, plan.done == 0 ? "START WITH" : "LAST LOGGED", SOFT);
    gap(desc, 3);
    label(desc, plan.label(current), 16, INK, true);
    icon(loaded, EDIT, SOFT, 19);
    gap(body, 13);
    monitorCard(false);
    if (plan.sample) {
      gap(body, 12);
      sub(
          body,
          "Try the demo, or import a sliced .gcode.3mf or .gcode file. Demo changes only update"
              + " this tracker.");
    } else {
      gap(body, 10);
      flat(body, "Set up automatic pauses  ›", () -> show(HELP));
    }
    gap(body, 10);
    LinearLayout h = row(body);
    add(h, text("Coming up", 19, INK, true), 0, A, 1);
    flat(
        h,
        "All swaps  ›",
        () -> {
          page = Math.min(plan.done + 1, plan.swaps()) / 30;
          show(QUEUE);
        });
    gap(body, 6);
    LinearLayout list = card(body);
    if (n == null) sub(list, "No further filament changes in this schedule.");
    for (int i = plan.done + 1; i <= Math.min(plan.done + 3, plan.swaps()); i++) {
      if (i > plan.done + 1) divider(list);
      step(list, i, false);
    }
  }

  void advance(int idx) {
    if (idx < 0 || idx > plan.swaps()) return;
    plan.done = idx;
    save();
    show(HOME);
  }

  void reset() {
    prompt(
        "Restart this schedule?",
        "Clear the swap log and unlink live alerts for this print. The printer is unaffected.",
        "Restart",
        () -> {
          Watch.pair(null);
          advance(0);
        });
  }

  void step(LinearLayout p, int i, boolean select) {
    Plan.Step s = plan.steps.get(i);
    LinearLayout r = row(p);
    boolean next = i == plan.done + 1;
    if (select) {
      click(
          r,
          next ? LIGHT : WHITE,
          12,
          () -> {
            if (i == plan.done) {
              edit(s.tool);
              return;
            }
            prompt(
                "Set current filament?",
                plan.label(s.tool)
                    + " at layer "
                    + s.layer
                    + ". This records "
                    + i
                    + " completed swaps on your phone.",
                "Set current",
                () -> advance(i));
          });
      pad(r, 10, 12);
    }
    icon(r, SWATCH, color(s.tool), 27);
    gap(r, 10);
    LinearLayout b = flex(r);
    label(b, plan.label(s.tool), 15, INK, true);
    gap(b, 3);
    String note =
        i == 0
            ? "Starting spool"
            : (i == plan.done ? "Current" : next ? "Next" : i < plan.done ? "Logged" : "Swap " + i);
    if (i > 0 && plan.steps.get(i - 1).layer == s.layer) note += "  ·  Same layer";
    label(b, note, 12, next ? GREEN : SOFT, next);
    gap(r, 6);
    add(r, text("Layer " + s.layer, 14, INK, true), A, A, 0);
  }

  void queue() {
    heading(body, "Swap schedule");
    sub(body, plan.title() + "   ·   " + plan.total + " layers");
    gap(body, 5);
    label(
        body, counter() + " logged   ·   " + plan.sameLayer() + " within a layer", 14, GREEN, true);
    section(body, "Filaments");
    LinearLayout spool = card(body);
    pad(spool, 8, 6);
    for (int id : plan.tools()) {
      LinearLayout r = row(spool);
      click(r, WHITE, 12, () -> edit(id));
      pad(r, 8, 10);
      icon(r, SWATCH, color(id), 30);
      gap(r, 11);
      LinearLayout a = flex(r);
      label(a, plan.label(id), 15, INK, true);
      gap(a, 3);
      label(
          a,
          material(id) + (plan.hex[id].isEmpty() ? "Colour unknown" : plan.hex[id]),
          13,
          SOFT,
          false);
      icon(r, EDIT, SOFT, 18);
    }
    gap(body, 14);
    LinearLayout head = row(body);
    add(head, text("Layer order", 19, INK, true), 0, A, 1);
    if (plan.done > 0) flat(head, "Reset", this::reset);
    flat(head, "Share", this::share);
    gap(body, 5);
    sub(body, "Tap a row to set your place. Confirm the order in Studio before printing.");
    gap(body, 12);
    if (plan.steps.size() > 30) {
      LinearLayout pag = row(body);
      if (page > 0)
        flat(
            pag,
            "‹ Prev",
            () -> {
              page--;
              show(QUEUE);
            });
      TextView part =
          add(
              pag,
              text("Page " + (page + 1) + " / " + ((plan.swaps() / 30) + 1), 14, SOFT, true),
              0,
              A,
              1);
      part.setGravity(Gravity.CENTER);
      if ((page + 1) * 30 < plan.steps.size())
        flat(
            pag,
            "Next ›",
            () -> {
              page++;
              show(QUEUE);
            });
      flat(pag, "Find layer", this::jump);
    }
    LinearLayout b = card(body);
    pad(b, 6, 6);
    for (int i = page * 30; i < Math.min(plan.steps.size(), (page + 1) * 30); i++) step(b, i, true);
    gap(body, 14);
    sub(
        body,
        "Explicit M400 U1 pauses found: "
            + plan.pauses
            + ". External spool prompts are separate. Reloading a file starts a new log.");
  }

  void jump() {
    EditText t = field("Layer", InputType.TYPE_CLASS_NUMBER, 6);
    new AlertDialog.Builder(this)
        .setTitle("Find layer")
        .setView(t)
        .setNegativeButton("Cancel", null)
        .setPositiveButton(
            "Find",
            (d, w) -> {
              String raw = t.getText().toString();
              if (!raw.matches("[0-9]{1,6}")) return;
              int n = Integer.parseInt(raw), i = 0;
              while (i < plan.swaps() && plan.steps.get(i).layer < n) i++;
              page = i / 30;
              show(QUEUE);
              LinearLayout list = (LinearLayout) body.getChildAt(body.getChildCount() - 3);
              final int pos = i % 30;
              scroll.post(() -> scroll.scrollTo(0, list.getTop() + list.getChildAt(pos).getTop()));
            })
        .show();
  }

  void share() {
    StringBuilder msg =
        new StringBuilder("Swap Mini • " + plan.title() + "\n" + plan.swaps() + " changes\n");
    int i = 0;
    for (Plan.Step step : plan.steps) {
      if (i > 500) {
        msg.append("… Schedule truncated after 500 swaps.");
        break;
      }
      msg.append(i == 0 ? "Start" : i + ". Layer " + step.layer)
          .append(" → ")
          .append(plan.label(step.tool))
          .append(" ")
          .append(plan.hex[step.tool])
          .append('\n');
      i++;
    }
    startActivity(
        Intent.createChooser(
            new Intent(Intent.ACTION_SEND)
                .setType("text/plain")
                .putExtra(Intent.EXTRA_TEXT, msg.toString()),
            "Share swap schedule"));
  }

  void edit(int id) {
    LinearLayout b = col();
    pad(b, 22, 12);
    sub(
        b,
        "Set the actual spool name and colour for "
            + slot(id)
            + ". Your source file stays unchanged.");
    gap(b, 10);
    EditText name =
        field(
            "Filament name",
            InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES,
            32);
    name.setText(plan.name(id));
    add(b, name);
    gap(b, 12);
    EditText hex =
        field("#RRGGBB", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS, 7);
    hex.setText(plan.hex[id]);
    add(b, hex);
    gap(b, 10);
    LinearLayout r = row(b);
    for (String s :
        new String[] {"#FF7523", "#20252D", "#BCC4CC", "#3677DB", "#38AB86", "#FFFFFF"}) {
      Artwork dot = add(r, new Artwork(this, SWATCH, Color.parseColor(s)), 0, 44, 1);
      pad(dot, 4, 5);
      dot.setOnClickListener(v -> hex.setText(s));
      dot.setContentDescription(s);
      dot.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
    }
    AlertDialog d =
        new AlertDialog.Builder(this)
            .setTitle("Edit filament")
            .setView(b)
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Save", null)
            .show();
    d.getButton(DialogInterface.BUTTON_POSITIVE)
        .setOnClickListener(
            v -> {
              String h = hex.getText().toString().trim().toUpperCase(Locale.ROOT);
              if (h.matches("[A-F0-9]{6}")) h = "#" + h;
              if (!h.isEmpty() && !h.matches("#[A-F0-9]{6}")) {
                hex.setError("Use six hex digits, e.g. #FF7523");
                return;
              }
              plan.names[id] = Plan.clip(name.getText().toString(), 32);
              plan.hex[id] = h;
              save();
              d.dismiss();
              show(tab);
            });
  }

  EditText field(String hint, int type, int length) {
    EditText t = new EditText(this);
    t.setInputType(type);
    t.setHint(hint);
    t.setTextColor(INK);
    t.setHintTextColor(SOFT);
    t.setTextSize(16);
    t.setSingleLine(true);
    t.setFilters(new InputFilter[] {new InputFilter.LengthFilter(length)});
    t.setBackground(bg(PAPER, 12));
    t.setMinHeight(dp(48));
    pad(t, 13, 12);
    t.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
    t.setSaveEnabled(false);
    return t;
  }

  void monitorCard(boolean full) {
    LinearLayout m = card(body);
    LinearLayout r = row(m);
    icon(r, WIFI, GREEN, 23);
    gap(r, 9);
    add(r, text("A1 mini", 17, INK, true), 0, A, 1);
    if (!full) flat(r, "Printer  ›", () -> show(PRINTER));
    gap(m, 7);
    status = label(m, "", 15, GREEN, true);
    gap(m, 5);
    details = sub(m, "");
    if (full) {
      gap(m, 8);
      linkButton =
          button(
              m,
              "Link schedule",
              LIGHT,
              GREEN,
              () -> {
                if (Watch.linked()) {
                  Watch.pair(null);
                  refresh();
                  return;
                }
                Report v = Watch.data();
                if (v == null || !v.compatible(plan)) return;
                prompt(
                    "Same print and plate?",
                    plan.title()
                        + "\n"
                        + v.summary()
                        + "\n"
                        + v.job
                        + "\n\n"
                        + "Confirm the same sliced file is printing and your swap log is up to"
                        + " date. Layer counts alone cannot identify a print.",
                    "Link schedule",
                    () -> {
                      Report now = Watch.data();
                      if (now != null && !now.changed(v) && now.compatible(plan)) {
                        Watch.pair(plan);
                        toast("Schedule linked");
                        refresh();
                      } else toast("Print changed. Check the printer.");
                    });
              });
    }
  }

  void printer() {
    lastRunning = Watch.running();
    heading(body, "Printer");
    monitorCard(true);
    if (lastRunning) {
      gap(body, 10);
      button(
          body,
          "Disconnect",
          PINE,
          WHITE,
          () -> {
            if (Watch.active != null) {
              Watch.active.shutdown("Disconnected");
              show(PRINTER);
            } else toast("Starting connection. Try again shortly.");
          });
      gap(body, 10);
      sub(
          body,
          "Monitoring only. Keep the app in Recent apps for alerts. After a disconnect, link the"
              + " schedule again.");
    } else {
      gap(body, 14);
      LinearLayout form = card(body);
      label(form, "Connect over Wi-Fi", 18, INK, true);
      gap(form, 6);
      sub(
          form,
          "Use the printer’s local details on the same trusted network. You can find the IP and"
              + " access code in its network settings.");
      gap(form, 17);
      cap(form, "PRINTER IP", SOFT);
      gap(form, 6);
      ip = add(form, field("192.168.1.42", InputType.TYPE_CLASS_PHONE, 15));
      ip.setText(prefs.getString("ip", ""));
      gap(form, 13);
      cap(form, "SERIAL NUMBER", SOFT);
      gap(form, 6);
      serial =
          add(
              form,
              field(
                  "From Device info",
                  InputType.TYPE_CLASS_TEXT
                      | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS
                      | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS,
                  24));
      serial.setText(prefs.getString("sn", ""));
      gap(form, 13);
      cap(form, "LAN ACCESS CODE", SOFT);
      gap(form, 6);
      code =
          add(
              form,
              field(
                  "Session only",
                  InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD,
                  64));
      gap(form, 16);
      connect = button(form, "Connect printer", PINE, WHITE, this::begin);
      gap(form, 11);
      label(
          form,
          "The IP and serial stay on this phone. Your code is used for this connection only.",
          13,
          SOFT,
          false);
      if (prefs.contains("ip"))
        flat(
            form,
            "Forget printer",
            () -> {
              prefs.edit().clear().apply();
              Watch.note = "Disconnected";
              show(PRINTER);
            });
    }
    gap(body, 14);
    LinearLayout alerts = card(body);
    alertState = label(alerts, "", 17, INK, true);
    gap(alerts, 7);
    sub(
        alerts,
        "Get a pause alert for any printer pause. Link an imported schedule to get a reminder one"
            + " layer before the next planned change.");
    gap(alerts, 10);
    button(
        alerts,
        "Test notification",
        LIGHT,
        GREEN,
        () -> {
          if (!notificationsOn()) requestAlerts(true);
          else
            Watch.alert(
                this,
                "Swap Mini · Test alert",
                "Notifications are working. This is a test, not a printer event.");
        });
    flat(alerts, "Notification settings", this::alertSettings);
    gap(body, 15);
    sub(
        body,
        "Local MQTT over TLS · Read only. No cloud login or print commands. Connection availability"
            + " depends on the printer firmware and network settings.");
  }

  void begin() {
    if (Watch.running()) return;
    String addr = ip.getText().toString().trim(),
        sn = serial.getText().toString().toUpperCase(Locale.ROOT).trim(),
        secret = code.getText().toString().trim();
    if (!PrinterLink.local(addr)) {
      ip.setError("Enter a private IPv4 address, e.g. 192.168.1.42");
      ip.requestFocus();
      return;
    }
    if (!sn.matches("[A-Z0-9]{8,24}")) {
      serial.setError("Use the full serial, letters and digits only");
      serial.requestFocus();
      return;
    }
    if (secret.length() < 4) {
      code.setError("Enter the printer’s LAN access code");
      code.requestFocus();
      return;
    }
    prefs.edit().putString("ip", addr).putString("sn", sn).apply();
    Watch.starting = true;
    Watch.pending = secret;
    Watch.note = "Connecting…";
    code.setText("");
    try {
      startForegroundService(new Intent(this, Watch.class));
    } catch (RuntimeException e) {
      Watch.starting = false;
      Watch.pending = null;
      Watch.note = "Couldn’t start monitoring. Check your app settings.";
    }
    show(PRINTER);
    if (Build.VERSION.SDK_INT >= 33
        && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED) requestAlerts(false);
  }

  boolean notificationsOn() {
    NotificationManager m = getSystemService(NotificationManager.class);
    NotificationChannel ch = m.getNotificationChannel(Watch.ALERTS);
    return m.areNotificationsEnabled()
        && (ch == null || ch.getImportance() != NotificationManager.IMPORTANCE_NONE);
  }

  void requestAlerts(boolean test) {
    if (Build.VERSION.SDK_INT >= 33
        && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED) {
      requestPermissions(new String[] {Manifest.permission.POST_NOTIFICATIONS}, test ? 32 : 31);
    } else alertSettings();
  }

  void alertSettings() {
    Watch.channels(this);
    startActivity(
        new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName()));
  }

  @Override
  public void onRequestPermissionsResult(int request, String[] names, int[] results) {
    super.onRequestPermissionsResult(request, names, results);
    if (request == 32 && notificationsOn())
      Watch.alert(this, "Swap Mini · Test alert", "Notifications are working. This is a test.");
    else if (!notificationsOn())
      toast("Notifications are off. Enable them in app settings for alerts.");
    refresh();
  }

  void how(LinearLayout parent, int i, String title, String copy) {
    LinearLayout line = row(parent);
    line.setGravity(Gravity.TOP);
    TextView tag = add(line, text("" + i, 15, GREEN, true), 30, 30, 0);
    tag.setGravity(Gravity.CENTER);
    tag.setBackground(bg(LIGHT, 15));
    gap(line, 11);
    LinearLayout block = flex(line);
    label(block, title, 16, INK, true);
    gap(block, 5);
    sub(block, copy);
  }

  void guide() {
    heading(body, "Manual colour changes");
    LinearLayout b = card(body);
    cap(b, "A1 MINI   /   EXTERNAL SPOOL", GREEN);
    gap(b, 12);
    label(b, "Let the printer handle pauses", 21, INK, true);
    gap(b, 7);
    sub(
        b,
        "Swap Mini reads the schedule and watches status. The printer handles the exact pause,"
            + " including mid-layer swaps. It can keep pausing even if your phone disconnects.");
    divider(b);
    how(
        b,
        1,
        "Slice your multicolour model",
        "In Bambu Studio, select the A1 mini, assign the colours and slice by layer. Check the"
            + " colour order and the number of changes in Preview.");
    divider(b);
    how(
        b,
        2,
        "Export the sliced plate",
        "Choose Export plate sliced file. Transfer the .gcode.3mf or plain .gcode to your phone and"
            + " import it here. Check the first filament and rename your spools under Swaps.");
    divider(b);
    how(
        b,
        3,
        "Enable automatic pauses",
        "In Studio, click Print Plate and select Multi-color with External before sending the same"
            + " plate. Check this for every print. If missing, check A1 mini firmware 01.08.00.00"
            + " or later and Studio 2.5.2.65 or later.");
    divider(b);
    how(
        b,
        4,
        "Link your print for alerts",
        "Under Printer, connect using the printer’s local IP, serial and LAN code. Allow"
            + " notifications. Once printing begins, verify the job and link its schedule. Linking"
            + " requires a matching layer count.");
    divider(b);
    how(
        b,
        5,
        "Change the spool by hand",
        "Wait for the printer to request a change. Verify the next colour in Studio, follow the"
            + " printer’s unload, load and resume prompts, then tap Log swap. An initial loading"
            + " prompt is not a completed swap.");
    gap(body, 15);
    roundInfo(
        body,
        "A pause can also mean an error or an empty spool. Always check the screen. Never rely on a"
            + " layer number alone to change filament.");
    LinearLayout c = card(body);
    label(c, "If the printer is offline", 17, INK, true);
    gap(c, 8);
    sub(
        c,
        "Confirm local access is available and both devices are on the same Wi-Fi. Guest networks"
            + " may isolate devices. LAN-only mode can affect Handy and cloud features. You can"
            + " still use the schedule offline.");
    divider(c);
    label(c, "Your data", 17, INK, true);
    gap(c, 8);
    sub(
        c,
        "Only the current plan, log, printer IP and serial are saved on this phone. Importing"
            + " another plate replaces the current plan. The app reads numbered tool selections and"
            + " M73 time estimates. Custom profiles can give incomplete results.");
    gap(c, 14);
    button(c, "Import sliced file", PINE, WHITE, this::pick);
    gap(c, 10);
    button(
        c,
        "Start demo",
        LIGHT,
        GREEN,
        () ->
            prompt(
                "Load the demo?",
                "This replaces the saved schedule and its log.",
                "Load",
                () -> replace(Plan.demo())));
    gap(body, 20);
    TextView credit = sub(body, "Swap Mini  2.0   ·   Independent A1 mini companion");
    credit.setGravity(Gravity.CENTER);
  }

  void pick() {
    Intent i =
        new Intent(Intent.ACTION_OPEN_DOCUMENT)
            .addCategory(Intent.CATEGORY_OPENABLE)
            .setType("*/*");
    try {
      startActivityForResult(i, 8);
    } catch (ActivityNotFoundException e) {
      toast("No Android document picker found.");
    }
  }

  @Override
  protected void onActivityResult(int req, int res, Intent data) {
    super.onActivityResult(req, res, data);
    if (req != 8 || res != RESULT_OK || data == null || data.getData() == null) return;
    Uri uri = data.getData();
    if (!"content".equals(uri.getScheme())) {
      error("Choose a file from Android Files.");
      return;
    }
    waitFor("Reading your file…");
    io.execute(
        () -> {
          File f = null;
          try {
            String name = "Sliced plate";
            try (Cursor c =
                getContentResolver()
                    .query(uri, new String[] {OpenableColumns.DISPLAY_NAME}, null, null, null)) {
              if (c != null && c.moveToFirst() && !c.isNull(0)) name = c.getString(0);
            } catch (Exception ignored) {
            }
            f = File.createTempFile("plate", ".tmp", getCacheDir());
            try (InputStream stream = getContentResolver().openInputStream(uri)) {
              if (stream == null)
                throw new IOException("Can’t open that file. Download it to your phone first.");
              Plan.copy(stream, f);
            }
            List<String> plates = Plan.plates(f);
            final File temp = f;
            final String fileName = name;
            runOnUiThread(
                () -> {
                  if (isFinishing() || isDestroyed()) {
                    temp.delete();
                    return;
                  }
                  waitDialog.dismiss();
                  if (plates.size() == 1) {
                    read(temp, fileName, plates.get(0));
                    return;
                  }
                  new AlertDialog.Builder(this)
                      .setTitle("Select a plate")
                      .setItems(
                          plates.toArray(new String[0]),
                          (d, w) -> read(temp, fileName, plates.get(w)))
                      .setOnCancelListener(d -> temp.delete())
                      .show();
                });
          } catch (Exception e) {
            if (f != null) f.delete();
            failed(e);
          }
        });
  }

  void waitFor(String message) {
    waitDialog =
        new AlertDialog.Builder(this)
            .setTitle("Import print")
            .setMessage(message)
            .setCancelable(false)
            .show();
  }

  void failed(Exception ex) {
    runOnUiThread(
        () -> {
          if (isFinishing() || isDestroyed()) return;
          waitDialog.dismiss();
          String s = ex.getClass() == IOException.class ? ex.getMessage() : null;
          error(s != null ? s : "Check the download and choose a valid sliced G-code or 3MF file.");
        });
  }

  void read(File temp, String name, String plate) {
    waitFor("Finding filament changes…");
    io.execute(
        () -> {
          try {
            Plan p = Plan.open(temp, name, plate);
            runOnUiThread(
                () -> {
                  if (isFinishing() || isDestroyed()) return;
                  waitDialog.dismiss();
                  String summary =
                      p.title()
                          + "\n\n"
                          + p.total
                          + " layers  ·  "
                          + p.tools().size()
                          + " filaments\n"
                          + p.swaps()
                          + " changes  ·  "
                          + p.sameLayer()
                          + " within a layer\n\nStart with "
                          + p.label(p.steps.get(0).tool)
                          + ".";
                  if (p.swaps() == 0)
                    summary += "\nNo tool changes detected. Check the colours in Studio.";
                  if (!plan.sample) summary += "\n\nThis replaces the current schedule and log.";
                  prompt("Review plate", summary, "Use schedule", () -> replace(p));
                });
          } catch (Exception e) {
            failed(e);
          } finally {
            temp.delete();
          }
        });
  }

  void replace(Plan next) {
    Watch.pair(null);
    page = 0;
    plan = next;
    save();
    show(HOME);
  }
}
