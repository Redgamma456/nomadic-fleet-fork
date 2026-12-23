package nomad.ui;

import java.util.Locale;

import com.fs.starfarer.api.campaign.CampaignFleetAPI;

import nomad.campaign.NomadModel;
import nomad.campaign.econ.Commod;
import nomad.campaign.econ.model.FlotillaState;
import nomad.campaign.econ.model.StoreFlags;
import nomad.campaign.econ.model.Stores;
import nomad.campaign.econ.model.TickSheet;
import nomad.campaign.econ.model.Upkeep;
import nomad.data.NomadFleetData;

// The Commodities tab's verbs (prefix cm_), one per order, and the confirm for the stockpile
// amount.
public final class NomadGoodsActions {

  private NomadGoodsActions() {
  }

  static final String P = "cm_";
  private static final String SEP = "*";

  static final String NONE = "none";
  static final String KEEP = "keep";
  static final String OUTPUT = "output";

  enum Verb {
    OPEN,
    AMOUNT,
    RULE,
    KEEP,
    TAKE,
    SELL,
    SELLCARGO,
    HANDOUT,
    MOVE,
    FILL;

    final String wire = name().toLowerCase(Locale.ROOT);
  }

  static final class Press {

    final Verb verb;
    private final String[] parts;

    Press(Verb verb, String[] parts) {
      this.verb = verb;
      this.parts = parts;
    }

    String arg(int i) {
      return i + 1 < parts.length ? parts[i + 1] : "";
    }
  }

  static String id(Verb verb, Object... args) {
    StringBuilder sb = new StringBuilder(P).append(verb.wire);
    for (Object arg : args) {
      sb.append(SEP).append(arg);
    }
    return sb.toString();
  }

  static Press parse(Object buttonId) {
    if (!(buttonId instanceof String) || !((String) buttonId).startsWith(P)) {
      return null;
    }
    String[] parts = ((String) buttonId).substring(P.length()).split("\\*");
    for (Verb verb : Verb.values()) {
      if (verb.wire.equals(parts[0])) {
        return new Press(verb, parts);
      }
    }
    return null;
  }

  // The stockpile amount after a stepper press: Min, a step, or a typed number, kept between
  // the minimum and what the Flotilla's Space holds.
  static float amountAfter(NomadFlotillaView view, String good, String arg) {
    TickSheet.Store store = view.sheet.stores.get(good);
    if (store == null) {
      return 0f;
    }
    float now = view.state.target(good);
    if (NomadWorkActions.MIN.equals(arg)) {
      return store.minTarget;
    }
    String a = NomadWorkActions.TYPED.equals(arg)
        ? NomadWorkActions.exactArg(NomadGoodsTab.typedAmount()) : arg;
    if (a == null) {
      return now;
    }
    float perUnit = Stores.spacePerUnit(view.state.storyDifficulty, view.rules, view.shared);
    boolean exact = a.startsWith(NomadWorkActions.EXACT);
    float n = number(exact ? a.substring(NomadWorkActions.EXACT.length()) : a);
    return NomadPanelFigures.targetAfter(now, view.sheet.stock(good), store.minTarget,
        view.sheet.spaceFree(), perUnit, exact, n);
  }

  // The Keep amount after a stepper press: 0, a step, or a typed number, never below 0.
  static float keepAfter(float now, String arg) {
    if (NomadWorkActions.MIN.equals(arg)) {
      return 0f;
    }
    String a = NomadWorkActions.TYPED.equals(arg)
        ? NomadWorkActions.exactArg(NomadGoodsTab.typedKeep()) : arg;
    if (a == null) {
      return now;
    }
    boolean exact = a.startsWith(NomadWorkActions.EXACT);
    float n = number(exact ? a.substring(NomadWorkActions.EXACT.length()) : a);
    return NomadPanelFigures.targetAfter(now, 0f, 0f, 0f, 0f, exact, n);
  }

  static Upkeep.Reading upkeepAfterAmount(NomadFlotillaView view, String good, String arg) {
    FlotillaState changed = view.state.copy();
    changed.target.put(good, Float.valueOf(amountAfter(view, good, arg)));
    return view.upkeepAfter(changed);
  }

