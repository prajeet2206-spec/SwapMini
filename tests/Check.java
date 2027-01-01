package in.swapmini.prints;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
import org.json.JSONObject;

public class Check {
  static int count;

  static void ok(boolean c, String label) {
    if (!c) throw new AssertionError(label);
    System.out.println(++count + " OK " + label);
  }

  static Plan read(String raw) throws Exception {
    return Plan.parse(new ByteArrayInputStream(raw.getBytes(StandardCharsets.UTF_8)));
  }

  static void fails(String s, String title) throws Exception {
    try {
      read(s);
      throw new AssertionError("Accepted: " + title);
    } catch (IOException x) {
      ok(true, title);
    }
  }

  static void entry(ZipOutputStream z, String name, String d) throws Exception {
    z.putNextEntry(new ZipEntry(name));
    z.write(d.getBytes(StandardCharsets.UTF_8));
    z.closeEntry();
  }

  static final String DEMO =
      "; total layer number: 36\r\n"
          + "; printer_model = Bambu Lab A1 mini\r\n"
          + "; filament_colour = #FF782B;#a9ffff;#242424;#ccccccff\r\n"
          + "; filament_type = PLA;PLA;PLA;PLA\n"
          + "M73 P0 R48\n"
          + "  M620 S0A  ; set up\n"
          + "   T0   ; start\n"
          + "T1000\n"
          + "; MACHINE_START_GCODE_END\n"
          + "; CHANGE_LAYER\n"
          + "; layer num/total_layer_count: 1/36\n"
          + "M73 L1\n"
          + "G1 E1\n"
          + "; CHANGE_LAYER\n"
          + "; layer num/total_layer_count: 12/36\n"
          + "M73 L12\n"
          + "M73 P32 R31\n"
          + "M620 S1A\n"
          + "T1\n"
          + "M621 S1A\n"
          + "T1\n"
          + "; CHANGE_LAYER\n"
          + "; layer num/total_layer_count: 21/36\n"
          + "M73 L21\n"
          + "M73 P60 R19\n"
          + "T2\n"
          + "M400 U1 ; custom pause\n"
          + "M73 P66 R16\n"
          + "T3\n"
          + "; CHANGE_LAYER\n"
          + "M73 L28\n"
          + "T0\n"
          + "; CHANGE_LAYER\n"
          + "M73 L34\n"
          + "T2\n"
          + "; MACHINE_END_GCODE_START\n"
          + "T255\n"
          + "T0";

