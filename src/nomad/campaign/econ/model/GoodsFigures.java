package nomad.campaign.econ.model;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import nomad.campaign.econ.Commod;

// The Commodities tab's figures for one good (the commodities rework, #22, section 4), from the
// Flotilla's preview and one preview per centralised ship in your fleet. Plain figures a month,
// no text: the tab words and draws them. Cargo, what is aboard each ship, the month's ledger and
// the fleet's own use come from the game and stay in the view.
public final class GoodsFigures {

  private GoodsFigures() {
  }

  private static final float EPS = 1e-3f;

  // Work.sheet and Idle.sheet for the Flotilla; a ship's is its index in the list given.
  public static final int FLOTILLA = -1;

  public static final class Good {

    public final String good;
    // Every source, a month: made - used = net, which is the sheets' netPerMonth summed.
    public float net;
    public float made;
    public float used;
    // What reaches the stockpile: net less the ships in cargo mode, whose output goes to cargo.
    // The outlook reads this one.
    public float stockpileNet;
    public float stockpile;
    // The amount the stockpile keeps (store.target), and where the surplus goes at it.
    public float amount;
    public Stores.Outlet outlet = Stores.Outlet.BELOW;
    // The Flotilla's Works that have the good in their row or make or use it now.
    public final List<Work> works = new ArrayList<Work>();
    // The Flotilla's pops' upkeep; null for goods pops don't use, or while it is paused.
    public Pops pops;
    // The ships' supplies bill while the Flotilla is detached.
    public float bill;
    // The ships with a Work that has the good in its row, or whose pops eat it.
    public final List<Ship> ships = new ArrayList<Ship>();
    // Works with a line stopped short of the good or with no room for it.
    public final List<Idle> idle = new ArrayList<Idle>();
    public Outlook outlook;

    Good(String good) {
      this.good = good;
    }

    public int idleShort() {
      return idleCount(true);
    }

    public int idleFull() {
      return idleCount(false);
    }

    private int idleCount(boolean isShort) {
      int n = 0;
      for (Idle i : idle) {
        if (i.isShort == isShort) {
          n++;
        }
      }
      return n;
    }
  }

  public static final class Work {

    public final int sheet;
    public final String workId;
    public final int size;
    public float made;
    public float used;
    // Makes or uses the good now.
    public boolean running;
    public WorkStatus status;
    // A stopped line that has the good: its reason and the good behind it. Otherwise the Work's
    // own reason.
    public WorkStatus.Reason reason = WorkStatus.Reason.NONE;
    public String reasonGood;
    // A stopped Work: its row at the sheet's efficiency.
    public float wouldMake;
    public float wouldUse;

    Work(int sheet, String workId, int size) {
      this.sheet = sheet;
      this.workId = workId;
      this.size = size;
    }
  }

  public static final class Pops {

    public float perMonth;
    // The pops it feeds, lent pops included.
    public float pops;
    public float lentPops;
    public boolean off;
    public boolean isShort;
  }

  public static final class Ship {

    public final int sheet;
    // Its Works and its own pops' upkeep.
    public float made;
    public float used;
    public float upkeep;
    public float pops;
    public boolean upkeepShort;
    public final List<Work> works = new ArrayList<Work>();

    Ship(int sheet) {
      this.sheet = sheet;
    }

    public int listed() {
      return works.size();
    }

    public int running() {
      int n = 0;
      for (Work w : works) {
        if (w.running) {
          n++;
        }
      }
      return n;
    }
  }

  public static final class Idle {

    public final int sheet;
    public final String workId;
    // Short of the good (input empty); otherwise its output has no room.
    public final boolean isShort;
    public final WorkStatus.Reason reason;

    Idle(int sheet, String workId, boolean isShort, WorkStatus.Reason reason) {
      this.sheet = sheet;
      this.workId = workId;
      this.isShort = isShort;
      this.reason = reason;
    }
  }

  public enum Kind {
    EMPTY,
    FULL_IN,
    SOLD,
    TO_CARGO,
    CARGO_FULL,
    NOWHERE,
    SHORT,
    STEADY,
    NONE
  }

  public enum Level {
    OK,
    WARN,
    BAD
  }

