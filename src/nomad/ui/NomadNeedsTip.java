package nomad.ui;

import java.awt.Color;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.ui.Alignment;
import com.fs.starfarer.api.ui.CustomPanelAPI;
import com.fs.starfarer.api.ui.LabelAPI;
import com.fs.starfarer.api.ui.TooltipMakerAPI;
import com.fs.starfarer.api.util.Misc;

import nomad.NomadStrings;
import nomad.campaign.econ.model.Requirement;
import nomad.campaign.econ.model.Residents;
import nomad.campaign.econ.model.Rules;
import nomad.campaign.econ.model.TickSheet;
import nomad.campaign.econ.model.Upkeep;
import nomad.campaign.econ.model.WorkDef;
import nomad.campaign.split.NomadSplitter;

public final class NomadNeedsTip {

  private NomadNeedsTip() {
  }

  private static final float PAD = NomadHomeFigures.TIP_PAD;
  private static final float OPAD = NomadHomeFigures.TIP_OPAD;
  private static final float ROW_H = NomadHomeFigures.TIP_ROW_H;

  public static TooltipMakerAPI.TooltipCreator hero(final NomadFlotillaView view) {
    if (view.paused) {
      return NomadTip.guard(new NomadTip(NomadHomeFigures.SIDE_TIP_W) {
        @Override
        public void createTooltip(TooltipMakerAPI tip, boolean expanded, Object param) {
          tip.addPara(NomadStrings.get("nomad_overview", "ov_status_paused",
              NomadUi.pct(view.shared.pausedDecay)), NomadUi.bad(), 0f);
        }
      });
    }
    return NomadTip.guard(new NomadTip(NomadHomeFigures.TIP_W) {
      @Override
      public void createTooltip(TooltipMakerAPI tip, boolean expanded, Object param) {
        writeHero(tip, view);
      }
    });
  }

  private static void writeHero(TooltipMakerAPI t, NomadFlotillaView view) {
    float w = NomadHomeFigures.TIP_W;
    Upkeep.Tier tier = NomadHomeColumn.tier(view.sheet.upkeep);
    top(t, view, tier);
    upkeepTable(t, view);
    outlook(t, view);
    requirement(t, view, OPAD, w);
    efficiency(t, view, w);
  }

  private static void top(TooltipMakerAPI t, NomadFlotillaView view, Upkeep.Tier tier) {
    t.addTitle(NomadStrings.get("nomad_flotilla", "ui2_tip_needs_title",
        NomadFlotillaView.tierName(tier)), NomadHomeColumn.tierColor(tier));
    if (view.state.detached) {
      String where = NomadSplitter.detachedSummary();
      t.addPara(NomadStrings.get("nomad_overview", "ov_status_detached",
          where.isEmpty() ? "" : " " + where), NomadUi.warn(), OPAD);
    }
    Rules k = view.rules;
    String food = NomadUi.pct(1f);
    String shortEff = NomadUi.pct(k.upkeepFoodShortEfficiency);
    String domestic = NomadUi.pct(k.upkeepDomesticBonus);
    String luxury = NomadUi.pct(k.upkeepLuxuryBonus);
    para(t, NomadStrings.get("nomad_flotilla", "needs_tip_what", food, shortEff, domestic,
        luxury), OPAD, NomadUi.hl(), food, shortEff, domestic, luxury);
  }