  public static void main(String[] a) throws Exception {
    Plan p = read(DEMO);
    ok(
        p.swaps() == 5 && p.total == 36 && p.current().tool == 0 && p.tools().size() == 4,
        "4 filaments + 5 changes");
    ok(
        p.steps.get(1).layer == 12
            && p.steps.get(2).layer == 21
            && p.steps.get(3).layer == 21
            && p.sameLayer() == 1,
        "mid-layer pair");
    ok(p.steps.get(4).layer == 28 && p.steps.get(5).layer == 34, "M73 L fallback");
    ok(
        p.duration == 48 && p.next().minutes == 31 && p.pauses == 1,
        "remaining time + explicit pause");
    ok(
        p.hex[3].equals("#CCCCCC") && p.materials[2].equals("PLA") && p.name(0).equals("Orange"),
        "colour metadata");
    ok(p.name(2).equals("Black") && p.name(3).equals("Silver"), "dark and neutral");
    ok(
        read("T1\n; CHANGE_LAYER\nT2\n; CHANGE_LAYER\nT0").steps.get(2).layer == 2,
        "no trailing newline");
    ok(read("M620 S3A\n; CHANGE_LAYER\nT0\nT255").current().tool == 3, "M620 first tool");
    ok(read("; initial_tool = 2\n; CHANGE_LAYER\nT1").current().tool == 2, "initial tool comment");
    ok(read("T0\n; CHANGE_LAYER\nT1000\nT255").swaps() == 0, "ignore special tools");
    ok(read("; layer num/total_layer_count: 13/16\nT1").uncertain, "flag missing start");
    fails("T0", "missing layers");
    fails("; CHANGE_LAYER\nG1 X2", "no tool IDs");
    fails("; print_sequence = by object\nT0\n; CHANGE_LAYER", "by object");
    fails("\u0000\u0000", "binary file");
    File zip = File.createTempFile("tests", ".3mf");
    try (ZipOutputStream out = new ZipOutputStream(new FileOutputStream(zip))) {
      entry(out, "3D/3dmodel.model", "");
    }
    try {
      Plan.plates(zip);
      throw new AssertionError("unsliced");
    } catch (IOException x) {
      ok(true, "unsliced 3MF");
    }
    try (ZipOutputStream out = new ZipOutputStream(new FileOutputStream(zip))) {
      entry(out, "Metadata/plate_2.gcode", "T1\n; CHANGE_LAYER\nT2");
      entry(out, "Metadata/plate_1.gcode", DEMO);
      entry(
          out,
          "Metadata/project_settings.config",
          "{\"filament_colour\":[\"#FF7722\",\"#111111\",\"#0000ff\"]}");
    }
    List<String> plates = Plan.plates(zip);
    ok(plates.size() == 2 && plates.get(0).endsWith("1.gcode"), "multiple archive plates");
    Plan p2 = Plan.open(zip, "Test.gcode.3mf", plates.get(0));
    ok(p2.swaps() == 5 && p2.title().startsWith("Test  /  plate 1"), "compressed G-code");
    ok(
        Plan.open(zip, "Test.gcode.3mf", plates.get(1)).hex[2].equals("#0000FF"),
        "archive colour fallback");
    zip.delete();
    ByteArrayOutputStream stored = new ByteArrayOutputStream();
    p.done = 2;
    p.names[3] = "Moon dust";
    p.write(new DataOutputStream(stored));
    Plan restored = Plan.read(new DataInputStream(new ByteArrayInputStream(stored.toByteArray())));
    ok(
        restored.current().tool == 2
            && restored.next().layer == 21
            && restored.name(3).equals("Moon dust"),
        "restore log and aliases");
    ok(
        PrinterLink.local("192.168.0.9")
            && PrinterLink.local("10.0.0.5")
            && PrinterLink.local("172.31.0.8")
            && !PrinterLink.local("172.32.0.8")
            && !PrinterLink.local("192.168.4.280")
            && !PrinterLink.local("8.8.8.8"),
        "private addresses only");
    try (InputStream ca = new FileInputStream("app/src/main/res/raw/bbl_ca.pem")) {
      ok(PrinterLink.trust(ca) != null, "load printer CA bundle");
    }
    Report r =
        new Report()
            .merge(
                new JSONObject(
                    "{\"gcode_state\":\"RUNNING\",\"layer_num\":20,\"total_layer_num\":36,\"mc_percent\":48,\"subtask_name\":\"Keyring\"}"));
    ok(r.compatible(p) && !r.compatible(Plan.demo()), "link only compatible non-demo");
    Report paused = r.merge(new JSONObject("{\"gcode_state\":\"PAUSE\",\"layer_num\":21}"));
    ok(
        paused.paused()
            && paused.pct == 48
            && paused.total == 36
            && !paused.changed(r)
            && paused.pauseNote(p).contains("Moon dust"),
        "merge delta and label pause");
    ok(
        !paused.merge(new JSONObject("{\"total_layer_num\":81}")).compatible(p),
        "reject wrong layer count");
    ok(paused.merge(new JSONObject("{\"layer_num\":1}")).changed(paused), "unlink when restarted");
    ok(
        paused.merge(new JSONObject("{\"subtask_name\":\"Other\"}")).changed(paused),
        "unlink when job changes");
    ok(
        !paused.merge(new JSONObject("{\"layer_num\":30}")).pauseNote(p).contains("Moon dust"),
        "unrelated pause is generic");
    String serial = "A12345678912345", topic = "device/" + serial + "/report";
    ByteArrayOutputStream wire = new ByteArrayOutputStream();
    DataOutputStream d = new DataOutputStream(wire);
    d.write(new byte[] {32, 2, 0, 0, (byte) 144, 3, 0, 1, 0});
    String msg = "{\"print\":{\"layer_num\":12}}";
    d.writeByte(0x30);
    d.writeByte(2 + topic.length() + msg.length());
    d.writeUTF(topic);
    d.writeBytes(msg);
    List<String> seen = new ArrayList<>();
    ByteArrayOutputStream sent = new ByteArrayOutputStream();
    try {
      new PrinterLink()
          .exchange(
              new ByteArrayInputStream(wire.toByteArray()), sent, serial, "mockcode", seen::add);
    } catch (EOFException x) {
    }
    String bytes = sent.toString("ISO-8859-1");
    ok(
        bytes.contains(topic)
            && bytes.contains("bblp")
            && bytes.contains("pushall")
            && !bytes.contains("pause")
            && !bytes.contains("resume"),
        "status request only");
    ok(seen.size() == 1 && seen.get(0).equals(msg), "simulated MQTT report");
    try {
      new PrinterLink()
          .exchange(
              new ByteArrayInputStream(new byte[] {32, 2, 0, 5}),
              sent,
              serial,
              "mockcode",
              seen::add);
      throw new AssertionError();
    } catch (PrinterLink.Rejected x) {
      ok(true, "reject unsuccessful login");
    }
  }
}
