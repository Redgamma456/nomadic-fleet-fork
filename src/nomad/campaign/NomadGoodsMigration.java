package nomad.campaign;

import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.fleet.FleetMemberAPI;
import com.fs.starfarer.api.util.Misc;

import nomad.NomadStrings;
import nomad.campaign.econ.Commod;
import nomad.campaign.econ.model.GoodsMigration;
import nomad.campaign.econ.model.WorkState;
import nomad.data.NomadColony;
import nomad.data.NomadFleetData;

// The commodities rework's migration (#22), run on load while NomadFleetData.goodsModel is 0.
// The Flotilla's flags and amounts keep their meaning (In = Take from cargo, Out = Output to
// cargo). Each ship's old targets are added to the stockpile amounts; its flags are dropped (the
// orders are fleet-wide now); its stock stays aboard and is handed over at its first tick.
// Logistics Offices are removed and refunded in full; the cargo shares are dropped. If a step
// throws, goodsModel stays 0 and the next load tries again; each step is safe to run twice.
public final class NomadGoodsMigration {

  private NomadGoodsMigration() {
  }

  public static void run(NomadFleetData data) {
    // The refunds go to the player's credits: without a player fleet, wait for the next load.
    if (data == null || data.getGoodsModel() >= 1 || Global.getSector() == null
        || Global.getSector().getPlayerFleet() == null) {
      return;
    }
    try {
      retireOffices(data);
      Map<String, Float> amounts = new LinkedHashMap<String, Float>();
      for (String good : Commod.STORED) {
        amounts.put(good, Float.valueOf(data.getStoreTarget(good)));
      }
      for (NomadColony c : data.getColonies().values()) {
        GoodsMigration.addTargets(amounts, c.takeOldTargets());
      }
      for (Map.Entry<String, Float> e : amounts.entrySet()) {
        if (e.getValue().floatValue() != data.getStoreTarget(e.getKey())) {
          data.setStoreTarget(e.getKey(), e.getValue().floatValue());
        }
      }
      data.dropCargoShares();
      data.setGoodsModel(1);
      data.markChanged();
      log("the commodities rework's migration is done");
    } catch (RuntimeException e) {
      Global.getLogger(NomadGoodsMigration.class).warn("Nomad Flotilla: the commodities"
          + " migration failed; it runs again at the next load", e);
    }
  }

  // Offices on each colony, on ships that carry Works while not centralised, and on the
  // Flotilla itself (a console or a mod could put one there).
  private static void retireOffices(NomadFleetData data) {
    for (NomadColony c : data.getColonies().values()) {
      retire(data, c.getWorks(), c.getShipName());
    }
    for (Map.Entry<String, List<WorkState>> e : data.getCarriedWorks().entrySet()) {
      retire(data, e.getValue(), shipName(e.getKey()));
    }
    retire(data, data.getWorkStates(), flotillaName());
  }

  // Each office is refunded and taken out together, so a retry can't pay it twice; the history
  // line comes last.
  private static void retire(NomadFleetData data, List<WorkState> works, String where) {
    for (Iterator<WorkState> it = works.iterator(); it.hasNext();) {
      WorkState w = it.next();
      if (!GoodsMigration.isOffice(w)) {
        continue;
      }
      float credits = GoodsMigration.officeRefund(w);
      NomadModel.charge(-credits);
      it.remove();
      data.markChanged();
      String amount = Misc.getWithDGS(credits);
      log("retired the Intership Logistics Office (size " + w.size + ", building to "
          + w.buildTo + ") aboard " + where + "; refunded " + amount + " credits");
      NomadHistory.add(data, NomadStrings.get("nomad_goods", "gd_hist_office_retired",
          String.valueOf(where), amount));
    }
  }

  private static String shipName(String memberId) {
    FleetMemberAPI m = NomadColonies.member(NomadColonies.playerFleet(), memberId);
    return m != null ? m.getShipName() : flotillaName();
  }

  private static String flotillaName() {
    return NomadStrings.get("nomad_flotilla", "ui4_bar_flotilla");
  }

  private static void log(String what) {
    Global.getLogger(NomadGoodsMigration.class).info("Nomad Flotilla: " + what);
  }
}
