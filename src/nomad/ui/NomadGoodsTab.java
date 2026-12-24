package nomad.ui;

import java.awt.Color;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.fs.starfarer.api.campaign.BaseCustomUIPanelPlugin;
import com.fs.starfarer.api.ui.Alignment;
import com.fs.starfarer.api.ui.ButtonAPI;
import com.fs.starfarer.api.ui.CustomPanelAPI;
import com.fs.starfarer.api.ui.CutStyle;
import com.fs.starfarer.api.ui.IntelUIAPI;
import com.fs.starfarer.api.ui.LabelAPI;
import com.fs.starfarer.api.ui.TooltipMakerAPI;

import nomad.NomadStrings;
import nomad.campaign.NomadSettings;
import nomad.campaign.econ.Commod;
import nomad.campaign.econ.model.Stores;
import nomad.campaign.econ.model.TickSheet;
import nomad.campaign.econ.model.Upkeep;
import nomad.data.NomadFleetData;
import nomad.intel.NomadIntel;

// The Commodities tab: a strip with Space, cargo and Fill from cargo; one line per stored good
// in five groups; and under the open line its drop-down, with who makes and uses the good,
// where it is, and its orders.
public final class NomadGoodsTab {

  private NomadGoodsTab() {
  }

  private static final float PAD = 3f;
  private static final float OPAD = 10f;
  private static final float SHIFT = NomadText.INSET;
  private static final float INSET = NomadGrid.Screen.INSET;
  private static final Color CLEAR = new Color(0, 0, 0, 0);

  private static final float STRIP_LINE_H = 22f;
  private static final float STRIP_LINE_GAP = 4f;
  private static final float STRIP_H = 2f * STRIP_LINE_H + STRIP_LINE_GAP;
  private static final float STRIP_GAP = 8f;
  private static final float SPACE_BAR_W = 260f;
  private static final float SPACE_BAR_H = 8f;
  private static final float STRIP_TEXT_GAP = 10f;
  private static final float FILL_W = 130f;
  private static final float HELP_W = 24f;

  private static final float CAPTION_H = 18f;
  private static final float ROW_H = 26f;
  private static final float GROUP_H = NomadGrid.HEAD_H;
  private static final float GROUP_GAP = 8f;
  private static final float TEXT_H = 15f;
  private static final float TEXT_Y = 4f;
  private static final float ICON_PX = 20f;
  private static final float ICON_Y = 3f;
  private static final float NAME_X = 26f;
  private static final float MARK_PX = 16f;
  private static final float MARK_Y = 5f;
  private static final float METER_H = 3f;
  private static final float METER_Y = ROW_H - METER_H - 3f;
  private static final float CELL_PAD = 8f;
  private static final float ROW_TIP_W = 360f;
  private static final int ROW_TIP_LINES = 4;

  private static final float WIDE_LIST = 1100f;
  private static final float OUTLOOK_LIST = 900f;
  private static final float WIDE_DROP = 1200f;

  private static final float DROP_PAD = 10f;
  private static final float BLOCK_GAP = 10f;
  private static final float LEFT_SHARE = 0.52f;
  private static final float LINE_H = 18f;
  private static final float SECTION_GAP = 8f;
  private static final float RULE_GAP = 3f;
  private static final float INDENT = 12f;
  private static final float SOURCE_MIN_W = 240f;
  private static final float FIG_W = 70f;
  private static final float STATE_W = 200f;
  private static final float SHIP_TIP_W = 320f;

  private static final float ORDER_ROW_H = 26f;
  private static final float ORDER_CAPTION_GAP = 6f;
  private static final float LABEL_W = 90f;
  private static final float BUTTON_H = 20f;
  private static final float BUTTON_Y = (ORDER_ROW_H - BUTTON_H) / 2f;
  private static final float NOTE_H = 16f;
  private static final float STEP_MIN_W = 34f;
  private static final float STEP_WORD_PAD = 10f;
  private static final float STEP_GAP = 3f;
  private static final float FIELD_W = 64f;
  private static final float SET_W = 40f;
  private static final float CHECK_EXTRA = 40f;
  private static final float CHECK_GAP = 4f;
  private static final float MOVE_W = 200f;

  private static final String MANUAL_PAGE = "man_head_commodities";

  private static WeakReference<NomadFleetData> uiOwner;
  private static String uiOpen;
  private static boolean uiReveal;
  private static final NomadFlotillaTab.Scroll LIST = new NomadFlotillaTab.Scroll();
  private static final NomadTargetRow AMOUNT = new NomadTargetRow(new NomadTargetRow.Words(
      "nomad_goods", "gd_amount_min_tip", "gd_amount_lower_tip", "gd_amount_raise_tip",
      "gd_amount_move", "gd_amount_set_tip"));
  private static final NomadTargetRow KEEP = new NomadTargetRow(new NomadTargetRow.Words(
      "nomad_goods", "gd_keep_min_tip", "gd_keep_lower_tip", "gd_keep_raise_tip",
      "gd_keep_move", "gd_keep_set_tip"));

  public static String tabLabel() {
    return NomadGoodsView.text("gd_tab");
  }

  static String typedAmount() {
    return AMOUNT.typed();
  }

  static String typedKeep() {
    return KEEP.typed();
  }

  public static void saveScroll() {
    LIST.save();
  }

  private static void claimUi(NomadFleetData data) {
    if (uiOwner == null || uiOwner.get() != data) {
      uiOwner = new WeakReference<NomadFleetData>(data);
      uiOpen = null;
      uiReveal = false;
      LIST.forget();
    }
  }

  // A press on a line opens its drop-down, and a second press closes it.
  static void press(NomadFleetData data, String good) {
    claimUi(data);
    uiOpen = good == null || good.isEmpty() || good.equals(uiOpen) ? null : good;
    uiReveal = uiOpen != null;
    AMOUNT.reopen();
    KEEP.reopen();
  }

  // The "commodities/<good>" page: opens that good and scrolls it into view.
  public static void openGood(String good) {
    if (!Commod.STORED.contains(good) || !NomadFleetData.exists()) {
      return;
    }
    claimUi(NomadFleetData.getInstance());
    uiOpen = good;
    uiReveal = true;
    AMOUNT.reopen();
    KEEP.reopen();
  }

  public static boolean handle(Object buttonId, NomadIntel intel, NomadFleetData data,
      IntelUIAPI ui) {
    return NomadGoodsActions.handle(buttonId, data);
  }

  // ---------- the tab

  public static TooltipMakerAPI build(CustomPanelAPI panel, float width, float bodyHeight,
      NomadIntel intel, NomadFleetData data) {
    claimUi(data);
    LIST.rest();
    NomadTargetRow.releaseAll();
    NomadGoodsView view = NomadGoodsView.of(data);
    if (uiOpen != null && !view.rows.containsKey(uiOpen)) {
      uiOpen = null;
    }

    float top = NomadTabbedPanels.BODY_TOP;
    float x = INSET;
    float w = Math.max(0f, width - 2f * INSET);
    strip(panel, x, top, w, view);

    float capY = top + STRIP_H + STRIP_GAP;
    float listY = capY + CAPTION_H;
    float listH = Math.max(0f, top + bodyHeight - listY);
    float contentW = Math.max(0f, w - NomadGrid.GUTTER);
    Cols cols = new Cols(contentW);
    captions(panel, x, capY, cols);
    list(panel, x, listY, w, listH, cols, view);
    uiReveal = false;
    return null;
  }

