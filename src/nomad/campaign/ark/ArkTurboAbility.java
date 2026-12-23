package nomad.campaign.ark;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.ui.TooltipMakerAPI;

public class ArkTurboAbility extends ArkModeAbility {

  @Override
  protected String otherModeId() {
    return ArkDrive.LOWBURN_ABILITY;
  }

  @Override
  protected void applyEffect(float amount, float level) {
    super.applyEffect(amount, level);
    CampaignFleetAPI fleet = getFleet();
    if (fleet == null || !isActive()) {
      return;
    }
    if (amount > 0f && !fleet.isInHyperspace()) {
      float days = Global.getSector().getClock().convertToDays(amount);
      fleet.getCargo().removeFuel(ArkDrive.TURBO_SYSTEM_FUEL * ArkDrive.fuelScale(fleet) * days);
    }
    if (outOfFuel()) {
      deactivate();
      return;
    }
    fleet.getStats().getAccelerationMult().modifyMult(getModId(), ArkDrive.TURBO_MANEUVER_MULT,
        getSpec().getName());
  }

  @Override
  protected void cleanupImpl() {
    if (getFleet() != null) {
      getFleet().getStats().getAccelerationMult().unmodify(getModId());
    }
  }

  private boolean outOfFuel() {
    return getFleet() != null && getFleet().getCargo().getFuel() <= 0f;
  }

  @Override
  public boolean isUsable() {
    return super.isUsable() && !outOfFuel();
  }

  @Override
  protected void addDescription(TooltipMakerAPI tooltip) {
    line(tooltip, "ark_turbo_desc");
    float scale = ArkDrive.fuelScale(getFleet());
    line(tooltip, "ark_turbo_effect", "100%", ArkDrive.TURBO_FUEL * scale,
        ArkDrive.TURBO_SYSTEM_FUEL * scale);
    line(tooltip, "ark_turbo_maneuver", Math.round((1f - ArkDrive.TURBO_MANEUVER_MULT) * 100f) + "%");
    if (!Global.CODEX_TOOLTIP_MODE && outOfFuel()) {
      warn(tooltip, "ark_no_fuel");
    }
  }
}
