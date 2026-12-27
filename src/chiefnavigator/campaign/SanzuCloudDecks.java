package chiefnavigator.campaign;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.StarSystemAPI;
import com.fs.starfarer.api.combat.ViewportAPI;
import com.fs.starfarer.api.graphics.SpriteAPI;
import java.io.IOException;
import org.lwjgl.opengl.GL11;

/**
 * Sanzu's cloud decks: a billowing blue cloud floor far below the river, broken cloud tops
 * rising out of it, and a thin flat nebula sheet above the fleets, so ships fly between.
 *
 * Each deck is one screen-sized quad with a repeating texture, sampled where the camera
 * would see a sheet that far below (or above) the map: a deeper deck slides by more slowly
 * and shows more of itself, and the sheet overhead slides by faster. Textures come from
 * tools/build_cloud_decks.py and load the first time the system is drawn.
 *
 * SilentWakeFlowEntityPlugin draws these, the floor before its own deep mist, so the river
 * always lies on top. Cosmetic: no terrain, so nothing slows, hides or damages fleets.
 */
public final class SanzuCloudDecks {
    public static final String BACKGROUND = "graphics/backgrounds/chief_navigator_sanzu_cloud_floor_v1.jpg";
    /** Camera height above the map, as a share of the visible width. */
    private static final float CAMERA = 0.9f;
    /** Nearest an overhead sheet may come to the camera, as a share of its distance to the map. */
    private static final float MIN_SCALE = 0.35f;

    private static final class Deck {
        final String texture;
        /** Map units below the fleets; negative is above them. */
        final float depth;
        /** Map units covered by one repeat of the texture, and how far it is turned. */
        final float tile;
        final float cos;
        final float sin;
        final float alpha;
        /** Drift in map units per second, down the river. */
        final float driftX;
        final float driftY;
        SpriteAPI sprite;
        boolean failed;

        Deck(String name, float depth, float tile, float angle, float alpha, float driftX, float driftY) {
            this.texture = "graphics/campaign/sanzu_clouds/" + name + ".png";
            this.depth = depth;
            this.tile = tile;
            this.cos = (float) Math.cos(Math.toRadians(angle));
            this.sin = (float) Math.sin(Math.toRadians(angle));
            this.alpha = alpha;
            this.driftX = driftX;
            this.driftY = driftY;
        }
    }

    // Keep in step with DECKS in tools/build_cloud_decks.py.
    private static final Deck FLOOR = new Deck("floor", 1500f, 3600f, 0f, 1f, 2f, -5f);
    private static final Deck BILLOWS = new Deck("billows", 750f, 4700f, 33f, 0.92f, 4f, -11f);
    private static final Deck SKY = new Deck("sky", -420f, 5200f, -14f, 0.34f, 6f, -20f);

    private SanzuCloudDecks() { }

    /** The matching battle background, also seen when the clouds are turned off in LunaLib. */
    public static void ensureBackground(StarSystemAPI sanzu) {
        if (sanzu != null && !BACKGROUND.equals(sanzu.getBackgroundTextureFilename())) {
            sanzu.setBackgroundTextureFilename(BACKGROUND);
        }
    }

    static void drawBelow(ViewportAPI viewport, float alpha, float seconds) {
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_CURRENT_BIT);
        draw(FLOOR, viewport, alpha, seconds);
        draw(BILLOWS, viewport, alpha, seconds);
        GL11.glPopAttrib();
    }

    static void drawAbove(ViewportAPI viewport, float alpha, float seconds) {
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_CURRENT_BIT);
        draw(SKY, viewport, alpha, seconds);
        GL11.glPopAttrib();
    }

    private static void draw(Deck deck, ViewportAPI viewport, float alpha, float seconds) {
        if (!load(deck)) return;
        float width = viewport.getVisibleWidth();
        float height = viewport.getVisibleHeight();
        float centerX = viewport.getLLX() + width / 2f;
        float centerY = viewport.getLLY() + height / 2f;
        float scale = scale(deck.depth, width);

        GL11.glEnable(GL11.GL_TEXTURE_2D);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        deck.sprite.bindTexture();
        GL11.glColor4f(1f, 1f, 1f, deck.alpha * alpha);
        GL11.glBegin(GL11.GL_QUADS);
        corner(deck, centerX, centerY, -width / 2f, -height / 2f, scale, seconds);
        corner(deck, centerX, centerY, -width / 2f, height / 2f, scale, seconds);
        corner(deck, centerX, centerY, width / 2f, height / 2f, scale, seconds);
        corner(deck, centerX, centerY, width / 2f, -height / 2f, scale, seconds);
        GL11.glEnd();
    }

    private static void corner(Deck deck, float centerX, float centerY, float x, float y,
            float scale, float seconds) {
        float mapX = centerX - deck.driftX * seconds + x * scale;
        float mapY = centerY - deck.driftY * seconds + y * scale;
        GL11.glTexCoord2f((mapX * deck.cos - mapY * deck.sin) / deck.tile,
                (mapX * deck.sin + mapY * deck.cos) / deck.tile);
        GL11.glVertex2f(centerX + x, centerY + y);
    }

    /** How much wider than the map a sheet at this depth appears to the camera. */
    static float scale(float depth, float visibleWidth) {
        return Math.max(MIN_SCALE, 1f + depth / (Math.max(1f, visibleWidth) * CAMERA));
    }

    private static boolean load(Deck deck) {
        if (deck.sprite != null) return true;
        if (deck.failed) return false;
        try {
            Global.getSettings().loadTexture(deck.texture);
            deck.sprite = Global.getSettings().getSprite(deck.texture);
        } catch (IOException | RuntimeException failure) {
            Global.getLogger(SanzuCloudDecks.class).warn("Could not load " + deck.texture, failure);
        }
        deck.failed = deck.sprite == null || deck.sprite.getTextureId() == 0;
        if (deck.failed) deck.sprite = null;
        return !deck.failed;
    }
}
