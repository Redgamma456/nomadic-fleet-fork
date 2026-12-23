package nomad.ui;

import static nomad.ui.NomadHero.label;

import java.awt.Color;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.BaseCustomUIPanelPlugin;
import com.fs.starfarer.api.graphics.SpriteAPI;
import com.fs.starfarer.api.ui.Alignment;
import com.fs.starfarer.api.ui.CustomPanelAPI;
import com.fs.starfarer.api.ui.Fonts;
import com.fs.starfarer.api.ui.LabelAPI;
import com.fs.starfarer.api.ui.PositionAPI;
import com.fs.starfarer.api.ui.TooltipMakerAPI;
import com.fs.starfarer.api.util.Misc;

import nomad.NomadStrings;
import nomad.campaign.NomadColonies;
import nomad.campaign.econ.model.Residents;
import nomad.campaign.econ.model.Rules;
import nomad.campaign.econ.model.TickSheet;
import nomad.campaign.econ.model.Upkeep;
import nomad.campaign.split.NomadSplitter;
import nomad.ui.NomadHero.Face;

public final class NomadHomeColumn {

  private NomadHomeColumn() {
  }

  static final String FALLBACK_PICTURE = "nomad_work_illus_basic_needs";

  private static final Color DIM = new Color(95, 95, 95);
  private static final int TRACK_ALPHA = 90;

  static final NomadText.Measure VALUE = new NomadText.Measure() {
    @Override
    public float width(String s) {
      return s == null || s.isEmpty() ? 0f
          : Global.getSettings().computeStringWidth(s, Fonts.INSIGNIA_VERY_LARGE);
    }
  };

  private static final NomadWorkCardModel.Strings SPLIT = new NomadWorkCardModel.Strings() {
    @Override
    public String get(String key, Object... args) {
      return NomadStrings.get("nomad_split", key, args);
    }
  };

  public static float build(CustomPanelAPI panel, float w, float h, NomadFlotillaView view) {
    float heroH = NomadGrid.Screen.heroH(w, h, NomadPanelFigures.listed(view.standing).size());
    NomadGrid.Box crewAt = NomadHomeFigures.layout(w, h, heroH, 0f).crew;
    float crewUsed = NomadCrewPanel.build(sub(panel, crewAt), w, view);
    SpaceText words = new SpaceText(view);
    NomadHomeFigures.Layout at = NomadHomeFigures.layout(w, h, heroH, crewUsed,
        words.twoRows(w));

    hero(panel, at, view);
    lines(panel, at, view);
    hover(panel, at.heroHover, NomadNeedsTip.hero(view));
    migrantsButton(panel, at, view);
    space(panel, at, view);

    // A ship has no stores of its own since the commodities rework (#22): its rows are hidden
    // until the Commodities tab replaces the stores panel.
    if (view.isShip()) {
      return at.stores.y;
    }
    float storesUsed = NomadStoresPanel.build(sub(panel, at.stores), w, at.stores.h, view);
    return at.stores.y + storesUsed;
  }

  private static CustomPanelAPI sub(CustomPanelAPI panel, NomadGrid.Box box) {
    CustomPanelAPI p = panel.createCustomPanel(box.w, box.h, NomadUi.consoleRow());
    panel.addComponent(p).inTL(box.x, box.y);
    return p;
  }

