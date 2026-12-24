package nomad.ui;

import java.awt.Color;
import java.util.ArrayList;
import java.util.List;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.CargoAPI;
import com.fs.starfarer.api.campaign.SpecialItemData;
import com.fs.starfarer.api.ui.Alignment;
import com.fs.starfarer.api.ui.ButtonAPI;
import com.fs.starfarer.api.ui.CustomPanelAPI;
import com.fs.starfarer.api.ui.CutStyle;
import com.fs.starfarer.api.ui.TooltipMakerAPI;

import nomad.NomadStrings;
import nomad.campaign.econ.model.Brokerage;
import nomad.campaign.econ.model.Cores;
import nomad.campaign.econ.model.Points;
import nomad.campaign.econ.model.WorkDef;
import nomad.campaign.econ.model.WorkOrders;
import nomad.campaign.econ.model.WorkSize;
import nomad.campaign.econ.model.WorkState;
import nomad.campaign.econ.model.Works;
import nomad.campaign.works.WorkInfo;
import nomad.data.NomadFleetData;
import nomad.ui.NomadWorkActions.Verb;

// Improving a Work, and the AI core and the colony item it runs on (#54): three buttons on the
// selected-Work panel. The core and the item button each open a list in the panel's place, of
// what fits the Work. Cores and items come from the fleet's cargo and go back to it.
final class NomadWorkFit {

  private NomadWorkFit() {
  }

  enum Kind {
    CORE, ITEM
  }

  static final String OUT = "out";
  static final String CLOSE = "close";

  private static final float PAD_X = NomadWorkCardModel.PANEL_PAD_X;
  private static final float ROW = NomadWorkCardModel.BUTTON_H + NomadWorkCardModel.ROW_GAP;
  private static final float GAP = 4f;
  private static final float COUNT_W = 30f;
  private static final float TIP_W = 300f;

  // The Work whose list is open, and which list.
  private static String openWork;
  private static Kind open;

  static void close() {
    openWork = null;
    open = null;
  }

  static boolean isOpen(String workId) {
    return open != null && workId != null && workId.equals(openWork);
  }

  static void press(String workId, String what) {
    if (CLOSE.equals(what)) {
      close();
      return;
    }
    openWork = workId;
    open = Kind.CORE.name().equals(what) ? Kind.CORE : Kind.ITEM;
  }

  // ---------- the fleet's cargo and story points

  private static CargoAPI cargo() {
    CampaignFleetAPI fleet = NomadFlotillaView.playerFleet();
    return fleet == null ? null : fleet.getCargo();
  }

  static int carried(String id) {
    CargoAPI cargo = cargo();
    if (cargo == null) {
      return 0;
    }
    return NomadItems.count(cargo, id);
  }

  static void giveBack(String id) {
    CargoAPI cargo = cargo();
    if (id == null || cargo == null || !NomadItems.gameDefines(id)) {
      return;
    }
    if (NomadItems.isCore(id)) {
      cargo.addCommodity(id, 1f);
    } else {
      cargo.addSpecial(new SpecialItemData(id, null), 1f);
    }
  }

  static int storyPoints() {
    return Global.getSector() == null || Global.getSector().getPlayerStats() == null ? 0
        : Global.getSector().getPlayerStats().getStoryPoints();
  }

  static int improveCost(NomadFlotillaView view) {
    return WorkOrders.improveCost(view.state.works);
  }

  static String storyPointsText(int n) {
    return text(n == 1 ? "fit_story_points_one" : "fit_story_points", Integer.toString(n));
  }

  // ---------- orders

  static void improve(NomadFlotillaView view, List<WorkState> works, String workId) {
    if (!view.quoteImprove(workId).allowed()) {
      return;
    }
    Global.getSector().getPlayerStats().spendStoryPoints(improveCost(view), true, null, true, 0f,
        text("fit_improve_log", view.workName(workId)));
    WorkOrders.improve(works, workId);
  }

  // Puts a core or an item in, or takes it out (OUT). Returns its id, or null if nothing changed.
  static String fit(NomadFlotillaView view, List<WorkState> works, String workId, Kind kind,
      String what) {
    String id = OUT.equals(what) ? null : what;
    WorkOrders.Quote q = kind == Kind.CORE ? view.quoteCore(workId, id)
        : view.quoteItem(workId, id);
    if (!q.allowed() || (id != null && !NomadItems.takeOne(cargo(), id))) {
      return null;
    }
    String was = kind == Kind.CORE ? WorkOrders.setCore(works, workId, id)
        : WorkOrders.setItem(works, workId, id);
    giveBack(was);
    close();
    return id == null ? was : id;
  }

