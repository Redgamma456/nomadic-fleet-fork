package nomad.combat;

import java.util.HashMap;
import java.util.Map;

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

// Turns an arkship's hab rings in battle, each against the next. The texture holds each ring's
// whole circumference laid flat; this wraps the half that faces up around the ring, over the still
// rings of the ship's own picture. At turn 0 both look the same, so nothing jumps at the start.
public class ArkRings extends BaseCombatLayeredRenderingPlugin {

  private static final String KEY = "nomad_ark_rings";
  private static final float SECONDS_PER_TURN = 45f;
  private static final float SPIN_DOWN_SECONDS = 5f;

  // In the ship's picture: half the rings' width, their height, and how far ahead of the ship's
  // center each one's front edge is. In the texture: each one's top row.
  static final class Rings {

    final float radius;
    final float height;
    final float[] front;
    final float[] row;

    Rings(float radius, float height, float[] front, float[] row) {
      this.radius = radius;
      this.height = height;
      this.front = front;
      this.row = row;
    }
  }

  static final Map<String, Rings> HULLS = new HashMap<String, Rings>();
  static {
    HULLS.put("nomad_arkship_re1", new Rings(427f, 86f, new float[] {-400f}, new float[] {12f}));
    HULLS.put("nomad_arkship", new Rings(512f, 103f, new float[] {-293f, -409f},
        new float[] {12f, 140f}));
    HULLS.put("nomad_arkship_re3", new Rings(563f, 113f, new float[] {-462f, -589f, -716f},
        new float[] {12f, 268f, 140f}));
  }

  // The cut corners and the dark rim of a ring, on one with a radius of 512.
  private static final float CORNER = 13.5f;
  private static final float RIM = 4.5f;

  private static final float TEXTURE_RING = 103f;
  private static final float TEXTURE_HEIGHT = 512f;

  static final int STEPS = 48;

  private final ShipAPI ship;
  private final Rings rings;
  private boolean prepared;
  private float turn;
  private float speed = 1f;

  private ArkRings(ShipAPI ship, Rings rings) {
    // Right above the capital ships.
    super(CombatEngineLayers.CRUISERS_LAYER);
    this.ship = ship;
    this.rings = rings;
  }

  public static void show(ShipAPI ship) {
    CombatEngineAPI engine = Global.getCombatEngine();
    if (engine == null || ship.getCustomData().containsKey(KEY)) {
      return;
    }
    Rings rings = HULLS.get(ship.getHullSpec().getBaseHullId());
    if (rings == null) {
      return;
    }
    ship.setCustomData(KEY, true);
    engine.addLayeredRenderingPlugin(new ArkRings(ship, rings));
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
    for (int ring = 0; ring < rings.front.length; ring++) {
      float[] v = vertices(rings, ring, ring % 2 == 0 ? turn : 1f - turn);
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
  static float[] vertices(Rings rings, int ring, float turn) {
    float scale = rings.radius / 512f;
    float[] v = new float[(STEPS + 1) * 10];
    for (int i = 0; i <= STEPS; i++) {
      double angle = Math.PI * i / STEPS - Math.PI / 2;
      float across = (float) Math.sin(angle);
      float toEdge = rings.radius * (1f - Math.abs(across));
      float cut = Math.max(0f, CORNER * scale - toEdge);
      float light = (float) (0.12 + Math.pow(Math.max(0, Math.cos(angle)), 0.95)
          + 0.22 * Math.exp(-Math.pow(across / 0.22, 2)));
      if (toEdge < RIM * scale) {
        light *= 0.3f;
      }
      float textureX = 0.5f * i / STEPS + turn;
      for (int edge = 0; edge < 2; edge++) {
        float down = edge == 0 ? cut : rings.height - cut;
        int at = i * 10 + edge * 5;
        v[at] = rings.radius * across;
        v[at + 1] = rings.front[ring] - down;
        v[at + 2] = textureX;
        v[at + 3] = 1f - (rings.row[ring] + down * TEXTURE_RING / rings.height) / TEXTURE_HEIGHT;
        v[at + 4] = light;
      }
    }
    return v;
  }
}
