package nomad.plugins;

import com.fs.starfarer.api.Global;

import nomad.campaign.ark.ArkBubble;
import nomad.campaign.ark.OptimiserCore;

// Entry point of the fork. Its own class name, so it runs from this jar even when the original
// mod's jar, which holds the same nomad.* classes, is loaded too.
public class NomadForkModPlugin extends NomadModPlugin {

  private static final String ORIGINAL_MOD_ID = "nomadic_fleet";

  @Override
  public void onApplicationLoad() {
    if (Global.getSettings().getModManager().isModEnabled(ORIGINAL_MOD_ID)) {
      throw new RuntimeException("Nomad Flotilla (Fork) can't run together with the original"
          + " Nomad Flotilla. Disable one of them in the launcher.");
    }
    super.onApplicationLoad();
  }

  @Override
  public void onGameLoad(boolean newGame) {
    super.onGameLoad(newGame);
    nomad.crossmod.aotd.FleetResearch.onGameLoad();
    nomad.crossmod.nex.HearthGrant.onGameLoad();
    nomad.campaign.NomadColonies.keepSupercapitals(nomad.data.NomadFleetData.getOrNull());
    if (!Global.getSector().getListenerManager().hasListenerOfClass(OptimiserCore.class)) {
      Global.getSector().getListenerManager().addListener(new OptimiserCore(), true);
    }
    if (!Global.getSector().hasTransientScript(ArkBubble.class)) {
      Global.getSector().addTransientScript(new ArkBubble());
    }
  }
}
