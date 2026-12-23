package nomad.ui;

import java.awt.Color;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.fleet.FleetMemberAPI;
import com.fs.starfarer.api.ui.Alignment;
import com.fs.starfarer.api.ui.ButtonAPI;
import com.fs.starfarer.api.ui.CustomPanelAPI;
import com.fs.starfarer.api.ui.CutStyle;
import com.fs.starfarer.api.ui.IntelUIAPI;
import com.fs.starfarer.api.ui.LabelAPI;
import com.fs.starfarer.api.ui.TooltipMakerAPI;

import nomad.NomadStrings;
import nomad.campaign.NomadCapacityUtil;
import nomad.campaign.NomadColonies;
import nomad.campaign.ark.ArkUpgrade;
import nomad.campaign.econ.NomadCapacity;
import nomad.data.NomadColony;
import nomad.data.NomadFleetData;
import nomad.intel.NomadIntel;

// The Centralised tab: laid out like the Decentralised tab, for the selected centralised ship.
// Left, the Decentralised column over the ship's colony (Local pops, Local space).
// Top right, a strip of the eligible ships to pick from. Below it, the ship's Works: its
// centralised industry slots, then its normal Works, built and run with the same cards, panel
// and build picker. The Work buttons act on the ship (NomadWorkActions via activeShip).
// The Supercapital tab is the same tab over the supercapitals, with nothing to enable or disable;
// an ark with a stage left to rebuild into (ArkUpgrade) shows what that takes beside its tile.
public final class NomadCentralTab {

  private NomadCentralTab() {
  }

  static final String P = "ct_";
  private static final String SEP = "*";

  private static final float PAD = 3f;
  private static final float OPAD = 10f;
  private static final float TIP_W = 360f;
  private static final float TILE_W = 210f;
  private static final float TILE_H = 64f;
  private static final float TILE_GAP = 8f;
  private static final float ICON = 56f;
  private static final float SIDE_W = 200f;
  private static final float BUTTON_H = 24f;
  private static final Color CLEAR = new Color(0, 0, 0, 0);

  enum Verb {
    SHIP,
    ENABLE,
    DISABLE,
    HAND_IN,
    REBUILD;

    final String wire = name().toLowerCase(Locale.ROOT);
  }

  // What each of the two tabs has open.
  private static final class Open {
    // The selected ship's fleet member id. A ship no longer listed falls back to the first one.
    String ship;
    // The open Work card and the build picker, as on the Decentralised tab.
    String work;
    boolean picking;
    boolean reveal;
    final NomadFlotillaTab.Scroll home = new NomadFlotillaTab.Scroll();
    final NomadFlotillaTab.Scroll wall = new NomadFlotillaTab.Scroll();
  }

  private static final Open CENTRALISED = new Open();
  private static final Open SUPERCAPITAL = new Open();

  private static boolean onSupercapitals() {
    NomadIntel intel = NomadIntel.get();
    return intel != null && NomadIntel.TAB_SUPERCAPITAL.equals(intel.getCurrentTab());
  }

  private static Open ui() {
    return onSupercapitals() ? SUPERCAPITAL : CENTRALISED;
  }

  // A ship with a colony of its own, which the Work buttons act on.
  static final class Ship {

    final NomadColony colony;
    final FleetMemberAPI member;

    Ship(NomadColony colony, FleetMemberAPI member) {
      this.colony = colony;
      this.member = member;
    }
  }

  // The selected ship, while the Centralised or the Supercapital tab is open and the ship has its
  // colony and is in the fleet. Null otherwise, and the Work buttons then act on the Flotilla.
  static Ship activeShip(NomadFleetData data) {
    NomadIntel intel = NomadIntel.get();
    String ship = ui().ship;
    if (data == null || ship == null || intel == null
        || !(NomadIntel.TAB_CENTRALISED.equals(intel.getCurrentTab()) || onSupercapitals())) {
      return null;
    }
    NomadColony c = data.getColony(ship);
    FleetMemberAPI m = c == null ? null : NomadColonies.member(NomadColonies.playerFleet(), ship);
    return m == null ? null : new Ship(c, m);
  }

  public static void saveScroll() {
    ui().home.save();
    ui().wall.save();
    NomadFlotillaTab.saveSharedScroll();
  }