  private static void upkeepTable(TooltipMakerAPI t, NomadFlotillaView view) {
    TickSheet sheet = view.sheet;
    Upkeep.Reading r = sheet.upkeep;
    // The pops whose upkeep this sheet pays: lent pops count where they are lent.
    heading(t, NomadStrings.get("nomad_flotilla", "ui2_tip_upkeep_head",
        NomadHomeFigures.whole(r.pops)), OPAD);
    float[] cols = NomadHomeFigures.UPKEEP_COLS;
    float width = NomadHomeFigures.TIP_W - 10f;
    CustomPanelAPI head = row(width);
    cell(head, cols, 1, NomadStrings.get("nomad_flotilla", "ui2_tip_col_month"), NomadUi.gray(),
        Alignment.RMID);
    cell(head, cols, 2, NomadStrings.get("nomad_flotilla", "ui2_tip_col_stock"), NomadUi.gray(),
        Alignment.RMID);
    cell(head, cols, 3, NomadStrings.get("nomad_flotilla", "ui2_tip_col_state"), NomadUi.gray(),
        Alignment.RMID);
    t.addCustom(head, PAD);
    for (Upkeep.Line line : r.lines()) {
      CustomPanelAPI row = row(width);
      cell(row, cols, 0, NomadUi.commodityName(line.good), NomadUi.text(), Alignment.LMID);
      cell(row, cols, 1, amount(line.perMonth), NomadUi.hl(), Alignment.RMID);
      cell(row, cols, 2, NomadHomeFigures.whole((float) Math.floor(line.stock)), NomadUi.hl(),
          Alignment.RMID);
      cell(row, cols, 3, stateName(line), stateColor(line), Alignment.RMID);
      t.addCustom(row, 0f);
    }
    if (!view.isShip() && sheet.s.lentPops >= 0.5f) {
      String lent = NomadHomeFigures.whole(sheet.s.lentPops);
      para(t, NomadCentralTab.text("ct_upkeep_tip_lent", lent), PAD * 2f, NomadUi.hl(), lent);
    } else if (view.isShip() && sheet.s.lentOut >= 0.5f) {
      String lent = NomadHomeFigures.whole(sheet.s.lentOut);
      para(t, NomadCentralTab.text("ct_upkeep_tip_lent_out", lent), PAD * 2f, NomadUi.hl(), lent);
    }
    for (Upkeep.Line line : r.lines()) {
      if (!view.isShip() && !line.off && line.ships >= 0.5f) {
        String ships = NomadHomeFigures.whole(line.ships);
        para(t, NomadCentralTab.text("ct_upkeep_tip_ships", NomadUi.commodityName(line.good),
            ships), PAD, NomadUi.hl(), ships);
      }
    }
    t.addPara(NomadStrings.get("nomad_flotilla", "needs_tip_off"), NomadUi.gray(), PAD * 2f);
  }

  public static String amount(float perMonth) {
    return Misc.getRoundedValueMaxOneAfterDecimal(perMonth);
  }

  public static String stateName(Upkeep.Line line) {
    if (line.off) {
      return NomadStrings.get("nomad_flotilla", "upkeep_state_off");
    }
    return NomadStrings.get("nomad_flotilla",
        line.covered ? "upkeep_state_covered" : "upkeep_state_short");
  }

  public static Color stateColor(Upkeep.Line line) {
    if (line.off) {
      return NomadUi.gray();
    }
    return line.covered ? NomadUi.good() : NomadUi.bad();
  }

  private static void outlook(TooltipMakerAPI t, NomadFlotillaView view) {
    TickSheet sheet = view.sheet;
    if (!sheet.upkeep.fed()) {
      t.addPara(NomadStrings.get("nomad_flotilla", "needs_tip_short"), NomadUi.bad(), OPAD);
      return;
    }
    String rate = NomadUi.pct(Residents.growthPerYear(sheet));
    para(t, NomadStrings.get("nomad_flotilla", "needs_tip_fed", rate), OPAD, NomadUi.good(),
        rate);
  }

  private static void efficiency(TooltipMakerAPI t, NomadFlotillaView view, float width) {
    TickSheet sheet = view.sheet;
    heading(t, NomadStrings.get("nomad_flotilla", "panels_eff_title"), OPAD);
    t.addPara(NomadStrings.get("nomad_overview", "ov_efficiency_tip_what"), PAD * 2f);
    String total = NomadUi.pct(sheet.efficiency);
    para(t, NomadStrings.get("nomad_overview", "ov_efficiency_tip_net", total), PAD * 2f,
        NomadHomeColumn.efficiencyColor(sheet.efficiency), total);
    List<NomadHomeFigures.EffRow> rows =
        NomadHomeFigures.efficiencyRows(sheet.efficiencySources);
    t.beginGridFlipped(width, 1, NomadHomeFigures.GRID_VALUE_W,
        NomadHomeFigures.GRID_VALUE_PAD);
    int y = 0;
    for (NomadHomeFigures.EffRow row : rows) {
      t.addToGrid(0, y++, sourceName(view, row), NomadHomeFigures.value(row), sourceColor(row));
    }
    t.addGrid(PAD);
  }

