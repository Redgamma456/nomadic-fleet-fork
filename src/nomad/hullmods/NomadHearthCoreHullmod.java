package nomad.hullmods;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.combat.BaseHullMod;
import com.fs.starfarer.api.combat.MutableShipStatsAPI;
import com.fs.starfarer.api.combat.ShipAPI.HullSize;

import nomad.campaign.NomadManager;

// Built into the Hearth, the ship of the Nexerelin background "Keeper of the Hearth". While the
// same ship carries no Nomad Flagship the Hearth is crippled; with it, this hullmod does nothing.
public class NomadHearthCoreHullmod extends BaseHullMod {

  static final float SPEED_MULT = 0.5f;
  static final float BURN = -3f;
  static final float SUPPLIES_MULT = 3f;
  static final float CR = -0.3f;

  @Override
  public void applyEffectsBeforeShipCreation(HullSize hullSize, MutableShipStatsAPI stats, String id) {
    if (stats.getVariant() != null
        && stats.getVariant().hasHullMod(NomadManager.FLAGSHIP_HULLMOD_ID)) {
      return;
    }
    stats.getMaxSpeed().modifyMult(id, SPEED_MULT);
    stats.getMaxBurnLevel().modifyFlat(id, BURN);
    stats.getSuppliesPerMonth().modifyMult(id, SUPPLIES_MULT);
    // The CR tooltip names this hullmod, read from hull_mods.csv.
    stats.getMaxCombatReadiness().modifyFlat(id, CR,
        Global.getSettings().getHullModSpec(id).getDisplayName());
  }

  @Override
  public String getDescriptionParam(int index, HullSize hullSize) {
    switch (index) {
      case 0:
        return "-" + Math.round((1f - SPEED_MULT) * 100f) + "%";
      case 1:
        return "" + (int) BURN;
      case 2:
        return "x" + (int) SUPPLIES_MULT;
      case 3:
        return Math.round(CR * 100f) + "%";
      default:
        return null;
    }
  }
}
