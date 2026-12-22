package nomad.campaign;

import java.util.ArrayList;
import java.util.Collections;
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
import nomad.campaign.econ.model.FlotillaState;
import nomad.campaign.econ.model.FlotillaTick;
import nomad.campaign.econ.model.GlueRules;
import nomad.campaign.econ.model.Rules;
import nomad.campaign.econ.model.StoreFlags;
import nomad.campaign.econ.model.TickSheet;
import nomad.campaign.econ.model.Upkeep;
import nomad.campaign.econ.model.WorkCatalog;
import nomad.campaign.econ.model.WorkDef;
import nomad.campaign.econ.model.WorkOrders;
import nomad.campaign.econ.model.WorkState;
import nomad.campaign.econ.model.Works;
import nomad.campaign.works.WorkCatalogTable;
import nomad.data.NomadColony;
import nomad.data.NomadFleetData;

// Centralised ships: a capital with room enough becomes a colony of its own, like a planet in
// Stellaris. The hidden hullmod nomad_centralised marks the ship; its colony (NomadColony: pops,
// stores, Works) is kept in NomadFleetData by fleet member id. A colony runs the Flotilla's own
// tick (FlotillaTick) over a FlotillaState made from it, so upkeep, staffing, production and the
// stores work exactly as for the Flotilla. It ticks only while its ship is in the player's fleet,
// after the Flotilla's tick, whether the Flotilla is paused or detached or not.
public final class NomadColonies {

  private NomadColonies() {
  }

  public static final String HULLMOD_ID = NomadManager.CENTRALISED_HULLMOD_ID;
  // Cargo + max crew a capital needs, from its base hull and its own hullmods only.
  public static final float ELIGIBLE_AT = 2000f;
  // The Works a colony can build. Others are only ever pre-installed (the Hearth's).
  public static final List<String> BUILDABLE = Collections.singletonList(Works.HYDROPONIC_FARM);

  private static final String INCOME_ROW_PREFIX = "node_id_nomad_colony_";
  // Hullmods left out of the eligibility figure: Nomad's own capacity changes.
  private static final String[] OWN_IDS = { NomadManager.FLAGSHIP_HULLMOD_ID,
      NomadManager.MEMBER_HULLMOD_ID, HULLMOD_ID };

  private static boolean warnedFigure;

  // ---------- which ships

