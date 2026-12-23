package nomad.campaign.econ.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class WorkCatalog {

  public static final String PATH = "data/config/nomad/nomad_work_sizes.csv";

  public static final WorkCatalog EMPTY =
      new WorkCatalog(new LinkedHashMap<String, WorkDef>(), Growth.FLOTILLA);

  private final Map<String, WorkDef> byId;
  private final List<WorkDef> inOrder;
  private final Growth growth;
  // The catalogs made for a ship or the Flotilla as it stands, the latest last (#54).
  private final List<WorkCatalog> standing = new ArrayList<WorkCatalog>();
  private static final int STANDING_KEPT = 12;

  private WorkCatalog(Map<String, WorkDef> byId, Growth growth) {
    this.byId = Collections.unmodifiableMap(byId);
    this.inOrder = Collections.unmodifiableList(new ArrayList<WorkDef>(byId.values()));
    this.growth = growth;
  }

  // The same Works where they stand (#54): what a point is worth follows the pops of the ship or
  // the Flotilla and the items the whole fleet uses.
  public WorkCatalog forState(FlotillaState s) {
    if (s == null || byId.isEmpty()) {
      return this;
    }
    Growth here = growth.at(s.ship, s.residents, s.fleetItems);
    if (here.same(growth)) {
      return this;
    }
    synchronized (standing) {
      for (WorkCatalog c : standing) {
        if (here.same(c.growth)) {
          return c;
        }
      }
      Map<String, WorkDef> defs = new LinkedHashMap<String, WorkDef>();
      for (WorkDef def : inOrder) {
        defs.put(def.id, def.at(here));
      }
      WorkCatalog out = new WorkCatalog(defs, here);
      standing.add(out);
      if (standing.size() > STANDING_KEPT) {
        standing.remove(0);
      }
      return out;
    }
  }

  public Growth growth() {
    return growth;
  }

  public static WorkCatalog build(List<WorkSize> rows, List<String> problems) {
    return build(rows, problems, Growth.FLOTILLA);
  }

  public static WorkCatalog build(List<WorkSize> rows, List<String> problems, Growth given) {
    Growth growth = given == null ? Growth.FLOTILLA : given;
    Map<String, List<WorkSize>> grouped = new LinkedHashMap<String, List<WorkSize>>();
    if (rows != null) {
      for (WorkSize row : rows) {
        List<WorkSize> list = grouped.get(row.work);
        if (list == null) {
          list = new ArrayList<WorkSize>();
          grouped.put(row.work, list);
        }
        list.add(row);
      }
    }
    Map<String, WorkDef> byId = new LinkedHashMap<String, WorkDef>();
    for (Map.Entry<String, List<WorkSize>> entry : grouped.entrySet()) {
      WorkDef def = define(entry.getKey(), entry.getValue(), problems, growth);
      if (def != null) {
        byId.put(def.id, def);
      }
    }
    checkTiers(byId, problems);
    return new WorkCatalog(byId, growth);
  }

  // A tier names a line and, past the first tier, a tier it upgrades from in the same line.
  private static void checkTiers(Map<String, WorkDef> byId, List<String> problems) {
    for (WorkDef def : byId.values()) {
      if (!def.isTiered()) {
        continue;
      }
      String from = def.from();
      if (def.tier() > 1 && (from.isEmpty() || byId.get(from) == null)) {
        problems.add(def.id + ": tier " + def.tier() + " upgrades from '" + from
            + "', which is not a Work");
      } else if (!from.isEmpty() && byId.get(from) != null
          && !byId.get(from).line().equals(def.line())) {
        problems.add(def.id + ": it upgrades from " + from + ", which is in another line");
      }
    }
  }

  private static WorkDef define(String work, List<WorkSize> rows, List<String> problems,
      Growth growth) {
    // A Work that grows by formula (#28) has only its size 1 row; other sizes from add-on
    // tables would break the formula, so they are left out.
    WorkSize formula = null;
    for (WorkSize row : rows) {
      if (row.size == 1 && (row.param(WorkDef.PARAM_GROWS, 0f) > 0f
          || row.param(WorkDef.PARAM_INDUSTRY, 0f) > 0f)) {
        formula = row;
      }
    }
    if (formula != null && rows.size() > 1) {
      problems.add(work + ": it grows by formula, so its rows past size 1 are ignored");
      rows = java.util.Collections.singletonList(formula);
    }
    WorkSize[] sizes = new WorkSize[rows.size()];
    for (WorkSize row : rows) {
      if (row.size > sizes.length) {
        problems.add(work + ": its sizes do not run from 1 with no gap (found size " + row.size
            + " among " + sizes.length + " row(s))");
        return null;
      }
      if (sizes[row.size - 1] != null) {
        problems.add(work + ": two rows give size " + row.size + " (" + sizes[row.size - 1].rowId
            + " and " + row.rowId + ")");
        return null;
      }
      sizes[row.size - 1] = row;
    }
    WorkSize first = sizes[0];
    if (!WorkDef.CATEGORIES.contains(first.category)) {
      problems.add(work + ": category '" + first.category + "' is not one of "
          + WorkDef.CATEGORIES);
      return null;
    }
    String scope = first.scope.isEmpty() ? WorkDef.SCOPE_FLOTILLA : first.scope;
    if (!WorkDef.SCOPE_FLEET.equals(scope) && !WorkDef.SCOPE_FLOTILLA.equals(scope)) {
      problems.add(work + ": scope '" + scope + "' is neither " + WorkDef.SCOPE_FLEET + " nor "
          + WorkDef.SCOPE_FLOTILLA);
      return null;
    }
    return new WorkDef(first, first.category, scope, sizes, growth);
  }

  // The tiers a Work can upgrade to next (#28): one, or two at a branch.
  public List<WorkDef> nextTiers(String id) {
    List<WorkDef> out = new ArrayList<WorkDef>();
    if (id == null) {
      return out;
    }
    for (WorkDef def : inOrder) {
      if (id.equals(def.from())) {
        out.add(def);
      }
    }
    return out;
  }

  // The other tiers that upgrade from the same tier as this one (its branch siblings).
  public List<WorkDef> siblings(String id) {
    List<WorkDef> out = new ArrayList<WorkDef>();
    WorkDef def = work(id);
    if (def == null || def.from().isEmpty()) {
      return out;
    }
    for (WorkDef other : nextTiers(def.from())) {
      if (!other.id.equals(id)) {
        out.add(other);
      }
    }
    return out;
  }

  public WorkDef work(String id) {
    return id == null ? null : byId.get(id);
  }

  public WorkSize size(String id, int size) {
    WorkDef def = work(id);
    return def == null ? null : def.size(size);
  }

  // The row of a Work as it stands: its size, core, item and whether it is improved.
  public WorkSize row(WorkState w) {
    WorkDef def = w == null ? null : work(w.id);
    return def == null ? null : def.row(w);
  }

  public List<WorkDef> works() {
    return inOrder;
  }

  public List<String> ids() {
    return Collections.unmodifiableList(new ArrayList<String>(byId.keySet()));
  }

  public boolean isEmpty() {
    return byId.isEmpty();
  }
}
