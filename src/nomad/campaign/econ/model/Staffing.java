package nomad.campaign.econ.model;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import nomad.campaign.econ.EconConstants;
import nomad.campaign.econ.Work;

public final class Staffing {

  private Staffing() {
  }

  static final float EPS = 1e-4f;

  public static final Comparator<WorkState> ORDER = new Comparator<WorkState>() {
    @Override
    public int compare(WorkState a, WorkState b) {
      int byPriority = a.priority().ordinal() - b.priority().ordinal();
      return byPriority != 0 ? byPriority : a.order - b.order;
    }
  };

  static final class Plan {

    private final Map<String, Float> own = new LinkedHashMap<String, Float>();
    float working;

    boolean staffed(String workId) {
      return own.containsKey(workId);
    }
  }

  public static float coreStaffMult(List<String> items, EconConstants shared) {
    float cut = 0f;
    if (has(items, Work.ALPHA_CORE)) {
      cut += shared.itemCoreStaffAlpha;
    }
    if (has(items, Work.BETA_CORE)) {
      cut += shared.itemCoreStaffBeta;
    }
    if (has(items, Work.GAMMA_CORE)) {
      cut += shared.itemCoreStaffGamma;
    }
    return Math.max(0f, 1f - cut);
  }

  public static float staffNeed(String workId, WorkSize def, List<String> items,
      boolean normalOrStory, EconConstants shared) {
    if (def == null) {
      return 0f;
    }
    float need = def.staff;
    boolean militia = Works.GUNNERY_RANGE.equals(workId)
        || Works.DAMAGE_CONTROL_ROOM.equals(workId);
    if (militia && has(items, Work.DRONE_REPLICATOR)) {
      need *= Math.max(0f, 1f - shared.itemDroneReplicatorStaff);
    }
    return need * coreStaffMult(items, shared);
  }

  static Plan plan(TickSheet t) {
    Plan plan = new Plan();
    float aboard = t.workforce();
    float left = aboard;
    int places = Roster.limit(aboard, t.k);
    for (TickSheet.WorkRun run : t.runs.values()) {
      WorkState w = t.work(run.id);
      if (w == null || !w.isBuilt() || w.mothballed || w.suspended
          || run.status == WorkStatus.IDLE) {
        continue;
      }
      // The RESIDENTS prerequisite counts the economy's own pops, not those ships lend.
      if (w.prereqUnmet && Math.max(0f, t.residents) < run.returnsAtResidents) {
        continue;
      }
      boolean counted = Roster.counts(t.catalog.work(run.id));
      if (counted && places <= 0) {
        continue;
      }
      if (counted) {
        places--;
      }
      float need = staffNeed(run.id, run.def, t.s.items, t.s.normalOrStory, t.shared);
      if (need > left + EPS) {
        continue;
      }
      plan.own.put(run.id, Float.valueOf(need));
      plan.working += need;
      left -= need;
    }
    return plan;
  }

  private static float takenAt(float staff) {
    return staff - EPS;
  }

  public static float shortOf(TickSheet t, String workId) {
    float aboard = t.workforce();
    float before = 0f;
    for (TickSheet.WorkRun run : t.runs.values()) {
      if (run.id.equals(workId)) {
        return Math.max(0f, takenAt(before + run.staffNeed) - aboard);
      }
      before += run.staffOwn;
    }
    return 0f;
  }

  public static final class Running {

    public final boolean inOrder;
    public final boolean covered;
    public final float shortBy;
    public final boolean woken;
    private final java.util.Set<String> staffed;

    Running(boolean inOrder, boolean covered, float shortBy, boolean woken,
        java.util.Set<String> staffed) {
      this.inOrder = inOrder;
      this.covered = covered;
      this.shortBy = shortBy;
      this.woken = woken;
      this.staffed = staffed;
    }

    public boolean runs(TickSheet.WorkRun other) {
      return other != null && other.status == WorkStatus.RUNNING
          && (!woken || staffed.contains(other.id));
    }
  }

  public static Running running(TickSheet t, String workId) {
    TickSheet.WorkRun self = t == null ? null : t.run(workId);
    if (self == null) {
      return null;
    }
    java.util.Set<String> staffed = new java.util.HashSet<String>();
    float left = t.workforce();
    float atTurn = 0f;
    boolean inOrder = false;
    for (TickSheet.WorkRun run : t.runs.values()) {
      boolean tried = run.status == WorkStatus.RUNNING
          || (run == self && (run.status == WorkStatus.IDLE
              || run.status == WorkStatus.UNSTAFFED));
      if (!tried) {
        continue;
      }
      if (run == self) {
        atTurn = left;
        inOrder = true;
      }
      if (run.staffNeed > left + EPS) {
        continue;
      }
      staffed.add(run.id);
      left -= run.staffNeed;
    }
    boolean covered = staffed.contains(workId);
    float shortBy = !inOrder || covered ? 0f : Math.max(0f, self.staffNeed - atTurn);
    boolean woken = self.status == WorkStatus.IDLE && covered;
    return new Running(inOrder, covered, shortBy, woken, staffed);
  }

  static void assign(TickSheet t) {
    for (TickSheet.WorkRun run : t.runs.values()) {
      WorkState w = t.work(run.id);
      run.staffNeed = staffNeed(run.id, run.def, t.s.items, t.s.normalOrStory, t.shared);
      run.staffOwn = 0f;
      if (w != null && w.suspended) {
        run.status = WorkStatus.SUSPENDED;
      } else if (w == null || !w.isBuilt()) {
        run.status = WorkStatus.BUILDING;
      } else if (w.mothballed) {
        run.status = WorkStatus.MOTHBALLED;
      } else if (w.prereqUnmet) {
        run.status = WorkStatus.LACKING;
      } else if (w.standingDown) {
        run.status = WorkStatus.STANDING_DOWN;
      } else {
        run.status = WorkStatus.RUNNING;
      }
    }
    do {
      Plan plan = plan(t);
      for (TickSheet.WorkRun run : t.runs.values()) {
        if (run.status == WorkStatus.RUNNING || run.status == WorkStatus.UNSTAFFED) {
          boolean staffed = plan.staffed(run.id);
          run.status = staffed ? WorkStatus.RUNNING : WorkStatus.UNSTAFFED;
          run.staffOwn = staffed ? run.staffNeed : 0f;
        }
      }
      t.working = plan.working;
      Upkeep.effects(t);
    } while (Production.markIdle(t));
    for (TickSheet.WorkRun run : t.runs.values()) {
      WorkState w = t.work(run.id);
      if (w == null) {
        continue;
      }
      boolean has = run.status == WorkStatus.RUNNING;
      boolean idle = run.status == WorkStatus.IDLE;
      if (w.staffed && run.status == WorkStatus.UNSTAFFED) {
        t.event(FlotillaEvent.Type.WORK_UNSTAFFED, run.id, run.staffNeed);
      } else if (!w.staffed && has && wasWaiting(t.s.work(run.id))) {
        t.event(FlotillaEvent.Type.WORK_STAFFED, run.id, run.staffNeed);
      }
      w.staffed = has || idle;
    }
  }

  private static boolean wasWaiting(WorkState before) {
    return before != null && before.isBuilt() && !before.suspended && !before.staffed
        && !before.standingDown && !before.prereqUnmet;
  }

  private static boolean has(List<String> list, String id) {
    return list != null && list.contains(id);
  }
}
