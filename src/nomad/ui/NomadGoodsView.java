package nomad.ui;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.CargoAPI;
import com.fs.starfarer.api.fleet.FleetMemberAPI;

import nomad.NomadStrings;
import nomad.campaign.NomadColonies;
import nomad.campaign.NomadSettings;
import nomad.campaign.econ.Commod;
import nomad.campaign.econ.model.Brokerage;
import nomad.campaign.econ.model.FleetRound;
import nomad.campaign.econ.model.StoreFlags;
import nomad.campaign.econ.model.Stores;
import nomad.campaign.econ.model.TickSheet;
import nomad.campaign.econ.model.Upkeep;
import nomad.campaign.econ.model.WorkSize;
import nomad.campaign.econ.model.WorkState;
import nomad.campaign.econ.model.WorkStatus;
import nomad.campaign.econ.model.Works;
import nomad.data.NomadColony;
import nomad.data.NomadFleetData;

// The Commodities tab's figures, worked out once per rebuild: the Flotilla's preview, one
// preview per centralised ship in your fleet, and a row of plain figures per stored good.
final class NomadGoodsView {

  // The five groups of the list, in a fixed order, and their heading keys.
  static final String[][] GROUPS = {
      { Commod.FOOD, Commod.DOMESTIC_GOODS, Commod.LUXURY_GOODS },
      { Commod.SUPPLIES, Commod.FUEL },
      { Commod.ORE, Commod.RARE_ORE, Commod.ORGANICS, Commod.VOLATILES },
      { Commod.METALS, Commod.RARE_METALS, Commod.HEAVY_MACHINERY },
      { Commod.HAND_WEAPONS, Commod.DRUGS, Commod.ORGANS } };
  static final String[] GROUP_KEYS = {
      "gd_group_needs", "gd_group_fleet", "gd_group_raw", "gd_group_refined", "gd_group_trade" };

  private static final float SMALL = 0.05f;

  // A centralised ship: its preview while it is in your fleet, null while it is away.
  static final class Ship {

    final NomadColony colony;
    final FleetMemberAPI member;
    final TickSheet sheet;

    Ship(NomadColony colony, FleetMemberAPI member, TickSheet sheet) {
      this.colony = colony;
      this.member = member;
      this.sheet = sheet;
    }

    String name() {
      String name = member != null ? member.getShipName() : colony.getShipName();
      return name == null || name.isEmpty() ? colony.getMemberId() : name;
    }
  }

  // One line of the drop-down's table. Made and used are a month; NaN shows as nothing.
  static final class Line {

    final String text;
    final boolean heading;
    final boolean indent;
    final float made;
    final float used;
    final String state;
    final boolean stopped;
    final boolean bad;
    // The ship line's hover: label and figure pairs.
    final List<String[]> tip = new ArrayList<String[]>();

    Line(String text, boolean heading, boolean indent, float made, float used, String state,
        boolean stopped, boolean bad) {
      this.text = text;
      this.heading = heading;
      this.indent = indent;
      this.made = made;
      this.used = used;
      this.state = state;
      this.stopped = stopped;
      this.bad = bad;
    }
  }

  // One line of Where it is.
  static final class Place {

    final String text;
    final float units;
    final boolean away;

    Place(String text, float units, boolean away) {
      this.text = text;
      this.units = units;
      this.away = away;
    }
  }

  // The figures of one good, for its line and its drop-down.
  static final class Row {

    final String good;
    final String name;
    float made;
    float used;
    float net;
    float stock;
    float asked;
    float amount;
    float min;
    float reserved;
    boolean cut;
    float cargo;
    float aboard;
    int flags;
    float keep;
    // Where the surplus goes once the stockpile is at its amount.
    Stores.Outlet outlet = Stores.Outlet.BELOW;
    // This month's moves (the ledger).
    float monthToCargo;
    float monthFromCargo;
    float monthSold;
    float monthSoldFromCargo;
    boolean unused;
    // Empty until the model's figures arrive.
    String outlook = "";
    boolean outlookWarn;
    // What the mark says, and whether it shows in the bad colour (pops short of food).
    final List<String> warnings = new ArrayList<String>();
    boolean bad;
    final List<Line> lines = new ArrayList<Line>();
    final List<Place> places = new ArrayList<Place>();

    Row(String good) {
      this.good = good;
      this.name = NomadUi.commodityName(good);
    }

    boolean takes() {
      return StoreFlags.has(flags, StoreFlags.IN);
    }

