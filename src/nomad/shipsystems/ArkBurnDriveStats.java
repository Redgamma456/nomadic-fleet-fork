package nomad.shipsystems;

import com.fs.starfarer.api.combat.MutableShipStatsAPI;
import com.fs.starfarer.api.impl.combat.BaseShipSystemScript;

// The base game's burn drive with a smaller boost, held for as long as the captain wants.
public class ArkBurnDriveStats extends BaseShipSystemScript {

  static final float SPEED = 60f;

  @Override
  public void apply(MutableShipStatsAPI stats, String id, State state, float effectLevel) {
    if (state == State.OUT) {
      stats.getMaxSpeed().unmodify(id);
      return;
    }
    stats.getMaxSpeed().modifyFlat(id, SPEED * effectLevel);
    stats.getAcceleration().modifyFlat(id, SPEED * effectLevel);
  }

  @Override
  public void unapply(MutableShipStatsAPI stats, String id) {
    stats.getMaxSpeed().unmodify(id);
    stats.getAcceleration().unmodify(id);
  }

  @Override
  public StatusData getStatusData(int index, State state, float effectLevel) {
    return index == 0 ? new StatusData("increased engine power", false) : null;
  }
}
