package nomad.campaign.econ.model;

import java.util.List;

import nomad.campaign.econ.EconConstants;
import nomad.campaign.econ.Work;

public final class Residents {

  private Residents() {
  }

  public static final String PARAM_BERTHS = "berths";

  public static float effectiveBerths(float berths, List<String> items, WorkSize dormitory,
      boolean normalOrStory, EconConstants shared) {
    float total = Math.max(0f, berths);
    if (items != null && items.contains(Work.ORBITAL_FUSION_LAMP)) {
      total *= 1f + shared.itemOrbitalFusionLampBerths;
    }
    if (dormitory != null) {
      total += dormitory.param(PARAM_BERTHS, shared.dormitoryMult * dormitory.space);
    }
    return total;
  }

  public static float maxCrewIn(float residents, float berths, float fleetCrew,
      float skeletonCrew) {
    float freeBerths = Math.max(0f, berths - residents);
    float spareCrew = Math.max(0f, fleetCrew - skeletonCrew);
    return (float) Math.floor(Math.min(freeBerths, spareCrew));
  }

  public static int shown(float residents) {
    return Math.round(Math.max(0f, residents));
  }

  public static float maxCrewOut(float residents, EconConstants shared) {
    return (float) Math.floor(Math.max(0f, shown(residents) - shared.crewExtractReserve));
  }

  static boolean canSpare(TickSheet t, float count) {
    float left = t.residents - Math.max(0f, count);
    return left + Staffing.EPS >= t.shared.crewExtractReserve && left + Staffing.EPS >= t.working;
  }

  static WorkStatus.Reason roomFor(TickSheet t, float count) {
    float after = t.residents + Math.max(0f, count);
    return after > t.berths - Math.max(0f, t.s.housedOut) + Staffing.EPS
        ? WorkStatus.Reason.NO_BERTHS_FOR_RESIDENTS : WorkStatus.Reason.NONE;
  }

  // The Flotilla's pops past its own Housing live in the Housing ships lend, placed on the
  // ships in order, each up to its free Housing. Returns each ship's share.
  public static float[] housedOut(float flotillaOver, float[] shipsFree) {
    float[] out = new float[shipsFree.length];
    float left = Math.max(0f, flotillaOver);
    for (int i = 0; i < shipsFree.length && left > 0f; i++) {
      out[i] = Math.min(left, Math.max(0f, shipsFree[i]));
      left -= out[i];
    }
    return out;
  }

  static void pausedDecay(TickSheet t) {
    if (!t.s.priorPaused) {
      t.event(FlotillaEvent.Type.PAUSED, null, t.residents);
    }
    if (t.preview || t.residents <= 0f) {
      return;
    }
    float before = t.residents;
    t.residents = before * (float) Math.pow(1.0 - share(t.shared.pausedDecay), t.monthFrac);
    t.residentsLeft = Math.max(0f, before - t.residents);
  }

  static void enforceBerths(TickSheet t) {
    if (t.s.priorPaused) {
      t.event(FlotillaEvent.Type.RESUMED, null, t.residents);
    }
    // Housing that centralised ships lend comes on top, untouched by the Flotilla's multipliers.
    t.berths = ownBerths(t.s, t.catalog, t.shared) + Math.max(0f, t.s.lentBerths);
    if (t.preview || t.residents <= t.berths + Staffing.EPS) {
      return;
    }
    float lost = t.residents - t.berths;
    t.residents = t.berths;
    t.residentsLostBerths = lost;
    t.event(FlotillaEvent.Type.BERTHS_LOST, null, lost);
  }

  // Housing of its own, with its items and Dormitory, before any Housing ships lend.
  public static float ownBerths(FlotillaState s, WorkCatalog catalog, EconConstants shared) {
    return effectiveBerths(s.berths, s.items, dormitory(s, catalog), s.normalOrStory, shared);
  }

  private static WorkSize dormitory(FlotillaState s, WorkCatalog catalog) {
    WorkState w = s.work(Works.DORMITORY);
    Upkeep.Tier prior = s.priorTier;
    if (w == null || !w.isBuilt() || !w.staffed || w.mothballed || w.suspended
        || (prior != null && !prior.fed())) {
      return null;
    }
    return catalog.size(w.id, w.size);
  }

  static void settle(TickSheet t) {
    if (!t.preview && t.residents > 0f) {
      float growth = growthPerYear(t);
      if (growth > 0f) {
        float grown = t.residents * ((float) Math.pow(1.0 + growth, t.yearFrac) - 1f);
        grown = Math.max(0f, Math.min(grown, room(t)));
        t.residents += grown;
        t.residentsGrown = grown;
      }
    }
    t.residentRoom = room(t);
  }

  public static float growthPerYear(TickSheet t) {
    return growthPerYear(t.k, t.upkeep.fed(), schoolGrowth(t));
  }

  public static float growthPerYear(Rules k, boolean fed, float schoolGrowth) {
    float base = k.upkeepGrowthPerYear;
    if (!fed || base <= 0f) {
      return 0f;
    }
    return base + Math.max(0f, schoolGrowth);
  }

  public static float schoolGrowth(TickSheet t) {
    TickSheet.WorkRun run = t.run(Works.SCHOOL);
    if (run == null || !run.effectOn || run.def == null) {
      return 0f;
    }
    return Math.max(0f, run.def.param(Works.PARAM_GROWTH_PER_YEAR, 0f));
  }

  // Housing a ship lends and the Flotilla's pops live in is not room for the ship's own pops.
  private static float room(TickSheet t) {
    return Math.max(0f, t.berths - t.residents - Math.max(0f, t.s.housedOut));
  }

  public static float roomForArrivals(FlotillaState s, WorkCatalog catalog, Rules k,
      EconConstants shared) {
    if (s == null || s.paused || s.detached) {
      return 0f;
    }
    float room = FlotillaTick.preview(s, catalog, k, shared).residentRoom;
    return room > 0f ? room : 0f;
  }

  private static float share(float perMonth) {
    return Math.max(0f, Math.min(1f, perMonth));
  }
}
