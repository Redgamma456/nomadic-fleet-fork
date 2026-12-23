package nomad.campaign.econ.model;

import java.util.List;

import nomad.campaign.econ.EconConstants;

public final class WorkOrders {

  private WorkOrders() {
  }

  private static final float DAYS_EPS = 1e-3f;

  public enum Refusal {
    NONE,
    UNKNOWN_WORK,
    ALREADY_BUILT,
    NOT_BUILT,
    AT_MAX_SIZE,
    AT_MIN_SIZE,
    BUILDING,
    NOT_BUILDING,
    NO_SPACE,
    NO_CREDITS,
    SWITCHING,
    NEEDS_PREREQ,
    UNIQUE,
    // Tiers (#28): a later tier is reached by upgrading, not built; an industry is built only
    // in a centralised ship's free industry slot.
    NOT_BUILDABLE,
    NO_SLOT,
    NO_TIER,
    // Improving, cores and items (#54).
    ALREADY_IMPROVED,
    NO_EFFECT,
    NO_STORY_POINTS
  }

  public static final class Quote {

    public Refusal refusal = Refusal.NONE;
    public float credits;
    public float days;
    public float space;
    public float spaceFree;
    public Upkeep.Reading after = new Upkeep.Reading();
    public boolean idleAtFirst;
    public Upkeep.Reading before = new Upkeep.Reading();
    public float efficiencyBefore = 1f;
    public float efficiencyAfter = 1f;
    public float needsBefore = 1f;
    public float needsAfter = 1f;
    public List<Prereq> unmet = new java.util.ArrayList<Prereq>();
    public FlotillaEvent event;

    public boolean allowed() {
      return refusal == Refusal.NONE;
    }

    public float charged() {
      return allowed() ? credits : 0f;
    }
  }

  public static float stepCost(WorkCatalog catalog, String workId, int size) {
    WorkSize row = catalog.size(workId, size);
    return row == null ? 0f : Math.max(0, Math.round(row.cost));
  }

  public static float stepRefund(WorkCatalog catalog, String workId, int size,
      EconConstants shared) {
    float share = Math.max(0f, Math.min(1f, shared.workScrapRefund));
    return Math.round(stepCost(catalog, workId, size) * share);
  }

  public static float scrapRefund(WorkCatalog catalog, String workId, int size,
      EconConstants shared) {
    float total = 0f;
    for (int n = 1; n <= size; n++) {
      total += stepRefund(catalog, workId, n, shared);
    }
    return total;
  }

  // A tiered Work or industry refunds a share of everything paid into it (#28); any other Work
  // a share of each size's price.
  public static float scrapRefund(WorkCatalog catalog, WorkState w, EconConstants shared) {
    if (w == null) {
      return 0f;
    }
    WorkDef def = catalog.work(w.id);
    if (def != null && def.growth() != null) {
      float share = Math.max(0f, Math.min(1f, shared.workScrapRefund));
      return Math.round(Math.max(0f, w.paid) * share);
    }
    return scrapRefund(catalog, w.id, w.size, shared);
  }

  // Days an order takes (#28): a tier its own days, a new tiered Work its first tier's, and
  // every other order (a size step, an ordinary Work) the shared build time.
  public static float orderDays(WorkState w, WorkCatalog catalog, EconConstants shared) {
    if (w == null || catalog == null) {
      return shared.workBuildDays;
    }
    if (w.tierTo != null) {
      return buildDays(catalog.work(w.tierTo), shared);
    }
    return w.isBuilt() ? shared.workBuildDays : buildDays(catalog.work(w.id), shared);
  }

  public static float buildDays(WorkDef def, EconConstants shared) {
    return def != null && def.days() > 0f ? def.days() : shared.workBuildDays;
  }

  // What a tier upgrade costs: the tier's price for each size (an industry pays it once).
  public static float tierCost(WorkDef target, WorkState w) {
    if (target == null || w == null) {
      return 0f;
    }
    return Math.max(0, Math.round(target.tierPrice()
        * (target.isIndustry() ? 1 : tierSize(target, w))));
  }

