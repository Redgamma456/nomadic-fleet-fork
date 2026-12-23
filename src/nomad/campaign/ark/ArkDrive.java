package nomad.campaign.ark;

import java.util.Arrays;

import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.characters.AbilityPlugin;
import com.fs.starfarer.api.combat.ShipHullSpecAPI;
import com.fs.starfarer.api.fleet.FleetMemberAPI;

// The ark's travel modes: what each does to its burn level and fuel use.
public final class ArkDrive {

  public static final String INJECTORS_ID = "nomad_ark_turboinjectors";
  public static final String TUGS_ID = "nomad_ark_fleet_tugs";
  public static final String OPTIMISER_ID = "nomad_ark_fuel_optimiser";
  public static final String DRIVE_FIELD_ID = "augmentedengines";
  public static final String TURBO_ABILITY = "nomad_ark_turbo";
  public static final String LOWBURN_ABILITY = "nomad_ark_lowburn";

  // Fuel use per light-year, on an ark that uses BASE_FUEL by itself. A smaller or larger ark's
  // figures go by its own fuel use.
  public static final float BASE_FUEL = 40f;
  public static final float DRIVE_FIELD_FUEL = 10f;
  public static final float TURBO_FUEL = 200f;
  public static final float TURBO_DRIVE_FIELD_FUEL = 50f;
  public static final float OPTIMISED_FUEL = 80f;
  public static final float OPTIMISED_DRIVE_FIELD_FUEL = 20f;
  public static final float LOWBURN_FUEL = 10f;
  public static final float LOWBURN_FUEL_PER_BURN = 1f;

  public static final float LOWBURN_BASE = 1f;
  // Per day inside a star system, where the engine itself uses no fuel.
  public static final float TURBO_SYSTEM_FUEL = 50f;
  public static final float TURBO_MANEUVER_MULT = 0.5f;

  public enum Mode {
    NORMAL, TURBO, LOWBURN
  }

  private ArkDrive() {
  }

  public static Mode mode(CampaignFleetAPI fleet) {
    if (active(fleet, TURBO_ABILITY)) {
      return Mode.TURBO;
    }
    return active(fleet, LOWBURN_ABILITY) ? Mode.LOWBURN : Mode.NORMAL;
  }

  private static boolean active(CampaignFleetAPI fleet, String abilityId) {
    AbilityPlugin ability = fleet == null ? null : fleet.getAbility(abilityId);
    return ability != null && ability.isActive();
  }

  public static boolean hasArk(CampaignFleetAPI fleet) {
    return ark(fleet) != null;
  }

  private static FleetMemberAPI ark(CampaignFleetAPI fleet) {
    if (fleet == null) {
      return null;
    }
    for (FleetMemberAPI m : fleet.getFleetData().getMembersListCopy()) {
      if (m.getVariant().hasHullMod(INJECTORS_ID)) {
        return m;
      }
    }
    return null;
  }

  // What the fuel figures above are multiplied by for the fleet's ark.
  public static float fuelScale(CampaignFleetAPI fleet) {
    FleetMemberAPI ark = ark(fleet);
    return ark == null ? 1f : fuelScale(ark.getHullSpec());
  }

  public static float fuelScale(ShipHullSpecAPI hull) {
    return hull.getFuelPerLY() / BASE_FUEL;
  }

  // The change to the ark's own burn level and fuel use. "natural" is its burn level without this
  // change, "cables" the part of it that comes from the game's own tow cables, "tugBurns" the burn
  // levels of the tugs that can pull it.
  public static ArkBoost.Change change(Mode mode, float baseBurn, float natural, int cables,
      float[] tugBurns, float baseFuel, boolean driveField, boolean optimiser) {
    float scale = baseFuel / BASE_FUEL;
    float fuelNow = scale * (BASE_FUEL + (driveField ? DRIVE_FIELD_FUEL : 0f));
    switch (mode) {
      case TURBO:
        float turbo = optimiser
            ? OPTIMISED_FUEL + (driveField ? OPTIMISED_DRIVE_FIELD_FUEL : 0f)
            : TURBO_FUEL + (driveField ? TURBO_DRIVE_FIELD_FUEL : 0f);
        return new ArkBoost.Change(baseBurn, scale * turbo - fuelNow);
      case LOWBURN:
        float burn = pulled(Math.max(1f, natural - cables - baseBurn + LOWBURN_BASE), tugBurns);
        float fuel = LOWBURN_FUEL + LOWBURN_FUEL_PER_BURN * (burn - LOWBURN_BASE);
        return new ArkBoost.Change(burn - natural, scale * fuel - fuelNow);
      default:
        return new ArkBoost.Change(0f, 0f);
    }
  }

  // Every tug adds one burn level, up to its own. The slowest pull first, so none is wasted.
  static float pulled(float burn, float[] tugBurns) {
    float[] sorted = tugBurns.clone();
    Arrays.sort(sorted);
    for (float tug : sorted) {
      if (burn + 1f <= tug) {
        burn += 1f;
      }
    }
    return burn;
  }
}
