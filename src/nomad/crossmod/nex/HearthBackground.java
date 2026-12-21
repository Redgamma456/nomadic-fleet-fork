package nomad.crossmod.nex;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.FactionSpecAPI;

import exerelin.campaign.backgrounds.BaseCharacterBackground;
import exerelin.utilities.NexFactionConfig;

// Nexerelin background "Keeper of the Hearth", named in data/config/exerelin/character_backgrounds.csv.
// Only Nexerelin loads this class. It only marks the start; HearthGrant hands over the ship later.
public class HearthBackground extends BaseCharacterBackground {

  @Override
  public void onNewGameAfterTimePass(FactionSpecAPI factionSpec, NexFactionConfig factionConfig) {
    Global.getSector().getMemoryWithoutUpdate().set(HearthGrant.FLAG_PENDING, true);
  }
}
