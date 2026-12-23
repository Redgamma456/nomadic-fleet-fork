package nomad.hullmods;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CargoAPI.CargoItemType;
import com.fs.starfarer.api.campaign.CargoStackAPI;
import com.fs.starfarer.api.campaign.CampaignUIAPI.CoreUITradeMode;
import com.fs.starfarer.api.campaign.SpecialItemData;
import com.fs.starfarer.api.campaign.econ.MarketAPI;
import com.fs.starfarer.api.combat.BaseHullMod;
import com.fs.starfarer.api.combat.ShipAPI;
import com.fs.starfarer.api.combat.ShipAPI.HullSize;
import com.fs.starfarer.api.combat.ShipVariantAPI;
import com.fs.starfarer.api.fleet.FleetMemberAPI;
import com.fs.starfarer.api.impl.campaign.ids.Items;
import com.fs.starfarer.api.ui.TooltipMakerAPI;
import com.fs.starfarer.api.util.Misc;

import nomad.NomadStrings;
import nomad.campaign.ark.ArkDrive;
import nomad.campaign.ark.OptimiserCore;

// Cheaper turbo for an ark. The game handles one required item, the Synchrotron Core; the alpha core
// is handled by OptimiserCore.
public class ArkFuelOptimiserHullmod extends BaseHullMod {

  @Override
  public CargoStackAPI getRequiredItem() {
    return Global.getSettings().createCargoStack(CargoItemType.SPECIAL,
        new SpecialItemData(Items.SYNCHROTRON, null), null);
  }

  @Override
  public boolean showInRefitScreenModPickerFor(ShipAPI ship) {
    return isApplicableToShip(ship);
  }

  @Override
  public boolean isApplicableToShip(ShipAPI ship) {
    return ship != null && ship.getVariant().hasHullMod(ArkDrive.INJECTORS_ID);
  }

  @Override
  public String getUnapplicableReason(ShipAPI ship) {
    return NomadStrings.get("nomad_ark", "ark_optimiser_needs_injectors");
  }

  @Override
  public boolean canBeAddedOrRemovedNow(ShipAPI ship, MarketAPI marketOrNull, CoreUITradeMode mode) {
    return super.canBeAddedOrRemovedNow(ship, marketOrNull, mode) && !coreMissing(ship, marketOrNull);
  }

  @Override
  public String getCanNotBeInstalledNowReason(ShipAPI ship, MarketAPI marketOrNull, CoreUITradeMode mode) {
    if (super.canBeAddedOrRemovedNow(ship, marketOrNull, mode) && coreMissing(ship, marketOrNull)) {
      return NomadStrings.get("nomad_ark", "ark_optimiser_needs_core");
    }
    return super.getCanNotBeInstalledNowReason(ship, marketOrNull, mode);
  }

  private boolean coreMissing(ShipAPI ship, MarketAPI market) {
    return ship != null && !ship.getVariant().hasHullMod(spec.getId())
        && !OptimiserCore.isHeldBy(ship.getFleetMemberId()) && OptimiserCore.available(market) < 1;
  }

  @Override
  public void addRequiredItemSection(TooltipMakerAPI tooltip, FleetMemberAPI member,
      ShipVariantAPI currentVariant, MarketAPI dockedAt, float width, boolean isForModSpec) {
    super.addRequiredItemSection(tooltip, member, currentVariant, dockedAt, width, isForModSpec);
    if (isForModSpec || Global.CODEX_TOOLTIP_MODE) {
      tooltip.addPara(NomadStrings.get("nomad_ark", "ark_core_required"), 3f,
          Misc.getHighlightColor(), "alpha core");
    } else if (currentVariant != null && member != null) {
      if (currentVariant.hasHullMod(spec.getId())) {
        tooltip.addPara(NomadStrings.get("nomad_ark", "ark_core_in_use"),
            Misc.getPositiveHighlightColor(), 3f);
      } else {
        int available = OptimiserCore.available(dockedAt);
        tooltip.addPara(NomadStrings.get("nomad_ark", "ark_core_available", available),
            available < 1 ? Misc.getNegativeHighlightColor() : Misc.getPositiveHighlightColor(), 3f);
      }
    }
  }

  @Override
  public String getDescriptionParam(int index, HullSize hullSize, ShipAPI ship) {
    float scale = ship == null ? 1f : ArkDrive.fuelScale(ship.getHullSpec());
    float[] values = {ArkDrive.OPTIMISED_FUEL,
        ArkDrive.OPTIMISED_FUEL + ArkDrive.OPTIMISED_DRIVE_FIELD_FUEL};
    return index < values.length ? "" + Math.round(scale * values[index]) : null;
  }
}
