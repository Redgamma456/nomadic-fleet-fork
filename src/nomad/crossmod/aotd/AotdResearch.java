package nomad.crossmod.aotd;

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
