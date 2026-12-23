package nomad.ui;

import java.awt.Color;
import java.util.List;
import java.util.Map;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.ui.Alignment;
import com.fs.starfarer.api.ui.CustomPanelAPI;
import com.fs.starfarer.api.ui.LabelAPI;
import com.fs.starfarer.api.ui.TooltipMakerAPI;

import nomad.NomadStrings;
import nomad.campaign.econ.model.Capacity;
import nomad.campaign.econ.model.MiningSystem;
import nomad.campaign.econ.model.Points;
import nomad.campaign.econ.model.Residents;
import nomad.campaign.econ.model.Rules;
import nomad.campaign.econ.model.TickSheet;
import nomad.campaign.econ.model.Upkeep;
import nomad.campaign.econ.model.WorkState;
import nomad.campaign.econ.model.Works;
import nomad.campaign.split.NomadSplitter;

public final class NomadTopBarTip {

  private NomadTopBarTip() {
  }

  public static final float WIDTH = NomadHomeFigures.TOP_TIP_W;

  private static final float INNER = WIDTH - 2f * NomadText.INSET;
  private static final float PAD = 3f;
  private static final float OPAD = 10f;
  private static final float GROUP = 9f;
  private static final float UNDER_HEAD = 7f;
  private static final float PICTURE_H = 60f;
  private static final float BAR_Y = NomadHomeFigures.LINE_H + 4f;
  private static final float PARTS_Y = BAR_Y + NomadHomeFigures.BAR_H + 3f;
  private static final float BLOCK_H = PARTS_Y + NomadHomeFigures.LINE_H;
  private static final float RATE_W = 44f;

  public static Color tierColor(Upkeep.Tier tier) {
    return NomadHomeColumn.tierColor(tier == null ? Upkeep.Tier.FOOD : tier);
  }

  public static void build(TooltipMakerAPI tip, NomadEconView v) {
    if (v == null || v.sheet == null) {
      return;
    }
    TickSheet t = v.sheet;
    if (v.status == NomadEconView.Status.PAUSED) {
      tip.addPara(NomadStrings.get("nomad_overview", "ov_status_paused",
          NomadUi.pct(t.shared.pausedDecay)), NomadUi.bad(), 0f);
      return;
    }
    boolean detached = v.status == NomadEconView.Status.DETACHED;
    if (detached) {
      String where = NomadSplitter.detachedSummary();
      tip.addPara(NomadStrings.get("nomad_overview", "ov_status_detached",
          where.isEmpty() ? "" : " " + where), NomadUi.warn(), 0f);
    }
    needs(tip, v, t, detached);
    attention(tip, t);
    flotilla(tip, t);
    supplies(tip, v);
    mining(tip, v, t);
  }

  private static void needs(TooltipMakerAPI tip, NomadEconView v, TickSheet t, boolean detached) {
    Upkeep.Tier tier = v.tier == null ? Upkeep.Tier.FOOD : v.tier;
    String title = NomadStrings.get("nomad_flotilla", "ui2_tip_needs_title",
        NomadFlotillaView.tierName(tier));
    if (detached) {
      tip.setParaFontOrbitron();
      tip.addPara(title, tierColor(tier), GROUP);
      tip.setParaFontDefault();
    } else {
      tip.addTitle(title, tierColor(tier));
    }

    String picture = picture(tier);
    TooltipMakerAPI text = picture == null ? tip : tip.beginImageWithText(picture, PICTURE_H);
    String eff = NomadUi.pct(v.efficiency);
    line(text, NomadStrings.get("nomad_flotilla", "needs_effect_efficiency", eff), NomadUi.text(),
        picture == null ? OPAD : 0f, NomadUi.hl(), eff);
    for (Upkeep.Line l : t.upkeep.lines()) {
      String month = NomadNeedsTip.amount(l.perMonth);
      String state = NomadNeedsTip.stateName(l);
      LabelAPI row = text.addPara(NomadStrings.get("nomad_flotilla", "ui4_upkeep_line",
          NomadUi.commodityName(l.good), month, state), NomadUi.text(), PAD);
      row.setHighlight(month, state);
      row.setHighlightColors(NomadUi.hl(), NomadNeedsTip.stateColor(l));
    }
    if (!detached) {
      Rules k = t.k;
      boolean fed = tier.fed();
      float school = Residents.schoolGrowth(t);
      float change = NomadPanelFigures.residentsPerMonth(t.residents, t.residentRoom, fed, k,
          school);
      if (!fed) {
        text.addPara(NomadStrings.get("nomad_flotilla", "needs_effect_short"), NomadUi.bad(),
            PAD * 2f);
      } else if (change > 0.05f) {
        String rate = NomadUi.pct(Residents.growthPerYear(k, fed, school));
        line(text, NomadStrings.get("nomad_flotilla", "needs_effect_grow", rate), NomadUi.text(),
            PAD * 2f, NomadUi.good(), rate);
      } else {
        text.addPara(NomadStrings.get("nomad_flotilla", "panels_crew_holding"), NomadUi.text(),
            PAD * 2f);
      }
    }
    if (picture != null) {
      tip.addImageWithText(OPAD);
    }
  }

