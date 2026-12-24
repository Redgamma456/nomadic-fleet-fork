package nomad.campaign;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.CampaignUIAPI.CoreUITradeMode;
import com.fs.starfarer.api.campaign.LocationAPI;
import com.fs.starfarer.api.campaign.PlayerMarketTransaction;
import com.fs.starfarer.api.campaign.SubmarketPlugin.TransferAction;
import com.fs.starfarer.api.campaign.econ.MarketAPI;
import com.fs.starfarer.api.campaign.econ.SubmarketAPI;
import com.fs.starfarer.api.impl.campaign.ids.Factions;
import com.fs.starfarer.api.impl.campaign.ids.Submarkets;
import com.fs.starfarer.api.util.Misc;

import nomad.campaign.econ.model.Buyer;
import nomad.campaign.econ.model.FlotillaState;
import nomad.campaign.econ.model.TickSheet;

// The colonies around the fleet, which buy what a Brokerage or a Grand Exchange sells (#65). A
// sale is one on the open market made by hand: the game's own price, tariff and trade impact.
final class LocalMarkets {

  private LocalMarkets() {
  }

  // The system the fleet is in, null in hyperspace.
  static LocationAPI system(CampaignFleetAPI fleet) {
    LocationAPI at = fleet == null ? null : fleet.getContainingLocation();
    return at == null || at.isHyperspace() ? null : at;
  }

  // The colonies in the fleet's system that aren't the player's own (Marcus) or hostile to the
  // player.
  static List<MarketAPI> trading(CampaignFleetAPI fleet) {
    List<MarketAPI> out = new ArrayList<MarketAPI>();
    if (system(fleet) == null) {
      return out;
    }
    for (MarketAPI m : Misc.getMarketsInLocation(system(fleet))) {
      if (!m.isPlanetConditionMarketOnly() && !m.isHidden() && !m.isPlayerOwned()
          && !m.getFaction().isPlayerFaction()
          && !m.getFaction().isHostileTo(Factions.PLAYER)) {
        out.add(m);
      }
    }
    return out;
  }

  static void buyers(FlotillaState s, CampaignFleetAPI fleet) {
    for (MarketAPI m : trading(fleet)) {
      SubmarketAPI open = m.getSubmarket(Submarkets.SUBMARKET_OPEN);
      if (open != null) {
        s.buyers.add(new Colony(m, open));
      }
    }
  }

  // After the tick: each colony takes what it bought.
  static void deliver(TickSheet sheet) {
    for (Map.Entry<Buyer, Map<String, Float>> e : sheet.bought.entrySet()) {
      if (e.getKey() instanceof Colony) {
        ((Colony) e.getKey()).take(e.getValue());
      }
    }
  }

  private static final class Colony implements Buyer {
    private final MarketAPI market;
    private final SubmarketAPI open;

    Colony(MarketAPI market, SubmarketAPI open) {
      this.market = market;
      this.open = open;
    }

    @Override
    public String name() {
      return market.getName();
    }

    @Override
    public float pays(String good, float units) {
      if (open.getPlugin().isIllegalOnSubmarket(good, TransferAction.PLAYER_SELL)) {
        return 0f;
      }
      return market.getDemandPrice(good, units, true) * (1f - open.getTariff());
    }

    // The goods go into the open market's stock, and its plugin does the rest: the colony's
    // supply up and its price down for half a year, and the trade counts for the faction. The
    // game works its prices out again only once a month and after a sale by hand, so ask for it.
    void take(Map<String, Float> goods) {
      PlayerMarketTransaction sale =
          new PlayerMarketTransaction(market, open, CoreUITradeMode.OPEN);
      for (Map.Entry<String, Float> e : goods.entrySet()) {
        int units = Math.round(e.getValue().floatValue());
        if (units > 0) {
          sale.getSold().addCommodity(e.getKey(), units);
          open.getCargo().addCommodity(e.getKey(), units);
        }
      }
      open.getPlugin().reportPlayerMarketTransaction(sale);
      Global.getSector().getEconomy().forceStockpileUpdate(market);
    }
  }
}
