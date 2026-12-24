package nomad.campaign;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CampaignClockAPI;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.CargoAPI;
import com.fs.starfarer.api.combat.ShipAPI.HullSize;
import com.fs.starfarer.api.combat.ShipHullSpecAPI;
import com.fs.starfarer.api.combat.ShipVariantAPI;
import com.fs.starfarer.api.fleet.FleetMemberAPI;
import com.fs.starfarer.api.fleet.FleetMemberType;
import com.fs.starfarer.api.loading.VariantSource;

import nomad.NomadStrings;
import nomad.campaign.econ.Commod;
import nomad.campaign.econ.EconConstants;
import nomad.campaign.econ.NomadCapacity;
import nomad.campaign.econ.ShellRules;
import nomad.campaign.econ.model.Brokerage;
import nomad.campaign.econ.model.Capacity;
import nomad.campaign.econ.model.FlotillaState;
import nomad.campaign.econ.model.FlotillaTick;
import nomad.campaign.econ.model.GlueRules;
import nomad.campaign.econ.model.Marines;
import nomad.campaign.econ.model.Residents;
import nomad.campaign.econ.model.Rules;
import nomad.campaign.econ.model.Stores;
import nomad.campaign.econ.model.TickSheet;
import nomad.campaign.econ.model.Upkeep;
import nomad.campaign.econ.model.WorkCatalog;
import nomad.campaign.econ.model.WorkDef;
import nomad.campaign.econ.model.WorkState;
import nomad.campaign.econ.model.Works;
import nomad.campaign.works.WorkCatalogTable;
import nomad.data.NomadColony;
import nomad.data.NomadFleetData;

// Centralised ships: a capital with room enough becomes a colony of its own, like a planet in
// Stellaris. The hidden hullmod nomad_centralised marks the ship; its colony (NomadColony: pops,
// working stock, Works) is kept in NomadFleetData by fleet member id. A colony runs the
// Flotilla's own tick (FlotillaTick) over a FlotillaState made from it, so upkeep, staffing and
// production work exactly as for the Flotilla. Since the commodities rework (#22) it keeps only
// its working stock aboard: it draws that from the fleet's stockpile and hands over what it
// makes (FleetRound), or trades with your cargo while the stockpile is out of reach. It ticks
// only while its ship is in the player's fleet, before the Flotilla's tick, whether the Flotilla
// is paused or detached or not.
// Supercapitals (#44, the arkship) are colonies of the same kind with no choice in it: the colony
// opens by itself, never closes, and its Space and Housing are fixed for the hull. They carry no
// nomad_centralised, so they keep all of their cargo and crew quarters.
public final class NomadColonies {

  private NomadColonies() {
  }

  public static final String HULLMOD_ID = NomadManager.CENTRALISED_HULLMOD_ID;
  // Cargo + max crew a capital needs, from its base hull and its own hullmods only.
  public static final float ELIGIBLE_AT = 2000f;

  private static final String INCOME_ROW_PREFIX = "node_id_nomad_colony_";
  private static final String UPKEEP_ROW_PREFIX = "node_id_nomad_colony_upkeep_";
  // Hullmods left out of the eligibility figure: Nomad's own capacity changes.
  private static final String[] OWN_IDS = { NomadManager.FLAGSHIP_HULLMOD_ID,
      NomadManager.MEMBER_HULLMOD_ID, HULLMOD_ID };

  private static boolean warnedFigure;

  // ---------- which ships

  // Centralised-industry slots a ship has: a supercapital's are its hull's own, every other
  // centralised ship has one.
  public static int industrySlots(FleetMemberAPI m) {
    return NomadCapacityUtil.industrySlots(m.getVariant(), repaired(m));
  }

  public static boolean isCentralised(FleetMemberAPI m) {
    return m != null && NomadCapacityUtil.isCentralised(m.getVariant());
  }

  public static boolean isSupercapital(FleetMemberAPI m) {
    return m != null && NomadCapacityUtil.isSupercapital(m.getVariant());
  }

  // The ark as it is found (#50): less Space, Housing and industry slots until its last d-mod is
  // repaired. That is kept with its colony, so d-mods it gets later take nothing away.
  public static boolean isWreck(FleetMemberAPI m) {
    return NomadCapacityUtil.isWreck(m.getVariant()) && !repaired(m);
  }

  private static boolean repaired(FleetMemberAPI m) {
    NomadFleetData data = NomadFleetData.getOrNull();
    NomadColony c = data == null ? null : data.getColony(m.getId());
    return c != null && c.isRepaired();
  }

