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
import nomad.campaign.NomadModel;
import nomad.campaign.econ.Commod;
import nomad.campaign.econ.model.Brokerage;
import nomad.campaign.econ.model.FleetRound;
import nomad.campaign.econ.model.GoodsFigures;
import nomad.campaign.econ.model.StoreFlags;
import nomad.campaign.econ.model.Stores;
import nomad.campaign.econ.model.TickSheet;
import nomad.campaign.econ.model.Upkeep;
import nomad.campaign.econ.model.WorkState;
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
    // What it sells for here now, null where no colony buys it.
    Brokerage.Quote price;
    boolean unused;
    String outlook = "";
    GoodsFigures.Level outlookLevel = GoodsFigures.Level.OK;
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
    // A Brokerage or, on a ship, a Grand Exchange carries out the sell orders.
    boolean broker = flotilla.work(Works.BROKERAGE) != null;
    for (NomadColony c : data.getColonies().values()) {
      FleetMemberAPI m = NomadColonies.member(fleet, c.getMemberId());
      Ship ship = new Ship(c, m, m == null ? null : NomadColonies.preview(c, m, shut));
      ships.add(ship);
      broker |= ship.sheet != null && (ship.sheet.work(Works.BROKERAGE) != null
          || ship.sheet.work(Works.GRAND_EXCHANGE) != null);
    }
    this.brokerage = broker;
    this.brokerUnits = Brokerage.unitsPerMonth(flotilla.sheet);
    float sold = 0f;
    for (String good : Commod.STORED) {
      sold += data.getMonthSold(good) + data.getMonthSoldFromCargo(good);
    }
    this.brokerSold = sold;

    List<TickSheet> sheets = new ArrayList<TickSheet>();
    for (Ship ship : ships) {
      sheets.add(ship.sheet);
    }
    for (String[] group : GROUPS) {
      for (String good : group) {
        rows.put(good, row(good, cargo, sheets));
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
    return NomadModel.cargoReserve(NomadFlotillaView.playerFleet(), good);
  }

  // sheets: the ships' previews in the order of ships, null for a ship away.
  private Row row(String good, CargoAPI cargo, List<TickSheet> sheets) {
    TickSheet f = sheet();
    Row r = new Row(good);
    r.flags = flotilla.state.flags(good);
    r.keep = data.getCargoKeep(good);
    r.monthToCargo = data.getMonthToCargo(good);
    r.monthFromCargo = data.getMonthFromCargo(good);
    r.monthSold = data.getMonthSold(good);
    r.monthSoldFromCargo = data.getMonthSoldFromCargo(good);
    r.price = Brokerage.quote(flotilla.sheet, good);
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

    // The standing sheet while paused; the live state says whether the stockpile stands still.
    GoodsFigures.Good g = GoodsFigures.of(good, f, sheets, flotilla.state.paused);
    r.made = g.made;
    r.used = g.used;
    r.net = g.net;
    r.outlet = g.outlet;
    r.outlook = outlookText(g.outlook, good);
    r.outlookLevel = g.outlook.level;

    flotillaLines(r, g);
    boolean shipWorks = false;
    for (GoodsFigures.Ship s : g.ships) {
      shipLine(r, s);
      shipWorks |= !s.works.isEmpty();
    }
    for (int i = 0; i < ships.size(); i++) {
      Ship ship = ships.get(i);
      if (ship.sheet == null && ship.colony.stock(good) >= 1f) {
        r.lines.add(new Line(ship.name(), false, false, Float.NaN, Float.NaN,
            text("gd_state_storage"), true, false));
      }
    }

    places(r);
    r.unused = g.works.isEmpty() && !shipWorks && r.made < SMALL && r.used < SMALL
        && r.total() < 1f;
    warnings(r, g);
    return r;
  }

  private static String outlookText(GoodsFigures.Outlook o, String good) {
    switch (o.kind) {
      case EMPTY:
        return text("gd_out_empty", Integer.toString(o.n));
      case FULL_IN:
        // n 0: at or past the amount while nothing takes the surplus (a detached farm runs on).
        return o.n == 0 ? text("gd_out_full") : text("gd_out_full_in", Integer.toString(o.n));
      case SOLD:
        return text("gd_out_sold");
      case TO_CARGO:
        return text("gd_out_to_cargo");
      case CARGO_FULL:
        return text(Commod.FUEL.equals(good) ? "gd_out_tanks_full" : "gd_out_cargo_full");
      case NOWHERE:
        return text("gd_out_stop");
      case SHORT:
        return o.n == 1 ? text("gd_out_short_one") : text("gd_out_short", Integer.toString(o.n));
      case STEADY:
        return text("gd_out_steady");
      default:
        return text("gd_out_none");
    }
  }

  // The Flotilla's Works that make or use the good, in card order, each stopped one with what
  // it would make or use; its pops' upkeep; the detached bill.
  private void flotillaLines(Row r, GoodsFigures.Good g) {
    List<Line> works = new ArrayList<Line>();
    for (WorkState w : flotilla.works()) {
      GoodsFigures.Work work = null;
      for (GoodsFigures.Work candidate : g.works) {
        if (candidate.workId.equals(w.id)) {
          work = candidate;
        }
      }
      if (work == null) {
        continue;
      }
      works.add(new Line(sized(flotilla.workName(w.id), work.size), false, true, work.made,
          work.used, flotilla.stateText(w.id), !work.running, false));
      String would = work.running ? null
          : work.wouldMake >= SMALL ? text("gd_would_make", amount(work.wouldMake))
          : work.wouldUse >= SMALL ? text("gd_would_use", amount(work.wouldUse)) : null;
      if (would != null) {
        works.add(new Line(would, false, true, Float.NaN, Float.NaN, null, true, false));
      }
    }
    Line upkeep = null;
    if (g.pops != null && g.pops.perMonth >= SMALL) {
      String pops = NomadPanelFigures.heads(g.pops.pops);
      String label = g.pops.lentPops >= 0.5f
          ? text("gd_line_upkeep_lent", pops, NomadPanelFigures.heads(g.pops.lentPops))
          : text("gd_line_upkeep", pops);
      String state = g.pops.isShort ? text("gd_state_short")
          : g.pops.off ? text("gd_state_not_handed_out") : text("gd_state_handed_out");
      upkeep = new Line(label, false, true, Float.NaN, g.pops.off ? 0f : g.pops.perMonth, state,
          g.pops.off, g.pops.isShort);
    }
    Line bill = g.bill < SMALL ? null : new Line(text("gd_line_bill"), false, true, Float.NaN,
        g.bill, text("gd_state_detached"), false, false);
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
  }

  // A ship's Works and pops, summed into one line; its hover splits it by Work.
  private void shipLine(Row r, GoodsFigures.Ship s) {
    Ship ship = ships.get(s.sheet);
    TickSheet t = ship.sheet;
    List<String[]> tip = new ArrayList<String[]>();
    for (GoodsFigures.Work w : s.works) {
      tip.add(new String[] {
          sized(NomadFlotillaView.workName(t.catalog, w.workId), w.size), figures(w.made, w.used) });
    }
    if (s.upkeep >= SMALL) {
      tip.add(new String[] { text("gd_ship_tip_upkeep"), figures(0f, s.upkeep) });
    }
    String label = s.upkeep >= SMALL
        ? text("gd_line_ship_pops", ship.name(), NomadPanelFigures.heads(s.pops)) : ship.name();
    int listed = s.listed();
    int running = s.running();
    String state = s.upkeepShort ? text("gd_state_short")
        : running == listed ? text("gd_state_running")
        : text("gd_state_some", Integer.toString(running), Integer.toString(listed));
    Line line = new Line(label, false, false, s.made, s.used, state, running < listed,
        s.upkeepShort);
    line.tip.addAll(tip);
    r.lines.add(line);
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

  // What the mark says: Works idle for the good (the Flotilla's and the ships'), the pops short
  // of it, the amount cut for Space, the surplus held back by full cargo or tanks.
  private void warnings(Row r, GoodsFigures.Good g) {
    for (GoodsFigures.Idle idle : g.idle) {
      if (idle.sheet == GoodsFigures.FLOTILLA) {
        r.warnings.add(NomadStrings.get("nomad_topbar", "topbar_tip_work",
            flotilla.workName(idle.workId), flotilla.stateText(idle.workId)));
      } else {
        Ship ship = ships.get(idle.sheet);
        r.warnings.add(text("gd_warn_ship_work",
            NomadFlotillaView.workName(ship.sheet.catalog, idle.workId), ship.name(),
            text(idle.isShort ? "gd_why_short" : "gd_why_full", r.name)));
      }
    }
    boolean popsShort = g.pops != null && g.pops.isShort;
    for (GoodsFigures.Ship s : g.ships) {
      popsShort |= s.upkeepShort;
    }
    if (popsShort) {
      r.warnings.add(text("gd_warn_pops_short", r.name));
      r.bad = Commod.FOOD.equals(r.good);
    }
    if (r.cut) {
      r.warnings.add(text("gd_warn_cut", NomadPanelFigures.heads(r.amount)));
    }
    if (!flotilla.paused && r.outlet == Stores.Outlet.CARGO_FULL) {
      r.warnings.add(text(Commod.FUEL.equals(r.good) ? "gd_warn_tanks_full"
          : "gd_warn_cargo_full"));
    }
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
