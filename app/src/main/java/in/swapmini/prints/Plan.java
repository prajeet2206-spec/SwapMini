package in.swapmini.prints;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.regex.*;
import java.util.zip.*;

/** Zero-based tool IDs throughout. All displayed layers are one-based. */
final class Plan {
  static final int N = 64, MAX = 20000;
  static final long LIMIT = 384L * 1024 * 1024;

  static class Step {
    final int tool, layer, minutes;

    Step(int t, int l, int m) {
      tool = t;
      layer = l;
      minutes = m;
    }
  }

  final List<Step> steps = new ArrayList<>();
  final String[] hex = new String[N], names = new String[N], materials = new String[N];
  String file = "", plate = "", model = "";
  int total, done, duration = -1, pauses;
  boolean sample, uncertain;

  Plan() {
    Arrays.fill(hex, "");
    Arrays.fill(names, "");
    Arrays.fill(materials, "");
  }

  int swaps() {
    return steps.size() - 1;
  }

  Step current() {
    return steps.get(done);
  }

  Step next() {
    return done < swaps() ? steps.get(done + 1) : null;
  }

  int number(int i) {
    return i + 1;
  }

  Set<Integer> tools() {
    Set<Integer> set = new LinkedHashSet<>();
    for (Step s : steps) set.add(s.tool);
    return set;
  }

  int sameLayer() {
    int n = 0;
    for (int i = 1; i < steps.size(); i++) if (steps.get(i - 1).layer == steps.get(i).layer) n++;
    return n;
  }

  String name(int t) {
    if (!names[t].isEmpty()) return names[t];
    String color = hex[t];
    if (color.isEmpty()) return "Filament " + number(t);
    int rgb = Integer.parseInt(color.substring(1), 16),
        r = rgb >> 16,
        g = (rgb >> 8) & 255,
        b = rgb & 255;
    int max = Math.max(r, Math.max(g, b)), min = Math.min(r, Math.min(g, b)), d = max - min;
    if (max < 48) return "Black";
    if (d < 24)
      return max > 232 ? "White" : max >= 166 ? "Silver" : max >= 95 ? "Grey" : "Graphite";
    double h =
        60.0
            * (max == r
                ? (g - b) / (double) d
                : max == g ? 2 + (b - r) / (double) d : 4 + (r - g) / (double) d);
    if (h < 0) h += 360;
    if (h < 13 || h >= 345) return min > 130 ? "Pink" : "Red";
    if (h < 43) return max < 156 ? "Brown" : "Orange";
    if (h < 67) return "Yellow";
    if (h < 90) return "Lime";
    if (h < 160) return "Green";
    if (h < 198) return max < 165 ? "Teal" : "Aqua";
    if (h < 253) return "Blue";
    if (h < 301) return "Purple";
    return "Pink";
  }

  String label(int t) {
    return "F" + number(t) + " · " + name(t);
  }

  String title() {
    String n = file.replaceFirst("(?i)(\\.gcode)?\\.3mf$|(?i)\\.gcode$", "");
    return n + (plate.isEmpty() ? "" : "  /  " + plate);
  }

  static String clip(String s, int n) {
    s = s.replaceAll("[\\p{Cntrl}\\u202a-\\u202e\\u2066-\\u2069]", " ").trim();
    return s.substring(0, Math.min(s.length(), n));
  }

  static String time(int m) {
    return m < 0
        ? "—"
        : m < 60 ? m + " min" : m / 60 + " h" + (m % 60 > 0 ? " " + m % 60 + " min" : "");
  }

  static Plan demo() {
    Plan p = new Plan();
    p.file = "Orbit keyring";
    p.sample = true;
    p.total = 36;
    p.duration = 48;
    String[] cols = {"#FF782B", "#93DCC6", "#292F35", "#CACFD6"};
    String[] title = {"Sunny orange", "Mint", "Black", "Silver"};
    for (int i = 0; i < 4; i++) {
      p.names[i] = title[i];
      p.hex[i] = cols[i];
      p.materials[i] = "PLA+";
    }
    for (int[] s :
        new int[][] {{0, 1, 48}, {1, 12, 31}, {2, 21, 19}, {3, 21, 16}, {0, 28, 9}, {2, 34, 4}})
      p.steps.add(new Step(s[0], s[1], s[2]));
    return p;
  }