  private static void hero(CustomPanelAPI panel, NomadHomeFigures.Layout at,
      NomadFlotillaView view) {
    boolean paused = view.paused;
    Upkeep.Tier tier = paused ? view.state.priorTier : tier(view.sheet.upkeep);
    String caption = NomadStrings.get("nomad_flotilla", "panels_needs_title");
    float captionW = NomadText.need(caption, NomadUi.BUTTON);

    Hero chrome = new Hero(at, captionW);
    chrome.picture = NomadHero.sprite(pictureKey(tier), at.hero.w / at.hero.h);
    chrome.dim = paused;
    chrome.pips = NomadHomeFigures.pipsDrawn(paused);
    chrome.lit = NomadHomeFigures.pipsLit(tier, paused);
    chrome.pipColor = paused || tier == null ? NomadUi.gray() : tierColor(tier);
    CustomPanelAPI back = panel.createCustomPanel(at.hero.w, at.hero.h, chrome);
    panel.addComponent(back).inTL(at.hero.x, at.hero.y);

    float left = NomadHomeFigures.HERO_INSET;
    label(panel, left, at.captionY(), captionW, NomadHomeFigures.LINE_H, caption, NomadUi.base(),
        Alignment.LMID, Face.CAPTION);

    float rightW = 0f;
    if (!paused) {
      String effCaption = NomadStrings.get("nomad_flotilla", "panels_eff_title");
      String eff = NomadUi.pct(view.sheet.efficiency);
      float effCaptionW = NomadText.need(effCaption, NomadUi.BUTTON);
      float effW = NomadText.need(eff, VALUE);
      rightW = Math.max(effCaptionW, effW);
      label(panel, at.textRight() - effCaptionW, at.captionY(), effCaptionW,
          NomadHomeFigures.LINE_H, effCaption, NomadUi.base(), Alignment.RMID, Face.CAPTION);
      label(panel, at.textRight() - effW, at.valueY(), effW, NomadHomeFigures.VALUE_H, eff,
          efficiencyColor(view.sheet.efficiency), Alignment.RMID, Face.VALUE);
    }

    String name = paused
        ? NomadWorkCardModel.shownName(NomadWorkCardModel.Shown.PAUSED, NomadFlotillaView.FLOTILLA)
        : NomadFlotillaView.tierName(tier);
    float nameBox = at.leftBox(rightW);
    label(panel, left, at.valueY(), nameBox, NomadHomeFigures.VALUE_H,
        NomadText.fit(name, nameBox, VALUE), paused ? NomadUi.bad() : tierColor(tier),
        Alignment.LMID, Face.VALUE);
  }

  // The upkeep tiers reuse the Basic Needs illustrations, one level picture for each tier.
  public static String pictureKey(Upkeep.Tier tier) {
    if (tier == null) {
      return FALLBACK_PICTURE;
    }
    String key = "nomad_needs_illus_" + pictureLevel(tier);
    try {
      String path = Global.getSettings().getSpriteName("illustrations", key);
      return path == null || path.isEmpty() ? FALLBACK_PICTURE : key;
    } catch (Exception e) {
      return FALLBACK_PICTURE;
    }
  }

  private static String pictureLevel(Upkeep.Tier tier) {
    switch (tier) {
      case SHORT:
        return "decrepit";
      case DOMESTIC:
        return "nice";
      case LUXURY:
        return "opulent";
      case FOOD:
      default:
        return "normal";
    }
  }

  private static final class Hero extends BaseCustomUIPanelPlugin {

    private final NomadHomeFigures.Layout at;
    private final float captionW;
    private final Color edge = NomadUi.dark();
    private final Color pipEdge = mix(NomadUi.dark(), NomadUi.base(), 0.25f);
    private final Color pipGround = mix(Color.BLACK, NomadUi.dark(), 0.3f);
    SpriteAPI picture;
    boolean dim;
    int pips;
    int lit;
    Color pipColor;
    private PositionAPI pos;

    Hero(NomadHomeFigures.Layout at, float captionW) {
      this.at = at;
      this.captionW = captionW;
    }

    @Override
    public void positionChanged(PositionAPI position) {
      this.pos = position;
    }

    @Override
    public void render(float alphaMult) {
      if (pos == null) {
        return;
      }
      float x = pos.getX();
      float y = pos.getY();
      float w = at.hero.w;
      float h = at.hero.h;
      NomadHero.picture(x, y, w, h, picture, dim ? DIM : Color.WHITE, alphaMult);
      NomadHero.band(x, y, w, alphaMult);
      for (int i = 0; i < pips; i++) {
        NomadGrid.Box p = at.pip(i, captionW);
        float px = x + p.x;
        float py = y + h - p.bottom();
        if (i < lit) {
          NomadGl.fillRect(px, py, p.w, p.h, pipColor, 255, alphaMult);
        } else {
          NomadGl.box(px, py, p.w, p.h, pipGround, 255, pipEdge, 255, alphaMult);
        }
      }
      NomadHero.border(x, y, w, h, edge, alphaMult);
    }
  }

  static String migrantsFace(boolean allowed) {
    return NomadStrings.get("nomad_flotilla", "migrants_button",
        NomadStrings.get("nomad_flotilla", allowed ? "migrants_yes" : "migrants_no"));
  }

