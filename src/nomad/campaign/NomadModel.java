package nomad.campaign;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.lwjgl.util.vector.Vector2f;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CampaignClockAPI;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.CargoAPI;
import com.fs.starfarer.api.campaign.econ.MonthlyReport;
import com.fs.starfarer.api.impl.campaign.shared.SharedData;
import com.fs.starfarer.api.util.Misc;

import nomad.NomadStrings;
import nomad.campaign.econ.Commod;
import nomad.campaign.econ.EconConstants;
import nomad.campaign.econ.NomadCapacity;
import nomad.campaign.econ.ShellRules;
import nomad.campaign.econ.model.FleetRound;
import nomad.campaign.econ.model.FlotillaState;
import nomad.campaign.econ.model.FlotillaTick;
import nomad.campaign.econ.model.GlueRules;
import nomad.campaign.econ.model.Marines;
import nomad.campaign.econ.model.Rules;
import nomad.campaign.econ.model.StoreFlags;
import nomad.campaign.econ.model.Stores;
import nomad.campaign.econ.model.TickSheet;
import nomad.campaign.econ.model.Upkeep;
import nomad.campaign.econ.model.WorkCatalog;
import nomad.campaign.econ.model.WorkState;
import nomad.campaign.econ.model.Works;
import nomad.campaign.works.WorkCatalogTable;
import nomad.crossmod.NomadCqFurnishing;
import nomad.data.NomadFleetData;
import nomad.ui.NomadAutoforge;
import nomad.ui.NomadAutoforgeQueue;

public final class NomadModel {

  private NomadModel() {
  }

  private static final EconConstants.FloatSource SOURCE = new EconConstants.FloatSource() {
    @Override
    public float get(String key, float fallback) {
      return NomadSettings.getFloat(key, fallback);
    }
  };

  private static final String INCOME_NODE = "node_id_nomad_credits";
  private static final String WORK_NODE_PREFIX = "node_id_nomad_work_";
  private static final String SALE_NODE_PREFIX = "node_id_nomad_sale_";

  private static volatile Rules cached;

  private static boolean warnedUndefined;

  public static WorkCatalog catalog() {
    return WorkCatalogTable.read();
  }

  public static Rules rules() {
    Rules held = cached;
    if (held != null) {
      return held;
    }
    Rules built = Rules.build(SOURCE);
    built.applyPlayerSettings(
        NomadSettings.tunable("nomad_yield_mult", "nomad_yield_mult_override", 1f),
        NomadSettings.tunable("nomad_autoforge_yield_mult", "nomad_autoforge_yield_mult_override",
            1f),
        NomadSettings.tunable("nomad_growth_rate", "nomad_upkeep_growth_per_year",
            built.upkeepGrowthPerYear));
    if (NomadSurvival.isSurvivalCampaign()) {
      built.applySurvival(NomadSurvival.rules(Commod.STORED), NomadSurvival.adjustmentsOn());
    }
    cached = built;
    return built;
  }

  public static void onGameLoad() {
    cached = null;
    warnedUndefined = false;
    WorkCatalogTable.onGameLoad();
    nomad.campaign.works.WorkPrereqTable.onGameLoad();
  }

  public static void settingsChanged() {
    cached = null;
    NomadFleetData data = NomadFleetData.getOrNull();
    if (data != null) {
      data.markChanged();
    }
  }

  public static CampaignFleetAPI flotillaFleet() {
    NomadManager mgr = NomadManager.getInstance();
    return mgr == null ? null : mgr.getFlagshipFleet();
  }

  private static CampaignFleetAPI carrier(CampaignFleetAPI given) {
    NomadManager mgr = NomadManager.getInstance();
    return mgr != null ? mgr.getFlagshipFleet() : given;
  }

