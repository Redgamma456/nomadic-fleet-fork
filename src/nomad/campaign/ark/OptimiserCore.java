package nomad.campaign.ark;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CargoAPI;
import com.fs.starfarer.api.campaign.econ.MarketAPI;
import com.fs.starfarer.api.campaign.listeners.RefitScreenListener;
import com.fs.starfarer.api.fleet.FleetMemberAPI;
import com.fs.starfarer.api.impl.campaign.ids.Commodities;
import com.fs.starfarer.api.util.Misc;

// The alpha core a Turbo Injector Fuel Optimiser holds: taken when the refit is saved, given back when
// the hullmod is removed. Follows the game's HullModItemManager, which handles a single item only.
public class OptimiserCore implements RefitScreenListener {

  private static final String KEY = "nomad_ark_optimiser_cores";

  @SuppressWarnings("unchecked")
  private static Set<String> holders() {
    Map<String, Object> data = Global.getSector().getPersistentData();
    Object held = data.get(KEY);
    if (!(held instanceof Set)) {
      held = new HashSet<String>();
      data.put(KEY, held);
    }
    return (Set<String>) held;
  }

  public static boolean isHeldBy(String memberId) {
    return Global.getSector() != null && holders().contains(memberId);
  }

  public static int available(MarketAPI dockedAt) {
    if (Global.getSector() == null || Global.getSector().getPlayerFleet() == null) {
      return 0;
    }
    return count(Global.getSector().getPlayerFleet().getCargo()) + count(storage(dockedAt));
  }

  @Override
  public void reportFleetMemberVariantSaved(FleetMemberAPI member, MarketAPI dockedAt) {
    boolean installed = member.getVariant().hasHullMod(ArkDrive.OPTIMISER_ID);
    boolean held = isHeldBy(member.getId());
    CargoAPI cargo = Global.getSector().getPlayerFleet().getCargo();
    if (installed && !held) {
      CargoAPI from = count(cargo) > 0 ? cargo : storage(dockedAt);
      if (count(from) > 0) {
        from.removeCommodity(Commodities.ALPHA_CORE, 1f);
        holders().add(member.getId());
      }
    } else if (!installed && held) {
      cargo.addCommodity(Commodities.ALPHA_CORE, 1f);
      holders().remove(member.getId());
    }
  }

  private static CargoAPI storage(MarketAPI market) {
    return market == null ? null : Misc.getStorageCargo(market);
  }

  private static int count(CargoAPI cargo) {
    return cargo == null ? 0 : Math.round(cargo.getCommodityQuantity(Commodities.ALPHA_CORE));
  }
}