  // What a Work leaves behind when it is scrapped.
  static void giveBack(WorkState w) {
    if (w != null) {
      giveBack(w.core);
      giveBack(w.item);
    }
  }

  // ---------- the three buttons

  static void row(CustomPanelAPI panel, float w, float y, NomadFlotillaView view, String workId,
      WorkState state) {
    float bw = (w - 2f * PAD_X - 2f * GAP) / 3f;
    WorkOrders.Quote q = view.quoteImprove(workId);
    button(panel, PAD_X, y, bw,
        text(state.improved ? "fit_improved" : "fit_improve"),
        NomadWorkActions.id(Verb.IMPROVE, workId), view.live && q.allowed(),
        state.improved ? NomadUi.good() : NomadUi.base(), improveTip(view, workId, state, q));
    button(panel, PAD_X + bw + GAP, y, bw, text("fit_core"),
        NomadWorkActions.id(Verb.FIT, workId, Kind.CORE.name()),
        view.live && !fitting(view, workId, Kind.CORE).isEmpty(),
        state.core != null ? NomadUi.good() : NomadUi.base(),
        listTip(view, workId, Kind.CORE, state.core));
    button(panel, PAD_X + 2f * (bw + GAP), y, bw, text("fit_item"),
        NomadWorkActions.id(Verb.FIT, workId, Kind.ITEM.name()),
        view.live && !fitting(view, workId, Kind.ITEM).isEmpty(),
        state.item != null ? NomadUi.good() : NomadUi.base(),
        listTip(view, workId, Kind.ITEM, state.item));
  }

  private static void button(CustomPanelAPI panel, float x, float y, float w, String face,
      String id, boolean enabled, Color color, TooltipMakerAPI.TooltipCreator tip) {
    TooltipMakerAPI el = NomadCell.element(panel, w, NomadWorkCardModel.BUTTON_H);
    ButtonAPI b = el.addButton(NomadText.fit(face, w - 2f * NomadWorkCardModel.FACE_PAD,
        NomadUi.BUTTON), id, enabled || NomadUi.good().equals(color) ? color : NomadUi.gray(),
        NomadUi.dark(), Alignment.MID, CutStyle.C2_MENU, w, NomadWorkCardModel.BUTTON_H, 0f);
    NomadUi.setEnabledSayingWhy(b, enabled);
    el.addTooltipToPrevious(tip, TooltipMakerAPI.TooltipLocation.RIGHT, false);
    NomadCell.place(panel, el, x, y);
  }

  // ---------- the list

  // The cores or items that do something for a Work, whether the fleet carries one or not.
  private static List<String> fitting(NomadFlotillaView view, String workId, Kind kind) {
    WorkDef def = view.catalog.work(workId);
    List<String> out = new ArrayList<String>();
    if (def == null) {
      return out;
    }
    if (kind == Kind.CORE) {
      for (String core : Cores.ALL) {
        if (Cores.fits(core, def)) {
          out.add(core);
        }
      }
      return out;
    }
    Points p = view.catalog.growth().points;
    for (String item : p.items.keySet()) {
      if (p.fits(item, def) && NomadItems.gameDefines(item)) {
        out.add(item);
      }
    }
    String lab = Works.HYPERDIMENSIONAL_PROCESSOR;
    if (p.fits(lab, def) && NomadItems.gameDefines(lab)) {
      out.add(lab);
    }
    return out;
  }

  static float height(NomadFlotillaView view, String workId) {
    int rows = fitting(view, workId, open).size() + (fitted(view, workId) == null ? 1 : 2);
    return Math.min(NomadGrid.PANEL_MAX_H, 2f * NomadWorkCardModel.PANEL_PAD
        + NomadWorkCardModel.CAPTION_H + rows * ROW);
  }

  private static String fitted(NomadFlotillaView view, String workId) {
    WorkState state = view.work(workId);
    return state == null ? null : open == Kind.CORE ? state.core : state.item;
  }

