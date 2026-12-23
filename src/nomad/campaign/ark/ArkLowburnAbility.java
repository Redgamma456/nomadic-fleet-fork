package nomad.campaign.ark;

import com.fs.starfarer.api.ui.TooltipMakerAPI;

public class ArkLowburnAbility extends ArkModeAbility {

  @Override
  protected String otherModeId() {
    return ArkDrive.TURBO_ABILITY;
  }

  @Override
  protected void addDescription(TooltipMakerAPI tooltip) {
    line(tooltip, "ark_lowburn_desc");
    float scale = ArkDrive.fuelScale(getFleet());
    line(tooltip, "ark_lowburn_effect", ArkDrive.LOWBURN_BASE, ArkDrive.LOWBURN_FUEL * scale,
        ArkDrive.LOWBURN_FUEL_PER_BURN * scale);
    line(tooltip, "ark_lowburn_tugs", 1f);
  }
}
