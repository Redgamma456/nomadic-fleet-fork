package nomad.ui;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import nomad.campaign.econ.model.FlotillaState;
import nomad.campaign.econ.model.Residents;
import nomad.campaign.econ.model.Rules;
import nomad.campaign.econ.model.Staffing;
import nomad.campaign.econ.model.TickSheet;
import nomad.campaign.econ.model.WorkSize;
import nomad.campaign.econ.model.WorkState;
import nomad.campaign.econ.model.WorkStatus;

public final class NomadPanelFigures {

  private NomadPanelFigures() {
  }

  public static final int[] TARGET_STEPS = { -100, -10, 10, 100 };

  private static final float AT_MIN_SLACK = 0.5f;

  public static final class OpenOrders {

    private boolean crew;

    public void pressCrew() {
      crew = !crew;
    }

    public void close() {
      crew = false;
    }

    public boolean crew() {
      return crew;
    }
  }

  public static final float STORE_STEP_PAD = 4f;

  public static final class ResidentParts {

    public final int residents;
    public final int working;
    public final int unused;
    public final float workingShare;

    ResidentParts(int residents, int working, float workingShare) {
      this.residents = residents;
      this.working = working;
      this.unused = residents - working;
      this.workingShare = workingShare;
    }
  }

  public static ResidentParts residentParts(float residents, float working, float berths) {
    int all = Math.max(0, Math.round(residents));
    int work = Math.max(0, Math.min(all, Math.round(working)));
    float w = berths <= 0f ? 0f : clamp01(work / berths);
    return new ResidentParts(all, work, w);
  }

  public static int overBerths(float residents, float berths) {
    return Math.max(0, Math.round(residents) - Math.round(berths));
  }

  public static final class Staff {

    public final String workId;
    public final float staff;

    Staff(String workId, float staff) {
      this.workId = workId;
      this.staff = staff;
    }
  }

  public static List<Staff> staffByWork(TickSheet sheet) {
    List<Staff> out = new ArrayList<Staff>();
    if (sheet == null) {
      return out;
    }
    for (WorkState w : inCardOrder(sheet)) {
      TickSheet.WorkRun run = sheet.run(w.id);
      if (run != null && run.staffOwn > 0.05f) {
        out.add(new Staff(w.id, run.staffOwn));
      }
    }
    return out;
  }

  public static final class StaffMove {

    public final String workId;
    public final boolean starts;
    public final float staff;

    StaffMove(String workId, boolean starts, float staff) {
      this.workId = workId;
      this.starts = starts;
      this.staff = staff;
    }
  }

  public static List<StaffMove> staffMoves(TickSheet now, TickSheet then) {
    List<StaffMove> out = new ArrayList<StaffMove>();
    if (now == null || then == null) {
      return out;
    }
    for (TickSheet.WorkRun after : then.runs.values()) {
      TickSheet.WorkRun before = now.run(after.id);
      if (before == null) {
        continue;
      }
      boolean ran = before.status == WorkStatus.RUNNING;
      boolean runs = after.status == WorkStatus.RUNNING;
      if (runs && !ran) {
        out.add(new StaffMove(after.id, true, after.staffOwn));
      } else if (ran && !runs) {
        out.add(new StaffMove(after.id, false, before.staffOwn));
      }
    }
    return out;
  }

  public static FlotillaState builtState(FlotillaState s, String workId, int size) {
    FlotillaState then = s.copy();
    int next = 0;
    for (WorkState w : then.works) {
      next = Math.max(next, w.order + 1);
    }
    WorkState built = new WorkState(workId, next);
    built.size = size;
    then.works.add(built);
    return then;
  }

  public static final class BuildOutlook {

    public final WorkStatus status;
    public final WorkStatus.Reason reason;
    public final float staff;
    public final float staffShort;
    public final List<StaffMove> stops;