  static void list(CustomPanelAPI panel, float w, NomadFlotillaView view, String workId) {
    float inner = w - 2f * PAD_X;
    float y = NomadWorkCardModel.PANEL_PAD;
    NomadCell.box(panel, PAD_X, y, inner, NomadWorkCardModel.CAPTION_H,
        text(open == Kind.CORE ? "fit_core_caption" : "fit_item_caption"), NomadUi.gray(),
        Alignment.TL, 0f);
    y += NomadWorkCardModel.CAPTION_H;
    String in = fitted(view, workId);
    Verb verb = open == Kind.CORE ? Verb.CORE : Verb.ITEM;
    for (String id : fitting(view, workId, open)) {
      boolean here = id.equals(in);
      int have = carried(id);
      WorkOrders.Quote q = open == Kind.CORE ? view.quoteCore(workId, id)
          : view.quoteItem(workId, id);
      button(panel, PAD_X, y, inner - COUNT_W, NomadItems.displayName(id),
          NomadWorkActions.id(verb, workId, id), view.live && !here && have > 0 && q.allowed(),
          here ? NomadUi.good() : NomadUi.base(), optionTip(view, workId, id, here, have));
      NomadCell.box(panel, w - PAD_X - COUNT_W, y, COUNT_W, NomadWorkCardModel.BUTTON_H,
          Integer.toString(have), have > 0 ? NomadUi.hl() : NomadUi.gray(), Alignment.RMID, 4f);
      y += ROW;
    }
    if (in != null) {
      button(panel, PAD_X, y, inner, text("fit_take_out"),
          NomadWorkActions.id(verb, workId, OUT), view.live, NomadUi.base(),
          paras(text("fit_take_out_tip", NomadItems.displayName(in)), null));
      y += ROW;
    }
    button(panel, PAD_X, y, inner, text("screen_verb_pick_close"),
        NomadWorkActions.id(Verb.FIT, workId, CLOSE), true, NomadUi.gray(),
        paras(text("fit_back_tip"), null));
  }

  // ---------- tooltips

  private static TooltipMakerAPI.TooltipCreator improveTip(NomadFlotillaView view, String workId,
      WorkState state, WorkOrders.Quote q) {
    if (state.improved) {
      return paras(text("fit_improved_tip"), null);
    }
    WorkState then = state.copy();
    then.improved = true;
    String why = !view.live ? view.notLiveReason()
        : q.allowed() ? null : NomadFlotillaView.refusalText(q);
    return paras(text(view.catalog.work(workId).isProduction() ? "fit_improve_tip"
        : "fit_improve_tip_support"), why, change(view, state, then),
        q.refusal == WorkOrders.Refusal.NO_EFFECT ? null
            : text("cards_tip_cost", storyPointsText(improveCost(view))));
  }

  private static TooltipMakerAPI.TooltipCreator listTip(NomadFlotillaView view, String workId,
      Kind kind, String in) {
    boolean core = kind == Kind.CORE;
    String why = !view.live ? view.notLiveReason()
        : fitting(view, workId, kind).isEmpty()
            ? text(core ? "fit_core_none_fit" : "fit_item_none_fit") : null;
    return paras(text(core ? "fit_core_tip" : "fit_item_tip"), why,
        in == null ? null : text("fit_now", NomadItems.displayName(in)));
  }

  private static TooltipMakerAPI.TooltipCreator optionTip(NomadFlotillaView view, String workId,
      String id, boolean here, int have) {
    WorkState state = view.work(workId);
    WorkState then = state.copy();
    String what;
    if (open == Kind.CORE) {
      then.core = id;
      what = coreText(view, workId, id);
    } else {
      then.item = id;
      what = itemText(view, workId, id);
    }
    String why = !view.live ? view.notLiveReason() : here ? null
        : have <= 0 ? text("fit_not_carried", NomadItems.displayName(id)) : null;
    return paras(what, why, here ? text("fit_now", NomadItems.displayName(id))
        : change(view, state, then));
  }

  private static String coreText(NomadFlotillaView view, String workId, String core) {
    WorkDef def = view.catalog.work(workId);
    if (Works.RESEARCH_LAB.equals(workId)) {
      String less = NomadUi.pct(1f - Cores.upkeep(core));
      String staff = NomadUi.pct(1f - WorkDef.CORE_STAFF);
      return Cores.makesMore(core) ? text("fit_alpha_lab", less, staff)
          : Cores.fewerWorkers(core) ? text("fit_beta_lab", less, staff)
          : text("fit_gamma_lab", less);
    }
    if (Works.GRAND_EXCHANGE.equals(workId) && Cores.makesMore(core)) {
      return text("fit_alpha_exchange", NomadUi.pct(Brokerage.PRICE_STEP),
          NomadUi.pct(1f - WorkDef.CORE_STAFF));
    }
    boolean uses = Cores.fits(Cores.ALL.get(Cores.ALL.size() - 1), def);
    boolean makes = Cores.makesMore(core) && def.isPoints() && def.isProduction();
    String share = NomadUi.pct(1f - WorkDef.CORE_STAFF);
    String base = !Cores.fewerWorkers(core) ? text("fit_gamma")
        : makes ? text(uses ? "fit_alpha" : "fit_alpha_no_inputs", share)
        : text(uses ? "fit_beta" : "fit_beta_no_inputs", share);
    if (Cores.makesMore(core) && Works.MINING_RIG.equals(workId)) {
      return base + " " + text("fit_alpha_rig");
    }
    if (Cores.makesMore(core) && Works.mines(workId)) {
      return base + " " + text("fit_alpha_rig_industry");
    }
    return base;
  }