  private static void migrantsButton(CustomPanelAPI panel, NomadHomeFigures.Layout at,
      NomadFlotillaView view) {
    String word = migrantsFace(!view.state.migrantsOff);
    float bw = NomadHomeFigures.migrantsW(NomadUi.BUTTON.width(migrantsFace(true)),
        NomadUi.BUTTON.width(migrantsFace(false)));
    NomadGrid.Box box = NomadHomeFigures.migrantsButton(at.w, bw);
    CustomPanelAPI p = sub(panel, box);
    TooltipMakerAPI cell = NomadCell.element(p, box.w, box.h);
    final boolean ship = view.isShip();
    com.fs.starfarer.api.ui.ButtonAPI b = cell.addButton(ship ? migrantsFace(false) : word,
        NomadWorkActions.id(NomadWorkActions.Verb.MIGRANTS), NomadUi.base(),
        NomadUi.dark(), Alignment.MID, com.fs.starfarer.api.ui.CutStyle.NONE, box.w, box.h, 0f);
    NomadUi.setEnabledSayingWhy(b, !ship);
    cell.addTooltipToPrevious(NomadTip.guard(new NomadTip(NomadHomeFigures.SIDE_TIP_W) {
      @Override
      public void createTooltip(TooltipMakerAPI t, boolean expanded, Object param) {
        t.addPara(ship ? NomadCentralTab.text("ct_migrants_ship")
            : NomadStrings.get("nomad_flotilla", "migrants_tip"), 0f);
      }
    }), TooltipMakerAPI.TooltipLocation.BELOW, false);
    NomadCell.place(p, cell, 0f, 0f);
  }

  private static void lines(CustomPanelAPI panel, NomadHomeFigures.Layout at,
      NomadFlotillaView view) {
    float w = at.w;
    if (view.paused) {
      String rate = NomadUi.pct(view.shared.pausedDecay);
      line(panel, at.line1, NomadStrings.get("nomad_flotilla", "ui2_needs_paused_line", rate),
          NomadUi.bad(), null);
      line(panel, at.line2, NomadStrings.get("nomad_flotilla", "ui2_needs_paused_cure"),
          NomadUi.text(), null);
      return;
    }
    if (view.state.detached) {
      String detached = NomadStrings.get("nomad_flotilla", "screen_not_live_detached");
      float owed = view.sheet.suppliesOwed;
      NomadSplitter.DetachedWhere where = owed >= 0.5f ? null : NomadSplitter.detachedWhere();
      if (where == null) {
        line(panel, at.line1, detached, NomadUi.warn(), null);
        if (owed >= 0.5f) {
          line(panel, at.line2, NomadStrings.get("nomad_split", "detach_summary_owed",
              Misc.getWithDGS(Math.round(owed))), NomadUi.warn(), null);
        }
        return;
      }
      String[] two = NomadHomeFigures.detachedLines(detached, where.system, where.ships, w,
          NomadUi.PARA, SPLIT);
      if (two[0].equals(detached)) {
        line(panel, at.line1, detached, NomadUi.warn(), null);
      } else {
        LabelAPI l = line(panel, at.line1, two[0], NomadUi.text(), null);
        l.setHighlight(detached);
        l.setHighlightColor(NomadUi.warn());
      }
      line(panel, at.line2, two[1], NomadUi.text(), null);
      return;
    }

    TickSheet t = view.sheet;
    Rules k = view.rules;
    boolean fed = t.upkeep.fed();
    float school = Residents.schoolGrowth(t);
    float change = NomadPanelFigures.residentsPerMonth(t.residents, t.residentRoom, fed, k,
        school);
    boolean growing = change > 0.05f;
    String rate = growing ? NomadUi.pct(Residents.growthPerYear(k, fed, school)) : null;
    if (fed) {
      String effect = growing ? NomadStrings.get("nomad_flotilla", "needs_effect_grow", rate)
          : NomadStrings.get("nomad_flotilla", "panels_crew_holding");
      LabelAPI l = line(panel, at.line1, effect, NomadUi.text(), null);
      if (growing) {
        l.setHighlight(rate);
        l.setHighlightColor(NomadUi.good());
      }
      requirementLine(panel, at, t);
      return;
    }
    line(panel, at.line1, NomadStrings.get("nomad_flotilla", "needs_effect_short"), NomadUi.bad(),
        null);
    line(panel, at.line2, NomadStrings.get("nomad_flotilla", "needs_effect_support_off"),
        NomadUi.warn(), null);
  }