  // ---------- the strip

  private static void strip(CustomPanelAPI panel, float x, float top, float w,
      final NomadGoodsView view) {
    CustomPanelAPI strip = panel.createCustomPanel(w, STRIP_H, NomadUi.consoleRow());
    panel.addComponent(strip).inTL(x, top);

    TickSheet s = view.sheet();
    String caption = NomadStrings.get("nomad_flotilla", "panels_space_title");
    float capW = NomadText.need(caption, NomadUi.PARA);
    float textY = (STRIP_LINE_H - TEXT_H) / 2f;
    NomadCell.box(strip, 0f, textY, capW, TEXT_H, caption, NomadUi.text(), Alignment.LMID, 0f);
    float barX = capW + STRIP_TEXT_GAP;
    float barW = Math.min(SPACE_BAR_W, Math.max(0f, w / 4f));
    float space = Math.max(0f, s.space);
    float[] px = NomadHomeFigures.barParts(barW, space <= 0f ? 0f : s.spaceWorks / space,
        space <= 0f ? 0f : s.spaceStores / space);
    CustomPanelAPI bar = strip.createCustomPanel(barW, SPACE_BAR_H, new NomadHomeColumn.Bar(px,
        NomadUi.base(), NomadConfirm.mix(NomadUi.dark(), NomadUi.base(), 0.55f)));
    strip.addComponent(bar).inTL(barX, (STRIP_LINE_H - SPACE_BAR_H) / 2f);

    NomadHomeFigures.SpaceParts parts = NomadHomeFigures.spaceParts(s.space, s.spaceWorks,
        s.spaceStores);
    String works = NomadHomeFigures.whole(parts.works);
    String stores = NomadHomeFigures.whole(parts.stores);
    String free = NomadHomeFigures.whole(parts.unused);
    String total = NomadHomeFigures.whole(parts.total);
    String line = s.s.lentSpace >= 0.5f
        ? NomadGoodsView.text("gd_space_line_lent", works, stores, free, total,
            NomadHomeFigures.whole(s.s.lentSpace))
        : NomadGoodsView.text("gd_space_line", works, stores, free, total);
    float lineX = barX + barW + STRIP_TEXT_GAP;
    float lineW = Math.max(0f, w - lineX);
    LabelAPI l = NomadCell.box(strip, lineX, textY, lineW, TEXT_H,
        NomadText.fit(line, lineW, NomadUi.PARA), parts.over ? NomadUi.warn() : NomadUi.text(),
        Alignment.LMID, 0f);
    NomadTable.highlightNumbers(l, line, NomadUi.hl());
    hover(strip, 0f, 0f, Math.min(w, lineX + NomadText.need(line, NomadUi.PARA)),
        STRIP_LINE_H, NomadNeedsTip.space(view.flotilla), TooltipMakerAPI.TooltipLocation.BELOW);

    float y2 = STRIP_LINE_H + STRIP_LINE_GAP;
    float helpX = w - HELP_W;
    float fillX = helpX - PAD - FILL_W;
    float textW = Math.max(0f, fillX - STRIP_TEXT_GAP);
    TickSheet f = view.flotilla.sheet;
    String state;
    Color stateColor;
    boolean figures = false;
    if (f.s.paused) {
      state = NomadGoodsView.text("gd_paused");
      stateColor = NomadUi.bad();
    } else if (f.s.detached) {
      String where = nomad.campaign.split.NomadSplitter.detachedLocation();
      state = where.isEmpty() ? NomadGoodsView.text("gd_detached_nowhere")
          : NomadGoodsView.text("gd_detached", where);
      stateColor = NomadUi.warn();
    } else {
      state = NomadGoodsView.text("gd_cargo_line", NomadPanelFigures.heads(view.cargoUsed),
          NomadPanelFigures.heads(view.cargoMax)) + "  \u00b7  "
          + NomadGoodsView.text("gd_fuel_line", NomadPanelFigures.heads(view.fuel),
              NomadPanelFigures.heads(view.fuelMax));
      if (view.brokerUnits > 0f || view.brokerSold >= 0.5f) {
        state += "  \u00b7  " + NomadGoodsView.text("gd_broker_line",
            NomadPanelFigures.heads(view.brokerSold), NomadPanelFigures.heads(view.brokerUnits));
      }
      stateColor = NomadUi.text();
      figures = true;
    }
    LabelAPI cargo = NomadCell.box(strip, 0f, y2 + textY, textW, TEXT_H,
        NomadText.fit(state, textW, NomadUi.PARA), stateColor, Alignment.LMID, 0f);
    if (figures) {
      NomadTable.highlightNumbers(cargo, state, NomadUi.hl());
    }
    fillButton(strip, fillX, y2, view);
    helpButton(strip, helpX, y2);
  }

  private static void fillButton(CustomPanelAPI strip, float x, float y,
      final NomadGoodsView view) {
    final NomadFlotillaView f = view.flotilla;
    final Map<String, Float> take = Stores.fill(f.state, f.catalog, f.rules, f.shared);
    boolean any = false;
    for (Float v : take.values()) {
      if (v != null && v.floatValue() >= 0.5f) {
        any = true;
      }
    }
    final boolean enabled = f.live && any;
    TooltipMakerAPI cell = NomadCell.element(strip, FILL_W, STRIP_LINE_H);
    ButtonAPI b = cell.addButton(NomadGoodsView.text("gd_fill"),
        NomadGoodsActions.id(NomadGoodsActions.Verb.FILL), NomadUi.base(), NomadUi.dark(),
        Alignment.MID, CutStyle.C2_MENU, FILL_W, STRIP_LINE_H, 0f);
    NomadUi.setEnabledSayingWhy(b, enabled);
    cell.addTooltipToPrevious(NomadTip.guard(new NomadTip() {
      @Override
      public void createTooltip(TooltipMakerAPI t, boolean expanded, Object param) {
        t.addPara(NomadGoodsView.text("gd_fill_tip"), 0f);
        reserveLine(t, view, Commod.SUPPLIES);
        reserveLine(t, view, Commod.FUEL);
        if (!f.live) {
          t.addPara(f.notLiveReason(), NomadUi.warn(), PAD * 2f);
          return;
        }
        if (!enabled) {
          t.addPara(NomadGoodsView.text("gd_fill_none"), NomadUi.warn(), PAD * 2f);
          return;
        }
        t.addPara(NomadGoodsView.text("gd_fill_takes"), NomadUi.gray(), PAD * 2f);
        for (Map.Entry<String, Float> e : take.entrySet()) {
          if (e.getValue() != null && e.getValue().floatValue() >= 0.5f) {
            t.addPara(NomadGoodsView.text("gd_fill_line"), PAD, NomadUi.hl(),
                NomadUi.i(e.getValue().floatValue()), NomadUi.commodityName(e.getKey()));
          }
        }
      }
    }), TooltipMakerAPI.TooltipLocation.BELOW, false);
    NomadCell.place(strip, cell, x, y);
  }

  private static void reserveLine(TooltipMakerAPI t, NomadGoodsView view, String good) {
    t.addPara(NomadGoodsView.text(Commod.SUPPLIES.equals(good) ? "gd_reserve_supplies"
        : "gd_reserve_fuel"), PAD * 2f, NomadUi.hl(), NomadUi.i(view.reserve(good)),
        Commod.SUPPLIES.equals(good)
            ? NomadUi.i(NomadSettings.getFloat("nomad_autotransfer_reserve_days_supplies", 30f))
            : NomadUi.i(NomadSettings.getFloat("nomad_autotransfer_reserve_ly_fuel", 10f)));
  }