  public static boolean isCapital(FleetMemberAPI m) {
    ShipHullSpecAPI spec = m == null ? null : m.getHullSpec();
    return spec != null && spec.getHullSize() == HullSize.CAPITAL_SHIP && !m.isFighterWing();
  }

  // Cargo + max crew of the base hull with the ship's own hullmods: the eligibility figure.
  public static float figure(FleetMemberAPI m) {
    float[] f = figures(m);
    return f[0] + f[1];
  }

  // A centralised ship's colony gets all of it: Space = cargo, Housing = max crew, by figures().
  // A supercapital's has its hull's own.
  public static NomadCapacity.Capacity ownCapacity(FleetMemberAPI m) {
    NomadCapacity.Capacity fixed = NomadCapacityUtil.supercapital(m.getVariant(), repaired(m));
    if (fixed != null) {
      return fixed;
    }
    float[] f = figures(m);
    return new NomadCapacity.Capacity(f[0], f[1]);
  }

  // {cargo, max crew} of the base hull with the ship's own hullmods, read off a fresh fleet
  // member with no fleet and no commander: no skills, no fleet-wide bonuses, and neither the
  // Nomad hullmods nor nomad_centralised's own cut.
  public static float[] figures(FleetMemberAPI m) {
    ShipHullSpecAPI spec = m.getHullSpec();
    float[] base = spec == null ? new float[] {0f, 0f}
        : new float[] {spec.getCargo(), spec.getMaxCrew()};
    try {
      ShipVariantAPI v = m.getVariant().clone();
      for (String id : OWN_IDS) {
        v.removePermaMod(id);
        v.removeMod(id);
      }
      FleetMemberAPI fresh = Global.getFactory().createFleetMember(FleetMemberType.SHIP, v);
      try {
        fresh.updateStats();
      } catch (RuntimeException e) {
        warnFigure(e);
      }
      return new float[] {fresh.getCargoCapacity(), fresh.getMaxCrew()};
    } catch (RuntimeException e) {
      warnFigure(e);
      return base;
    }
  }

  private static void warnFigure(RuntimeException e) {
    if (!warnedFigure) {
      warnedFigure = true;
      Global.getLogger(NomadColonies.class).warn("Nomad Flotilla: reading a ship's cargo and crew"
          + " with its own hullmods failed (" + e + "); its figure may leave the hullmods out", e);
    }
  }

  public static boolean eligible(FleetMemberAPI m) {
    return isCapital(m) && !isSupercapital(m) && figure(m) + 1e-3f >= ELIGIBLE_AT;
  }

  // The Centralised tab's list: eligible capitals in the player's fleet, and any already
  // centralised.
  public static List<FleetMemberAPI> listed(CampaignFleetAPI fleet) {
    List<FleetMemberAPI> out = new ArrayList<FleetMemberAPI>();
    if (fleet == null || fleet.getFleetData() == null) {
      return out;
    }
    for (FleetMemberAPI m : fleet.getFleetData().getMembersListCopy()) {
      if (isCentralised(m) || eligible(m)) {
        out.add(m);
      }
    }
    return out;
  }

  // The Supercapital tab's list.
  public static List<FleetMemberAPI> supercapitals(CampaignFleetAPI fleet) {
    List<FleetMemberAPI> out = new ArrayList<FleetMemberAPI>();
    if (fleet == null || fleet.getFleetData() == null) {
      return out;
    }
    for (FleetMemberAPI m : fleet.getFleetData().getMembersListCopy()) {
      if (isSupercapital(m)) {
        out.add(m);
      }
    }
    return out;
  }

  public static FleetMemberAPI member(CampaignFleetAPI fleet, String memberId) {
    if (fleet == null || fleet.getFleetData() == null || memberId == null) {
      return null;
    }
    for (FleetMemberAPI m : fleet.getFleetData().getMembersListCopy()) {
      if (memberId.equals(m.getId())) {
        return m;
      }
    }
    return null;
  }

  public static CampaignFleetAPI playerFleet() {
    return Global.getSector() == null ? null : Global.getSector().getPlayerFleet();
  }

  // A colony that holds a unique Work (the Hearth's Heart of the Fleet) can't be switched off.
  public static boolean locked(NomadColony c) {
    if (c == null) {
      return false;
    }
    WorkCatalog catalog = NomadModel.catalog();
    for (WorkState w : c.getWorks()) {
      WorkDef def = catalog.work(w.id);
      if (def != null && def.isUnique()) {
        return true;
      }
    }
    return false;
  }

  // ---------- the model