  public static boolean isCentralised(FleetMemberAPI m) {
    return m != null && NomadCapacityUtil.isCentralised(m.getVariant());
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
  public static NomadCapacity.Capacity ownCapacity(FleetMemberAPI m) {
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
    return isCapital(m) && figure(m) + 1e-3f >= ELIGIBLE_AT;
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
    FlotillaState s = new FlotillaState();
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
    for (WorkState w : GlueRules.defined(c.getWorks(), catalog)) {
      s.works.add(w.copy());
    }
    for (String good : Commod.STORED) {
      s.stock.put(good, Float.valueOf(c.stock(good)));
      s.flags.put(good, Integer.valueOf(c.flags(good)));
      float target = c.target(good);
      if (target > 0f) {
        s.target.put(good, Float.valueOf(target));
      }
      if (fleet != null) {
        s.cargoSpare.put(good, Float.valueOf(NomadModel.cargoSpare(fleet, good)));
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
    // The Flotilla's mining cache: same fleet and system, and the one the survey listener marks.
    NomadFleetData data = NomadFleetData.getOrNull();
    s.site = NomadMiningResolver.site(data == null ? null : data.getMiningCache(), fleet,
        s.work(Works.MINING_RIG), catalog, shared.basePrice, NomadModel.rules());
    return s;
  }

  // What the centralised ships in the fleet lend the Flotilla: their free pops (those not working
  // the ship's own Works) and their free Space. Read from each ship's preview, before the
  // Flotilla's tick; the ship's own Works always come first.
  public static float[] lent(NomadFleetData data, CampaignFleetAPI fleet) {
    float[] out = new float[2];
    if (data == null || fleet == null || fleet.getFleetData() == null
        || data.getColonies().isEmpty()) {
      return out;
    }
    for (NomadColony c : data.getColonies().values()) {
      FleetMemberAPI m = member(fleet, c.getMemberId());
      if (m == null) {
        continue;
      }
      TickSheet t = FlotillaTick.preview(snapshot(c, m, fleet, 0f), NomadModel.catalog(),
          NomadModel.rules(), NomadEcon.constants());
      out[0] += Math.max(0f, t.residents - t.working);
      out[1] += t.spaceFree();
    }
    return out;
  }

  public static TickSheet preview(NomadColony c, FleetMemberAPI m) {
    return FlotillaTick.preview(snapshot(c, m, playerFleet(), 0f), NomadModel.catalog(),
        NomadModel.rules(), NomadEcon.constants());
  }

  // Called from the economy tick, after the Flotilla's own tick.
  public static void tickAll(NomadFleetData data) {
    CampaignFleetAPI fleet = playerFleet();
    if (data == null || fleet == null || fleet.getFleetData() == null) {
      return;
    }
    keepMarks(data, fleet);
    if (data.getColonies().isEmpty()) {
      return;
    }
    long now = Global.getSector().getClock().getTimestamp();
    WorkCatalog catalog = NomadModel.catalog();
    Rules k = NomadModel.rules();
    EconConstants shared = NomadEcon.constants();
    for (NomadColony c : new ArrayList<NomadColony>(data.getColonies().values())) {
      FleetMemberAPI m = member(fleet, c.getMemberId());
      if (m == null) {
        continue;
      }
      c.setShipName(m.getShipName());
      TickSheet sheet = FlotillaTick.tick(snapshot(c, m, fleet, elapsedDays(c)), catalog, k,
          shared);
      apply(c, sheet, fleet);
      c.setLastTickTimestamp(now);
    }
    data.markChanged();
  }

  private static float elapsedDays(NomadColony c) {
    CampaignClockAPI clock = Global.getSector().getClock();
    long last = c.getLastTickTimestamp();
    return GlueRules.elapsedDays(last == 0L, last == 0L ? 0f : clock.getElapsedDaysSince(last),
        NomadModel.ticksPerMonth());
  }

  private static void apply(NomadColony c, TickSheet sheet, CampaignFleetAPI fleet) {
    c.setPops(sheet.residents);
    c.setWorks(ShellRules.withDormant(sheet.works,
        ShellRules.dormant(c.getWorks(), sheet.catalog, WorkCatalogTable.named())));
    c.setStock(sheet.stock);
    c.setLastUpkeepTier(sheet.upkeep.tier.key);
    c.setLastHoldFull(sheet.cargoFull, sheet.fuelFull);
    NomadModel.moveCargo(fleet.getCargo(), GlueRules.cargoNet(sheet));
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
      boolean colony = data.getColony(m.getId()) != null;
      if (marked != colony) {
        setMark(m, colony);
      }
    }
  }

  // Once a month: a colony whose ship no longer exists anywhere is dropped.
  public static void monthEnd(NomadFleetData data) {
    if (data == null || data.getColonies().isEmpty()) {
      return;
    }
    Set<String> live = null;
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

  // Marks the ship and opens an empty colony for it. No pops move.
  public static NomadColony open(NomadFleetData data, FleetMemberAPI m) {
    NomadColony c = data.getColony(m.getId());
    if (c == null) {
      c = new NomadColony(m.getId(), m.getShipName());
      c.setLastTickTimestamp(Global.getSector().getClock().getTimestamp());
      data.getColonies().put(m.getId(), c);
    }
    setMark(m, true);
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
    public final float refund;
    public final List<String> works = new ArrayList<String>();

    Release(float popsBack, float popsLeave, float refund) {
      this.popsBack = popsBack;
      this.popsLeave = popsLeave;
      this.refund = refund;
    }
  }

  // What switching centralisation off does: how many pops the Flotilla takes back (its free
  // Housing once the ship's capacity returns to it), how many leave, which Works are scrapped and
  // what their scrapping pays back.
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
    EconConstants shared = NomadEcon.constants();
    float refund = 0f;
    List<String> lost = new ArrayList<String>();
    for (WorkState w : c.getWorks()) {
      refund += WorkOrders.scrapRefund(catalog, w.id, w.size, shared);
      if (w.isBuilding()) {
        refund += WorkOrders.stepCost(catalog, w.id, w.buildTo);
      }
      String name = NomadModel.workName(w.id, catalog);
      lost.add(w.isBuilt() ? NomadStrings.get("nomad_central", "ct_work_sized", name,
          String.valueOf(w.size)) : name);
    }
    Release r = new Release(back, Math.max(0f, pops - back), refund);
    r.works.addAll(lost);
    return r;
  }

  public static void disable(NomadFleetData data, FleetMemberAPI m) {
    NomadColony c = data == null || m == null ? null : data.getColony(m.getId());
    if (c == null || locked(c)) {
      return;
    }
    Release r = release(data, c, m);
    data.getColonies().remove(m.getId());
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
      if (r.refund > 0f) {
        cargo.getCredits().add(r.refund);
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
  // sent back to the Flotilla.
  public static int canMoveIn(NomadFleetData data, NomadColony c, FleetMemberAPI m) {
    int room = (int) Math.floor(roomAboard(c, m) + 1e-3f);
    return Math.max(0, Math.min(room, freeFlotillaPops(data) + spareCrew(playerFleet())));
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

  // ---------- Works and stores

  public static WorkOrders.Quote quoteBuild(NomadColony c, FleetMemberAPI m, String workId) {
    return WorkOrders.quoteBuild(snapshot(c, m, playerFleet(), 0f), workId, credits(),
        NomadModel.catalog(), NomadModel.rules(), NomadEcon.constants());
  }

  public static WorkOrders.Quote quoteUpgrade(NomadColony c, FleetMemberAPI m, String workId) {
    return WorkOrders.quoteUpgrade(snapshot(c, m, playerFleet(), 0f), workId, credits(),
        NomadModel.catalog(), NomadModel.rules(), NomadEcon.constants());
  }

  public static boolean build(NomadFleetData data, NomadColony c, FleetMemberAPI m,
      String workId) {
    if (!BUILDABLE.contains(workId)) {
      return false;
    }
    WorkOrders.Quote q = quoteBuild(c, m, workId);
    if (!q.allowed() || !charge(q.credits)) {
      return false;
    }
    WorkOrders.build(c.getWorks(), workId, c.nextWorkOrder(), NomadModel.catalog());
    data.markChanged();
    return true;
  }

  public static boolean upgrade(NomadFleetData data, NomadColony c, FleetMemberAPI m,
      String workId) {
    if (!BUILDABLE.contains(workId)) {
      return false;
    }
    WorkOrders.Quote q = quoteUpgrade(c, m, workId);
    if (!q.allowed() || !charge(q.credits)) {
      return false;
    }
    WorkOrders.upgrade(c.getWorks(), workId, NomadModel.catalog());
    data.markChanged();
    return true;
  }

  public static void toggleFlag(NomadFleetData data, NomadColony c, String good, int bit) {
    if (!Commod.STORED.contains(good) || bit == 0) {
      return;
    }
    int flags = c.flags(good);
    c.setFlags(good, StoreFlags.with(flags, bit, !StoreFlags.has(flags, bit)));
    data.markChanged();
  }

  public static void changeTarget(NomadFleetData data, NomadColony c, String good, float by) {
    c.setTarget(good, Math.max(0f, (float) Math.ceil(c.target(good)) + by));
    data.markChanged();
  }

  private static float credits() {
    CampaignFleetAPI fleet = playerFleet();
    return fleet == null || fleet.getCargo() == null ? 0f : fleet.getCargo().getCredits().get();
  }

  private static boolean charge(float credits) {
    CampaignFleetAPI fleet = playerFleet();
    if (fleet == null || fleet.getCargo() == null) {
      return false;
    }
    if (credits > 0f) {
      if (fleet.getCargo().getCredits().get() < credits) {
        return false;
      }
      fleet.getCargo().getCredits().subtract(credits);
    }
    return true;
  }

  static String pops(float pops) {
    return String.valueOf(Math.round(Math.max(0f, pops)));
  }
}
