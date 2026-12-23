package nomad.campaign;

import java.util.Map;

import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.CargoAPI;

import nomad.campaign.econ.Commod;
import nomad.campaign.econ.model.CargoShares;
import nomad.data.NomadFleetData;

// Glue for CargoShares: the fleet's cargo stays free for every store, but a store's In may not
// take what another store sent Out (Marcus 2026-12-23). Goods you put in cargo yourself, and
// goods moved by hand, belong to no store.
public final class NomadCargoShares {

  private NomadCargoShares() {
  }

  public static final String FLOTILLA = "flotilla";

  // Before an economy tick: what the fleet used or sold since the last tick's moves comes off the
  // stores' shares first.
  public static void beforeTick(NomadFleetData data, CampaignFleetAPI fleet) {
    CargoAPI cargo = cargo(fleet);
    if (data == null || cargo == null) {
      return;
    }
    Map<String, Map<String, Float>> shares = data.getCargoShares();
    Map<String, Float> last = data.getLastCargo();
    for (String good : Commod.STORED) {
      float now = cargo.getCommodityQuantity(good);
      Float was = last.get(good);
      float used = was == null ? 0f : Math.max(0f, was.floatValue() - now);
      CargoShares.settle(shares, good, used, now);
    }
  }

  // After every store has moved its goods: the cargo to count the next tick's use from.
  public static void afterTick(NomadFleetData data, CampaignFleetAPI fleet) {
    CargoAPI cargo = cargo(fleet);
    if (data == null || cargo == null) {
      return;
    }
    Map<String, Float> last = data.getLastCargo();
    for (String good : Commod.STORED) {
      last.put(good, Float.valueOf(cargo.getCommodityQuantity(good)));
    }
  }

  // The cargo a store's In may take: the spare less what the other stores hold.
  public static float spareFor(NomadFleetData data, String storeId, String good, float spare) {
    if (data == null) {
      return spare;
    }
    return Math.max(0f, spare - CargoShares.othersHold(data.getCargoShares(), storeId, good));
  }

  // A store's moves this tick: Out adds to its share, In takes back its own share first.
  public static void record(NomadFleetData data, String storeId, Map<String, Float> toCargo,
      Map<String, Float> fromCargo) {
    if (data == null) {
      return;
    }
    Map<String, Map<String, Float>> shares = data.getCargoShares();
    for (Map.Entry<String, Float> e : fromCargo.entrySet()) {
      CargoShares.took(shares, storeId, e.getKey(), e.getValue().floatValue());
    }
    for (Map.Entry<String, Float> e : toCargo.entrySet()) {
      CargoShares.sent(shares, storeId, e.getKey(), e.getValue().floatValue());
    }
  }

  private static CargoAPI cargo(CampaignFleetAPI fleet) {
    return fleet == null || !fleet.isPlayerFleet() ? null : fleet.getCargo();
  }
}