  private static String picture(Upkeep.Tier tier) {
    try {
      String path = Global.getSettings().getSpriteName("illustrations",
          NomadNeedsPicture.key(tier));
      return path == null || path.isEmpty() ? null : path;
    } catch (RuntimeException e) {
      return null;
    }
  }

  private static void attention(TooltipMakerAPI tip, TickSheet t) {
    List<NomadPanelFigures.Attention> list = NomadPanelFigures.attention(t);
    if (list.isEmpty()) {
      return;
    }
    tip.addSectionHeading(NomadStrings.get("nomad_flotilla", "ui2_works_to_check",
        Integer.toString(list.size())), NomadUi.warn(), NomadUi.dark(), Alignment.MID, OPAD);
    float box = INNER - NomadHomeFigures.MARK_STEP;
    float pad = UNDER_HEAD;
    for (NomadPanelFigures.Attention a : list) {
      String name = NomadFlotillaView.workName(t.catalog, a.workId);
      String text = NomadStrings.get("nomad_topbar", "topbar_tip_work", name,
          stateText(t, a));
      float h = Math.max(NomadHomeFigures.MARK,
          NomadText.lines(text, box, NomadUi.PARA) * NomadHomeFigures.LINE_H);
      CustomPanelAPI row = Global.getSettings().createCustom(INNER, h, null);
      NomadMark.add(row, 0f, 0f, NomadHomeFigures.MARK, NomadUi.warn());
      LabelAPI l = NomadCell.box(row, NomadHomeFigures.MARK_STEP, 0f, box, h, text,
          NomadUi.text(), Alignment.TL, 0f);
      l.setHighlight(name);
      l.setHighlightColor(NomadUi.hl());
      tip.addCustom(row, pad);
      pad = PAD;
    }
  }

  public static TooltipMakerAPI.TooltipCreator checkTip(final NomadFlotillaView view) {
    return NomadTip.guard(new NomadTip(NomadHomeFigures.SIDE_TIP_W) {
      @Override
      public void createTooltip(TooltipMakerAPI tip, boolean expanded, Object param) {
        List<NomadPanelFigures.Attention> list = NomadPanelFigures.attention(view.sheet);
        tip.addTitle(NomadStrings.get("nomad_flotilla", "ui2_tip_check_title"),
            !view.live || list.isEmpty() ? NomadUi.gray() : NomadUi.warn());
        if (!view.live) {
          tip.addPara(view.notLiveReason(), NomadUi.warn(), GROUP);
          return;
        }
        works(tip, view.sheet, list, GROUP);
      }
    });
  }

  public static void hangCheckTip(TooltipMakerAPI el, NomadFlotillaView view) {
    if (view.live && NomadPanelFigures.attention(view.sheet).isEmpty()) {
      return;
    }
    el.addTooltipToPrevious(checkTip(view), TooltipMakerAPI.TooltipLocation.BELOW, false);
  }

  private static void works(TooltipMakerAPI tip, TickSheet t,
      List<NomadPanelFigures.Attention> list, float firstPad) {
    float pad = firstPad;
    for (NomadPanelFigures.Attention a : list) {
      String name = NomadFlotillaView.workName(t.catalog, a.workId);
      line(tip, NomadStrings.get("nomad_topbar", "topbar_tip_work", name,
          stateText(t, a)), NomadUi.text(), pad, NomadUi.hl(), name);
      pad = PAD;
    }
  }

  private static String stateText(TickSheet t, NomadPanelFigures.Attention a) {
    WorkState w = t.work(a.workId);
    if (a.state.shown == NomadWorkCardModel.Shown.RUNNING
        && NomadWorkCardModel.someStopped(a.state)) {
      return NomadWorkCardModel.statusName(a.state, NomadFlotillaView.FLOTILLA);
    }
    NomadWorkCardModel.Why why = a.state.why;
    if (a.state.shown == NomadWorkCardModel.Shown.SUSPENDED && w != null) {
      why = NomadFlotillaView.suspendedWhy(t, w);
    }
    return NomadWorkCardModel.stateText(a.state.shown, why,
        NomadFlotillaView.reasonName(a.state, Float.MAX_VALUE), 0, NomadFlotillaView.FLOTILLA);
  }

