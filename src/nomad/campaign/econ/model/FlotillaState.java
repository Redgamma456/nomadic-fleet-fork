package nomad.campaign.econ.model;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class FlotillaState {

  public float residents;
  public float space;
  public float berths;
  public float foundingSpace;
  // Free pops and Space the centralised ships in the fleet lend this tick. Not saved.
  public float lentPops;
  public float lentSpace;
  // Housing that centralised ships don't use themselves, lent to the Flotilla (not saved).
  public float lentBerths;
  // On a centralised ship: the pops it lends the Flotilla this tick. The Flotilla pays their
  // upkeep, so the ship's own upkeep leaves them out (Marcus). Not saved.
  public float lentOut;
  // On the Flotilla: upkeep goods the centralised ships hold past what they keep, which the
  // Flotilla's upkeep may take when its own store runs short. Not saved.
  public Map<String, Float> shipSpare = new LinkedHashMap<String, Float>();

  public boolean normalOrStory;
  public boolean storyDifficulty;
  public boolean paused;
  public boolean priorPaused;
  public boolean detached;
  public float detachedSuppliesPerMonth;
  public Upkeep.Tier priorTier;
  public boolean migrantsOff;

  public List<WorkState> works = new ArrayList<WorkState>();
  public List<String> items = new ArrayList<String>();
  public List<String> furnishings = new ArrayList<String>();
  public List<Prereqs.Reading> prereqs = new ArrayList<Prereqs.Reading>();

  public Map<String, Float> stock = new LinkedHashMap<String, Float>();
  public Map<String, Float> target = new LinkedHashMap<String, Float>();
  public Map<String, Integer> flags = new LinkedHashMap<String, Integer>();
  public Map<String, Float> cargoSpare = new LinkedHashMap<String, Float>();
  // What your cargo (for fuel: your tanks) holds of each good, the fleet reserve included, and
  // the Keep in cargo amount per good. Not saved.
  public Map<String, Float> cargoHeld = new LinkedHashMap<String, Float>();
  public Map<String, Float> keep = new LinkedHashMap<String, Float>();
  public float cargoRoom = Float.POSITIVE_INFINITY;
  public float fuelRoom = Float.POSITIVE_INFINITY;
  public boolean priorCargoFull;
  public boolean priorFuelFull;

  public float fleetMarines;
  public float fleetCrewRoom = Float.POSITIVE_INFINITY;
  public float marinesTarget = Float.NaN;
  public float marinesPending;

  public Mining.Site site = Mining.Site.NONE;

  public float foundryPointsWanted;
  public float foundryPointsNeedBench;
  public float suppliesOwed;

  public float elapsedDays;
  public int ticksPerMonth = 10;

  public float stock(String good) {
    Float v = stock.get(good);
    return v == null ? 0f : v.floatValue();
  }

  public float target(String good) {
    Float v = target.get(good);
    return v == null ? 0f : v.floatValue();
  }

  public int flags(String good) {
    return StoreFlags.of(flags.get(good));
  }

  public float cargoSpare(String good) {
    Float v = cargoSpare.get(good);
    return v == null ? 0f : v.floatValue();
  }

  public float cargoHeld(String good) {
    Float v = cargoHeld.get(good);
    return v == null ? 0f : v.floatValue();
  }

  public float keep(String good) {
    Float v = keep.get(good);
    return v == null ? 0f : Math.max(0f, v.floatValue());
  }

  // What Take from cargo and Sell from cargo may use: cargo above the fleet reserve, and with
  // Keep in cargo above the Keep amount too.
  public float cargoTakeable(String good) {
    float spare = cargoSpare(good);
    if (StoreFlags.cargo(flags(good)) == StoreFlags.Cargo.KEEP) {
      spare = Math.min(spare, cargoHeld(good) - keep(good));
    }
    return Math.max(0f, spare);
  }

  public List<String> installedItems() {
    if (furnishings.isEmpty()) {
      return items;
    }
    List<String> out = new ArrayList<String>(items);
    out.removeAll(furnishings);
    return out;
  }

  public WorkState work(String id) {
    for (WorkState w : works) {
      if (w.id != null && w.id.equals(id)) {
        return w;
      }
    }
    return null;
  }

  public boolean flagsAct() {
    return !detached && !paused;
  }

  public FlotillaState copy() {
    FlotillaState c = new FlotillaState();
    c.residents = residents;
    c.space = space;
    c.berths = berths;
    c.foundingSpace = foundingSpace;
    c.lentPops = lentPops;
    c.lentSpace = lentSpace;
    c.lentBerths = lentBerths;
    c.lentOut = lentOut;
    c.shipSpare.putAll(shipSpare);
    c.normalOrStory = normalOrStory;
    c.storyDifficulty = storyDifficulty;
    c.paused = paused;
    c.priorPaused = priorPaused;
    c.detached = detached;
    c.detachedSuppliesPerMonth = detachedSuppliesPerMonth;
    c.priorTier = priorTier;
    c.migrantsOff = migrantsOff;
    for (WorkState w : works) {
      c.works.add(w.copy());
    }
    c.items.addAll(items);
    c.furnishings.addAll(furnishings);
    c.prereqs.addAll(prereqs);
    c.stock.putAll(stock);
    c.target.putAll(target);
    c.flags.putAll(flags);
    c.cargoSpare.putAll(cargoSpare);
    c.cargoHeld.putAll(cargoHeld);
    c.keep.putAll(keep);
    c.cargoRoom = cargoRoom;
    c.fuelRoom = fuelRoom;
    c.priorCargoFull = priorCargoFull;
    c.priorFuelFull = priorFuelFull;
    c.fleetMarines = fleetMarines;
    c.fleetCrewRoom = fleetCrewRoom;
    c.marinesTarget = marinesTarget;
    c.marinesPending = marinesPending;
    c.site = site;
    c.foundryPointsWanted = foundryPointsWanted;
    c.foundryPointsNeedBench = foundryPointsNeedBench;
    c.suppliesOwed = suppliesOwed;
    c.elapsedDays = elapsedDays;
    c.ticksPerMonth = ticksPerMonth;
    return c;
  }
}