  static void toggleSelected(String workId) {
    Open ui = ui();
    ui.work = workId == null || workId.isEmpty() || workId.equals(ui.work) ? null : workId;
    ui.reveal = ui.work != null;
  }

  static void setPicking(boolean picking) {
    Open ui = ui();
    ui.picking = picking;
    if (picking) {
      ui.work = null;
      ui.reveal = false;
    }
  }

  static String id(Verb verb, Object... args) {
    StringBuilder sb = new StringBuilder(P).append(verb.wire);
    for (Object arg : args) {
      sb.append(SEP).append(arg);
    }
    return sb.toString();
  }

  private static String[] parse(Object buttonId) {
    if (!(buttonId instanceof String) || !((String) buttonId).startsWith(P)) {
      return null;
    }
    return ((String) buttonId).substring(P.length()).split("\\*");
  }

  private static Verb verb(String[] parts) {
    for (Verb v : Verb.values()) {
      if (v.wire.equals(parts[0])) {
        return v;
      }
    }
    return null;
  }

  private static String arg(String[] parts, int i) {
    return i + 1 < parts.length ? parts[i + 1] : "";
  }

  static String text(String key, Object... args) {
    return args.length == 0 ? NomadStrings.get("nomad_central", key)
        : NomadStrings.get("nomad_central", key, args);
  }

  public static String tabLabel(boolean centralised) {
    return text(centralised ? "ct_tab_centralised" : "ct_tab_decentralised");
  }

  public static String superLabel() {
    return text("ct_tab_super");
  }

  // ---------- the tab

  public static TooltipMakerAPI build(CustomPanelAPI panel, float width, float bodyHeight,
      NomadIntel intel, NomadFleetData data) {
    float top = NomadTabbedPanels.BODY_TOP;
    CampaignFleetAPI fleet = NomadColonies.playerFleet();
    Open ui = ui();
    List<FleetMemberAPI> ships = onSupercapitals() ? NomadColonies.supercapitals(fleet)
        : NomadColonies.listed(fleet);
    FleetMemberAPI selected = null;
    for (FleetMemberAPI m : ships) {
      if (m.getId().equals(ui.ship)) {
        selected = m;
      }
    }
    if (selected == null && !ships.isEmpty()) {
      selected = ships.get(0);
    }
    ui.ship = selected == null ? null : selected.getId();
    ui.home.rest();
    ui.wall.rest();
    NomadTargetRow.releaseAll();

    NomadColony c = selected == null || data == null ? null : data.getColony(selected.getId());
    NomadFlotillaView view = c == null ? null
        : NomadFlotillaView.ofShip(data, c, selected, ui.work, ui.picking);
    if (view != null) {
      ui.work = view.selected;
      ui.picking = view.picking;
    }

    NomadGrid.Screen at = NomadGrid.Screen.of(width, bodyHeight);
    if (view != null) {
      NomadFlotillaTab.home(panel, at, top, view, ui.home);
    } else {
      notCentralised(panel, at.home, top, selected, ships.isEmpty());
    }

    float stripH = strip(panel, at.toolbar.x, top, at.toolbar.w, ships, selected, c, view);
    float belowY = stripH + NomadGrid.Screen.TOOLBAR_GAP;
    NomadGrid.Box below = new NomadGrid.Box(at.wall.x, belowY, at.wall.w,
        Math.max(0f, bodyHeight - belowY));
    if (view == null) {
      if (!onSupercapitals()) {
        TooltipMakerAPI el = panel.createUIElement(below.w, below.h, false);
        el.addPara(text(selected == null ? "ct_pick" : "ct_off_works"), NomadUi.gray(), 0f);
        panel.addUIElement(el).inTL(below.x, top + below.y);
      }
    } else if (view.picking) {
      NomadBuildPicker.build(NomadFlotillaTab.place(panel, below, top), below.w, below.h, view);
    } else {
      NomadFlotillaTab.wall(panel, below, top, view, NomadColonies.industrySlots(selected), ui.wall,
          ui.reveal, false);
      ui.reveal = false;
    }
    return null;
  }

