package nomad.campaign.ark;

import java.util.ArrayList;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CargoAPI;
import com.fs.starfarer.api.combat.ShipHullSpecAPI;
import com.fs.starfarer.api.combat.ShipVariantAPI;
import com.fs.starfarer.api.fleet.FleetMemberAPI;
import com.fs.starfarer.api.loading.VariantSource;
import com.fs.starfarer.api.loading.WeaponSlotAPI;

// The sections of the restored arks (#48). Each is a ship of its own to the game, sitting in a slot
// of the ark, with its own mounts and ordnance points. Which hull goes in which slot is set by the
// ark's standard variant.
public final class ArkSections {

  private ArkSections() {
  }

  // An ark from a save made before it had sections has none; it gets them unarmed.
  public static void addMissing(FleetMemberAPI m) {
    if (m.getVariant().getStationModules().isEmpty()) {
      fit(m.getVariant(), null);
      m.getStatus().updateNumStatusesFromMember();
    }
  }

  // Gives the variant every section its hull has. One it already had is rebuilt into the new one.
  static void fit(ShipVariantAPI v, CargoAPI cargo) {
    ShipVariantAPI standard = Global.getSettings()
        .getVariant(v.getHullSpec().getBaseHullId() + "_standard");
    for (String slotId : standard.getModuleSlots()) {
      ShipHullSpecAPI hull = standard.getModuleVariant(slotId).getHullSpec();
      boolean had = v.getStationModules().containsKey(slotId);
      ShipVariantAPI from = (had ? v : standard).getModuleVariant(slotId);
      v.setModuleVariant(slotId, rebuilt(from, hull, cargo));
    }
  }

  // A copy of the variant on another hull. A weapon stays in its mount if the new hull has it too;
  // the rest go to cargo.
  static ShipVariantAPI rebuilt(ShipVariantAPI from, ShipHullSpecAPI hull, CargoAPI cargo) {
    ShipVariantAPI v = from.clone();
    v.setOriginalVariant(null);
    v.setSource(VariantSource.REFIT);
    for (String slotId : new ArrayList<String>(v.getFittedWeaponSlots())) {
      WeaponSlotAPI slot = hull.getWeaponSlotAPI(slotId);
      if (slot == null || !slot.weaponFits(v.getWeaponSpec(slotId))) {
        cargo.addWeapons(v.getWeaponId(slotId), 1);
        v.clearSlot(slotId);
      }
    }
    v.setHullSpecAPI(hull);
    return v;
  }
}