    StoreFlags.Cargo cargoRule() {
      return StoreFlags.cargo(flags);
    }

    boolean sells() {
      return StoreFlags.has(flags, StoreFlags.SELL);
    }

    boolean sellsCargo() {
      return StoreFlags.has(flags, StoreFlags.SELL_CARGO);
    }

    boolean handsOut() {
      return Upkeep.handedOut(good, flags);
    }

    float total() {
      return stock + aboard + cargo;
    }
  }

  final NomadFleetData data;
  // The Flotilla's view: its sheet, its standing sheet while paused, its state and live.
  final NomadFlotillaView flotilla;
  final List<Ship> ships = new ArrayList<Ship>();
  final Map<String, Row> rows = new LinkedHashMap<String, Row>();
  final boolean brokerage;
  // Units a month the Brokerages may sell for the Flotilla, and units sold this month.
  final float brokerUnits;
  final float brokerSold;

  final float cargoUsed;
  final float cargoMax;
  final float fuel;
  final float fuelMax;
  final float suppliesPerMonth;
  final float fuelPerLightYear;

  private NomadGoodsView(NomadFleetData data) {
    this.data = data;
    this.flotilla = NomadFlotillaView.of(data, null, false);
    CampaignFleetAPI fleet = NomadFlotillaView.playerFleet();
    CargoAPI cargo = fleet == null ? null : fleet.getCargo();
    this.cargoUsed = cargo == null ? 0f : cargo.getSpaceUsed();
    this.cargoMax = cargo == null ? 0f : cargo.getMaxCapacity();
    this.fuel = cargo == null ? 0f : cargo.getFuel();
    this.fuelMax = cargo == null ? 0f : cargo.getMaxFuel();
    boolean logistics = fleet != null && fleet.getLogistics() != null;
    this.suppliesPerMonth = logistics ? fleet.getLogistics().getTotalSuppliesPerDay() * 30f : 0f;
    this.fuelPerLightYear = logistics ? fleet.getLogistics().getFuelCostPerLightYear() : 0f;

    // The ships' previews stop the lines whose output the stockpile can't take, as the tick does.
    Map<String, Stores.Outlet> shut = flotilla.state.flagsAct() ? FleetRound.shut(flotilla.sheet)
        : null;
    boolean broker = flotilla.work(Works.BROKERAGE) != null;
    for (NomadColony c : data.getColonies().values()) {
      FleetMemberAPI m = NomadColonies.member(fleet, c.getMemberId());
      Ship ship = new Ship(c, m, m == null ? null : NomadColonies.preview(c, m, shut));
      ships.add(ship);
      broker |= ship.sheet != null && ship.sheet.work(Works.BROKERAGE) != null;
    }
    this.brokerage = broker;
    this.brokerUnits = Brokerage.unitsPerMonth(flotilla.sheet);
    float sold = 0f;
    for (String good : Commod.STORED) {
      sold += data.getMonthSold(good) + data.getMonthSoldFromCargo(good);
    }
    this.brokerSold = sold;

    for (String[] group : GROUPS) {
      for (String good : group) {
        rows.put(good, row(good, cargo));
      }
    }
  }

  static NomadGoodsView of(NomadFleetData data) {
    return new NomadGoodsView(data);
  }

  boolean live() {
    return flotilla.live;
  }

  // The sheet the list reads: the standing sheet while the Flotilla is paused.
  TickSheet sheet() {
    return flotilla.standing;
  }

  float reserve(String good) {
    if (Commod.SUPPLIES.equals(good)) {
      return suppliesPerMonth / 30f
          * NomadSettings.getFloat("nomad_autotransfer_reserve_days_supplies", 30f);
    }
    if (Commod.FUEL.equals(good)) {
      return fuelPerLightYear * NomadSettings.getFloat("nomad_autotransfer_reserve_ly_fuel", 10f);
    }
    return 0f;
  }