  private static void helpButton(CustomPanelAPI strip, float x, float y) {
    TooltipMakerAPI cell = NomadCell.element(strip, HELP_W, STRIP_LINE_H);
    cell.addButton(NomadGoodsView.text("gd_help"),
        NomadTabbedPanels.TAB_PREFIX + NomadIntel.manualPage(MANUAL_PAGE), NomadUi.base(),
        NomadUi.dark(), Alignment.MID, CutStyle.C2_MENU, HELP_W, STRIP_LINE_H, 0f);
    cell.addTooltipToPrevious(NomadTip.guard(new NomadTip() {
      @Override
      public void createTooltip(TooltipMakerAPI t, boolean expanded, Object param) {
        t.addPara(NomadGoodsView.text("gd_help_tip"), 0f);
      }
    }), TooltipMakerAPI.TooltipLocation.BELOW, false);
    NomadCell.place(strip, cell, x, y);
  }

  // ---------- the columns

  // The list's columns. Under 1,100 px Made, Used and Orders drop out; under 900 Outlook too.
  private static final class Cols {

    final float w;
    final boolean wide;
    final boolean outlook;
    final float nameX;
    final float nameW;
    final float markX;
    final float netX;
    final float madeX;
    final float usedX;
    final float stockX;
    final float cargoX;
    final float outlookX;
    final float ordersX;

    static final float MARK_W = 16f;
    static final float NET_W = 80f;
    static final float MADE_W = 70f;
    static final float USED_W = 70f;
    static final float STOCK_W = 140f;
    static final float CARGO_W = 150f;
    static final float OUTLOOK_W = 170f;
    static final float ORDERS_W = 140f;

    Cols(float w) {
      this.w = w;
      this.wide = w >= WIDE_LIST;
      this.outlook = w >= OUTLOOK_LIST;
      float x = w;
      ordersX = wide ? x -= ORDERS_W : x;
      outlookX = outlook ? x -= OUTLOOK_W : x;
      cargoX = x -= CARGO_W;
      stockX = x -= STOCK_W;
      usedX = wide ? x -= USED_W : x;
      madeX = wide ? x -= MADE_W : x;
      netX = x -= NET_W;
      markX = x -= MARK_W;
      nameX = NAME_X;
      nameW = Math.max(0f, markX - NAME_X - PAD);
    }
  }

  private static void captions(CustomPanelAPI panel, float x, float y, Cols c) {
    CustomPanelAPI row = panel.createCustomPanel(c.w, CAPTION_H, NomadUi.consoleRow());
    panel.addComponent(row).inTL(x, y);
    caption(row, 0f, c.markX, "gd_col_name", "gd_col_name_tip", Alignment.LMID);
    caption(row, c.netX, Cols.NET_W, "gd_col_net", "gd_col_net_tip", Alignment.RMID);
    if (c.wide) {
      caption(row, c.madeX, Cols.MADE_W, "gd_col_made", "gd_col_made_tip", Alignment.RMID);
      caption(row, c.usedX, Cols.USED_W, "gd_col_used", "gd_col_used_tip", Alignment.RMID);
    }
    caption(row, c.stockX, Cols.STOCK_W, "gd_col_stock", "gd_col_stock_tip", Alignment.RMID);
    caption(row, c.cargoX, Cols.CARGO_W, "gd_col_cargo", "gd_col_cargo_tip", Alignment.LMID);
    if (c.outlook) {
      caption(row, c.outlookX, Cols.OUTLOOK_W, "gd_col_outlook", "gd_col_outlook_tip",
          Alignment.LMID);
    }
    if (c.wide) {
      caption(row, c.ordersX, Cols.ORDERS_W, "gd_col_orders", "gd_col_orders_tip",
          Alignment.LMID);
    }
  }

  private static void caption(CustomPanelAPI row, float x, float w, String key,
      final String tipKey, Alignment align) {
    float box = Math.max(0f, w - 2f * CELL_PAD);
    float bx = x + CELL_PAD;
    String text = NomadText.fit(NomadGoodsView.text(key), box, NomadUi.PARA);
    NomadCell.box(row, bx, 1f, box, TEXT_H, text, NomadUi.gray(), align, 0f);
    hover(row, x, 0f, w, CAPTION_H, NomadTip.guard(new NomadTip() {
      @Override
      public void createTooltip(TooltipMakerAPI t, boolean expanded, Object param) {
        t.addPara(NomadGoodsView.text(tipKey), 0f);
      }
    }), TooltipMakerAPI.TooltipLocation.BELOW);
  }

  // ---------- the list

  private static void list(CustomPanelAPI panel, float x, float y, float w, float h, Cols cols,
      NomadGoodsView view) {
    NomadGoodsView.Row open = uiOpen == null ? null : view.rows.get(uiOpen);
    Drop drop = open == null ? null : new Drop(open, view, cols.w);

    float contentH = 0f;
    for (String[] group : NomadGoodsView.GROUPS) {
      contentH += GROUP_H + group.length * ROW_H + GROUP_GAP;
    }
    contentH += drop == null ? 0f : drop.height;

    NomadStoresPanel.Paint paint = new NomadStoresPanel.Paint();
    CustomPanelAPI content = panel.createCustomPanel(cols.w, contentH, paint);
    float at = 0f;
    float openY = -1f;
    for (int g = 0; g < NomadGoodsView.GROUPS.length; g++) {
      CustomPanelAPI head = NomadCell.headBar(content, cols.w,
          NomadGoodsView.text(NomadGoodsView.GROUP_KEYS[g]), 6f);
      content.addComponent(head).inTL(0f, at);
      at += GROUP_H;
      for (String good : NomadGoodsView.GROUPS[g]) {
        NomadGoodsView.Row r = view.rows.get(good);
        boolean isOpen = r == open;
        row(content, paint, cols, at, r, isOpen, isOpen ? drop.height : 0f, view);
        at += ROW_H;
        if (isOpen) {
          openY = at - ROW_H;
          drop(content, paint, at, drop, r, view);
          at += drop.height;
        }
      }
      at += GROUP_GAP;
    }

    TooltipMakerAPI scroll = panel.createUIElement(w + SHIFT, h, true);
    scroll.addCustom(content, 0f);
    panel.addUIElement(scroll).inTL(x - SHIFT, y);
    float wanted = NomadGrid.clampScroll(LIST.offset(), contentH, h);
    if (uiReveal && openY >= 0f) {
      float bottom = openY + ROW_H + drop.height;
      if (bottom > wanted + h) {
        wanted = bottom - h;
      }
      if (openY < wanted) {
        wanted = openY;
      }
    }
    LIST.place(scroll, wanted, contentH, h);
  }

