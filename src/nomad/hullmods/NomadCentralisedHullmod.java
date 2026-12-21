package nomad.hullmods;

import com.fs.starfarer.api.combat.BaseHullMod;
import com.fs.starfarer.api.combat.MutableShipStatsAPI;
import com.fs.starfarer.api.combat.ShipAPI.HullSize;
import com.fs.starfarer.api.combat.ShipVariantAPI;

import nomad.campaign.NomadManager;

// Hidden. Marks a centralised ship, a colony of its own (NomadColonies); the colony itself is
// kept in NomadFleetData. Its converted cargo and crew are the colony's Space and Housing, never
// the Flotilla's. A ship with the Nomad Flagship or Nomad Fleet Member is converted by that
// hullmod; on a ship with neither, this one converts it the same way, at the ship's own share.
public class NomadCentralisedHullmod extends BaseHullMod {

  @Override
  public void applyEffectsBeforeShipCreation(HullSize hullSize, MutableShipStatsAPI stats,
      String id) {
    ShipVariantAPI variant = stats.getVariant();
    if (variant == null || variant.hasHullMod(NomadManager.FLAGSHIP_HULLMOD_ID)
        || variant.hasHullMod(NomadManager.MEMBER_HULLMOD_ID)) {
      return;
    }
    NomadMemberHullmod.applyDedication(stats, id, "nomad_member_supplies_penalty");
  }
}