  static boolean handle(Object buttonId, NomadFleetData data) {
    Press p = parse(buttonId);
    if (p == null || data == null) {
      return false;
    }
    String good = p.arg(0);
    if (p.verb == Verb.OPEN) {
      NomadGoodsTab.press(data, good);
      return true;
    }
    NomadFlotillaView view = NomadFlotillaView.of(data, null, false);
    if (p.verb == Verb.FILL) {
      CampaignFleetAPI fleet = NomadFlotillaView.playerFleet();
      if (view.live && fleet != null) {
        NomadModel.fillFromCargo(data, fleet);
      }
      return true;
    }
    if (!Commod.STORED.contains(good)) {
      return true;
    }
    int flags = data.getStoreFlags(good);
    switch (p.verb) {
      case AMOUNT:
        // The stockpile is away while the Flotilla is detached, and frozen while it is paused.
        if (view.live) {
          data.setStoreTarget(good, amountAfter(view, good, p.arg(1)));
        }
        if (NomadWorkActions.TYPED.equals(p.arg(1))) {
          NomadTargetRow.releaseAll();
        }
        break;
      case RULE: {
        StoreFlags.Cargo rule = rule(p.arg(1));
        if (rule != null) {
          data.setStoreFlags(good, StoreFlags.withCargo(flags, rule));
        }
        break;
      }
      case KEEP:
        // The Keep amount only means something with Keep in cargo chosen.
        if (StoreFlags.cargo(flags) == StoreFlags.Cargo.KEEP) {
          data.setCargoKeep(good, keepAfter(data.getCargoKeep(good), p.arg(1)));
        }
        if (NomadWorkActions.TYPED.equals(p.arg(1))) {
          NomadTargetRow.releaseAll();
        }
        break;
      case TAKE:
        data.setStoreFlags(good, toggled(flags, StoreFlags.IN));
        break;
      case SELL:
        data.setStoreFlags(good, toggled(flags, StoreFlags.SELL));
        break;
      case SELLCARGO:
        data.setStoreFlags(good, toggled(flags, StoreFlags.SELL_CARGO));
        break;
      case HANDOUT:
        if (Upkeep.optional(good)) {
          data.setStoreFlags(good, toggled(flags, StoreFlags.DISTRIBUTE));
        }
        break;
      case MOVE:
        // Does nothing while the Flotilla is detached or paused (NomadModel.moveNow checks).
        NomadModel.moveNow(data, good);
        break;
      default:
        break;
    }
    data.markChanged();
    return true;
  }

  static StoreFlags.Cargo rule(String arg) {
    return NONE.equals(arg) ? StoreFlags.Cargo.NONE : KEEP.equals(arg) ? StoreFlags.Cargo.KEEP
        : OUTPUT.equals(arg) ? StoreFlags.Cargo.OUTPUT : null;
  }

  static String ruleArg(StoreFlags.Cargo rule) {
    return rule == StoreFlags.Cargo.KEEP ? KEEP : rule == StoreFlags.Cargo.OUTPUT ? OUTPUT : NONE;
  }

  private static int toggled(int flags, int bit) {
    return StoreFlags.with(flags, bit, !StoreFlags.has(flags, bit));
  }

  // Only a new stockpile amount asks first, when it would leave the pops short.
  static boolean needsConfirm(Object buttonId) {
    Press p = parse(buttonId);
    if (p == null || p.verb != Verb.AMOUNT || !NomadFleetData.exists()) {
      return false;
    }
    NomadFlotillaView view = NomadFlotillaView.of(NomadFleetData.getInstance(), null, false);
    return view.live && Commod.STORED.contains(p.arg(0))
        && view.wouldGoShort(upkeepAfterAmount(view, p.arg(0), p.arg(1)));
  }

  static NomadConfirm.Ask ask(Object buttonId, NomadFleetData data) {
    Press p = parse(buttonId);
    if (p == null || p.verb != Verb.AMOUNT || data == null) {
      return null;
    }
    NomadFlotillaView view = NomadFlotillaView.of(data, null, false);
    String good = p.arg(0);
    String name = NomadUi.commodityName(good);
    String to = NomadUi.i(amountAfter(view, good, p.arg(1)));
    NomadConfirm.Ask a = new NomadConfirm.Ask(NomadGoodsView.text("gd_confirm_amount", name, to),
        name, to);
    NomadConfirm.upkeepAfter(a, view, upkeepAfterAmount(view, good, p.arg(1)));
    return a;
  }

  private static float number(String s) {
    try {
      return Float.parseFloat(s);
    } catch (NumberFormatException e) {
      return 0f;
    }
  }
}
