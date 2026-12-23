package nomad.campaign.econ.model;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public final class WorkDef {

  public static final String CAT_ECONOMY = "Economy";
  public static final String CAT_CAPACITY = "Capacity";
  public static final String CAT_FLEET = "Fleet";
  public static final String CAT_COMBAT = "Combat";
  public static final String CAT_EVENT = "Fortune";

  public static final List<String> CATEGORIES = Collections.unmodifiableList(Arrays.asList(
      CAT_ECONOMY, CAT_CAPACITY, CAT_FLEET, CAT_COMBAT, CAT_EVENT));

  public static final String SCOPE_FLEET = "fleet";
  public static final String SCOPE_FLOTILLA = "flotilla";

  public final String id;
  public final String name;
  public final String category;
  public final String scope;
  public final String illustration;
  public final String effect;
  public final String plugin;
  public final String sourceMod;
  public final boolean ownRow;

  private final WorkSize[] sizes;

  WorkDef(WorkSize first, String category, String scope, WorkSize[] sizes) {
    this.id = first.work;
    this.name = first.name;
    this.category = category;
    this.scope = scope;
    this.illustration = first.illustration;
    this.effect = first.effect;
    this.plugin = first.plugin;
    this.sourceMod = first.sourceMod;
    this.ownRow = first.ownRow;
    this.sizes = sizes;
  }

  public int maxSize() {
    return sizes.length;
  }

  public WorkSize size(int size) {
    return size < 1 || size > sizes.length ? null : sizes[size - 1];
  }

  public boolean isSized() {
    return sizes.length > 1;
  }

  public boolean isFleetScoped() {
    return SCOPE_FLEET.equals(scope);
  }

  // A unique Work (params unique:1) is only ever pre-installed: never built, upgraded or
  // scrapped by the player. Heart of the Fleet is one.
  public boolean isUnique() {
    return sizes.length > 0 && sizes[0].param(PARAM_UNIQUE, 0f) > 0f;
  }

  public static final String PARAM_UNIQUE = "unique";

  // A centralised industry: built only in a centralised ship's industry slots.
  public boolean isCentralIndustry() {
    return sizes.length > 0 && sizes[0].param(PARAM_CENTRAL, 0f) > 0f;
  }

  public static final String PARAM_CENTRAL = "central";

  // Built only on a centralised ship (params ship_only:1); the Flotilla's build list leaves it out.
  public boolean isShipOnly() {
    return sizes.length > 0 && sizes[0].param(PARAM_SHIP_ONLY, 0f) > 0f;
  }

  public static final String PARAM_SHIP_ONLY = "ship_only";

  public boolean isProduction() {
    for (WorkSize s : sizes) {
      if (!s.makes.isEmpty() || !s.uses.isEmpty()) {
        return true;
      }
    }
    return false;
  }
}