  public static FlotillaState snapshot(NomadColony c, FleetMemberAPI m, CampaignFleetAPI fleet,
      float elapsedDays) {
    WorkCatalog catalog = NomadModel.catalog();
    EconConstants shared = NomadEcon.constants();
    NomadFleetData data = NomadFleetData.getOrNull();
    FlotillaState s = new FlotillaState();
    s.ship = true;
    s.residents = c.getPops();
    s.normalOrStory = NomadSettings.isNormalOrStory();
    s.storyDifficulty = NomadSettings.isStoryDifficulty();
    s.priorTier = Upkeep.Tier.of(c.getLastUpkeepTier());
    s.migrantsOff = true;
    s.elapsedDays = elapsedDays;
    s.ticksPerMonth = NomadModel.ticksPerMonth();
    NomadCapacity.Capacity cap = ownCapacity(m);
    s.space = cap.space;
    s.berths = cap.berths;
    s.industrySlots = industrySlots(m);
    s.researchTier = nomad.crossmod.aotd.AotdResearch.currentTier();
    for (WorkState w : GlueRules.defined(c.getWorks(), catalog)) {
      s.works.add(w.copy());
    }
    if (data != null) {
      s.fleetItems.addAll(data.getInstalledItems());
    }
    // No targets: a ship keeps its minimums. The fleet's orders apply: Hand out, and in cargo
    // mode Take from cargo and the cargo choice.
    for (String good : Commod.STORED) {
      s.stock.put(good, Float.valueOf(c.stock(good)));
      if (data != null) {
        s.flags.put(good, Integer.valueOf(data.getStoreFlags(good)));
        s.keep.put(good, Float.valueOf(data.getCargoKeep(good)));
      }
      if (fleet != null && fleet.getCargo() != null) {
        s.cargoSpare.put(good, Float.valueOf(NomadModel.cargoSpare(fleet, good)));
        s.cargoHeld.put(good, Float.valueOf(fleet.getCargo().getCommodityQuantity(good)));
      }
    }
    if (fleet != null && fleet.getCargo() != null) {
      CargoAPI hold = fleet.getCargo();
      s.cargoRoom = hold.getMaxCapacity() - hold.getSpaceUsed();
      s.fuelRoom = hold.getMaxFuel() - hold.getFuel();
      s.fleetMarines = hold.getMarines();
      s.fleetCrewRoom = hold.getFreeCrewSpace();
    }
    s.priorCargoFull = c.isLastCargoFull();
    s.priorFuelFull = c.isLastFuelFull();
    // Work prerequisites hold on a ship as on the Flotilla, judged by the ship's own Works and pops.
    if (fleet != null) {
      s.prereqs.addAll(nomad.campaign.works.WorkPrereqChecks.readings(s.items, fleet,
          c.getWorks(), c.getPops()));
    }
    // The Flotilla's mining cache: same fleet and system, and the one the survey listener marks.
    // A ship's Marine Barracks trains toward the fleet's one marine target, as the Flotilla's does.
    s.marinesTarget = data == null ? Float.NaN : data.getMarinesTarget();
    s.marinesPending = c.getMarinesPending();
    s.site = NomadMiningResolver.site(data == null ? null : data.getMiningCache(), fleet,
        s.work(Works.MINING_RIG), catalog.forState(s), shared.basePrice, NomadModel.rules());
    s.deposits = NomadMiningResolver.system(data == null ? null : data.getMiningCache(), fleet);
    ShipIndustries.trade(s, fleet);
    LocalMarkets.buyers(s, fleet);
    if (data != null && !data.isDetached()) {
      NomadModel.foundryWants(data, s);
      if (nomad.ui.NomadAutoforge.domainPartsWorkshopOn(data)) {
        s.foundryPointsNeedBench = 0f;
      }
    }
    return s;
  }

  // What the centralised ships in the fleet lend the Flotilla.
  public static final class Lent {
    // Free pops (those not working the ship's own Works), free Space, and free Housing (Housing
    // past the ship's own pops).
    public float pops;
    public float space;
    public float berths;
    // The ships' working stock, which the stockpile keeps for them (its minimum), and the units
    // a month their running Brokerages and Grand Exchanges sell for the Flotilla.
    public final Map<String, Float> need = new LinkedHashMap<String, Float>();
    public float saleUnits;
    public float saleOverPrice;
  }

