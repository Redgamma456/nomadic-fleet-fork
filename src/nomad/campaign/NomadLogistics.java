package nomad.campaign;

import java.util.ArrayList;
import java.util.List;

import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.CargoAPI;
import com.fs.starfarer.api.fleet.FleetMemberAPI;

import nomad.campaign.econ.Commod;
import nomad.campaign.econ.model.Logistics;
import nomad.campaign.econ.model.WorkCatalog;
import nomad.campaign.econ.model.WorkSize;
import nomad.campaign.econ.model.WorkState;
import nomad.campaign.econ.model.Works;
import nomad.data.NomadColony;
import nomad.data.NomadFleetData;

// Glue for Logistics: once per economy tick, before the Flotilla and the ships tick, the
// Intership Logistics Offices move goods between the stores (Marcus 2026-12-23).
public final class NomadLogistics {

  private NomadLogistics() {
  }

  public static void run(NomadFleetData data) {
    CampaignFleetAPI fleet = NomadColonies.playerFleet();
    if (data == null || fleet == null || data.getColonies().isEmpty()
        || !NomadColonies.flotillaWithPlayer()) {
      return;
    }
    WorkCatalog catalog = NomadModel.catalog();
    float share = 1f / NomadModel.ticksPerMonth();
    List<Logistics.Store> stores = new ArrayList<Logistics.Store>();
    stores.add(flotilla(data, catalog));
    boolean anyOffice = false;
    for (NomadColony c : data.getColonies().values()) {
      FleetMemberAPI m = NomadColonies.member(fleet, c.getMemberId());
      if (m == null) {
        continue;
      }
      Logistics.Store s = new Logistics.Store(c.getMemberId(), false);
      for (String good : Commod.STORED) {
        s.stock.put(good, Float.valueOf(c.stock(good)));
        s.target.put(good, Float.valueOf(c.target(good)));
        s.flags.put(good, Integer.valueOf(c.flags(good)));
      }
      inputs(s, c.getWorks(), catalog);
      s.office = limit(c, catalog) * share;
      anyOffice |= s.office >= 1f;
      stores.add(s);
    }
    if (!anyOffice) {
      return;
    }
    for (Logistics.Move move : Logistics.plan(stores, Commod.STORED)) {
      change(data, move.from, move.good, -move.units);
      change(data, move.to, move.good, move.units);
      NomadColony office = data.getColony(move.office);
      if (office != null) {
        office.addOfficeMoved(move.units);
      }
    }
    data.markChanged();
  }

  // A ship's office limit a month while it ran last tick, else 0.
  public static float limit(NomadColony c, WorkCatalog catalog) {
    WorkState w = c.work(Works.INTERSHIP_LOGISTICS_OFFICE);
    if (w == null || !w.isBuilt() || w.mothballed || w.suspended || !w.staffed
        || w.prereqUnmet || w.standingDown) {
      return 0f;
    }
    WorkSize row = catalog.size(w.id, w.size);
    return row == null ? 0f : row.param(Works.PARAM_TRANSFER_UNITS, 0f);
  }

  private static Logistics.Store flotilla(NomadFleetData data, WorkCatalog catalog) {
    Logistics.Store s = new Logistics.Store(NomadCargoShares.FLOTILLA, true);
    CargoAPI stores = data.getFlotillaCargo();
    for (String good : Commod.STORED) {
      s.stock.put(good, Float.valueOf(stores.getCommodityQuantity(good)
          + data.getStorageRemainder(good)));
      s.target.put(good, Float.valueOf(data.getStoreTarget(good)));
      s.flags.put(good, Integer.valueOf(data.getStoreFlags(good)));
    }
    inputs(s, data.getWorkStates(), catalog);
    return s;
  }

  private static void inputs(Logistics.Store s, List<WorkState> works, WorkCatalog catalog) {
    for (WorkState w : works) {
      if (w == null || w.id == null || !w.isBuilt() || w.mothballed) {
        continue;
      }
      WorkSize row = catalog.size(w.id, w.size);
      if (row != null) {
        s.inputs.addAll(row.uses.keySet());
      }
    }
  }

  private static void change(NomadFleetData data, String storeId, String good, float units) {
    if (NomadCargoShares.FLOTILLA.equals(storeId)) {
      NomadModel.changeStore(data, good, units);
      return;
    }
    NomadColony c = data.getColony(storeId);
    if (c != null) {
      c.addStock(good, units);
    }
  }
}
