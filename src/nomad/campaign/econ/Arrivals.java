package nomad.campaign.econ;

import nomad.campaign.econ.model.TickSheet;

public final class Arrivals {

  private Arrivals() {
  }

  public static float room(TickSheet reading) {
    if (reading == null || reading.s.paused || reading.s.detached || !reading.upkeep.fed()) {
      return 0f;
    }
    return Math.max(0f, reading.residentRoom);
  }

  public static float migrantRoom(TickSheet reading) {
    return reading == null || reading.s.migrantsOff ? 0f : room(reading);
  }

  public static float take(float room, float offered) {
    return Math.max(0f, Math.min(room, offered));
  }
}