    BuildOutlook(WorkStatus status, WorkStatus.Reason reason, float staff, float staffShort,
        List<StaffMove> stops) {
      this.status = status;
      this.reason = reason;
      this.staff = staff;
      this.staffShort = staffShort;
      this.stops = stops;
    }

    public boolean idleAtFirst() {
      return status == WorkStatus.IDLE;
    }

    public boolean unstaffed() {
      return staffShort > 0f;
    }
  }

  public static BuildOutlook outlook(TickSheet now, TickSheet then, String workId) {
    TickSheet.WorkRun built = then == null ? null : then.run(workId);
    if (built == null) {
      return null;
    }
    Staffing.Running r = Staffing.running(then, workId);
    List<StaffMove> stops = new ArrayList<StaffMove>();
    if (now != null) {
      for (TickSheet.WorkRun before : now.runs.values()) {
        if (before.status == WorkStatus.RUNNING && !r.runs(then.run(before.id))) {
          stops.add(new StaffMove(before.id, false, before.staffOwn));
        }
      }
    }
    return new BuildOutlook(built.status, built.reason, built.staffNeed, r.shortBy, stops);
  }

  public static final class ResidentsLayout {

    public static final float MARK_PX = 16f;
    public static final float MARK_STEP = 20f;
    public static final float LINE_H = 15f;
    public static final float CAPTION_Y = 2f;
    public static final float MOVE_X = 66f;
    public static final float MOVE_MIN_W = 76f;
    public static final float MOVE_H = 18f;
    public static final float VALUE_W = 180f;
    public static final float BAR_Y = MOVE_H + NomadGrid.Screen.TOOLBAR_GAP;
    public static final float BAR_H = 8f;
    public static final float PARTS_Y = 37f;
    public static final float CLOSED_H = PARTS_Y + LINE_H;
    public static final float ORDERS_Y = 56f;
    public static final float ORDERS_H = 52f;
    static final float[] CREW_ROW_Y = { 4f, 27f };
    static final float CREW_LABEL_X = 6f;
    static final float CREW_BUTTON_X = 118f;
    public static final float CREW_BUTTON_W = 42f;
    static final float CREW_BUTTON_H = 20f;
    static final float CREW_GAP = 3f;
    static final float CREW_NOTE_PAD = 6f;

    public final float w;
    public final float height;
    public final NomadGrid.Box mark;
    public final NomadGrid.Box caption;
    public final NomadGrid.Box move;
    public final NomadGrid.Box value;
    public final NomadGrid.Box bar;
    public final NomadGrid.Box parts;
    public final NomadGrid.Box orders;
    public final NomadGrid.Box[] crewLabel;
    public final NomadGrid.Box[][] crewButton;
    public final NomadGrid.Box[] crewNote;

    private ResidentsLayout(float w, boolean marked, boolean open, float moveWordW) {
      this.w = w;
      float shift = marked ? MARK_STEP : 0f;
      this.mark = marked ? new NomadGrid.Box(0f, CAPTION_Y - 1f, MARK_PX, MARK_PX) : null;
      this.caption = new NomadGrid.Box(shift, CAPTION_Y, MOVE_X - 2f, LINE_H);
      this.move = new NomadGrid.Box(shift + MOVE_X, 0f,
          Math.max(MOVE_MIN_W, moveWordW + STORE_STEP_PAD), MOVE_H);
      this.value = new NomadGrid.Box(w - VALUE_W, CAPTION_Y, VALUE_W, LINE_H);
      this.bar = new NomadGrid.Box(0f, BAR_Y, w, BAR_H);
      this.parts = new NomadGrid.Box(0f, PARTS_Y, w, LINE_H);
      this.orders = open ? new NomadGrid.Box(0f, ORDERS_Y, w, ORDERS_H) : null;
      this.height = open ? ORDERS_Y + ORDERS_H : CLOSED_H;
      int rows = open ? CREW_ROW_Y.length : 0;
      this.crewLabel = new NomadGrid.Box[rows];
      this.crewButton = new NomadGrid.Box[rows][3];
      this.crewNote = new NomadGrid.Box[rows];
      for (int r = 0; r < rows; r++) {
        float y = ORDERS_Y + CREW_ROW_Y[r];
        float textY = y + (CREW_BUTTON_H - LINE_H) / 2f;
        crewLabel[r] = new NomadGrid.Box(CREW_LABEL_X, textY,
            CREW_BUTTON_X - 2f - CREW_LABEL_X, LINE_H);
        float x = CREW_BUTTON_X;
        for (int b = 0; b < 3; b++) {
          crewButton[r][b] = new NomadGrid.Box(x, y, CREW_BUTTON_W, CREW_BUTTON_H);
          x += CREW_BUTTON_W + CREW_GAP;
        }
        crewNote[r] = new NomadGrid.Box(x, textY, Math.max(0f, w - CREW_NOTE_PAD - x), LINE_H);
      }
    }