  // Read from each ship's preview, before the Flotilla's tick; the ship's own Works and pops
  // always come first. Called only while the Flotilla sails with the player.
  public static Lent lent(NomadFleetData data, CampaignFleetAPI fleet) {
    Lent out = new Lent();
    if (data == null || fleet == null || fleet.getFleetData() == null
        || data.getColonies().isEmpty()) {
      return out;
    }
    WorkCatalog catalog = NomadModel.catalog();
    Rules k = NomadModel.rules();
    EconConstants shared = NomadEcon.constants();
    for (NomadColony c : data.getColonies().values()) {
      FleetMemberAPI m = member(fleet, c.getMemberId());
      if (m == null) {
        continue;
      }
      FlotillaState s = reach(snapshot(c, m, fleet, 0f), data);
      TickSheet t = FlotillaTick.preview(s.copy(), catalog, k, shared);
      float lentPops = Math.max(0f, t.residents - t.working);
      out.pops += lentPops;
      out.space += t.spaceFree();
      out.berths += Math.max(0f, t.berths - t.residents);
      s.lentOut = lentPops;
      for (Map.Entry<String, Float> e : Stores.minTargets(s, catalog, k, shared).entrySet()) {
        if (e.getValue().floatValue() > 0f) {
          Float had = out.need.get(e.getKey());
          out.need.put(e.getKey(),
              Float.valueOf((had == null ? 0f : had.floatValue()) + e.getValue().floatValue()));
        }
      }
      out.saleUnits += Brokerage.ownUnits(t);
      out.saleOverPrice += Brokerage.ownOverPrice(t);
    }
    return out;
  }

  // A ship's preview draws from the stockpile while the Flotilla sails with you; otherwise it
  // is in cargo mode.
  private static FlotillaState reach(FlotillaState s, NomadFleetData data) {
    s.toStockpile = data != null && flotillaWithPlayer();
    if (s.toStockpile) {
      CargoAPI stockpile = data.getFlotillaCargo();
      for (String good : Commod.STORED) {
        s.supply.put(good, Float.valueOf(
            stockpile.getCommodityQuantity(good) + data.getStorageRemainder(good)));
      }
    }
    return s;
  }

  // While the Flotilla sails with the player, a ship lends it its free pops and the Flotilla
  // pays their upkeep, so the ship's own upkeep leaves them out.
  private static FlotillaState lending(FlotillaState s) {
    if (flotillaWithPlayer()) {
      TickSheet p = FlotillaTick.preview(s.copy(), NomadModel.catalog(), NomadModel.rules(),
          NomadEcon.constants());
      s.lentOut = Math.max(0f, p.residents - p.working);
    }
    return s;
  }

  public static TickSheet preview(NomadColony c, FleetMemberAPI m) {
    return preview(c, m, null);
  }

  // A ship's preview, given the goods the Flotilla's preview reads as shut (FleetRound.shut), so
  // its lines stop as they would in the tick. Its lending is read without them, as lent() and the
  // tick read it.
  public static TickSheet preview(NomadColony c, FleetMemberAPI m,
      Map<String, Stores.Outlet> shut) {
    CampaignFleetAPI fleet = playerFleet();
    FlotillaState s = lending(reach(snapshot(c, m, fleet, 0f), NomadFleetData.getOrNull()));
    if (shut != null && s.toStockpile) {
      s.shut.putAll(shut);
    }
    return FlotillaTick.preview(s, NomadModel.catalog(), NomadModel.rules(),
        NomadEcon.constants());
  }

  // A ship that ticks in this round: its colony, its fleet member and its state.
  public static final class Aboard {
    public final NomadColony colony;
    public final FleetMemberAPI member;
    public final FlotillaState state;

    Aboard(NomadColony colony, FleetMemberAPI member, FlotillaState state) {
      this.colony = colony;
      this.member = member;
      this.state = state;
    }
  }

  // Called from the economy tick, before the round: the hullmod marks, and the state of each
  // centralised ship in the player's fleet, in colony order. FleetRound sets where it draws.
  public static List<Aboard> forRound(NomadFleetData data) {
    List<Aboard> out = new ArrayList<Aboard>();
    CampaignFleetAPI fleet = playerFleet();
    if (data == null || fleet == null || fleet.getFleetData() == null) {
      return out;
    }
    keepSupercapitals(data);
    keepMarks(data, fleet);
    for (NomadColony c : new ArrayList<NomadColony>(data.getColonies().values())) {
      FleetMemberAPI m = member(fleet, c.getMemberId());
      if (m == null) {
        continue;
      }
      c.setShipName(m.getShipName());
      out.add(new Aboard(c, m, lending(reach(snapshot(c, m, fleet, elapsedDays(c)), data))));
    }
    return out;
  }

  public static List<FlotillaState> states(List<Aboard> ships) {
    List<FlotillaState> out = new ArrayList<FlotillaState>();
    for (Aboard a : ships) {
      out.add(a.state);
    }
    return out;
  }

