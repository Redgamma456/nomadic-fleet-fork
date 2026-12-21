package nomad.ui;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import nomad.campaign.econ.model.Requirement;
import nomad.campaign.econ.model.Upkeep;

public final class NomadHomeFigures {

  private NomadHomeFigures() {
  }

  public static String placeInSentence(String typed, String plain) {
    if (typed != null && !typed.trim().isEmpty()) {
      return "the " + typed.trim();
    }
    return plain == null || plain.trim().isEmpty() ? "unknown space" : plain.trim();
  }

  public static final float BAND_UP = 52f;
  public static final float BAND_H = 51f;
  public static final float HERO_INSET = 10f;
  public static final float CAPTION_UP = 47f;
  public static final float VALUE_UP = 31f;
  public static final float LINE_H = 15f;
  public static final float VALUE_H = 24f;
  public static final float HERO_GAP = 10f;

  public static final int PIPS = 3;
  public static final float PIP_W = 10f;
  public static final float PIP_H = 6f;
  public static final float PIP_GAP = 2f;
  public static final float PIP_UP = 43f;
  public static final float PIP_X = 94f;
  public static final float PIP_AFTER = 6f;

  public static final float LINE1_DOWN = 6f;
  public static final float LINE2_DOWN = 23f;
  public static final float CREW_DOWN = 42f;
  public static final float CREW_H = 109f;
  public static final float BLOCK_GAP = 6f;
  public static final float BAR_DOWN = 18f;
  public static final float BAR_H = 8f;
  public static final float PARTS_DOWN = 29f;
  public static final float SPACE_H = 44f;
  public static final float STORES_GAP = 7f;
  public static final float MARK = 16f;
  public static final float MARK_STEP = 20f;
  public static final float PARTS_GAP = 10f;

  public static final float TOP_TIP_W = 380f;

  public static final class Layout {

    public final float w;
    public final float h;
    public final NomadGrid.Box hero;
    public final NomadGrid.Box band;
    public final NomadGrid.Box line1;
    public final NomadGrid.Box line2;
    public final NomadGrid.Box heroHover;
    public final NomadGrid.Box crew;
    public final NomadGrid.Box spaceCaption;
    public final NomadGrid.Box spaceBar;
    public final NomadGrid.Box spaceParts;
    public final NomadGrid.Box spaceParts2;
    public final NomadGrid.Box space;
    public final NomadGrid.Box stores;

    Layout(float w, float h, float heroH, float crewUsed, boolean spaceTwoRows) {
      this.w = w;
      this.h = h;
      hero = new NomadGrid.Box(0f, 0f, w, heroH);
      band = new NomadGrid.Box(1f, heroH - BAND_UP, w - 2f, BAND_H);
      line1 = new NomadGrid.Box(0f, heroH + LINE1_DOWN, w, LINE_H);
      line2 = new NomadGrid.Box(0f, heroH + LINE2_DOWN, w, LINE_H);
      heroHover = new NomadGrid.Box(0f, 0f, w, line2.bottom());
      crew = new NomadGrid.Box(0f, heroH + CREW_DOWN, w, CREW_H);
      float top = crew.y + Math.max(0f, crewUsed) + BLOCK_GAP;
      spaceCaption = new NomadGrid.Box(0f, top, w, LINE_H);
      spaceBar = new NomadGrid.Box(0f, top + BAR_DOWN, w, BAR_H);
      spaceParts = new NomadGrid.Box(0f, top + PARTS_DOWN, w, LINE_H);
      spaceParts2 = new NomadGrid.Box(0f, top + PARTS_DOWN + LINE_H, w,
          spaceTwoRows ? LINE_H : 0f);
      space = new NomadGrid.Box(0f, top, w, SPACE_H + spaceParts2.h);
      float storesY = space.bottom() + STORES_GAP;
      stores = new NomadGrid.Box(0f, storesY, w, Math.max(0f, h - storesY));
    }

    public float captionY() {
      return hero.h - CAPTION_UP;
    }

    public float valueY() {
      return hero.h - VALUE_UP;
    }

    public float textRight() {
      return w - HERO_INSET;
    }

    public float firstPipX(float captionW) {
      return Math.max(PIP_X, HERO_INSET + captionW + PIP_AFTER);
    }

    public NomadGrid.Box pip(int i, float captionW) {
      return new NomadGrid.Box(firstPipX(captionW) + i * (PIP_W + PIP_GAP), hero.h - PIP_UP,
          PIP_W, PIP_H);
    }