  // The size a Work has once it is upgraded to this tier: its own, or the tier's lowest (#54).
  private static int tierSize(WorkDef target, WorkState w) {
    return Math.max(target.minSize(), w.size);
  }

  // The tiers this Work can be upgraded to: the next tier(s), or at a branch the other branch.
  public static List<WorkDef> tierTargets(WorkCatalog catalog, String workId) {
    List<WorkDef> out = new java.util.ArrayList<WorkDef>(catalog.nextTiers(workId));
    out.addAll(catalog.siblings(workId));
    return out;
  }

  private static boolean lineBuilt(FlotillaState s, WorkDef def, WorkCatalog catalog) {
    if (!def.isTiered()) {
      return false;
    }
    for (WorkState w : s.works) {
      WorkDef other = catalog.work(w.id);
      if (other != null && other.isTiered() && other.line().equals(def.line())) {
        return true;
      }
    }
    return false;
  }

  public static int industries(List<WorkState> works, WorkCatalog catalog) {
    int n = 0;
    for (WorkState w : works) {
      WorkDef def = catalog.work(w.id);
      if (def != null && def.isCentralIndustry()) {
        n++;
      }
    }
    return n;
  }

  public static Quote quoteBuild(FlotillaState s, String workId, float playerCredits,
      WorkCatalog catalog, Rules k, EconConstants shared) {
    WorkDef def = catalog.work(workId);
    if (def == null) {
      return refused(Refusal.UNKNOWN_WORK);
    }
    if (s.work(workId) != null || lineBuilt(s, def, catalog)) {
      return refused(Refusal.ALREADY_BUILT);
    }
    if (def.isTiered() && !def.from().isEmpty()) {
      return refused(Refusal.NOT_BUILDABLE);
    }
    if (s.ship ? def.isFlotillaOnly() : def.isIndustry()) {
      return refused(Refusal.NOT_BUILDABLE);
    }
    if (def.isIndustry() && industries(s.works, catalog) >= s.industrySlots) {
      return refused(Refusal.NO_SLOT);
    }
    // A Work that makes nothing below a size is built at that size (#54).
    int size = def.minSize();
    Quote q = new Quote();
    q.credits = stepCost(catalog, workId, size);
    q.days = buildDays(def, shared);
    q.space = Capacity.spaceAt(catalog, workId, size);
    FlotillaState then = s.copy();
    WorkState built = new WorkState(workId, nextOrder(then.works));
    built.size = size;
    then.works.add(built);
    running(q, read(q, s, then, catalog, k, shared), workId);
    prereqs(q, s, workId, size);
    return payable(q, playerCredits);
  }

  public static Quote quoteUpgrade(FlotillaState s, String workId, float playerCredits,
      WorkCatalog catalog, Rules k, EconConstants shared) {
    WorkDef def = catalog.work(workId);
    WorkState w = s.work(workId);
    if (def == null) {
      return refused(Refusal.UNKNOWN_WORK);
    }
    if (w == null) {
      return refused(Refusal.NOT_BUILT);
    }
    if (w.isBuilding()) {
      return refused(Refusal.BUILDING);
    }
    if (w.size >= def.maxSize() || def.isIndustry()) {
      return refused(Refusal.AT_MAX_SIZE);
    }
    Quote q = new Quote();
    q.credits = stepCost(catalog, workId, w.size + 1);
    q.days = shared.workBuildDays;
    q.space = Capacity.spaceAt(catalog, workId, w.size + 1) - held(w, catalog);
    FlotillaState then = s.copy();
    then.work(workId).size = w.size + 1;
    running(q, read(q, s, then, catalog, k, shared), workId);
    sizePrereqs(q, s, workId, w.size + 1);
    return payable(q, playerCredits);
  }

