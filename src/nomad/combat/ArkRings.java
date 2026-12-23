package nomad.combat;

import org.lwjgl.opengl.EXTTextureFilterAnisotropic;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL30;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.combat.BaseCombatLayeredRenderingPlugin;
import com.fs.starfarer.api.combat.CombatEngineAPI;
import com.fs.starfarer.api.combat.CombatEngineLayers;
import com.fs.starfarer.api.combat.ShipAPI;
import com.fs.starfarer.api.combat.ViewportAPI;
import com.fs.starfarer.api.graphics.SpriteAPI;

// Turns the arkship's two hab rings in battle, one against the other. The texture holds each ring's
// whole circumference laid flat; this wraps the half that faces up around the ring, over the still
// rings of the ship's own picture. At turn 0 both look the same, so nothing jumps at the start.
public class ArkRings extends BaseCombatLayeredRenderingPlugin {

  private static final String HULL_ID = "nomad_arkship";
  private static final String KEY = "nomad_ark_rings";
  private static final float SECONDS_PER_TURN = 45f;
  private static final float SPIN_DOWN_SECONDS = 5f;

  // In the ship's picture: half the rings' width, their height, and how far ahead of the ship's
  // center each one's front edge is.
  static final float RADIUS = 512f;
  static final float HEIGHT = 103f;
  static final float[] FRONT = {-293f, -409f};
  // The cut corners of the rings.
  private static final float CORNER = 13.5f;

  // In the texture, from its top.
  private static final float[] TEXTURE_ROW = {12f, 140f};
  private static final float TEXTURE_HEIGHT = 256f;

  static final int STEPS = 48;

  private final ShipAPI ship;
  private boolean prepared;
  private float turn;
  private float speed = 1f;

  private ArkRings(ShipAPI ship) {
    // Right above the capital ships.
    super(CombatEngineLayers.CRUISERS_LAYER);
    this.ship = ship;
  }

  public static void show(ShipAPI ship) {
    CombatEngineAPI engine = Global.getCombatEngine();
    if (engine == null || ship.getCustomData().containsKey(KEY)
        || !HULL_ID.equals(ship.getHullSpec().getBaseHullId())) {
      return;
    }
    ship.setCustomData(KEY, true);
    engine.addLayeredRenderingPlugin(new ArkRings(ship));
  }

  @Override
  public void advance(float amount) {
    entity.getLocation().set(ship.getLocation());
    if (Global.getCombatEngine().isPaused()) {
      return;
    }
    // A wreck's rings coast to a stop.
    if (ship.isHulk()) {
      speed = Math.max(0f, speed - amount / SPIN_DOWN_SECONDS);
    }
    turn = (turn + speed * amount / SECONDS_PER_TURN) % 1f;
  }

  @Override
  public boolean isExpired() {
    return ship.isPiece() || !Global.getCombatEngine().isEntityInPlay(ship);
  }

  @Override
  public float getRenderRadius() {
    return ship.getCollisionRadius();
  }

  @Override
  public void render(CombatEngineLayers layer, ViewportAPI viewport) {
    SpriteAPI texture = Global.getSettings().getSprite("nomad", "nomad_arkship_rings");
    if (!prepared) {
      prepared = true;
      prepare(texture);
    }
    float alpha = viewport.getAlphaMult() * ship.getCombinedAlphaMult();
    GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_TEXTURE_BIT | GL11.GL_COLOR_BUFFER_BIT
        | GL11.GL_CURRENT_BIT);
    GL11.glPushMatrix();
    GL11.glTranslatef(ship.getLocation().x, ship.getLocation().y, 0f);
    GL11.glRotatef(ship.getFacing() - 90f, 0f, 0f, 1f);
    GL11.glEnable(GL11.GL_TEXTURE_2D);
    GL11.glEnable(GL11.GL_BLEND);
    GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
    texture.bindTexture();
    // The middle of a ring is lit brighter than its texture, which plain vertex colors can't do.
    GL11.glTexEnvi(GL11.GL_TEXTURE_ENV, GL11.GL_TEXTURE_ENV_MODE, GL13.GL_COMBINE);
    GL11.glTexEnvf(GL11.GL_TEXTURE_ENV, GL13.GL_RGB_SCALE, 2f);
    for (int ring = 0; ring < FRONT.length; ring++) {
      float[] v = vertices(ring, ring == 0 ? turn : 1f - turn);
      GL11.glBegin(GL11.GL_QUAD_STRIP);
      for (int i = 0; i < v.length; i += 5) {
        float light = v[i + 4] / 2f;
        GL11.glColor4f(light, light, light, alpha);
        GL11.glTexCoord2f(v[i + 2], v[i + 3]);
        GL11.glVertex2f(v[i], v[i + 1]);
      }
      GL11.glEnd();
    }
    GL11.glPopMatrix();
    GL11.glPopAttrib();
  }

  // The texture joins up with itself, and the game makes no smaller copies of one this wide, which
  // would leave the windows flickering as they move.
  private static void prepare(SpriteAPI texture) {
    texture.bindTexture();
    GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL11.GL_REPEAT);
    GL30.glGenerateMipmap(GL11.GL_TEXTURE_2D);
    GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER,
        GL11.GL_LINEAR_MIPMAP_LINEAR);
    GL11.glTexParameterf(GL11.GL_TEXTURE_2D,
        EXTTextureFilterAnisotropic.GL_TEXTURE_MAX_ANISOTROPY_EXT, 8f);
  }

  // Front and back edge points from left to right: x, y, texture x, texture y, light.
  static float[] vertices(int ring, float turn) {
    float[] v = new float[(STEPS + 1) * 10];
    for (int i = 0; i <= STEPS; i++) {
      double angle = Math.PI * i / STEPS - Math.PI / 2;
      float across = (float) Math.sin(angle);
      float toEdge = RADIUS * (1f - Math.abs(across));
      float cut = Math.max(0f, CORNER - toEdge);
      float light = (float) (0.12 + Math.pow(Math.max(0, Math.cos(angle)), 0.95)
          + 0.22 * Math.exp(-Math.pow(across / 0.22, 2)));
      if (toEdge < 4.5f) {
        light *= 0.3f;
      }
      float textureX = 0.5f * i / STEPS + turn;
      for (int edge = 0; edge < 2; edge++) {
        float down = edge == 0 ? cut : HEIGHT - cut;
        int at = i * 10 + edge * 5;
        v[at] = RADIUS * across;
        v[at + 1] = FRONT[ring] - down;
        v[at + 2] = textureX;
        v[at + 3] = 1f - (TEXTURE_ROW[ring] + down) / TEXTURE_HEIGHT;
        v[at + 4] = light;
      }
    }
    return v;
  }
}