    public float leftBox(float rightW) {
      return Math.max(0f, w - 2f * HERO_INSET - rightW - (rightW > 0f ? HERO_GAP : 0f));
    }
  }

  public static Layout layout(float w, float h, float heroH, float crewUsed) {
    return new Layout(w, h, heroH, crewUsed, false);
  }

  public static Layout layout(float w, float h, float heroH, float crewUsed,
      boolean spaceTwoRows) {
    return new Layout(w, h, heroH, crewUsed, spaceTwoRows);
  }

  public static final float MIN_INSET = 6f;
  public static final float MIN_H = 20f;

  public static final float BUTTON_PAD = 16f;

  public static float migrantsW(float yesW, float noW) {
    return Math.max(yesW, noW) + BUTTON_PAD;
  }

  public static NomadGrid.Box migrantsButton(float w, float bw) {
    return new NomadGrid.Box(w - MIN_INSET - bw, MIN_INSET, bw, MIN_H);
  }

  public static int pipsLit(Upkeep.Tier tier, boolean paused) {
    return paused || tier == null ? 0 : Math.min(PIPS, tier.ordinal());
  }

  public static int pipsDrawn(boolean paused) {
    return paused ? 0 : PIPS;
  }

  public static String[] detachedLines(String detached, String system, int ships, float box,
      NomadText.Measure m, NomadWorkCardModel.Strings splitStrings) {
    String where = holding(system, ships, splitStrings);
    if (NomadText.fits(where, box, m)) {
      return new String[] { detached, where };
    }
    String[] two = twoLines(detached + " " + where, box, m);
    for (int n = system.length() - 1; two == null && n >= 1; n--) {
      two = twoLines(detached + " "
          + holding(system.substring(0, n).trim() + "...", ships, splitStrings), box, m);
    }
    return two != null ? two : new String[] { detached, NomadText.fit(where, box, m) };
  }

  private static String holding(String system, int ships,
      NomadWorkCardModel.Strings splitStrings) {
    String count = Integer.toString(ships);
    return ships == 1 ? splitStrings.get("detach_summary_one", system, count)
        : splitStrings.get("detach_summary_many", system, count);
  }

  static String[] twoLines(String text, float box, NomadText.Measure m) {
    String[] words = text.trim().split(" +");
    String first = "";
    int i = 0;
    for (; i < words.length; i++) {
      String tried = first.isEmpty() ? words[i] : first + " " + words[i];
      if (!NomadText.fits(tried, box, m)) {
        break;
      }
      first = tried;
    }
    StringBuilder rest = new StringBuilder();
    for (; i < words.length; i++) {
      rest.append(rest.length() == 0 ? "" : " ").append(words[i]);
    }
    return !first.isEmpty() && NomadText.fits(rest.toString(), box, m)
        ? new String[] { first, rest.toString() } : null;
  }

  public static final class SpaceParts {

    public final int total;
    public final int used;
    public final int unused;
    public final int works;
    public final int stores;
    public final float usedShare;
    public final boolean over;

    SpaceParts(float space, float worksF, float storesF) {
      float usedF = Math.max(0f, worksF) + Math.max(0f, storesF);
      total = Math.round(Math.max(0f, space));
      over = usedF > space + 0.5f;
      used = over ? Math.round(usedF) : Math.min(total, Math.round(usedF));
      unused = Math.max(0, total - used);
      works = Math.min(used, Math.round(Math.max(0f, worksF)));
      stores = used - works;
      usedShare = space <= 0f ? 0f : Math.max(0f, Math.min(1f, usedF / space));
    }
  }

  public static SpaceParts spaceParts(float space, float works, float stores) {
    return new SpaceParts(space, works, stores);
  }

  public static float[] barParts(float w, float firstShare, float secondShare) {
    float a = Math.max(0f, Math.min(1f, firstShare));
    float b = Math.max(0f, Math.min(1f - a, secondShare));
    float first = a <= 0f ? 0f : Math.max(2f, Math.round(w * a));
    float second = b <= 0f ? 0f : Math.max(2f, Math.round(w * b));
    float gap = first > 0f && second > 0f ? 1f : 0f;
    if (first + gap + second > w) {
      if (first >= second) {
        first = w - gap - second;
      } else {
        second = w - gap - first;
      }
    }
    return new float[] { first, first + gap, second };
  }

