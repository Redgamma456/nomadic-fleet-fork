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
//    centralised: a colony of its own with its Heart of the Fleet, a farm, its pops and three
//    months of food. Founding comes after, so the Flotilla starts with none of the
//    Hearth's Space or Housing, and its founders wait until some other ship gives it Housing.
//    The tick is the one reported to this listener, or, if none is, the one that must have come
//    once the longest gap between two ticks has passed since the Hearth joined (Marcus's
//    2026-12-23 test: the Hearth joined, the economy stepped, and no tick reached the grant).
// Not earlier: Theory of Toolbox runs an economy step inside its new-game onGameLoad, where a
// founded Flotilla tries to open its screen before the campaign screen exists (a crash).
// No Nexerelin classes here: the mod plugin loads this class with or without Nexerelin.
public class HearthGrant implements EveryFrameScript, EconomyTickListener {

  // Set by HearthBackground; cleared once the Hearth is in the fleet.
  public static final String FLAG_PENDING = "$nomad_hearth_pending";
  // Set once the Hearth is in the fleet; cleared once the Nomad Flagship is fitted.
  public static final String FLAG_AWAITING_HQ = "$nomad_hearth_awaiting_hq";
  // The campaign timestamp of the frame the Hearth joined; cleared with FLAG_AWAITING_HQ.
  static final String KEY_JOINED_AT = "$nomad_hearth_joined_at";

  static final String HULL_ID = "nomad_hearth";
  static final String VARIANT_ID = "nomad_hearth_standard";
  // The Hearth needs 50 crew; the rest are spare hands.
  static final int CREW = 250;
  static final float SUPPLIES = 100f;
  static final float FUEL = 500f;

  // The Hearth's colony at the start (Marcus): Heart of the Fleet tier 1 and Hydroponic Farm
  // size 2. 1,200 pops staff the Heart (1,000) and the farm (96); the other 104 are free and
  // work for the Flotilla. Centralised, the Hearth gives them all its 3,000 cargo and 2,000 crew
  // as Space and Housing, and keeps 600 cargo and 400 crew for the fleet.
  static final float POPS = 1200f;
  static final float FOOD = 36f;
  static final int HEART_SIZE = 1;
  static final int FARM_SIZE = 2;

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
        mem.set(KEY_JOINED_AT, Global.getSector().getClock().getTimestamp());
        mem.unset(FLAG_PENDING);
        log("the Hearth joined the fleet; its HQ follows after the first economy tick");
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
      // A save made while waiting, before this key existed, counts from now.
      if (!mem.contains(KEY_JOINED_AT)) {
        mem.set(KEY_JOINED_AT, Global.getSector().getClock().getTimestamp());
      }
      log("waiting for the first economy tick to fit the Hearth's HQ");
      return;
    }
    // Fit on a frame after the one the tick ran in, never inside the tick.
    if (fitNextFrame) {
      FleetMemberAPI hearth = fitFlagship();
      if (hearth != null) {
        centralise(hearth);
      }
      mem.unset(FLAG_AWAITING_HQ);
      mem.unset(KEY_JOINED_AT);
      finish();
    } else if (tickFinished) {
      log("an economy tick was reported; fitting the Hearth's HQ next frame");
      fitNextFrame = true;
    } else {
      float days = Global.getSector().getClock().getElapsedDaysSince(mem.getLong(KEY_JOINED_AT));
      float gap = maxDaysBetweenTicks();
      if (days >= gap) {
        log("no economy tick was reported in the " + gap + " days since the Hearth joined, the"
            + " longest gap between two ticks; fitting the Hearth's HQ next frame");
        fitNextFrame = true;
      }
    }
  }

  // A 31-day month over the economy ticks in it (vanilla: 10 a month, so 3.1 days).
  private static float maxDaysBetweenTicks() {
    return 31f / Global.getSettings().getFloat("economyIterPerMonth");
  }

  private static void log(String text) {
    Global.getLogger(HearthGrant.class).info("Nomad Flotilla: " + text);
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
      log("the Hearth already carries the Nomad Flagship");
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
    log("the Nomad Flagship is fitted to the Hearth");
    return hearth;
  }

  private static void centralise(FleetMemberAPI hearth) {
    NomadFleetData data = NomadFleetData.getInstance();
    if (data.getColony(hearth.getId()) != null) {
      log("the Hearth is already centralised");
      return;
    }
    NomadColony colony = NomadColonies.open(data, hearth);
    WorkCatalog catalog = NomadModel.catalog();
    preinstall(colony, Works.HEART_OF_THE_FLEET, HEART_SIZE, catalog);
    preinstall(colony, Works.HYDROPONIC_FARM, FARM_SIZE, catalog);
    colony.setPops(POPS);
    colony.addStock(Commod.FOOD, FOOD);
    // Held as the store's target, so Out does not send the three months to cargo.
    colony.setTarget(Commod.FOOD, FOOD);
    NomadHistory.add(data, NomadStrings.get("nomad_central", "ct_hist_enabled",
        hearth.getShipName(), String.valueOf(Math.round(POPS))));
    log("the Hearth is centralised with " + colony.getWorks().size() + " Works and "
        + Math.round(POPS) + " pops");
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