  public static FlotillaState snapshot(NomadFleetData data, CampaignFleetAPI fleet,
      float elapsedDays) {
    CampaignFleetAPI carrier = carrier(fleet);
    boolean attached = carrier != null && carrier.isPlayerFleet();
    WorkCatalog catalog = catalog();
    EconConstants shared = NomadEcon.constants();

    FlotillaState s = new FlotillaState();
    s.residents = data.getResidents();
    s.normalOrStory = NomadSettings.isNormalOrStory();
    s.storyDifficulty = NomadSettings.isStoryDifficulty();
    s.paused = carrier == null;
    s.priorPaused = data.isLastPaused();
    s.detached = carrier != null && !attached;
    s.priorTier = Upkeep.Tier.of(data.getLastUpkeepTier());
    s.migrantsOff = !data.isMigrantsAllowed();
    s.elapsedDays = elapsedDays;
    s.ticksPerMonth = ticksPerMonth();
    s.researchTier = nomad.crossmod.aotd.AotdResearch.currentTier();

    if (carrier == null) {
      s.space = data.isCapacityFrozen() ? data.getFrozenSpace() : data.getCachedSpace();
      s.berths = data.isCapacityFrozen() ? data.getFrozenBerths() : data.getCachedBerths();
    } else {
      NomadCapacity.Capacity cap = NomadCapacityUtil.forFlotilla(data, carrier);
      s.space = cap.space;
      s.berths = cap.berths;
    }
    if (attached) {
      NomadColonies.Lent lent = NomadColonies.lent(data, carrier);
      s.lentPops = lent.pops;
      s.lentSpace = lent.space;
      s.lentBerths = lent.berths;
      s.shipsNeed.putAll(lent.need);
      s.lentSaleUnits = lent.saleUnits;
      s.lentSaleOverPrice = lent.saleOverPrice;
    }
    s.foundingSpace = nomad.campaign.econ.model.Capacity.foundingSpace(NomadEcon.constants());
    if (s.detached) {
      s.detachedSuppliesPerMonth = nomad.campaign.split.NomadSplitter.shipsBill(
          carrier.getFleetData().getMembersListCopy());
    }

    List<WorkState> saved = data.getWorkStates();
    List<WorkState> defined = GlueRules.defined(saved, catalog);
    if (defined.size() < saved.size() && !warnedUndefined) {
      warnedUndefined = true;
      int kept = ShellRules.dormant(saved, catalog, WorkCatalogTable.named()).size();
      int gone = saved.size() - defined.size() - kept;
      if (kept > 0) {
        Global.getLogger(NomadModel.class).warn("Nomad Flotilla: " + kept + " saved Work(s) have"
            + " no usable row in an installed mod's Works table this session. They are kept, off,"
            + " holding no Space or staff, and come back when the table can be read.");
      }
      if (gone > 0) {
        Global.getLogger(NomadModel.class).warn("Nomad Flotilla: " + gone
            + " saved Work(s) no installed mod defines any more (most likely a mod that added Works"
            + " was removed). They leave the Flotilla at its next tick; the rest is intact.");
      }
    }
    for (WorkState w : defined) {
      s.works.add(w.copy());
    }
    s.items.addAll(data.getInstalledItems());
    s.fleetItems.addAll(data.getInstalledItems());
    List<String> furnishings = NomadCqFurnishing.owned();
    s.items.addAll(furnishings);
    s.furnishings.addAll(furnishings);

    CargoAPI stores = data.getFlotillaCargo();
    for (String good : Commod.STORED) {
      s.stock.put(good, Float.valueOf(
          stores.getCommodityQuantity(good) + data.getStorageRemainder(good)));
      s.flags.put(good, Integer.valueOf(data.getStoreFlags(good)));
      float target = data.getStoreTarget(good);
      if (target > 0f) {
        s.target.put(good, Float.valueOf(target));
      }
      s.keep.put(good, Float.valueOf(data.getCargoKeep(good)));
      if (attached) {
        s.cargoSpare.put(good, Float.valueOf(cargoSpare(carrier, good)));
        s.cargoHeld.put(good, Float.valueOf(carrier.getCargo().getCommodityQuantity(good)));
      }
    }
    if (attached) {
      CargoAPI hold = carrier.getCargo();
      s.cargoRoom = hold.getMaxCapacity() - hold.getSpaceUsed();
      s.fuelRoom = hold.getMaxFuel() - hold.getFuel();
      s.fleetMarines = hold.getMarines();
      s.fleetCrewRoom = hold.getFreeCrewSpace();
    }
    s.marinesTarget = data.getMarinesTarget();
    s.marinesPending = data.getMarinesPending();
    s.priorCargoFull = data.isLastCargoFull();
    s.priorFuelFull = data.isLastFuelFull();

    if (carrier != null) {
      s.prereqs.addAll(nomad.campaign.works.WorkPrereqChecks.readings(s.items, carrier));
      s.site = NomadMiningResolver.site(data.getMiningCache(), carrier,
          s.work(Works.MINING_RIG), catalog.forState(s), shared.basePrice, rules());
      s.deposits = NomadMiningResolver.system(data.getMiningCache(), carrier);
      foundryWants(data, s);
      LocalMarkets.buyers(s, carrier);
    }
    s.suppliesOwed = data.getSuppliesOwed();
    return s;
  }

