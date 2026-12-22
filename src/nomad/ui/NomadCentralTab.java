package nomad.ui;

import java.awt.Color;
import java.util.List;
import java.util.Locale;

import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.fleet.FleetMemberAPI;
import com.fs.starfarer.api.ui.Alignment;
import com.fs.starfarer.api.ui.ButtonAPI;
import com.fs.starfarer.api.ui.CustomPanelAPI;
import com.fs.starfarer.api.ui.IntelUIAPI;
import com.fs.starfarer.api.ui.LabelAPI;
import com.fs.starfarer.api.ui.TooltipMakerAPI;

import nomad.NomadStrings;
import nomad.campaign.NomadColonies;
import nomad.campaign.econ.model.Residents;
import nomad.campaign.econ.model.StoreFlags;
import nomad.campaign.econ.model.TickSheet;
import nomad.campaign.econ.model.Upkeep;
import nomad.campaign.econ.model.WorkCatalog;
import nomad.campaign.econ.model.WorkDef;
import nomad.campaign.econ.model.WorkOrders;
import nomad.campaign.econ.model.WorkSize;
import nomad.campaign.econ.model.WorkState;
import nomad.data.NomadColony;
import nomad.data.NomadFleetData;
import nomad.intel.NomadIntel;

// The Centralised tab: on the left the capitals in the fleet that can be centralised, on the
// right the selected ship, switched off (its figures and Enable) or as a colony of its own (pops
// and Housing, moving pops, Space, upkeep, Works, stores, Disable). Plain on purpose: it only has
// to work; styling comes last.
public final class NomadCentralTab {

  private NomadCentralTab() {
  }

  static final String P = "ct_";
  private static final String SEP = "*";

  private static final float LIST_W = 300f;
  private static final float GAP = 20f;
  private static final float ROW_BUTTON_H = 24f;
  private static final float BUTTON_H = 22f;
  private static final float PAD = 3f;
  private static final float OPAD = 10f;
  private static final float BUTTON_GAP = 6f;
  private static final float STORE_TEXT_MIN_W = 220f;
  private static final float FLAG_W = 56f;
  private static final float HAND_OUT_W = 80f;
  private static final float TARGET_W = 40f;
  private static final float MOVE_W = 70f;
  private static final float WIDE_W = 260f;
  private static final float TIP_W = 360f;
  private static final int[] MOVE_STEPS = {10, 100};
  private static final float TARGET_STEP = 10f;

  enum Verb {
    SHIP,
    ENABLE,
    DISABLE,
    MOVE,
    BUILD,
    UPGRADE,
    FLAG,
    TARGET;

    final String wire = name().toLowerCase(Locale.ROOT);
  }

  // The selected ship's fleet member id. A ship no longer listed falls back to the first one.
  private static String uiShip;
  // The open Work card and the build picker, as on the Decentralised tab.
  private static String uiWork;
  private static boolean uiPicking;

  // A centralised ship the Work buttons act on.
  static final class Ship {

    final NomadColony colony;
    final FleetMemberAPI member;

    Ship(NomadColony colony, FleetMemberAPI member) {
      this.colony = colony;
      this.member = member;
    }
  }

  // The selected ship, while the Centralised tab is open and the ship is centralised and in the
  // fleet. Null otherwise, and the Work buttons then act on the Flotilla.
  static Ship activeShip(NomadFleetData data) {
    NomadIntel intel = NomadIntel.get();
    if (data == null || uiShip == null || intel == null
        || !NomadIntel.TAB_CENTRALISED.equals(intel.getCurrentTab())) {
      return null;
    }
    NomadColony c = data.getColony(uiShip);
    FleetMemberAPI m = c == null ? null : NomadColonies.member(NomadColonies.playerFleet(), uiShip);
    return m == null ? null : new Ship(c, m);
  }

  static void toggleSelected(String workId) {
    uiWork = workId == null || workId.isEmpty() || workId.equals(uiWork) ? null : workId;
  }

