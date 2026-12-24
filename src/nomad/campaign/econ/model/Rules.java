package nomad.campaign.econ.model;

import java.util.LinkedHashMap;
import java.util.Map;

import nomad.campaign.econ.Commod;
import nomad.campaign.econ.EconConstants;
import nomad.campaign.econ.SurvivalRules;

public final class Rules {

  public float upkeepFoodPopsPerUnit;
  public float upkeepDomesticPopsPerUnit;
  public float upkeepLuxuryPopsPerUnit;
  public float upkeepFoodShortEfficiency;
  public float upkeepDomesticBonus;
  public float upkeepLuxuryBonus;
  public float upkeepGrowthPerYear;
  public float payPerColonist;
  public float payPerWorker;

  public float needsTierRelief;
  public float needsReliefCap;
  public float needsItemTiers;
  public float needsRequirementFloor;

  public float storeSpacePerUnit;
  public float fullereneSpoolSpace;

  public float remotePoints;
  public float remoteAsteroidTier;
  public float remoteOnDays;

  public float survivalFuelInputStep;

  public float survivalFuelInputMult = 1f;
  public float survivalFoundryPointsMult = 1f;

  public float productionMult;
  public float foundryMult;

  public float brokerageBonusShare;

  public float supportLimitBase;
  public float supportLimitFirstAt;

  public float prereqResidentsSlack;

  private Rules() {
  }

  public static Rules build(EconConstants.FloatSource src) {
    Rules k = new Rules();
    k.upkeepFoodPopsPerUnit = src.get("nomad_upkeep_food_pops_per_unit", 100f);
    k.upkeepDomesticPopsPerUnit = src.get("nomad_upkeep_domestic_pops_per_unit", 200f);
    k.upkeepLuxuryPopsPerUnit = src.get("nomad_upkeep_luxury_pops_per_unit", 500f);
    k.upkeepFoodShortEfficiency = src.get("nomad_upkeep_food_short_efficiency", 0.20f);
    k.upkeepDomesticBonus = src.get("nomad_upkeep_domestic_bonus", 0.22f);
    k.upkeepLuxuryBonus = src.get("nomad_upkeep_luxury_bonus", 0.22f);
    k.upkeepGrowthPerYear = src.get("nomad_upkeep_growth_per_year", 0.02f);
    k.payPerColonist = src.get("nomad_pay_per_colonist", 10f);
    k.payPerWorker = src.get("nomad_pay_per_worker", 20f);
    k.needsTierRelief = src.get("nomad_bn_tier_relief", 0.01f);
    k.needsReliefCap = src.get("nomad_bn_tier_relief_cap", 0.40f);
    k.needsItemTiers = src.get("nomad_bn_item_tiers", 1f);
    k.needsRequirementFloor = src.get("nomad_bn_requirement_floor", 0.25f);

    k.survivalFuelInputStep = src.get("nomad_survival_fuel_plant_input_step", 1.1628f);
    k.productionMult = src.get("nomad_yield_mult_override", 1.0f);
    k.foundryMult = src.get("nomad_autoforge_yield_mult_override", 1.0f);

    k.storeSpacePerUnit = src.get("nomad_store_space_per_unit", 1.0f);
    k.fullereneSpoolSpace = src.get("nomad_item_fullerene_spool_space", 0.05f);

    k.remotePoints = src.get("nomad_mining_remote_points", -2f);
    k.remoteAsteroidTier = src.get("nomad_mining_remote_asteroid_tier", 0.5f);
    k.remoteOnDays = src.get("nomad_mining_remote_on_days", 10f);

    k.brokerageBonusShare = src.get("nomad_brokerage_bonus_share", 0.5f);

    k.supportLimitBase = src.get("nomad_support_limit_base", 3f);
    k.supportLimitFirstAt = src.get("nomad_support_limit_first_at", 200f);
    k.prereqResidentsSlack = src.get("nomad_prereq_residents_slack", 0.05f);
    return k;
  }

  public Map<String, Float> flatten() {
    Map<String, Float> m = new LinkedHashMap<String, Float>();
    m.put("nomad_upkeep_food_pops_per_unit", upkeepFoodPopsPerUnit);
    m.put("nomad_upkeep_domestic_pops_per_unit", upkeepDomesticPopsPerUnit);
    m.put("nomad_upkeep_luxury_pops_per_unit", upkeepLuxuryPopsPerUnit);
    m.put("nomad_upkeep_food_short_efficiency", upkeepFoodShortEfficiency);
    m.put("nomad_upkeep_domestic_bonus", upkeepDomesticBonus);
    m.put("nomad_upkeep_luxury_bonus", upkeepLuxuryBonus);
    m.put("nomad_upkeep_growth_per_year", upkeepGrowthPerYear);
    m.put("nomad_pay_per_colonist", payPerColonist);
    m.put("nomad_pay_per_worker", payPerWorker);
    m.put("nomad_bn_tier_relief", needsTierRelief);
    m.put("nomad_bn_tier_relief_cap", needsReliefCap);
    m.put("nomad_bn_item_tiers", needsItemTiers);
    m.put("nomad_bn_requirement_floor", needsRequirementFloor);
    m.put("nomad_survival_fuel_plant_input_step", survivalFuelInputStep);
    m.put("nomad_yield_mult_override", productionMult);
    m.put("nomad_autoforge_yield_mult_override", foundryMult);
    m.put("nomad_store_space_per_unit", storeSpacePerUnit);
    m.put("nomad_item_fullerene_spool_space", fullereneSpoolSpace);
    m.put("nomad_mining_remote_points", remotePoints);
    m.put("nomad_mining_remote_asteroid_tier", remoteAsteroidTier);
    m.put("nomad_mining_remote_on_days", remoteOnDays);
    m.put("nomad_brokerage_bonus_share", brokerageBonusShare);
    m.put("nomad_support_limit_base", supportLimitBase);
    m.put("nomad_support_limit_first_at", supportLimitFirstAt);
    m.put("nomad_prereq_residents_slack", prereqResidentsSlack);
    return m;
  }

  public float upkeepPopsPerUnit(String good) {
    if (Commod.FOOD.equals(good)) {
      return upkeepFoodPopsPerUnit;
    }
    if (Commod.DOMESTIC_GOODS.equals(good)) {
      return upkeepDomesticPopsPerUnit;
    }
    if (Commod.LUXURY_GOODS.equals(good)) {
      return upkeepLuxuryPopsPerUnit;
    }
    return 0f;
  }

  public void applyPlayerSettings(float productionMult, float foundryMult,
      float normalGrowthPerYear) {
    this.productionMult = productionMult;
    this.foundryMult = foundryMult;
    if (normalGrowthPerYear >= 0f) {
      this.upkeepGrowthPerYear = normalGrowthPerYear;
    }
  }

  public void applySurvival(SurvivalRules rules, boolean adjust) {
    if (rules == null || !adjust) {
      return;
    }
    survivalFuelInputMult = survivalFuelInputMult(survivalFuelInputStep,
        rules.priceMult(Commod.FUEL), rules.priceMult(Commod.VOLATILES));
    if (rules.customProductionMult > 0f) {
      survivalFoundryPointsMult = rules.customProductionMult;
    }
  }

  public static float survivalFuelInputMult(float step, float fuelPriceMult,
      float volatilesPriceMult) {
    if (volatilesPriceMult <= 0f) {
      return 1f;
    }
    return Math.max(0f, (1f + step * (fuelPriceMult - 1f)) / volatilesPriceMult);
  }
}