  private static void requirementLine(CustomPanelAPI panel, NomadHomeFigures.Layout at,
      TickSheet t) {
    float change = t.requirement == null ? 0f : t.requirement.change();
    if (NomadHomeFigures.noChange(change)) {
      return;
    }
    String pct = NomadHomeFigures.changePercent(change);
    LabelAPI l = line(panel, at.line2, NomadStrings.get("nomad_flotilla",
        change < 0f ? "needs_req_card_less" : "needs_req_card_more", pct), NomadUi.text(), null);
    l.setHighlight(pct);
    l.setHighlightColor(change < 0f ? NomadUi.good() : NomadUi.bad());
  }

  private static LabelAPI line(CustomPanelAPI panel, NomadGrid.Box box, String text, Color c,
      Alignment align) {
    return label(panel, box.x, box.y, box.w, box.h, NomadText.fit(text, box.w, NomadUi.PARA), c,
        align == null ? Alignment.LMID : align, Face.PARA);
  }

  private static void space(CustomPanelAPI panel, NomadHomeFigures.Layout at,
      NomadFlotillaView view) {
    TickSheet s = view.standing;
    NomadHomeFigures.SpaceParts parts = NomadHomeFigures.spaceParts(s.space, s.spaceWorks,
        s.spaceStores);
    Color used = usedColor();

    float captionX = 0f;
    String caption = view.isShip() ? NomadCentralTab.text("ct_local_space")
        : NomadStrings.get("nomad_flotilla", "panels_space_title");
    label(panel, captionX, at.spaceCaption.y, NomadText.need(caption, NomadUi.PARA),
        at.spaceCaption.h, caption, NomadUi.text(), Alignment.LMID, Face.PARA);
    String total = NomadHomeFigures.whole(parts.total);
    if (!view.isShip() && s.s.lentSpace >= 0.5f) {
      total = NomadCentralTab.text("ct_space_from_ships", total,
          NomadHomeFigures.whole(s.s.lentSpace));
    }
    float totalW = NomadText.need(total, NomadUi.PARA);
    label(panel, at.w - totalW, at.spaceCaption.y, totalW, at.spaceCaption.h, total,
        NomadUi.hl(), Alignment.RMID, Face.PARA);

    float[] px = NomadHomeFigures.barParts(at.spaceBar.w, parts.usedShare, 0f);
    CustomPanelAPI bar = panel.createCustomPanel(at.spaceBar.w, at.spaceBar.h,
        new Bar(px, used, used));
    panel.addComponent(bar).inTL(at.spaceBar.x, at.spaceBar.y);

    SpaceText x = new SpaceText(view);
    threeLabels(panel, at.spaceParts, at.spaceParts2, at.w, x.left, x.leftN, NomadUi.text(),
        parts.over ? NomadUi.warn() : used, null, null, used, x.right, x.rightN,
        NomadUi.text());

    hover(panel, at.space, NomadNeedsTip.space(view));
  }

  private static final class SpaceText {

    final String left;
    final String leftN;
    final String right;
    final String rightN;

    SpaceText(NomadFlotillaView view) {
      TickSheet s = view.standing;
      NomadHomeFigures.SpaceParts parts = NomadHomeFigures.spaceParts(s.space, s.spaceWorks,
          s.spaceStores);
      leftN = NomadHomeFigures.whole(parts.used);
      left = NomadStrings.get("nomad_flotilla", "ui3_space_used", leftN);
      rightN = parts.unused > 0 ? NomadHomeFigures.whole(parts.unused) : null;
      // A ship's free Space counts for the Flotilla while it sails with the player.
      right = rightN == null ? null
          : view.isShip() && NomadColonies.flotillaWithPlayer()
              ? NomadCentralTab.text("ct_lent", rightN)
          : NomadStrings.get("nomad_flotilla", "top_space_unused", rightN);
    }

    boolean twoRows(float w) {
      return NomadHomeFigures.partsOnTwoRows(width(left), 0f, width(right), w);
    }

    private static float width(String text) {
      return text == null ? 0f : NomadText.need(text, NomadUi.PARA);
    }
  }

