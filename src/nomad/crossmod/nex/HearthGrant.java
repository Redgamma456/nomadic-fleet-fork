package nomad.crossmod.nex;

import com.fs.starfarer.api.EveryFrameScript;
import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.FleetDataAPI;
import com.fs.starfarer.api.campaign.SectorAPI;
import com.fs.starfarer.api.campaign.listeners.EconomyTickListener;
import com.fs.starfarer.api.campaign.rules.MemoryAPI;
import com.fs.starfarer.api.combat.ShipHullSpecAPI;
import com.fs.starfarer.api.combat.ShipVariantAPI;
import com.fs.starfarer.api.fleet.FleetMemberAPI;
import com.fs.starfarer.api.fleet.RepairTrackerAPI;
import com.fs.starfarer.api.loading.VariantSource;

import nomad.NomadStrings;
import nomad.campaign.NomadColonies;
import nomad.campaign.NomadDedication;
import nomad.campaign.NomadHistory;
import nomad.campaign.NomadManager;
import nomad.campaign.NomadModel;
import nomad.campaign.econ.Commod;
import nomad.campaign.econ.model.WorkCatalog;
import nomad.campaign.econ.model.WorkState;
import nomad.campaign.econ.model.Works;
import nomad.data.NomadColony;
import nomad.data.NomadFleetData;

// Hands the Keeper of the Hearth start its ship in two steps, both driven by sector memory flags
// so a save in between picks up where it left off:
// 1. On the first campaign frame: the Hearth joins as the player's flagship, without the Nomad Flagship.
// 2. On a frame after the first economy tick that follows: the Nomad Flagship is fitted, which
//    founds the Flotilla through the hullmod's normal path. On that same frame the Hearth is
//    centralised: a colony of its own with its Heart of the Fleet, a farm, a mining rig, its pops
//    and three months of food. Founding comes after, so the Flotilla starts with none of the
//    Hearth's Space or Housing, and its founders wait until some other ship gives it Housing.
// Not earlier: Theory of Toolbox runs an economy step inside its new-game onGameLoad, where a
// founded Flotilla tries to open its screen before the campaign screen exists (a crash).
// No Nexerelin classes here: the mod plugin loads this class with or without Nexerelin.
public class HearthGrant implements EveryFrameScript, EconomyTickListener {

  // Set by HearthBackground; cleared once the Hearth is in the fleet.
  public static final String FLAG_PENDING = "$nomad_hearth_pending";
  // Set once the Hearth is in the fleet; cleared once the Nomad Flagship is fitted.
  public static final String FLAG_AWAITING_HQ = "$nomad_hearth_awaiting_hq";

  static final String HULL_ID = "nomad_hearth";
  static final String VARIANT_ID = "nomad_hearth_standard";
  // The Hearth needs 50 crew; the rest are spare hands.
  static final int CREW = 250;
  static final float SUPPLIES = 100f;
  static final float FUEL = 500f;

  // The Hearth's colony at the start. 1,200 pops staff the Heart (1,000), Farm 2 (96) and Rig 2
  // (81); a share of 50% cargo and 70% quarters gives them 1,500 Space and 1,400 Housing.
  static final float CARGO_SHARE = 50f;
  static final float QUARTERS_SHARE = 70f;
  static final float POPS = 1200f;
  static final float FOOD = 36f;
  static final int HEART_SIZE = 1;
  static final int FARM_SIZE = 2;
  static final int RIG_SIZE = 2;

  private boolean done;
  private boolean listening;
  private boolean tickFinished;
  private boolean fitNextFrame;

  public static void onGameLoad() {
    SectorAPI sector = Global.getSector();
    if (sector == null || sector.hasTransientScript(HearthGrant.class)) {
      return;
    }
    MemoryAPI mem = sector.getMemoryWithoutUpdate();
    if (mem.getBoolean(FLAG_PENDING) || mem.getBoolean(FLAG_AWAITING_HQ)) {
      sector.addTransientScript(new HearthGrant());
    }
  }

  @Override
  public void advance(float amount) {
    if (done) {
      return;
    }
    try {
      step();
    } catch (RuntimeException e) {
      finish();
      Global.getLogger(HearthGrant.class).error("Nomad Flotilla: could not hand over the Hearth;"
          + " trying again on the next load", e);
    }
  }

  private void step() {
    MemoryAPI mem = Global.getSector().getMemoryWithoutUpdate();
    if (mem.getBoolean(FLAG_PENDING)) {
      if (grantHearth()) {
        mem.set(FLAG_AWAITING_HQ, true);
        mem.unset(FLAG_PENDING);
      }
      return;
    }
    if (!mem.getBoolean(FLAG_AWAITING_HQ)) {
      finish();
      return;
    }
    // Ticks are counted only from here, after the Hearth is in the fleet and every onGameLoad is done.
    if (!listening) {
      Global.getSector().getListenerManager().addListener(this, true);
      listening = true;
      return;
    }
    // Fit on a frame after the one the tick ran in, never inside the tick.
    if (fitNextFrame) {
      FleetMemberAPI hearth = fitFlagship();
      if (hearth != null) {
        centralise(hearth);
      }
      mem.unset(FLAG_AWAITING_HQ);
      finish();
    } else if (tickFinished) {
      fitNextFrame = true;
    }
  }