  public static TickSheet preview(NomadFleetData data, CampaignFleetAPI fleet) {
    return FlotillaTick.preview(snapshot(data, fleet, 0f), catalog(), rules(),
        NomadEcon.constants());
  }

  public static float cargoSpare(CampaignFleetAPI fleet, String good) {
    if (fleet == null || fleet.getCargo() == null) {
      return 0f;
    }
    return GlueRules.spare(fleet.getCargo().getCommodityQuantity(good), cargoReserve(fleet, good));
  }

  // The fleet reserve nothing takes from cargo: 30 days of supplies, 10 light-years of fuel
  // (settings nomad_autotransfer_reserve_*). 0 for every other good.
  public static float cargoReserve(CampaignFleetAPI fleet, String good) {
    if (fleet == null || fleet.getLogistics() == null) {
      return 0f;
    }
    if (Commod.SUPPLIES.equals(good)) {
      return fleet.getLogistics().getTotalSuppliesPerDay()
          * NomadSettings.getFloat("nomad_autotransfer_reserve_days_supplies", 30f);
    }
    if (Commod.FUEL.equals(good)) {
      return fleet.getLogistics().getFuelCostPerLightYear()
          * NomadSettings.getFloat("nomad_autotransfer_reserve_ly_fuel", 10f);
    }
    return 0f;
  }

  static int ticksPerMonth() {
    return Math.max(1, (int) Global.getSettings().getFloat("economyIterPerMonth"));
  }

  static void foundryWants(NomadFleetData data, FlotillaState s) {
    // A Foundry or a Drydock, on the Flotilla or on a ship (#72).
    boolean forges = false;
    for (WorkState w : s.works) {
      forges |= Works.forges(w.id) && w.isBuilt();
    }
    if (!forges || data.getAutoforgeQueue().isEmpty() || NomadAutoforge.isPaused()) {
      return;
    }
    final List<String> q = data.getAutoforgeQueue();
    final float[] costs = new float[q.size()];
    final boolean[] part = new boolean[q.size()];
    boolean anyPart = false;
    for (int i = 0; i < costs.length; i++) {
      String[] p = q.get(i).split("\\|");
      NomadAutoforge.Recipe r = p.length < 2 ? null : NomadAutoforge.recipeFor(data, p[0], p[1]);
      costs[i] = r == null ? -1f : r.pointCost;
      part[i] = NomadAutoforgeQueue.held(p[0], false);
      anyPart |= part[i];
    }
    s.foundryPointsWanted = queueWants(q, costs, null, data.getFoundryPoints());
    if (anyPart) {
      s.foundryPointsNeedBench = Math.max(0f, s.foundryPointsWanted
          - queueWants(q, costs, part, data.getFoundryPoints()));
    }
  }

  private static float queueWants(final List<String> q, final float[] costs,
      final boolean[] held, float banked) {
    return NomadAutoforgeQueue.wanted(new NomadAutoforgeQueue.Jobs() {
      @Override
      public int size() {
        return costs.length;
      }

      @Override
      public float cost(int i) {
        return costs[i];
      }

      @Override
      public float banked(int i) {
        return NomadAutoforgeQueue.banked(q.get(i));
      }

      @Override
      public boolean held(int i) {
        return held != null && held[i];
      }
    }, banked);
  }

