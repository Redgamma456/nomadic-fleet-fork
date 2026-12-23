package nomad.campaign.econ.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import nomad.campaign.econ.Commod;

public final class Mining {

  private static final float DAY_EPS = 1e-3f;

  private Mining() {
  }

  public static final class Body {

    public final String name;
    public final float distance;
    public final Map<String, Float> tiers;
    public final boolean surveyed;

    public Body(String name, float distance, Map<String, Float> tiers) {
      this(name, distance, tiers, true);
    }

    public Body(String name, float distance, Map<String, Float> tiers, boolean surveyed) {
      this.name = name == null ? "" : name;
      this.distance = distance;
      this.tiers = Collections.unmodifiableMap(new LinkedHashMap<String, Float>(
          tiers == null ? Collections.<String, Float>emptyMap() : tiers));
      this.surveyed = surveyed;
    }

    public boolean minable() {
      if (!surveyed) {
        return false;
      }
      for (Float t : tiers.values()) {
        if (t != null && t.floatValue() > 0f) {
          return true;
        }
      }
      return false;
    }
  }

  public static final class Sources {

    public static final Sources HYPERSPACE = new Sources(true, false, null);

    public final boolean hyperspace;
    public final boolean asteroids;
    public final List<Body> bodies;

    public Sources(boolean hyperspace, boolean asteroids, List<Body> bodies) {
      this.hyperspace = hyperspace;
      this.asteroids = asteroids;
      this.bodies = Collections.unmodifiableList(new ArrayList<Body>(
          bodies == null ? Collections.<Body>emptyList() : bodies));
    }
  }

  public static final class Site {

    public static final Site NONE = new Site(null, null);

    public final Body inRange;
    public final Body system;

    public Site(Body inRange, Body system) {
      this.inRange = inRange;
      this.system = system;
    }

    public Site withInRange(Body body) {
      return new Site(body, system);
    }
  }

  // The raw goods a rig can dig up, and what a month of them is worth here.
  public static float remoteValue(Body body, WorkSize rig, Map<String, Float> prices, Rules k) {
    float v = 0f;
    if (rig == null || body == null || !body.minable()) {
      return v;
    }
    for (Map.Entry<String, Float> e : points(body.tiers, k.remotePoints).entrySet()) {
      v += rig.mined(e.getKey(), e.getValue().floatValue()) * get(prices, e.getKey());
    }
    return v;
  }

  public static Body best(List<Body> bodies, WorkSize rig, Map<String, Float> prices, Rules k) {
    if (bodies == null) {
      return null;
    }
    Body best = null;
    float bestValue = 0f;
    for (Body b : bodies) {
      if (b == null || !b.minable()) {
        continue;
      }
      float v = remoteValue(b, rig, prices, k);
      if (best == null) {
        best = b;
        bestValue = v;
        continue;
      }
      float slack = 1e-5f * Math.max(1f, Math.max(Math.abs(v), Math.abs(bestValue)));
      if (v > bestValue + slack || (Math.abs(v - bestValue) <= slack
          && b.distance < best.distance)) {
        best = b;
        bestValue = v;
      }
    }
    return best;
  }

  public static Body asteroids(Rules k) {
    Map<String, Float> tiers = new LinkedHashMap<String, Float>();
    tiers.put(Commod.ORE, Float.valueOf(k.remoteAsteroidTier));
    return new Body("", 0f, tiers);
  }

  public static Body systemBody(Sources src, WorkSize rig, Map<String, Float> prices, Rules k) {
    if (src == null || src.hyperspace) {
      return null;
    }
    Body b = best(src.bodies, rig, prices, k);
    if (b != null) {
      return b;
    }
    return src.asteroids ? asteroids(k) : null;
  }

