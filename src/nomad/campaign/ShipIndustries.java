package nomad.campaign;

import java.util.List;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.LocationAPI;
import com.fs.starfarer.api.campaign.PlanetAPI;
import com.fs.starfarer.api.campaign.comm.CommMessageAPI.MessageClickAction;
import com.fs.starfarer.api.campaign.econ.MarketAPI;
import com.fs.starfarer.api.campaign.econ.MarketAPI.SurveyLevel;
import com.fs.starfarer.api.campaign.listeners.ListenerUtil;
import com.fs.starfarer.api.combat.ShipVariantAPI;
import com.fs.starfarer.api.fleet.FleetMemberAPI;
import com.fs.starfarer.api.impl.campaign.DModManager;
import com.fs.starfarer.api.impl.campaign.ids.Factions;
import com.fs.starfarer.api.impl.campaign.ids.Tags;
import com.fs.starfarer.api.impl.campaign.intel.MessageIntel;
import com.fs.starfarer.api.impl.campaign.skills.FieldRepairsScript;
import com.fs.starfarer.api.plugins.SurveyPlugin;
import com.fs.starfarer.api.util.Misc;

import nomad.campaign.econ.SupportEffects;
import nomad.campaign.econ.model.FlotillaState;
import nomad.campaign.econ.model.TickSheet;
import nomad.campaign.econ.model.WorkSize;
import nomad.campaign.econ.model.Works;
import nomad.data.NomadColony;
import nomad.data.NomadFleetData;
import nomad.NomadStrings;

// What the centralised industries do in the campaign besides making goods (#53).
final class ShipIndustries {

  private ShipIndustries() {
  }

  // The Grand Exchange: the colonies in the fleet's system that aren't the player's own (Marcus)
  // or hostile to the player.
  static void trade(FlotillaState s, CampaignFleetAPI fleet) {
    if (s.work(Works.GRAND_EXCHANGE) == null || system(fleet) == null) {
      return;
    }
    for (MarketAPI m : Misc.getMarketsInLocation(system(fleet))) {
      if (!m.isPlanetConditionMarketOnly() && !m.isHidden() && !m.isPlayerOwned()
          && !m.getFaction().isPlayerFaction()
          && !m.getFaction().isHostileTo(Factions.PLAYER)) {
        s.tradeWorlds++;
        s.tradeSize += m.getSize();
      }
    }
  }

  // The Survey Command: the planets of the fleet's system, the nearest first.
  static void survey(NomadColony c, TickSheet sheet, CampaignFleetAPI fleet) {
    WorkSize row = SupportEffects.onRow(sheet.works, sheet.catalog, Works.SURVEY_COMMAND);
    PlanetAPI next = row == null ? null : unsurveyed(fleet);
    if (next == null) {
      return;
    }
    float done = c.getSurveyDone() + row.param(SupportEffects.SURVEYS, 0f) * sheet.monthFrac;
    while (done >= 1f && next != null) {
      survey(next);
      done -= 1f;
      next = unsurveyed(fleet);
    }
    c.setSurveyDone(next == null ? 0f : done);
  }

  private static void survey(PlanetAPI planet) {
    SurveyPlugin plugin = (SurveyPlugin) Global.getSettings().getNewPluginInstance("surveyPlugin");
    plugin.init(Global.getSector().getPlayerFleet(), planet);
    Misc.setFullySurveyed(planet.getMarket(), null, true);
    Misc.addSurveyDataFor(planet, null);
    Global.getSector().getPlayerStats().addXP(plugin.getXP());
    ListenerUtil.reportPlayerSurveyedPlanet(planet);
  }

  private static PlanetAPI unsurveyed(CampaignFleetAPI fleet) {
    PlanetAPI best = null;
    float nearest = 0f;
    if (system(fleet) == null) {
      return null;
    }
    for (PlanetAPI p : system(fleet).getPlanets()) {
      MarketAPI m = p.getMarket();
      if (p.isStar() || m == null || !m.isPlanetConditionMarketOnly()
          || m.getSurveyLevel() == SurveyLevel.FULL) {
        continue;
      }
      float far = Misc.getDistance(fleet.getLocation(), p.getLocation());
      if (best == null || far < nearest) {
        best = p;
        nearest = far;
      }
    }
    return best;
  }

  private static LocationAPI system(CampaignFleetAPI fleet) {
    LocationAPI at = fleet == null ? null : fleet.getContainingLocation();
    return at == null || at.isHyperspace() ? null : at;
  }

  // The Drydock: d-mods off the first damaged ships in the fleet's order, each month. The ark's
  // own damage, as it is found, stays the player's to repair (#50).
  static void repairDmods(NomadFleetData data) {
    CampaignFleetAPI fleet = NomadColonies.playerFleet();
    if (fleet == null) {
      return;
    }
    List<FleetMemberAPI> ships = fleet.getFleetData().getMembersListCopy();
    int left = 0;
    for (FleetMemberAPI m : ships) {
      NomadColony c = data.getColony(m.getId());
      WorkSize row = c == null ? null
          : SupportEffects.onRow(c.getWorks(), NomadModel.catalog(), Works.DRYDOCK);
      left += row == null ? 0 : Math.round(row.param(SupportEffects.DMODS, 0f));
    }
    for (FleetMemberAPI m : ships) {
      String dmod = left > 0 ? dmod(m) : null;
      while (dmod != null) {
        repair(m, dmod);
        left--;
        dmod = left > 0 ? dmod(m) : null;
      }
    }
  }

  // The same ships and d-mods the game's own monthly repairs (FieldRepairsScript) would take.
  private static String dmod(FleetMemberAPI m) {
    ShipVariantAPI v = m.getVariant();
    if (v.isStockVariant() || m.isMothballed() || NomadColonies.isWreck(m)
        || m.getHullSpec().hasTag(Tags.HULL_UNRESTORABLE) || v.hasTag(Tags.VARIANT_UNRESTORABLE)) {
      return null;
    }
    for (String id : v.getHullMods()) {
      if (DModManager.getMod(id).hasTag(Tags.HULLMOD_DMOD)
          && !v.getHullSpec().getBuiltInMods().contains(id)) {
        return id;
      }
    }
    return null;
  }

  private static void repair(FleetMemberAPI m, String dmod) {
    DModManager.removeDMod(m.getVariant(), dmod);
    if (DModManager.getNumNonBuiltInDMods(m.getVariant()) <= 0) {
      FieldRepairsScript.restoreToNonDHull(m.getVariant());
    }
    MessageIntel intel = new MessageIntel(NomadStrings.get("nomad_central", "ct_dmod_repaired",
        m.getShipName(), DModManager.getMod(dmod).getDisplayName()), Misc.getBasePlayerColor());
    intel.setIcon(Global.getSettings().getSpriteName("intel", "repairs_finished"));
    Global.getSector().getCampaignUI().addMessage(intel, MessageClickAction.REFIT_TAB, m);
  }
}