  public static void apply(NomadFleetData data, TickSheet sheet, CampaignFleetAPI fleet) {
    if (data == null || sheet == null || sheet.preview) {
      return;
    }
    FlotillaState s = sheet.s;
    data.changeResidents(Math.max(0f, sheet.residents), sheet.residentsGrown,
        sheet.residentsLeft + sheet.residentsLostBerths, sheet.residentsMade, sheet.residentsUsed);
    data.setLastPaused(s.paused);
    data.setLastHoldFull(sheet.cargoFull, sheet.fuelFull);
    data.setWorkStates(ShellRules.withDormant(sheet.works,
        ShellRules.dormant(data.getWorkStates(), sheet.catalog, WorkCatalogTable.named())));

    payColonists(sheet);
    if (!s.paused) {
      data.setLastUpkeepTier(sheet.upkeep.tier.key);
      data.setCapacitySnapshot(s.space, sheet.berths);

      CampaignFleetAPI carrier = carrier(fleet);
      boolean attached = !s.detached && carrier != null && carrier.isPlayerFleet();
      if (attached) {
        moveCargo(carrier.getCargo(), GlueRules.cargoNet(sheet));
      }
      data.addMonthMoves(sheet.toCargo, sheet.fromCargo, sheet.sold, sheet.cargoSold);
      LocalMarkets.deliver(sheet);
      payCredits(sheet);
      for (Map.Entry<String, Float> e : GlueRules.creditUpkeep(sheet).entrySet()) {
        payUpkeep(WORK_NODE_PREFIX + "upkeep_" + e.getKey(), workName(e.getKey(), sheet.catalog),
            e.getValue().floatValue());
      }
      sendMarines(data, sheet, attached ? carrier.getCargo() : null);
      writeStores(data, sheet.stock);
      data.addFoundryPoints(sheet.foundryPoints);
      data.setSuppliesOwed(sheet.suppliesOwed);
    }
    NomadTickLog.record(data, sheet);
  }

  private static void sendMarines(NomadFleetData data, TickSheet sheet, CargoAPI cargo) {
    float pending = data.getMarinesPending();
    if (cargo == null) {
      data.setMarinesPending(pending + Math.max(0f, sheet.marinesMade));
      return;
    }
    int whole = Marines.finished(pending, sheet.marinesMade);
    data.setMarinesPending(Marines.stillTraining(pending, sheet.marinesMade));
    if (whole > 0) {
      cargo.addMarines(whole);
      data.addMonthMarines(whole);
    }
  }

  static void moveCargo(CargoAPI cargo, Map<String, Float> net) {
    if (cargo == null || net.isEmpty()) {
      return;
    }
    cargo.initPartialsIfNeeded();
    for (Map.Entry<String, Float> e : net.entrySet()) {
      float units = e.getValue().floatValue();
      if (units > 0f) {
        cargo.addCommodity(e.getKey(), units);
      } else {
        cargo.removeCommodity(e.getKey(), -units);
      }
    }
  }

  private static void writeStores(NomadFleetData data, Map<String, Float> stock) {
    CargoAPI stores = data.getFlotillaCargo();
    for (String good : Commod.STORED) {
      Float want = stock.get(good);
      if (want == null) {
        continue;
      }
      float target = Math.max(0f, want.floatValue());
      float delta = target - stores.getCommodityQuantity(good);
      if (delta > GlueRules.EPS) {
        stores.addCommodity(good, delta);
      } else if (delta < -GlueRules.EPS) {
        stores.removeCommodity(good, -delta);
      }
      data.setStorageRemainder(good, target - stores.getCommodityQuantity(good));
    }
  }

  // One row in the monthly report for the pops of the Flotilla and of every ship (#64).
  static void payColonists(TickSheet sheet) {
    payUpkeep("node_id_nomad_payroll", NomadStrings.get("nomad_flotilla", "report_payroll"),
        Upkeep.payPerMonth(sheet) * sheet.monthFrac);
  }

