package nomad.hullmods;

import com.fs.starfarer.api.combat.BaseHullMod;
import com.fs.starfarer.api.combat.MutableShipStatsAPI;
import com.fs.starfarer.api.combat.ShipAPI.HullSize;
import com.fs.starfarer.api.combat.ShipHullSpecAPI;

// Hidden. Marks a centralised ship, a colony of its own (NomadColonies); the colony itself is
// kept in NomadFleetData. The colony gets all of the ship's cargo capacity and crew quarters as
// its Space and Housing (NomadColonies.ownCapacity), and the ship keeps a fifth of each for the
// fleet: it consumes 80% but grants 100%. Its crew never drops below the hull's minimum crew.
// A Nomad Flagship or Nomad Fleet Member on the same ship converts nothing (NomadMemberHullmod).
public class NomadCentralisedHullmod extends BaseHullMod {

  public static final float CARGO_KEPT = 0.2f;
  public static final float CREW_KEPT = 0.2f;

  @Override
  public void applyEffectsBeforeShipCreation(HullSize hullSize, MutableShipStatsAPI stats,
      String id) {
    ShipHullSpecAPI spec = stats.getVariant() == null ? null : stats.getVariant().getHullSpec();
    stats.getCargoMod().modifyMult(id, CARGO_KEPT);
    stats.getMaxCrewMod().modifyMult(id,
        spec == null ? CREW_KEPT : crewKept(spec.getMinCrew(), spec.getMaxCrew()));
  }

  // The share of max crew the ship keeps: a fifth, or the hull's min crew over its max crew if
  // that is more, so the ship can always carry its minimum crew.
  public static float crewKept(float minCrew, float maxCrew) {
    if (!(maxCrew > 0f)) {
      return CREW_KEPT;
    }
    return Math.max(CREW_KEPT, Math.min(1f, Math.max(0f, minCrew) / maxCrew));
  }
}