    public static ResidentsLayout of(float w, boolean marked, boolean open, float moveWordW) {
      return new ResidentsLayout(w, marked, open, moveWordW);
    }
  }

  // The tick in a checkbox the Commodities tab draws.
  public static final class Ledger {

    public static final float TICK_X = 5f;
    public static final float TICK_PX = 12f;
  }

  public static float meterFill(float stock, float target) {
    if (target <= 0f) {
      return stock > 0f ? 1f : 0f;
    }
    return clamp01(stock / target);
  }

  public static boolean meterFull(float stock, float target) {
    return target <= 0f ? stock > 0f : stock >= target;
  }

  public static float shownStock(float stock, float target, float minTarget) {
    long n = Math.round((double) stock);
    if (stock > 0f && n < 1L) {
      n = 1L;
    }
    n = under(n, stock, minTarget);
    n = under(n, stock, target);
    return (float) Math.max(0L, n);
  }

  private static long under(long shown, float stock, float threshold) {
    if (stock < threshold) {
      long at = Math.round((double) threshold);
      if (shown >= at) {
        return at - 1L;
      }
    }
    return shown;
  }

  public static final class Stopped {

    public final List<String> outOf = new ArrayList<String>();
  }

  public static Map<String, Stopped> stopped(TickSheet sheet) {
    Map<String, Stopped> out = new LinkedHashMap<String, Stopped>();
    for (Attention a : attention(sheet)) {
      String good = a.state.good;
      if (good == null) {
        continue;
      }
      Stopped s = out.get(good);
      if (s == null) {
        s = new Stopped();
        out.put(good, s);
      }
      s.outOf.add(a.workId);
    }
    return out;
  }

  private static List<WorkState> inCardOrder(TickSheet sheet) {
    List<WorkState> works = new ArrayList<WorkState>(sheet.works);
    Collections.sort(works, new Comparator<WorkState>() {
      @Override
      public int compare(WorkState a, WorkState b) {
        return Integer.compare(a.order, b.order);
      }
    });
    return works;
  }

  public static String stepLabel(int step) {
    return (step > 0 ? "+" : "") + step;
  }

  public static String flowText(float v) {
    return Math.abs(v) < 0.05f ? "0" : NomadWorkCardModel.compact(v);
  }

  public static float total(Iterable<Map<String, Float>> perWork, String good) {
    float sum = 0f;
    for (Map<String, Float> m : perWork) {
      Float v = m == null ? null : m.get(good);
      if (v != null) {
        sum += v.floatValue();
      }
    }
    return sum;
  }

  public static float madePerMonth(TickSheet sheet, String good) {
    List<Map<String, Float>> maps = new ArrayList<Map<String, Float>>();
    for (TickSheet.WorkRun run : sheet.runs.values()) {
      maps.add(run.makesPerMonth);
    }
    return total(maps, good);
  }

