package nomad.campaign.econ.model;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import nomad.campaign.econ.Commod;
import nomad.campaign.econ.EconConstants;
import nomad.campaign.econ.Work;

public final class Stores {

  private Stores() {
  }

  private static final float EPS = 1e-4f;

  private static float slack(float room) {
    return 1e-3f + 1e-6f * Math.abs(room);
  }

  public static float spacePerUnit(boolean storyDifficulty, Rules k, EconConstants shared) {
    float perUnit = k.storeSpacePerUnit;
    if (storyDifficulty) {
      perUnit *= shared.storyDifficultyStorageSpaceMult;
    }
    return perUnit;
  }

  public static float whole(float stock) {
    return stock > 0f ? (float) Math.floor(stock) : 0f;
  }

  public static float reserved(float target, float stock, float perUnit) {
    return Math.max(target, whole(stock)) * perUnit;
  }

  public static Map<String, Float> minTargets(FlotillaState s, WorkCatalog catalog, Rules k,
      EconConstants shared) {
    return minTargets(s.works, s, Upkeep.pops(s, s.residents), catalog, k, shared);
  }

  public static float minTarget(String good, FlotillaState s, WorkCatalog catalog, Rules k,
      EconConstants shared) {
    return value(minTargets(s.works, s, Upkeep.pops(s, s.residents), catalog, k, shared), good);
  }

  // A tick can run up to two intervals long (GlueRules.elapsedDays), and any shortfall in upkeep
  // counts as a shortage, so the minimum target holds two ticks of upkeep.
  private static final float UPKEEP_TICKS = 2f;

  private static Map<String, Float> minTargets(List<WorkState> works, FlotillaState s,
      float pops, WorkCatalog given, Rules k, EconConstants shared) {
    WorkCatalog catalog = given.forState(s);
    Map<String, Float> perMonth = new LinkedHashMap<String, Float>();
    float factor = Requirement.read(works, s.installedItems(), catalog, k).factor;
    for (String good : Upkeep.GOODS) {
      if (Upkeep.handedOut(good, s.flags(good))) {
        add(perMonth, good, UPKEEP_TICKS * Upkeep.perMonth(good, pops, factor, k));
      }
    }
    float top = Float.NaN;
    for (WorkState w : works) {
      if (w.id == null || !w.isBuilt() || w.mothballed || w.suspended || w.prereqUnmet) {
        continue;
      }
      WorkSize row = catalog.row(w);
      if (row == null || row.uses.isEmpty()) {
        continue;
      }
      if (Float.isNaN(top)) {
        top = topEfficiency(works, s, catalog, k, shared);
      }
      for (Map.Entry<String, Float> use : Production
          .usesPerMonth(row, top, s.items, s.normalOrStory, k, shared).entrySet()) {
        add(perMonth, use.getKey(), use.getValue().floatValue());
      }
    }
    int ticks = Math.max(1, s.ticksPerMonth);
    Map<String, Float> out = new LinkedHashMap<String, Float>();
    for (String good : Commod.STORED) {
      float used = value(perMonth, good);
      // The stockpile also keeps a tick for every ship that draws from it.
      out.put(good, Float.valueOf((used > 0f ? (float) Math.ceil(used / ticks) : 0f)
          + s.shipsNeed(good)));
    }
    return out;
  }

  private static float topEfficiency(List<WorkState> works, FlotillaState s, WorkCatalog catalog,
      Rules k, EconConstants shared) {
    float guildHall = 0f;
    for (WorkState w : works) {
      if (Works.GUILD_HALL.equals(w.id) && w.isBuilt() && !w.mothballed) {
        WorkSize row = catalog.row(w);
        guildHall = row == null ? 0f : row.param(Works.PARAM_EFFICIENCY, 0f);
      }
    }
    return Upkeep.globalEfficiency(Upkeep.Tier.LUXURY, s.items, guildHall, s.normalOrStory,
        s.storyDifficulty, k, shared);
  }

  static void minTargets(TickSheet t) {
    Map<String, Float> mins = minTargets(t.works, t.s, Upkeep.pops(t.s, t.residents), t.catalog,
        t.k, t.shared);
    for (TickSheet.Store store : t.stores.values()) {
      store.minTarget = value(mins, store.good);
    }
    fitTargets(t, t.space - Math.max(t.spaceWorks, worksSpace(t)),
        Capacity.wantedBySuspended(t.works, t.catalog));
  }

