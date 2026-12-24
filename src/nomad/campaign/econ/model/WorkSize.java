package nomad.campaign.econ.model;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class WorkSize {

  public static final List<String> COLUMNS = Collections.unmodifiableList(Arrays.asList(
      "id", "work", "size", "name", "category", "scope", "space", "staff", "cost", "makes", "uses",
      "params", "illustration", "effect", "plugin", "line", "from"));

  public static final class Line {

    public final Map<String, Float> makes;
    public final Map<String, Float> uses;

    Line(Map<String, Float> makes, Map<String, Float> uses) {
      this.makes = Collections.unmodifiableMap(makes);
      this.uses = Collections.unmodifiableMap(uses);
    }
  }

  public final String rowId;
  public final String work;
  public final int size;
  public final float space;
  public final float staff;
  public final float cost;
  public final Map<String, Float> makes;
  public final Map<String, Float> uses;
  public final List<Line> lines;
  public final Map<String, Float> params;

  public final String name;
  public final String category;
  public final String scope;
  public final String illustration;
  public final String effect;
  public final String plugin;
  public final String sourceMod;
  public final boolean ownRow;
  // Tiers (#28): the tier tree this row's Work belongs to, and the tier it upgrades from. Both
  // empty on an ordinary Work.
  public final String line;
  public final String from;
  // Points (#54), on a row turned into goods: what it makes and uses in points, for the mining
  // rigs before their deposit is counted. Empty on any other row.
  public final Map<String, Float> madePoints = new LinkedHashMap<String, Float>();
  public final Map<String, Float> usedPoints = new LinkedHashMap<String, Float>();
  // The mining rigs: points from items, cores and improving, and goods a point is worth.
  private final Map<String, Float> bonusPoints = new LinkedHashMap<String, Float>();
  private final Map<String, Float> worth = new LinkedHashMap<String, Float>();

  private WorkSize(String rowId, String work, int size, float space, float staff, float cost,
      Map<String, Float> makes, Map<String, Float> uses, List<Line> lines,
      Map<String, Float> params, String name, String category, String scope, String illustration,
      String effect, String plugin, String sourceMod, boolean ownRow, String line, String from) {
    this.rowId = rowId;
    this.work = work;
    this.size = size;
    this.space = space;
    this.staff = staff;
    this.cost = cost;
    this.makes = Collections.unmodifiableMap(makes);
    this.uses = Collections.unmodifiableMap(uses);
    this.lines = Collections.unmodifiableList(lines);
    this.params = Collections.unmodifiableMap(params);
    this.name = name;
    this.category = category;
    this.scope = scope;
    this.illustration = illustration;
    this.effect = effect;
    this.plugin = plugin;
    this.sourceMod = sourceMod;
    this.ownRow = ownRow;
    this.line = line == null ? "" : line;
    this.from = from == null ? "" : from;
  }

  // This row without points grown to another size: Space, staff and cost as given, its goods and
  // credit upkeep times the size.
  WorkSize grown(int toSize, float toSpace, float toStaff, float toCost) {
    List<Line> scaledLines = new ArrayList<Line>();
    for (Line l : lines) {
      scaledLines.add(new Line(times(l.makes, toSize), times(l.uses, toSize)));
    }
    Map<String, Float> scaledParams = new LinkedHashMap<String, Float>(params);
    scale(scaledParams, Works.PARAM_UPKEEP_CREDITS, toSize);
    return with(toSize, toSpace, toStaff, toCost, times(makes, toSize), times(uses, toSize),
        scaledLines, scaledParams);
  }

  private WorkSize with(int toSize, float toSpace, float toStaff, float toCost,
      Map<String, Float> toMakes, Map<String, Float> toUses, List<Line> toLines,
      Map<String, Float> toParams) {
    return new WorkSize(rowId + "@" + toSize, work, toSize, toSpace, toStaff, toCost, toMakes,
        toUses, toLines, toParams, name, category, scope, illustration, effect, plugin, sourceMod,
        ownRow, line, from);
  }

  // This row with other staff and part of its credit upkeep.
  WorkSize with(float toStaff, float upkeep) {
    Map<String, Float> toParams = new LinkedHashMap<String, Float>(params);
    scale(toParams, Works.PARAM_UPKEEP_CREDITS, upkeep);
    return with(size, space, toStaff, cost, makes, uses, lines, toParams);
  }

  // The Grand Exchange's row with what an alpha core and a dealmaker holosuite do for it (#63).
  WorkSize trading(boolean alpha, boolean dealmaker) {
    float more = dealmaker ? Brokerage.DEALMAKER_CREDITS : 1f;
    List<Line> toLines = new ArrayList<Line>();
    for (Line l : lines) {
      toLines.add(new Line(times(l.makes, more), l.uses));
    }
    Map<String, Float> toParams = new LinkedHashMap<String, Float>(params);
    scale(toParams, Works.PARAM_SALE_UNITS, alpha ? Brokerage.ALPHA_UNITS : 1f);
    scale(toParams, Works.PARAM_TRADE_CREDITS, dealmaker ? Brokerage.DEALMAKER_COLONIES : 1f);
    toParams.put(Works.PARAM_SALE_PRICE,
        Float.valueOf(Brokerage.PRICE_STEP * ((alpha ? 1 : 0) + (dealmaker ? 1 : 0))));
    WorkSize row = with(size, space, staff, cost, times(makes, more), uses, toLines, toParams);
    row.madePoints.putAll(madePoints);
    return row;
  }

  private static void scale(Map<String, Float> into, String name, float mult) {
    Float v = into.get(name);
    if (v != null) {
      into.put(name, Float.valueOf(v.floatValue() * mult));
    }
  }

  // Params worth this much a point (#53): whole things, so few pops don't make them smaller.
  private static final List<String> STEPPED =
      Collections.unmodifiableList(Arrays.asList("salvage_pct", "surveys", "dmods", "ground_raid_pct"));

  // A points row can hold a good at this many points or more, whatever the size, or stop it at
  // this many.
  private static final String PARAM_MIN_POINTS = "min_points";
  private static final String PARAM_MAX_POINTS = "max_points";

  // This row in goods at a size (#54). `out` and `in` are the points a core and improving add to
  // each good made and take off each good used; `item` is the colony item put in this Work.
  // A good below 1 point before those is not made (or used), and they don't change that. An
  // input several lines name is one input: each line takes its share, by the points it makes.
  WorkSize inGoods(int n, float toSpace, float toStaff, float toCost, Growth g, boolean central,
      int out, int in, String item) {
    boolean mines = Works.mines(work);
    Map<String, Float> bonus = new LinkedHashMap<String, Float>();
    Map<String, Float> rates = new LinkedHashMap<String, Float>();
    Map<String, Float> madePts = new LinkedHashMap<String, Float>();
    Map<String, Float> usedPts = new LinkedHashMap<String, Float>();
    Map<String, Float> goods = new LinkedHashMap<String, Float>();
    Map<String, Float> inputs = new LinkedHashMap<String, Float>();
    float[] share = new float[lines.size()];
    List<Map<String, Float>> lineMakes = new ArrayList<Map<String, Float>>();
    for (int l = 0; l < share.length; l++) {
      Map<String, Float> made = new LinkedHashMap<String, Float>();
      for (Map.Entry<String, Float> e : lines.get(l).makes.entrySet()) {
        String good = e.getKey();
        float more = out + g.points.item(item, good) + g.points.fleetItems(g.fleetItems, good);
        float base = points(n, e.getValue().floatValue());
        float rate = g.points.madeWorth(this, good, central, g);
        if (mines) {
          madePts.put(good, Float.valueOf(base));
          bonus.put(good, Float.valueOf(more));
          rates.put(good, Float.valueOf(rate));
        }
        if (base < 1f) {
          continue;
        }
        if (!mines) {
          madePts.put(good, Float.valueOf(base + more));
        }
        share[l] += base + more;
        made.put(good, Float.valueOf((base + more) * rate));
      }
      goods.putAll(made);
      lineMakes.add(made);
    }
    List<Line> toLines = new ArrayList<Line>();
    for (int l = 0; l < share.length; l++) {
      if (lineMakes.get(l).isEmpty() && !lines.get(l).makes.isEmpty()) {
        continue;
      }
      Map<String, Float> used = new LinkedHashMap<String, Float>();
      for (Map.Entry<String, Float> e : lines.get(l).uses.entrySet()) {
        String good = e.getKey();
        float base = points(n, e.getValue().floatValue());
        if (base < 1f) {
          continue;
        }
        float all = 0f;
        for (int o = 0; o < share.length; o++) {
          all += lines.get(o).uses.containsKey(good) ? share[o] : 0f;
        }
        float pts = Math.max(0f, base - in);
        float amount = pts * g.points.usedWorth(this, good, central, g.ramp)
            * (all > 0f ? share[l] / all : 1f);
        usedPts.put(good, Float.valueOf(pts));
        if (amount > 0f) {
          used.put(good, Float.valueOf(amount));
          Float had = inputs.get(good);
          inputs.put(good, Float.valueOf((had == null ? 0f : had.floatValue()) + amount));
        }
      }
      toLines.add(new Line(lineMakes.get(l), used));
    }
    Map<String, Float> toParams = new LinkedHashMap<String, Float>(params);
    for (String name : STEPPED) {
      scale(toParams, name, n + out);
    }
    float part = g.ramp * (central ? 1f : g.points.workShare);
    scale(toParams, Works.PARAM_UPKEEP_CREDITS, Math.max(0, n - in) * part);
    scale(toParams, Works.PARAM_SALE_UNITS, (n + out) * part);
    WorkSize row = with(n, toSpace, toStaff, toCost, goods, inputs, toLines, toParams);
    row.madePoints.putAll(madePts);
    row.usedPoints.putAll(usedPts);
    row.bonusPoints.putAll(bonus);
    row.worth.putAll(rates);
    return row;
  }

  private float points(int n, float offset) {
    float p = Math.min(param(PARAM_MAX_POINTS, Float.POSITIVE_INFINITY), n + offset);
    return Math.max(param(PARAM_MIN_POINTS, Float.NEGATIVE_INFINITY), p);
  }

  // A mining rig's month of one raw good from a deposit worth these points, in goods: 0 when the
  // deposit leaves it below 1 point.
  public float mined(String good, float deposit) {
    Float base = madePoints.get(good);
    if (base == null) {
      return 0f;
    }
    float p = base.floatValue() + deposit;
    return p < 1f ? 0f
        : (p + bonusPoints.get(good).floatValue()) * worth.get(good).floatValue();
  }

  // One more step of what a sized support Work does (#54), for improving and an alpha core: the
  // step from `before` to `after`, `times` times.
  WorkSize stepped(WorkSize before, WorkSize after, int times) {
    Map<String, Float> toParams = new LinkedHashMap<String, Float>(params);
    for (Map.Entry<String, Float> e : params.entrySet()) {
      if (e.getKey().startsWith("needs_") || !before.params.containsKey(e.getKey())
          || !after.params.containsKey(e.getKey())) {
        continue;
      }
      toParams.put(e.getKey(), Float.valueOf(e.getValue().floatValue() + times
          * (after.params.get(e.getKey()).floatValue()
              - before.params.get(e.getKey()).floatValue())));
    }
    return with(size, space, staff, cost, makes, uses, lines, toParams);
  }

  private static Map<String, Float> times(Map<String, Float> base, float mult) {
    Map<String, Float> out = new LinkedHashMap<String, Float>();
    for (Map.Entry<String, Float> e : base.entrySet()) {
      out.put(e.getKey(), Float.valueOf(e.getValue().floatValue() * mult));
    }
    return out;
  }

  public float makes(String good) {
    Float v = makes.get(good);
    return v == null ? 0f : v.floatValue();
  }

  public float uses(String good) {
    Float v = uses.get(good);
    return v == null ? 0f : v.floatValue();
  }

  public float param(String name, float fallback) {
    Float v = params.get(name);
    return v == null ? fallback : v.floatValue();
  }

  public static WorkSize fromColumns(Map<String, String> cells, String sourceMod, boolean ownRow,
      List<String> problems) {
    String rowId = str(cells, "id");
    if (rowId.isEmpty() || rowId.startsWith("#")) {
      return null;
    }
    String where = rowId + (sourceMod == null || sourceMod.isEmpty() ? "" : " from " + sourceMod);
    String work = str(cells, "work");
    if (work.isEmpty()) {
      problems.add(where + ": the work column is empty");
      return null;
    }
    int before = problems.size();
    float sizeValue = num(cells, "size", where, problems);
    int size = Math.round(sizeValue);
    if (size < 1 || Math.abs(sizeValue - size) > 1e-4f) {
      problems.add(where + ": size '" + str(cells, "size") + "' is not a whole number of 1 or more");
      return null;
    }
    float space = num(cells, "space", where, problems);
    float staff = num(cells, "staff", where, problems);
    float cost = num(cells, "cost", where, problems);
    if (space < 0f || staff < 0f || cost < 0f) {
      problems.add(where + ": space, staff and cost must all be zero or more");
      return null;
    }
    Map<String, Float> makes = new LinkedHashMap<String, Float>();
    Map<String, Float> uses = new LinkedHashMap<String, Float>();
    Map<String, String> feeds = new LinkedHashMap<String, String>();
    Map<String, Float> params = new LinkedHashMap<String, Float>();
    pairs(str(cells, "params"), "params", where, params, null, problems);
    // A points row's numbers are added to its size, so they can be below zero (#54).
    boolean points = params.containsKey(WorkDef.PARAM_POINTS);
    String makesCell = str(cells, "makes");
    String usesCell = str(cells, "uses");
    List<Line> split = null;
    if (makesCell.indexOf('|') >= 0 || usesCell.indexOf('|') >= 0) {
      split = split(makesCell, usesCell, where, makes, uses, points, problems);
    } else {
      pairs(makesCell, "makes", where, makes, null, points, problems);
      pairs(usesCell, "uses", where, uses, feeds, points, problems);
    }
    for (Map.Entry<String, String> feed : feeds.entrySet()) {
      if (!makes.containsKey(feed.getValue())) {
        problems.add(where + ": input " + feed.getKey() + " feeds '" + feed.getValue()
            + "', which the row does not make");
      }
    }
    if (problems.size() > before) {
      return null;
    }
    String scope = str(cells, "scope").toLowerCase(Locale.ROOT);
    return new WorkSize(rowId, work, size, space, staff, cost, makes, uses,
        split != null ? split : lines(makes, uses, feeds), params, str(cells, "name"),
        str(cells, "category"), scope,
        str(cells, "illustration"), str(cells, "effect"), str(cells, "plugin"),
        sourceMod == null ? "" : sourceMod, ownRow, str(cells, "line"), str(cells, "from"));
  }

  // '|' splits makes and uses into production lines: the nth part of each column is line n, and
  // a part may be empty. A row without '|' is read the old way, with '>' routing inputs.
  private static List<Line> split(String makesCell, String usesCell, String where,
      Map<String, Float> makes, Map<String, Float> uses, boolean points,
      List<String> problems) {
    List<Line> out = new ArrayList<Line>();
    if (usesCell.indexOf('>') >= 0) {
      problems.add(where + ": uses mixes '|' lines with the old '>' form; give each line's"
          + " inputs in its own '|' part instead");
      return out;
    }
    String[] made = makesCell.split("\\|", -1);
    String[] used = usesCell.split("\\|", -1);
    if (made.length != used.length) {
      problems.add(where + ": makes has " + made.length + " lines but uses has " + used.length
          + "; both columns need the same number of '|' parts");
      return out;
    }
    for (int i = 0; i < made.length; i++) {
      Map<String, Float> lineMakes = new LinkedHashMap<String, Float>();
      Map<String, Float> lineUses = new LinkedHashMap<String, Float>();
      pairs(made[i], "makes", where, lineMakes, null, points, problems);
      pairs(used[i], "uses", where, lineUses, null, points, problems);
      if (lineMakes.isEmpty() && lineUses.isEmpty()) {
        problems.add(where + ": line " + (i + 1) + " makes and uses nothing");
      }
      total(lineMakes, makes, where, problems);
      for (Map.Entry<String, Float> need : lineUses.entrySet()) {
        Float had = uses.get(need.getKey());
        uses.put(need.getKey(), Float.valueOf((had == null ? 0f : had.floatValue())
            + need.getValue().floatValue()));
      }
      out.add(new Line(lineMakes, lineUses));
    }
    return out;
  }

  // Only one line may make a good. Several may use the same one (#53).
  private static void total(Map<String, Float> line, Map<String, Float> into, String where,
      List<String> problems) {
    for (Map.Entry<String, Float> pair : line.entrySet()) {
      if (into.containsKey(pair.getKey())) {
        problems.add(where + ": makes names " + pair.getKey() + " twice");
        continue;
      }
      into.put(pair.getKey(), pair.getValue());
    }
  }

  private static List<Line> lines(Map<String, Float> makes, Map<String, Float> uses,
      Map<String, String> feeds) {
    List<Line> out = new ArrayList<Line>();
    Map<String, Float> sharedMakes = new LinkedHashMap<String, Float>();
    Map<String, Float> sharedUses = new LinkedHashMap<String, Float>();
    for (Map.Entry<String, Float> made : makes.entrySet()) {
      if (!feeds.containsValue(made.getKey())) {
        sharedMakes.put(made.getKey(), made.getValue());
        continue;
      }
      Map<String, Float> own = new LinkedHashMap<String, Float>();
      for (Map.Entry<String, String> feed : feeds.entrySet()) {
        if (feed.getValue().equals(made.getKey())) {
          own.put(feed.getKey(), uses.get(feed.getKey()));
        }
      }
      Map<String, Float> one = new LinkedHashMap<String, Float>();
      one.put(made.getKey(), made.getValue());
      out.add(new Line(one, own));
    }
    for (Map.Entry<String, Float> used : uses.entrySet()) {
      if (!feeds.containsKey(used.getKey())) {
        sharedUses.put(used.getKey(), used.getValue());
      }
    }
    if (!sharedMakes.isEmpty() || !sharedUses.isEmpty()) {
      out.add(new Line(sharedMakes, sharedUses));
    }
    return out;
  }

  private static void pairs(String cell, String column, String where, Map<String, Float> into,
      Map<String, String> feeds, List<String> problems) {
    pairs(cell, column, where, into, feeds, "params".equals(column), problems);
  }

  private static void pairs(String cell, String column, String where, Map<String, Float> into,
      Map<String, String> feeds, boolean belowZero, List<String> problems) {
    if (cell.isEmpty()) {
      return;
    }
    for (String part : cell.split(";")) {
      String pair = part.trim();
      if (pair.isEmpty()) {
        continue;
      }
      String product = null;
      int arrow = pair.indexOf('>');
      if (arrow >= 0) {
        product = pair.substring(arrow + 1).trim();
        pair = pair.substring(0, arrow).trim();
        if (feeds == null || product.isEmpty()) {
          problems.add(where + ": " + column + " pair '" + part.trim() + "' is not name:amount");
          continue;
        }
      }
      int colon = pair.indexOf(':');
      String name = colon < 0 ? "" : pair.substring(0, colon).trim();
      String amount = colon < 0 ? "" : pair.substring(colon + 1).trim();
      float value;
      try {
        value = Float.parseFloat(amount);
      } catch (NumberFormatException e) {
        value = Float.NaN;
      }
      if (name.isEmpty() || Float.isNaN(value) || Float.isInfinite(value)) {
        problems.add(where + ": " + column + " pair '" + part.trim() + "' is not name:amount");
        continue;
      }
      if (value < 0f && !belowZero) {
        problems.add(where + ": " + column + " amount for " + name + " is below zero");
        continue;
      }
      if (into.containsKey(name)) {
        problems.add(where + ": " + column + " names " + name + " twice");
        continue;
      }
      into.put(name, Float.valueOf(value));
      if (product != null) {
        feeds.put(name, product);
      }
    }
  }

  private static String str(Map<String, String> cells, String column) {
    String value = cells.get(column);
    return value == null ? "" : value.trim();
  }

  private static float num(Map<String, String> cells, String column, String where,
      List<String> problems) {
    String value = str(cells, column);
    if (value.isEmpty()) {
      return 0f;
    }
    try {
      return Float.parseFloat(value);
    } catch (NumberFormatException e) {
      problems.add(where + ": " + column + " '" + value + "' is not a number");
      return 0f;
    }
  }
}