  // Upgrade a tiered Work to another tier (#28): the next tier, or at a branch the other one.
  // It keeps its size, pays the tier's price for each size and needs the tier's prerequisites.
  public static Quote quoteTier(FlotillaState s, String workId, String targetId,
      float playerCredits, WorkCatalog catalog, Rules k, EconConstants shared) {
    WorkDef def = catalog.work(workId);
    WorkDef target = catalog.work(targetId);
    WorkState w = s.work(workId);
    if (def == null || target == null) {
      return refused(Refusal.UNKNOWN_WORK);
    }
    if (w == null) {
      return refused(Refusal.NOT_BUILT);
    }
    if (w.isBuilding()) {
      return refused(Refusal.BUILDING);
    }
    if (!w.isBuilt()) {
      return refused(Refusal.NOT_BUILT);
    }
    boolean allowed = false;
    for (WorkDef each : tierTargets(catalog, workId)) {
      allowed |= each.id.equals(targetId);
    }
    if (!allowed) {
      return refused(Refusal.NO_TIER);
    }
    Quote q = new Quote();
    q.credits = tierCost(target, w);
    q.days = buildDays(target, shared);
    int size = tierSize(target, w);
    q.space = Capacity.spaceAt(catalog, targetId, size) - held(w, catalog);
    FlotillaState then = s.copy();
    WorkState raised = then.work(workId);
    raised.id = targetId;
    raised.size = size;
    running(q, read(q, s, then, catalog, k, shared), targetId);
    prereqs(q, s, targetId, size);
    return payable(q, playerCredits);
  }

  public static Quote orderTier(FlotillaState s, String workId, String targetId,
      float playerCredits, WorkCatalog catalog, Rules k, EconConstants shared) {
    Quote q = quoteTier(s, workId, targetId, playerCredits, catalog, k, shared);
    if (q.allowed()) {
      tier(s.works, workId, targetId, catalog);
    }
    return q;
  }

  public static void tier(List<WorkState> works, String workId, String targetId,
      WorkCatalog catalog) {
    WorkState w = find(works, workId);
    WorkDef target = catalog.work(targetId);
    if (w == null || target == null || !w.isBuilt() || w.isBuilding()) {
      return;
    }
    w.tierTo = targetId;
    w.buildDays = 0f;
    w.pendingPaid = tierCost(target, w);
  }

  // A centralised industry's size follows its ship's pops each tick (#28). Below the first
  // size it keeps size 1; its residents prerequisite stops it.
  static void sizeIndustries(TickSheet t) {
    for (WorkState w : t.works) {
      WorkDef def = w == null ? null : t.catalog.work(w.id);
      if (def == null || !def.isIndustry() || !w.isBuilt() || def.growth() == null) {
        continue;
      }
      int z = def.growth().industrySize(t.s.residents);
      w.size = Math.max(1, Math.min(z, def.maxSize()));
    }
  }

  public static Quote quoteDowngrade(FlotillaState s, String workId, WorkCatalog catalog, Rules k,
      EconConstants shared) {
    WorkState w = s.work(workId);
    if (catalog.work(workId) == null) {
      return refused(Refusal.UNKNOWN_WORK);
    }
    if (catalog.work(workId).isUnique()) {
      return refused(Refusal.UNIQUE);
    }
    if (w == null) {
      return refused(Refusal.NOT_BUILT);
    }
    if (w.isBuilding()) {
      return refused(Refusal.BUILDING);
    }
    if (w.size <= catalog.work(workId).minSize()) {
      return refused(Refusal.AT_MIN_SIZE);
    }
    Quote q = new Quote();
    q.credits = -stepRefund(catalog, workId, w.size, shared);
    q.space = w.suspended ? 0f : Capacity.spaceAt(catalog, workId, w.size - 1) - held(w, catalog);
    FlotillaState then = s.copy();
    downgrade(then.works, workId);
    read(q, s, then, catalog, k, shared);
    return q;
  }