  private static final class Words {

    final String text;
    final Color base;
    final String number;
    final Color numberColor;

    Words(String text, Color base, String number, Color numberColor) {
      this.text = text;
      this.base = base;
      this.number = number;
      this.numberColor = numberColor;
    }
  }

  private static void flotilla(TooltipMakerAPI tip, TickSheet t) {
    tip.addSectionHeading(NomadStrings.get("nomad_flotilla", "ui4_bar_flotilla"), NomadUi.base(),
        NomadUi.dark(), Alignment.MID, OPAD);
    Color used = NomadHomeColumn.usedColor();

    NomadPanelFigures.ResidentParts res = NomadPanelFigures.residentParts(t.residents,
        t.working, t.berths);
    int over = NomadPanelFigures.overBerths(t.residents, t.berths);
    String count = NomadPanelFigures.heads(res.residents);
    String berths = NomadPanelFigures.heads(t.berths);
    Words left;
    Words right = null;
    if (over > 0) {
      left = new Words(NomadStrings.get("nomad_flotilla", "ui3_over_berths",
          NomadPanelFigures.heads(over)), NomadUi.warn(), null, null);
    } else {
      String working = NomadPanelFigures.heads(res.working);
      left = new Words(NomadStrings.get("nomad_flotilla", "top_residents_working", working),
          NomadUi.text(), working, used);
      right = unused(res.unused, NomadPanelFigures.heads(res.unused), "top_residents_unused");
    }
    bar(tip, UNDER_HEAD, NomadStrings.get("nomad_flotilla", "panels_residents_title"),
        over > 0,
        new Words(NomadStrings.get("nomad_flotilla", "ui2_residents_value", count, berths),
            NomadUi.text(), null, NomadUi.hl()),
        new String[] { count, berths },
        NomadHomeFigures.barParts(INNER, res.workingShare, 0f), used, used, left, null, right);

    NomadHomeFigures.SpaceParts space = NomadHomeFigures.spaceParts(t.space, t.spaceWorks,
        t.spaceStores);
    String total = NomadHomeFigures.whole(space.total);
    String usedN = NomadHomeFigures.whole(space.used);
    left = new Words(NomadStrings.get("nomad_flotilla", "ui3_space_used", usedN), NomadUi.text(),
        usedN, space.over ? NomadUi.warn() : used);
    right = unused(space.unused, NomadHomeFigures.whole(space.unused), "top_space_unused");
    bar(tip, GROUP, NomadStrings.get("nomad_flotilla", "panels_space_title"), false,
        new Words(total, NomadUi.hl(), null, null), null,
        NomadHomeFigures.barParts(INNER, space.usedShare, 0f), used, used, left, null, right);
  }

  private static Words unused(int n, String shown, String key) {
    return n > 0 ? new Words(NomadStrings.get("nomad_flotilla", key, shown), NomadUi.text(),
        shown, NomadUi.hl()) : null;
  }

  private static void bar(TooltipMakerAPI tip, float pad, String caption, boolean mark,
      Words whole, String[] wholeNumbers, float[] px, Color first, Color second, Words left,
      Words centre, Words right) {
    boolean twoRows = NomadHomeFigures.partsOnTwoRows(width(left), width(centre), width(right),
        INNER);
    float row2 = twoRows ? NomadHomeFigures.LINE_H : 0f;
    CustomPanelAPI block = Global.getSettings().createCustom(INNER, BLOCK_H + row2, null);
    float captionX = 0f;
    if (mark) {
      NomadMark.add(block, 0f, -1f, NomadHomeFigures.MARK, NomadUi.warn());
      captionX = NomadHomeFigures.MARK_STEP;
    }
    NomadCell.box(block, captionX, 0f, NomadText.need(caption, NomadUi.PARA),
        NomadHomeFigures.LINE_H, caption, NomadUi.text(), Alignment.LMID, 0f);
    float wholeW = NomadText.need(whole.text, NomadUi.PARA);
    LabelAPI w = NomadCell.box(block, INNER - wholeW, 0f, wholeW, NomadHomeFigures.LINE_H,
        whole.text, whole.base, Alignment.RMID, 0f);
    if (wholeNumbers != null) {
      w.setHighlight(wholeNumbers);
      w.setHighlightColor(whole.numberColor);
    }

    block.addComponent(block.createCustomPanel(INNER, NomadHomeFigures.BAR_H,
        new NomadHomeColumn.Bar(px, first, second))).inTL(0f, BAR_Y);

    NomadHomeColumn.threeLabels(block,
        new NomadGrid.Box(0f, PARTS_Y, INNER, NomadHomeFigures.LINE_H),
        new NomadGrid.Box(0f, PARTS_Y + NomadHomeFigures.LINE_H, INNER, row2), INNER,
        left == null ? null : left.text, left == null ? null : left.number,
        left == null ? null : left.base, left == null ? null : left.numberColor,
        centre == null ? null : centre.text, centre == null ? null : centre.number,
        centre == null ? null : centre.numberColor,
        right == null ? null : right.text, right == null ? null : right.number,
        right == null ? null : right.base);
    tip.addCustom(block, pad);
  }