  private static void requirement(TooltipMakerAPI t, NomadFlotillaView view, float headPad,
      float width) {
    Rules k = view.rules;
    heading(t, NomadStrings.get("nomad_flotilla", "needs_req_head"), headPad);
    String cap = NomadHomeFigures.changePercent(k.needsReliefCap);
    String one = NomadHomeFigures.changePercent(k.needsTierRelief);
    String item = NomadHomeFigures.changePercent(k.needsTierRelief * k.needsItemTiers);
    t.addPara(NomadStrings.get("nomad_flotilla", "needs_req_what", one, item, cap), PAD * 2f);
    Requirement.Reading r = view.sheet.requirement;
    float change = r == null ? 0f : r.change();
    if (NomadHomeFigures.noChange(change)) {
      t.addPara(NomadStrings.get("nomad_flotilla", "needs_req_total_none"), NomadUi.gray(),
          PAD * 2f);
      return;
    }
    String total = NomadHomeFigures.changePercent(change);
    para(t, NomadStrings.get("nomad_flotilla",
        change < 0f ? "needs_req_total_less" : "needs_req_total_more", total), PAD * 2f,
        change < 0f ? NomadUi.good() : NomadUi.bad(), total);
    t.beginGridFlipped(width, 1, NomadHomeFigures.GRID_VALUE_W,
        NomadHomeFigures.GRID_VALUE_PAD);
    int y = 0;
    for (NomadHomeFigures.ReqRow row : NomadHomeFigures.requirementRows(r)) {
      t.addToGrid(0, y++, requirementName(view, row, cap),
          NomadHomeFigures.signedPercent(row.value),
          row.value < 0f ? NomadUi.good() : NomadUi.bad());
    }
    t.addGrid(PAD);
  }

  private static String requirementName(NomadFlotillaView view, NomadHomeFigures.ReqRow row,
      String cap) {
    switch (row.kind) {
      case WORKS:
        return NomadStrings.get("nomad_flotilla", "needs_req_row_works",
            Integer.toString(row.count));
      case ITEMS:
        return NomadStrings.get("nomad_flotilla", "needs_req_row_items",
            Integer.toString(row.count));
      case LIMIT:
        return NomadStrings.get("nomad_flotilla", "needs_req_row_limit", cap);
      case AMENITY:
      case RAISE:
      default: {
        WorkDef def = view.catalog.work(row.workId);
        String name = view.workName(row.workId);
        return def != null && def.isSized() ? NomadStrings.get("nomad_flotilla",
            "needs_req_row_sized", name, Integer.toString(row.count)) : name;
      }
    }
  }

  private static String sourceName(NomadFlotillaView view, NomadHomeFigures.EffRow row) {
    switch (row.kind) {
      case UPKEEP:
        if (Upkeep.SOURCE_FOOD.equals(row.id)) {
          return NomadStrings.get("nomad_flotilla", row.value < 1f
              ? "ui2_tip_source_food_short" : "ui2_tip_source_food");
        }
        return NomadStrings.get("nomad_flotilla", Upkeep.SOURCE_LUXURY.equals(row.id)
            ? "ui2_tip_source_luxury" : "ui2_tip_source_domestic");
      case DIFFICULTY:
        return NomadStrings.get("nomad_flotilla", "ui2_tip_source_difficulty",
            Upkeep.SOURCE_STORY_DIFFICULTY.equals(row.id)
                ? NomadStrings.get("nomad_flotilla", "panels_source_story_difficulty")
                : NomadStrings.get("nomad_flotilla", "panels_source_normal_difficulty"));
      case SHARE:
      default:
        return view.catalog.work(row.id) != null ? view.workName(row.id)
            : NomadItems.displayName(row.id);
    }
  }

  private static Color sourceColor(NomadHomeFigures.EffRow row) {
    if (row.kind == NomadHomeFigures.EffKind.SHARE) {
      return row.value < 0f ? NomadUi.bad() : NomadUi.good();
    }
    if (row.kind == NomadHomeFigures.EffKind.UPKEEP && row.value < 1f
        && Upkeep.SOURCE_FOOD.equals(row.id)) {
      return NomadUi.bad();
    }
    return NomadUi.hl();
  }

  public static TooltipMakerAPI.TooltipCreator space(final NomadFlotillaView view) {
    return NomadTip.guard(new NomadTip(NomadHomeFigures.SIDE_TIP_W) {
      @Override
      public void createTooltip(TooltipMakerAPI tip, boolean expanded, Object param) {
        writeSpace(tip, view);
      }
    });
  }

