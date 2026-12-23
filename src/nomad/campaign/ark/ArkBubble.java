package nomad.campaign.ark;

import com.fs.starfarer.api.EveryFrameScript;
import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.fleet.FleetMemberAPI;

import nomad.campaign.NomadColonies;
import nomad.topbar.NomadCoreReflect;

// Widens the player fleet's circle on the map until it goes around the whole ark. The game sizes
// the circle by a count of ship sizes, where any capital is 4, and has no call to change it. It
// counts again whenever the fleet changes, so this looks every frame, also while paused.
public class ArkBubble implements EveryFrameScript {

  // The scale the game draws capital ships at on the map.
  private static final float MAP_SCALE = 0.07f;
  private static final float MARGIN = 4f;

  private boolean done;

  @Override
  public void advance(float amount) {
    CampaignFleetAPI fleet = Global.getSector().getPlayerFleet();
    if (done || fleet == null) {
      return;
    }
    float radius = 0f;
    for (FleetMemberAPI m : fleet.getFleetData().getMembersListCopy()) {
      if (NomadColonies.isSupercapital(m)) {
        radius = Math.max(radius, m.getHullSpec().getCollisionRadius() * MAP_SCALE + MARGIN);
      }
    }
    if (radius <= fleet.getRadius()) {
      return;
    }
    try {
      NomadCoreReflect.setIntField(fleet, "fleetSizeNum", sizeCount(radius));
    } catch (Exception e) {
      done = true;
      Global.getLogger(ArkBubble.class).error("Nomad Flotilla: could not widen the fleet's circle"
          + " around the ark", e);
    }
  }

  // The game's own formula, turned around.
  private static int sizeCount(float radius) {
    return (int) Math.ceil((radius - Global.getSettings().getBaseFleetSelectionRadius())
        / Global.getSettings().getFleetSelectionRadiusPerUnitSize());
  }

  @Override
  public boolean isDone() {
    return done;
  }

  @Override
  public boolean runWhilePaused() {
    return true;
  }
}
