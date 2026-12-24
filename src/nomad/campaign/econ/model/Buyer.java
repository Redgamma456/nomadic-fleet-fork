package nomad.campaign.econ.model;

// A colony that buys what the Flotilla sells (#65), at its own price, which falls as it buys.
public interface Buyer {

  String name();

  // Credits for this many units in all, its tariff taken off. 0 for a good it won't buy.
  float pays(String good, float units);
}
