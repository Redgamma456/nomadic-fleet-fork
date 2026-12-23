package nomad.data;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import nomad.campaign.econ.Commod;
import nomad.campaign.econ.model.StoreFlags;
import nomad.campaign.econ.model.WorkState;

// The colony aboard one centralised ship: its own pops, stores and Works, kept in NomadFleetData
// by the ship's fleet member id. Saved by field name like NomadFleetData: add fields, never
// rename or remove one.
public class NomadColony {

  private String memberId;
  private String shipName;
  private float pops;
  // Whole units and remainders together, as the tick keeps them.
  private Map<String, Float> stock;
  private Map<String, Float> targets;
  private Map<String, Integer> flags;
  // Marines in training on the ship's Barracks (part of a marine). Absent in older saves: 0.
  private float marinesPending;
  // Units this ship's Logistics Office moved this month (reset at month end).
  private float officeMoved;
  private List<WorkState> works;
  private int workOrderSeq;
  private String lastUpkeepTier;
  private long lastTickTimestamp;
  private boolean lastCargoFull;
  private boolean lastFuelFull;

  public NomadColony(String memberId, String shipName) {
    this.memberId = memberId;
    this.shipName = shipName;
  }

  public String getMemberId() {
    return memberId;
  }

  public String getShipName() {
    return shipName;
  }

  public void setShipName(String shipName) {
    this.shipName = shipName;
  }

  public float getPops() {
    return pops;
  }

  public void setPops(float pops) {
    this.pops = Math.max(0f, pops);
  }

  public float stock(String good) {
    Float v = stock == null ? null : stock.get(good);
    return v == null ? 0f : v.floatValue();
  }

  public void setStock(Map<String, Float> now) {
    if (stock == null) {
      stock = new LinkedHashMap<String, Float>();
    }
    stock.clear();
    for (Map.Entry<String, Float> e : now.entrySet()) {
      if (e.getValue() != null && e.getValue().floatValue() > 1e-6f) {
        stock.put(e.getKey(), e.getValue());
      }
    }
  }

  public void addStock(String good, float units) {
    if (stock == null) {
      stock = new LinkedHashMap<String, Float>();
    }
    stock.put(good, Float.valueOf(Math.max(0f, stock(good) + units)));
  }

  public float target(String good) {
    Float v = targets == null ? null : targets.get(good);
    return v == null ? 0f : v.floatValue();
  }

  public void setTarget(String good, float units) {
    if (!Commod.STORED.contains(good)) {
      return;
    }
    if (targets == null) {
      targets = new LinkedHashMap<String, Float>();
    }
    targets.put(good, Float.valueOf(Math.max(0f, units)));
  }

  public int flags(String good) {
    return StoreFlags.of(flags == null ? null : flags.get(good));
  }

  public void setFlags(String good, int value) {
    if (!Commod.STORED.contains(good)) {
      return;
    }
    if (flags == null) {
      flags = new LinkedHashMap<String, Integer>();
    }
    flags.put(good, Integer.valueOf(value));
  }

  public float getOfficeMoved() {
    return officeMoved;
  }

  public void addOfficeMoved(float units) {
    officeMoved = Math.max(0f, officeMoved + units);
  }

  public void resetOfficeMoved() {
    officeMoved = 0f;
  }

  public float getMarinesPending() {
    return marinesPending;
  }

  public void setMarinesPending(float pending) {
    marinesPending = Math.max(0f, pending);
  }

  public List<WorkState> getWorks() {
    if (works == null) {
      works = new ArrayList<WorkState>();
    }
    return works;
  }

  public void setWorks(List<WorkState> now) {
    List<WorkState> list = getWorks();
    if (now == list) {
      return;
    }
    list.clear();
    if (now != null) {
      for (WorkState w : now) {
        list.add(w.copy());
      }
    }
  }

  public WorkState work(String workId) {
    for (WorkState w : getWorks()) {
      if (w.id != null && w.id.equals(workId)) {
        return w;
      }
    }
    return null;
  }

  public int nextWorkOrder() {
    return workOrderSeq++;
  }

  public String getLastUpkeepTier() {
    return lastUpkeepTier;
  }

  public void setLastUpkeepTier(String tierKey) {
    this.lastUpkeepTier = tierKey;
  }

  public long getLastTickTimestamp() {
    return lastTickTimestamp;
  }

  public void setLastTickTimestamp(long ts) {
    this.lastTickTimestamp = ts;
  }

  public boolean isLastCargoFull() {
    return lastCargoFull;
  }

  public boolean isLastFuelFull() {
    return lastFuelFull;
  }

  public void setLastHoldFull(boolean cargoFull, boolean fuelFull) {
    this.lastCargoFull = cargoFull;
    this.lastFuelFull = fuelFull;
  }
}
