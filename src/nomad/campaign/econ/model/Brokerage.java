package nomad.campaign.econ.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

import nomad.campaign.econ.Commod;
import nomad.campaign.econ.EconConstants;

public final class Brokerage {

  private Brokerage() {
  }

  // The Grand Exchange (#63, Marcus): an alpha core sells this many times as much, a dealmaker
  // holosuite makes its own credits and those from colonies this many times as much, and each of
  // the two adds this much of base price to its sales.
  public static final float ALPHA_UNITS = 2f;
  public static final float DEALMAKER_CREDITS = 1.25f;
  public static final float DEALMAKER_COLONIES = 2f;
  public static final float PRICE_STEP = 0.2f;

  private static final String[] SELLERS = { Works.BROKERAGE, Works.GRAND_EXCHANGE };

  // The part of base price the Flotilla's sales fetch: the usual one, and what the Grand
  // Exchanges add to theirs, averaged over all the units that may be sold.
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
  // each while it runs. The exchange sells only where there is a colony to trade with.
  public static float ownUnits(TickSheet t) {
    float units = 0f;
    for (String id : SELLERS) {
      units += units(t, id);
    }
    return units;
  }

  // Those units, each times what its seller adds to the usual price.
  public static float ownOverPrice(TickSheet t) {
    float over = 0f;
    for (String id : SELLERS) {
      float units = units(t, id);
      over += units > 0f ? units * t.run(id).def.param(Works.PARAM_SALE_PRICE, 0f) : 0f;
    }
    return over;
  }

  public static float units(TickSheet t, String workId) {
    if (!runs(t, workId) || Works.GRAND_EXCHANGE.equals(workId) && !(t.s.tradeSize > 0f)) {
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

  static float sellSurplus(TickSheet t, float capacity) {
    if (capacity <= 0f) {
      return 0f;
    }
    float frac = priceFrac(t);
    for (String good : byPrice(t.shared)) {
      if (capacity <= 0f) {
        break;
      }
      TickSheet.Store store = t.stores.get(good);
      float price = t.shared.price(good) * frac;
      if (store == null || price <= 0f || !StoreFlags.has(t.s.flags(good), StoreFlags.SELL)) {
        continue;
      }
      float units = Math.min(Stores.surplus(t, store), capacity);
      if (units <= 0f) {
        continue;
      }
      Production.restock(t, good, t.stock(good) - units);
      Stores.add(t.sold, good, units);
      t.saleCredits += units * price;
      capacity -= units;
    }
    return Math.max(0f, capacity);
  }

  static void sellCargo(TickSheet t, float capacity) {
    if (capacity <= 0f) {
      return;
    }
    float frac = priceFrac(t);
    for (String good : byPrice(t.shared)) {
      if (capacity <= 0f) {
        break;
      }
      float price = t.shared.price(good) * frac;
      if (price <= 0f || !StoreFlags.has(t.s.flags(good), StoreFlags.SELL_CARGO)) {
        continue;
      }
      float inCargo = Stores.whole(Stores.spareLeft(t, good));
      float units = Math.min(inCargo, capacity);
      if (units <= 0f) {
        continue;
      }
      float stock = Math.max(0f, t.stock(good));
      float open = stock - Stores.whole(stock);
      float taken = Math.max(0f, (float) Math.ceil(units - open));
      t.stock.put(good, Float.valueOf(stock + taken - units));
      if (taken > 0f) {
        Stores.add(t.soldFromCargo, good, taken);
      }
      Stores.add(t.cargoSold, good, units);
      t.saleCredits += units * price;
      capacity -= units;
    }
  }

  private static List<String> byPrice(final EconConstants shared) {
    List<String> goods = new ArrayList<String>(Commod.STORED);
    Collections.sort(goods, new Comparator<String>() {
      @Override
      public int compare(String a, String b) {
        return Float.compare(shared.price(b), shared.price(a));
      }
    });
    return goods;
  }
}