  static void threeLabels(CustomPanelAPI panel, NomadGrid.Box box, NomadGrid.Box box2, float w,
      String left, String leftN, Color leftText, Color leftC, String centre, String centreN,
      Color centreC, String right, String rightN, Color rightText) {
    boolean twoRows = box2 != null && box2.h > 0f;
    NomadHomeFigures.PartsPlace p = new NomadHomeFigures.PartsPlace(
        left == null ? 0f : NomadText.need(left, NomadUi.PARA),
        centre == null ? 0f : NomadText.need(centre, NomadUi.PARA),
        right == null ? 0f : NomadText.need(right, NomadUi.PARA), w, twoRows);
    if (left != null) {
      LabelAPI l = label(panel, box.x, box.y, p.leftW, box.h,
          NomadText.fit(left, p.leftW, NomadUi.PARA), leftText, Alignment.LMID, Face.PARA);
      if (leftN != null) {
        l.setHighlight(leftN);
        l.setHighlightColor(leftC);
      }
    }
    if (centre != null) {
      LabelAPI l = label(panel, box.x + p.centreX, box.y, p.centreW, box.h,
          NomadText.fit(centre, p.centreW, NomadUi.PARA), NomadUi.text(), Alignment.LMID,
          Face.PARA);
      l.setHighlight(centreN);
      l.setHighlightColor(centreC);
    }
    if (right != null) {
      NomadGrid.Box row = p.rightOnRow2 ? box2 : box;
      LabelAPI l = label(panel, row.x + p.rightX, row.y, p.rightW, row.h,
          NomadText.fit(right, p.rightW, NomadUi.PARA), rightText, Alignment.RMID, Face.PARA);
      if (rightN != null) {
        l.setHighlight(rightN);
        l.setHighlightColor(NomadUi.hl());
      }
    }
  }

  static final class Bar extends BaseCustomUIPanelPlugin {

    private final float[] px;
    private final Color first;
    private final Color second;
    private final Color track = NomadUi.dark();
    private PositionAPI pos;

    Bar(float[] px, Color first, Color second) {
      this.px = px;
      this.first = first;
      this.second = second;
    }

    @Override
    public void positionChanged(PositionAPI position) {
      this.pos = position;
    }

    @Override
    public void render(float alphaMult) {
      if (pos == null) {
        return;
      }
      float x = pos.getX();
      float y = pos.getY();
      float h = pos.getHeight();
      NomadGl.fillRect(x, y, pos.getWidth(), h, track, TRACK_ALPHA, alphaMult);
      if (px[0] > 0f) {
        NomadGl.fillRect(x, y, px[0], h, first, 255, alphaMult);
      }
      if (px[2] > 0f) {
        NomadGl.fillRect(x + px[1], y, px[2], h, second, 255, alphaMult);
      }
    }
  }

  public static Upkeep.Tier tier(Upkeep.Reading r) {
    return r == null || r.tier == null ? Upkeep.Tier.FOOD : r.tier;
  }

  public static Color tierColor(Upkeep.Tier tier) {
    if (tier == null) {
      return NomadUi.hl();
    }
    if (tier == Upkeep.Tier.SHORT) {
      return NomadUi.bad();
    }
    return tier == Upkeep.Tier.FOOD ? NomadUi.hl() : NomadUi.good();
  }

  public static Color efficiencyColor(float efficiency) {
    return efficiency >= 0.999f ? NomadUi.good()
        : efficiency <= 0.001f ? NomadUi.bad() : NomadUi.warn();
  }

  public static Color usedColor() {
    return NomadUi.base();
  }

  private static Color mix(Color a, Color b, float t) {
    return new Color(Math.round(a.getRed() + (b.getRed() - a.getRed()) * t),
        Math.round(a.getGreen() + (b.getGreen() - a.getGreen()) * t),
        Math.round(a.getBlue() + (b.getBlue() - a.getBlue()) * t));
  }

  private static void hover(CustomPanelAPI panel, NomadGrid.Box box,
      TooltipMakerAPI.TooltipCreator tip) {
    TooltipMakerAPI el = NomadCell.element(panel, box.w, box.h);
    CustomPanelAPI area = panel.createCustomPanel(box.w, box.h, new BaseCustomUIPanelPlugin());
    el.addCustom(area, 0f);
    el.addTooltipToPrevious(tip, TooltipMakerAPI.TooltipLocation.RIGHT, false);
    NomadCell.place(panel, el, box.x, box.y);
  }
}