  static class Limited extends FilterInputStream {
    long left;

    Limited(InputStream s, long max) {
      super(s);
      left = max;
    }

    void count(int n) throws IOException {
      if (n > 0 && (left -= n) < 0)
        throw new IOException("Export a smaller plate. The file limit is 384 MiB.");
    }

    public int read() throws IOException {
      int i = super.read();
      if (i >= 0) count(1);
      return i;
    }

    public int read(byte[] b, int i, int n) throws IOException {
      int v = super.read(b, i, n);
      count(v);
      return v;
    }
  }

  static void copy(InputStream source, File out) throws IOException {
    try (InputStream in = new Limited(source, LIMIT);
        OutputStream dest = new FileOutputStream(out)) {
      byte[] b = new byte[65536];
      int n;
      while ((n = in.read(b)) != -1) dest.write(b, 0, n);
    }
  }

  static List<String> plates(File f) throws IOException {
    try (InputStream in = new FileInputStream(f)) {
      if (in.read() != 'P' || in.read() != 'K') return Collections.singletonList("");
    }
    ArrayList<String> entries = new ArrayList<>();
    try (ZipFile z = new ZipFile(f)) {
      if (z.size() > 10000) throw new IOException("Too many files. Export a single sliced plate.");
      for (Enumeration<? extends ZipEntry> e = z.entries(); e.hasMoreElements(); ) {
        ZipEntry item = e.nextElement();
        if (!item.isDirectory()
            && item.getName().toLowerCase(Locale.ROOT).matches("(metadata/)?[^/]+\\.gcode")) {
          if (entries.contains(item.getName()))
            throw new IOException("Duplicate plates. Export each plate separately.");
          entries.add(item.getName());
        }
      }
    }
    if (entries.isEmpty())
      throw new IOException(
          "No sliced G-code inside. In Bambu Studio, slice the plate and export the sliced plate"
              + " file, not the project.");
    Collections.sort(entries);
    return entries;
  }

  static Plan open(File f, String file, String path) throws IOException {
    Plan p;
    if (path.isEmpty()) {
      try (InputStream raw = new FileInputStream(f)) {
        p = parse(raw);
      }
    } else
      try (ZipFile z = new ZipFile(f)) {
        ZipEntry g = z.getEntry(path);
        if (g == null) throw new IOException("Plate no longer available.");
        CRC32 check = new CRC32();
        try (InputStream raw = new CheckedInputStream(z.getInputStream(g), check)) {
          p = parse(raw);
        }
        if (g.getCrc() != check.getValue())
          throw new IOException("Damaged plate data. Export it again.");
        p.plate =
            clip(new File(path).getName().replaceFirst("(?i)\\.gcode$", "").replace('_', ' '), 48);
        ZipEntry config = z.getEntry("Metadata/project_settings.config");
        if (config != null && config.getSize() >= 0 && config.getSize() < 2000000) {
          try (InputStream data = z.getInputStream(config)) {
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int r;
            while ((r = data.read(buf)) > 0 && o.size() + r <= 2000000) o.write(buf, 0, r);
            String cfg = o.toString("UTF-8");
            Matcher a =
                Pattern.compile(
                        "\"(filament_colour|filament_type)\"\\s*:\\s*\\[([^\\]]{1,8000})\\]")
                    .matcher(cfg);
            while (a.find()) p.filaments(a.group(1), a.group(2), true);
          }
        }
      }
    p.file = clip(file, 140);
    return p;
  }

  void filaments(String key, String raw, boolean fallback) {
    String[] a = raw.split("[;,]", N + 1);
    for (int i = 0; i < a.length && i < N; i++) {
      String v = a[i].replace("\"", "").trim();
      if (key.equals("filament_type")) {
        if (!fallback || materials[i].isEmpty()) materials[i] = clip(v, 22);
      } else if ((!fallback || hex[i].isEmpty()) && v.matches("#[A-Fa-f0-9]{6}([A-Fa-f0-9]{2})?"))
        hex[i] = v.substring(0, 7).toUpperCase(Locale.ROOT);
    }
  }