  public static float usedPerMonth(TickSheet sheet, String good) {
    List<Map<String, Float>> maps = new ArrayList<Map<String, Float>>();
    for (TickSheet.WorkRun run : sheet.runs.values()) {
      maps.add(run.usesPerMonth);
    }
    return total(maps, good);
  }

  public static float keptTarget(float playerTarget, float minTarget) {
    float asked = playerTarget > 0f ? (float) Math.ceil(playerTarget) : 0f;
    return Math.max(asked, Math.max(0f, minTarget));
  }

  public static boolean atMinimum(float target, float minTarget) {
    return target <= minTarget + AT_MIN_SLACK;
  }

  public static float targetAfter(float now, float stock, float minTarget, float spaceFree,
      float perUnit, boolean exact, float n) {
    float held = Math.max(now, stock);
    float highest = perUnit <= 0f ? Float.MAX_VALUE
        : (float) Math.floor(held + Math.max(0f, spaceFree) / perUnit);
    float want = exact ? n : now + n;
    return Math.max(minTarget, Math.min(highest, want));
  }

  public static long parseTarget(String typed) {
    if (typed == null) {
      return -1L;
    }
    String s = typed.replace(",", "").replace(" ", "").trim();
    if (s.isEmpty() || !s.matches("[0-9]*\\.?[0-9]*") || ".".equals(s)) {
      return -1L;
    }
    double v;
    try {
      v = Double.parseDouble(s);
    } catch (NumberFormatException e) {
      return -1L;
    }
    if (Double.isNaN(v) || v > MAX_TYPED_TARGET) {
      return -1L;
    }
    return Math.round(v);
  }

  public static final double MAX_TYPED_TARGET = 1.0e7;

  public static float residentsPerMonth(float residents, float room, boolean fed, Rules k,
      float schoolGrowth) {
    float g = Residents.growthPerYear(k, fed, schoolGrowth);
    float grow = residents * ((float) Math.pow(1.0 + g, 1.0 / 12.0) - 1f);
    return Math.max(0f, Math.min(grow, Math.max(0f, room)));
  }

  public static float miningSpace(TickSheet.WorkRun rig, float efficiency) {
    if (rig == null || rig.def == null || efficiency <= 0f) {
      return 0f;
    }
    boolean canMine = rig.status == WorkStatus.RUNNING || rig.status == WorkStatus.IDLE;
    return canMine ? rig.space : 0f;
  }

  public static boolean needsPlayer(NomadWorkCardModel.Shown shown, NomadWorkCardModel.Why why) {
    if (shown == null) {
      return false;
    }
    switch (shown) {
      case UNSTAFFED:
      case SUSPENDED:
        return true;
      case IDLE:
        return why == NomadWorkCardModel.Why.INPUT_EMPTY
            || why == NomadWorkCardModel.Why.HOLD_FULL
            || why == NomadWorkCardModel.Why.MARINES_NO_ROOM;
      case LACKING:
        return true;
      case STANDING_DOWN:
        return false;
      default:
        return false;
    }
  }

  public static String heads(float residents) {
    return String.format(Locale.ROOT, "%,d", Long.valueOf(Math.round((double) residents)));
  }

  public static final class Attention {

    public final String workId;
    public final NomadWorkCardModel.State state;

    Attention(String workId, NomadWorkCardModel.State state) {
      this.workId = workId;
      this.state = state;
    }
  }

  public static List<Attention> attention(TickSheet sheet) {
    List<Attention> out = new ArrayList<Attention>();
    if (sheet == null || sheet.s.paused) {
      return out;
    }
    for (WorkState w : inCardOrder(sheet)) {
      NomadWorkCardModel.State st = NomadWorkCardModel.state(sheet, w, sheet.catalog.work(w.id),
          false, null);
      if (needsPlayer(st.shown, st.why)) {
        out.add(new Attention(w.id, st));
      }
    }
    return out;
  }

  public enum Worst {
    PAUSED,
    DETACHED,
    FOOD_SHORT,
    SUSPENDED,
    UNSTAFFED,
    LACKING,
    STARVED,
    WELL
  }

