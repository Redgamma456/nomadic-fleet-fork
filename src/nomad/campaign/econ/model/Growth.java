package nomad.campaign.econ.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

// How a Work grows past its size 1 row (#28, #54), and what a point is worth where it stands.
//  - A Work's Space and staff are its row's times its size.
//  - A centralised industry has no size upgrade: the ship's pops set its size z, 1 from
//    industryPops[0] and so on, and its staff is the row's times industryStaff[z - 1].
//  - A row in points (Points) makes size + its number; the rest of this says what for: the pops
//    and the fleet-wide items of the ship or the Flotilla it stands on. A row without points,
//    from an add-on, still makes its amounts times its size.
public final class Growth {

  public final boolean central;
  public final float[] industryPops;
  public final float[] industryStaff;
  public final Points points;
  public final float ramp;
  public final float foodRamp;
  public final List<String> fleetItems;

  public Growth(float[] industryPops, float[] industryStaff, Points points) {
    this(false, industryPops, industryStaff, points, 1f, 1f, null);
  }

  private Growth(boolean central, float[] industryPops, float[] industryStaff, Points points,
      float ramp, float foodRamp, List<String> fleetItems) {
    this.central = central;
    this.industryPops = industryPops == null ? new float[0] : industryPops.clone();
    this.industryStaff = industryStaff == null ? new float[0] : industryStaff.clone();
    this.points = points == null ? Points.NONE : points;
    this.ramp = ramp;
    this.foodRamp = foodRamp;
    this.fleetItems = fleetItems == null || fleetItems.isEmpty() ? Collections.<String>emptyList()
        : Collections.unmodifiableList(new ArrayList<String>(fleetItems));
  }

  public static final float[] INDUSTRY_POPS = {500f, 1000f, 2500f, 5000f, 10000f, 25000f, 50000f};
  public static final float[] INDUSTRY_STAFF = {1f, 2.5f, 5f, 8f, 12.5f, 20f, 31f};

  public static final Growth FLOTILLA = new Growth(INDUSTRY_POPS, INDUSTRY_STAFF, Points.NONE);

  // The same growth where a ship or the Flotilla has these pops and these fleet-wide items.
  public Growth at(boolean onShip, float pops, List<String> items) {
    return new Growth(onShip, industryPops, industryStaff, points, points.ramp(pops),
        points.foodRamp(pops), items);
  }

  // The same growth for an industry of this size: a larger one than the ship has comes with the
  // pops it needs, so that is what its points are worth.
  Growth ofIndustry(int z) {
    float pops = industryPopsFor(z);
    float then = Float.isNaN(pops) ? ramp : Math.max(ramp, points.ramp(pops));
    float food = Float.isNaN(pops) ? foodRamp : Math.max(foodRamp, points.foodRamp(pops));
    return then == ramp && food == foodRamp ? this
        : new Growth(central, industryPops, industryStaff, points, then, food, fleetItems);
  }

  boolean same(Growth g) {
    return g != null && central == g.central && ramp == g.ramp
        && foodRamp == g.foodRamp && points == g.points
        && fleetItems.equals(g.fleetItems);
  }

  public int industrySizes() {
    return Math.min(industryPops.length, industryStaff.length);
  }

  // The industry size for a ship with these pops: 0 below the first threshold.
  public int industrySize(float pops) {
    int z = 0;
    for (int i = 0; i < industrySizes(); i++) {
      if (pops + 1e-3f >= industryPops[i]) {
        z = i + 1;
      }
    }
    return z;
  }

  public float industryStaff(int z) {
    int i = Math.max(1, Math.min(z, industrySizes())) - 1;
    return industrySizes() == 0 ? 1f : industryStaff[i];
  }

  // The ship's pops an industry size starts at, or NaN outside the sizes.
  public float industryPopsFor(int z) {
    return z >= 1 && z <= industrySizes() ? industryPops[z - 1] : Float.NaN;
  }
}
