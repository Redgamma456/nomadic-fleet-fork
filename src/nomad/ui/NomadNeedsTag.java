package nomad.ui;

import nomad.campaign.econ.model.Upkeep;

public final class NomadNeedsTag {

  public enum Direction {
    SAME, UP, DOWN;

    public static Direction of(Upkeep.Tier now, Upkeep.Tier after) {
      if (now == null || after == null || now == after) {
        return SAME;
      }
      return after.ordinal() > now.ordinal() ? UP : DOWN;
    }
  }

  public enum Tone {
    GOOD, PLAIN, WARN, BAD
  }

  public final String top;
  public final String bottom;
  public final String efficiency;
  public final Tone tone;

  private NomadNeedsTag(String top, String bottom, String efficiency, Tone tone) {
    this.top = top;
    this.bottom = bottom;
    this.efficiency = efficiency;
    this.tone = tone;
  }

  public int lines() {
    return efficiency == null ? 2 : 3;
  }

  public static String efficiencyPct(float efficiency) {
    return Math.round(efficiency * 100f) + "%";
  }

  public static String tierName(Upkeep.Tier tier, NomadWorkCardModel.Strings flotillaStrings) {
    return flotillaStrings.get("screen_tier_" + tier.key);
  }

  public static boolean goesShort(Upkeep.Tier now, Upkeep.Tier after) {
    return after == Upkeep.Tier.SHORT && now != null && now != after;
  }

  public static Tone tone(Upkeep.Tier now, Upkeep.Tier after) {
    Direction d = Direction.of(now, after);
    if (d == Direction.UP) {
      return Tone.GOOD;
    }
    return goesShort(now, after) ? Tone.BAD : Tone.PLAIN;
  }

  public static NomadNeedsTag of(boolean paused, Upkeep.Tier now, Upkeep.Tier after, float effNow,
      float effAfter, NomadWorkCardModel.Strings flotillaStrings, NomadText.Measure m, float box) {
    Direction d = paused ? Direction.SAME : Direction.of(now, after);
    if (d == Direction.SAME) {
      return null;
    }
    String efficiency = NomadText.fit(flotillaStrings.get("ui2_picker_needs_efficiency",
        efficiencyPct(effNow), efficiencyPct(effAfter)), box, m);
    String bottom = tierName(after, flotillaStrings);
    String top = d == Direction.UP ? flotillaStrings.get("ui2_picker_needs_rise")
        : flotillaStrings.get("ui2_picker_needs_fall");
    if (!fits(top, box, m)) {
      top = d == Direction.UP ? flotillaStrings.get("ui2_picker_needs_rise_short")
          : flotillaStrings.get("ui2_picker_needs_fall_short");
    }
    return new NomadNeedsTag(NomadText.fit(top, box, m), NomadText.fit(bottom, box, m),
        efficiency, tone(now, after));
  }

  public static final class Common {
    private Upkeep.Tier after;
    private String effNow;
    private String effAfter;
    private int rows;
    private boolean differ;

    public void add(boolean paused, Upkeep.Tier now, Upkeep.Tier rowAfter, float rowEffNow,
        float rowEffAfter) {
      Upkeep.Tier a = paused || Direction.of(now, rowAfter) == Direction.SAME ? null : rowAfter;
      String en = a == null ? null : efficiencyPct(rowEffNow);
      String ea = a == null ? null : efficiencyPct(rowEffAfter);
      if (rows > 0 && (a != after || !same(en, effNow) || !same(ea, effAfter))) {
        differ = true;
      }
      after = a;
      effNow = en;
      effAfter = ea;
      rows++;
    }

    private static boolean same(String a, String b) {
      return a == null ? b == null : a.equals(b);
    }

    public String effNow() {
      return effNow;
    }

    public String effAfter() {
      return effAfter;
    }

    public boolean sayOnce() {
      return rows >= 2 && !differ && after != null;
    }

    public Upkeep.Tier after() {
      return after;
    }
  }

  public static String once(Upkeep.Tier now, Upkeep.Tier after, String from, String to,
      NomadWorkCardModel.Strings flotillaStrings) {
    String name = tierName(after, flotillaStrings);
    if (goesShort(now, after)) {
      return flotillaStrings.get("ui2_picker_needs_all_short", from, to);
    }
    if (Direction.of(now, after) == Direction.UP) {
      return flotillaStrings.get("ui2_picker_needs_all_rise", name, from, to);
    }
    return flotillaStrings.get("ui2_picker_needs_all_fall", name, from, to);
  }

  public static boolean fits(String s, float box, NomadText.Measure m) {
    return NomadText.need(s, m) <= box;
  }
}