  public static boolean partsOnTwoRows(float leftW, float centreW, float rightW, float w) {
    float sum = 0f;
    int n = 0;
    for (float x : new float[] { leftW, centreW, rightW }) {
      if (x > 0f) {
        sum += x;
        n++;
      }
    }
    return n > 1 && sum + PARTS_GAP * (n - 1) > w;
  }

  public static final class PartsPlace {

    public final float leftW;
    public final float centreX;
    public final float centreW;
    public final float rightX;
    public final float rightW;
    public final boolean rightOnRow2;

    public PartsPlace(float leftW, float centreW, float rightW, float w, boolean twoRows) {
      this.leftW = Math.min(w, leftW);
      this.rightW = Math.min(w, rightW);
      this.rightX = w - this.rightW;
      this.rightOnRow2 = twoRows && rightW > 0f;
      float rowRightW = rightOnRow2 ? 0f : this.rightW;
      float from = this.leftW > 0f ? this.leftW + PARTS_GAP : 0f;
      float to = rowRightW > 0f ? w - rowRightW - PARTS_GAP : w;
      float cw = Math.max(0f, Math.min(centreW, to - from));
      this.centreW = centreW > 0f ? cw : 0f;
      float x = rightW > 0f ? Math.min(to - cw, (w - cw) / 2f) : to - cw;
      this.centreX = Math.max(from, x);
    }
  }

  public static boolean partsBothFit(float leftW, float rightW, float w) {
    return leftW + PARTS_GAP + rightW <= w;
  }

  public enum EffKind {
    UPKEEP,
    SHARE,
    DIFFICULTY
  }

  public static final class EffRow {

    public final String id;
    public final EffKind kind;
    public final float value;

    EffRow(String id, EffKind kind, float value) {
      this.id = id;
      this.kind = kind;
      this.value = value;
    }
  }

  public static List<EffRow> efficiencyRows(Map<String, Float> sources) {
    List<EffRow> out = new ArrayList<EffRow>();
    if (sources == null || sources.isEmpty()) {
      out.add(new EffRow(Upkeep.SOURCE_FOOD, EffKind.UPKEEP, 1f));
      return out;
    }
    for (Map.Entry<String, Float> e : sources.entrySet()) {
      float v = e.getValue() == null ? 0f : e.getValue().floatValue();
      out.add(new EffRow(e.getKey(), kindOf(e.getKey()), v));
    }
    return out;
  }

  private static EffKind kindOf(String id) {
    if (Upkeep.isDifficulty(id)) {
      return EffKind.DIFFICULTY;
    }
    return Upkeep.isStep(id) ? EffKind.UPKEEP : EffKind.SHARE;
  }

  public static float total(List<EffRow> rows) {
    float steps = 0f;
    boolean anyStep = false;
    float factors = 1f;
    float shares = 0f;
    for (EffRow row : rows) {
      if (row.kind == EffKind.SHARE) {
        shares += row.value;
      } else if (row.kind == EffKind.UPKEEP) {
        steps += row.value;
        anyStep = true;
      } else {
        factors *= row.value;
      }
    }
    return (anyStep ? steps : 1f) * factors * Math.max(0f, 1f + shares);
  }

  public static String value(EffRow row) {
    switch (row.kind) {
      case SHARE:
        return (row.value < 0f ? "-" : "+") + percent(Math.abs(row.value));
      case DIFFICULTY:
        return "x" + String.format(Locale.ROOT, "%.2f", row.value);
      case UPKEEP:
      default:
        return Upkeep.SOURCE_FOOD.equals(row.id) ? percent(row.value)
            : "+" + percent(row.value);
    }
  }

  public enum ReqKind {
    WORKS,
    ITEMS,
    LIMIT,
    AMENITY,
    RAISE
  }

  public static final class ReqRow {

    public final ReqKind kind;
    public final String workId;
    public final int count;
    public final float value;

    ReqRow(ReqKind kind, String workId, int count, float value) {
      this.kind = kind;
      this.workId = workId;
      this.count = count;
      this.value = value;
    }
  }

  public static List<ReqRow> requirementRows(Requirement.Reading r) {
    List<ReqRow> out = new ArrayList<ReqRow>();
    if (r == null) {
      return out;
    }
    if (r.worksShare > 0f) {
      out.add(new ReqRow(ReqKind.WORKS, null, r.workTiers, -r.worksShare));
    }
    if (r.itemsShare > 0f) {
      out.add(new ReqRow(ReqKind.ITEMS, null, r.items, -r.itemsShare));
    }
    if (r.overLimit > 0f) {
      out.add(new ReqRow(ReqKind.LIMIT, null, 0, r.overLimit));
    }
    for (Requirement.Part p : r.amenities) {
      out.add(new ReqRow(ReqKind.AMENITY, p.workId, p.size, p.share));
    }
    for (Requirement.Part p : r.raises) {
      out.add(new ReqRow(ReqKind.RAISE, p.workId, p.size, p.share));
    }
    return out;
  }