  private static void row(CustomPanelAPI own, NomadStoresPanel.Paint paint, Cols c, float y,
      final NomadGoodsView.Row r, final boolean open, float dropH, final NomadGoodsView view) {
    if (open) {
      paint.rect(0f, y, c.w, ROW_H + dropH, NomadUi.dark(), NomadStoresPanel.OPEN_ALPHA);
      paint.frame(0f, y, c.w, ROW_H + dropH, NomadStoresPanel.openEdge(), 255);
    } else {
      paint.rect(0f, y + ROW_H - 1f, c.w, 1f, NomadUi.dark(), NomadStoresPanel.RULE_ALPHA);
    }
    Color text = r.unused ? NomadUi.gray() : NomadUi.text();

    TooltipMakerAPI icon = NomadCell.element(own, ICON_PX, ICON_PX);
    NomadUi.iconInline(icon, r.good, ICON_PX, 0f);
    NomadCell.place(own, icon, 0f, y + ICON_Y);
    NomadCell.box(own, c.nameX, y + TEXT_Y, c.nameW, TEXT_H,
        NomadText.fit(r.name, c.nameW, NomadUi.PARA), text, Alignment.LMID, 0f);
    if (!r.warnings.isEmpty()) {
      NomadMark.add(own, c.markX, y + MARK_Y, MARK_PX, r.bad ? NomadUi.bad() : NomadUi.warn());
    }

    cell(own, c.netX, Cols.NET_W, y, r.unused ? "0" : NomadPanelFigures.flowText(r.net),
        r.net > 0.05f ? NomadUi.good() : r.net < -0.05f ? NomadUi.bad() : NomadUi.gray(),
        Alignment.RMID);
    if (c.wide) {
      cell(own, c.madeX, Cols.MADE_W, y, r.unused ? "-" : NomadGoodsView.amount(r.made),
          NomadUi.gray(), Alignment.RMID);
      cell(own, c.usedX, Cols.USED_W, y, r.unused ? "-" : NomadGoodsView.amount(r.used),
          NomadUi.gray(), Alignment.RMID);
    }

    float box = Cols.STOCK_W - 2f * CELL_PAD;
    TooltipMakerAPI amounts = NomadCell.element(own, box, TEXT_H);
    LabelAPI figures = amounts.addPara(NomadGoodsView.text("gd_stock_amounts"),
        0f, new Color[] { r.unused ? NomadUi.gray() : NomadUi.hl(),
            r.cut ? NomadUi.warn() : r.unused ? NomadUi.gray() : NomadUi.hl() },
        NomadPanelFigures.heads(NomadPanelFigures.shownStock(r.stock, r.amount, r.min)),
        NomadPanelFigures.heads(r.amount));
    figures.setAlignment(Alignment.RMID);
    NomadCell.place(own, amounts, c.stockX + CELL_PAD, y + TEXT_Y - 2f);
    float fill = NomadPanelFigures.meterFill(r.stock, r.amount);
    paint.rect(c.stockX + CELL_PAD, y + METER_Y, box, METER_H, NomadUi.dark(),
        NomadStoresPanel.TRACK_ALPHA);
    if (fill > 0f) {
      paint.rect(c.stockX + CELL_PAD, y + METER_Y, Math.max(1f, Math.round(box * fill)), METER_H,
          NomadPanelFigures.meterFull(r.stock, r.amount) ? NomadUi.base()
              : NomadConfirm.mix(NomadUi.base(), NomadUi.dark(), 0.35f), 255);
    }

    cell(own, c.cargoX, Cols.CARGO_W, y, cargoText(r), text, Alignment.LMID);
    if (c.outlook) {
      cell(own, c.outlookX, Cols.OUTLOOK_W, y, r.outlook, outlookColor(r, text), Alignment.LMID);
    }
    if (c.wide) {
      cell(own, c.ordersX, Cols.ORDERS_W, y, ordersText(r), NomadUi.gray(), Alignment.LMID);
    }

    paint.hot(0f, y, c.w, ROW_H);
    TooltipMakerAPI hit = NomadCell.element(own, c.w, ROW_H);
    hit.addButton("", NomadGoodsActions.id(NomadGoodsActions.Verb.OPEN, r.good), CLEAR, CLEAR,
        Alignment.MID, (CutStyle) null, c.w, ROW_H, 0f);
    hit.addTooltipToPrevious(NomadTip.guard(new NomadTip(ROW_TIP_W) {
      @Override
      public void createTooltip(TooltipMakerAPI t, boolean expanded, Object param) {
        rowTip(t, r, open, view);
      }
    }), TooltipMakerAPI.TooltipLocation.RIGHT, false);
    NomadCell.place(own, hit, 0f, y);
  }

  private static Color outlookColor(NomadGoodsView.Row r, Color text) {
    switch (r.outlookLevel) {
      case BAD:
        return NomadUi.bad();
      case WARN:
        return NomadUi.warn();
      default:
        return text;
    }
  }

  private static void cell(CustomPanelAPI own, float x, float w, float y, String text, Color c,
      Alignment align) {
    float box = Math.max(0f, w - 2f * CELL_PAD);
    NomadCell.box(own, x + CELL_PAD, y + TEXT_Y, box, TEXT_H,
        NomadText.fit(text, box, NomadUi.PARA), c, align, 0f);
  }

  private static String cargoText(NomadGoodsView.Row r) {
    String held = NomadPanelFigures.heads(r.cargo);
    switch (r.cargoRule()) {
      case OUTPUT:
        return NomadGoodsView.text("gd_cargo_output", held);
      case KEEP:
        return NomadGoodsView.text("gd_cargo_keep", held, NomadPanelFigures.heads(r.keep));
      default:
        return NomadGoodsView.text("gd_cargo_none", held);
    }
  }

  private static String ordersText(NomadGoodsView.Row r) {
    List<String> words = new ArrayList<String>();
    if (r.takes()) {
      words.add(NomadGoodsView.text("gd_word_take"));
    }
    if (r.sells()) {
      words.add(NomadGoodsView.text("gd_word_sell"));
    }
    if (r.sellsCargo()) {
      words.add(NomadGoodsView.text("gd_word_sell_cargo"));
    }
    if (Upkeep.GOODS.contains(r.good) && r.handsOut()) {
      words.add(NomadGoodsView.text("gd_word_hand_out"));
    }
    StringBuilder sb = new StringBuilder();
    for (String word : words) {
      sb.append(sb.length() == 0 ? "" : ", ").append(word);
    }
    return sb.toString();
  }

  private static void rowTip(TooltipMakerAPI t, NomadGoodsView.Row r, boolean open,
      NomadGoodsView view) {
    t.addTitle(r.name, NomadUi.base());
    String net = NomadPanelFigures.flowText(r.net);
    t.addPara(NomadGoodsView.text("gd_row_net"), OPAD,
        new Color[] { NomadUi.colorFor(r.net), NomadUi.hl(), NomadUi.hl() }, net,
        NomadGoodsView.amount(r.made), NomadGoodsView.amount(r.used));
    t.addPara(NomadGoodsView.text("gd_row_stock"), PAD, NomadUi.hl(),
        NomadPanelFigures.heads(r.stock), NomadPanelFigures.heads(r.amount),
        NomadPanelFigures.heads(r.reserved));
    t.addPara(NomadGoodsView.text(Commod.FUEL.equals(r.good) ? "gd_row_tanks" : "gd_row_cargo"),
        PAD, NomadUi.hl(), NomadPanelFigures.heads(r.cargo));
    switch (r.cargoRule()) {
      case OUTPUT:
        t.addPara(NomadGoodsView.text("gd_row_rule_output"), PAD);
        break;
      case KEEP:
        t.addPara(NomadGoodsView.text("gd_row_rule_keep"), PAD, NomadUi.hl(),
            NomadPanelFigures.heads(r.keep));
        break;
      default:
        t.addPara(NomadGoodsView.text("gd_row_rule_none"), PAD);
        break;
    }
    t.addPara(NomadGoodsView.text(r.takes() ? "gd_row_take_on" : "gd_row_take_off"), PAD);

    int shown = 0;
    for (NomadGoodsView.Line line : r.lines) {
      if (line.heading || Float.isNaN(line.made) && Float.isNaN(line.used)
          || shown >= ROW_TIP_LINES) {
        continue;
      }
      if (shown == 0) {
        t.beginGridFlipped(ROW_TIP_W - 2f * NomadText.INSET, 1, NomadUi.text(), 70f, OPAD);
      }
      t.addToGrid(0, shown++, NomadText.fit(line.text, ROW_TIP_W - 90f, NomadUi.PARA),
          lineFigure(line), line.stopped ? NomadUi.gray() : NomadUi.hl());
    }
    if (shown > 0) {
      t.addGrid(PAD);
    }
    for (String warning : r.warnings) {
      t.addPara(warning, r.bad ? NomadUi.bad() : NomadUi.warn(), PAD);
    }
    t.addPara(NomadGoodsView.text(open ? "gd_row_close" : "gd_row_click"), NomadUi.good(), OPAD);
  }

