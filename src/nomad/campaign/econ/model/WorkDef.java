package nomad.campaign.econ.model;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import nomad.campaign.econ.Work;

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
  // The Work whose improvement, core and item size() counts in (#54), or null for a plain one.
  private final WorkState as;
  private final java.util.Map<String, WorkSize> grown =
      new java.util.concurrent.ConcurrentHashMap<String, WorkSize>();

  // A tiered Work's sizes have no cap; this keeps loops over sizes finite.
  public static final int MAX_GROWN = 999;

  public static final String PARAM_TIER = "tier";
  public static final String PARAM_GROWS = "grows";
  public static final String PARAM_INDUSTRY = "industry";
  public static final String PARAM_STEP_PRICE = "step_price";
  public static final String PARAM_DAYS = "days";
  // Points (#54): the row counts in points; the size a Work is built at, because it makes nothing
  // below it; the largest size before it has to be upgraded; and an industry with the same
  // workers at every size.
  public static final String PARAM_POINTS = "points";
  public static final String PARAM_MIN_SIZE = "min_size";
  public static final String PARAM_MAX_SIZE = "max_size";
  public static final String PARAM_FIXED_STAFF = "fixed_staff";

  // A beta or an alpha core leaves a Work this part of its workers (Marcus: 25% fewer).
  public static final float CORE_STAFF = 0.75f;

  WorkDef(WorkSize first, String category, String scope, WorkSize[] sizes) {
    this(first, category, scope, sizes, null);
  }

  WorkDef(WorkSize first, String category, String scope, WorkSize[] sizes, Growth growth) {
    this(first, category, scope, sizes, growth, null);
  }

  private WorkDef(WorkSize first, String category, String scope, WorkSize[] sizes, Growth growth,
      WorkState as) {
    this.as = as;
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
    return isIndustry() ? Math.max(1, growth.industrySizes())
        : Math.max(1, Math.round(base().param(PARAM_MAX_SIZE, MAX_GROWN)));
  }

  // The size a new one is built at. It can't be made smaller than this.
  public int minSize() {
    return isIndustry() ? 1 : lowestSize();
  }

  // The size below which it makes nothing. An industry waits for its ship to reach it.
  public int lowestSize() {
    return growth == null ? 1 : Math.max(1, Math.round(base().param(PARAM_MIN_SIZE, 1f)));
  }

  WorkSize base() {
    return sizes[0];
  }

  public boolean isPoints() {
    return growth != null && base().param(PARAM_POINTS, 0f) > 0f;
  }

  // Whether improving does anything: it makes a point more, or goes one step further.
  public boolean canImprove() {
    return isPoints() || (sizes.length > 1 && !isProduction());
  }

  // This Work where a ship or the Flotilla has other pops and items.
  WorkDef at(Growth g) {
    return growth == null ? this : new WorkDef(base(), category, scope, sizes, g);
  }

  // This Work with size() counting in what this one has.
  public WorkDef with(WorkState w) {
    return w == null || !w.improved && w.core == null && w.item == null ? this
        : new WorkDef(base(), category, scope, sizes, growth, w.copy());
  }

  public WorkSize size(int size) {
    return as == null ? row(size, false, null, null) : row(size, as);
  }

  // The row of a Work as it stands: its size, whether it is improved, its core and its item.
  public WorkSize row(WorkState w) {
    return w == null ? null : row(w.size, w);
  }

  // The same Work at another size.
  public WorkSize row(int size, WorkState w) {
    return w == null ? row(size, false, null, null) : row(size, w.improved, w.core, w.item);
  }

  private WorkSize row(int size, boolean improved, String core, String item) {
    if (size < 1 || size > (growth == null ? sizes.length : MAX_GROWN)
        || (isIndustry() && size > maxSize())) {
      return null;
    }
    if (growth == null && !improved && core == null) {
      return sizes[size - 1];
    }
    String key = size + "|" + improved + "|" + core + "|" + item;
    WorkSize row = grown.get(key);
    if (row == null) {
      // An alpha core and an item add no points to the Grand Exchange (#63).
      boolean exchange = Works.GRAND_EXCHANGE.equals(id);
      row = grow(size, (improved ? 1 : 0) + (!exchange && Cores.makesMore(core) ? 1 : 0),
          Cores.usesLess(core) ? 1 : 0, Cores.fewerWorkers(core) ? CORE_STAFF : 1f,
          Cores.upkeep(core), exchange ? null : item);
      if (exchange) {
        row = row.trading(Cores.makesMore(core), Work.DEALMAKER_HOLOSUITE.equals(item));
      }
      grown.put(key, row);
    }
    return row;
  }

  private WorkSize grow(int n, int out, int in, float workers, float upkeep, String item) {
    WorkSize base = base();
    if (growth == null) {
      WorkSize row = sizes[n - 1];
      if (out > 0 && canImprove()) {
        row = n > 1 ? row.stepped(sizes[n - 2], row, out) : row.stepped(row, sizes[1], out);
      }
      return row.with(row.staff * workers, upkeep);
    }
    boolean industry = isIndustry();
    float space = industry ? base.space : base.space * n;
    float staff = workers * base.staff * (!industry ? n
        : base.param(PARAM_FIXED_STAFF, 0f) > 0f ? 1f : growth.industryStaff(n));
    // A new one costs the tier's own price (the first tier's build price); each later size, a step.
    float cost = industry || n <= minSize() ? base.cost : stepPrice();
    return isPoints()
        ? base.inGoods(n, space, staff, cost, industry ? growth.ofIndustry(n) : growth,
            isCentralIndustry(), out, in, item)
        : base.grown(n, space, staff, cost);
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

  // A support Work (params flotilla_only:1): built only on the Flotilla, so its effect can't come
  // from several ships at once. Its sizes are shown as tiers (#37).
  public boolean isFlotillaOnly() {
    return sizes.length > 0 && sizes[0].param(PARAM_FLOTILLA_ONLY, 0f) > 0f;
  }

  public static final String PARAM_FLOTILLA_ONLY = "flotilla_only";

  public boolean isProduction() {
    for (WorkSize s : sizes) {
      if (!s.makes.isEmpty() || !s.uses.isEmpty()) {
        return true;
      }
    }
    return false;
  }
}