  private static String itemText(NomadFlotillaView view, String workId, String item) {
    if (Works.RESEARCH_LAB.equals(workId)) {
      return text("fit_item_lab");
    }
    if (Works.GRAND_EXCHANGE.equals(workId)) {
      return text("fit_item_exchange", NomadUi.pct(Brokerage.DEALMAKER_CREDITS - 1f),
          NomadUi.pct(Brokerage.PRICE_STEP));
    }
    Points p = view.catalog.growth().points;
    StringBuilder sb = new StringBuilder();
    for (String good : view.catalog.work(workId).size(
        view.catalog.work(workId).lowestSize()).madePoints.keySet()) {
      float more = p.item(item, good);
      if (more > 0f) {
        sb.append(sb.length() == 0 ? "" : ", ").append(NomadWorkHover.goodName(good))
            .append(" +").append(NomadUi.i(more));
      }
    }
    return text("fit_item_points", sb.toString());
  }

  // What the Work makes, uses and needs before and after, in goods a month.
  private static String change(NomadFlotillaView view, WorkState now, WorkState then) {
    WorkDef def = view.catalog.work(now.id);
    WorkSize a = def.row(now);
    WorkSize b = def.row(then);
    if (a == null || b == null) {
      return null;
    }
    List<String> out = new ArrayList<String>();
    if (def.isProduction()) {
      out.add(text("fit_makes", NomadWorkPanel.makesText(a), NomadWorkPanel.makesText(b)));
      if (!a.uses.equals(b.uses)) {
        out.add(text("fit_uses", NomadWorkPanel.goodsText(a.uses),
            NomadWorkPanel.goodsText(b.uses)));
      }
    } else {
      String line = WorkInfo.ownLine(now.id, b);
      if (line != null && !line.equals(WorkInfo.ownLine(now.id, a))) {
        out.add(text("fit_after", line));
      }
    }
    float sold = a.param(Works.PARAM_SALE_UNITS, 0f);
    float sells = b.param(Works.PARAM_SALE_UNITS, 0f);
    if (Math.round(sold) != Math.round(sells)) {
      out.add(text("fit_sells", NomadUi.i(sold), NomadUi.i(sells)));
    }
    if (Math.round(a.staff) != Math.round(b.staff)) {
      out.add(text("fit_staff", NomadUi.i(a.staff), NomadUi.i(b.staff)));
    }
    return joined(out, "\n");
  }

  private static TooltipMakerAPI.TooltipCreator paras(final String what, final String why,
      final String... more) {
    return NomadTip.guard(new NomadTip(TIP_W) {
      @Override
      public void createTooltip(TooltipMakerAPI t, boolean expanded, Object param) {
        float pad = 0f;
        if (why != null && !why.isEmpty()) {
          t.addPara(why, NomadUi.bad(), pad);
          pad = 6f;
        }
        t.addPara(what, NomadUi.text(), pad);
        for (String line : more == null ? new String[0] : more) {
          if (line != null && !line.isEmpty()) {
            t.addPara(line, NomadUi.hl(), 6f);
          }
        }
      }
    });
  }

  // On the Work's hover: that it is improved, and what it runs on.
  static void fittedLine(TooltipMakerAPI t, WorkState w) {
    if (w == null || !w.improved && w.core == null && w.item == null) {
      return;
    }
    List<String> on = new ArrayList<String>();
    if (w.improved) {
      on.add(text("fit_improved"));
    }
    if (w.core != null) {
      on.add(NomadItems.displayName(w.core));
    }
    if (w.item != null) {
      on.add(NomadItems.displayName(w.item));
    }
    t.addPara(joined(on, ", ") + ".", NomadUi.good(), 3f);
  }

  private static String joined(List<String> parts, String between) {
    StringBuilder sb = new StringBuilder();
    for (String part : parts) {
      sb.append(sb.length() == 0 ? "" : between).append(part);
    }
    return sb.toString();
  }

  private static String text(String key, Object... args) {
    return args.length == 0 ? NomadStrings.get("nomad_flotilla", key)
        : NomadStrings.get("nomad_flotilla", key, args);
  }
}