  private static String lineFigure(NomadGoodsView.Line line) {
    float made = Float.isNaN(line.made) ? 0f : line.made;
    float used = Float.isNaN(line.used) ? 0f : line.used;
    if (made >= 0.05f && used >= 0.05f) {
      return "+" + NomadGoodsView.amount(made) + " / -" + NomadGoodsView.amount(used);
    }
    return made >= 0.05f ? "+" + NomadGoodsView.amount(made)
        : used >= 0.05f ? "-" + NomadGoodsView.amount(used) : "0";
  }

  // ---------- the drop-down

  // Where the drop-down's two blocks go: side by side from 1,200 px, stacked under that.
  private static final class Drop {

    final boolean wide;
    final float leftX;
    final float leftW;
    final float leftH;
    final float rightX;
    final float rightW;
    final float rightY;
    final float rightH;
    final float height;

    Drop(NomadGoodsView.Row r, NomadGoodsView view, float w) {
      wide = w >= WIDE_DROP;
      float inner = Math.max(0f, w - 2f * DROP_PAD);
      leftX = DROP_PAD;
      leftW = wide ? (float) Math.floor((inner - BLOCK_GAP) * LEFT_SHARE) : inner;
      rightX = wide ? leftX + leftW + BLOCK_GAP : DROP_PAD;
      rightW = wide ? inner - leftW - BLOCK_GAP : inner;
      leftH = leftHeight(r, view);
      rightH = rightHeight(r);
      rightY = wide ? DROP_PAD : DROP_PAD + leftH + BLOCK_GAP;
      height = (wide ? Math.max(leftH, rightH) : leftH + BLOCK_GAP + rightH) + 2f * DROP_PAD;
    }
  }

  // Sold by the Brokerage: shown for a good it may sell, or sold this month. Not part of Net.
  private static boolean brokerLine(NomadGoodsView.Row r, NomadGoodsView view) {
    boolean sold = r.monthSold + r.monthSoldFromCargo >= 0.5f;
    return sold || view.brokerage && (r.sells() || r.sellsCargo());
  }

  private static float leftHeight(NomadGoodsView.Row r, NomadGoodsView view) {
    // The lines, then a rule and the net line; or one line saying nothing makes or uses it.
    float h = CAPTION_H + (r.lines.isEmpty() ? LINE_H : (r.lines.size() + 1) * LINE_H + RULE_GAP);
    if (brokerLine(r, view)) {
      h += LINE_H;
    }
    // This month, and the fleet's own use of supplies and fuel.
    h += SECTION_GAP + CAPTION_H + LINE_H + (fleetUse(r.good) ? LINE_H : 0f);
    return h + SECTION_GAP + CAPTION_H + r.places.size() * LINE_H;
  }

  private static float rightHeight(NomadGoodsView.Row r) {
    float rows = 6f + (Upkeep.GOODS.contains(r.good) ? 1f : 0f);
    return CAPTION_H + ORDER_CAPTION_GAP + rows * ORDER_ROW_H + NOTE_H;
  }

  private static boolean fleetUse(String good) {
    return Commod.SUPPLIES.equals(good) || Commod.FUEL.equals(good);
  }

  private static void drop(CustomPanelAPI own, NomadStoresPanel.Paint paint, float y, Drop d,
      NomadGoodsView.Row r, NomadGoodsView view) {
    madeAndUsed(own, paint, y + DROP_PAD, d, r, view);
    orders(own, paint, y + d.rightY, d, r, view);
  }

  private static void blockCaption(CustomPanelAPI own, float x, float y, float w, String text) {
    TooltipMakerAPI el = NomadCell.element(own, w, CAPTION_H);
    el.setParaFontOrbitron();
    el.addPara(NomadText.fit(text.toUpperCase(java.util.Locale.ROOT), w, NomadUi.BUTTON),
        NomadUi.base(), 1f);
    NomadCell.place(own, el, x, y);
  }