  public static Quote quoteScrap(FlotillaState s, String workId, WorkCatalog catalog, Rules k,
      EconConstants shared) {
    WorkState w = s.work(workId);
    if (catalog.work(workId) == null) {
      return refused(Refusal.UNKNOWN_WORK);
    }
    if (catalog.work(workId).isUnique()) {
      return refused(Refusal.UNIQUE);
    }
    if (w == null) {
      return refused(Refusal.NOT_BUILT);
    }
    if (w.isBuilding()) {
      return refused(Refusal.BUILDING);
    }
    Quote q = new Quote();
    q.credits = -scrapRefund(catalog, w, shared);
    q.space = -held(w, catalog);
    FlotillaState then = s.copy();
    scrap(then.works, workId);
    read(q, s, then, catalog, k, shared);
    return q;
  }

  public static Quote quoteCancel(FlotillaState s, String workId, WorkCatalog catalog, Rules k,
      EconConstants shared) {
    WorkState w = s.work(workId);
    if (catalog.work(workId) == null) {
      return refused(Refusal.UNKNOWN_WORK);
    }
    if (w == null) {
      return refused(Refusal.NOT_BUILT);
    }
    if (!w.isBuilding()) {
      return refused(Refusal.NOT_BUILDING);
    }
    Quote q = new Quote();
    q.credits = w.tierTo != null || w.pendingPaid > 0f ? -w.pendingPaid
        : -stepCost(catalog, workId, w.buildTo);
    q.space = w.suspended ? 0f : Capacity.spaceAt(catalog, workId, w.size) - held(w, catalog);
    FlotillaState then = s.copy();
    cancel(then.works, workId);
    read(q, s, then, catalog, k, shared);
    return q;
  }

  public static Quote quoteMothball(FlotillaState s, String workId, boolean mothball,
      WorkCatalog catalog, Rules k, EconConstants shared) {
    if (catalog.work(workId) == null) {
      return refused(Refusal.UNKNOWN_WORK);
    }
    if (s.work(workId) == null) {
      return refused(Refusal.NOT_BUILT);
    }
    Quote q = new Quote();
    FlotillaState then = s.copy();
    setMothballed(then.works, workId, mothball);
    TickSheet later = read(q, s, then, catalog, k, shared);
    if (!mothball) {
      running(q, later, workId);
    }
    return q;
  }

  public static Quote quotePriority(FlotillaState s, String workId, Priority priority,
      WorkCatalog catalog, Rules k, EconConstants shared) {
    if (catalog.work(workId) == null) {
      return refused(Refusal.UNKNOWN_WORK);
    }
    if (s.work(workId) == null) {
      return refused(Refusal.NOT_BUILT);
    }
    Quote q = new Quote();
    FlotillaState then = s.copy();
    setPriority(then.works, workId, priority);
    read(q, s, then, catalog, k, shared);
    return q;
  }

  // ---------- improving, cores and items (#54)

  // Story points to improve one more Work: 1 for the first on a ship or on the Flotilla, 2 for
  // the second, and so on.
  public static int improveCost(List<WorkState> works) {
    int n = 1;
    for (WorkState w : works) {
      n += w.improved ? 1 : 0;
    }
    return n;
  }

  public static Quote quoteImprove(FlotillaState s, String workId, int storyPoints,
      WorkCatalog catalog, Rules k, EconConstants shared) {
    Quote q = quoteFit(s, workId, catalog);
    if (!q.allowed()) {
      return q;
    }
    if (s.work(workId).improved) {
      return refused(Refusal.ALREADY_IMPROVED);
    }
    if (!catalog.work(workId).canImprove()) {
      return refused(Refusal.NO_EFFECT);
    }
    FlotillaState then = s.copy();
    then.work(workId).improved = true;
    read(q, s, then, catalog, k, shared);
    if (storyPoints < improveCost(s.works)) {
      q.refusal = Refusal.NO_STORY_POINTS;
    }
    return q;
  }