  // n is whole days for EMPTY and FULL_IN, Works for SHORT, else 0.
  public static final class Outlook {

    public final Kind kind;
    public final int n;
    public final Level level;

    Outlook(Kind kind, int n, Level level) {
      this.kind = kind;
      this.n = n;
      this.level = level;
    }
  }

  // ships: in colony order, null for a ship that is not in your fleet. paused: the Flotilla is
  // paused, given when flotilla is its standing sheet (which reads as if it ran). Paused, its
  // stockpile stands still; paused or detached, no surplus leaves it, so the outlook doesn't
  // read the outlet.
  public static Good of(String good, TickSheet flotilla, List<TickSheet> ships, boolean paused) {
    paused |= flotilla.s.paused;
    Good g = new Good(good);
    g.stockpile = flotilla.stock(good);
    TickSheet.Store store = flotilla.stores.get(good);
    g.amount = store == null ? 0f : store.target;
    g.outlet = Stores.outlet(flotilla, good);
    works(good, flotilla, FLOTILLA, g.works);
    for (Work w : g.works) {
      g.made += w.made;
      g.used += w.used;
    }
    Upkeep.Line line = flotilla.s.paused ? null : flotilla.upkeep.line(good);
    if (line != null) {
      g.pops = new Pops();
      g.pops.perMonth = line.perMonth;
      g.pops.pops = flotilla.upkeep.pops;
      g.pops.lentPops = Math.max(0f, flotilla.s.lentPops);
      g.pops.off = line.off;
      g.pops.isShort = line.isShort();
      g.used += line.off ? 0f : line.perMonth;
    }
    if (Commod.SUPPLIES.equals(good) && flotilla.s.detached && !flotilla.s.paused) {
      g.bill = Math.max(0f, flotilla.s.detachedSuppliesPerMonth);
      g.used += g.bill;
    }
    idle(g, flotilla, FLOTILLA);
    g.stockpileNet = paused ? 0f : g.made - g.used;
    for (int i = 0; i < ships.size(); i++) {
      TickSheet t = ships.get(i);
      if (t == null) {
        continue;
      }
      Ship ship = ship(good, t, i);
      if (ship != null) {
        g.ships.add(ship);
        g.made += ship.made;
        g.used += ship.used;
        if (t.s.toStockpile) {
          g.stockpileNet += ship.made - ship.used;
        }
      }
      idle(g, t, i);
    }
    g.net = g.made - g.used;
    g.outlook = outlook(g.stockpileNet, g.stockpile, g.amount,
        !paused && flotilla.s.flagsAct() ? g.outlet : null, g.idleShort(), g.idleFull(),
        g.made > EPS || g.used > EPS);
    return g;
  }

  // Section 4's outlook. At the amount, the outlet reading tells where the surplus goes. That
  // holds while something makes more than is used, and also while a Work stands idle with no
  // room for the good: it has stopped, so the net no longer shows it. outlet is null while the
  // Flotilla is detached or paused: then only a Work idle with no room says the Works stop.
  // Past MAX_DAYS it reads steady.
  public static Outlook outlook(float net, float stock, float amount, Stores.Outlet outlet,
      int idleShort, int idleFull, boolean active) {
    if (idleShort > 0) {
      return new Outlook(Kind.SHORT, idleShort, Level.WARN);
    }
    if (outlet == null && idleFull > 0) {
      return new Outlook(Kind.NOWHERE, 0, Level.WARN);
    }
    if (outlet != null && outlet != Stores.Outlet.BELOW && (net > EPS || idleFull > 0)) {
      switch (outlet) {
        case SELLS:
          return new Outlook(Kind.SOLD, 0, Level.OK);
        case TO_CARGO:
          return new Outlook(Kind.TO_CARGO, 0, Level.OK);
        case CARGO_FULL:
          return new Outlook(Kind.CARGO_FULL, 0, Level.WARN);
        default:
          return new Outlook(Kind.NOWHERE, 0, Level.WARN);
      }
    }
    if (net < -EPS) {
      float days = days(Math.max(0f, stock) / -net);
      if (days <= MAX_DAYS) {
        return new Outlook(Kind.EMPTY, (int) days,
            days < 10 ? Level.BAD : days < 30 ? Level.WARN : Level.OK);
      }
    } else if (net > EPS) {
      float days = days(Math.max(0f, amount - stock) / net);
      if (days <= MAX_DAYS) {
        return new Outlook(Kind.FULL_IN, (int) days, Level.OK);
      }
    }
    return new Outlook(active ? Kind.STEADY : Kind.NONE, 0, Level.OK);
  }

