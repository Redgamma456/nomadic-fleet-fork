package nomad.campaign.ark;

import com.fs.starfarer.api.campaign.BuffManagerAPI;
import com.fs.starfarer.api.combat.MutableStat;
import com.fs.starfarer.api.fleet.FleetMemberAPI;

// A burn level and fuel use change on one ship. It ends by itself when the hullmod behind it stops
// renewing it, the way the game's tow cables do.
public class ArkBoost implements BuffManagerAPI.Buff {

  public static final class Change {
    public final float burn;
    public final float fuel;

    public Change(float burn, float fuel) {
      this.burn = burn;
      this.fuel = fuel;
    }
  }

  private final String id;
  private final float burn;
  private final float fuel;
  private int frames;

  private ArkBoost(String id, Change change) {
    this.id = id;
    this.burn = change.burn;
    this.fuel = change.fuel;
  }

  // Swapped only when it changes: a new one makes the game work out the whole fleet's stats again.
  public static void keep(FleetMemberAPI member, String id, Change change) {
    BuffManagerAPI.Buff old = member.getBuffManager().getBuff(id);
    if (change.burn == 0f && change.fuel == 0f) {
      if (old != null) {
        member.getBuffManager().removeBuff(id);
      }
      return;
    }
    if (old instanceof ArkBoost && ((ArkBoost) old).burn == change.burn
        && ((ArkBoost) old).fuel == change.fuel) {
      ((ArkBoost) old).frames = 0;
      return;
    }
    if (old != null) {
      member.getBuffManager().removeBuff(id);
    }
    member.getBuffManager().addBuff(new ArkBoost(id, change));
  }

  public static float burnWithout(FleetMemberAPI member, String id) {
    MutableStat burn = member.getStats().getMaxBurnLevel();
    MutableStat.StatMod own = burn.getFlatStatMod(id);
    return burn.getModifiedValue() - (own == null ? 0f : own.value);
  }

  @Override
  public void apply(FleetMemberAPI member) {
    member.getStats().getMaxBurnLevel().modifyFlat(id, burn);
    member.getStats().getFuelUseMod().modifyFlat(id, fuel);
  }

  @Override
  public String getId() {
    return id;
  }

  @Override
  public boolean isExpired() {
    return frames >= 2;
  }

  @Override
  public void advance(float days) {
    frames++;
  }
}