  static void setPicking(boolean picking) {
    uiPicking = picking;
    if (picking) {
      uiWork = null;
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

  // ---------- drawing

  public static TooltipMakerAPI build(CustomPanelAPI panel, float width, float bodyHeight,
      NomadIntel intel, NomadFleetData data) {
    float top = NomadTabbedPanels.BODY_TOP;
    CampaignFleetAPI fleet = NomadColonies.playerFleet();
    List<FleetMemberAPI> ships = NomadColonies.listed(fleet);
    FleetMemberAPI selected = null;
    for (FleetMemberAPI m : ships) {
      if (m.getId().equals(uiShip)) {
        selected = m;
      }
    }
    if (selected == null && !ships.isEmpty()) {
      selected = ships.get(0);
    }
    uiShip = selected == null ? null : selected.getId();

    float listW = Math.min(LIST_W, width / 3f);
    list(panel, listW, bodyHeight, top, ships, selected);

    float x = listW + GAP;
    float w = Math.max(1f, width - x);
    CustomPanelAPI right = panel.createCustomPanel(w, bodyHeight, NomadUi.consoleRow());
    panel.addComponent(right).inTL(x, top);
    TooltipMakerAPI body = right.createUIElement(w, bodyHeight, true);
    if (selected == null) {
      body.addPara(text("ct_pick"), NomadUi.gray(), 0f);
    } else {
      ship(right, body, w, data, selected);
    }
    right.addUIElement(body).inTL(0f, 0f);
    return body;
  }

  private static void list(CustomPanelAPI panel, float w, float h, float top,
      List<FleetMemberAPI> ships, FleetMemberAPI selected) {
    CustomPanelAPI left = panel.createCustomPanel(w, h, NomadUi.consoleRow());
    panel.addComponent(left).inTL(0f, top);
    TooltipMakerAPI el = left.createUIElement(w, h, true);
    el.addSectionHeading(text("ct_list_head"), NomadUi.base(), NomadUi.dark(), Alignment.MID, 0f);
    if (ships.isEmpty()) {
      el.addPara(text("ct_list_none", NomadUi.i(NomadColonies.ELIGIBLE_AT)), NomadUi.gray(),
          OPAD);
    }
    float boxW = Math.max(1f, w - 2f * NomadText.INSET);
    for (FleetMemberAPI m : ships) {
      ButtonAPI row = el.addAreaCheckbox(text("ct_row_name", m.getShipName(), hullName(m)),
          id(Verb.SHIP, m.getId()), NomadUi.base(), NomadUi.dark(), NomadUi.bright(), boxW,
          ROW_BUTTON_H, OPAD);
      row.setChecked(m == selected);
      boolean on = NomadColonies.isCentralised(m);
      String figure = NomadPanelFigures.heads(NomadColonies.figure(m));
      LabelAPI l = el.addPara(text(on ? "ct_row_figure_on" : "ct_row_figure_off", figure),
          on ? NomadUi.text() : NomadUi.gray(), PAD);
      l.setHighlight(figure);
      l.setHighlightColor(NomadUi.hl());
    }
    left.addUIElement(el).inTL(0f, 0f);
  }

  private static String hullName(FleetMemberAPI m) {
    return m.getHullSpec() == null ? "" : m.getHullSpec().getHullName();
  }

  private static void ship(CustomPanelAPI maker, TooltipMakerAPI body, float w,
      NomadFleetData data, FleetMemberAPI m) {
    body.addSectionHeading(text("ct_row_name", m.getShipName(), hullName(m)), NomadUi.base(),
        NomadUi.dark(), Alignment.MID, 0f);
    NomadColony c = data.getColony(m.getId());
    if (c == null) {
      off(maker, body, w, m);
    } else {
      on(maker, body, w, data, c, m);
    }
  }

  private static void off(CustomPanelAPI maker, TooltipMakerAPI body, float w,
      FleetMemberAPI m) {
    String figure = NomadPanelFigures.heads(NomadColonies.figure(m));
    String needed = NomadPanelFigures.heads(NomadColonies.ELIGIBLE_AT);
    para(body, text("ct_off_figure", figure, needed), NomadUi.text(), OPAD, figure, needed);
    body.addPara(text("ct_off_what"), NomadUi.gray(), OPAD);
    boolean eligible = NomadColonies.eligible(m);
    String tip = eligible ? text("ct_enable_tip") : text("ct_enable_no", needed);
    CustomPanelAPI row = row(maker, w);
    button(row, 0f, WIDE_W, text("ct_enable"), id(Verb.ENABLE, m.getId()), NomadUi.base(),
        eligible, tip, !eligible);
    body.addCustom(row, OPAD);
  }

  private static void on(CustomPanelAPI maker, TooltipMakerAPI body, float w,
      NomadFleetData data, NomadColony c, FleetMemberAPI m) {
    TickSheet t = NomadColonies.preview(c, m);
    String pops = NomadPanelFigures.heads(t.residents);
    String housing = NomadPanelFigures.heads(t.berths);
    para(body, text("ct_pops", pops, housing), NomadUi.text(), OPAD, pops, housing);
    moves(maker, body, w, data, c, m);

    String used = NomadUi.i(t.spaceWorks + t.spaceStores);
    String space = NomadUi.i(t.space);
    String works = NomadUi.i(t.spaceWorks);
    String stores = NomadUi.i(t.spaceStores);
    String free = NomadUi.i(t.spaceFree());
    para(body, text("ct_space", used, space, works, stores, free), NomadUi.text(), OPAD, used,
        space, works, stores, free);

    upkeep(body, t);
    works(maker, body, w, data, c, m, t);
    stores(maker, body, w, c, m, t);

    boolean locked = NomadColonies.locked(c);
    CustomPanelAPI row = row(maker, w);
    button(row, 0f, WIDE_W, text("ct_disable"), id(Verb.DISABLE, m.getId()), NomadUi.base(),
        !locked, locked ? text("ct_disable_locked", m.getShipName()) : null, true);
    body.addCustom(row, OPAD * 2f);
  }

  private static void moves(CustomPanelAPI maker, TooltipMakerAPI body, float w,
      NomadFleetData data, NomadColony c, FleetMemberAPI m) {
    int in = NomadColonies.canMoveIn(data, c, m);
    int out = NomadColonies.canMoveOut(data, c, m);
    String inText = NomadPanelFigures.heads(in);
    String outText = NomadPanelFigures.heads(out);
    para(body, text("ct_move_line", inText, outText), NomadUi.gray(), PAD, inText, outText);
    boolean away = !NomadColonies.flotillaWithPlayer();
    String inWhy = away ? text("ct_move_away") : in <= 0 ? text("ct_move_none_in") : null;
    String outWhy = away ? text("ct_move_away") : out <= 0 ? text("ct_move_none_out") : null;
    CustomPanelAPI row = row(maker, w);
    float x = 0f;
    for (int step : MOVE_STEPS) {
      button(row, x, MOVE_W, text("ct_move_in", Integer.toString(step)),
          id(Verb.MOVE, m.getId(), Integer.toString(step)), NomadUi.base(), in > 0, inWhy, true);
      x += MOVE_W + BUTTON_GAP;
    }
    button(row, x, MOVE_W, text("ct_move_in_max"), id(Verb.MOVE, m.getId(), Integer.toString(in)),
        NomadUi.base(), in > 0, inWhy, true);
    x += MOVE_W + BUTTON_GAP * 3f;
    for (int step : MOVE_STEPS) {
      button(row, x, MOVE_W, text("ct_move_out", Integer.toString(step)),
          id(Verb.MOVE, m.getId(), Integer.toString(-step)), NomadUi.base(), out > 0, outWhy,
          true);
      x += MOVE_W + BUTTON_GAP;
    }
    button(row, x, MOVE_W, text("ct_move_out_max"),
        id(Verb.MOVE, m.getId(), Integer.toString(-out)), NomadUi.base(), out > 0, outWhy, true);
    body.addCustom(row, PAD);
  }

  private static void upkeep(TooltipMakerAPI body, TickSheet t) {
    body.addSectionHeading(text("ct_head_upkeep"), NomadUi.base(), NomadUi.dark(),
        Alignment.MID, OPAD);
    Upkeep.Reading r = t.upkeep;
    for (Upkeep.Line line : r.lines()) {
      String amount = NomadNeedsTip.amount(line.perMonth);
      String stock = NomadUi.i((float) Math.floor(line.stock));
      String state = NomadNeedsTip.stateName(line);
      LabelAPI l = body.addPara(text("ct_upkeep_line", NomadUi.commodityName(line.good), amount,
          stock, state), PAD);
      l.setHighlight(amount, stock, state);
      l.setHighlightColors(NomadUi.hl(), NomadUi.hl(), NomadNeedsTip.stateColor(line));
    }
    String eff = NomadUi.pct(t.efficiency);
    String tier = NomadFlotillaView.tierName(r.tier);
    LabelAPI l = body.addPara(text("ct_efficiency", eff, tier), OPAD);
    l.setHighlight(eff, tier);
    l.setHighlightColors(NomadHomeColumn.efficiencyColor(t.efficiency),
        NomadHomeColumn.tierColor(r.tier));
    if (r.fed()) {
      String rate = NomadUi.pct(Residents.growthPerYear(t));
      para(body, text("ct_growth_on", rate), NomadUi.gray(), PAD, rate);
    } else {
      String low = NomadUi.pct(Upkeep.efficiencyAt(t, Upkeep.Tier.SHORT));
      body.addPara(text("ct_growth_off", low), NomadUi.bad(), PAD);
    }
  }

  private static void works(CustomPanelAPI maker, TooltipMakerAPI body, float w,
      NomadFleetData data, NomadColony c, FleetMemberAPI m, TickSheet t) {
    body.addSectionHeading(text("ct_head_works"), NomadUi.base(), NomadUi.dark(),
        Alignment.MID, OPAD);
    WorkCatalog catalog = t.catalog;
    if (t.works.isEmpty()) {
      body.addPara(text("ct_works_none"), NomadUi.gray(), PAD);
    }
    for (WorkState ws : t.works) {
      WorkDef def = catalog.work(ws.id);
      String name = def == null ? ws.id : NomadFlotillaView.workName(catalog, ws.id);
      String label = ws.isBuilt() ? text("ct_work_line", NomadStrings.get("nomad_central",
          "ct_work_sized", name, Integer.toString(ws.size)), state(t, ws, def)) :
          text("ct_work_line", name, state(t, ws, def));
      body.addPara(label, NomadUi.text(), OPAD).setHighlight(name);
      WorkSize row = catalog.size(ws.id, Math.max(1, ws.size));
      if (row != null) {
        TickSheet.WorkRun run = t.run(ws.id);
        String staff = NomadUi.i(run == null ? row.staff : run.staffNeed);
        String space = NomadUi.i(row.space);
        para(body, text("ct_work_staff", staff, space), NomadUi.gray(), PAD, staff, space);
      }
      if (NomadColonies.BUILDABLE.contains(ws.id) && def != null && ws.isBuilt()
          && !ws.isBuilding() && ws.size < def.maxSize()) {
        WorkOrders.Quote q = NomadColonies.quoteUpgrade(c, m, ws.id);
        CustomPanelAPI r = row(maker, w);
        button(r, 0f, WIDE_W, text("ct_upgrade", Integer.toString(ws.size + 1),
            NomadUi.credits(q.credits)), id(Verb.UPGRADE, m.getId(), ws.id), NomadUi.base(),
            q.allowed(), q.allowed() ? null : NomadFlotillaView.refusalText(q), true);
        body.addCustom(r, PAD);
      }
    }
    for (String workId : NomadColonies.BUILDABLE) {
      if (t.work(workId) != null || catalog.work(workId) == null) {
        continue;
      }
      WorkOrders.Quote q = NomadColonies.quoteBuild(c, m, workId);
      CustomPanelAPI r = row(maker, w);
      button(r, 0f, WIDE_W, text("ct_build", NomadFlotillaView.workName(catalog, workId),
          NomadUi.credits(q.credits)), id(Verb.BUILD, m.getId(), workId), NomadUi.base(),
          q.allowed(), q.allowed() ? null : NomadFlotillaView.refusalText(q), true);
      body.addCustom(r, OPAD);
    }
  }

  private static String state(TickSheet t, WorkState ws, WorkDef def) {
    NomadWorkCardModel.State st = NomadWorkCardModel.state(t, ws, def, false, null);
    int days = NomadWorkCardModel.daysLeft(t.shared.workBuildDays - ws.buildDays);
    return NomadWorkCardModel.stateText(st.shown, st.why,
        st.good == null ? null : NomadWorkHover.goodName(st.good), days,
        NomadFlotillaView.FLOTILLA);
  }

  private static void stores(CustomPanelAPI maker, TooltipMakerAPI body, float w, NomadColony c,
      FleetMemberAPI m, TickSheet t) {
    body.addSectionHeading(text("ct_head_stores"), NomadUi.base(), NomadUi.dark(),
        Alignment.MID, OPAD);
    float buttons = 2f * (FLAG_W + BUTTON_GAP) + HAND_OUT_W + BUTTON_GAP
        + 2f * (TARGET_W + BUTTON_GAP);
    float textW = Math.max(STORE_TEXT_MIN_W, w - buttons - OPAD);
    for (TickSheet.Store store : t.stores.values()) {
      if (!listed(t, store)) {
        continue;
      }
      String good = store.good;
      int flags = t.s.flags(good);
      CustomPanelAPI row = row(maker, w);
      String stock = NomadUi.i((float) Math.floor(t.stock(good) + 1e-3f));
      String target = NomadUi.i(store.target);
      String net = NomadUi.signed(store.netPerMonth);
      LabelAPI l = NomadCell.box(row, 0f, 0f, textW, BUTTON_H, text("ct_store_line",
          NomadUi.commodityName(good), stock, target, net), NomadUi.text(), Alignment.LMID, 0f);
      l.setHighlight(stock, target, net);
      l.setHighlightColors(NomadUi.hl(), NomadUi.hl(), NomadUi.colorFor(store.netPerMonth));
      float x = textW + OPAD;
      flag(row, x, FLAG_W, text("ct_flag_in"), m, good, StoreFlags.IN, flags,
          NomadStrings.get("nomad_flotilla", "store_flag_in_tip", NomadUi.commodityName(good)));
      x += FLAG_W + BUTTON_GAP;
      flag(row, x, FLAG_W, text("ct_flag_out"), m, good, StoreFlags.OUT, flags,
          NomadStrings.get("nomad_flotilla", "store_flag_out_tip", NomadUi.commodityName(good)));
      x += FLAG_W + BUTTON_GAP;
      if (Upkeep.optional(good)) {
        flag(row, x, HAND_OUT_W, text("ct_flag_distribute"), m, good, StoreFlags.DISTRIBUTE,
            flags, NomadStrings.get("nomad_flotilla", "store_flag_distribute_tip",
                NomadUi.commodityName(good)));
      }
      x += HAND_OUT_W + BUTTON_GAP;
      button(row, x, TARGET_W, text("ct_target_down"),
          id(Verb.TARGET, m.getId(), good, Float.toString(-TARGET_STEP)), NomadUi.base(),
          c.target(good) > 0f, text("ct_target_tip"), false);
      x += TARGET_W + BUTTON_GAP;
      button(row, x, TARGET_W, text("ct_target_up"),
          id(Verb.TARGET, m.getId(), good, Float.toString(TARGET_STEP)), NomadUi.base(), true,
          text("ct_target_tip"), false);
      body.addCustom(row, PAD);
    }
  }

  // Upkeep goods always; others while they hold stock, have a target or move.
  private static boolean listed(TickSheet t, TickSheet.Store store) {
    return Upkeep.GOODS.contains(store.good) || t.stock(store.good) >= 0.5f
        || store.target > 0f || Math.abs(store.netPerMonth) > 0.05f;
  }

  private static void flag(CustomPanelAPI row, float x, float w, String label, FleetMemberAPI m,
      String good, int bit, int flags, final String tip) {
    TooltipMakerAPI el = NomadCell.element(row, w, BUTTON_H);
    ButtonAPI box = el.addAreaCheckbox(label, id(Verb.FLAG, m.getId(), good, Integer.toString(bit)),
        NomadUi.base(), NomadUi.dark(), NomadUi.bright(), w, BUTTON_H, 0f);
    box.setChecked(StoreFlags.has(flags, bit));
    el.addTooltipToPrevious(tip(tip, false), TooltipMakerAPI.TooltipLocation.BELOW, false);
    NomadCell.place(row, el, x, 0f);
  }

  private static CustomPanelAPI row(CustomPanelAPI maker, float w) {
    return maker.createCustomPanel(w, BUTTON_H, NomadUi.consoleRow());
  }

  private static void button(CustomPanelAPI row, float x, float w, String label, String id,
      Color face, boolean enabled, String tip, boolean warnTip) {
    TooltipMakerAPI el = NomadCell.element(row, w, BUTTON_H);
    ButtonAPI b = el.addButton(label, id, face, NomadUi.dark(), w, BUTTON_H, 0f);
    NomadUi.setEnabledSayingWhy(b, enabled);
    if (tip != null) {
      el.addTooltipToPrevious(tip(tip, warnTip), TooltipMakerAPI.TooltipLocation.BELOW, false);
    }
    NomadCell.place(row, el, x, 0f);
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
      uiShip = memberId;
      return true;
    }
    FleetMemberAPI m = NomadColonies.member(NomadColonies.playerFleet(), memberId);
    if (m == null) {
      return true;
    }
    if (verb == Verb.ENABLE) {
      NomadColonies.enable(data, m);
      return true;
    }
    NomadColony c = data.getColony(memberId);
    if (c == null) {
      return true;
    }
    switch (verb) {
      case DISABLE:
        NomadColonies.disable(data, m);
        break;
      case MOVE:
        NomadColonies.movePops(data, c, m, whole(arg(parts, 1)));
        break;
      case BUILD:
        NomadColonies.build(data, c, m, arg(parts, 1));
        break;
      case UPGRADE:
        NomadColonies.upgrade(data, c, m, arg(parts, 1));
        break;
      case FLAG:
        NomadColonies.toggleFlag(data, c, arg(parts, 1), whole(arg(parts, 2)));
        break;
      case TARGET:
        NomadColonies.changeTarget(data, c, arg(parts, 1), number(arg(parts, 2)));
        break;
      default:
        break;
    }
    return true;
  }

  private static int whole(String s) {
    try {
      return Integer.parseInt(s);
    } catch (NumberFormatException e) {
      return 0;
    }
  }

  private static float number(String s) {
    try {
      return Float.parseFloat(s);
    } catch (NumberFormatException e) {
      return 0f;
    }
  }

  // ---------- the Disable confirm

  static boolean needsConfirm(Object buttonId) {
    String[] parts = parse(buttonId);
    return parts != null && verb(parts) == Verb.DISABLE;
  }

  static String confirmLabel(Object buttonId) {
    return text("ct_disable");
  }

  static NomadConfirm.Ask ask(Object buttonId, NomadFleetData data) {
    String[] parts = parse(buttonId);
    if (parts == null || verb(parts) != Verb.DISABLE || data == null) {
      return null;
    }
    FleetMemberAPI m = NomadColonies.member(NomadColonies.playerFleet(), arg(parts, 0));
    NomadColony c = m == null ? null : data.getColony(m.getId());
    if (c == null) {
      return null;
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
      String lost = String.join(", ", r.works);
      a.lines.add(new NomadConfirm.Line(text("ct_ask_works", lost), lost));
    }
    a.lines.add(new NomadConfirm.Line(text("ct_ask_stores")));
    if (r.refund > 0f) {
      a.figure("+" + NomadUi.credits(r.refund), text("ct_ask_back"), NomadUi.good());
    }
    a.warns = r.popsLeave >= 0.5f || !r.works.isEmpty();
    return a;
  }
}