  private static void payCredits(TickSheet sheet) {
    if (!(sheet.credits + sheet.saleCredits > 0f)) {
      return;
    }
    Map<String, Float> units = GlueRules.soldUnits(sheet);
    Map<String, Float> shares = sheet.saleIncome;
    for (Map.Entry<String, Float> e : GlueRules.creditRows(sheet, shares).entrySet()) {
      payIncome(WORK_NODE_PREFIX + e.getKey(), workName(e.getKey(), sheet.catalog),
          e.getValue().floatValue());
    }
    MonthlyReport report = SharedData.getData().getCurrentReport();
    for (Map.Entry<String, Float> e : shares.entrySet()) {
      String good = e.getKey();
      String id = SALE_NODE_PREFIX + good;
      MonthlyReport.FDNode row = report.getNode(incomeParent(report), id);
      row.custom = id;
      Float sold = units.get(good);
      float month = (row.custom2 instanceof Float ? ((Float) row.custom2).floatValue() : 0f)
          + (sold == null ? 0f : sold.floatValue());
      row.custom2 = Float.valueOf(month);
      row.name = goodName(good) + " (" + Misc.getRoundedValueMaxOneAfterDecimal(month) + ")";
      row.icon = goodIcon(good);
      row.income += e.getValue().floatValue();
    }
  }

  private static MonthlyReport.FDNode incomeParent(MonthlyReport report) {
    MonthlyReport.FDNode parent = report.getNode(INCOME_NODE);
    parent.name = "Flotilla income";
    parent.custom = INCOME_NODE;
    parent.icon = icon("nomad_credits");
    return parent;
  }

  // A monthly cost, settled with the month's report like the income rows.
  public static void payUpkeep(String rowId, String name, float credits) {
    if (!(credits > 0f)) {
      return;
    }
    MonthlyReport report = SharedData.getData().getCurrentReport();
    MonthlyReport.FDNode row = report.getNode(incomeParent(report), rowId);
    row.name = name;
    row.custom = rowId;
    row.icon = icon("nomad_credits");
    row.upkeep += credits;
  }

  // Adds units (or takes them, below 0) to one good in the Flotilla's store.
  public static void changeStore(NomadFleetData data, String good, float units) {
    float now = data.getFlotillaCargo().getCommodityQuantity(good) + data.getStorageRemainder(good);
    Map<String, Float> one = new LinkedHashMap<String, Float>();
    one.put(good, Float.valueOf(Math.max(0f, now + units)));
    writeStores(data, one);
  }

  public static void payIncome(String rowId, String name, float credits) {
    if (!(credits > 0f)) {
      return;
    }
    MonthlyReport report = SharedData.getData().getCurrentReport();
    MonthlyReport.FDNode row = report.getNode(incomeParent(report), rowId);
    row.name = name;
    row.custom = rowId;
    row.icon = icon("nomad_credits");
    row.income += credits;
  }

  public static void addToStores(NomadFleetData data, Map<String, Float> goods, TickSheet sheet,
      CampaignFleetAPI fleet) {
    if (goods == null || goods.isEmpty() || sheet == null) {
      return;
    }
    CampaignFleetAPI carrier = carrier(fleet);
    CargoAPI hold = sheet.s.flagsAct() && carrier != null && carrier.isPlayerFleet()
        ? carrier.getCargo() : null;
    float cargoRoom = hold == null ? 0f : hold.getMaxCapacity() - hold.getSpaceUsed();
    float fuelRoom = hold == null ? 0f : hold.getMaxFuel() - hold.getFuel();
    CargoAPI stores = data.getFlotillaCargo();
    Map<String, Float> stock = new LinkedHashMap<String, Float>();
    Map<String, Float> out = new LinkedHashMap<String, Float>();
    for (Map.Entry<String, Float> e : goods.entrySet()) {
      String good = e.getKey();
      if (e.getValue() == null || !(e.getValue().floatValue() > 0f)
          || !Commod.STORED.contains(good)) {
        continue;
      }
      boolean fuel = Commod.FUEL.equals(good);
      TickSheet.Store store = sheet.stores.get(good);
      float held = stores.getCommodityQuantity(good) + data.getStorageRemainder(good);
      // The rest goes to cargo under Output to cargo, or under Keep in cargo up to its amount.
      StoreFlags.Cargo rule = StoreFlags.cargo(sheet.s.flags(good));
      float room = fuel ? fuelRoom : cargoRoom;
      if (rule == StoreFlags.Cargo.KEEP && hold != null) {
        room = Math.min(room, Math.max(0f, data.getCargoKeep(good)
            - hold.getCommodityQuantity(good)));
      }
      float[] placed = ShellRules.place(e.getValue().floatValue(), held,
          store == null ? 0f : store.target, hold != null && rule != StoreFlags.Cargo.NONE, room);
      if (placed[0] > 0f) {
        stock.put(good, Float.valueOf(held + placed[0]));
      }
      if (placed[1] > 0f) {
        out.put(good, Float.valueOf(placed[1]));
        if (fuel) {
          fuelRoom -= placed[1];
        } else {
          cargoRoom -= placed[1];
        }
      }
    }
    if (!out.isEmpty()) {
      moveCargo(hold, out);
      data.addMonthMoves(out, null, null, null);
    }
    if (!stock.isEmpty()) {
      writeStores(data, stock);
      data.markChanged();
    }
  }

