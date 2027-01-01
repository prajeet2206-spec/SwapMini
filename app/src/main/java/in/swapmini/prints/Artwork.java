package in.swapmini.prints;

import android.content.Context;
import android.graphics.*;
import android.view.View;

/** Original scalable reel illustration and navigation glyphs, drawn at device resolution. */
final class Artwork extends View {
  static final int HOME = 0,
      QUEUE = 1,
      PRINTER = 2,
      HELP = 3,
      ADD = 4,
      UNDO = 5,
      FILE = 6,
      DONE = 7,
      REEL = 8,
      EDIT = 9,
      WIFI = 10,
      SWATCH = 11,
      ARROW = 12;
  final Paint brush = new Paint(Paint.ANTI_ALIAS_FLAG);
  final int id, color;

  Artwork(Context c, int which, int tone) {
    super(c);
    id = which;
    color = tone;
    setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
  }

  void line(Canvas c, float a, float b, float d, float e) {
    c.drawLine(a, b, d, e, brush);
  }

  void circle(Canvas c, float x, float y, float r) {
    c.drawCircle(x, y, r, brush);
  }

  void box(Canvas c, int x, int y, int w, int h, int r) {
    c.drawRoundRect(x, y, x + w, y + h, r, r, brush);
  }

  void path(Canvas c, float... xy) {
    Path p = new Path();
    p.moveTo(xy[0], xy[1]);
    for (int i = 2; i < xy.length; i += 2) p.lineTo(xy[i], xy[i + 1]);
    c.drawPath(p, brush);
  }

  @Override
  protected void onDraw(Canvas c) {
    float u = id == REEL ? 168 : 24, s = Math.min(getWidth() / u, getHeight() / u);
    c.translate((getWidth() - s * u) / 2, (getHeight() - s * u) / 2);
    c.scale(s, s);
    brush.reset();
    brush.setAntiAlias(true);
    brush.setColor(color);
    brush.setStyle(Paint.Style.STROKE);
    brush.setStrokeWidth(1.85f);
    brush.setStrokeJoin(Paint.Join.ROUND);
    brush.setStrokeCap(Paint.Cap.ROUND);
    switch (id) {
      case HOME:
        path(c, 2, 11, 12, 3, 22, 11);
        path(c, 5, 10, 5, 21, 10, 21, 10, 15, 14, 15, 14, 21, 19, 21, 19, 10);
        break;
      case QUEUE:
        path(c, 2, 7, 12, 2, 22, 7, 12, 12, 2, 7);
        path(c, 2, 12, 12, 17, 22, 12);
        path(c, 2, 17, 12, 22, 22, 17);
        break;
      case PRINTER:
        box(c, 3, 3, 18, 18, 2);
        line(c, 4, 8, 20, 8);
        path(c, 9, 8, 9, 11, 12, 14, 15, 11, 15, 8);
        line(c, 8, 17, 16, 17);
        break;
      case HELP:
        circle(c, 12, 12, 9);
        c.drawArc(9.4f, 7, 14.6f, 12, -175, 260, false, brush);
        line(c, 12, 12, 12, 13);
        circle(c, 12, 16.6f, .4f);
        break;
      case ADD:
        line(c, 5, 12, 19, 12);
        line(c, 12, 5, 12, 19);
        break;
      case UNDO:
        path(c, 8, 5, 3, 10, 8, 15);
        line(c, 3, 10, 15, 10);
        c.drawArc(9, 10, 21, 21, -90, 157, false, brush);
        break;
      case FILE:
        path(c, 3, 19, 3, 5, 10, 5, 12, 8, 21, 8, 21, 19, 3, 19);
        line(c, 4, 11, 21, 11);
        break;
      case DONE:
        path(c, 4, 12, 10, 18, 20, 6);
        break;
      case EDIT:
        path(c, 4, 20, 5, 15, 17, 3, 21, 7, 9, 19, 4, 20);
        line(c, 14, 6, 18, 10);
        break;
      case WIFI:
        for (int r : new int[] {6, 11, 16})
          c.drawArc(12 - r, 20 - r, 12 + r, 20 + r, -130, 80, false, brush);
        circle(c, 12, 20, 1);
        break;
      case ARROW:
        path(c, 9, 6, 15, 12, 9, 18);
        break;
      case SWATCH:
        brush.setStyle(Paint.Style.FILL);
        circle(c, 12, 12, 11);
        brush.setStyle(Paint.Style.STROKE);
        brush.setStrokeWidth(1.1f);
        brush.setColor(0x260a201b);
        circle(c, 12, 12, 10.6f);
        break;
      case REEL:
        reel(c);
        break;
    }
  }