  // The ship picker: one tile per eligible ship (picture, name, hull, centralised or not), then
  // credits, Add Work and Enable/Disable centralisation (not for a supercapital) at the right end.
  // Returns its height.
  private static float strip(CustomPanelAPI panel, float x, float top, float w,
      List<FleetMemberAPI> ships, FleetMemberAPI selected, NomadColony c,
      NomadFlotillaView view) {
    ArkUpgrade.Step step = c != null && onSupercapitals() ? ArkUpgrade.next(selected) : null;
    // The next stage takes the room beside the tiles, which then stand one below the other.
    float tilesW = step != null ? TILE_W : Math.max(TILE_W, w - SIDE_W - TILE_GAP);
    int perRow = Math.max(1, (int) Math.floor((tilesW + TILE_GAP) / (TILE_W + TILE_GAP)));
    int rows = Math.max(1, (ships.size() + perRow - 1) / perRow);
    float sideH = 3f * BUTTON_H + 2f * PAD;
    float h = Math.max(sideH, rows * TILE_H + (rows - 1) * TILE_GAP);

    NomadStoresPanel.Paint paint = new NomadStoresPanel.Paint();
    CustomPanelAPI row = panel.createCustomPanel(w, h, paint);
    panel.addComponent(row).inTL(x, top);
    if (ships.isEmpty()) {
      TooltipMakerAPI el = NomadCell.element(row, tilesW, h);
      el.addPara(noShips(), NomadUi.gray(), 0f);
      NomadCell.place(row, el, 0f, 0f);
    }
    for (int i = 0; i < ships.size(); i++) {
      float tx = (i % perRow) * (TILE_W + TILE_GAP);
      float ty = (i / perRow) * (TILE_H + TILE_GAP);
      tile(row, paint, tx, ty, ships.get(i), ships.get(i) == selected);
    }
    if (step != null) {
      float stageX = TILE_W + 2f * TILE_GAP;
      stage(row, stageX, w - SIDE_W - TILE_GAP - stageX, h, selected, c, step);
    }
    side(row, w - SIDE_W, SIDE_W, selected, c, view, step);
    return h;
  }

  // The ark's next stage: its name, the d-mods still to repair and the price, and beside them the
  // goods handed in. A wreck's next stage is its own hull repaired, and beside it stands what its
  // colony gets.
  private static void stage(CustomPanelAPI row, float x, float w, float h, FleetMemberAPI m,
      NomadColony c, ArkUpgrade.Step step) {
    float leftW = 0.55f * w;
    TooltipMakerAPI el = NomadCell.element(row, leftW, h);
    boolean wreck = NomadColonies.isWreck(m);
    String name = (wreck ? Global.getSettings().getHullSpec(m.getHullSpec().getBaseHullId())
        : step.hull()).getHullName();
    para(el, text("ct_up_next", name), NomadUi.base(), 0f, name);
    int dmods = ArkUpgrade.dmods(m);
    if (dmods > 0) {
      para(el, text("ct_up_dmods", "" + dmods), NomadUi.warn(), PAD, "" + dmods);
    } else {
      el.addPara(text("ct_up_dmods_none"), NomadUi.good(), PAD);
    }
    if (!wreck) {
      String price = NomadUi.credits(step.credits);
      para(el, text("ct_up_credits", price), NomadUi.text(), PAD, price);
    }
    NomadCell.place(row, el, x, 0f);

    TooltipMakerAPI goods = NomadCell.element(row, w - leftW, h);
    if (wreck) {
      NomadCapacity.Capacity cap = NomadCapacityUtil.supercapital(m.getVariant(), true);
      String space = NomadPanelFigures.heads(cap.space);
      String housing = NomadPanelFigures.heads(cap.berths);
      String slots = "" + NomadCapacityUtil.industrySlots(m.getVariant(), true);
      para(goods, text("ct_up_space", space), NomadUi.text(), 0f, space);
      para(goods, text("ct_up_housing", housing), NomadUi.text(), PAD, housing);
      para(goods, text("ct_up_slots", slots), NomadUi.text(), PAD, slots);
      NomadCell.place(row, goods, x + leftW, 0f);
      return;
    }
    float pad = 0f;
    for (Map.Entry<String, Float> e : step.goods.entrySet()) {
      String in = NomadPanelFigures.heads(c.handedIn(e.getKey())) + "/"
          + NomadPanelFigures.heads(e.getValue().floatValue());
      para(goods, text("ct_up_good", NomadUi.commodityName(e.getKey()), in), NomadUi.text(), pad,
          in);
      pad = PAD;
    }
    NomadCell.place(row, goods, x + leftW, 0f);
  }

