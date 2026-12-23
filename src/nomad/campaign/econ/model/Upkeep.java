package nomad.campaign.econ.model;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

import nomad.campaign.econ.Commod;
import nomad.campaign.econ.EconConstants;

public final class Upkeep {

  private Upkeep() {
  }

  public static final String SOURCE_FOOD = "upkeep_food";
  public static final String SOURCE_DOMESTIC = "upkeep_domestic";
  public static final String SOURCE_LUXURY = "upkeep_luxury";
  public static final String SOURCE_NORMAL_DIFFICULTY = "normal_difficulty";
  public static final String SOURCE_STORY_DIFFICULTY = "story_difficulty";

  public static final List<String> GOODS = Arrays.asList(Commod.FOOD, Commod.DOMESTIC_GOODS,
      Commod.LUXURY_GOODS);

  static final float EPS = 1e-4f;

  public enum Tier {
    SHORT("short"),
    FOOD("food"),
    DOMESTIC("domestic"),
    LUXURY("luxury");

    public final String key;

    Tier(String key) {
      this.key = key;
    }

    public boolean fed() {
      return this != SHORT;
    }

    public static Tier of(String key) {
      for (Tier tier : values()) {
        if (tier.key.equals(key)) {
          return tier;
        }
      }
      return null;
    }
  }

  public static final class Line {

    public final String good;
    public float perMonth;
    public float due;
    public float stock;
    public float taken;
    // What centralised ships could give past their own needs, and what they gave this tick.
    public float ships;
    public float fromShips;
    public boolean off;
    public boolean covered = true;

    Line(String good) {
      this.good = good;
    }

    public boolean isShort() {
      return !off && !covered;
    }
  }

  public static final class Reading {

    public final Line food = new Line(Commod.FOOD);
    public final Line domestic = new Line(Commod.DOMESTIC_GOODS);
    public final Line luxury = new Line(Commod.LUXURY_GOODS);
    public float pops;
    public float factor = 1f;
    public Tier tier = Tier.FOOD;

    public boolean fed() {
      return tier.fed();
    }

    public List<Line> lines() {
      return Arrays.asList(food, domestic, luxury);
    }

    public Line line(String good) {
      for (Line line : lines()) {
        if (line.good.equals(good)) {
          return line;
        }
      }
      return null;
    }
  }

  // The pops whose upkeep a sheet pays (Marcus: a lent pop's upkeep is paid where it is lent):
  // its own, less those a ship lends the Flotilla, plus those the Flotilla borrows.
  public static float pops(FlotillaState s, float residents) {
    return Math.max(0f, residents - Math.max(0f, s.lentOut)) + Math.max(0f, s.lentPops);
  }

  public static float perMonth(String good, float pops, float factor, Rules k) {
    float popsPerUnit = k.upkeepPopsPerUnit(good);
    if (!(popsPerUnit > 0f)) {
      return 0f;
    }
    return Math.max(0f, pops) / popsPerUnit * Math.max(0f, factor);
  }

  public static boolean optional(String good) {
    return Commod.DOMESTIC_GOODS.equals(good) || Commod.LUXURY_GOODS.equals(good);
  }

  public static boolean handedOut(String good, int flags) {
    return Commod.FOOD.equals(good) || StoreFlags.has(flags, StoreFlags.DISTRIBUTE);
  }

  public static Tier tierOf(boolean food, boolean domestic, boolean luxury) {
    if (!food) {
      return Tier.SHORT;
    }
    if (!domestic) {
      return Tier.FOOD;
    }
    return luxury ? Tier.LUXURY : Tier.DOMESTIC;
  }

  public static float base(Tier tier, Rules k) {
    switch (tier) {
      case SHORT:
        return k.upkeepFoodShortEfficiency;
      case DOMESTIC:
        return 1f + k.upkeepDomesticBonus;
      case LUXURY:
        return 1f + k.upkeepDomesticBonus + k.upkeepLuxuryBonus;
      case FOOD:
      default:
        return 1f;
    }
  }

  public static Reading read(float pops, float factor, FlotillaState s, Map<String, Float> stock,
      float share, Rules k) {
    Reading r = new Reading();
    r.pops = Math.max(0f, pops);
    r.factor = factor;
    for (Line line : r.lines()) {
      line.perMonth = perMonth(line.good, r.pops, factor, k);
      line.due = line.perMonth * Math.max(0f, share);
      Float held = stock.get(line.good);
      line.stock = held == null ? 0f : Math.max(0f, held.floatValue());
      line.off = !handedOut(line.good, s.flags(line.good));
      Float spare = s.shipSpare.get(line.good);
      line.ships = spare == null ? 0f : Math.max(0f, spare.floatValue());
      line.covered = !line.off && line.stock + line.ships + EPS >= line.due;
    }
    r.tier = tierOf(r.food.covered, r.domestic.covered, r.luxury.covered);
    return r;
  }

  public static Reading read(FlotillaState s, WorkCatalog catalog, Rules k, EconConstants shared) {
    return FlotillaTick.preview(s, catalog, k, shared).upkeep;
  }

