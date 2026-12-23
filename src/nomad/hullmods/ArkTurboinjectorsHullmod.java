package nomad.hullmods;

import java.util.ArrayList;
import java.util.List;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.combat.BaseHullMod;
import com.fs.starfarer.api.combat.MutableShipStatsAPI;
import com.fs.starfarer.api.combat.MutableStat;
import com.fs.starfarer.api.combat.ShipAPI;
import com.fs.starfarer.api.combat.ShipAPI.HullSize;
import com.fs.starfarer.api.fleet.FleetMemberAPI;
import com.fs.starfarer.api.impl.campaign.TowCable;
import com.fs.starfarer.api.impl.campaign.rulecmd.AddAbility;
import com.fs.starfarer.api.util.Misc;

import nomad.campaign.ark.ArkBoost;
import nomad.campaign.ark.ArkDrive;
import nomad.campaign.ark.ArkSections;
import nomad.combat.ArkRings;

// Built into the arks. Gives the player the two travel modes and applies whichever is on.
public class ArkTurboinjectorsHullmod extends BaseHullMod {

  private static final String BOOST_ID = "nomad_ark_drive";

  @Override
  public void applyEffectsBeforeShipCreation(HullSize hullSize, MutableShipStatsAPI stats, String id) {
    if (stats.getVariant() != null && stats.getVariant().hasHullMod(ArkDrive.DRIVE_FIELD_ID)) {
      stats.getFuelUseMod().modifyFlat(id, ArkDrive.DRIVE_FIELD_FUEL
          * ArkDrive.fuelScale(stats.getVariant().getHullSpec()));
    }
  }

  @Override
  public void advanceInCombat(ShipAPI ship, float amount) {
    ArkRings.show(ship);
  }

  @Override
  public void advanceInCampaign(FleetMemberAPI member, float amount) {
    CampaignFleetAPI fleet = member.getFleetData() == null ? null : member.getFleetData().getFleet();
    if (fleet == null || !fleet.isPlayerFleet()) {
      return;
    }
    if (amount > 0f) {
      grantAbilities();
    }
    ArkSections.addMissing(member);
    ArkDrive.Mode mode = ArkDrive.mode(fleet);
    MutableStat burn = member.getStats().getMaxBurnLevel();
    int cables = 0;
    for (MutableStat.StatMod mod : burn.getFlatMods().values()) {
      if (mod.getSource().startsWith(TowCable.HULLMOD_ID)) {
        cables++;
      }
    }
    ArkBoost.keep(member, BOOST_ID, ArkDrive.change(mode, burn.getBaseValue(),
        ArkBoost.burnWithout(member, BOOST_ID), cables, tugBurns(fleet, member),
        member.getHullSpec().getFuelPerLY(),
        member.getVariant().hasHullMod(ArkDrive.DRIVE_FIELD_ID),
        member.getVariant().hasHullMod(ArkDrive.OPTIMISER_ID)));
  }

  // The ships whose tow cables work, by the game's own test.
  private static float[] tugBurns(CampaignFleetAPI fleet, FleetMemberAPI ark) {
    List<Float> burns = new ArrayList<>();
    for (FleetMemberAPI m : fleet.getFleetData().getMembersListCopy()) {
      if (m != ark && m.canBeDeployedForCombat() && m.getVariant().hasHullMod(TowCable.HULLMOD_ID)) {
        burns.add(m.getStats().getMaxBurnLevel().getModifiedValue());
      }
    }
    float[] result = new float[burns.size()];
    for (int i = 0; i < result.length; i++) {
      result[i] = burns.get(i);
    }
    return result;
  }

  private static void grantAbilities() {
    for (String id : new String[] {ArkDrive.TURBO_ABILITY, ArkDrive.LOWBURN_ABILITY}) {
      if (!Global.getSector().getCharacterData().getAbilities().contains(id)) {
        new AddAbility().execute(null, null, Misc.tokenize(id), null);
      }
    }
  }

  @Override
  public String getDescriptionParam(int index, HullSize hullSize, ShipAPI ship) {
    float scale = ship == null ? 1f : ArkDrive.fuelScale(ship.getHullSpec());
    float[] values = {ArkDrive.DRIVE_FIELD_FUEL, ArkDrive.TURBO_DRIVE_FIELD_FUEL};
    return index < values.length ? "" + Math.round(scale * values[index]) : null;
  }
}