  static final Pattern NUM =
      Pattern.compile(
          "(?i)^;\\s*(?:layer num/total_layer_count|layer"
              + " number|layer)\\s*:\\s*(\\d{1,6})(?:\\s*/\\s*(\\d{1,6}))?.*");
  static final Pattern ALL = Pattern.compile("(?i)^;\\s*total layer number\\s*:\\s*(\\d{1,6}).*");
  static final Pattern CONFIG =
      Pattern.compile(
          "(?i)^;\\s*(filament_colou?r|filament_type|initial_tool|initial_extruder|initial_filament_id|printer_model|print_sequence)\\s*=\\s*(.*)");
  static final Pattern TOOL = Pattern.compile("(?i)^T(\\d{1,5})(?=[\\s;]|$).*");
  static final Pattern PROGRESS = Pattern.compile("(?:^|\\s)([LR])(\\d{1,6})(?=\\s|$|;)");
  static final Pattern PAUSE = Pattern.compile("(?i)^M400\\s+U1(?:\\s|;|$).*");
  static final Pattern SWITCH = Pattern.compile("^M620\\s+S(\\d{1,4})A(?:\\s|;|$).*");

  static Plan parse(InputStream stream) throws IOException {
    Plan p = new Plan();
    BufferedReader in =
        new BufferedReader(
            new InputStreamReader(
                new SequenceInputStream(
                    new Limited(stream, LIMIT), new ByteArrayInputStream(new byte[] {10})),
                StandardCharsets.UTF_8),
            65536);
    int layer = 0, initial = -1, setup = -1, remain = -1, declared = 0, max = 0;
    boolean body = false, end = false, first = true;
    String line;
    // Cap individual lines so that a malformed binary file cannot fill the heap.
    char[] buf = new char[32768];
    int len;
    StringBuilder row = new StringBuilder();
    while ((len = in.read(buf)) != -1) {
      for (int pos = 0; pos < len; pos++) {
        char c = buf[pos];
        if (c != '\n' && c != '\r') {
          if (c == '\0') throw new IOException("Choose plain G-code or a sliced .gcode.3mf.");
          if (row.length() >= 524288)
            throw new IOException("Unusually long G-code line. Re-export the sliced plate.");
          if (!(first && row.length() == 0 && c == '\ufeff')) row.append(c);
          continue;
        }
        if (row.length() == 0) continue;
        first = false;
        line = row.toString().trim();
        row.setLength(0);
        if (line.isEmpty() || line.charAt(0) == 'G') continue;
        Matcher m;
        if (line.charAt(0) == ';') {
          if (line.startsWith("; MACHINE_END_GCODE_START")) {
            end = true;
            continue;
          }
          if (line.equalsIgnoreCase("; CHANGE_LAYER")
              || line.equalsIgnoreCase(";CHANGE_LAYER")
              || line.equalsIgnoreCase(";LAYER_CHANGE")
              || line.equalsIgnoreCase("; LAYER_CHANGE")) {
            layer++;
            body = true;
            continue;
          }
          if ((m = NUM.matcher(line)).matches()) {
            layer = Math.max(1, Integer.parseInt(m.group(1)));
            body = true;
            if (m.group(2) != null) declared = Integer.parseInt(m.group(2));
            max = Math.max(layer, max);
            continue;
          }
          if ((m = ALL.matcher(line)).matches()) {
            declared = Integer.parseInt(m.group(1));
            continue;
          }
          if ((m = CONFIG.matcher(line)).matches()) {
            String key = m.group(1).toLowerCase(Locale.ROOT), v = m.group(2).trim();
            if (key.startsWith("filament_")) p.filaments(key, v, false);
            else if (key.startsWith("initial") && v.matches("\\d{1,2}") && Integer.parseInt(v) < N)
              initial = Integer.parseInt(v);
            else if (key.equals("printer_model")) p.model = clip(v, 70);
            else if (key.equals("print_sequence") && v.toLowerCase(Locale.ROOT).contains("object"))
              throw new IOException("Print by object is unsupported. Re-slice by layer.");
          }
          continue;
        }
        if (end) continue;
        if (line.startsWith("M73 ")) {
          int comment = line.indexOf(';');
          m = PROGRESS.matcher(comment < 0 ? line : line.substring(0, comment));
          while (m.find()) {
            int v = Integer.parseInt(m.group(2));
            if (m.group(1).equals("L") && v > 0) {
              layer = v;
              max = Math.max(layer, max);
              body = true;
            }
            if (m.group(1).equals("R")) {
              remain = v;
              p.duration = Math.max(p.duration, v);
            }
          }
          continue;
        }
        if (body && PAUSE.matcher(line).matches()) {
          p.pauses++;
          continue;
        }
        if (!body && (m = SWITCH.matcher(line)).matches()) {
          int t = Integer.parseInt(m.group(1));
          if (t < N) setup = t;
          continue;
        }
        if (!(m = TOOL.matcher(line)).matches()) continue;
        int t = Integer.parseInt(m.group(1));
        if (t >= N) continue;
        if (!body) {
          setup = t;
          continue;
        }
        if (p.steps.isEmpty()) {
          int start = setup >= 0 ? setup : initial;
          if (start < 0) {
            if (layer > 1) p.uncertain = true;
            start = t;
          }
          p.steps.add(new Step(start, 1, p.duration));
        }
        Step prev = p.steps.get(p.steps.size() - 1);
        if (layer < prev.layer)
          throw new IOException("Layer order reset. Re-slice using print by layer.");
        if (prev.tool != t) p.steps.add(new Step(t, layer, remain));
        if (p.steps.size() > MAX)
          throw new IOException("Over 19,999 changes. Export a smaller plate.");
      }
    }
    if (!body)
      throw new IOException(
          "No layer markers found. Export a sliced A1 mini plate from Bambu Studio.");
    if (p.steps.isEmpty()) {
      int start = setup >= 0 ? setup : initial;
      if (start < 0)
        throw new IOException(
            "No numbered tool selections. Check the multicolour preview and re-export the sliced"
                + " plate.");
      p.steps.add(new Step(start, 1, p.duration));
    }
    p.total = Math.max(Math.max(layer, max), declared);
    return p;
  }

