package nomad.campaign.econ.model;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import nomad.campaign.econ.Work;

// What an AI core does for the Work it runs (#54, Marcus's template). Gamma: 1 point less of each
// good used. Beta: that, and 25% fewer workers. Alpha: that, and 1 point more of each good made.
public final class Cores {

  private Cores() {
  }

  // Strongest first.
  public static final List<String> ALL = Collections.unmodifiableList(
      Arrays.asList(Work.ALPHA_CORE, Work.BETA_CORE, Work.GAMMA_CORE));

  public static boolean makesMore(String core) {
    return Work.ALPHA_CORE.equals(core);
  }

  public static boolean usesLess(String core) {
    return core != null && ALL.contains(core);
  }

  public static boolean fewerWorkers(String core) {
    return Work.ALPHA_CORE.equals(core) || Work.BETA_CORE.equals(core);
  }

  // A gamma core only saves goods, so it needs a Work that uses some.
  public static boolean fits(String core, WorkDef def) {
    if (def == null || core == null || !ALL.contains(core)) {
      return false;
    }
    return fewerWorkers(core) || (def.isPoints() && (!def.base().uses.isEmpty()
        || def.base().params.containsKey(Works.PARAM_UPKEEP_CREDITS)));
  }
}
