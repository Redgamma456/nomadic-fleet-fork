package nomad.crossmod.nex;

import java.util.List;

import com.fs.starfarer.api.EveryFrameScript;
import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.FleetDataAPI;
import com.fs.starfarer.api.campaign.SectorAPI;
import com.fs.starfarer.api.campaign.rules.MemoryAPI;
import com.fs.starfarer.api.combat.ShipVariantAPI;
import com.fs.starfarer.api.fleet.FleetMemberAPI;
import com.fs.starfarer.api.fleet.RepairTrackerAPI;
import com.fs.starfarer.api.impl.campaign.DModManager;
import com.fs.starfarer.api.impl.campaign.ids.Tags;
import com.fs.starfarer.api.loading.HullModSpecAPI;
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
// 1. On the first campaign frame: the Hearth joins as the player's flagship, a wreck with every
//    d-mod it can have, without the Nomad Flagship.
// 2. On the next frame: the Nomad Flagship is fitted, which founds the Flotilla through the
//    hullmod's normal path. On that same frame the Hearth, a supercapital, gets its colony,
//    with its Heart of the Fleet, a farm, a Mining Rig, its pops and three months of food.
//    Founding comes after, so the Flotilla starts with none of the Hearth's Space or Housing,
//    and its founders wait until some other ship gives it Housing.
// Not during the new-game hooks: Theory of Toolbox runs an economy step inside its new-game
// onGameLoad, where a founded Flotilla tries to open its screen before the campaign screen
// exists (a crash). Campaign frames come after every onGameLoad. Until 2026-12-23 the HQ waited
// for the first economy tick as well; with Toolbox that came only at the month change, and
// Marcus wants the HQ there from the start.
// No Nexerelin classes here: the mod plugin loads this class with or without Nexerelin.
public class HearthGrant implements EveryFrameScript {

  // Set by HearthBackground; cleared once the Hearth is in the fleet.
  public static final String FLAG_PENDING = "$nomad_hearth_pending";
  // Set once the Hearth is in the fleet; cleared once the Nomad Flagship is fitted.
  public static final String FLAG_AWAITING_HQ = "$nomad_hearth_awaiting_hq";

  // The arkship's first stage (#46). The first Hearth, nomad_hearth, stays in the data for saves
  // that have one.
  static final String VARIANT_ID = "nomad_arkship_ru1_standard";
  // With its d-mods the Hearth needs 90 crew and holds 750; the rest are spare hands.
  static final int CREW = 250;
  // Ten months of the ship's own upkeep and about 80 light-years, both with its d-mods.
  static final float SUPPLIES = 130f;
  static final float FUEL = 750f;

  // The Hearth's colony at the start (Marcus): Heart of the Fleet tier 1, Hydroponic Farm (tier
  // 2) size 1 (#28: 28.7 food on the Hearth) and Mining Rig size 2. 1,200 pops staff
  // the Heart (1,000), the farm (100) and the Rig (81); the other 19 are free and work for the
  // Flotilla (100 while the Rig has no deposit). The three take 900 Space of the
  // Hearth's own (nomad_supercapitals in settings.json).
  static final float POPS = 1200f;
  static final float FOOD = 36f;
  static final int HEART_SIZE = 1;
  static final int FARM_SIZE = 1;
  static final int RIG_SIZE = 2;

  private boolean done;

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
        log("the Hearth joined the fleet; its HQ follows next frame");
      }
      return;
    }
    // The frame after the Hearth joined, or the first frame after loading a save made in between.
    if (mem.getBoolean(FLAG_AWAITING_HQ)) {
      FleetMemberAPI hearth = fitFlagship();
      if (hearth != null) {
        openColony(hearth);
      }
      mem.unset(FLAG_AWAITING_HQ);
    }
    finish();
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
    hearth.setShipName(NomadStrings.get("nomad_ark", "ark_ship_name"));
    if (old != null && old != hearth) {
      old.setCaptain(null);
    }
    addDMods(hearth);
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

  // Every d-mod that does something on the Hearth, all of them repairable. The game itself would
  // put only a few on a civilian ship, and never two that hurt hull or armor.
  private static void addDMods(FleetMemberAPI hearth) {
    ShipVariantAPI variant = hearth.getVariant().clone();
    variant.setOriginalVariant(null);
    DModManager.setDHull(variant);
    List<HullModSpecAPI> dmods = DModManager.getModsWithTags(Tags.HULLMOD_DAMAGE);
    dmods.addAll(DModManager.getModsWithTags(Tags.HULLMOD_DESTROYED_ALWAYS));
    DModManager.removeUnsuitedMods(variant, dmods, true);
    for (HullModSpecAPI dmod : dmods) {
      variant.addPermaMod(dmod.getId(), false);
    }
    hearth.setVariant(variant, false, true);
    hearth.updateStats();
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

  private static void openColony(FleetMemberAPI hearth) {
    NomadFleetData data = NomadFleetData.getInstance();
    if (data.getColony(hearth.getId()) != null) {
      log("the Hearth already has its colony");
      return;
    }
    NomadColony colony = NomadColonies.open(data, hearth);
    WorkCatalog catalog = NomadModel.catalog();
    preinstall(colony, Works.HEART_OF_THE_FLEET, HEART_SIZE, catalog);
    preinstall(colony, Works.HYDROPONIC_FARM, FARM_SIZE, catalog);
    preinstall(colony, Works.MINING_RIG, RIG_SIZE, catalog);
    colony.setPops(POPS);
    // The three months of food go to the stockpile, held by its amount so Output to cargo does
    // not send them on. Founding, a frame later, keeps the larger amount.
    NomadModel.changeStore(data, Commod.FOOD, FOOD);
    data.setStoreTarget(Commod.FOOD, Math.max(data.getStoreTarget(Commod.FOOD), FOOD));
    NomadHistory.add(data, NomadStrings.get("nomad_central", "ct_hist_super",
        hearth.getShipName()));
    log("the Hearth's colony is open with " + colony.getWorks().size() + " Works and "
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

  // The flagship if it is a Hearth (any of the ark's stages), else the first Hearth in the fleet.
  private static FleetMemberAPI findHearth(CampaignFleetAPI fleet) {
    FleetMemberAPI flagship = fleet.getFlagship();
    if (NomadColonies.isSupercapital(flagship)) {
      return flagship;
    }
    for (FleetMemberAPI member : fleet.getFleetData().getMembersListCopy()) {
      if (NomadColonies.isSupercapital(member)) {
        return member;
      }
    }
    return null;
  }

  private void finish() {
    done = true;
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