  void write(DataOutputStream out) throws IOException {
    out.writeInt(2);
    out.writeUTF(file);
    out.writeUTF(plate);
    out.writeUTF(model);
    out.writeBoolean(sample);
    out.writeBoolean(uncertain);
    out.writeInt(total);
    out.writeInt(done);
    out.writeInt(duration);
    out.writeInt(pauses);
    for (int t = 0; t < N; t++) {
      out.writeUTF(names[t]);
      out.writeUTF(hex[t]);
      out.writeUTF(materials[t]);
    }
    out.writeInt(steps.size());
    for (Step s : steps) {
      out.writeInt(s.tool);
      out.writeInt(s.layer);
      out.writeInt(s.minutes);
    }
  }

  static Plan read(DataInputStream i) throws IOException {
    if (i.readInt() != 2) throw new IOException();
    Plan p = new Plan();
    p.file = i.readUTF();
    p.plate = i.readUTF();
    p.model = i.readUTF();
    p.sample = i.readBoolean();
    p.uncertain = i.readBoolean();
    p.total = i.readInt();
    p.done = i.readInt();
    p.duration = i.readInt();
    p.pauses = i.readInt();
    for (int t = 0; t < N; t++) {
      p.names[t] = i.readUTF();
      p.hex[t] = i.readUTF();
      p.materials[t] = i.readUTF();
    }
    int n = i.readInt();
    if (n < 1 || n > MAX || p.done < 0 || p.done >= n) throw new IOException();
    for (int j = 0; j < n; j++) {
      int t = i.readInt();
      if (t < 0 || t >= N) throw new IOException();
      p.steps.add(new Step(t, i.readInt(), i.readInt()));
    }
    return p;
  }
}