  // After the round: each ship's sheet, in the order of forRound.
  public static void applyRound(NomadFleetData data, List<Aboard> ships, List<TickSheet> sheets) {
    if (ships.isEmpty()) {
      return;
    }
    CampaignFleetAPI fleet = playerFleet();
    long now = Global.getSector().getClock().getTimestamp();
    for (int i = 0; i < ships.size() && i < sheets.size(); i++) {
      Aboard a = ships.get(i);
      apply(data, a.colony, sheets.get(i), fleet);
      a.colony.setLastTickTimestamp(now);
    }
    data.markChanged();
  }

  private static float elapsedDays(NomadColony c) {
    CampaignClockAPI clock = Global.getSector().getClock();
    long last = c.getLastTickTimestamp();
    return GlueRules.elapsedDays(last == 0L, last == 0L ? 0f : clock.getElapsedDaysSince(last),
        NomadModel.ticksPerMonth());
  }

  // The stockpile's side (what the ship drew, what it handed over) is in the Flotilla's sheet.
  // Cargo moves here are a ship's own: cargo mode draws and hand-overs, and Space spill.
  private static void apply(NomadFleetData data, NomadColony c, TickSheet sheet,
      CampaignFleetAPI fleet) {
    c.setPops(sheet.residents);
    c.setWorks(ShellRules.withDormant(sheet.works,
        ShellRules.dormant(c.getWorks(), sheet.catalog, WorkCatalogTable.named())));
    c.setStock(sheet.stock);
    c.setLastUpkeepTier(sheet.upkeep.tier.key);
    c.setLastHoldFull(sheet.cargoFull, sheet.fuelFull);
    NomadModel.payColonists(sheet);
    NomadModel.moveCargo(fleet.getCargo(), GlueRules.cargoNet(sheet));
    data.addMonthMoves(sheet.toCargo, sheet.fromCargo, sheet.sold, sheet.cargoSold);
    data.addFoundryPoints(sheet.foundryPoints);
    ShipIndustries.survey(c, sheet, fleet);
    for (Map.Entry<String, Float> e : GlueRules.creditUpkeep(sheet).entrySet()) {
      NomadModel.payUpkeep(UPKEEP_ROW_PREFIX + c.getMemberId() + "_" + e.getKey(),
          NomadStrings.get("nomad_central", "ct_income_row", c.getShipName(),
              NomadModel.workName(e.getKey(), sheet.catalog)),
          e.getValue().floatValue());
    }
    int marines = Marines.finished(c.getMarinesPending(), sheet.marinesMade);
    c.setMarinesPending(Marines.stillTraining(c.getMarinesPending(), sheet.marinesMade));
    if (marines > 0) {
      fleet.getCargo().addMarines(marines);
    }
    if (!(sheet.credits > 0f)) {
      return;
    }
    for (Map.Entry<String, Float> e : GlueRules
        .creditRows(sheet, Collections.<String, Float>emptyMap()).entrySet()) {
      NomadModel.payIncome(INCOME_ROW_PREFIX + c.getMemberId() + "_" + e.getKey(),
          NomadStrings.get("nomad_central", "ct_income_row", c.getShipName(),
              NomadModel.workName(e.getKey(), sheet.catalog)),
          e.getValue().floatValue());
    }
  }

  // The hullmod follows the colony: a ship in the fleet with a colony and no hullmod gets it
  // back, a ship with the hullmod and no colony (its colony was dropped) loses it.
  private static void keepMarks(NomadFleetData data, CampaignFleetAPI fleet) {
    for (FleetMemberAPI m : fleet.getFleetData().getMembersListCopy()) {
      boolean marked = isCentralised(m);
      boolean colony = data.getColony(m.getId()) != null && !isSupercapital(m);
      if (marked != colony) {
        setMark(m, colony);
      }
    }
  }

  // Every supercapital in the player's fleet has its colony. One that was centralised before it
  // counted as a supercapital keeps that colony and loses the mark. Called on load, before each
  // round and when the Flotilla screen is drawn. Not before the Flotilla is founded: HearthGrant
  // opens the Hearth's colony itself, with its Works.
  public static void keepSupercapitals(NomadFleetData data) {
    if (data == null || !data.isFounded()) {
      return;
    }
    for (FleetMemberAPI m : supercapitals(playerFleet())) {
      NomadColony c = data.getColony(m.getId());
      boolean found = c == null;
      if (found) {
        c = open(data, m);
        NomadHistory.add(data, NomadStrings.get("nomad_central", "ct_hist_super",
            m.getShipName()));
      } else if (isCentralised(m)) {
        setMark(m, false);
      }
      if (!c.isRepaired() && !NomadCapacityUtil.isWreck(m.getVariant())) {
        c.setRepaired();
        if (!found && NomadCapacityUtil.startsAsWreck(m.getVariant())) {
          NomadHistory.add(data, NomadStrings.get("nomad_central", "ct_hist_repaired",
              m.getShipName()));
          data.markChanged();
        }
      }
    }
  }

