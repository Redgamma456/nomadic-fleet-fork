package nomad.campaign;

import java.util.List;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.FleetDataAPI;
import com.fs.starfarer.api.combat.MutableShipStatsAPI;
import com.fs.starfarer.api.combat.MutableStat;
import com.fs.starfarer.api.combat.ShipHullSpecAPI;
import com.fs.starfarer.api.combat.ShipVariantAPI;
import com.fs.starfarer.api.combat.StatBonus;
import com.fs.starfarer.api.fleet.FleetMemberAPI;
import com.fs.starfarer.api.util.Misc;

import nomad.campaign.econ.NomadCapacity;

public class NomadCapacityUtil {

  private static final float EPS = 1e-4f;

  // A centralised ship's cargo and crew go to its own colony, never to the Flotilla.
  public static boolean isCentralised(ShipVariantAPI variant) {
    return variant != null && variant.hasHullMod(NomadManager.CENTRALISED_HULLMOD_ID);
  }

  // A supercapital's Space and Housing, fixed for its hull (nomad_supercapitals in settings.json)
  // and apart from its cargo and crew quarters. Null for every other ship. "repaired": a wreck
  // that was repaired once counts as its plain hull from then on.
  public static NomadCapacity.Capacity supercapital(ShipVariantAPI variant, boolean repaired) {
    JSONArray row = supercapitalRow(variant, repaired);
    return row == null ? null
        : new NomadCapacity.Capacity((float) row.optDouble(0), (float) row.optDouble(1));
  }

  // Every other ship with a colony has one.
  public static int industrySlots(ShipVariantAPI variant, boolean repaired) {
    JSONArray row = supercapitalRow(variant, repaired);
    return row == null ? 1 : row.optInt(2, 1);
  }

  public static boolean isSupercapital(ShipVariantAPI variant) {
    return supercapitalRow(variant, false) != null;
  }

  // A hull whose row is another while it has d-mods, and which has them now.
  static boolean isWreck(ShipVariantAPI variant) {
    return startsAsWreck(variant) && variant.getHullSpec().isDefaultDHull();
  }

  static boolean startsAsWreck(ShipVariantAPI variant) {
    JSONObject all = supercapitals();
    return all != null && all.has(Misc.getDHullId(variant.getHullSpec()));
  }

  // A hull with d-mods has its own id. Without a row for that, its base hull's counts.
  private static JSONArray supercapitalRow(ShipVariantAPI variant, boolean repaired) {
    ShipHullSpecAPI spec = variant == null ? null : variant.getHullSpec();
    JSONObject all = spec == null ? null : supercapitals();
    if (all == null) {
      return null;
    }
    JSONArray row = repaired ? null : all.optJSONArray(spec.getHullId());
    return row == null ? all.optJSONArray(spec.getBaseHullId()) : row;
  }

  private static JSONObject supercapitals() {
    try {
      return Global.getSettings().getJSONObject("nomad_supercapitals");
    } catch (JSONException e) {
      return null;
    }
  }

  // A centralised ship or a supercapital: its Nomad hullmod converts nothing for the Flotilla.
  public static boolean hasOwnColony(ShipVariantAPI variant) {
    return isCentralised(variant) || isSupercapital(variant);
  }

  private static String nomadModId(ShipVariantAPI variant) {
    for (String id : NomadManager.ALL_HULLMOD_IDS) {
      if (variant.hasHullMod(id)) {
        return id;
      }
    }
    return null;
  }

  public static NomadCapacity.Capacity forShip(MutableShipStatsAPI stats, ShipVariantAPI variant,
      float cargoPct, float quartersPct) {
    if (variant == null || variant.getHullSpec() == null) {
      return new NomadCapacity.Capacity(0f, 0f);
    }
    float[] fitted = NomadDedication.of(stats, variant);
    return delta(stats, variant.getHullSpec(), cargoPct, quartersPct, fitted,
        fitted == null ? null : nomadModId(variant));
  }

  public static NomadCapacity.Capacity fittedCapacity(MutableShipStatsAPI stats, ShipVariantAPI variant) {
    if (variant == null || variant.getHullSpec() == null) {
      return new NomadCapacity.Capacity(0f, 0f);
    }
    ShipHullSpecAPI spec = variant.getHullSpec();
    if (stats == null) {
      return new NomadCapacity.Capacity(spec.getCargo(), spec.getMaxCrew());
    }
    float[] fitted = NomadDedication.of(stats, variant);
    String ourId = fitted == null ? null : nomadModId(variant);
    float cargo = asOtherwiseFitted(stats.getCargoMod(), spec.getCargo(), ourId,
        fitted == null ? 1f : NomadCapacity.cargoMult(fitted[0]));
    float crew = asOtherwiseFitted(stats.getMaxCrewMod(), spec.getMaxCrew(), ourId,
        fitted == null ? 1f : NomadCapacity.crewMult(fitted[1], spec.getMinCrew(), spec.getMaxCrew()));
    return new NomadCapacity.Capacity(cargo, crew);
  }

  public static float skeletonCrew(MutableShipStatsAPI stats, ShipVariantAPI variant) {
    if (variant == null || variant.getHullSpec() == null || variant.getHullSpec().getMaxCrew() <= 0f) {
      return 0f;
    }
    ShipHullSpecAPI spec = variant.getHullSpec();
    float ratio = Math.max(0f, Math.min(1f, spec.getMinCrew() / spec.getMaxCrew()));
    return fittedCapacity(stats, variant).berths * ratio;
  }

