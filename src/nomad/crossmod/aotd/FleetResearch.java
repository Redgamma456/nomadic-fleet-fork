package nomad.crossmod.aotd;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.CargoAPI;
import com.fs.starfarer.api.campaign.CargoAPI.CargoItemType;
import com.fs.starfarer.api.campaign.SpecialItemData;
import com.fs.starfarer.api.fleet.FleetMemberAPI;

import data.kaysaar.aotd.vok.Ids.AoTDSubmarkets;
import data.kaysaar.aotd.vok.misc.AoTDMisc;
import data.kaysaar.aotd.vok.scripts.research.AoTDFactionResearchManager;
import data.kaysaar.aotd.vok.scripts.research.AoTDMainResearchManager;
import data.kaysaar.aotd.vok.scripts.research.models.ResearchOption;
import nomad.api.NomadWorks;
import nomad.campaign.NomadModel;
import nomad.campaign.econ.model.Cores;
import nomad.campaign.econ.model.WorkState;
import nomad.campaign.econ.model.Works;
import nomad.data.NomadColony;
import nomad.data.NomadFleetData;

// The player's research in Ashes of the Domain, with the fleet's Research Labs counted in (#60).
// It takes the place of AotD's own manager for the player, which every part of AotD asks. A
// working lab counts as a research facility, two with an alpha core. Its techs are paid for from
// the fleet's cargo too, and a Hyperdimensional Processor in it opens the experimental techs.
// Saves name this class: don't rename or move it.
public class FleetResearch extends AoTDFactionResearchManager {

  private static final String EXPERIMENTAL = "$aotd_experimental_tier";
  private static final String FACILITIES_BONUS = "aotd_def_bonus";
  // AotD counts no more than this many.
  private static final int MOST_FACILITIES = 8;

  private FleetResearch(AoTDFactionResearchManager was) {
    super(was.managerTiedToFaction, was.researchRepoOfFaction);
    researchSpeedBonus = was.researchSpeedBonus;
    blackSiteSpecialProjBonus = was.blackSiteSpecialProjBonus;
    queueManager = was.queueManager;
    researchCouncil = was.researchCouncil;
    currentHeadOfCouncil = was.currentHeadOfCouncil;
    bonusToResearch = was.bonusToResearch;
    pointsTowardsUpgrade = was.pointsTowardsUpgrade;
    canUpgrade = was.canUpgrade;
    pointTowardsExpedition = was.pointTowardsExpedition;
    attitudeData = was.attitudeData;
    currentFocusId = was.currentFocusId;
  }

  public static void onGameLoad() {
    AoTDMainResearchManager main = AoTDMainResearchManager.getInstance();
    AoTDFactionResearchManager was = main == null ? null : main.getManagerForPlayer();
    if (was == null) {
      Global.getLogger(FleetResearch.class).warn("Nomad Flotilla: Vaults of Knowledge has no"
          + " research for the player yet, so the Research Lab does nothing until the next load");
      return;
    }
    if (!(was instanceof FleetResearch)) {
      main.factionResearchManagers.set(main.factionResearchManagers.indexOf(was),
          new FleetResearch(was));
    }
  }

  // The working labs of the Flotilla and of the centralised ships, where they sail with the player.
  private static List<WorkState> labs() {
    List<WorkState> out = new ArrayList<WorkState>();
    NomadFleetData data = NomadFleetData.getOrNull();
    CampaignFleetAPI fleet = Global.getSector().getPlayerFleet();
    if (data == null || fleet == null) {
      return out;
    }
    CampaignFleetAPI home = NomadModel.flotillaFleet();
    if (home != null && home.isPlayerFleet()) {
      add(out, data.getWorkStates());
    }
    for (FleetMemberAPI m : fleet.getFleetData().getMembersListCopy()) {
      NomadColony c = data.getColony(m.getId());
      if (c != null) {
        add(out, c.getWorks());
      }
    }
    return out;
  }

  private static void add(List<WorkState> labs, List<WorkState> works) {
    if (NomadWorks.effectSize(works, Works.RESEARCH_LAB) <= 0) {
      return;
    }
    for (WorkState w : works) {
      if (w != null && Works.RESEARCH_LAB.equals(w.id)) {
        labs.add(w);
        return;
      }
    }
  }

  @Override
  public int getAmountOfResearchFacilities() {
    int n = super.getAmountOfResearchFacilities();
    for (WorkState lab : labs()) {
      n += Cores.makesMore(lab.core) ? 2 : 1;
    }
    return Math.min(MOST_FACILITIES, n);
  }

  @Override
  public float retrieveAmountOfItems(String id) {
    return super.retrieveAmountOfItems(id) + (labs().isEmpty() ? 0f : inCargo(id));
  }

  // The research storages of the player's colonies first, then the fleet's cargo.
  @Override
  public void payForResearch(String id) {
    ResearchOption tech = getResearchOptionFromRepo(id);
    if (tech.havePaidForResearch) {
      return;
    }
    boolean lab = !labs().isEmpty();
    for (Map.Entry<String, Integer> e : tech.ReqItemsToResearchFirst.entrySet()) {
      int left = e.getValue().intValue() - AoTDMisc.eatItems(e.getKey(), e.getValue().intValue(),
          AoTDSubmarkets.RESEARCH_FACILITY_MARKET, retrieveMarketsOfThatFaction());
      if (lab && left > 0) {
        cargo().removeItems(type(e.getKey()), data(e.getKey()), left);
      }
    }
    tech.havePaidForResearch = true;
  }

  @Override
  public void advance(float amount) {
    super.advance(amount);
    // AotD never takes the extra facilities' speed off again.
    if (getAmountOfResearchFacilities() <= 1) {
      researchSpeedBonus.unmodify(FACILITIES_BONUS);
    }
    for (WorkState lab : labs()) {
      if (Works.HYPERDIMENSIONAL_PROCESSOR.equals(lab.item)) {
        openExperimental();
      }
    }
  }

  // What AotD does itself when a colony's facility holds the processor.
  private void openExperimental() {
    Global.getSector().getMemory().set(EXPERIMENTAL, Boolean.TRUE);
    for (ResearchOption tech : researchRepoOfFaction) {
      if (tech.otherReq != null && EXPERIMENTAL.equals(tech.otherReq.one)) {
        tech.metOtherReq = true;
      }
    }
  }

  // ---------- the fleet's cargo

  private static CargoAPI cargo() {
    return Global.getSector().getPlayerFleet().getCargo();
  }

  private static float inCargo(String id) {
    return cargo().getQuantity(type(id), data(id));
  }

  private static boolean isCommodity(String id) {
    return Global.getSettings().getCommoditySpec(id) != null;
  }

  private static CargoItemType type(String id) {
    return isCommodity(id) ? CargoItemType.RESOURCES : CargoItemType.SPECIAL;
  }

  private static Object data(String id) {
    return isCommodity(id) ? id : new SpecialItemData(id, null);
  }
}
