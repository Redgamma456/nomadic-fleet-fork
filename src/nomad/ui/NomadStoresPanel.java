package nomad.ui;

import java.awt.Color;
import java.util.ArrayList;
import java.util.List;

import org.lwjgl.opengl.GL11;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.BaseCustomUIPanelPlugin;
import com.fs.starfarer.api.ui.PositionAPI;

// What is left of the stores panel since the Commodities tab replaced it (#22): the paint
// plugin, colours and alphas the crew panel, the ship strip and the Commodities tab share, and
// whether the crew orders are open.
public final class NomadStoresPanel {

  private NomadStoresPanel() {
  }

  static final int RULE_ALPHA = 110;
  static final int TRACK_ALPHA = 90;
  static final int OPEN_ALPHA = 60;
  static final int HOT_ALPHA = 40;

  private static final NomadPanelFigures.OpenOrders ORDERS = new NomadPanelFigures.OpenOrders();

  static void forgetTypedTarget() {
    NomadTargetRow.forgetAll();
    ORDERS.close();
  }

  static void pressCrew() {
    ORDERS.pressCrew();
  }

  static boolean crewOrdersOpen() {
    return ORDERS.crew();
  }

  static final class Paint extends BaseCustomUIPanelPlugin {

    private static final float RECT = 0f;
    private static final float TICK = 1f;

    private final List<float[]> under = new ArrayList<float[]>();
    private final List<float[]> over = new ArrayList<float[]>();
    private final List<float[]> hot = new ArrayList<float[]>();
    private float hotTop = Float.MAX_VALUE;
    private float hotBottom = -Float.MAX_VALUE;
    private final Color glow = NomadUi.base();
    private PositionAPI pos;

    void rect(float x, float y, float w, float h, Color c, int alpha) {
      under.add(op(RECT, x, y, w, h, c, alpha));
    }

    void hot(float x, float y, float w, float h) {
      hot.add(new float[] { x, y, w, h });
      hotTop = Math.min(hotTop, y);
      hotBottom = Math.max(hotBottom, y + h);
    }

    void rectOver(float x, float y, float w, float h, Color c, int alpha) {
      over.add(op(RECT, x, y, w, h, c, alpha));
    }

    void frame(float x, float y, float w, float h, Color c, int alpha) {
      frame(under, x, y, w, h, c, alpha);
    }

    void frameOver(float x, float y, float w, float h, Color c, int alpha) {
      frame(over, x, y, w, h, c, alpha);
    }

    void tick(float x, float y, float px, Color c, int alpha) {
      under.add(op(TICK, x, y, px, px, c, alpha));
    }

    void tickOver(float x, float y, float px, Color c, int alpha) {
      over.add(op(TICK, x, y, px, px, c, alpha));
    }

    private static void frame(List<float[]> to, float x, float y, float w, float h, Color c,
        int alpha) {
      to.add(op(RECT, x, y, w, 1f, c, alpha));
      to.add(op(RECT, x, y + h - 1f, w, 1f, c, alpha));
      to.add(op(RECT, x, y + 1f, 1f, h - 2f, c, alpha));
      to.add(op(RECT, x + w - 1f, y + 1f, 1f, h - 2f, c, alpha));
    }

    private static float[] op(float kind, float x, float y, float w, float h, Color c,
        int alpha) {
      return new float[] { kind, x, y, w, h, c.getRed(), c.getGreen(), c.getBlue(), alpha };
    }

    @Override
    public void positionChanged(PositionAPI position) {
      this.pos = position;
    }

    @Override
    public void buttonPressed(Object buttonId) {
      NomadConsolePanel.routeButton(buttonId);
    }

    @Override
    public void renderBelow(float alphaMult) {
      draw(under, alphaMult);
      lightHot(alphaMult);
    }

    private void lightHot(float mult) {
      if (pos == null || hot.isEmpty() || NomadConsolePanel.confirmBoxOfLive() != null) {
        return;
      }
      float top = pos.getY() + pos.getHeight();
      float my = top - Global.getSettings().getMouseY();
      if (my < hotTop || my >= hotBottom) {
        return;
      }
      float mx = Global.getSettings().getMouseX() - pos.getX();
      for (int i = 0; i < hot.size(); i++) {
        float[] r = hot.get(i);
        if (mx >= r[0] && mx < r[0] + r[2] && my >= r[1] && my < r[1] + r[3]) {
          NomadGl.fillRect(pos.getX() + r[0], top - r[1] - r[3], r[2], r[3], glow, HOT_ALPHA,
              mult);
          return;
        }
      }
    }

    @Override
    public void render(float alphaMult) {
      draw(over, alphaMult);
    }

    private void draw(List<float[]> ops, float mult) {
      if (pos == null || ops.isEmpty()) {
        return;
      }
      float left = pos.getX();
      float top = pos.getY() + pos.getHeight();
      GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_CURRENT_BIT | GL11.GL_LINE_BIT);
      GL11.glDisable(GL11.GL_TEXTURE_2D);
      GL11.glEnable(GL11.GL_BLEND);
      GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
      GL11.glEnable(GL11.GL_LINE_SMOOTH);
      GL11.glLineWidth(1.8f);
      for (int i = 0; i < ops.size(); i++) {
        float[] o = ops.get(i);
        GL11.glColor4ub((byte) o[5], (byte) o[6], (byte) o[7], (byte) (o[8] * mult));
        float x = left + o[1];
        float y = top - o[2];
        if (o[0] == RECT) {
          GL11.glBegin(GL11.GL_QUADS);
          GL11.glVertex2f(x, y - o[4]);
          GL11.glVertex2f(x, y);
          GL11.glVertex2f(x + o[3], y);
          GL11.glVertex2f(x + o[3], y - o[4]);
          GL11.glEnd();
        } else {
          float px = o[3];
          GL11.glBegin(GL11.GL_LINE_STRIP);
          GL11.glVertex2f(x + 0.15f * px, y - 0.52f * px);
          GL11.glVertex2f(x + 0.40f * px, y - 0.78f * px);
          GL11.glVertex2f(x + 0.86f * px, y - 0.22f * px);
          GL11.glEnd();
        }
      }
      GL11.glPopAttrib();
    }
  }

  static Color openEdge() {
    return mix(NomadUi.dark(), NomadUi.base(), 0.2f);
  }

  private static Color mix(Color a, Color b, float t) {
    return new Color(Math.round(a.getRed() + (b.getRed() - a.getRed()) * t),
        Math.round(a.getGreen() + (b.getGreen() - a.getGreen()) * t),
        Math.round(a.getBlue() + (b.getBlue() - a.getBlue()) * t));
  }
}