  // Once a month: a colony, or Works carried, whose ship no longer exists anywhere is dropped.
  public static void monthEnd(NomadFleetData data) {
    if (data == null || (data.getColonies().isEmpty() && data.getCarriedWorks().isEmpty())) {
      return;
    }
    Set<String> live = null;
    for (String memberId : new ArrayList<String>(data.getCarriedWorks().keySet())) {
      if (member(playerFleet(), memberId) != null) {
        continue;
      }
      if (live == null) {
        live = NomadDedicationHeal.liveMemberIds();
      }
      if (!live.contains(memberId)) {
        data.getCarriedWorks().remove(memberId);
        data.markChanged();
      }
    }
    for (NomadColony c : new ArrayList<NomadColony>(data.getColonies().values())) {
      if (member(playerFleet(), c.getMemberId()) != null) {
        continue;
      }
      if (live == null) {
        live = NomadDedicationHeal.liveMemberIds();
      }
      if (!live.contains(c.getMemberId())) {
        data.getColonies().remove(c.getMemberId());
        NomadHistory.add(data, NomadStrings.get("nomad_central", "ct_hist_gone",
            String.valueOf(c.getShipName()), pops(c.getPops())));
        data.markChanged();
      }
    }
  }

  // ---------- switching on and off

  static void setMark(FleetMemberAPI m, boolean on) {
    ShipVariantAPI v = m.getVariant();
    if (v == null || v.hasHullMod(HULLMOD_ID) == on) {
      return;
    }
    if (v.isStockVariant() || v.getSource() != VariantSource.REFIT) {
      v = v.clone();
      v.setSource(VariantSource.REFIT);
    }
    if (on) {
      v.addPermaMod(HULLMOD_ID, false);
    } else {
      v.removePermaMod(HULLMOD_ID);
      v.removeMod(HULLMOD_ID);
    }
    m.setVariant(v, false, true);
    m.updateStats();
    CampaignFleetAPI fleet = playerFleet();
    if (fleet != null && fleet.getFleetData() != null) {
      fleet.getFleetData().setSyncNeeded();
      fleet.getFleetData().syncIfNeeded();
      fleet.forceSync();
    }
  }

  // Opens a colony for the ship, with the Works the ship carries, and marks the ship unless it is
  // a supercapital. No pops move.
  public static NomadColony open(NomadFleetData data, FleetMemberAPI m) {
    NomadColony c = data.getColony(m.getId());
    if (c == null) {
      c = new NomadColony(m.getId(), m.getShipName());
      c.setLastTickTimestamp(Global.getSector().getClock().getTimestamp());
      data.getColonies().put(m.getId(), c);
      List<WorkState> carried = data.getCarriedWorks().remove(m.getId());
      if (carried != null) {
        for (WorkState w : carried) {
          WorkState back = w.copy();
          back.order = c.nextWorkOrder();
          c.getWorks().add(back);
        }
      }
    }
    setMark(m, !isSupercapital(m));
    data.markChanged();
    return c;
  }

  // The player switches centralisation on. The pops the Flotilla can no longer house once the
  // ship's capacity leaves it move aboard, as many as the ship's Housing takes.
  public static NomadColony enable(NomadFleetData data, FleetMemberAPI m) {
    if (data == null || m == null || data.getColony(m.getId()) != null || !eligible(m)) {
      return null;
    }
    NomadColony c = open(data, m);
    if (flotillaWithPlayer()) {
      TickSheet flotilla = NomadModel.preview(data, playerFleet());
      float over = flotilla.residents - flotilla.berths;
      float moved = Math.min(over, roomAboard(c, m));
      if (moved > 0f) {
        c.setPops(c.getPops() + moved);
        data.movePops(data.getResidents() - moved);
      }
    }
    NomadHistory.add(data, NomadStrings.get("nomad_central", "ct_hist_enabled",
        m.getShipName(), pops(c.getPops())));
    return c;
  }

  public static final class Release {

    public final float popsBack;
    public final float popsLeave;
    // The Flotilla Space the Works staying aboard will hold (0 if the ship gives none).
    public final float space;
    public final List<String> works = new ArrayList<String>();

    Release(float popsBack, float popsLeave, float space) {
      this.popsBack = popsBack;
      this.popsLeave = popsLeave;
      this.space = space;
    }
  }