  // Puts this core in, or takes the one in it out (null).
  public static Quote quoteCore(FlotillaState s, String workId, String core, WorkCatalog catalog,
      Rules k, EconConstants shared) {
    Quote q = quoteFit(s, workId, catalog);
    if (!q.allowed()) {
      return q;
    }
    if (core != null && !Cores.fits(core, catalog.work(workId))) {
      return refused(Refusal.NO_EFFECT);
    }
    FlotillaState then = s.copy();
    then.work(workId).core = core;
    read(q, s, then, catalog, k, shared);
    return q;
  }

  // Puts this colony item in, or takes the one in it out (null).
  public static Quote quoteItem(FlotillaState s, String workId, String item, WorkCatalog catalog,
      Rules k, EconConstants shared) {
    Quote q = quoteFit(s, workId, catalog);
    if (!q.allowed()) {
      return q;
    }
    if (item != null && !catalog.growth().points.fits(item, catalog.work(workId))) {
      return refused(Refusal.NO_EFFECT);
    }
    FlotillaState then = s.copy();
    then.work(workId).item = item;
    read(q, s, then, catalog, k, shared);
    return q;
  }

  public static void improve(List<WorkState> works, String workId) {
    WorkState w = find(works, workId);
    if (w != null) {
      w.improved = true;
    }
  }

  // Both return what was in it before, or null.
  public static String setCore(List<WorkState> works, String workId, String core) {
    WorkState w = find(works, workId);
    String was = w == null ? null : w.core;
    if (w != null) {
      w.core = core;
    }
    return was;
  }

  public static String setItem(List<WorkState> works, String workId, String item) {
    WorkState w = find(works, workId);
    String was = w == null ? null : w.item;
    if (w != null) {
      w.item = item;
    }
    return was;
  }

  private static Quote quoteFit(FlotillaState s, String workId, WorkCatalog catalog) {
    WorkState w = s.work(workId);
    if (catalog.work(workId) == null) {
      return refused(Refusal.UNKNOWN_WORK);
    }
    return w == null || !w.isBuilt() ? refused(Refusal.NOT_BUILT) : new Quote();
  }

  public static Quote quoteRemote(FlotillaState s, boolean on, WorkCatalog catalog, Rules k,
      EconConstants shared) {
    WorkState w = s.work(Works.MINING_RIG);
    if (catalog.work(Works.MINING_RIG) == null) {
      return refused(Refusal.UNKNOWN_WORK);
    }
    if (w == null) {
      return refused(Refusal.NOT_BUILT);
    }
    if (w.remoteSwitching && Mining.remoteTarget(w) == on) {
      return refused(Refusal.SWITCHING);
    }
    Quote q = new Quote();
    q.days = on && !w.remote ? k.remoteOnDays : 0f;
    read(q, s, s, catalog, k, shared);
    return q;
  }

  private static Quote refused(Refusal refusal) {
    Quote q = new Quote();
    q.refusal = refusal;
    return q;
  }

  // A size step on a Work already built needs no research again: research unlocks a tier.
  private static void sizePrereqs(Quote q, FlotillaState s, String workId, int size) {
    List<Prereq> unmet = new java.util.ArrayList<Prereq>();
    for (Prereq p : Prereqs.unmetAt(s.prereqs, workId, size)) {
      if (!p.kind.ordersOnly()) {
        unmet.add(p);
      }
    }
    if (!unmet.isEmpty()) {
      q.refusal = Refusal.NEEDS_PREREQ;
      q.unmet = unmet;
    }
  }

  private static void prereqs(Quote q, FlotillaState s, String workId, int size) {
    List<Prereq> unmet = Prereqs.unmetAt(s.prereqs, workId, size);
    if (!unmet.isEmpty()) {
      q.refusal = Refusal.NEEDS_PREREQ;
      q.unmet = unmet;
    }
  }

  private static Quote payable(Quote q, float playerCredits) {
    if (q.allowed() && playerCredits < q.credits) {
      q.refusal = Refusal.NO_CREDITS;
    }
    return q;
  }