  private static float worksSpace(TickSheet t) {
    float space = 0f;
    for (TickSheet.WorkRun run : t.runs.values()) {
      WorkState w = t.work(run.id);
      if (run.def != null && w != null && !w.suspended) {
        space += run.def.space;
      }
    }
    return space;
  }

  static float fitTargets(TickSheet t, float room, float kept) {
    float perUnit = spacePerUnit(t.s.storyDifficulty, t.k, t.shared);
    for (TickSheet.Store store : t.stores.values()) {
      float asked = t.s.target(store.good);
      asked = asked > 0f ? (float) Math.ceil(asked) : 0f;
      store.target = Math.max(asked, store.minTarget);
    }
    float need = measure(t, perUnit);
    float free = room - Math.max(0f, kept);
    if (need > free + slack(free)) {
      for (TickSheet.Store store : t.stores.values()) {
        float held = whole(t.stock(store.good));
        store.target = Math.max(store.minTarget, Math.min(store.target, held));
      }
      need = measure(t, perUnit);
      if (need > room + slack(room)) {
        for (TickSheet.Store store : t.stores.values()) {
          store.target = store.minTarget;
        }
        need = measure(t, perUnit);
      }
    }
    return Math.max(0f, need - room);
  }

  static float fitTargets(TickSheet t, float room) {
    return fitTargets(t, room, 0f);
  }

  private static float measure(TickSheet t, float perUnit) {
    double space = 0d;
    for (TickSheet.Store store : t.stores.values()) {
      store.reserved = reserved(store.target, t.stock(store.good), perUnit);
      space += store.reserved;
    }
    t.spaceStores = (float) space;
    return t.spaceStores;
  }

  static float surplus(TickSheet t, TickSheet.Store store) {
    float stock = t.stock(store.good);
    if (Commod.SUPPLIES.equals(store.good)) {
      stock -= Detached.claim(t);
    }
    return Math.max(0f, whole(stock) - (float) Math.ceil(store.target));
  }

  static void settle(TickSheet t) {
    writeNets(t);
    if (t.preview || t.stepFrac <= 0f || t.s.ship) {
      return;
    }
    if (!t.s.flagsAct()) {
      Brokerage.sellSurplus(t, Brokerage.capacity(t));
      return;
    }
    for (TickSheet.Store store : t.stores.values()) {
      take(t, store);
    }
    // The cargo order goes before Sell surplus, which sells what is left over the amount (#71).
    for (TickSheet.Store store : t.stores.values()) {
      send(t, store);
    }
    float capacity = Brokerage.sellSurplus(t, Brokerage.capacity(t));
    t.outKept.clear();
    for (TickSheet.Store store : t.stores.values()) {
      float kept = toSend(t, store);
      if (kept > 0f) {
        t.outKept.put(store.good, Float.valueOf(kept));
      }
    }
    Brokerage.sellCargo(t, capacity);
  }

  // Take from cargo: refills the stockpile up to its amount from what cargo may give.
  private static void take(TickSheet t, TickSheet.Store store) {
    if (t.stockMovedOut || !StoreFlags.has(t.s.flags(store.good), StoreFlags.IN)) {
      return;
    }
    float take = shortOf(store.target, t.stock(store.good), spareLeft(t, store.good));
    if (take > 0f) {
      t.stock.put(store.good, Float.valueOf(t.stock(store.good) + take));
      add(t.fromCargo, store.good, take);
    }
  }

  // The cargo choice. Output to cargo sends the stock above the amount; Keep in cargo tops cargo
  // up to the Keep amount, down to the stockpile's minimum; Don't send sends nothing. What room
  // in the hold holds back stays, to be sold or kept for closeHold.
  private static void send(TickSheet t, TickSheet.Store store) {
    StoreFlags.Cargo rule = StoreFlags.cargo(t.s.flags(store.good));
    if (rule == StoreFlags.Cargo.NONE) {
      return;
    }
    if (rule == StoreFlags.Cargo.OUTPUT) {
      t.fitKept.remove(store.good);
    }
    float out = Math.min(toSend(t, store), holdLeft(t, inTanks(store.good)));
    if (out > 0f) {
      t.stock.put(store.good, Float.valueOf(t.stock(store.good) - out));
      add(t.toCargo, store.good, out);
    }
  }

  // What the cargo choice would send of this good, before room in the hold.
  private static float toSend(TickSheet t, TickSheet.Store store) {
    switch (StoreFlags.cargo(t.s.flags(store.good))) {
      case OUTPUT:
        return surplus(t, store);
      case KEEP:
        return Math.max(0f, Math.min(keepWhole(t, store.good),
            whole(t.stock(store.good)) - (float) Math.ceil(store.minTarget)));
      default:
        return 0f;
    }
  }

