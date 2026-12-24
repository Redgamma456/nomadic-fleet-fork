package nomad.campaign.econ.model;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import nomad.campaign.econ.Commod;
import nomad.campaign.econ.EconConstants;

public final class Brokerage {

  private Brokerage() {
  }

  // The Grand Exchange (#63, Marcus): an alpha core sells this many times as much, a dealmaker
  // holosuite makes its own credits and those from colonies this many times as much, and each of
  // the two adds this much to the share of the local price its sales keep.
  public static final float ALPHA_UNITS = 2f;
  public static final float DEALMAKER_CREDITS = 1.25f;
  public static final float DEALMAKER_COLONIES = 2f;
  public static final float PRICE_STEP = 0.2f;

  // A tick's sales are split into about this many lots.
  private static final int LOTS = 20;

  private static final String[] SELLERS = { Works.BROKERAGE, Works.GRAND_EXCHANGE };

  // The part of the local price, after tariff, that the Flotilla's sales keep: the usual one,
  // and what the Grand Exchanges add to theirs, averaged over all the units that may be sold.
  public static float priceFrac(TickSheet t) {
    float units = unitsPerMonth(t);
    float over = ownOverPrice(t) + (t.s.detached ? 0f : Math.max(0f, t.s.lentSaleOverPrice));
    return t.shared.creditsSalePriceFrac + (units > 0f ? over / units : 0f);
  }

  // What a running Grand Exchange earns from the colonies in the system, whatever its size.
  public static float fromColonies(TickSheet t) {
    TickSheet.WorkRun run = t.run(Works.GRAND_EXCHANGE);
    return run == null || run.def == null || run.status != WorkStatus.RUNNING ? 0f
        : run.def.param(Works.PARAM_TRADE_CREDITS, 0f) * Math.max(0f, t.s.tradeSize);
  }

  public static float unitsPerMonth(WorkSize def, float efficiency) {
    return def == null ? 0f : Math.max(0f, def.param(Works.PARAM_SALE_UNITS, 0f) * efficiency);
  }

  public static float feeEfficiency(float efficiency, Rules k) {
    if (efficiency <= 1f) {
      return Math.max(0f, efficiency);
    }
    return 1f + (efficiency - 1f) * Math.max(0f, k.brokerageBonusShare);
  }

  public static float creditsPerMonth(WorkSize def, float efficiency, List<String> items,
      boolean normalOrStory, Rules k, EconConstants shared) {
    if (def == null) {
      return 0f;
    }
    return Math.max(0f, def.makes(Works.CREDITS) * feeEfficiency(efficiency, k)
        * k.productionMult);
  }

  public static boolean runs(TickSheet t) {
    return runs(t, Works.BROKERAGE);
  }

  private static boolean runs(TickSheet t, String workId) {
    if (t.s.paused || t.efficiency <= 0f) {
      return false;
    }
    TickSheet.WorkRun run = t.run(workId);
    if (run == null || run.def == null) {
      return false;
    }
    return run.status == WorkStatus.RUNNING;
  }

  // Units a month this sheet's own Works may sell: its Brokerage and its Grand Exchange (#63),
  // each while it runs and there is a colony here to buy (#65).
  public static float ownUnits(TickSheet t) {
    float units = 0f;
    for (String id : SELLERS) {
      units += units(t, id);
    }
    return units;
  }

  // Those units, each times what its seller adds to the usual share.
  public static float ownOverPrice(TickSheet t) {
    float over = 0f;
    for (String id : SELLERS) {
      float units = units(t, id);
      over += units > 0f ? units * t.run(id).def.param(Works.PARAM_SALE_PRICE, 0f) : 0f;
    }
    return over;
  }

  public static float units(TickSheet t, String workId) {
    if (!runs(t, workId) || t.s.buyers.isEmpty()) {
      return 0f;
    }
    return unitsPerMonth(t.run(workId).def, t.efficiency);
  }

  // Units a month the Flotilla's sell steps may sell: its own, plus those the ships pool with it.
  public static float unitsPerMonth(TickSheet t) {
    if (t.s.paused) {
      return 0f;
    }
    return ownUnits(t) + (t.s.detached ? 0f : Math.max(0f, t.s.lentSaleUnits));
  }

  // A Brokerage, own or lent, sells for the Flotilla this tick.
  public static boolean sells(TickSheet t) {
    return unitsPerMonth(t) > 0f;
  }

  public static float capacity(TickSheet t) {
    return unitsPerMonth(t) * t.stepFrac;
  }