  // The button for it: hand in the goods, then rebuild the ship.
  private static void stageButton(CustomPanelAPI row, float x, float y, float w, FleetMemberAPI m,
      NomadColony c, ArkUpgrade.Step step) {
    if (ArkUpgrade.dmods(m) > 0) {
      button(row, x, y, w, text("ct_up_do"), id(Verb.REBUILD, m.getId()), false,
          text("ct_up_do_dmods"));
    } else if (!ArkUpgrade.allIn(c, step)) {
      boolean any = !ArkUpgrade.offer(c, step).isEmpty();
      button(row, x, y, w, text("ct_up_hand_in"), id(Verb.HAND_IN, m.getId()), any,
          text(any ? "ct_up_hand_in_tip" : "ct_up_hand_in_none"));
    } else {
      boolean pays = ArkUpgrade.canPay(step);
      button(row, x, y, w, text("ct_up_do"), id(Verb.REBUILD, m.getId()), pays,
          pays ? text("ct_up_do_tip") : text("ct_up_do_credits", NomadUi.credits(step.credits)));
    }
  }

  private static void tile(CustomPanelAPI row, NomadStoresPanel.Paint paint, float x, float y,
      FleetMemberAPI m, boolean selected) {
    paint.rect(x, y, TILE_W, TILE_H, NomadUi.dark(), selected ? 160 : 70);
    paint.frame(x, y, TILE_W, TILE_H, selected ? NomadUi.bright() : NomadStoresPanel.openEdge(),
        255);
    float iconY = (TILE_H - ICON) / 2f;
    TooltipMakerAPI icon = row.createUIElement(ICON, ICON, false);
    icon.addShipList(1, 1, ICON, NomadUi.base(), Collections.singletonList(m), 0f);
    row.addUIElement(icon).inTL(x + PAD, y + iconY);

    float textX = x + ICON + 2f * PAD;
    float textW = TILE_W - ICON - 3f * PAD;
    boolean on = NomadColonies.isCentralised(m);
    TooltipMakerAPI words = NomadCell.element(row, textW, TILE_H);
    words.addPara(NomadText.fit(m.getShipName(), textW, NomadUi.PARA),
        selected ? NomadUi.bright() : NomadUi.hl(), PAD);
    words.addPara(NomadText.fit(hullName(m), textW, NomadUi.PARA), NomadUi.gray(), 0f);
    boolean supercapital = NomadColonies.isSupercapital(m);
    words.addPara(text(supercapital ? "ct_tile_super" : on ? "ct_tile_on" : "ct_tile_off"),
        supercapital || on ? NomadUi.good() : NomadUi.gray(), 0f);
    NomadCell.place(row, words, textX, y);

    TooltipMakerAPI hit = NomadCell.element(row, TILE_W, TILE_H);
    hit.addButton("", id(Verb.SHIP, m.getId()), CLEAR, CLEAR, Alignment.MID, (CutStyle) null,
        TILE_W, TILE_H, 0f);
    NomadCell.place(row, hit, x, y);
  }