  // What cargo holds now, with this tick's moves so far.
  private static float cargoNow(TickSheet t, String good) {
    return t.s.cargoHeld(good) + value(t.toCargo, good) - value(t.fromCargo, good)
        - value(t.soldFromCargo, good);
  }

  // Keep in cargo: how far cargo is below the Keep amount now.
  public static float keepShort(TickSheet t, String good) {
    return Math.max(0f, t.s.keep(good) - cargoNow(t, good));
  }

  private static float keepWhole(TickSheet t, String good) {
    return (float) Math.floor(keepShort(t, good) + 1e-3f);
  }

  // Keep in cargo: a line making this good stops once the stockpile is at its amount and its
  // surplus can't go to cargo (cargo holds the Keep amount, or the hold is full).
  static boolean keepFull(TickSheet t, TickSheet.Store store) {
    if (t.stock(store.good) + EPS < store.target) {
      return false;
    }
    return surplus(t, store) >= Math.min(keepWhole(t, store.good), roomAt(t, store));
  }

  // Keep in cargo: room in the hold, not the Keep amount, is what holds the surplus back.
  static boolean keepHeldByRoom(TickSheet t, TickSheet.Store store) {
    return roomAt(t, store) < keepWhole(t, store.good);
  }

  // Where the surplus of a good at its amount goes. CARGO_FULL and NOWHERE stop the lines that
  // make it: on the Flotilla (the same test as Production.outputFull) and, through
  // FlotillaState.shut, on the ships that hand it over.
  public enum Outlet {
    BELOW,
    SELLS,
    TO_CARGO,
    CARGO_FULL,
    NOWHERE;

    public boolean shut() {
      return this == CARGO_FULL || this == NOWHERE;
    }
  }

  public static Outlet outlet(TickSheet t, String good) {
    TickSheet.Store store = t.stores.get(good);
    if (store == null || t.stock(good) + EPS < store.target) {
      return Outlet.BELOW;
    }
    int flags = t.s.flags(good);
    boolean sells = StoreFlags.has(flags, StoreFlags.SELL) && Brokerage.sells(t);
    if (!t.s.flagsAct()) {
      return t.s.detached && sells ? Outlet.SELLS : Outlet.NOWHERE;
    }
    StoreFlags.Cargo rule = StoreFlags.cargo(flags);
    if (rule == StoreFlags.Cargo.OUTPUT) {
      if (holdKeepsIn(t, store)) {
        return Outlet.CARGO_FULL;
      }
      return sells && roomAt(t, store) < 1f ? Outlet.SELLS : Outlet.TO_CARGO;
    }
    if (rule == StoreFlags.Cargo.KEEP && !keepFull(t, store)) {
      return Outlet.TO_CARGO;
    }
    // Sales that can't keep up leave a whole unit over the amount.
    if (sells && surplus(t, store) < 1f - EPS) {
      return Outlet.SELLS;
    }
    return rule == StoreFlags.Cargo.KEEP && keepHeldByRoom(t, store) ? Outlet.CARGO_FULL
        : Outlet.NOWHERE;
  }

  // ---------- centralised ships

  // A ship tops each good up to its working stock (its minimum) from what it may draw: the
  // stockpile, or in cargo mode your cargo, only for goods with Take from cargo on and only
  // above the reserve. Draws made in cargo mode count as taken from cargo.
  static void draw(TickSheet t) {
    if (!t.s.ship) {
      return;
    }
    for (TickSheet.Store store : t.stores.values()) {
      float want = store.minTarget - t.stock(store.good);
      float units = Math.min(want, supplyLeft(t, store.good));
      if (units <= EPS) {
        continue;
      }
      t.stock.put(store.good, Float.valueOf(t.stock(store.good) + units));
      add(t.drawn, store.good, units);
      if (!t.s.toStockpile) {
        add(t.fromCargo, store.good, units);
      }
    }
  }

  private static float supplyLeft(TickSheet t, String good) {
    if (!t.s.toStockpile) {
      return StoreFlags.has(t.s.flags(good), StoreFlags.IN) ? spareLeft(t, good) : 0f;
    }
    return Math.max(0f, t.s.supply(good) - value(t.drawn, good));
  }