  public static NomadCapacity.Capacity forFleetData(FleetDataAPI data) {
    return forMembers(data == null ? null : data.getMembersListCopy());
  }

  public static NomadCapacity.Capacity forMembers(List<FleetMemberAPI> members) {
    float space = 0f;
    float berths = 0f;
    if (members != null) {
      for (FleetMemberAPI m : members) {
        NomadCapacity.Capacity c = shipCapacity(m);
        if (c == null) {
          continue;
        }
        // Works the ship carries hold part of the Space it gives the Flotilla.
        space += Math.max(0f, c.space - NomadColonies.carriedSpace(m.getId()));
        berths += c.berths;
      }
    }
    return new NomadCapacity.Capacity(space, berths);
  }

  // The Flotilla Space the Works ships carry hold among these members (never more than a ship
  // gives).
  public static float carriedHeld(List<FleetMemberAPI> members) {
    float held = 0f;
    if (members != null) {
      for (FleetMemberAPI m : members) {
        NomadCapacity.Capacity c = shipCapacity(m);
        if (c != null) {
          held += Math.min(c.space, NomadColonies.carriedSpace(m.getId()));
        }
      }
    }
    return held;
  }

  // What a ship without a colony of its own gives the Flotilla through its Nomad hullmod; null if
  // it gives nothing.
  private static NomadCapacity.Capacity shipCapacity(FleetMemberAPI m) {
    if (m == null || m.getVariant() == null) {
      return null;
    }
    ShipVariantAPI variant = m.getVariant();
    if (hasOwnColony(variant)) {
      return null;
    }
    float[] pair = NomadDedication.of(m, variant);
    String ourId = pair == null ? null : nomadModId(variant);
    ShipHullSpecAPI spec = variant.getHullSpec();
    if (pair == null || ourId == null || spec == null) {
      return null;
    }
    return delta(m.getStats(), spec, pair[0], pair[1], pair, ourId);
  }

  public static NomadCapacity.Capacity forFlotilla(nomad.data.NomadFleetData data,
      CampaignFleetAPI fleet) {
    if (data != null && data.isCapacityFrozen()) {
      return new NomadCapacity.Capacity(data.getFrozenSpace(), data.getFrozenBerths());
    }
    return fleet == null ? new NomadCapacity.Capacity(0f, 0f) : forFleetData(fleet.getFleetData());
  }

  public static float suppliesPerMonth(FleetDataAPI data) {
    return data == null ? 0f : suppliesPerMonth(data.getMembersListCopy());
  }

  public static float suppliesPerMonth(java.util.List<FleetMemberAPI> members) {
    float sup = 0f;
    if (members != null) {
      for (FleetMemberAPI m : members) {
        if (m != null && m.getStats() != null && m.getStats().getSuppliesPerMonth() != null) {
          sup += m.getStats().getSuppliesPerMonth().getModifiedValue();
        }
      }
    }
    return sup;
  }

  private static NomadCapacity.Capacity delta(MutableShipStatsAPI stats, ShipHullSpecAPI spec,
      float cargoPct, float quartersPct, float[] fittedPair, String fittedId) {
    if (stats == null) {
      return NomadCapacity.shipDelta(new NomadCapacity.ShipStats(
          spec.getCargo(), spec.getMinCrew(), spec.getMaxCrew(), cargoPct, quartersPct));
    }
    String outId = fittedPair == null ? null : fittedId;
    float cargoOthers = asOtherwiseFitted(stats.getCargoMod(), spec.getCargo(), outId,
        fittedPair == null ? 1f : NomadCapacity.cargoMult(fittedPair[0]));
    float removedCargo = cargoOthers * (1f - NomadCapacity.cargoMult(cargoPct));

    float crewOthers = asOtherwiseFitted(stats.getMaxCrewMod(), spec.getMaxCrew(), outId,
        fittedPair == null ? 1f
            : NomadCapacity.crewMult(fittedPair[1], spec.getMinCrew(), spec.getMaxCrew()));
    float removedBerths = crewOthers
        * (1f - NomadCapacity.crewMult(quartersPct, spec.getMinCrew(), spec.getMaxCrew()));
    return new NomadCapacity.Capacity(Math.max(0f, removedCargo), Math.max(0f, removedBerths));
  }

  private static float asOtherwiseFitted(StatBonus b, float base, String ourId, float ourMult) {
    if (b == null) {
      return 0f;
    }
    String carriedId = null;
    MutableStat.StatMod carried = null;
    for (String id : NomadManager.ALL_HULLMOD_IDS) {
      MutableStat.StatMod mod = b.getMultBonus(id);
      if (mod != null) {
        carriedId = id;
        carried = mod;
        break;
      }
    }
    if (carried == null) {
      return b.computeEffective(base);
    }
    float mult = carried.getValue();
    if (mult > EPS) {
      return b.computeEffective(base) / mult;
    }
    b.unmodifyMult(carriedId);
    try {
      return b.computeEffective(base);
    } finally {
      b.modifyMult(carriedId, mult);
    }
  }
}
