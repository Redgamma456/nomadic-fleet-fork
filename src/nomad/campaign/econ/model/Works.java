package nomad.campaign.econ.model;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public final class Works {

  private Works() {
  }

  public static final String MOD_ID = "nomadic_fleet_fork";

  public static final String ALGAE_TANKS = "algae_tanks";
  public static final String HYDROPONIC_FARM = "hydroponic_farm";
  public static final String SUPPLIES_FACTORY = "supplies_factory";
  public static final String FUEL_PLANT = "fuel_plant";
  public static final String REFINERY = "refinery";
  public static final String MINING_RIG = "mining_rig";
  public static final String FOUNDRY = "foundry";
  public static final String BROKERAGE = "brokerage";
  public static final String DRUG_LAB = "drug_lab";
  public static final String ORGAN_HARVESTER = "organ_harvester";
  public static final String MARINE_BARRACKS = "marine_barracks";
  public static final String CLONING_VATS = "cloning_vats";
  public static final String LOBSTER_FARM = "lobster_farm";

  public static final String SURVEY_OFFICE = "survey_office";
  public static final String STEALTH_CONTROL_ROOM = "stealth_control_room";
  public static final String SENSOR_STATION = "sensor_station";
  public static final String SLIPSTREAM_CHART_ROOM = "slipstream_chart_room";
  public static final String REPAIR_YARD = "repair_yard";
  public static final String RAID_TRAINING_GROUND = "raid_training_ground";
  public static final String FAMILY_CABINS = "family_cabins";
  public static final String GUILD_HALL = "guild_hall";
  public static final String DAMAGE_CONTROL_ROOM = "damage_control_room";
  public static final String GUNNERY_RANGE = "gunnery_range";

  public static final String DORMITORY = "dormitory";
  public static final String OFFICER_ACADEMY = "officer_academy";
  public static final String HOSPITAL = "hospital";
  public static final String WATCH_STATIONS = "watch_stations";
  public static final String TINKERING_FACILITIES = "tinkering_facilities";
  public static final String STORM_SHIELDING_WORKSHOP = "storm_shielding_workshop";
  public static final String PASSENGER_TERMINAL = "passenger_terminal";
  public static final String PURCHASING_OFFICE = "purchasing_office";
  public static final String TUG_BAY = "tug_bay";
  public static final String PANOPTICON = "panopticon";
  public static final String RESTORATION_BAY = "restoration_bay";
  public static final String DOMAIN_PARTS_WORKSHOP = "domain_parts_workshop";
  public static final String GATE_FREIGHT_OFFICE = "gate_freight_office";
  public static final String PATROL_SUPPLY_DEPOT = "patrol_supply_depot";
  public static final String SCHOOL = "school";
  public static final String CARGO_SHUTTLE_BAY = "cargo_shuttle_bay";
  public static final String INSURANCE_OFFICE = "insurance_office";
  public static final String WELDING_SHOP = "welding_shop";
  public static final String SHOPS = "shops";
  public static final String THEATER = "theater";
  public static final String LUXURY_QUARTERS = "luxury_quarters";

  // Research for Ashes of the Domain (#60), and the one colony item it takes.
  public static final String RESEARCH_LAB = "research_lab";
  public static final String HYPERDIMENSIONAL_PROCESSOR = "omega_processor";

  // The Hearth's unique Work, only ever pre-installed on it (centralised ships).
  public static final String HEART_OF_THE_FLEET = "heart_of_the_fleet";
  // Centralised industries with code of their own (#53).
  public static final String MINING_INDUSTRY = "mining_rig_industry";

  // The Works that make what the deposits around the fleet give.
  public static boolean mines(String workId) {
    return MINING_RIG.equals(workId) || MINING_INDUSTRY.equals(workId);
  }

  public static final String GRAND_EXCHANGE = "grand_exchange_industry";
  public static final String DRYDOCK = "drydock_industry";
  public static final String SURVEY_COMMAND = "survey_command_industry";
  public static final String MARINE_GARRISON = "marine_garrison_industry";

  // The Works that make points for the autoforge's queue.
  public static boolean forges(String workId) {
    return FOUNDRY.equals(workId) || DRYDOCK.equals(workId);
  }

  // The Works that train marines toward the fleet's one marine target.
  public static boolean trainsMarines(String workId) {
    return MARINE_BARRACKS.equals(workId) || MARINE_GARRISON.equals(workId);
  }

  public static boolean makesFuel(String workId) {
    return FUEL_PLANT.equals(workId) || FUEL_REFINERY.equals(workId)
        || FUEL_PLANT_INDUSTRY.equals(workId) || FUEL_REFINERY_INDUSTRY.equals(workId);
  }

  public static final String FUEL_REFINERY = "fuel_refinery";
  public static final String FUEL_PLANT_INDUSTRY = "fuel_plant_industry";
  public static final String FUEL_REFINERY_INDUSTRY = "fuel_refinery_industry";

  // Retired by the commodities rework (#22): its rows are gone; kept so the migration can find
  // and refund offices in old saves.
  public static final String INTERSHIP_LOGISTICS_OFFICE = "intership_logistics_office";

  public static final List<String> PRODUCTION = Collections.unmodifiableList(Arrays.asList(
      HYDROPONIC_FARM, SUPPLIES_FACTORY, FUEL_PLANT, REFINERY,
      MINING_RIG, FOUNDRY, BROKERAGE, DRUG_LAB, ORGAN_HARVESTER,
      CLONING_VATS, MARINE_BARRACKS, LOBSTER_FARM));

  public static final List<String> SIZED_SUPPORT = Collections.unmodifiableList(Arrays.asList(
      SURVEY_OFFICE, STEALTH_CONTROL_ROOM, SENSOR_STATION, SLIPSTREAM_CHART_ROOM, REPAIR_YARD,
      RAID_TRAINING_GROUND, FAMILY_CABINS, GUILD_HALL, DAMAGE_CONTROL_ROOM, GUNNERY_RANGE));

  public static final List<String> SINGLE_SUPPORT = Collections.unmodifiableList(Arrays.asList(
      DORMITORY, OFFICER_ACADEMY, HOSPITAL, WATCH_STATIONS, TINKERING_FACILITIES,
      STORM_SHIELDING_WORKSHOP, PASSENGER_TERMINAL, PURCHASING_OFFICE, TUG_BAY, PANOPTICON, RESTORATION_BAY,
      DOMAIN_PARTS_WORKSHOP, GATE_FREIGHT_OFFICE, PATROL_SUPPLY_DEPOT, SCHOOL, CARGO_SHUTTLE_BAY, INSURANCE_OFFICE,
      WELDING_SHOP, SHOPS, THEATER, LUXURY_QUARTERS));

  public static final List<String> AMENITIES = Collections.unmodifiableList(Arrays.asList(
      SHOPS, THEATER, LUXURY_QUARTERS));

  public static final List<String> ALL = Collections.unmodifiableList(Arrays.asList(
      HYDROPONIC_FARM, SUPPLIES_FACTORY, FUEL_PLANT, REFINERY,
      MINING_RIG, FOUNDRY, BROKERAGE, DRUG_LAB, ORGAN_HARVESTER,
      CLONING_VATS, MARINE_BARRACKS, LOBSTER_FARM,
      SURVEY_OFFICE, STEALTH_CONTROL_ROOM, SENSOR_STATION, SLIPSTREAM_CHART_ROOM, REPAIR_YARD,
      RAID_TRAINING_GROUND, FAMILY_CABINS, GUILD_HALL, DAMAGE_CONTROL_ROOM, GUNNERY_RANGE,
      DORMITORY, OFFICER_ACADEMY, HOSPITAL, WATCH_STATIONS, TINKERING_FACILITIES,
      STORM_SHIELDING_WORKSHOP, PASSENGER_TERMINAL, PURCHASING_OFFICE, TUG_BAY, PANOPTICON, RESTORATION_BAY,
      DOMAIN_PARTS_WORKSHOP, GATE_FREIGHT_OFFICE, PATROL_SUPPLY_DEPOT, SCHOOL, CARGO_SHUTTLE_BAY, INSURANCE_OFFICE,
      WELDING_SHOP, SHOPS, THEATER, LUXURY_QUARTERS));

  public static final String BASIC_NEEDS = "basic_needs";

  public static final String POINTS = "points";
  public static final String CREDITS = "credits";
  public static final String MARINES = "marines";

  public static final String RESIDENTS = "residents";

  public static final String PARTS = "parts";

  public static final String PARAM_SALE_UNITS = "sale_units";
  // The Grand Exchange: credits a month for each point of colony size in the system, and what its
  // core and item add to the part of base price its sales fetch (#63).
  public static final String PARAM_TRADE_CREDITS = "trade_credits";
  public static final String PARAM_SALE_PRICE = "sale_price";
  // Credits a month on top of what a line makes, the same at every size, point and efficiency:
  // the Heart of the Fleet's, for the pay of its first colonists (#68).
  public static final String PARAM_FLAT_CREDITS = "flat_credits";
  public static final String PARAM_EFFICIENCY = "efficiency";
  // A floor on global efficiency for this Work alone: its output and input draw never fall
  // below it, whatever the upkeep tier.
  public static final String PARAM_MIN_EFFICIENCY = "min_efficiency";
  // Credits a Work costs each month while built and not mothballed.
  public static final String PARAM_UPKEEP_CREDITS = "upkeep_credits";
  public static final String PARAM_BERTHS = "berths";
  public static final String PARAM_GROWTH_PER_YEAR = "growth_per_year";
}