  private Row row(String good, CargoAPI cargo) {
    TickSheet f = sheet();
    Row r = new Row(good);
    r.flags = flotilla.state.flags(good);
    r.keep = data.getCargoKeep(good);
    r.outlet = Stores.outlet(flotilla.sheet, good);
    r.monthToCargo = data.getMonthToCargo(good);
    r.monthFromCargo = data.getMonthFromCargo(good);
    r.monthSold = data.getMonthSold(good);
    r.monthSoldFromCargo = data.getMonthSoldFromCargo(good);
    r.stock = flotilla.sheet.stock(good);
    r.asked = flotilla.state.target(good);
    TickSheet.Store store = f.stores.get(good);
    if (store != null) {
      r.min = store.minTarget;
      r.amount = store.target;
      r.reserved = store.reserved;
      r.cut = store.target + 0.5f < NomadPanelFigures.keptTarget(r.asked, store.minTarget);
    }
    r.cargo = cargo == null ? 0f
        : Commod.FUEL.equals(good) ? cargo.getFuel() : cargo.getCommodityQuantity(good);

    boolean anyWork = flotillaLines(r, f);
    for (Ship ship : ships) {
      anyWork |= shipLine(r, ship);
    }
    float made = 0f;
    float used = 0f;
    for (Line line : r.lines) {
      made += Float.isNaN(line.made) ? 0f : line.made;
      used += Float.isNaN(line.used) ? 0f : line.used;
    }
    r.made = made;
    r.used = used;
    r.net = made - used;

    places(r);
    r.unused = !anyWork && made < SMALL && used < SMALL && r.total() < 1f;
    warnings(r, f);
    return r;
  }

  // The Flotilla's Works that make or use the good, its pops' upkeep, and the detached bill.
  // True if a Work on the Flotilla has the good in its table row.
  private boolean flotillaLines(Row r, TickSheet f) {
    String good = r.good;
    List<Line> works = new ArrayList<Line>();
    boolean any = false;
    for (WorkState w : flotilla.works()) {
      TickSheet.WorkRun run = f.run(w.id);
      boolean listed = rowHas(f, w, good);
      float made = run == null ? 0f : value(run.makesPerMonth, good);
      float used = run == null ? 0f : value(run.usesPerMonth, good);
      if (!listed && made < SMALL && used < SMALL) {
        continue;
      }
      any = true;
      boolean runs = run != null && run.status == WorkStatus.RUNNING;
      works.add(new Line(sized(flotilla.workName(w.id), w.size), false, true, made, used,
          flotilla.stateText(w.id), !runs, false));
    }
    Line upkeep = upkeepLine(f, good);
    Line bill = billLine(f, good);
    if (!works.isEmpty() || upkeep != null || bill != null) {
      r.lines.add(new Line(text("gd_line_flotilla"), true, false, Float.NaN, Float.NaN, null,
          false, false));
      r.lines.addAll(works);
      if (upkeep != null) {
        r.lines.add(upkeep);
      }
      if (bill != null) {
        r.lines.add(bill);
      }
    }
    return any;
  }

  private Line upkeepLine(TickSheet f, String good) {
    Upkeep.Line u = f.s.paused || f.upkeep == null ? null : f.upkeep.line(good);
    if (u == null || u.perMonth < SMALL) {
      return null;
    }
    String pops = NomadPanelFigures.heads(f.upkeep.pops);
    String label = f.s.lentPops >= 0.5f
        ? text("gd_line_upkeep_lent", pops, NomadPanelFigures.heads(f.s.lentPops))
        : text("gd_line_upkeep", pops);
    String state = u.isShort() ? text("gd_state_short")
        : u.off ? text("gd_state_not_handed_out") : text("gd_state_handed_out");
    return new Line(label, false, true, Float.NaN, u.off ? 0f : u.perMonth, state, u.off,
        u.isShort());
  }

  private static Line billLine(TickSheet f, String good) {
    if (!f.s.detached || !Commod.SUPPLIES.equals(good) || f.s.detachedSuppliesPerMonth < SMALL) {
      return null;
    }
    return new Line(text("gd_line_bill"), false, true, Float.NaN, f.s.detachedSuppliesPerMonth,
        text("gd_state_detached"), false, false);
  }

