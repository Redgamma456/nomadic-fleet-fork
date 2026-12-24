package nomad.crossmod.aotd;

import data.kaysaar.aotd.vok.plugins.AoDUtilis;
import data.kaysaar.aotd.vok.scripts.research.AoTDMainResearchManager;
import data.kaysaar.aotd.vok.scripts.research.models.ResearchOption;

// Ashes of the Domain's research, which tiered Works need (#28). Vaults of Knowledge is a
// requirement of the fork, but its manager can be missing early in loading, so every call here
// is guarded.
public final class AotdResearch {

  private AotdResearch() {
  }

  // Whether the player has researched any of these techs.
  public static boolean researchedAny(java.util.List<String> ids) {
    if (ids == null || ids.isEmpty()) {
      return true;
    }
    for (String id : ids) {
      if (researched(id)) {
        return true;
      }
    }
    return false;
  }

  public static boolean researched(String id) {
    try {
      AoTDMainResearchManager m = AoTDMainResearchManager.getInstance();
      return m != null && m.isResearchedForPlayer(id);
    } catch (RuntimeException e) {
      return false;
    } catch (LinkageError e) {
      return false;
    }
  }

  // The tech the player researches now, or null.
  private static ResearchOption current() {
    try {
      AoTDMainResearchManager m = AoTDMainResearchManager.getInstance();
      return m == null || m.getManagerForPlayer() == null ? null
          : m.getManagerForPlayer().getCurrentFocus();
    } catch (RuntimeException e) {
      return null;
    } catch (LinkageError e) {
      return null;
    }
  }

  public static String currentName() {
    ResearchOption o = current();
    return o == null ? null : o.Name;
  }

  // 0 for a basic tech, or none, to 5 for an experimental one.
  public static int currentTier() {
    ResearchOption o = current();
    return o == null || o.Tier == null ? 0 : o.Tier.ordinal();
  }

  public static int currentDaysLeft() {
    ResearchOption o = current();
    return o == null ? 0 : Math.max(1, (int) Math.ceil(
        AoDUtilis.getDaysFromResearch(o) - o.daysSpentOnResearching));
  }

  // The tech's name as AotD shows it, or its id.
  public static String name(String id) {
    try {
      AoTDMainResearchManager m = AoTDMainResearchManager.getInstance();
      ResearchOption o = m == null || m.getManagerForPlayer() == null ? null
          : m.getManagerForPlayer().getResearchOptionFromRepo(id);
      if (o != null && o.Name != null && !o.Name.trim().isEmpty()) {
        return o.Name;
      }
    } catch (RuntimeException e) {
    } catch (LinkageError e) {
    }
    return id;
  }
}