  private static TickSheet read(Quote q, FlotillaState s, FlotillaState then, WorkCatalog catalog,
      Rules k, EconConstants shared) {
    TickSheet now = FlotillaTick.preview(s, catalog, k, shared);
    q.spaceFree = now.space - now.spaceWorks - now.spaceStores;
    if (q.space > 0f && q.space > q.spaceFree + Capacity.EPS) {
      q.refusal = Refusal.NO_SPACE;
    }
    TickSheet later = then == s ? now : FlotillaTick.preview(then, catalog, k, shared);
    read(q, now, later);
    return later;
  }

  private static void running(Quote q, TickSheet later, String workId) {
    Staffing.Running r = Staffing.running(later, workId);
    if (r != null && r.woken) {
      q.idleAtFirst = true;
    }
  }

  private static void read(Quote q, TickSheet now, TickSheet later) {
    q.before = now.upkeep;
    q.after = later.upkeep;
    q.efficiencyBefore = now.efficiency;
    q.efficiencyAfter = later.efficiency;
    q.needsBefore = now.requirementFactor();
    q.needsAfter = later.requirementFactor();
  }

  private static float held(WorkState w, WorkCatalog catalog) {
    return w.suspended ? 0f : Capacity.spaceHeld(w, catalog);
  }

  private static int nextOrder(List<WorkState> works) {
    int next = 0;
    for (WorkState w : works) {
      next = Math.max(next, w.order + 1);
    }
    return next;
  }

  public static Quote orderBuild(FlotillaState s, String workId, float playerCredits, int order,
      WorkCatalog catalog, Rules k, EconConstants shared) {
    Quote q = quoteBuild(s, workId, playerCredits, catalog, k, shared);
    if (q.allowed()) {
      build(s.works, workId, order, catalog);
    }
    return q;
  }

  public static Quote orderUpgrade(FlotillaState s, String workId, float playerCredits,
      WorkCatalog catalog, Rules k, EconConstants shared) {
    Quote q = quoteUpgrade(s, workId, playerCredits, catalog, k, shared);
    if (q.allowed()) {
      upgrade(s.works, workId, catalog);
    }
    return q;
  }

  public static Quote orderDowngrade(FlotillaState s, String workId, WorkCatalog catalog, Rules k,
      EconConstants shared) {
    Quote q = quoteDowngrade(s, workId, catalog, k, shared);
    if (q.allowed()) {
      downgrade(s.works, workId, catalog);
    }
    return q;
  }

  public static Quote orderScrap(FlotillaState s, String workId, WorkCatalog catalog, Rules k,
      EconConstants shared) {
    Quote q = quoteScrap(s, workId, catalog, k, shared);
    if (q.allowed()) {
      scrap(s.works, workId);
    }
    return q;
  }

  public static Quote orderCancel(FlotillaState s, String workId, WorkCatalog catalog, Rules k,
      EconConstants shared) {
    Quote q = quoteCancel(s, workId, catalog, k, shared);
    if (q.allowed()) {
      cancel(s.works, workId);
    }
    return q;
  }

  public static Quote orderMothball(FlotillaState s, String workId, boolean mothball,
      WorkCatalog catalog, Rules k, EconConstants shared) {
    Quote q = quoteMothball(s, workId, mothball, catalog, k, shared);
    if (q.allowed()) {
      setMothballed(s.works, workId, mothball);
    }
    return q;
  }

  public static Quote orderPriority(FlotillaState s, String workId, Priority priority,
      WorkCatalog catalog, Rules k, EconConstants shared) {
    Quote q = quotePriority(s, workId, priority, catalog, k, shared);
    if (q.allowed()) {
      setPriority(s.works, workId, priority);
    }
    return q;
  }

  public static Quote orderRemote(FlotillaState s, boolean on, WorkCatalog catalog, Rules k,
      EconConstants shared) {
    Quote q = quoteRemote(s, on, catalog, k, shared);
    if (q.allowed()) {
      q.event = switchRemote(s.works, on);
    }
    return q;
  }