  // The Space the Works a ship carries hold.
  public static float carriedSpace(String memberId) {
    NomadFleetData data = NomadFleetData.getOrNull();
    List<WorkState> carried = data == null ? null : data.getCarried(memberId);
    if (carried == null || carried.isEmpty()) {
      return 0f;
    }
    float held = 0f;
    WorkCatalog catalog = NomadModel.catalog();
    for (WorkState w : carried) {
      held += Capacity.spaceHeld(w, catalog);
    }
    return held;
  }

  // What switching centralisation off does: how many pops the Flotilla takes back (its free
  // Housing once the ship's capacity returns to it), how many leave, and which Works stay aboard,
  // hidden, holding Flotilla Space until the ship is centralised again.
  public static Release release(NomadFleetData data, NomadColony c, FleetMemberAPI m) {
    float pops = c.getPops();
    float back = 0f;
    if (flotillaWithPlayer()) {
      FlotillaState s = NomadModel.snapshot(data, playerFleet(), 0f);
      s.berths += returnedBerths(m);
      TickSheet after = FlotillaTick.preview(s, NomadModel.catalog(), NomadModel.rules(),
          NomadEcon.constants());
      back = Math.max(0f, Math.min(pops, after.berths - after.residents));
    }
    WorkCatalog catalog = NomadModel.catalog();
    float held = 0f;
    List<String> kept = new ArrayList<String>();
    for (WorkState w : c.getWorks()) {
      held += Capacity.spaceHeld(w, catalog);
      String name = NomadModel.workName(w.id, catalog);
      kept.add(w.isBuilt() ? NomadStrings.get("nomad_central", "ct_work_sized", name,
          String.valueOf(w.size)) : name);
    }
    Release r = new Release(back, Math.max(0f, pops - back), carriesNomadMod(m) ? held : 0f);
    r.works.addAll(kept);
    return r;
  }

  public static void disable(NomadFleetData data, FleetMemberAPI m) {
    NomadColony c = data == null || m == null ? null : data.getColony(m.getId());
    if (c == null || locked(c)) {
      return;
    }
    data.getColonies().remove(m.getId());
    // The ship keeps its Works, hidden, until it is centralised again.
    if (!c.getWorks().isEmpty()) {
      List<WorkState> keep = new ArrayList<WorkState>();
      for (WorkState w : c.getWorks()) {
        keep.add(w.copy());
      }
      data.getCarriedWorks().put(m.getId(), keep);
    }
    setMark(m, false);
    // With the ship's capacity back in the Flotilla, its free Housing is read, not forecast.
    float back = flotillaWithPlayer() ? Math.min(c.getPops(), flotillaRoom(data)) : 0f;
    float leave = Math.max(0f, c.getPops() - back);
    data.movePops(data.getResidents() + back);
    CampaignFleetAPI fleet = playerFleet();
    CargoAPI cargo = fleet == null ? null : fleet.getCargo();
    if (cargo != null) {
      for (String good : Commod.STORED) {
        float units = (float) Math.floor(c.stock(good) + 1e-3f);
        if (units > 0f) {
          cargo.addCommodity(good, units);
        }
      }
    }
    NomadHistory.add(data, NomadStrings.get("nomad_central", "ct_hist_disabled",
        m.getShipName(), pops(back), pops(leave)));
    data.markChanged();
  }

  // The Housing the ship gives the Flotilla once it is no longer centralised: its Nomad
  // hullmod's share of its quarters, or nothing without one. Skills are left out (a forecast).
  private static float returnedBerths(FleetMemberAPI m) {
    ShipHullSpecAPI spec = m.getHullSpec();
    if (!carriesNomadMod(m) || spec == null) {
      return 0f;
    }
    float[] pair = NomadDedication.forMemberMod(m, m.getVariant());
    float[] f = figures(m);
    return NomadCapacity.shipDelta(new NomadCapacity.ShipStats(f[0], spec.getMinCrew(), f[1],
        pair[0], pair[1])).berths;
  }

  static boolean carriesNomadMod(FleetMemberAPI m) {
    ShipVariantAPI v = m == null ? null : m.getVariant();
    return v != null && (v.hasHullMod(NomadManager.FLAGSHIP_HULLMOD_ID)
        || v.hasHullMod(NomadManager.MEMBER_HULLMOD_ID));
  }

  // ---------- moving pops

  // Pops move between the Flotilla and a ship only while the Flotilla sails with the player.
  public static boolean flotillaWithPlayer() {
    CampaignFleetAPI carrier = NomadModel.flotillaFleet();
    return carrier != null && carrier.isPlayerFleet();
  }

  public static float roomAboard(NomadColony c, FleetMemberAPI m) {
    TickSheet t = preview(c, m);
    return Math.max(0f, t.berths - t.residents);
  }

