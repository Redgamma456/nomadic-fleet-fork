package nomad.campaign.ark;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.characters.AbilityPlugin;
import com.fs.starfarer.api.impl.campaign.abilities.BaseToggleAbility;
import com.fs.starfarer.api.ui.LabelAPI;
import com.fs.starfarer.api.ui.TooltipMakerAPI;
import com.fs.starfarer.api.util.Misc;

import nomad.NomadStrings;

// One of the ark's two travel modes. The burn and fuel changes themselves are applied by
// Engine Turboinjectors, which reads which mode is on.
public abstract class ArkModeAbility extends BaseToggleAbility {

  protected abstract String otherModeId();

  protected abstract void addDescription(TooltipMakerAPI tooltip);

  @Override
  protected void activateImpl() {
    AbilityPlugin other = getFleet() == null ? null : getFleet().getAbility(otherModeId());
    if (other != null && other.isActive()) {
      other.deactivate();
    }
  }

  @Override
  protected void applyEffect(float amount, float level) {
    if (level > 0f && !ArkDrive.hasArk(getFleet())) {
      deactivate();
    }
  }

  @Override
  protected void deactivateImpl() {
    cleanupImpl();
  }

  @Override
  protected void cleanupImpl() {
  }

  @Override
  public boolean isUsable() {
    return super.isUsable() && ArkDrive.hasArk(getFleet());
  }

  @Override
  public void createTooltip(TooltipMakerAPI tooltip, boolean expanded) {
    if (Global.CODEX_TOOLTIP_MODE) {
      tooltip.addSpacer(-10f);
    } else {
      String status = isActive() ? " (on)" : " (off)";
      LabelAPI title = tooltip.addTitle(getSpec().getName() + status);
      title.highlightLast(status);
      title.setHighlightColor(Misc.getGrayColor());
    }
    addDescription(tooltip);
    if (!Global.CODEX_TOOLTIP_MODE) {
      CampaignFleetAPI fleet = getFleet();
      if (fleet != null && !ArkDrive.hasArk(fleet)) {
        warn(tooltip, "ark_needs_injectors");
      }
    }
  }

  protected static void line(TooltipMakerAPI tooltip, String key, Object... args) {
    String[] highlights = new String[args.length];
    for (int i = 0; i < args.length; i++) {
      highlights[i] = args[i] instanceof Float
          ? Misc.getRoundedValueMaxOneAfterDecimal((Float) args[i]) : "" + args[i];
    }
    tooltip.addPara(NomadStrings.get("nomad_ark", key), 10f, Misc.getHighlightColor(), highlights);
  }

  protected static void warn(TooltipMakerAPI tooltip, String key) {
    tooltip.addPara(NomadStrings.get("nomad_ark", key), Misc.getNegativeHighlightColor(), 10f);
  }
}