  // A ship's Works and pops, summed into one line. True if one of its Works has the good in its
  // table row.
  private boolean shipLine(Row r, Ship ship) {
    String good = r.good;
    if (ship.sheet == null) {
      if (ship.colony.stock(good) >= 1f) {
        r.lines.add(new Line(ship.name(), false, false, Float.NaN, Float.NaN,
            text("gd_state_storage"), true, false));
      }
      return false;
    }
    TickSheet t = ship.sheet;
    float made = 0f;
    float used = 0f;
    int listed = 0;
    int running = 0;
    List<String[]> tip = new ArrayList<String[]>();
    for (WorkState w : t.works) {
      TickSheet.WorkRun run = t.run(w.id);
      float m = run == null ? 0f : value(run.makesPerMonth, good);
      float u = run == null ? 0f : value(run.usesPerMonth, good);
      if (!rowHas(t, w, good) && m < SMALL && u < SMALL) {
        continue;
      }
      listed++;
      if (run != null && run.status == WorkStatus.RUNNING) {
        running++;
      }
      made += m;
      used += u;
      tip.add(new String[] {
          sized(NomadFlotillaView.workName(t.catalog, w.id), w.size), figures(m, u) });
    }
    Upkeep.Line upkeep = t.upkeep == null ? null : t.upkeep.line(good);
    boolean eats = upkeep != null && !upkeep.off && upkeep.perMonth >= SMALL;
    if (eats) {
      used += upkeep.perMonth;
      tip.add(new String[] { text("gd_ship_tip_upkeep"), figures(0f, upkeep.perMonth) });
    }
    if (listed == 0 && !eats) {
      return false;
    }
    String label = Upkeep.GOODS.contains(good)
        ? text("gd_line_ship_pops", ship.name(), NomadPanelFigures.heads(Upkeep.pops(t.s,
            t.residents)))
        : ship.name();
    boolean shortOf = eats && upkeep.isShort();
    String state = shortOf ? text("gd_state_short")
        : running == listed ? text("gd_state_running")
        : text("gd_state_some", Integer.toString(running), Integer.toString(listed));
    Line line = new Line(label, false, false, made, used, state, running < listed, shortOf);
    line.tip.addAll(tip);
    r.lines.add(line);
    return listed > 0;
  }

  private void places(Row r) {
    String good = r.good;
    r.places.add(new Place(text("gd_where_stockpile"), r.stock, false));
    float aboard = 0f;
    for (Ship ship : ships) {
      float units = ship.colony.stock(good);
      aboard += units;
      r.places.add(new Place(ship.sheet == null ? text("gd_where_storage", ship.name())
          : text("gd_where_aboard", ship.name()), units, ship.sheet == null));
    }
    r.aboard = aboard;
    r.places.add(new Place(text(Commod.FUEL.equals(good) ? "gd_where_tanks" : "gd_where_cargo"),
        r.cargo, false));
    r.places.add(new Place(text("gd_where_total"), r.total(), false));
  }

  // What the mark says: Works idle for the good, the pops short of it, the amount cut for Space.
  private void warnings(Row r, TickSheet f) {
    NomadPanelFigures.Stopped stopped = NomadPanelFigures.stopped(flotilla.sheet).get(r.good);
    if (stopped != null) {
      for (String workId : stopped.outOf) {
        r.warnings.add(NomadStrings.get("nomad_topbar", "topbar_tip_work",
            flotilla.workName(workId), flotilla.stateText(workId)));
      }
    }
    Upkeep.Line u = f.s.paused || f.upkeep == null ? null : f.upkeep.line(r.good);
    if (u != null && u.isShort()) {
      r.warnings.add(text("gd_warn_pops_short", r.name));
      r.bad = Commod.FOOD.equals(r.good);
    }
    if (r.cut) {
      r.warnings.add(text("gd_warn_cut", NomadPanelFigures.heads(r.amount)));
    }
    if (r.outlet == Stores.Outlet.CARGO_FULL) {
      r.warnings.add(text(Commod.FUEL.equals(r.good) ? "gd_warn_tanks_full"
          : "gd_warn_cargo_full"));
    }
  }

  private static boolean rowHas(TickSheet t, WorkState w, String good) {
    WorkSize row = w.size > 0 ? t.catalog.size(w.id, w.size) : null;
    return row != null && (row.makes(good) > 0f || row.uses(good) > 0f);
  }

  private static float value(Map<String, Float> perMonth, String good) {
    Float v = perMonth.get(good);
    return v == null ? 0f : v.floatValue();
  }

  private static String sized(String name, int size) {
    return size > 0 ? name + " " + size : name;
  }

  // "+150 / -20" for a ship hover line.
  private static String figures(float made, float used) {
    if (made >= SMALL && used >= SMALL) {
      return "+" + amount(made) + " / -" + amount(used);
    }
    return made >= SMALL ? "+" + amount(made) : used >= SMALL ? "-" + amount(used) : "0";
  }

  // An unsigned figure a month: "0", "3.4", "161", "1.2k".
  static String amount(float v) {
    String s = NomadWorkCardModel.compact(Math.abs(v));
    return s.startsWith("+") ? s.substring(1) : s;
  }

  static String text(String key, Object... args) {
    return args.length == 0 ? NomadStrings.get("nomad_goods", key)
        : NomadStrings.get("nomad_goods", key, args);
  }
}