  private static float width(Words words) {
    return words == null ? 0f : NomadText.need(words.text, NomadUi.PARA);
  }

  private static void supplies(TooltipMakerAPI tip, NomadEconView v) {
    if (v.suppliesCover < 0f) {
      return;
    }
    tip.addSectionHeading(NomadStrings.get("nomad_flotilla", "ui4_bar_supplies"), NomadUi.base(),
        NomadUi.dark(), Alignment.MID, OPAD);
    String pct = NomadPanelFigures.coverPercent(v.suppliesCover) + "%";
    line(tip, NomadStrings.get("nomad_flotilla", "ui4_bar_cover", pct), NomadUi.text(),
        UNDER_HEAD, NomadUi.hl(), pct);
    float spare = Math.max(0f, v.suppliesMade - v.suppliesUsed);
    String made = (spare > 0f ? "+" : "") + NomadWorkHoverRows.amount(spare);
    String fleet = NomadWorkHoverRows.amount(v.fleetSupplies);
    tip.beginGridFlipped(INNER, 1, NomadUi.text(), RATE_W, OPAD);
    tip.addToGrid(0, 0, NomadStrings.get("nomad_flotilla", "ui4_bar_made"), made, NomadUi.hl());
    tip.addToGrid(0, 1, NomadStrings.get("nomad_flotilla", "ui4_bar_consumed"), fleet,
        NomadUi.hl());
    tip.addGrid(PAD * 2f);
  }

  private static void mining(TooltipMakerAPI tip, NomadEconView v, TickSheet t) {
    WorkState rig = t.work(Works.MINING_RIG);
    if (rig == null || v.miningSpace <= 0f) {
      return;
    }
    boolean whole = v.miningReadout != null
        && v.miningReadout.kind == MiningSystem.Kind.WHOLE_SYSTEM;
    if (!whole && v.mining != null && v.mining.active) {
      String body = v.mining.bodyName == null ? "" : v.mining.bodyName;
      tip.addSectionHeading(NomadStrings.get("nomad_flotilla", "ui4_bar_mining", body),
          NomadUi.base(), NomadUi.dark(), Alignment.MID, OPAD);
      if (v.mining.tiers.isEmpty()) {
        return;
      }
      tip.beginGridFlipped(INNER, 1, NomadUi.text(), RATE_W, OPAD);
      int at = 0;
      for (Map.Entry<String, Float> e : v.mining.tiers.entrySet()) {
        float mult = e.getValue().floatValue();
        tip.addToGrid(0, at++,
            NomadUi.commodityName(e.getKey()) + ", " + NomadMining.tierLabel(mult),
            NomadMining.points(Points.deposit(mult)), NomadMining.tierColor(mult));
      }
      tip.addGrid(UNDER_HEAD);
      return;
    }
    MiningSystem.Readout r = v.miningReadout;
    if (r == null || r.kind == MiningSystem.Kind.IN_RANGE) {
      return;
    }
    tip.addSectionHeading(NomadFlotillaView.workName(t.catalog, Works.MINING_RIG), NomadUi.base(),
        NomadUi.dark(), Alignment.MID, OPAD);
    NomadMining.addReadout(tip, r, rig, t.k, UNDER_HEAD);
  }

  private static void line(TooltipMakerAPI tip, String text, Color base, float pad, Color hl,
      String... values) {
    LabelAPI l = tip.addPara(text, base, pad);
    l.setHighlight(values);
    l.setHighlightColor(hl);
  }
}
