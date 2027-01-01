package in.swapmini.prints;

import java.util.Locale;
import org.json.JSONObject;

/** Merge partial status packets. Never infer a filament change from PAUSE alone. */
final class Report {
  int layer = -1, total = -1, pct = -1, left = -1, nozzle = -1, bed = -1;
  String job = "", state = "", id = "";

  boolean busy() {
    return "RUNNING".equals(state) || paused();
  }

  boolean paused() {
    return "PAUSE".equals(state) || "PAUSED".equals(state);
  }

  boolean changed(Report last) {
    return !last.busy()
        || !busy()
        || layer < last.layer && layer >= 0
        || !last.id.isEmpty() && !id.isEmpty() && !last.id.equals(id)
        || !last.job.isEmpty() && !job.isEmpty() && !last.job.equals(job);
  }

  boolean compatible(Plan p) {
    return p != null
        && !p.sample
        && !p.uncertain
        && busy()
        && p.swaps() > 0
        && total > 0
        && total == p.total
        && layer > 0
        && layer <= p.total
        && (p.model.isEmpty() || p.model.toLowerCase(Locale.ROOT).contains("a1 mini"));
  }

  Report merge(JSONObject v) {
    Report r = new Report();
    r.state = Plan.clip(v.optString("gcode_state", state), 24).toUpperCase(Locale.ROOT);
    r.id = Plan.clip(v.optString("subtask_id", id), 80);
    r.job = Plan.clip(v.optString("subtask_name", job), 110);
    boolean reset = (!busy() && r.busy()) || (!id.isEmpty() && !id.equals(r.id));
    r.layer = v.optInt("layer_num", reset ? -1 : layer);
    r.total = v.optInt("total_layer_num", reset ? -1 : total);
    r.left = v.optInt("mc_remaining_time", reset ? -1 : left);
    r.pct = v.optInt("mc_percent", reset ? -1 : pct);
    r.nozzle = (int) Math.round(v.optDouble("nozzle_temper", nozzle));
    r.bed = (int) Math.round(v.optDouble("bed_temper", bed));
    return r;
  }

  String layers() {
    return layer < 0 ? "Waiting for layer" : "Layer " + layer + (total > 0 ? " / " + total : "");
  }

  String status() {
    if (state.isEmpty()) return "Waiting";
    return paused()
        ? "Paused"
        : "RUNNING".equals(state)
            ? "Printing"
            : state.substring(0, 1) + state.substring(1).toLowerCase(Locale.ROOT);
  }

  String summary() {
    return status() + (busy() ? "  ·  " + layers() + (pct >= 0 ? "  ·  " + pct + "%" : "") : "");
  }

  String pauseNote(Plan p) {
    if (compatible(p) && p.next() != null && Math.abs(layer - p.next().layer) <= 1)
      return "If prompted for a swap, check "
          + p.label(p.next().tool)
          + " · L"
          + p.next().layer
          + ". Confirm on the printer.";
    return "Check the A1 mini screen for the reason before changing filament.";
  }
}