  // Made and used, a month; This month; Where it is.
  private static void madeAndUsed(CustomPanelAPI own, NomadStoresPanel.Paint paint, float y,
      Drop d, NomadGoodsView.Row r, NomadGoodsView view) {
    float x = d.leftX;
    float w = d.leftW;
    float stateW = Math.max(0f, Math.min(STATE_W, w - SOURCE_MIN_W - 2f * FIG_W));
    float stateX = x + w - stateW;
    float usedX = stateX - FIG_W;
    float madeX = usedX - FIG_W;
    float sourceW = Math.max(0f, madeX - x - PAD);

    blockCaption(own, x, y, sourceW, NomadGoodsView.text("gd_made_used"));
    figure(own, madeX, y, NomadGoodsView.text("gd_col_made"), NomadUi.gray());
    figure(own, usedX, y, NomadGoodsView.text("gd_col_used"), NomadUi.gray());
    if (stateW > 0f) {
      NomadCell.box(own, stateX + CELL_PAD, y + 1f, stateW - CELL_PAD, TEXT_H,
          NomadGoodsView.text("gd_col_state"), NomadUi.gray(), Alignment.LMID, 0f);
    }
    float at = y + CAPTION_H;
    if (r.lines.isEmpty()) {
      NomadCell.box(own, x, at, w, TEXT_H, NomadGoodsView.text("gd_nothing", r.name),
          NomadUi.gray(), Alignment.LMID, 0f);
      at += LINE_H;
    }
    for (final NomadGoodsView.Line line : r.lines) {
      float lx = line.indent ? x + INDENT : x;
      Color c = line.heading || line.stopped ? NomadUi.gray() : NomadUi.text();
      NomadCell.box(own, lx, at, Math.max(0f, sourceW - (lx - x)), TEXT_H,
          NomadText.fit(line.text, Math.max(0f, sourceW - (lx - x)), NomadUi.PARA), c,
          Alignment.LMID, 0f);
      if (!line.heading && !(Float.isNaN(line.made) && Float.isNaN(line.used))) {
        figure(own, madeX, at, Float.isNaN(line.made) || line.made < 0.05f ? "-"
            : NomadGoodsView.amount(line.made), line.stopped ? NomadUi.gray() : NomadUi.hl());
        figure(own, usedX, at, Float.isNaN(line.used) || line.used < 0.05f ? "-"
            : NomadGoodsView.amount(line.used), line.stopped ? NomadUi.gray() : NomadUi.hl());
      }
      if (line.state != null && stateW > 0f) {
        NomadCell.box(own, stateX + CELL_PAD, at, stateW - CELL_PAD, TEXT_H,
            NomadText.fit(line.state, stateW - CELL_PAD, NomadUi.PARA),
            line.bad ? NomadUi.bad() : line.stopped ? NomadUi.gray() : NomadUi.text(),
            Alignment.LMID, 0f);
      }
      if (!line.tip.isEmpty()) {
        hover(own, x, at, w, LINE_H, NomadTip.guard(new NomadTip(SHIP_TIP_W) {
          @Override
          public void createTooltip(TooltipMakerAPI t, boolean expanded, Object param) {
            t.addTitle(line.text, NomadUi.base());
            t.beginGridFlipped(SHIP_TIP_W - 2f * NomadText.INSET, 1, NomadUi.text(), 90f, OPAD);
            int i = 0;
            for (String[] pair : line.tip) {
              t.addToGrid(0, i++, pair[0], pair[1], NomadUi.hl());
            }
            t.addGrid(PAD);
          }
        }), TooltipMakerAPI.TooltipLocation.RIGHT);
      }
      at += LINE_H;
    }
    if (brokerLine(r, view)) {
      float sold = r.monthSold + r.monthSoldFromCargo;
      NomadCell.box(own, x, at, sourceW, TEXT_H, NomadText.fit(
          NomadGoodsView.text("gd_line_broker"), sourceW, NomadUi.PARA), NomadUi.text(),
          Alignment.LMID, 0f);
      figure(own, madeX, at, "-", NomadUi.hl());
      figure(own, usedX, at, sold < 0.05f ? "-" : NomadGoodsView.amount(sold), NomadUi.hl());
      if (stateW > 0f) {
        NomadCell.box(own, stateX + CELL_PAD, at, stateW - CELL_PAD, TEXT_H,
            NomadText.fit(r.price == null ? NomadGoodsView.text("gd_state_broker_none")
                : NomadGoodsView.text("gd_state_broker", NomadGoodsView.amount(r.price.each),
                    r.price.colony), stateW - CELL_PAD, NomadUi.PARA),
            NomadUi.text(), Alignment.LMID, 0f);
      }
      at += LINE_H;
    }
    if (!r.lines.isEmpty()) {
      paint.rect(x, at + 1f, w, 1f, NomadStoresPanel.openEdge(), 255);
      at += RULE_GAP;
      NomadCell.box(own, x, at, sourceW, TEXT_H, NomadGoodsView.text("gd_line_net"),
          NomadUi.text(), Alignment.LMID, 0f);
      figure(own, madeX, at, NomadGoodsView.amount(r.made), NomadUi.hl());
      figure(own, usedX, at, NomadGoodsView.amount(r.used), NomadUi.hl());
      if (stateW > 0f) {
        NomadCell.box(own, stateX + CELL_PAD, at, stateW - CELL_PAD, TEXT_H,
            NomadPanelFigures.flowText(r.net), NomadUi.colorFor(r.net), Alignment.LMID, 0f);
      }
      at += LINE_H;
    }

    at += SECTION_GAP;
    blockCaption(own, x, at, w, NomadGoodsView.text("gd_this_month"));
    at += CAPTION_H;
    String month = NomadGoodsView.text("gd_month_line",
        NomadPanelFigures.heads(r.monthToCargo), NomadPanelFigures.heads(r.monthFromCargo),
        NomadPanelFigures.heads(r.monthSold), NomadPanelFigures.heads(r.monthSoldFromCargo));
    LabelAPI moved = NomadCell.box(own, x + INDENT, at, w - INDENT, TEXT_H,
        NomadText.fit(month, w - INDENT, NomadUi.PARA), NomadUi.gray(), Alignment.LMID, 0f);
    NomadTable.highlightNumbers(moved, month, NomadUi.hl());
    at += LINE_H;
    if (fleetUse(r.good)) {
      String use = Commod.SUPPLIES.equals(r.good)
          ? NomadGoodsView.text("gd_fleet_use_supplies", NomadUi.i(view.suppliesPerMonth))
          : NomadGoodsView.text("gd_fleet_use_fuel", NomadGoodsView.amount(view.fuelPerLightYear));
      NomadCell.box(own, x + INDENT, at, w - INDENT, TEXT_H, use, NomadUi.gray(), Alignment.LMID,
          0f);
      at += LINE_H;
    }

    at += SECTION_GAP;
    blockCaption(own, x, at, w, NomadGoodsView.text("gd_where"));
    at += CAPTION_H;
    for (NomadGoodsView.Place p : r.places) {
      Color c = p.away ? NomadUi.gray() : NomadUi.text();
      NomadCell.box(own, x + INDENT, at, Math.max(0f, sourceW - INDENT), TEXT_H,
          NomadText.fit(p.text, Math.max(0f, sourceW - INDENT), NomadUi.PARA), c,
          Alignment.LMID, 0f);
      figure(own, madeX, at, NomadPanelFigures.heads(p.units), p.away ? NomadUi.gray()
          : NomadUi.hl());
      at += LINE_H;
    }
  }

  private static void figure(CustomPanelAPI own, float x, float y, String text, Color c) {
    NomadCell.box(own, x, y + 1f, FIG_W - CELL_PAD, TEXT_H, text, c, Alignment.RMID, 0f);
  }

  // ---------- the orders

