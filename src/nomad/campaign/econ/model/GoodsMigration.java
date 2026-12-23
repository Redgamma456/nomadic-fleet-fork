package nomad.campaign.econ.model;

import java.util.Map;

// The plain parts of the commodities rework's migration (#22), run once on load by
// NomadGoodsMigration: ship targets added to the stockpile amounts, and the refund for a retired
// Intership Logistics Office.
public final class GoodsMigration {

  private GoodsMigration() {
  }

  // What each size step of the office cost. Its rows are gone from the Works table.
  private static final float[] OFFICE_COST = {3000f, 7500f, 37500f, 150000f, 525000f};

  // Every size step paid, plus the step being built.
  public static float officeRefund(WorkState w) {
    if (w == null) {
      return 0f;
    }
    int paid = Math.min(OFFICE_COST.length, Math.max(w.size, w.isBuilding() ? w.buildTo : 0));
    float total = 0f;
    for (int n = 0; n < paid; n++) {
      total += OFFICE_COST[n];
    }
    return total;
  }

  public static boolean isOffice(WorkState w) {
    return w != null && Works.INTERSHIP_LOGISTICS_OFFICE.equals(w.id);
  }

  // A ship's old targets added to the stockpile amounts. old is null once they were taken.
  public static void addTargets(Map<String, Float> amounts, Map<String, Float> old) {
    if (old == null) {
      return;
    }
    for (Map.Entry<String, Float> e : old.entrySet()) {
      if (e.getValue() == null || !(e.getValue().floatValue() > 0f)) {
        continue;
      }
      Float had = amounts.get(e.getKey());
      amounts.put(e.getKey(),
          Float.valueOf((had == null ? 0f : had.floatValue()) + e.getValue().floatValue()));
    }
  }
}