  int tint(int value, int other, float n) {
    return Color.rgb(
        (int) (Color.red(value) * (1 - n) + Color.red(other) * n),
        (int) (Color.green(value) * (1 - n) + Color.green(other) * n),
        (int) (Color.blue(value) * (1 - n) + Color.blue(other) * n));
  }

  void gradient(int lo, int hi, int... colors) {
    brush.setShader(new LinearGradient(0, lo, 0, hi, colors, null, Shader.TileMode.CLAMP));
  }

  void fill(int k) {
    brush.setShader(null);
    brush.setColor(k);
    brush.setStyle(Paint.Style.FILL);
  }

  void oval(Canvas c, float x, float y, float w, float h) {
    c.drawOval(x - w, y - h, x + w, y + h, brush);
  }

  void reel(Canvas c) {
    fill(0x26040e0b);
    oval(c, 86, 145, 62, 7);
    c.rotate(-18, 84, 84);
    fill(0xff152122);
    gradient(21, 144, 0xff85958b, 0xff202d2c, 0xff071511);
    oval(c, 54, 81, 39, 59);
    fill(0xff364442);
    oval(c, 59, 81, 39, 59);
    int dim = tint(color, 0xff030e09, .59f), shine = tint(color, 0xffffffff, .35f);
    gradient(31, 131, dim, color, shine, color, color, dim);
    c.drawRect(58, 31, 115, 131, brush);
    oval(c, 58, 81, 33, 50);
    for (int i = 0; i < 32; i++) {
      float x = 58 + i * 1.78f;
      fill(0x34051113);
      brush.setStrokeWidth(.9f);
      brush.setStyle(Paint.Style.STROKE);
      c.drawArc(x - 33, 31, x + 33, 131, 90, 180, false, brush);
      brush.setColor(0x36ffffff);
      brush.setStrokeWidth(.63f);
      c.drawArc(x - 32, 31, x + 34, 131, 94, 173, false, brush);
    }
    fill(0xff0b1a19);
    gradient(22, 140, 0xff88948f, 0xff364241, 0xff0f1d1c, 0xff060c0b);
    oval(c, 108, 81, 39, 59);
    c.drawRect(108, 22, 114, 140, brush);
    fill(0xff131f1f);
    oval(c, 114, 81, 39, 59);
    gradient(22, 140, 0xff43514f, 0xff1a2927, 0xff0f1919);
    oval(c, 114, 81, 38, 58);
    c.translate(114, 81);
    c.scale(.65f, 1);
    fill(0xff0d1817);
    circle(c, 0, 0, 51);
    for (int i = 0; i < 8; i++) {
      brush.setStyle(Paint.Style.STROKE);
      brush.setStrokeWidth(1.1f);
      brush.setColor(i % 2 == 0 ? 0x66202c2a : 0x554d5e55);
      circle(c, 0, 0, 21 + i * 4.2f);
    }
    for (int i = 0; i < 7; i++) {
      c.rotate(360f / 7);
      brush.setStrokeCap(Paint.Cap.BUTT);
      brush.setStyle(Paint.Style.STROKE);
      brush.setStrokeWidth(19);
      brush.setColor(dim);
      c.drawArc(-36, -36, 36, 36, 0, 37, false, brush);
      brush.setColor(color);
      brush.setStrokeWidth(14);
      c.drawArc(-36, -36, 36, 36, 3, 34, false, brush);
      brush.setColor(shine);
      brush.setStrokeWidth(.7f);
      for (int j = 32; j < 42; j += 3) c.drawArc(-j, -j, j, j, 3, 34, false, brush);
      fill(0xff66736d);
      circle(c, 36, -4, 1.6f);
    }
    fill(0xff34413e);
    circle(c, 0, 0, 20);
    fill(0xff85958b);
    circle(c, 0, 0, 16);
    fill(0xff071311);
    circle(c, 0, 0, 15);
    fill(0xff244a3d);
    oval(c, -5, 0, 9, 13);
  }
}