  private static void orders(CustomPanelAPI own, NomadStoresPanel.Paint paint, float y, Drop d,
      final NomadGoodsView.Row r, final NomadGoodsView view) {
    float x = d.rightX;
    float w = d.rightW;
    final String good = r.good;
    final NomadFlotillaView f = view.flotilla;
    blockCaption(own, x, y, w, NomadGoodsView.text("gd_orders", r.name));
    float at = y + CAPTION_H + ORDER_CAPTION_GAP;
    float cx = x + LABEL_W;
    float cw = Math.max(0f, w - LABEL_W);

    // Stockpile amount, and under it what it reserves.
    label(own, x, at, NomadGoodsView.text("gd_label_stockpile"));
    stepper(own, AMOUNT, cx, at, amountTarget(r, f), NomadTargetRow.stepWords());
    at += ORDER_ROW_H;
    TickSheet.Store store = f.sheet.stores.get(good);
    float free = f.sheet.spaceFree();
    String note = r.cut ? NomadGoodsView.text("gd_amount_cut", NomadPanelFigures.heads(r.amount))
        : NomadGoodsView.text("gd_amount_note",
            NomadPanelFigures.heads(store == null ? 0f : store.reserved),
            NomadPanelFigures.heads(free));
    NomadCell.box(own, cx, at, cw, TEXT_H, NomadText.fit(note, cw, NomadUi.PARA),
        r.cut ? NomadUi.warn() : NomadUi.gray(), Alignment.LMID, 0f);
    at += NOTE_H;

    // The cargo choice: three boxes that act as one.
    final String away = awayTip(f);
    label(own, x, at, NomadGoodsView.text("gd_label_cargo"));
    float bx = cx;
    String[] rules = { NomadGoodsActions.NONE, NomadGoodsActions.KEEP, NomadGoodsActions.OUTPUT };
    String[] ruleKeys = { "gd_rule_none", "gd_rule_keep", "gd_rule_output" };
    String chosen = NomadGoodsActions.ruleArg(r.cargoRule());
    for (int i = 0; i < rules.length; i++) {
      String word = NomadGoodsView.text(ruleKeys[i]);
      float bw = checkWidth(word);
      check(own, paint, bx, at, bw, word,
          NomadGoodsActions.id(NomadGoodsActions.Verb.RULE, good, rules[i]),
          rules[i].equals(chosen), true, ruleKeys[i] + "_tip", r.name, away, null, true);
      bx += bw + CHECK_GAP;
    }
    at += ORDER_ROW_H;

    // Keep amount: only with Keep in cargo.
    label(own, x, at, NomadGoodsView.text("gd_label_keep"));
    String[] keepWords = NomadTargetRow.stepWords();
    keepWords[0] = "0";
    stepper(own, KEEP, cx, at, keepTarget(r, NomadGoodsActions.KEEP.equals(chosen), r.keep),
        keepWords);
    at += ORDER_ROW_H;

    // Take from cargo, with the fleet reserve for supplies and fuel.
    label(own, x, at, NomadGoodsView.text("gd_label_take"));
    String takeWord = NomadGoodsView.text("gd_take");
    float tw = checkWidth(takeWord);
    check(own, paint, cx, at, tw, takeWord,
        NomadGoodsActions.id(NomadGoodsActions.Verb.TAKE, good), r.takes(), true, "gd_take_tip",
        r.name, away, null);
    if (fleetUse(good)) {
      float nx = cx + tw + OPAD;
      float nw = Math.max(0f, x + w - nx);
      NomadCell.box(own, nx, at + (ORDER_ROW_H - TEXT_H) / 2f, nw, TEXT_H,
          NomadText.fit(NomadGoodsView.text("gd_reserve_note",
              NomadPanelFigures.heads(view.reserve(good))), nw, NomadUi.PARA), NomadUi.gray(),
          Alignment.LMID, 0f);
    }
    at += ORDER_ROW_H;

    // The two sell orders, of a Brokerage or a Grand Exchange.
    label(own, x, at, NomadGoodsView.text("gd_label_broker"));
    String noBroker = view.brokerage ? null : NomadGoodsView.text("gd_no_broker");
    String sellWord = NomadGoodsView.text("gd_sell");
    float sw = checkWidth(sellWord);
    check(own, paint, cx, at, sw, sellWord,
        NomadGoodsActions.id(NomadGoodsActions.Verb.SELL, good), r.sells(), view.brokerage,
        "gd_sell_tip", r.name, f.state.detached ? NomadGoodsView.text("gd_sell_detached") : away,
        noBroker);
    String sellCargoWord = NomadGoodsView.text("gd_sell_cargo");
    check(own, paint, cx + sw + CHECK_GAP, at, checkWidth(sellCargoWord), sellCargoWord,
        NomadGoodsActions.id(NomadGoodsActions.Verb.SELLCARGO, good), r.sellsCargo(),
        view.brokerage, "gd_sell_cargo_tip", r.name, away, noBroker);
    at += ORDER_ROW_H;

    // Hand out to pops: a box on Domestic and Luxury Goods; food always is.
    if (Upkeep.GOODS.contains(good)) {
      label(own, x, at, NomadGoodsView.text("gd_label_hand_out"));
      if (Upkeep.optional(good)) {
        String handWord = NomadGoodsView.text("gd_hand_out");
        check(own, paint, cx, at, checkWidth(handWord), handWord,
            NomadGoodsActions.id(NomadGoodsActions.Verb.HANDOUT, good), r.handsOut(), true,
            "gd_hand_out_tip", r.name, null, null);
      } else {
        NomadCell.box(own, cx, at + (ORDER_ROW_H - TEXT_H) / 2f, cw, TEXT_H,
            NomadGoodsView.text("gd_hand_out_always"), NomadUi.gray(), Alignment.LMID, 0f);
      }
      at += ORDER_ROW_H;
    }

    // Move now: this good's orders once, now.
    label(own, x, at, NomadGoodsView.text("gd_label_now"));
    moveButton(own, cx, at, Math.min(MOVE_W, cw), r, f);
  }

  private static String awayTip(NomadFlotillaView f) {
    return f.live ? null : NomadGoodsView.text("gd_orders_away");
  }

  private static void label(CustomPanelAPI own, float x, float y, String text) {
    NomadCell.box(own, x + PAD, y + (ORDER_ROW_H - TEXT_H) / 2f, LABEL_W - 2f * PAD, TEXT_H,
        NomadText.fit(text, LABEL_W - 2f * PAD, NomadUi.PARA), NomadUi.gray(), Alignment.LMID,
        0f);
  }

  private static float checkWidth(String word) {
    return NomadUi.BUTTON.width(word) + CHECK_EXTRA;
  }

  // An area checkbox with today's painted tick. Its hover: what it does for the good, then why
  // it is off or what applies while the Flotilla is away.
  private static void check(CustomPanelAPI own, NomadStoresPanel.Paint paint, float x, float y,
      float w, String word, String id, boolean on, boolean enabled, final String tipKey,
      final String name, final String note, final String why) {
    check(own, paint, x, y, w, word, id, on, enabled, tipKey, name, note, why, false);
  }

  // A choice box (one of the cargo order's three) says chosen or choose, not on or off.
  private static void check(CustomPanelAPI own, NomadStoresPanel.Paint paint, float x, float y,
      float w, String word, String id, boolean on, boolean enabled, final String tipKey,
      final String name, final String note, final String why, final boolean choice) {
    float by = y + BUTTON_Y;
    TooltipMakerAPI cell = NomadCell.element(own, w, BUTTON_H);
    ButtonAPI box = cell.addAreaCheckbox(word, id, NomadUi.base(), NomadUi.dark(),
        NomadUi.bright(), w, BUTTON_H, 0f);
    box.setChecked(on);
    NomadUi.setEnabledSayingWhy(box, enabled);
    final boolean isOn = on;
    cell.addTooltipToPrevious(NomadTip.guard(new NomadTip() {
      @Override
      public void createTooltip(TooltipMakerAPI t, boolean expanded, Object param) {
        t.addPara(NomadGoodsView.text(tipKey), 0f, NomadUi.hl(), name);
        if (why != null) {
          t.addPara(why, NomadUi.warn(), PAD * 2f);
          return;
        }
        if (note != null) {
          t.addPara(note, NomadUi.warn(), PAD * 2f);
        }
        t.addPara(NomadGoodsView.text(choice ? isOn ? "gd_chosen" : "gd_choose"
            : isOn ? "gd_on_tip" : "gd_off_tip"), NomadUi.good(), OPAD);
      }
    }), TooltipMakerAPI.TooltipLocation.BELOW, false);
    NomadCell.place(own, cell, x, by);

    float px = NomadPanelFigures.Ledger.TICK_PX;
    float tx = x + NomadPanelFigures.Ledger.TICK_X;
    float ty = by + (float) Math.floor((BUTTON_H - px) / 2f);
    Color c = enabled ? NomadUi.base() : NomadUi.gray();
    if (on) {
      paint.rectOver(tx, ty, px, px, c, 255);
      paint.tickOver(tx, ty, px, Color.BLACK, 255);
    } else {
      paint.rectOver(tx, ty, px, px, Color.BLACK, 200);
      paint.frameOver(tx, ty, px, px, c, 200);
    }
  }