  private static void side(CustomPanelAPI row, float x, float w, FleetMemberAPI m, NomadColony c,
      NomadFlotillaView view, ArkUpgrade.Step step) {
    TooltipMakerAPI purse = NomadCell.element(row, w, BUTTON_H);
    LabelAPI credits = purse.addPara(NomadStrings.get("nomad_flotilla", "screen_credits"), 0f,
        NomadUi.hl(), NomadUi.credits(NomadFlotillaView.playerFleet() == null ? 0f
            : NomadFlotillaView.playerFleet().getCargo().getCredits().get()));
    credits.setAlignment(Alignment.RMID);
    NomadCell.place(row, purse, x, 0f);

    float y = BUTTON_H + PAD;
    String noAdd = view == null ? (onSupercapitals() ? noShips() : text("ct_off_works"))
        : !view.live ? view.notLiveReason()
        : view.unbuilt().isEmpty() ? NomadStrings.get("nomad_flotilla", "hover_picker_empty")
        : null;
    button(row, x, y, w, NomadWorkActions.label(NomadWorkActions.Verb.PICK),
        NomadWorkActions.id(NomadWorkActions.Verb.PICK), noAdd == null, noAdd);

    y += BUTTON_H + PAD;
    if (step != null) {
      stageButton(row, x, y, w, m, c, step);
    }
    if (m == null || NomadColonies.isSupercapital(m)) {
      return;
    }
    if (c != null) {
      boolean locked = NomadColonies.locked(c);
      button(row, x, y, w, text("ct_disable"), id(Verb.DISABLE, m.getId()), !locked,
          locked ? text("ct_disable_locked", m.getShipName()) : null);
    } else {
      boolean eligible = NomadColonies.eligible(m);
      button(row, x, y, w, text("ct_enable"), id(Verb.ENABLE, m.getId()), eligible,
          eligible ? text("ct_enable_tip")
              : text("ct_enable_no", NomadPanelFigures.heads(NomadColonies.ELIGIBLE_AT)));
    }
  }

  // The left column for a ship that is not centralised: its figures and what centralising does.
  private static void notCentralised(CustomPanelAPI panel, NomadGrid.Box box, float top,
      FleetMemberAPI m, boolean none) {
    TooltipMakerAPI el = panel.createUIElement(box.w, box.h, true);
    if (m == null) {
      el.addPara(none ? noShips() : text("ct_pick"), NomadUi.gray(), 0f);
    } else {
      el.addSectionHeading(text("ct_row_name", m.getShipName(), hullName(m)), NomadUi.base(),
          NomadUi.dark(), Alignment.MID, 0f);
      String figure = NomadPanelFigures.heads(NomadColonies.figure(m));
      String needed = NomadPanelFigures.heads(NomadColonies.ELIGIBLE_AT);
      para(el, text("ct_off_figure", figure, needed), NomadUi.text(), OPAD, figure, needed);
      el.addPara(text("ct_off_what"), NomadUi.gray(), OPAD);
    }
    panel.addUIElement(el).inTL(box.x, top + box.y);
  }

  private static String noShips() {
    return onSupercapitals() ? text("ct_super_none")
        : text("ct_list_none", NomadUi.i(NomadColonies.ELIGIBLE_AT));
  }

  private static String hullName(FleetMemberAPI m) {
    return m.getHullSpec() == null ? "" : m.getHullSpec().getHullName();
  }

  private static void button(CustomPanelAPI row, float x, float y, float w, String label,
      String id, boolean enabled, String tip) {
    TooltipMakerAPI el = NomadCell.element(row, w, BUTTON_H);
    ButtonAPI b = el.addButton(label, id, NomadUi.base(), NomadUi.dark(), w, BUTTON_H, 0f);
    NomadUi.setEnabledSayingWhy(b, enabled);
    if (tip != null) {
      el.addTooltipToPrevious(tip(tip, !enabled), TooltipMakerAPI.TooltipLocation.BELOW, false);
    }
    NomadCell.place(row, el, x, y);
  }

  private static TooltipMakerAPI.TooltipCreator tip(final String line, final boolean warn) {
    return NomadTip.guard(new NomadTip(TIP_W) {
      @Override
      public void createTooltip(TooltipMakerAPI t, boolean expanded, Object param) {
        t.addPara(line, warn ? NomadUi.warn() : NomadUi.text(), 0f);
      }
    });
  }

  private static void para(TooltipMakerAPI t, String line, Color color, float pad,
      String... values) {
    LabelAPI l = t.addPara(line, color, pad);
    l.setHighlight(values);
    l.setHighlightColor(NomadUi.hl());
  }

  // ---------- presses

