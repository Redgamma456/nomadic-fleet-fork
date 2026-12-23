package nomad.hullmods;

import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.combat.BaseHullMod;
import com.fs.starfarer.api.fleet.FleetMemberAPI;

import nomad.campaign.ark.ArkBoost;
import nomad.campaign.ark.ArkDrive;

// Ships slower than the ark keep up with it. Not during Ark Lowburn: the fleet carries the ark then,
// and an ark that sped up its own tugs would have no top speed.
public class ArkFleetTugsHullmod extends BaseHullMod {

  private static final String BOOST_ID = "nomad_ark_tow";

  @Override
  public void advanceInCampaign(FleetMemberAPI member, float amount) {
    CampaignFleetAPI fleet = member.getFleetData() == null ? null : member.getFleetData().getFleet();
    if (fleet == null || !fleet.isPlayerFleet() || member.isMothballed()
        || ArkDrive.mode(fleet) == ArkDrive.Mode.LOWBURN) {
      return;
    }
    float arkBurn = ArkBoost.burnWithout(member, BOOST_ID);
    for (FleetMemberAPI m : fleet.getFleetData().getMembersListCopy()) {
      if (m == member || m.getVariant().hasHullMod(ArkDrive.TUGS_ID)) {
        continue;
      }
      float missing = arkBurn - ArkBoost.burnWithout(m, BOOST_ID);
      ArkBoost.keep(m, BOOST_ID, new ArkBoost.Change(Math.max(0f, missing), 0f));
    }
  }
}
