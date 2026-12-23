package nomad.crossmod.aotd;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import data.kaysaar.aotd.tot.plugins.AoTDCommodityEconSpecManager;

// What Theory of Toolbox makes of one point of a good: the units a month a colony makes or uses
// for it (#54). Toolbox is a requirement of the fork, but its table can be missing early in
// loading, so every call here is guarded.
public final class ToolboxUnits {

  private ToolboxUnits() {
  }

  // Asked for this many points at once, since Toolbox rounds to whole units.
  private static final int ASK = 100;

  public static boolean ready() {
    try {
      return !AoTDCommodityEconSpecManager.specs.isEmpty();
    } catch (RuntimeException e) {
      return false;
    } catch (LinkageError e) {
      return false;
    }
  }

  public static Map<String, Float> point(List<String> goods, boolean used) {
    Map<String, Float> out = new LinkedHashMap<String, Float>();
    if (!ready()) {
      return out;
    }
    for (String good : goods) {
      try {
        out.put(good, Float.valueOf(AoTDCommodityEconSpecManager
            .getCargoAmountFromSupplyOrDemand(ASK, used, good) / (float) ASK));
      } catch (RuntimeException e) {
        // A good Toolbox has no row for is worth nothing.
      }
    }
    return out;
  }
}