  public static boolean handle(Object buttonId, NomadIntel intel, NomadFleetData data,
      IntelUIAPI ui) {
    String[] parts = parse(buttonId);
    Verb verb = parts == null ? null : verb(parts);
    if (verb == null || data == null) {
      return false;
    }
    String memberId = arg(parts, 0);
    if (verb == Verb.SHIP) {
      Open open = ui();
      if (!memberId.equals(open.ship)) {
        open.ship = memberId;
        open.work = null;
        open.picking = false;
        open.home.forget();
        open.wall.forget();
      }
      return true;
    }
    FleetMemberAPI m = NomadColonies.member(NomadColonies.playerFleet(), memberId);
    if (m == null) {
      return true;
    }
    if (verb == Verb.ENABLE) {
      NomadColonies.enable(data, m);
    } else if (verb == Verb.DISABLE && data.getColony(memberId) != null) {
      NomadColonies.disable(data, m);
      ui().work = null;
      ui().picking = false;
    } else if (verb == Verb.HAND_IN && data.getColony(memberId) != null) {
      ArkUpgrade.handIn(data, data.getColony(memberId), m);
    } else if (verb == Verb.REBUILD && data.getColony(memberId) != null) {
      ArkUpgrade.upgrade(data, data.getColony(memberId), m);
    }
    return true;
  }

  // ---------- the confirms

  static boolean needsConfirm(Object buttonId) {
    String[] parts = parse(buttonId);
    Verb verb = parts == null ? null : verb(parts);
    return verb == Verb.DISABLE || verb == Verb.HAND_IN || verb == Verb.REBUILD;
  }

  static String confirmLabel(Object buttonId) {
    Verb verb = verb(parse(buttonId));
    return text(verb == Verb.HAND_IN ? "ct_up_hand_in" : verb == Verb.REBUILD ? "ct_up_do"
        : "ct_disable");
  }

  static NomadConfirm.Ask ask(Object buttonId, NomadFleetData data) {
    String[] parts = parse(buttonId);
    if (!needsConfirm(buttonId) || data == null) {
      return null;
    }
    FleetMemberAPI m = NomadColonies.member(NomadColonies.playerFleet(), arg(parts, 0));
    NomadColony c = m == null ? null : data.getColony(m.getId());
    if (c == null) {
      return null;
    }
    if (verb(parts) != Verb.DISABLE) {
      return askStage(verb(parts), c, m);
    }
    NomadColonies.Release r = NomadColonies.release(data, c, m);
    String name = m.getShipName();
    NomadConfirm.Ask a = new NomadConfirm.Ask(text("ct_ask_disable", name), name);
    String back = NomadPanelFigures.heads(r.popsBack);
    String leave = NomadPanelFigures.heads(r.popsLeave);
    a.lines.add(new NomadConfirm.Line(text("ct_ask_pops", back, leave), back, leave));
    if (r.works.isEmpty()) {
      a.lines.add(new NomadConfirm.Line(text("ct_ask_no_works")));
    } else {
      String kept = String.join(", ", r.works);
      a.lines.add(new NomadConfirm.Line(text("ct_ask_works", kept), kept));
      if (r.space >= 0.5f) {
        String space = NomadPanelFigures.heads(r.space);
        a.lines.add(new NomadConfirm.Line(text("ct_ask_works_space", space), space));
      }
    }
    a.lines.add(new NomadConfirm.Line(text("ct_ask_stores")));
    a.warns = r.popsLeave >= 0.5f;
    return a;
  }

  private static NomadConfirm.Ask askStage(Verb verb, NomadColony c, FleetMemberAPI m) {
    ArkUpgrade.Step step = ArkUpgrade.next(m);
    if (step == null) {
      return null;
    }
    String name = m.getShipName();
    String to = step.hull().getHullName();
    if (verb == Verb.REBUILD) {
      NomadConfirm.Ask a = new NomadConfirm.Ask(text("ct_ask_rebuild", name, to), name, to);
      a.figure(NomadUi.credits(step.credits), NomadStrings.get("nomad_flotilla", "ui4_cost"),
          NomadUi.hl());
      a.lines.add(new NomadConfirm.Line(text("ct_ask_rebuild_keeps")));
      return a;
    }
    NomadConfirm.Ask a = new NomadConfirm.Ask(text("ct_ask_hand_in", to), to);
    for (Map.Entry<String, Float> e : ArkUpgrade.offer(c, step).entrySet()) {
      a.figure(NomadPanelFigures.heads(e.getValue().floatValue()),
          NomadUi.commodityName(e.getKey()), NomadUi.hl());
    }
    a.lines.add(new NomadConfirm.Line(text("ct_ask_hand_in_kept")));
    return a;
  }
}
