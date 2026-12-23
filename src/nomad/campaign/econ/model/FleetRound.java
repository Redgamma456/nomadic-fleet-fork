package nomad.campaign.econ.model;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import nomad.campaign.econ.Commod;
import nomad.campaign.econ.EconConstants;

// One economy tick for the whole fleet (the commodities rework, #22). The ships tick first, in
// colony order: each draws its working stock, runs and hands over what it holds above it. The
// stockpile in memory changes after each ship, so the next ship sees what is left. Then the
// Flotilla ticks with the ships' output arriving in its stockpile.
//
// While the Flotilla sails with you, the ships draw from and hand over to the stockpile, and a
// preview of the Flotilla first finds the goods its stockpile can't take more of (shut). While
// it is detached or paused the ships are in cargo mode: your cargo stands in for the stockpile.
public final class FleetRound {

  public final TickSheet flotilla;
  // The ships' sheets, in the order given.
  public final List<TickSheet> ships;

  private FleetRound(TickSheet flotilla, List<TickSheet> ships) {
    this.flotilla = flotilla;
    this.ships = ships;
  }

  public static FleetRound run(FlotillaState flotilla, List<FlotillaState> ships,
      WorkCatalog catalog, Rules k, EconConstants shared) {
    boolean inReach = flotilla.flagsAct();
    Map<String, Stores.Outlet> shut = new LinkedHashMap<String, Stores.Outlet>();
    float[] housed = new float[ships.size()];
    if (inReach && !ships.isEmpty()) {
      TickSheet p = FlotillaTick.preview(flotilla.copy(), catalog, k, shared);
      shut = shut(p);
      housed = housed(p, ships, catalog, shared);
    }
    Map<String, Float> arriving = new LinkedHashMap<String, Float>();
    List<TickSheet> sheets = new ArrayList<TickSheet>();
    Map<String, Float> cargoMoved = new LinkedHashMap<String, Float>();
    for (int i = 0; i < ships.size(); i++) {
      FlotillaState ship = ships.get(i);
      ship.ship = true;
      ship.housedOut = housed[i];
      ship.toStockpile = inReach;
      ship.supply.clear();
      ship.shut.clear();
      if (inReach) {
        ship.supply.putAll(flotilla.stock);
        ship.shut.putAll(shut);
      }
      afterCargo(ship, cargoMoved);
      TickSheet t = FlotillaTick.tick(ship, catalog, k, shared);
      sheets.add(t);
      // Housing the ship's pops grew into this tick is no longer free to lend (#21).
      flotilla.lentBerths = Math.max(0f,
          flotilla.lentBerths - Math.max(0f, t.residents - ship.residents));
      if (inReach) {
        for (Map.Entry<String, Float> e : t.drawn.entrySet()) {
          flotilla.stock.put(e.getKey(),
              Float.valueOf(Math.max(0f, flotilla.stock(e.getKey()) - e.getValue().floatValue())));
        }
        add(arriving, t.delivered);
      }
      add(cargoMoved, GlueRules.cargoNet(t));
      // The autoforge's queue is shared: what this ship's Drydock made, no one else needs to (#53).
      if (t.foundryPoints > 0f) {
        forged(flotilla, t);
        for (FlotillaState later : ships.subList(i + 1, ships.size())) {
          forged(later, t);
        }
      }
    }
    flotilla.arriving.clear();
    flotilla.arriving.putAll(arriving);
    afterCargo(flotilla, cargoMoved);
    return new FleetRound(FlotillaTick.tick(flotilla, catalog, k, shared), sheets);
  }

  private static void forged(FlotillaState s, TickSheet t) {
    s.foundryPointsWanted = Math.max(0f, s.foundryPointsWanted - t.foundryPoints);
  }

  // The goods a stockpile can't take more of, read from a preview of the Flotilla.
  public static Map<String, Stores.Outlet> shut(TickSheet flotillaPreview) {
    Map<String, Stores.Outlet> out = new LinkedHashMap<String, Stores.Outlet>();
    for (String good : Commod.STORED) {
      Stores.Outlet reading = Stores.outlet(flotillaPreview, good);
      if (reading.shut()) {
        out.put(good, reading);
      }
    }
    return out;
  }

  // Each ship's Housing the Flotilla's pops live in: the Flotilla's pops past its own Housing,
  // placed on the ships in order, each up to its free Housing (with its Dormitory, as it lends).
  public static float[] housed(TickSheet flotillaPreview, List<FlotillaState> ships,
      WorkCatalog catalog, EconConstants shared) {
    float own = flotillaPreview.berths - Math.max(0f, flotillaPreview.s.lentBerths);
    float[] free = new float[ships.size()];
    for (int i = 0; i < free.length; i++) {
      FlotillaState ship = ships.get(i);
      free[i] = Residents.ownBerths(ship, catalog, shared) - ship.residents;
    }
    return Residents.housedOut(flotillaPreview.residents - own, free);
  }

  // Cargo the ships before this one moved this tick (above 0 went to cargo).
  private static void afterCargo(FlotillaState s, Map<String, Float> moved) {
    for (Map.Entry<String, Float> e : moved.entrySet()) {
      String good = e.getKey();
      float units = e.getValue().floatValue();
      s.cargoHeld.put(good, Float.valueOf(Math.max(0f, s.cargoHeld(good) + units)));
      s.cargoSpare.put(good, Float.valueOf(Math.max(0f, s.cargoSpare(good) + units)));
      if (Stores.inTanks(good)) {
        s.fuelRoom -= units;
      } else {
        s.cargoRoom -= units;
      }
    }
  }

  private static void add(Map<String, Float> into, Map<String, Float> from) {
    for (Map.Entry<String, Float> e : from.entrySet()) {
      if (e.getValue() == null) {
        continue;
      }
      Float had = into.get(e.getKey());
      into.put(e.getKey(),
          Float.valueOf((had == null ? 0f : had.floatValue()) + e.getValue().floatValue()));
    }
  }
}