  static String workName(String workId, WorkCatalog catalog) {
    return nomad.ui.NomadFlotillaView.workName(catalog, workId);
  }

  static String icon(String key) {
    try {
      return Global.getSettings().getSpriteName("icons", key);
    } catch (RuntimeException e) {
      return null;
    }
  }

  private static String goodName(String good) {
    try {
      return Global.getSettings().getCommoditySpec(good).getName();
    } catch (RuntimeException e) {
      return good.replace('_', ' ');
    }
  }

  private static String goodIcon(String good) {
    try {
      return Global.getSettings().getCommoditySpec(good).getIconName();
    } catch (RuntimeException e) {
      return null;
    }
  }

  public static TickSheet economyTick(NomadFleetData data) {
    CampaignFleetAPI fleet = flotillaFleet();
    data.setPaused(fleet == null);
    data.setDetached(fleet != null && !fleet.isPlayerFleet());
    if (fleet != null && fleet.getContainingLocation() != null) {
      data.setLastFlagshipLoc(new Vector2f(fleet.getLocation()));
    }
    long now = Global.getSector().getClock().getTimestamp();

    boolean seated = false;
    if (data.isFoundersPending() && fleet != null) {
      seated = seatFounders(data, foundingBerths(data, fleet));
    }
    if (data.isFoundingStoresSeeded()) {
      NomadCqFurnishing.markFounded();
    }
    // The round (#22): the ships tick first, drawing from and handing over to the stockpile,
    // then the Flotilla with their output arriving.
    List<NomadColonies.Aboard> ships = NomadColonies.forRound(data);
    FleetRound round = FleetRound.run(snapshot(data, fleet, seated ? 0f : elapsedDays(data)),
        NomadColonies.states(ships), catalog(), rules(), NomadEcon.constants());
    NomadColonies.applyRound(data, ships, round.ships);
    apply(data, round.flotilla, fleet);
    data.setLastTickTimestamp(now);
    return round.flotilla;
  }

  // At founding: each amount at least the founding amount (the Hearth start may have set more),
  // and a new game's orders for every good.
  public static void openStores(NomadFleetData data) {
    Map<String, Float> targets = GlueRules.foundingTargets(NomadEcon.constants().foundingStoreTarget);
    for (Map.Entry<String, Float> e : targets.entrySet()) {
      data.setStoreTarget(e.getKey(),
          Math.max(data.getStoreTarget(e.getKey()), e.getValue().floatValue()));
    }
    for (String good : Commod.STORED) {
      data.setStoreFlags(good, GlueRules.foundingFlags(good));
      data.setCargoKeep(good, 0f);
    }
    data.setGoodsModel(1);
  }

  public static boolean seatFoundersNow(NomadFleetData data) {
    if (data == null || !data.isFounded() || !data.isFoundersPending()) {
      return false;
    }
    CampaignFleetAPI fleet = flotillaFleet();
    if (fleet == null || Global.getSector() == null) {
      return false;
    }
    if (!seatFounders(data, foundingBerths(data, fleet))) {
      return false;
    }
    data.setLastTickTimestamp(Global.getSector().getClock().getTimestamp());
    data.markChanged();
    return true;
  }

  // Housing the founders can take: the Flotilla's own, plus what centralised ships lend while
  // the Flotilla sails in the player's fleet.
  private static float foundingBerths(NomadFleetData data, CampaignFleetAPI fleet) {
    float berths = NomadCapacityUtil.forFlotilla(data, fleet).berths;
    if (fleet.isPlayerFleet()) {
      berths += NomadColonies.lent(data, fleet).berths;
    }
    return berths;
  }