  public static float flotillaRoom(NomadFleetData data) {
    TickSheet t = NomadModel.preview(data, playerFleet());
    return Math.max(0f, t.berths - t.residents);
  }

  // The Flotilla's free pops: its own pops past those working. Works take the Flotilla's own
  // pops before the ones ships lend, so any own pop past the working count is free.
  public static int freeFlotillaPops(NomadFleetData data) {
    if (data == null || !flotillaWithPlayer()) {
      return 0;
    }
    TickSheet t = NomadModel.preview(data, playerFleet());
    return (int) Math.floor(Math.max(0f, data.getResidents() - t.working) + 1e-3f);
  }

  // Fleet crew above the fleet's skeleton crew.
  public static int spareCrew(CampaignFleetAPI fleet) {
    if (fleet == null || fleet.getCargo() == null || fleet.getFleetData() == null) {
      return 0;
    }
    return Math.max(0, fleet.getCargo().getCrew()
        - (int) Math.ceil(fleet.getFleetData().getMinCrew()));
  }

  // Whole pops that can be assigned to the ship (free Flotilla pops first, then fleet crew), and
  // sent back to the Flotilla. Flotilla pops living in Housing this ship lends move in in place;
  // crew only into Housing nobody uses (#21).
  public static int canMoveIn(NomadFleetData data, NomadColony c, FleetMemberAPI m) {
    float free = roomAboard(c, m);
    float housed = housedOn(data, c);
    int fromFlotilla = (int) Math.floor(Math.min(freeFlotillaPops(data), free) + 1e-3f);
    float crewRoom = free - fromFlotilla - Math.max(0f, housed - fromFlotilla);
    int fromCrew = Math.min(spareCrew(playerFleet()),
        (int) Math.floor(Math.max(0f, crewRoom) + 1e-3f));
    return Math.max(0, fromFlotilla + fromCrew);
  }

  // This ship's Housing the Flotilla's pops live in, placed as FleetRound places it.
  static float housedOn(NomadFleetData data, NomadColony c) {
    CampaignFleetAPI fleet = playerFleet();
    if (data == null || !flotillaWithPlayer() || fleet == null) {
      return 0f;
    }
    List<NomadColony> order = new ArrayList<NomadColony>();
    List<Float> free = new ArrayList<Float>();
    for (NomadColony each : data.getColonies().values()) {
      FleetMemberAPI m = member(fleet, each.getMemberId());
      if (m != null) {
        order.add(each);
        float berths = Residents.ownBerths(snapshot(each, m, fleet, 0f), NomadModel.catalog(),
            NomadEcon.constants());
        free.add(Float.valueOf(berths - each.getPops()));
      }
    }
    int at = order.indexOf(c);
    if (at < 0) {
      return 0f;
    }
    TickSheet f = NomadModel.preview(data, fleet);
    float[] shipsFree = new float[free.size()];
    for (int i = 0; i < shipsFree.length; i++) {
      shipsFree[i] = free.get(i).floatValue();
    }
    float own = f.berths - Math.max(0f, f.s.lentBerths);
    return Residents.housedOut(f.residents - own, shipsFree)[at];
  }

  public static int canMoveOut(NomadFleetData data, NomadColony c, FleetMemberAPI m) {
    if (!flotillaWithPlayer()) {
      return 0;
    }
    return (int) Math.floor(Math.min(c.getPops(), flotillaRoom(data)) + 1e-3f);
  }

  // n above 0 assigns pops to the ship: the Flotilla's free pops first, then fleet crew. Below 0
  // sends pops back to the Flotilla.
  public static void movePops(NomadFleetData data, NomadColony c, FleetMemberAPI m, int n) {
    if (n < 0) {
      int back = Math.min(-n, canMoveOut(data, c, m));
      if (back > 0) {
        c.setPops(c.getPops() - back);
        data.movePops(data.getResidents() + back);
        data.markChanged();
      }
      return;
    }
    int want = Math.min(n, canMoveIn(data, c, m));
    if (want <= 0) {
      return;
    }
    CampaignFleetAPI fleet = playerFleet();
    int fromFlotilla = Math.min(want, freeFlotillaPops(data));
    int fromCrew = Math.min(want - fromFlotilla, spareCrew(fleet));
    if (fromFlotilla > 0) {
      data.movePops(data.getResidents() - fromFlotilla);
    }
    if (fromCrew > 0) {
      fleet.getCargo().removeCrew(fromCrew);
    }
    c.setPops(c.getPops() + fromFlotilla + fromCrew);
    data.markChanged();
  }

  static String pops(float pops) {
    return String.valueOf(Math.round(Math.max(0f, pops)));
  }
}
