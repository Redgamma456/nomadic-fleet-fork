package nomad.campaign.econ.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import nomad.campaign.econ.Commod;

// Intership Logistics Office transfers (Marcus 2026-12-23), planned once per economy tick before
// the stores tick. A store below its target with In takes from stores above their target with
// Out, through an office:
// - ship and Flotilla, either way: the ship's office;
// - ship and ship: the sending ship's office, else the receiving ship's.
// Each office moves no more than its share of the month's limit, all goods together. Food goes
// first, then the goods the receiving store's Works use, then the rest. Whole units only.
public final class Logistics {

  private Logistics() {
  }

  public static final class Store {

    public final String id;
    public final boolean flotilla;
    public final Map<String, Float> stock = new LinkedHashMap<String, Float>();
    public final Map<String, Float> target = new LinkedHashMap<String, Float>();
    public final Map<String, Integer> flags = new LinkedHashMap<String, Integer>();
    // Goods this store's Works use.
    public final Set<String> inputs = new LinkedHashSet<String>();
    // Units this store's office can still move this tick; 0 with no office running.
    public float office;

    public Store(String id, boolean flotilla) {
      this.id = id;
      this.flotilla = flotilla;
    }

    float stock(String good) {
      Float v = stock.get(good);
      return v == null ? 0f : v.floatValue();
    }

    float target(String good) {
      Float v = target.get(good);
      return v == null ? 0f : v.floatValue();
    }

    boolean has(String good, int flag) {
      Integer v = flags.get(good);
      return v != null && StoreFlags.has(v.intValue(), flag);
    }

    float wants(String good) {
      if (!has(good, StoreFlags.IN)) {
        return 0f;
      }
      return Math.max(0f, (float) Math.floor(target(good)) - Stores.whole(stock(good)));
    }

    float spares(String good) {
      if (!has(good, StoreFlags.OUT)) {
        return 0f;
      }
      return Math.max(0f, Stores.whole(stock(good)) - (float) Math.ceil(target(good)));
    }
  }

  public static final class Move {

    public final String from;
    public final String to;
    public final String good;
    public final String office;
    public final float units;

    Move(String from, String to, String good, String office, float units) {
      this.from = from;
      this.to = to;
      this.good = good;
      this.office = office;
      this.units = units;
    }
  }

  private static final class Need {
    final Store to;
    final String good;
    final int rank;
    final int order;

    Need(Store to, String good, int rank, int order) {
      this.to = to;
      this.good = good;
      this.rank = rank;
      this.order = order;
    }
  }

  // Changes the stores' stock and offices as it plans; returns the moves made.
  public static List<Move> plan(List<Store> stores, List<String> goods) {
    List<Need> needs = new ArrayList<Need>();
    int order = 0;
    for (String good : goods) {
      for (Store to : stores) {
        if (to.wants(good) >= 1f) {
          int rank = Commod.FOOD.equals(good) ? 0 : to.inputs.contains(good) ? 1 : 2;
          needs.add(new Need(to, good, rank, order++));
        }
      }
    }
    Collections.sort(needs, new Comparator<Need>() {
      @Override
      public int compare(Need a, Need b) {
        return a.rank != b.rank ? Integer.compare(a.rank, b.rank) : Integer.compare(a.order, b.order);
      }
    });
    List<Move> moves = new ArrayList<Move>();
    for (Need need : needs) {
      for (Store from : stores) {
        float want = need.to.wants(need.good);
        if (want < 1f) {
          break;
        }
        if (from == need.to) {
          continue;
        }
        Store office = office(from, need.to);
        if (office == null) {
          continue;
        }
        float units = (float) Math.floor(Math.min(want,
            Math.min(from.spares(need.good), office.office)));
        if (units < 1f) {
          continue;
        }
        from.stock.put(need.good, Float.valueOf(from.stock(need.good) - units));
        need.to.stock.put(need.good, Float.valueOf(need.to.stock(need.good) + units));
        office.office -= units;
        moves.add(new Move(from.id, need.to.id, need.good, office.id, units));
      }
    }
    return moves;
  }

  // The office a move between two stores goes through, or null if there is none.
  static Store office(Store from, Store to) {
    if (to.flotilla) {
      return from.office >= 1f ? from : null;
    }
    if (from.flotilla) {
      return to.office >= 1f ? to : null;
    }
    if (from.office >= 1f) {
      return from;
    }
    return to.office >= 1f ? to : null;
  }
}
