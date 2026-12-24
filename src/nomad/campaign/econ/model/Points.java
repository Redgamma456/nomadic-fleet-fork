package nomad.campaign.econ.model;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import nomad.campaign.econ.Commod;
import nomad.campaign.econ.Work;

// The point system (#54). A row with points:1 counts in points, as a planet does: its makes and
// uses cells are added to the size (supplies:2 at size 3 is 5 points). This turns points into
// goods a month.
//  - One point of a good is worth what Theory of Toolbox makes of it, made and used apart.
//  - A ship is no planet, so a point is worth less: `penalty` off at startPops, `endPenalty` off
//    from fullPops, in a straight line between. Food made has a line of its own, with nothing off
//    from foodPops. The pops are those of the ship, or of the Flotilla.
//  - Outside a centralised industry a point is worth `workShare` of that, food made excepted.
//  - A row's own `worth` is the part of all that its points have: the Heart of the Fleet's 0.67.
//  - A colony item gives its own points to the Work it is put in, or `fleetItem` to every line
//    that makes the good when the whole fleet uses it.
public final class Points {

  public static final Points NONE = new Points(null, null, null, 0f, 0f, 0f, 0f, 0f, 1f, 0f);

  public final Map<String, Float> made;
  public final Map<String, Float> used;
  public final Map<String, Map<String, Float>> items;
  public final float penalty;
  public final float startPops;
  public final float endPenalty;
  public final float fullPops;
  public final float foodPops;
  public final float workShare;
  public final float fleetItem;

  public Points(Map<String, Float> made, Map<String, Float> used,
      Map<String, Map<String, Float>> items, float penalty, float startPops, float endPenalty,
      float fullPops, float foodPops, float workShare, float fleetItem) {
    this.made = copy(made);
    this.used = copy(used);
    this.items = items == null ? Collections.<String, Map<String, Float>>emptyMap()
        : Collections.unmodifiableMap(new LinkedHashMap<String, Map<String, Float>>(items));
    this.penalty = penalty;
    this.startPops = startPops;
    this.endPenalty = endPenalty;
    this.fullPops = fullPops;
    this.foodPops = foodPops;
    this.workShare = workShare;
    this.fleetItem = fleetItem;
  }

  private static Map<String, Float> copy(Map<String, Float> from) {
    return from == null ? Collections.<String, Float>emptyMap()
        : Collections.unmodifiableMap(new LinkedHashMap<String, Float>(from));
  }

  // The part of a point's full worth these pops get: 0.05 at 500, a third from 50,000.
  public float ramp(float pops) {
    return line(pops, fullPops, top());
  }

  // The same for food made: 0.05 at 500, all of it from 25,000.
  public float foodRamp(float pops) {
    return line(pops, foodPops, 1f);
  }

  // The most a point is worth, from fullPops.
  public float top() {
    return 1f - Math.max(0f, Math.min(1f, endPenalty));
  }

  private float line(float pops, float toPops, float top) {
    if (!(toPops > startPops)) {
      return top;
    }
    float from = 1f - Math.max(0f, Math.min(1f, penalty));
    float along = Math.max(0f, Math.min(1f, (pops - startPops) / (toPops - startPops)));
    return from + (top - from) * along;
  }

  // What an item adds to a good, in points, in the one Work it is put in.
  public float item(String item, String good) {
    Map<String, Float> goods = item == null ? null : items.get(item);
    Float v = goods == null ? null : goods.get(good);
    return v == null ? 0f : v.floatValue();
  }

  // What the items the whole fleet uses add to every line that makes this good. A corrupted
  // nanoforge gives nothing this way: its one point is no more in a single Work.
  public float fleetItems(List<String> fleet, String good) {
    if (fleet == null || fleet.isEmpty()) {
      return 0f;
    }
    float sum = 0f;
    for (String id : fleet) {
      if (!Work.CORRUPTED_NANOFORGE.equals(id) && item(id, good) > 0f) {
        sum += fleetItem;
      }
    }
    return sum;
  }

  // Whether an item does anything for a Work: it raises a good the Work makes, or it is the
  // Research Lab's processor.
  public boolean fits(String item, WorkDef def) {
    if (def != null && Works.RESEARCH_LAB.equals(def.id)) {
      return Works.HYPERDIMENSIONAL_PROCESSOR.equals(item);
    }
    if (def == null || !def.isPoints()) {
      return false;
    }
    for (String good : def.base().makes.keySet()) {
      if (item(item, good) > 0f) {
        return true;
      }
    }
    return false;
  }

  public static final String PARAM_WORTH = "worth";

  float madeWorth(WorkSize row, String good, boolean central, Growth g) {
    float full = row.param("made_" + good, value(made, good)) * row.param(PARAM_WORTH, 1f);
    return Commod.FOOD.equals(good) ? full * g.foodRamp
        : full * g.ramp * (central ? 1f : workShare);
  }

  float usedWorth(WorkSize row, String good, boolean central, float ramp) {
    float full = row.param("used_" + good, value(used, good)) * row.param(PARAM_WORTH, 1f);
    return full * ramp * (central ? 1f : workShare);
  }

  private static float value(Map<String, Float> from, String good) {
    Float v = from.get(good);
    return v == null ? 0f : v.floatValue();
  }

  // ---------- deposits

  // A deposit's points: sparse -1, moderate 0, abundant 1, rich 2, ultrarich 3. The tier is the
  // number the deposit has always had here: 0.5, 1, 1.5, 2 and 3.
  public static float deposit(float tier) {
    if (tier < 0.75f) {
      return -1f;
    }
    if (tier < 1.25f) {
      return 0f;
    }
    if (tier < 1.75f) {
      return 1f;
    }
    return tier < 2.5f ? 2f : 3f;
  }
}