  // At the end of a ship's tick, what it holds above its working stock leaves it, as far as its
  // outlet allows. In cargo mode it goes to cargo; what room holds back counts as cargo full.
  static void deliver(TickSheet t) {
    if (!t.s.ship || t.preview) {
      return;
    }
    for (TickSheet.Store store : t.stores.values()) {
      float over = t.stock(store.good) - store.minTarget;
      if (over <= EPS) {
        continue;
      }
      float units = Math.min(over, shipOutlet(t, store));
      if (units > EPS) {
        t.stock.put(store.good, Float.valueOf(t.stock(store.good) - units));
        add(t.delivered, store.good, units);
        if (!t.s.toStockpile) {
          add(t.toCargo, store.good, units);
        }
      }
      if (!t.s.toStockpile && over - Math.max(0f, units) > EPS && shipHeldByRoom(t, store)) {
        t.outKept.put(store.good, Float.valueOf(over - Math.max(0f, units)));
      }
    }
  }

  // What a ship may hand over of a good now: unlimited while the stockpile is in reach and takes
  // it; in cargo mode, room in cargo for Output to cargo, the Keep amount less cargo for Keep in
  // cargo, nothing for Don't send.
  static float shipOutlet(TickSheet t, TickSheet.Store store) {
    if (t.s.toStockpile) {
      return t.s.shut.containsKey(store.good) ? 0f : Float.POSITIVE_INFINITY;
    }
    float room = holdLeft(t, inTanks(store.good));
    switch (StoreFlags.cargo(t.s.flags(store.good))) {
      case OUTPUT:
        return room;
      case KEEP:
        return Math.min(keepShort(t, store.good), room);
      default:
        return 0f;
    }
  }

  // A ship's line stops when what it holds above working stock, and this step's output, is more
  // than it may hand over. It never stops while the ship holds less than its own working stock
  // of the good: a farm keeps its own pops fed. The overflow stays aboard and leaves at the next
  // hand-over.
  static boolean shipFull(TickSheet t, TickSheet.Store store, float made) {
    if (t.stock(store.good) + EPS < store.minTarget) {
      return false;
    }
    float above = Math.max(0f, t.stock(store.good) - store.minTarget);
    return above + made > shipOutlet(t, store) + EPS;
  }

  // Why a ship's line stopped for this good: room in cargo, or the stockpile (or the Keep
  // amount, or Don't send) taking no more.
  static boolean shipHeldByRoom(TickSheet t, TickSheet.Store store) {
    if (t.s.toStockpile) {
      return t.s.shut.get(store.good) == Outlet.CARGO_FULL;
    }
    switch (StoreFlags.cargo(t.s.flags(store.good))) {
      case OUTPUT:
        return true;
      case KEEP:
        return holdLeft(t, inTanks(store.good)) < keepShort(t, store.good);
      default:
        return false;
    }
  }

  // On the Flotilla: the ships' output arrives in the stockpile, after the Space fit, so goods
  // that are sold or sent out this tick can't push a Work out of Space.
  static void arrive(TickSheet t) {
    for (Map.Entry<String, Float> e : t.s.arriving.entrySet()) {
      if (e.getValue() == null || !(e.getValue().floatValue() > 0f)
          || !t.stores.containsKey(e.getKey())) {
        continue;
      }
      t.stock.put(e.getKey(), Float.valueOf(t.stock(e.getKey()) + e.getValue().floatValue()));
    }
  }

  // What one good's cargo orders would move now, as the next tick would: Take from cargo, then
  // the cargo choice. Above 0 goes to cargo, below 0 comes from cargo. Nothing while the
  // Flotilla is detached or paused.
  public static float moveNow(FlotillaState s, String good, WorkCatalog catalog, Rules k,
      EconConstants shared) {
    if (!s.flagsAct()) {
      return 0f;
    }
    TickSheet now = FlotillaTick.preview(s, catalog, k, shared);
    TickSheet.Store store = now.stores.get(good);
    if (store == null) {
      return 0f;
    }
    take(now, store);
    send(now, store);
    return value(now.toCargo, good) - value(now.fromCargo, good);
  }

  static boolean inTanks(String good) {
    return Commod.FUEL.equals(good);
  }

  static float holdLeft(TickSheet t, boolean tanks) {
    float room = tanks ? t.s.fuelRoom : t.s.cargoRoom;
    if (Float.isInfinite(room)) {
      return room > 0f ? room : 0f;
    }
    for (String good : Commod.STORED) {
      if (inTanks(good) == tanks) {
        room += value(t.fromCargo, good) + value(t.soldFromCargo, good) - value(t.toCargo, good);
      }
    }
    return room > 0f ? (float) Math.floor(room) : 0f;
  }