  static void settle(TickSheet t) {
    boolean moves = !t.preview && t.monthFrac > 0f;
    float share = moves ? t.monthFrac : 1f / Math.max(1, t.s.ticksPerMonth);
    Reading r = read(pops(t.s, t.residents), t.requirementFactor(), t.s, t.stock, share, t.k);
    if (moves) {
      for (Line line : r.lines()) {
        if (line.off || line.due <= 0f) {
          continue;
        }
        line.taken = Math.min(line.stock, line.due);
        t.stock.put(line.good, Float.valueOf(Math.max(0f, line.stock - line.taken)));
        // What the store can't cover comes from the ships' spare; the glue takes it off them.
        float rest = line.due - line.taken;
        if (rest > EPS && line.ships > 0f) {
          line.fromShips = Math.min(line.ships, rest);
          t.fromShips.put(line.good, Float.valueOf(line.fromShips));
        }
      }
    }
    t.upkeep = r;
    Tier prior = t.s.priorTier;
    if (prior != null && prior != r.tier) {
      t.event(FlotillaEvent.Type.UPKEEP_CHANGED, r.tier.key, prior.ordinal());
    }
  }

  static void effects(TickSheet t) {
    for (TickSheet.WorkRun run : t.runs.values()) {
      run.effectOn = effectOn(t, run, t.upkeep.tier);
    }
    t.detachedRoomAtFit = Float.NaN;
    t.efficiencySources.clear();
    t.efficiency = efficiencyAt(t, t.upkeep.tier, t.efficiencySources);
  }

  private static boolean effectOn(TickSheet t, TickSheet.WorkRun run, Tier tier) {
    WorkDef def = t.catalog.work(run.id);
    return def != null && !def.isProduction() && run.status == WorkStatus.RUNNING
        && tier.fed();
  }

  public static float efficiencyAt(TickSheet t, Tier tier) {
    return efficiencyAt(t, tier, null);
  }

  private static float efficiencyAt(TickSheet t, Tier tier, Map<String, Float> sources) {
    float guildHall = 0f;
    for (TickSheet.WorkRun run : t.runs.values()) {
      if (run.def == null || !effectOn(t, run, tier)) {
        continue;
      }
      if (Works.GUILD_HALL.equals(run.id)) {
        guildHall = run.def.param(Works.PARAM_EFFICIENCY, 0f);
      }
    }
    return efficiency(tier, t.s.items, guildHall, t.s.normalOrStory, t.s.storyDifficulty, t.k,
        t.shared, sources);
  }

  public static float globalEfficiency(Tier tier, List<String> items, float guildHallBonus,
      boolean normalOrStory, boolean storyDifficulty, Rules k, EconConstants shared) {
    return efficiency(tier, items, guildHallBonus, normalOrStory, storyDifficulty, k, shared,
        null);
  }

  private static float efficiency(Tier tier, List<String> items, float guildHallBonus,
      boolean normalOrStory, boolean storyDifficulty, Rules k, EconConstants shared,
      Map<String, Float> sources) {
    float base = base(tier, k);
    note(sources, SOURCE_FOOD, tier.fed() ? 1f : k.upkeepFoodShortEfficiency);
    if (tier == Tier.DOMESTIC || tier == Tier.LUXURY) {
      note(sources, SOURCE_DOMESTIC, k.upkeepDomesticBonus);
    }
    if (tier == Tier.LUXURY) {
      note(sources, SOURCE_LUXURY, k.upkeepLuxuryBonus);
    }
    float added = 0f;
    for (Map.Entry<String, Float> item : shared.itemEfficiency.entrySet()) {
      if (items != null && items.contains(item.getKey())) {
        added += item.getValue().floatValue();
        note(sources, item.getKey(), item.getValue().floatValue());
      }
    }
    if (guildHallBonus != 0f) {
      added += guildHallBonus;
      note(sources, Works.GUILD_HALL, guildHallBonus);
    }
    if (normalOrStory) {
      note(sources, SOURCE_NORMAL_DIFFICULTY, shared.normalDifficultyEfficiencyMult);
    }
    if (storyDifficulty) {
      note(sources, SOURCE_STORY_DIFFICULTY, shared.storyDifficultyEfficiencyMult);
    }
    return base * Math.max(0f, 1f + added)
        * shared.difficultyProductionMult(normalOrStory, storyDifficulty);
  }

  private static void note(Map<String, Float> sources, String id, float value) {
    if (sources != null) {
      sources.put(id, Float.valueOf(value));
    }
  }

  public static boolean isStep(String sourceId) {
    return SOURCE_FOOD.equals(sourceId) || SOURCE_DOMESTIC.equals(sourceId)
        || SOURCE_LUXURY.equals(sourceId);
  }

  public static boolean isDifficulty(String sourceId) {
    return SOURCE_NORMAL_DIFFICULTY.equals(sourceId) || SOURCE_STORY_DIFFICULTY.equals(sourceId);
  }

  public static float fold(Map<String, Float> sources) {
    float steps = 0f;
    boolean anyStep = false;
    float factors = 1f;
    float shares = 0f;
    for (Map.Entry<String, Float> source : sources.entrySet()) {
      float v = source.getValue().floatValue();
      if (isStep(source.getKey())) {
        steps += v;
        anyStep = true;
      } else if (isDifficulty(source.getKey())) {
        factors *= v;
      } else {
        shares += v;
      }
    }
    return (anyStep ? steps : 1f) * factors * Math.max(0f, 1f + shares);
  }
}
