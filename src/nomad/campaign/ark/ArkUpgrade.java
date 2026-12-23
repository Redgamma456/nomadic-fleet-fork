package nomad.campaign.ark;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;

import org.json.JSONException;
import org.json.JSONObject;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.CargoAPI;
import com.fs.starfarer.api.combat.ShipHullSpecAPI;
import com.fs.starfarer.api.combat.ShipVariantAPI;
import com.fs.starfarer.api.fleet.FleetMemberAPI;
import com.fs.starfarer.api.impl.campaign.DModManager;
import com.fs.starfarer.api.loading.VariantSource;
import com.fs.starfarer.api.loading.WeaponSlotAPI;

import nomad.NomadStrings;
import nomad.campaign.NomadColonies;
import nomad.campaign.NomadHistory;
import nomad.data.NomadColony;
import nomad.data.NomadFleetData;

// Rebuilding the ark into its next stage (#46). The stages and what each costs are
// nomad_ark_upgrades in settings.json. The ship needs every d-mod repaired first, in the game's
// own refit screen. Then the materials are handed in from the player's cargo, bit by bit, since the
// later stages need more than the fleet can carry at once; what is in is kept with the ship's
// colony. With all of it in, the credits are paid and the ship changes hull on the spot. It stays
// the same fleet member, so its colony, captain and name stay with it.
public final class ArkUpgrade {

  private ArkUpgrade() {
  }

  public static final class Step {

    public final String hullId;
    public final float credits;
    public final Map<String, Float> goods = new LinkedHashMap<String, Float>();

    Step(String hullId, float credits) {
      this.hullId = hullId;
      this.credits = credits;
    }

    public ShipHullSpecAPI hull() {
      return Global.getSettings().getHullSpec(hullId);
    }
  }

  // The ship's next stage; null if it has none.
  public static Step next(FleetMemberAPI m) {
    ShipHullSpecAPI spec = m == null ? null : m.getHullSpec();
    if (spec == null) {
      return null;
    }
    try {
      JSONObject all = Global.getSettings().getJSONObject("nomad_ark_upgrades");
      // A hull with d-mods has its own id; its base hull id is still the table's.
      JSONObject row = all.optJSONObject(spec.getHullId());
      if (row == null) {
        row = all.optJSONObject(spec.getBaseHullId());
      }
      if (row == null) {
        return null;
      }
      Step s = new Step(row.getString("to"), (float) row.getDouble("credits"));
      JSONObject goods = row.getJSONObject("goods");
      for (Iterator<?> i = goods.keys(); i.hasNext();) {
        String good = (String) i.next();
        s.goods.put(good, Float.valueOf((float) goods.getDouble(good)));
      }
      return s;
    } catch (JSONException e) {
      Global.getLogger(ArkUpgrade.class).error("Nomad Flotilla: nomad_ark_upgrades in"
          + " settings.json can't be read", e);
      return null;
    }
  }

  public static int dmods(FleetMemberAPI m) {
    return DModManager.getNumDMods(m.getVariant());
  }

  private static float left(NomadColony c, Step s, String good) {
    return Math.max(0f, s.goods.get(good).floatValue() - c.handedIn(good));
  }

  public static boolean allIn(NomadColony c, Step s) {
    for (String good : s.goods.keySet()) {
      if (left(c, s, good) > 0f) {
        return false;
      }
    }
    return true;
  }

  // What the player's cargo holds of the goods still needed, in whole units.
  public static Map<String, Float> offer(NomadColony c, Step s) {
    Map<String, Float> out = new LinkedHashMap<String, Float>();
    CargoAPI cargo = cargo();
    for (String good : s.goods.keySet()) {
      float n = cargo == null ? 0f
          : (float) Math.floor(Math.min(left(c, s, good), cargo.getCommodityQuantity(good)));
      if (n > 0f) {
        out.put(good, Float.valueOf(n));
      }
    }
    return out;
  }

  public static boolean canPay(Step s) {
    CargoAPI cargo = cargo();
    return cargo != null && cargo.getCredits().get() >= s.credits;
  }

  public static void handIn(NomadFleetData data, NomadColony c, FleetMemberAPI m) {
    Step s = next(m);
    if (s == null || dmods(m) > 0) {
      return;
    }
    for (Map.Entry<String, Float> e : offer(c, s).entrySet()) {
      cargo().removeCommodity(e.getKey(), e.getValue().floatValue());
      c.handIn(e.getKey(), e.getValue().floatValue());
    }
    data.markChanged();
  }

  public static void upgrade(NomadFleetData data, NomadColony c, FleetMemberAPI m) {
    Step s = next(m);
    if (s == null || dmods(m) > 0 || !allIn(c, s) || !canPay(s)) {
      return;
    }
    CargoAPI cargo = cargo();
    cargo.getCredits().subtract(s.credits);
    c.clearHandedIn();

    ShipHullSpecAPI hull = s.hull();
    ShipVariantAPI v = m.getVariant().clone();
    v.setOriginalVariant(null);
    v.setSource(VariantSource.REFIT);
    // A weapon stays in its mount if the new hull has it too; the rest go to cargo.
    for (String slotId : new ArrayList<String>(v.getFittedWeaponSlots())) {
      WeaponSlotAPI slot = hull.getWeaponSlotAPI(slotId);
      if (slot == null || !slot.weaponFits(v.getWeaponSpec(slotId))) {
        cargo.addWeapons(v.getWeaponId(slotId), 1);
        v.clearSlot(slotId);
      }
    }
    v.setHullSpecAPI(hull);
    m.setVariant(v, false, true);
    m.updateStats();
    // The old hull's damage is kept by its own armor cells, which don't match the new one's.
    m.getStatus().repairFully();

    CampaignFleetAPI fleet = NomadColonies.playerFleet();
    fleet.getFleetData().setSyncNeeded();
    fleet.getFleetData().syncIfNeeded();
    fleet.forceSync();
    NomadHistory.add(data, NomadStrings.get("nomad_central", "ct_hist_rebuilt", m.getShipName(),
        hull.getHullName()));
    data.markChanged();
  }

  private static CargoAPI cargo() {
    CampaignFleetAPI fleet = NomadColonies.playerFleet();
    return fleet == null ? null : fleet.getCargo();
  }
}
