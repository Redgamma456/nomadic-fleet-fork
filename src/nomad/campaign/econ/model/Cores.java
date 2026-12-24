package nomad.campaign.econ.model;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import nomad.campaign.econ.Work;

// What an AI core does for the Work it runs (#54, Marcus's template). Gamma: 1 point less of each
// good used. Beta: that, and 25% fewer workers. Alpha: that, and 1 point more of each good made.
// A Work without points that costs credits, the Research Lab, pays less of them instead (#60).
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

  // The part of its credits a Work without points still pays.
  public static float upkeep(String core) {
    if (Work.ALPHA_CORE.equals(core)) {
      return 0.5f;
    }
    if (Work.BETA_CORE.equals(core)) {
      return 0.75f;
    }
    return Work.GAMMA_CORE.equals(core) ? 0.9f : 1f;
  }

  // A gamma core only saves goods and credits, so it needs a Work that uses some.
  public static boolean fits(String core, WorkDef def) {
    if (def == null || core == null || !ALL.contains(core)) {
      return false;
    }
    return fewerWorkers(core) || def.base().params.containsKey(Works.PARAM_UPKEEP_CREDITS)
        || (def.isPoints() && !def.base().uses.isEmpty());
  }
}
