package nomad.campaign.econ.model;

public final class StoreFlags {

  private StoreFlags() {
  }

  public static final int IN = 1;
  public static final int OUT = 2;
  public static final int SELL = 4;
  public static final int SELL_CARGO = 8;
  public static final int DISTRIBUTE = 16;
  // Keep in cargo: tops cargo up to the good's Keep amount. Never on together with OUT.
  public static final int KEEP = 32;

  public static final int DEFAULT = IN | OUT | DISTRIBUTE;

  public static boolean has(int flags, int flag) {
    return (flags & flag) != 0;
  }

  public static int with(int flags, int flag, boolean on) {
    return on ? flags | flag : flags & ~flag;
  }

  public static int of(Integer saved) {
    return saved == null ? DEFAULT : saved.intValue();
  }

  // The cargo choice: what the stockpile sends to cargo. OUT is Output to cargo, KEEP is Keep in
  // cargo, neither is Don't send. Take from cargo (IN) is its own order.
  public enum Cargo {
    NONE,
    KEEP,
    OUTPUT
  }

  public static Cargo cargo(int flags) {
    if (has(flags, OUT)) {
      return Cargo.OUTPUT;
    }
    return has(flags, KEEP) ? Cargo.KEEP : Cargo.NONE;
  }

  public static int withCargo(int flags, Cargo choice) {
    int out = flags & ~(OUT | KEEP);
    if (choice == Cargo.OUTPUT) {
      out |= OUT;
    } else if (choice == Cargo.KEEP) {
      out |= KEEP;
    }
    return out;
  }
}