  static void pay(TickSheet t) {
    if (!runs(t)) {
      return;
    }
    TickSheet.WorkRun run = t.run(Works.BROKERAGE);
    float perMonth = creditsPerMonth(run.def, t.efficiency, t.s.items, t.s.normalOrStory, t.k,
        t.shared);
    run.makesPerMonth.put(Works.CREDITS, Float.valueOf(perMonth));
    float paid = perMonth * t.stepFrac;
    if (t.preview || paid <= 0f) {
      return;
    }
    Production.add(run.made, Works.CREDITS, paid);
    t.credits += paid;
  }

  // One unit of the good at the colony here that pays most for it now, as the seller is paid.
  public static final class Quote {
    public final String colony;
    public final float each;

    Quote(String colony, float each) {
      this.colony = colony;
      this.each = each;
    }
  }

  // Null where no colony buys it. Asked for a hundred units, as a price is rounded down.
  public static Quote quote(TickSheet t, String good) {
    Buyer best = null;
    float most = 0f;
    for (Buyer b : t.s.buyers) {
      float pays = b.pays(good, 100f);
      if (pays > most) {
        most = pays;
        best = b;
      }
    }
    return best == null ? null : new Quote(best.name(), most / 100f * priceFrac(t));
  }

  static float sellSurplus(TickSheet t, float capacity) {
    Map<String, Float> offer = new LinkedHashMap<String, Float>();
    for (String good : Commod.STORED) {
      TickSheet.Store store = t.stores.get(good);
      if (store != null && StoreFlags.has(t.s.flags(good), StoreFlags.SELL)) {
        offer.put(good, Float.valueOf(Stores.surplus(t, store)));
      }
    }
    for (Map.Entry<String, Float> e : sell(t, offer, capacity).entrySet()) {
      float units = e.getValue().floatValue();
      Production.restock(t, e.getKey(), t.stock(e.getKey()) - units);
      Stores.add(t.sold, e.getKey(), units);
      capacity -= units;
    }
    return Math.max(0f, capacity);
  }

  static void sellCargo(TickSheet t, float capacity) {
    Map<String, Float> offer = new LinkedHashMap<String, Float>();
    for (String good : Commod.STORED) {
      if (StoreFlags.has(t.s.flags(good), StoreFlags.SELL_CARGO)) {
        offer.put(good, Float.valueOf(Stores.whole(Stores.spareLeft(t, good))));
      }
    }
    for (Map.Entry<String, Float> e : sell(t, offer, capacity).entrySet()) {
      String good = e.getKey();
      float units = e.getValue().floatValue();
      float stock = Math.max(0f, t.stock(good));
      float open = stock - Stores.whole(stock);
      float taken = Math.max(0f, (float) Math.ceil(units - open));
      t.stock.put(good, Float.valueOf(stock + taken - units));
      if (taken > 0f) {
        Stores.add(t.soldFromCargo, good, taken);
      }
      Stores.add(t.cargoSold, good, units);
    }
  }

  // Sells from the offer, up to the capacity (#65). It goes in lots, each to the good and the
  // colony that pay most for it at that moment, and every lot lowers what the next one fetches
  // there. Returns the units sold of each good.
  private static Map<String, Float> sell(TickSheet t, Map<String, Float> offer, float capacity) {
    Map<String, Float> out = new LinkedHashMap<String, Float>();
    float frac = priceFrac(t);
    float lot = Math.max(1f, capacity / LOTS);
    while (capacity > GlueRules.EPS) {
      String good = null;
      Buyer buyer = null;
      float units = 0f;
      float credits = 0f;
      for (Map.Entry<String, Float> e : offer.entrySet()) {
        float n = Math.min(Math.min(e.getValue().floatValue(), lot), capacity);
        if (n <= GlueRules.EPS) {
          continue;
        }
        for (Buyer b : t.s.buyers) {
          float had = bought(t, b, e.getKey());
          float pays = b.pays(e.getKey(), had + n) - (had > 0f ? b.pays(e.getKey(), had) : 0f);
          if (pays > 0f && (buyer == null || pays * units > credits * n)) {
            good = e.getKey();
            buyer = b;
            units = n;
            credits = pays;
          }
        }
      }
      if (buyer == null) {
        break;
      }
      offer.put(good, Float.valueOf(offer.get(good).floatValue() - units));
      Stores.add(out, good, units);
      Map<String, Float> its = t.bought.get(buyer);
      if (its == null) {
        its = new LinkedHashMap<String, Float>();
        t.bought.put(buyer, its);
      }
      Stores.add(its, good, units);
      Stores.add(t.saleIncome, good, credits * frac);
      t.saleCredits += credits * frac;
      capacity -= units;
    }
    return out;
  }

  private static float bought(TickSheet t, Buyer buyer, String good) {
    Map<String, Float> its = t.bought.get(buyer);
    Float units = its == null ? null : its.get(good);
    return units == null ? 0f : units.floatValue();
  }
}