  public static final class Standing {

    public final Worst worst;
    public final int suspended;
    public final int unstaffed;
    public final int starved;
    public final int lacking;

    Standing(Worst worst, int suspended, int unstaffed, int starved, int lacking) {
      this.worst = worst;
      this.suspended = suspended;
      this.unstaffed = unstaffed;
      this.starved = starved;
      this.lacking = lacking;
    }

    public int attention() {
      return suspended + unstaffed + lacking + starved;
    }

    public boolean needsOrder() {
      return worst == Worst.FOOD_SHORT || worst == Worst.SUSPENDED || worst == Worst.UNSTAFFED
          || worst == Worst.LACKING || worst == Worst.STARVED;
    }
  }

  public static Standing standing(TickSheet sheet) {
    if (sheet == null) {
      return new Standing(Worst.WELL, 0, 0, 0, 0);
    }
    int suspended = 0;
    int unstaffed = 0;
    int starved = 0;
    int lacking = 0;
    for (Attention a : attention(sheet)) {
      switch (a.state.shown) {
        case SUSPENDED:
          suspended++;
          break;
        case UNSTAFFED:
          unstaffed++;
          break;
        case LACKING:
          lacking++;
          break;
        default:
          starved++;
          break;
      }
    }
    Worst worst;
    if (sheet.s.paused) {
      worst = Worst.PAUSED;
    } else if (sheet.s.detached) {
      worst = Worst.DETACHED;
    } else if (sheet.upkeep != null && !sheet.upkeep.fed()) {
      worst = Worst.FOOD_SHORT;
    } else if (suspended > 0) {
      worst = Worst.SUSPENDED;
    } else if (unstaffed > 0) {
      worst = Worst.UNSTAFFED;
    } else if (lacking > 0) {
      worst = Worst.LACKING;
    } else if (starved > 0) {
      worst = Worst.STARVED;
    } else {
      worst = Worst.WELL;
    }
    return new Standing(worst, suspended, unstaffed, starved, lacking);
  }

  public enum StatusSentence {
    FOOD_SHORT,
    SUSPENDED,
    UNSTAFFED,
    LACKING,
    STARVED,
    WELL
  }

  public static List<StatusSentence> statusSentences(Standing st) {
    List<StatusSentence> out = new ArrayList<StatusSentence>();
    if (st.worst == Worst.PAUSED || st.worst == Worst.DETACHED) {
      return out;
    }
    if (st.worst == Worst.FOOD_SHORT) {
      out.add(StatusSentence.FOOD_SHORT);
    }
    if (st.suspended > 0) {
      out.add(StatusSentence.SUSPENDED);
    }
    if (st.unstaffed > 0) {
      out.add(StatusSentence.UNSTAFFED);
    }
    if (st.lacking > 0) {
      out.add(StatusSentence.LACKING);
    }
    if (st.starved > 0) {
      out.add(StatusSentence.STARVED);
    }
    if (out.isEmpty()) {
      out.add(StatusSentence.WELL);
    }
    return out;
  }

  public static boolean hasWorkMaking(TickSheet sheet, String good) {
    if (sheet == null) {
      return false;
    }
    for (WorkState w : sheet.works) {
      WorkSize row = w.size > 0 ? sheet.catalog.row(w) : null;
      if (row != null && row.makes(good) > 0f) {
        return true;
      }
    }
    return false;
  }

  public static float suppliesCover(float madePerMonth, float usedPerMonth, float fleetPerMonth) {
    if (fleetPerMonth <= 0f) {
      return -1f;
    }
    return Math.max(0f, madePerMonth - usedPerMonth) / fleetPerMonth;
  }

  public static int coverPercent(float cover) {
    return Math.max(0, Math.min(999, Math.round(cover * 100f)));
  }

  private static float clamp01(float v) {
    return v < 0f ? 0f : v > 1f ? 1f : v;
  }
}
