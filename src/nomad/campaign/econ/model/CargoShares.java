package nomad.campaign.econ.model;

import java.util.LinkedHashMap;
import java.util.Map;

// Which stores' goods sit in the fleet's cargo (Marcus 2026-12-23: cargo stays free for every
// store, but it no longer carries goods from one store to another; that takes a Logistics
// Office). Per store id and good: how much of the cargo that store sent Out. A store's In may
// take what you put in cargo yourself and what it sent Out itself, never another store's share.
public final class CargoShares {

  private CargoShares() {
  }

  // The fleet used or sold `used` units of a good since the stores last moved any: the stores'
  // shares go first, each in proportion. After that the shares never add up to more than the
  // cargo holds.
  public static void settle(Map<String, Map<String, Float>> shares, String good, float used,
      float inCargo) {
    float total = total(shares, good);
    if (total <= 0f) {
      return;
    }
    float left = Math.max(0f, Math.min(total - Math.max(0f, used), Math.max(0f, inCargo)));
    float scale = left / total;
    for (Map<String, Float> store : shares.values()) {
      Float had = store.get(good);
      if (had != null) {
        store.put(good, Float.valueOf(had.floatValue() * scale));
      }
    }
  }

  // What the other stores hold of a good in cargo.
  public static float othersHold(Map<String, Map<String, Float>> shares, String storeId,
      String good) {
    float held = 0f;
    for (Map.Entry<String, Map<String, Float>> e : shares.entrySet()) {
      if (!e.getKey().equals(storeId)) {
        held += value(e.getValue(), good);
      }
    }
    return held;
  }

  // A store sent units Out to cargo.
  public static void sent(Map<String, Map<String, Float>> shares, String storeId, String good,
      float units) {
    if (!(units > 0f)) {
      return;
    }
    Map<String, Float> store = store(shares, storeId);
    store.put(good, Float.valueOf(value(store, good) + units));
  }

  // A store's In took units from cargo: its own share goes first.
  public static void took(Map<String, Map<String, Float>> shares, String storeId, String good,
      float units) {
    Map<String, Float> store = shares.get(storeId);
    if (store == null || !(units > 0f)) {
      return;
    }
    float own = value(store, good);
    if (own > 0f) {
      store.put(good, Float.valueOf(Math.max(0f, own - units)));
    }
  }

  public static float total(Map<String, Map<String, Float>> shares, String good) {
    float total = 0f;
    for (Map<String, Float> store : shares.values()) {
      total += value(store, good);
    }
    return total;
  }

  private static Map<String, Float> store(Map<String, Map<String, Float>> shares, String id) {
    Map<String, Float> store = shares.get(id);
    if (store == null) {
      store = new LinkedHashMap<String, Float>();
      shares.put(id, store);
    }
    return store;
  }

  private static float value(Map<String, Float> m, String good) {
    Float v = m == null ? null : m.get(good);
    return v == null ? 0f : v.floatValue();
  }
}