  private static void writeSpace(TooltipMakerAPI t, final NomadFlotillaView view) {
    TickSheet s = view.standing;
    NomadHomeFigures.SpaceParts parts = NomadHomeFigures.spaceParts(s.space, s.spaceWorks,
        s.spaceStores);
    t.addTitle(NomadStrings.get("nomad_flotilla", "panels_space_title"), NomadUi.base());
    t.addPara(NomadStrings.get("nomad_flotilla", "top_space_tip"), OPAD);

    String total = NomadHomeFigures.whole(parts.total);
    para(t, NomadStrings.get("nomad_flotilla", "panels_space_total", total), OPAD, NomadUi.hl(),
        total);
    if (s.s.lentSpace >= 0.5f) {
      String lent = NomadHomeFigures.whole(s.s.lentSpace);
      para(t, NomadCentralTab.text("ct_space_tip_lent", lent), PAD, NomadUi.hl(), lent);
    }
    if (!view.isShip()) {
      com.fs.starfarer.api.campaign.CampaignFleetAPI carrier = nomad.campaign.NomadModel.flotillaFleet();
      float carried = carrier == null || carrier.getFleetData() == null ? 0f
          : nomad.campaign.NomadCapacityUtil.carriedHeld(
              carrier.getFleetData().getMembersListCopy());
      if (carried >= 0.5f) {
        String held = NomadHomeFigures.whole(carried);
        para(t, NomadCentralTab.text("ct_space_tip_carried", held), PAD, NomadUi.hl(), held);
      }
    }
    float founding = s.s.foundingSpace;
    if (founding >= 0.5f) {
      String ships = NomadHomeFigures.whole(
          nomad.campaign.econ.model.Capacity.flotillaSpace(s.s.space, s.s.items, s.k));
      String extra = NomadHomeFigures.whole(founding);
      para(t, NomadStrings.get("nomad_flotilla", "panels_space_allowance", ships, extra), PAD,
          NomadUi.hl(), ships, extra);
    }
    t.beginGridFlipped(NomadHomeFigures.SIDE_TIP_W, 1, NomadHomeFigures.GRID_VALUE_W,
        NomadHomeFigures.GRID_VALUE_PAD);
    t.addToGrid(0, 0, NomadStrings.get("nomad_flotilla", "ui2_tip_row_works"),
        NomadHomeFigures.whole(parts.works), NomadHomeColumn.usedColor());
    t.addToGrid(0, 1, NomadStrings.get("nomad_flotilla", "panels_stores_title"),
        NomadHomeFigures.whole(parts.stores), NomadHomeColumn.usedColor());
    if (parts.unused > 0) {
      t.addToGrid(0, 2, NomadStrings.get("nomad_flotilla", "ui2_tip_row_unused"),
          NomadHomeFigures.whole(parts.unused), NomadUi.hl());
    }
    t.addGrid(PAD);

    List<TickSheet.WorkRun> runs = new ArrayList<TickSheet.WorkRun>();
    for (TickSheet.WorkRun run : s.runs.values()) {
      if (run.space >= 0.5f) {
        runs.add(run);
      }
    }
    if (!runs.isEmpty()) {
      Collections.sort(runs, new Comparator<TickSheet.WorkRun>() {
        @Override
        public int compare(TickSheet.WorkRun a, TickSheet.WorkRun b) {
          return Float.compare(b.space, a.space);
        }
      });
      heading(t, NomadStrings.get("nomad_flotilla", "ui2_tip_works_head",
          NomadHomeFigures.whole(parts.works)), OPAD);
      t.beginGridFlipped(NomadHomeFigures.SIDE_TIP_W, 1, NomadHomeFigures.GRID_VALUE_W,
          NomadHomeFigures.GRID_VALUE_PAD);
      int y = 0;
      for (TickSheet.WorkRun run : runs) {
        t.addToGrid(0, y++, view.workName(run.id), NomadHomeFigures.whole(run.space),
            NomadUi.hl());
      }
      t.addGrid(PAD);
    }
    if (parts.over) {
      t.addPara(NomadStrings.get("nomad_flotilla", "top_space_tip_over"), NomadUi.warn(), OPAD);
    }
  }

  private static void heading(TooltipMakerAPI t, String text, float pad) {
    t.addSectionHeading(text, NomadUi.base(), NomadUi.dark(), Alignment.MID, pad);
  }

  private static LabelAPI para(TooltipMakerAPI t, String text, float pad, Color hl,
      String... values) {
    LabelAPI l = t.addPara(text, NomadUi.text(), pad);
    l.setHighlight(values);
    l.setHighlightColor(hl);
    return l;
  }

  private static CustomPanelAPI row(float width) {
    return Global.getSettings().createCustom(width, ROW_H, null);
  }

  private static void cell(CustomPanelAPI line, float[] cols, int i, String text, Color c,
      Alignment align) {
    NomadCell.text(line, NomadHomeFigures.colX(cols, i), 0f, cols[i], ROW_H, text, c, align, 1f);
  }
}