  public static boolean seatFounders(NomadFleetData data, float berths) {
    if (!GlueRules.foundersDue(data.getFoundersOwedTs(), berths)) {
      return false;
    }
    float arriving = GlueRules.founders(data.getResidents(), berths,
        NomadSettings.getFloat("nomad_founding_residents", 25f),
        NomadSettings.getFloat("nomad_founding_berth_frac", 1.0f));
    data.setResidents(data.getResidents() + arriving);
    data.foundersAboard();
    data.setFoundingStoresSeeded(true);
    int count = Math.round(arriving);
    if (count > 0) {
      NomadHistory.add(data, count == 1 ? NomadStrings.get("nomad_history", "hist_founders_one")
          : NomadStrings.get("nomad_history", "hist_founders_many", Integer.valueOf(count)));
    }
    return true;
  }

  public static float elapsedDays(NomadFleetData data) {
    CampaignClockAPI clock = Global.getSector().getClock();
    long last = data.getLastTickTimestamp();
    return GlueRules.elapsedDays(last == 0L, last == 0L ? 0f : clock.getElapsedDaysSince(last),
        ticksPerMonth());
  }

  public static Map<String, Float> fillFromCargo(NomadFleetData data, CampaignFleetAPI fleet) {
    FlotillaState s = snapshot(data, fleet, 0f);
    Map<String, Float> moved = new LinkedHashMap<String, Float>();
    CampaignFleetAPI carrier = carrier(fleet);
    if (!s.flagsAct() || carrier == null) {
      return moved;
    }
    Map<String, Float> stock = new LinkedHashMap<String, Float>(s.stock);
    Map<String, Float> take = new LinkedHashMap<String, Float>();
    for (Map.Entry<String, Float> e : Stores.fill(s, catalog(), rules(), NomadEcon.constants())
        .entrySet()) {
      float units = e.getValue() == null ? 0f
          : Math.min(e.getValue().floatValue(), s.cargoSpare(e.getKey()));
      if (units > GlueRules.EPS && Commod.STORED.contains(e.getKey())) {
        moved.put(e.getKey(), Float.valueOf(units));
        take.put(e.getKey(), Float.valueOf(-units));
        stock.put(e.getKey(), Float.valueOf(s.stock(e.getKey()) + units));
      }
    }
    if (!moved.isEmpty()) {
      moveCargo(carrier.getCargo(), take);
      writeStores(data, stock);
      data.addMonthMoves(null, moved, null, null);
      data.markChanged();
    }
    return moved;
  }

  // Move now (#22): one good's cargo orders once, now, as the next tick would (Take from cargo,
  // then the cargo choice). Returns the units moved: above 0 went to cargo, below 0 came from it.
  // Nothing while the Flotilla is detached or paused.
  public static float moveNow(NomadFleetData data, String good) {
    CampaignFleetAPI carrier = carrier(null);
    if (data == null || carrier == null || !Commod.STORED.contains(good)) {
      return 0f;
    }
    FlotillaState s = snapshot(data, carrier, 0f);
    if (!s.flagsAct()) {
      return 0f;
    }
    float units = Stores.moveNow(s, good, catalog(), rules(), NomadEcon.constants());
    if (Math.abs(units) <= GlueRules.EPS) {
      return 0f;
    }
    Map<String, Float> moved = new LinkedHashMap<String, Float>();
    moved.put(good, Float.valueOf(Math.abs(units)));
    Map<String, Float> net = new LinkedHashMap<String, Float>();
    net.put(good, Float.valueOf(units));
    Map<String, Float> stock = new LinkedHashMap<String, Float>();
    stock.put(good, Float.valueOf(Math.max(0f, s.stock(good) - units)));
    moveCargo(carrier.getCargo(), net);
    writeStores(data, stock);
    data.addMonthMoves(units > 0f ? moved : null, units < 0f ? moved : null, null, null);
    data.markChanged();
    return units;
  }

  public static void charge(float credits) {
    CampaignFleetAPI player = Global.getSector().getPlayerFleet();
    if (player == null || credits == 0f) {
      return;
    }
    if (credits > 0f) {
      player.getCargo().getCredits().subtract(credits);
    } else {
      player.getCargo().getCredits().add(-credits);
    }
  }
}