  static boolean holdKeepsIn(TickSheet t, TickSheet.Store store) {
    float over = surplus(t, store);
    if (over <= 0f) {
      return false;
    }
    return over > roomAt(t, store);
  }

  // Room in the hold for this good once the goods sent before it have gone.
  private static float roomAt(TickSheet t, TickSheet.Store store) {
    boolean tanks = inTanks(store.good);
    float room = holdLeft(t, tanks);
    if (Float.isInfinite(room) || tanks) {
      return room;
    }
    for (TickSheet.Store ahead : t.stores.values()) {
      if (ahead == store || room <= 0f) {
        break;
      }
      if (!inTanks(ahead.good)) {
        room -= toSend(t, ahead);
      }
    }
    return Math.max(0f, room);
  }

  static void closeHold(TickSheet t) {
    if (t.preview || !t.s.flagsAct() || (t.monthFrac <= 0f && t.fitKept.isEmpty())) {
      return;
    }
    t.cargoFull = closeHold(t, false, t.s.priorCargoFull);
    t.fuelFull = closeHold(t, true, t.s.priorFuelFull);
  }

  private static boolean closeHold(TickSheet t, boolean tanks, boolean was) {
    float kept = 0f;
    float sent = 0f;
    for (String good : Commod.STORED) {
      if (inTanks(good) == tanks) {
        kept += keptIn(t, good);
        sent += value(t.toCargo, good);
      }
    }
    if (kept <= 0f) {
      return was && holdLeft(t, tanks) < Math.max(1f, sent);
    }
    if (!was) {
      for (String good : Commod.STORED) {
        float here = keptIn(t, good);
        if (inTanks(good) == tanks && here > 0f) {
          t.event(FlotillaEvent.Type.HOLD_FULL, good, here);
        }
      }
    }
    return true;
  }

  private static float keptIn(TickSheet t, String good) {
    return value(t.fitKept, good) + value(t.outKept, good);
  }

  // What Take and Sell from cargo may still use this tick: cargo above the fleet reserve, and
  // with Keep in cargo above the Keep amount too.
  static float spareLeft(TickSheet t, String good) {
    return Math.max(0f,
        t.s.cargoTakeable(good) - value(t.fromCargo, good) - value(t.soldFromCargo, good));
  }

  private static float shortOf(float target, float stock, float spare) {
    float want = (float) Math.floor(target) - whole(stock);
    return Math.max(0f, Math.min(want, whole(spare)));
  }

  private static void writeNets(TickSheet t) {
    for (TickSheet.Store store : t.stores.values()) {
      store.netPerMonth = 0f;
    }
    for (TickSheet.WorkRun run : t.runs.values()) {
      for (Map.Entry<String, Float> made : run.makesPerMonth.entrySet()) {
        TickSheet.Store store = t.stores.get(made.getKey());
        if (store != null) {
          store.netPerMonth += made.getValue().floatValue();
        }
      }
      for (Map.Entry<String, Float> used : run.usesPerMonth.entrySet()) {
        TickSheet.Store store = t.stores.get(used.getKey());
        if (store != null) {
          store.netPerMonth -= used.getValue().floatValue();
        }
      }
    }
    for (Upkeep.Line line : t.upkeep.lines()) {
      TickSheet.Store store = t.stores.get(line.good);
      if (store != null && !line.off) {
        store.netPerMonth -= line.perMonth;
      }
    }
  }

  public static Map<String, Float> fill(FlotillaState s, WorkCatalog catalog, Rules k,
      EconConstants shared) {
    Map<String, Float> out = new LinkedHashMap<String, Float>();
    if (!s.flagsAct()) {
      return out;
    }
    TickSheet now = FlotillaTick.preview(s, catalog, k, shared);
    for (TickSheet.Store store : now.stores.values()) {
      if (!StoreFlags.has(s.flags(store.good), StoreFlags.IN)) {
        continue;
      }
      float take = shortOf(store.target, s.stock(store.good), s.cargoTakeable(store.good));
      if (take > 0f) {
        out.put(store.good, Float.valueOf(take));
      }
    }
    return out;
  }

  static float value(Map<String, Float> map, String key) {
    Float v = map.get(key);
    return v == null ? 0f : v.floatValue();
  }

  static void add(Map<String, Float> map, String key, float amount) {
    map.put(key, Float.valueOf(value(map, key) + amount));
  }
}