  // Step buttons, a typed field and Set, laid out from x.
  private static void stepper(CustomPanelAPI own, NomadTargetRow row, float x, float y,
      NomadTargetRow.Target target, String[] words) {
    float bx = x;
    float by = BUTTON_Y;
    for (int i = 0; i < words.length; i++) {
      float bw = Math.max(STEP_MIN_W, NomadUi.BUTTON.width(words[i]) + STEP_WORD_PAD);
      row.step(own, new NomadGrid.Box(bx, by, bw, BUTTON_H), y, target,
          NomadTargetRow.stepArg(i), words[i]);
      bx += bw + STEP_GAP;
    }
    row.field(own, new NomadGrid.Box(bx, by, FIELD_W, BUTTON_H), y, target);
    bx += FIELD_W + STEP_GAP;
    row.set(own, new NomadGrid.Box(bx, by, SET_W, BUTTON_H), y, target);
  }

  private static void moveButton(CustomPanelAPI own, float x, float y, float w,
      final NomadGoodsView.Row r, final NomadFlotillaView f) {
    // What the orders would move now: above 0 to cargo, below 0 from cargo. Only the open good's
    // is worked out, on a copy of the state.
    float units = f.live ? Stores.moveNow(f.state.copy(), r.good, f.catalog, f.rules, f.shared)
        : 0f;
    String word = units >= 0.5f ? NomadGoodsView.text("gd_move_to", NomadPanelFigures.heads(units))
        : units <= -0.5f ? NomadGoodsView.text("gd_move_from", NomadPanelFigures.heads(-units))
        : NomadGoodsView.text("gd_move_none");
    final boolean moves = f.live && Math.abs(units) >= 0.5f;
    TooltipMakerAPI cell = NomadCell.element(own, w, BUTTON_H);
    ButtonAPI b = cell.addButton(NomadText.fit(word, w - 2f * PAD, NomadUi.BUTTON),
        NomadGoodsActions.id(NomadGoodsActions.Verb.MOVE, r.good), NomadUi.text(),
        NomadUi.dark(), Alignment.MID, CutStyle.NONE, w, BUTTON_H, 0f);
    NomadUi.setEnabledSayingWhy(b, moves);
    cell.addTooltipToPrevious(NomadTip.guard(new NomadTip() {
      @Override
      public void createTooltip(TooltipMakerAPI t, boolean expanded, Object param) {
        t.addPara(NomadGoodsView.text("gd_move_tip"), 0f, NomadUi.hl(), r.name);
        if (!f.live) {
          t.addPara(awayAmount(f), NomadUi.warn(), PAD * 2f);
        } else if (!moves) {
          t.addPara(NomadGoodsView.text("gd_move_none_tip"), NomadUi.gray(), PAD * 2f);
        }
      }
    }), TooltipMakerAPI.TooltipLocation.BELOW, false);
    NomadCell.place(own, cell, x, y + BUTTON_Y);
  }

  private static String awayAmount(NomadFlotillaView f) {
    return NomadGoodsView.text(f.state.paused ? "gd_amount_frozen" : "gd_amount_away");
  }

  private static NomadTargetRow.Target amountTarget(final NomadGoodsView.Row r,
      final NomadFlotillaView f) {
    final String good = r.good;
    final TickSheet.Store store = f.sheet.stores.get(good);
    final float min = store == null ? 0f : store.minTarget;
    return new NomadTargetRow.Target() {
      @Override
      public String id() {
        return good;
      }

      @Override
      public String buttonId(String arg) {
        return NomadGoodsActions.id(NomadGoodsActions.Verb.AMOUNT, good, arg);
      }

      @Override
      public String name() {
        return r.name;
      }

      @Override
      public float now() {
        return NomadPanelFigures.keptTarget(f.state.target(good), min);
      }

      @Override
      public float min() {
        return min;
      }

      @Override
      public float after(String arg) {
        return NomadGoodsActions.amountAfter(f, good, arg);
      }

      @Override
      public boolean live() {
        return f.live;
      }

      @Override
      public String notLive() {
        return awayAmount(f);
      }

      @Override
      public void atMinLine(TooltipMakerAPI t) {
        t.addPara(NomadGoodsView.text("gd_amount_at_min"), PAD * 2f, NomadUi.warn(),
            NomadUi.hl(), NomadUi.i(min));
      }

      @Override
      public void cannotRaiseLine(TooltipMakerAPI t) {
        t.addPara(NomadStrings.get("nomad_flotilla", "screen_refusal_no_space"), NomadUi.warn(),
            PAD * 2f);
      }

      @Override
      public void moveLines(TooltipMakerAPI t, float after, boolean down, String arg) {
        if (down && NomadPanelFigures.atMinimum(after, min)) {
          t.addPara(NomadGoodsView.text("gd_amount_at_min"), PAD * 2f, NomadUi.gray(),
              NomadUi.hl(), NomadUi.i(min));
        }
        float perUnit = Stores.spacePerUnit(f.state.storyDifficulty, f.rules, f.shared);
        t.addPara(NomadGoodsView.text("gd_amount_space"), PAD, NomadUi.hl(),
            NomadPanelFigures.heads(Stores.reserved(after, f.sheet.stock(good), perUnit)),
            NomadPanelFigures.heads(f.sheet.spaceFree()));
        NomadCrewPanel.upkeepAfter(t, f, NomadGoodsActions.upkeepAfterAmount(f, good, arg));
      }

      @Override
      public String fieldTip() {
        return NomadGoodsView.text("gd_amount_field_tip");
      }
    };
  }

  private static NomadTargetRow.Target keepTarget(final NomadGoodsView.Row r,
      final boolean chosen, final float keep) {
    final String good = r.good;
    return new NomadTargetRow.Target() {
      @Override
      public String id() {
        return good;
      }

      @Override
      public String buttonId(String arg) {
        return NomadGoodsActions.id(NomadGoodsActions.Verb.KEEP, good, arg);
      }

      @Override
      public String name() {
        return r.name;
      }

      @Override
      public float now() {
        return keep;
      }

      @Override
      public float min() {
        return 0f;
      }

      @Override
      public float after(String arg) {
        return NomadGoodsActions.keepAfter(keep, arg);
      }

      @Override
      public boolean live() {
        return chosen;
      }

      @Override
      public String notLive() {
        return NomadGoodsView.text("gd_keep_off");
      }

      @Override
      public void atMinLine(TooltipMakerAPI t) {
        t.addPara(NomadGoodsView.text("gd_keep_at_zero"), NomadUi.warn(), PAD * 2f);
      }

      @Override
      public void cannotRaiseLine(TooltipMakerAPI t) {
      }

      @Override
      public void moveLines(TooltipMakerAPI t, float after, boolean down, String arg) {
      }

      @Override
      public String fieldTip() {
        return NomadGoodsView.text("gd_keep_field_tip");
      }
    };
  }

  // A hover over an area with nothing to press.
  private static void hover(CustomPanelAPI p, float x, float y, float w, float h,
      TooltipMakerAPI.TooltipCreator tip, TooltipMakerAPI.TooltipLocation where) {
    TooltipMakerAPI el = NomadCell.element(p, w, h);
    CustomPanelAPI area = p.createCustomPanel(w, h, new BaseCustomUIPanelPlugin());
    el.addCustom(area, 0f);
    el.addTooltipToPrevious(tip, where, false);
    NomadCell.place(p, el, x, y);
  }
}