  public static final int MAX_DAYS = 999;

  private static float days(float months) {
    return (float) Math.floor(months * 30f);
  }

  // A ship's line: its Works and its own pops' upkeep. Null when neither has the good.
  private static Ship ship(String good, TickSheet t, int sheet) {
    Ship ship = new Ship(sheet);
    works(good, t, sheet, ship.works);
    for (Work w : ship.works) {
      ship.made += w.made;
      ship.used += w.used;
    }
    Upkeep.Line line = t.s.paused ? null : t.upkeep.line(good);
    boolean eats = line != null && !line.off && line.perMonth > 0f;
    if (eats) {
      ship.upkeep = line.perMonth;
      ship.pops = t.upkeep.pops;
      ship.upkeepShort = line.isShort();
      ship.used += line.perMonth;
    }
    return ship.works.isEmpty() && !eats ? null : ship;
  }

  private static void works(String good, TickSheet t, int sheet, List<Work> into) {
    for (WorkState w : t.works) {
      TickSheet.WorkRun run = w.id == null ? null : t.run(w.id);
      if (run == null) {
        continue;
      }
      float made = value(run.makesPerMonth, good);
      float used = value(run.usesPerMonth, good);
      boolean listed = run.def != null && (run.def.makes(good) > 0f || run.def.uses(good) > 0f);
      if (!listed && made <= 0f && used <= 0f) {
        continue;
      }
      Work work = new Work(sheet, run.id, run.size);
      work.made = made;
      work.used = used;
      work.running = made > 0f || used > 0f;
      work.status = run.status;
      work.reason = run.reason;
      if (!work.running) {
        if (run.full.containsKey(good)) {
          work.reason = run.full.get(good);
          work.reasonGood = good;
        } else {
          for (TickSheet.LineRun line : run.lineRuns) {
            if (line.reason != WorkStatus.Reason.NONE && has(line.line, good)) {
              work.reason = line.reason;
              work.reasonGood = line.good;
              break;
            }
          }
        }
        if (run.def != null) {
          work.wouldMake = value(Production.makesPerMonth(run.def, t.efficiency, t.s.items,
              t.s.normalOrStory, t.k, t.shared), good);
          work.wouldUse = value(Production.usesPerMonth(run.def, t.efficiency, t.s.items,
              t.s.normalOrStory, t.k, t.shared), good);
        }
      }
      into.add(work);
    }
  }

  // Works with a line stopped short of the good or with no room for it (or a Mining Rig that
  // skips it), each Work once.
  private static void idle(Good g, TickSheet t, int sheet) {
    for (WorkState w : t.works) {
      TickSheet.WorkRun run = w.id == null ? null : t.run(w.id);
      if (run == null) {
        continue;
      }
      if (run.full.containsKey(g.good)) {
        g.idle.add(new Idle(sheet, run.id, false, run.full.get(g.good)));
        continue;
      }
      for (TickSheet.LineRun line : run.lineRuns) {
        if (line.running || !g.good.equals(line.good)) {
          continue;
        }
        boolean isShort = line.reason == WorkStatus.Reason.INPUT_EMPTY;
        if (isShort || line.reason == WorkStatus.Reason.OUTPUT_FULL
            || line.reason == WorkStatus.Reason.HOLD_FULL) {
          g.idle.add(new Idle(sheet, run.id, isShort, line.reason));
          break;
        }
      }
    }
  }

  private static boolean has(WorkSize.Line line, String good) {
    return line.makes.containsKey(good) || line.uses.containsKey(good);
  }

  private static float value(Map<String, Float> map, String key) {
    Float v = map.get(key);
    return v == null ? 0f : v.floatValue();
  }
}