  public static float requirementTotal(List<ReqRow> rows) {
    float sum = 0f;
    for (ReqRow row : rows) {
      sum += row.value;
    }
    return sum;
  }

  public static String signedPercent(float change) {
    int p = Math.round(change * 100f);
    return p > 0 ? "+" + p + "%" : p + "%";
  }

  public static String changePercent(float change) {
    return Math.abs(Math.round(change * 100f)) + "%";
  }

  public static boolean noChange(float change) {
    return Math.round(change * 100f) == 0;
  }

  public static final class OrderNeeds {

    public final boolean shows;
    public final boolean less;
    public final String percent;
    public final String food;

    OrderNeeds(boolean shows, boolean less, String percent, String food) {
      this.shows = shows;
      this.less = less;
      this.percent = percent;
      this.food = food;
    }
  }

  public static OrderNeeds orderNeeds(float before, float after, Upkeep.Reading now,
      Upkeep.Reading then) {
    float change = after - before;
    if (noChange(change) || now == null || then == null) {
      return new OrderNeeds(false, false, "", "");
    }
    return new OrderNeeds(true, change < 0f, changePercent(change),
        tenths(Math.abs(now.food.perMonth - then.food.perMonth)));
  }

  public static String tenths(float v) {
    return String.format(Locale.ROOT, "%,.1f", Double.valueOf(v));
  }

  public static final float TIP_W = 450f;
  public static final float SIDE_TIP_W = 360f;
  public static final float[] UPKEEP_COLS = { 130f, 90f, 90f, 120f };
  public static final float GRID_VALUE_W = 60f;
  public static final float GRID_VALUE_PAD = 10f;

  public static final float TIP_PAD = 3f;
  public static final float TIP_OPAD = 10f;
  public static final float TIP_ROW_H = 18f;
  public static final float TIP_LINE_H = 15f;
  public static final float TIP_HEADING_H = 18f;
  public static final float TIP_TITLE_H = 15f;
  public static final float TIP_MARGIN = 14f;

  public static final float TIP_COL_GAP = 20f;
  public static final float TIP_RIGHT_W = 380f;
  public static final float TIP_EXPANDED_W = TIP_W + TIP_COL_GAP + TIP_RIGHT_W;
  public static final float TIP_FRAME_W = 24f;
  public static final float TIP_COL_INSET = 10f;
  public static final float TIP_HINT_H = 23f;
  public static final float SCREEN_H = 768f;
  public static final float TIP_SPARE = 40f;

  public static final class TipHeight {

    private final float width;
    private final NomadText.Measure font;
    private float h = TIP_MARGIN;

    public TipHeight(float width, NomadText.Measure font) {
      this.width = width;
      this.font = font;
    }

    public TipHeight title() {
      h += TIP_TITLE_H;
      return this;
    }

    public TipHeight para(String text, float pad) {
      h += pad + NomadText.lines(text, width, font) * TIP_LINE_H;
      return this;
    }

    public TipHeight heading() {
      return heading(TIP_OPAD);
    }

    public TipHeight heading(float pad) {
      h += pad + TIP_HEADING_H;
      return this;
    }

    public TipHeight rows(int n, float pad) {
      h += pad + n * TIP_ROW_H;
      return this;
    }

    public TipHeight grid(int n) {
      if (n > 0) {
        h += TIP_PAD + (n - 1) * TIP_ROW_H + TIP_LINE_H;
      }
      return this;
    }

    public float height() {
      return h;
    }
  }

  public static float columns(TipHeight... cols) {
    float most = 0f;
    for (TipHeight c : cols) {
      most = Math.max(most, c.height());
    }
    return most;
  }

  public static boolean fitsScreen(float h) {
    return h + TIP_HINT_H + TIP_SPARE <= SCREEN_H;
  }

  public static float colX(float[] cols, int i) {
    float x = 0f;
    for (int c = 0; c < i; c++) {
      x += cols[c];
    }
    return x;
  }

  public static String whole(float v) {
    return String.format(Locale.ROOT, "%,d", Long.valueOf(Math.round((double) v)));
  }

  public static String percent(float fraction) {
    return Math.round(fraction * 100f) + "%";
  }
}
