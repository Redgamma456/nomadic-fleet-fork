package nomad.campaign.econ.model;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public final class WorkDef {

  public static final String CAT_ECONOMY = "Economy";
  public static final String CAT_CAPACITY = "Capacity";
  public static final String CAT_FLEET = "Fleet";
  public static final String CAT_COMBAT = "Combat";
  public static final String CAT_EVENT = "Fortune";

  public static final List<String> CATEGORIES = Collections.unmodifiableList(Arrays.asList(
      CAT_ECONOMY, CAT_CAPACITY, CAT_FLEET, CAT_COMBAT, CAT_EVENT));

  public static final String SCOPE_FLEET = "fleet";
  public static final String SCOPE_FLOTILLA = "flotilla";

  public final String id;
  public final String name;
  public final String category;
  public final String scope;
  public final String illustration;
  public final String effect;
  public final String plugin;
  public final String sourceMod;
  public final boolean ownRow;

  private final WorkSize[] sizes;
  // Tiers (#28): how rows past size 1 are made, and the rows made so far. Null on an ordinary
  // Work, whose sizes are all rows of the table.
  private final Growth growth;
  private final java.util.Map<Integer, WorkSize> grown =
      new java.util.concurrent.ConcurrentHashMap<Integer, WorkSize>();

  // A tiered Work's sizes have no cap; this keeps loops over sizes finite.
  public static final int MAX_GROWN = 999;

  public static final String PARAM_TIER = "tier";
  public static final String PARAM_GROWS = "grows";
  public static final String PARAM_INDUSTRY = "industry";
  public static final String PARAM_STEP_PRICE = "step_price";
  public static final String PARAM_DAYS = "days";

  WorkDef(WorkSize first, String category, String scope, WorkSize[] sizes) {
    this(first, category, scope, sizes, null);
  }

  WorkDef(WorkSize first, String category, String scope, WorkSize[] sizes, Growth growth) {
    this.id = first.work;
    this.name = first.name;
    this.category = category;
    this.scope = scope;
    this.illustration = first.illustration;
    this.effect = first.effect;
    this.plugin = first.plugin;
    this.sourceMod = first.sourceMod;
    this.ownRow = first.ownRow;
    this.sizes = sizes;
    boolean generated = sizes.length == 1 && sizes[0] != null
        && (sizes[0].param(PARAM_GROWS, 0f) > 0f || sizes[0].param(PARAM_INDUSTRY, 0f) > 0f);
    this.growth = generated ? (growth == null ? Growth.FLOTILLA : growth) : null;
  }

  public int maxSize() {
    if (growth == null) {
      return sizes.length;
    }
    return isIndustry() ? Math.max(1, growth.industrySizes()) : MAX_GROWN;
  }

  public WorkSize size(int size) {
    if (growth == null) {
      return size < 1 || size > sizes.length ? null : sizes[size - 1];
    }
    if (size < 1 || size > maxSize()) {
      return null;
    }
    Integer key = Integer.valueOf(size);
    WorkSize row = grown.get(key);
    if (row == null) {
      row = grow(size);
      grown.put(key, row);
    }
    return row;
  }

  private WorkSize grow(int n) {
    WorkSize base = sizes[0];
    if (isIndustry()) {
      float m = growth.industryMult(n);
      return base.grown(n, base.space, base.staff * growth.industryStaff(n), base.cost, m, m, m);
    }
    float[] mult = growth.workMults(n);
    // Size 1 costs the tier's own price (the first tier's build price); each later size, a step.
    return base.grown(n, base.space * n, base.staff * n, n == 1 ? base.cost : stepPrice(),
        mult[0], mult[1], mult[2]);
  }

  // A tiered Work has size buttons; an industry, whose size follows its ship's pops, has none.
  public boolean isSized() {
    if (growth != null) {
      return !isIndustry();
    }
    return sizes.length > 1;
  }

  // ---------- tiers (#28)

  // A Work in a tier tree: its row names a line, and a tier.
  public boolean isTiered() {
    return tier() > 0;
  }

  public int tier() {
    return sizes.length > 0 && sizes[0] != null ? Math.round(sizes[0].param(PARAM_TIER, 0f)) : 0;
  }

  // The tier tree's id; an ordinary Work is its own line.
  public String line() {
    return sizes.length > 0 && sizes[0] != null && !sizes[0].line.isEmpty() ? sizes[0].line : id;
  }

  // The tier this one upgrades from, or "" for the first tier.
  public String from() {
    return sizes.length > 0 && sizes[0] != null ? sizes[0].from : "";
  }

  // Grows past size 1 with no cap (a tiered Work).
  public boolean grows() {
    return growth != null && !isIndustry();
  }

  // A centralised industry on its own scale: the ship's pops set its size.
  public boolean isIndustry() {
    return sizes.length > 0 && sizes[0] != null && sizes[0].param(PARAM_INDUSTRY, 0f) > 0f;
  }

  public Growth growth() {
    return growth;
  }

  // What this tier costs: to build it (the first tier), or per size to upgrade to it.
  public float tierPrice() {
    return sizes.length > 0 && sizes[0] != null ? sizes[0].cost : 0f;
  }

  public float stepPrice() {
    return sizes.length > 0 && sizes[0] != null ? sizes[0].param(PARAM_STEP_PRICE, 0f) : 0f;
  }

  // Days to build or upgrade to this tier; 0 means the shared build time.
  public float days() {
    return sizes.length > 0 && sizes[0] != null ? sizes[0].param(PARAM_DAYS, 0f) : 0f;
  }

  public boolean isFleetScoped() {
    return SCOPE_FLEET.equals(scope);
  }

  // A unique Work (params unique:1) is only ever pre-installed: never built, upgraded or
  // scrapped by the player. Heart of the Fleet is one.
  public boolean isUnique() {
    return sizes.length > 0 && sizes[0].param(PARAM_UNIQUE, 0f) > 0f;
  }

  public static final String PARAM_UNIQUE = "unique";

  // A centralised industry: built only in a centralised ship's industry slots.
  public boolean isCentralIndustry() {
    return sizes.length > 0 && sizes[0].param(PARAM_CENTRAL, 0f) > 0f;
  }

  public static final String PARAM_CENTRAL = "central";

  // Built only on a centralised ship (params ship_only:1); the Flotilla's build list leaves it out.
  public boolean isShipOnly() {
    return sizes.length > 0 && sizes[0].param(PARAM_SHIP_ONLY, 0f) > 0f;
  }

  public static final String PARAM_SHIP_ONLY = "ship_only";

  public boolean isProduction() {
    for (WorkSize s : sizes) {
      if (!s.makes.isEmpty() || !s.uses.isEmpty()) {
        return true;
      }
    }
    return false;
  }
}