  private static boolean grantHearth() {
    CampaignFleetAPI fleet = Global.getSector().getPlayerFleet();
    if (fleet == null) {
      return false;
    }
    FleetDataAPI data = fleet.getFleetData();
    FleetMemberAPI old = fleet.getFlagship();
    FleetMemberAPI hearth = data.addFleetMember(VARIANT_ID);
    // The ship takes the hull's name from ship_data.csv: "Hearth".
    hearth.setShipName(hearth.getHullSpec().getHullName());
    if (old != null && old != hearth) {
      old.setCaptain(null);
    }
    data.setFlagship(hearth);
    hearth.setCaptain(Global.getSector().getPlayerPerson());
    hearth.getRepairTracker().setCR(hearth.getRepairTracker().getMaxCR());

    fleet.getCargo().addCrew(CREW);
    fleet.getCargo().addSupplies(SUPPLIES);
    fleet.getCargo().addFuel(FUEL);

    data.setSyncNeeded();
    data.syncIfNeeded();
    fleet.forceSync();
    return true;
  }

  // The Hearth, or null if it is not in the player fleet.
  private static FleetMemberAPI fitFlagship() {
    CampaignFleetAPI fleet = Global.getSector().getPlayerFleet();
    FleetMemberAPI hearth = fleet == null ? null : findHearth(fleet);
    if (hearth == null) {
      Global.getLogger(HearthGrant.class).info("Nomad Flotilla: the Hearth is not in the player"
          + " fleet; the Nomad Flagship is not fitted");
      return null;
    }
    ShipVariantAPI variant = hearth.getVariant();
    if (variant.hasHullMod(NomadManager.FLAGSHIP_HULLMOD_ID)) {
      return hearth;
    }
    NomadManager manager = NomadManager.getInstance();
    if (manager != null && manager.flagshipExists()) {
      Global.getLogger(HearthGrant.class).info("Nomad Flotilla: another ship already carries the"
          + " Nomad Flagship; it is not fitted to the Hearth");
      return hearth;
    }
    float maxCrBefore = hearth.getRepairTracker().getMaxCR();
    if (variant.isStockVariant() || variant.getSource() != VariantSource.REFIT) {
      variant = variant.clone();
      variant.setSource(VariantSource.REFIT);
    }
    variant.addMod(NomadManager.FLAGSHIP_HULLMOD_ID);
    hearth.setVariant(variant, false, true);
    hearth.updateStats();
    // Hand back the CR the Hearth Core's penalty took off, so the start doesn't sit at low CR.
    RepairTrackerAPI repair = hearth.getRepairTracker();
    float gained = repair.getMaxCR() - maxCrBefore;
    if (gained > 0f) {
      repair.setCR(Math.min(repair.getMaxCR(), repair.getCR() + gained));
    }
    fleet.getFleetData().setSyncNeeded();
    fleet.getFleetData().syncIfNeeded();
    fleet.forceSync();
    return hearth;
  }

  private static void centralise(FleetMemberAPI hearth) {
    NomadFleetData data = NomadFleetData.getInstance();
    if (data.getColony(hearth.getId()) != null) {
      return;
    }
    ShipVariantAPI variant = hearth.getVariant();
    if (variant.isStockVariant() || variant.getSource() != VariantSource.REFIT) {
      variant = variant.clone();
      variant.setSource(VariantSource.REFIT);
      hearth.setVariant(variant, false, true);
    }
    NomadDedication.write(hearth, variant, CARGO_SHARE, QUARTERS_SHARE);
    hearth.updateStats();
    NomadColony colony = NomadColonies.open(data, hearth);
    WorkCatalog catalog = NomadModel.catalog();
    preinstall(colony, Works.HEART_OF_THE_FLEET, HEART_SIZE, catalog);
    preinstall(colony, Works.HYDROPONIC_FARM, FARM_SIZE, catalog);
    preinstall(colony, Works.MINING_RIG, RIG_SIZE, catalog);
    colony.setPops(POPS);
    colony.addStock(Commod.FOOD, FOOD);
    // Held as the store's target, so Out does not send the three months to cargo.
    colony.setTarget(Commod.FOOD, FOOD);
    NomadHistory.add(data, NomadStrings.get("nomad_central", "ct_hist_enabled",
        hearth.getShipName(), String.valueOf(Math.round(POPS))));
  }

  private static void preinstall(NomadColony colony, String workId, int size,
      WorkCatalog catalog) {
    if (catalog.size(workId, size) == null) {
      Global.getLogger(HearthGrant.class).warn("Nomad Flotilla: no " + workId + " size " + size
          + " in the Works table; the Hearth starts without it");
      return;
    }
    WorkState w = new WorkState(workId, colony.nextWorkOrder());
    w.size = size;
    colony.getWorks().add(w);
  }

  // The flagship if it is a Hearth, else the first Hearth in the fleet. A Hearth with d-mods has
  // its own hull id; its base hull id is still the Hearth's.
  private static FleetMemberAPI findHearth(CampaignFleetAPI fleet) {
    FleetMemberAPI flagship = fleet.getFlagship();
    if (flagship != null && isHearth(flagship)) {
      return flagship;
    }
    for (FleetMemberAPI member : fleet.getFleetData().getMembersListCopy()) {
      if (isHearth(member)) {
        return member;
      }
    }
    return null;
  }

  private static boolean isHearth(FleetMemberAPI member) {
    ShipHullSpecAPI spec = member.getHullSpec();
    return spec != null && (HULL_ID.equals(spec.getHullId()) || HULL_ID.equals(spec.getBaseHullId()));
  }

  private void finish() {
    done = true;
    if (listening) {
      Global.getSector().getListenerManager().removeListener(this);
      listening = false;
    }
  }

  @Override
  public void reportEconomyTick(int iterIndex) {
    tickFinished = true;
  }

  @Override
  public void reportEconomyMonthEnd() {
  }

  @Override
  public boolean isDone() {
    return done;
  }

  @Override
  public boolean runWhilePaused() {
    return true;
  }
}
