package nomad.campaign.econ.model;

// How a tiered Work grows past size 1, and how a centralised industry scales with its ship's pops
// (#28). Each size adds the size 1 row's Space and staff again.
//  - On the Flotilla, what a Work makes, uses and costs grows in a straight line: size n is n
//    times size 1.
//  - On a centralised ship it grows `doubling` times per doubling of size (n^k, 2^k = doubling),
//    and it makes `bonus` more for being centralised, upkeep and inputs not included.
//  - A centralised industry has no size upgrade. The ship's pops set its size z: z1 from
//    industryPops[0], and so on. Its staff is the size 1 row's times industryStaff[z - 1], and
//    what it makes, uses and costs is `industryMult`^(z - 1) times z1.
public final class Growth {

  public final boolean central;
  public final float doubling;
  public final float bonus;
  public final float[] industryPops;
  public final float[] industryStaff;
  public final float industryMult;

  public Growth(boolean central, float doubling, float bonus, float[] industryPops,
      float[] industryStaff, float industryMult) {
    this.central = central;
    this.doubling = doubling;
    this.bonus = bonus;
    this.industryPops = industryPops == null ? new float[0] : industryPops.clone();
    this.industryStaff = industryStaff == null ? new float[0] : industryStaff.clone();
    this.industryMult = industryMult;
  }

  public static final float[] INDUSTRY_POPS = {500f, 1000f, 2500f, 5000f, 10000f, 25000f, 50000f};
  public static final float[] INDUSTRY_STAFF = {1f, 2.5f, 5f, 8f, 12.5f, 20f, 31f};

  public static final Growth FLOTILLA =
      new Growth(false, 2.1f, 0.10f, INDUSTRY_POPS, INDUSTRY_STAFF, 2f);
  public static final Growth CENTRAL =
      new Growth(true, 2.1f, 0.10f, INDUSTRY_POPS, INDUSTRY_STAFF, 2f);

  public Growth asCentral() {
    return new Growth(true, doubling, bonus, industryPops, industryStaff, industryMult);
  }

  // Output, inputs and upkeep at size n, as multiples of size 1: {out, in, upkeep}.
  public float[] workMults(int n) {
    float size = Math.max(1, n);
    if (!central) {
      return new float[] {size, size, size};
    }
    float k = (float) (Math.log(Math.max(1.0001f, doubling)) / Math.log(2.0));
    float f = (float) Math.pow(size, k);
    return new float[] {(1f + bonus) * f, f, f};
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

  public float industryMult(int z) {
    return (float) Math.pow(Math.max(1f, industryMult), Math.max(0, z - 1));
  }

  public float industryStaff(int z) {
    int i = Math.max(1, Math.min(z, industrySizes())) - 1;
    return industrySizes() == 0 ? 1f : industryStaff[i];
  }

  // The ship's pops the next industry size starts at, or NaN at the top size.
  public float industryPopsFor(int z) {
    return z >= 1 && z <= industrySizes() ? industryPops[z - 1] : Float.NaN;
  }
}
