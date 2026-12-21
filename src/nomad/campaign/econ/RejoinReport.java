package nomad.campaign.econ;

import nomad.campaign.econ.model.TickSheet;
import nomad.campaign.econ.model.Upkeep;
import nomad.campaign.econ.model.WorkStatus;

public final class RejoinReport {

  public final Upkeep.Tier tier;
  public final float efficiency;
  public final int suspended;
  public final int unstaffed;

  private RejoinReport(Upkeep.Tier tier, float efficiency, int suspended, int unstaffed) {
    this.tier = tier;
    this.efficiency = efficiency;
    this.suspended = suspended;
    this.unstaffed = unstaffed;
  }

  public static RejoinReport of(TickSheet sheet) {
    if (sheet == null || sheet.s.paused) {
      return new RejoinReport(Upkeep.Tier.FOOD, 1f, 0, 0);
    }
    int suspended = 0;
    for (TickSheet.WorkRun run : sheet.runs.values()) {
      if (run.status == WorkStatus.SUSPENDED) {
        suspended++;
      }
    }
    return new RejoinReport(sheet.upkeep.tier, sheet.efficiency, suspended,
        sheet.unstaffedCount());
  }

  public boolean foodShort() {
    return !tier.fed();
  }

  public boolean nothing() {
    return !foodShort() && suspended == 0 && unstaffed == 0;
  }

  public enum Owed {
    NOTHING,
    CARGO,
    CARGO_AND_CREDITS,
    CREDITS
  }

  public static Owed owed(float fromCargo, float forCredits) {
    boolean cargo = fromCargo >= 0.5f;
    boolean credits = forCredits >= 0.5f;
    if (credits) {
      return cargo ? Owed.CARGO_AND_CREDITS : Owed.CREDITS;
    }
    return cargo ? Owed.CARGO : Owed.NOTHING;
  }
}