  // Deposits in points (#54): what each adds to the size of the Work that mines it, with `more`
  // on top (below zero for remote mining).
  public static Map<String, Float> points(Map<String, Float> tiers, float more) {
    Map<String, Float> out = new LinkedHashMap<String, Float>();
    for (Map.Entry<String, Float> e : tiers.entrySet()) {
      if (e.getValue() != null && e.getValue().floatValue() > 0f) {
        out.put(e.getKey(), Float.valueOf(Points.deposit(e.getValue().floatValue()) + more));
      }
    }
    return out;
  }

  // A Mining Rig's deposits in points: the body in range, and with remote mining on the body
  // picked in the system, k.remotePoints lower. The higher one counts for each good.
  public static Map<String, Float> deposits(Site site, boolean remoteOn, Rules k) {
    if (site == null) {
      return Collections.emptyMap();
    }
    Map<String, Float> out = site.inRange != null && site.inRange.minable()
        ? points(site.inRange.tiers, 0f) : new LinkedHashMap<String, Float>();
    if (remoteOn && site.system != null && site.system.minable()) {
      for (Map.Entry<String, Float> e : points(site.system.tiers, k.remotePoints).entrySet()) {
        Float have = out.get(e.getKey());
        if (have == null || have.floatValue() < e.getValue().floatValue()) {
          out.put(e.getKey(), e.getValue());
        }
      }
    }
    return out;
  }

  private static final List<String> RAWS = java.util.Arrays.asList(Commod.ORE, Commod.RARE_ORE,
      Commod.ORGANICS, Commod.VOLATILES);

  // What a Work that mines has to work with, in points. The industry works the highest deposit
  // of each good in the system (#53, Marcus); an alpha core gives it at least a moderate one of
  // every good, anywhere. An alpha core on a Mining Rig opens the whole system to it.
  public static Map<String, Float> deposits(FlotillaState s, WorkState w, Rules k) {
    if (s == null || w == null) {
      return Collections.emptyMap();
    }
    boolean alpha = Cores.makesMore(w.core);
    boolean industry = Works.MINING_INDUSTRY.equals(w.id);
    if (!industry && !alpha) {
      return deposits(s.site, w.remote, k);
    }
    Map<String, Float> out = points(s.deposits, 0f);
    if (industry && alpha) {
      for (String raw : RAWS) {
        Float have = out.get(raw);
        out.put(raw, Float.valueOf(have == null ? 0f : Math.max(0f, have.floatValue())));
      }
    }
    return out;
  }

  public static boolean remoteTarget(WorkState w) {
    if (w == null) {
      return false;
    }
    return w.remoteSwitching ? !w.remote : w.remote;
  }

  public static boolean remotePress(WorkState w) {
    return w != null && !remoteTarget(w);
  }

  public static boolean remoteStarting(WorkState w) {
    return w != null && w.remoteSwitching && !w.remote;
  }

  public static boolean pressRemote(WorkState w, boolean on) {
    if (w == null || remoteTarget(w) == on) {
      return false;
    }
    if (w.remoteSwitching) {
      w.remoteSwitching = false;
      w.remoteDays = 0f;
      return false;
    }
    if (!on) {
      w.remote = false;
      w.remoteDays = 0f;
      return true;
    }
    w.remoteSwitching = true;
    w.remoteDays = 0f;
    return false;
  }

  public static boolean advanceRemote(WorkState w, float days, Rules k) {
    if (w == null || !w.remoteSwitching || !(days > 0f)) {
      return false;
    }
    w.remoteDays += days;
    float need = w.remote ? 0f : k.remoteOnDays;
    if (w.remoteDays + DAY_EPS < need) {
      return false;
    }
    w.remote = !w.remote;
    w.remoteSwitching = false;
    w.remoteDays = 0f;
    return true;
  }

  public static float remoteDaysLeft(WorkState w, Rules k) {
    if (!remoteStarting(w)) {
      return 0f;
    }
    return Math.max(0f, k.remoteOnDays - w.remoteDays);
  }

  private static float get(Map<String, Float> m, String key) {
    if (m == null) {
      return 0f;
    }
    Float v = m.get(key);
    return v == null ? 0f : v.floatValue();
  }
}