  public static WorkState build(List<WorkState> works, String workId, int order,
      WorkCatalog catalog) {
    WorkDef def = catalog.work(workId);
    if (def == null || find(works, workId) != null) {
      return null;
    }
    WorkState w = new WorkState(workId, order);
    w.buildTo = def.minSize();
    w.pendingPaid = stepCost(catalog, workId, w.buildTo);
    works.add(w);
    return w;
  }

  public static void upgrade(List<WorkState> works, String workId, WorkCatalog catalog) {
    WorkState w = find(works, workId);
    if (w == null || !w.isBuilt() || w.isBuilding()
        || catalog.size(workId, w.size + 1) == null) {
      return;
    }
    w.buildTo = w.size + 1;
    w.buildDays = 0f;
    w.pendingPaid = stepCost(catalog, workId, w.size + 1);
  }

  public static void downgrade(List<WorkState> works, String workId, WorkCatalog catalog) {
    WorkState w = find(works, workId);
    if (w == null || w.isBuilding() || w.size <= 1) {
      return;
    }
    if (catalog != null) {
      w.paid = Math.max(0f, w.paid - stepCost(catalog, workId, w.size));
    }
    w.size -= 1;
  }

  public static void downgrade(List<WorkState> works, String workId) {
    downgrade(works, workId, null);
  }

  public static void scrap(List<WorkState> works, String workId) {
    WorkState w = find(works, workId);
    if (w == null || w.isBuilding()) {
      return;
    }
    works.remove(w);
  }

  public static void cancel(List<WorkState> works, String workId) {
    WorkState w = find(works, workId);
    if (w == null || !w.isBuilding()) {
      return;
    }
    if (!w.isBuilt()) {
      works.remove(w);
      return;
    }
    w.buildTo = 0;
    w.tierTo = null;
    w.buildDays = 0f;
    w.pendingPaid = 0f;
  }

  public static void setMothballed(List<WorkState> works, String workId, boolean mothballed) {
    WorkState w = find(works, workId);
    if (w != null) {
      w.mothballed = mothballed;
    }
  }

  public static void setPriority(List<WorkState> works, String workId, Priority priority) {
    WorkState w = find(works, workId);
    if (w != null && priority != null) {
      w.setPriority(priority);
    }
  }

  public static FlotillaEvent switchRemote(List<WorkState> works, boolean on) {
    WorkState w = find(works, Works.MINING_RIG);
    return Mining.pressRemote(w, on)
        ? new FlotillaEvent(FlotillaEvent.Type.REMOTE_SWITCHED, w.id, 0f) : null;
  }

  private static WorkState find(List<WorkState> works, String workId) {
    for (WorkState w : works) {
      if (w.id != null && w.id.equals(workId)) {
        return w;
      }
    }
    return null;
  }

  static void advance(TickSheet t) {
    if (!t.preview) {
      float days = Math.max(0f, t.s.elapsedDays);
      for (WorkState w : t.works) {
        if (w.isBuilding() && !w.suspended) {
          w.buildDays += days;
          if (w.buildDays + DAYS_EPS >= orderDays(w, t.catalog, t.shared)) {
            if (w.tierTo != null) {
              w.id = w.tierTo;
              w.tierTo = null;
              WorkDef now = t.catalog.work(w.id);
              if (now != null) {
                w.size = tierSize(now, w);
              }
            } else {
              w.size = w.buildTo;
              w.buildTo = 0;
            }
            w.buildDays = 0f;
            w.paid += Math.max(0f, w.pendingPaid);
            w.pendingPaid = 0f;
            t.event(FlotillaEvent.Type.BUILD_DONE, w.id, w.size);
          }
        }
        if (Mining.advanceRemote(w, days, t.k)) {
          t.event(FlotillaEvent.Type.REMOTE_SWITCHED, w.id, w.remote ? 1f : 0f);
        }
      }
    }
    // After builds finish, so a new industry runs at its ship's size on its first tick.
    sizeIndustries(t);
    Capacity.claim(t);
  }
}
