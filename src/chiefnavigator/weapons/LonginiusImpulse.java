package chiefnavigator.weapons;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.combat.BaseCombatLayeredRenderingPlugin;
import com.fs.starfarer.api.combat.CombatEngineAPI;
import com.fs.starfarer.api.combat.CombatEngineLayers;
import com.fs.starfarer.api.combat.CombatEntityAPI;
import com.fs.starfarer.api.combat.ShipAPI;
import com.fs.starfarer.api.combat.ViewportAPI;
import com.fs.starfarer.api.combat.WeaponAPI;
import java.awt.Color;
import java.nio.IntBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Consumer;
import org.dark.shaders.util.ShaderLib;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.util.vector.Vector2f;

/** A single white cut through the combat scene. Damage uses the finite ray in LonginiusShard. */
public final class LonginiusImpulse extends BaseCombatLayeredRenderingPlugin {
    private static final String CUT = LonginiusShard.ID + "_cut";
    private static final float IMPACT = 1f;
    private static final float RECOVERY = 0.25f;
    private static final float WHITEOUT = 0.05f; // three frames at 60 fps
    private static final float FLARE = 0.14f;
    private static final float FLARE_EXPANSION = 3.5f;
    private static final float SPLIT_DURATION = 0.75f;
    private static final float SHRINK_DURATION = 0.25f;
    private static final float OFFSET_PER_SIDE = 0.02f;
    // The two fronts travel perpendicular to the cut, measured in viewport heights.
    private static final float WAVE_TRAVEL = 1.05f;
    private static final float WAVE_HALF_WIDTH = 0.085f;
    private static final float WAVE_PUSH = 0.023f;
    private static final int WAVE_STEPS = 32;
    // lidardish.wpn uses SMOOTH, 128 texels per second and 5 world units per texel.
    private static final float TILE_LENGTH = 128f * 5f;
    private static final float SCROLL_PER_SECOND = 128f / 128f;
    // The bright core occupies about a fifth of the stock texture's height.
    private static final float BEAM_PIXELS = 10f;
    private static final float THREAD_PIXELS = 6f;
    private static final Color PLUM = new Color(96, 43, 93);
    private static final Color UMBER = new Color(143, 75, 53);
    private final CombatEngineAPI engine;
    private final WeaponAPI weapon;
    private final ShipAPI source;
    private final Consumer<Vector2f> impact;
    private final Vector2f muzzle;
    private final Vector2f midpointOffset;
    private final float angle;
    private final float dirX, dirY;
    private final IntBuffer viewport = BufferUtils.createIntBuffer(16);
    private final float[] rows = new float[WAVE_STEPS + 5];
    private float age;
    private float whiteLeft;
    private float flareLeft;
    private float lineLeft;
    private Cut cut;

    // All simultaneous shots share a single time modifier and a single gradient.
    private static final class Cut {
        final List<LonginiusImpulse> shots = new ArrayList<>();
    }

    LonginiusImpulse(CombatEngineAPI engine, WeaponAPI weapon, float angle, Consumer<Vector2f> impact) {
        super(CombatEngineLayers.JUST_BELOW_WIDGETS);
        this.engine = engine;
        this.weapon = weapon;
        this.source = weapon.getShip();
        this.impact = impact;
        this.muzzle = new Vector2f(weapon.getFirePoint(0));
        this.angle = angle;
        this.dirX = (float) Math.cos(Math.toRadians(angle));
        this.dirY = (float) Math.sin(Math.toRadians(angle));
        float halfRange = weapon.getSpec().getMaxRange() * 0.5f;
        this.midpointOffset = new Vector2f(dirX * halfRange, dirY * halfRange);
    }

    @Override
    public void init(CombatEntityAPI entity) {
        super.init(entity);
        Vector2f.add(muzzle, midpointOffset, entity.getLocation());
        cut = (Cut) engine.getCustomData().computeIfAbsent(CUT, key -> new Cut());
        cut.shots.add(this);
        LonginiusTime.update(engine, this, source, 1f);
    }

    static boolean isCutActive(CombatEngineAPI engine) {
        return engine.getCustomData().containsKey(CUT);
    }

    private void release() {
        if (cut == null) return;
        cut.shots.remove(this);
        if (cut.shots.isEmpty()) engine.getCustomData().remove(CUT, cut);
        LonginiusTime.remove(engine, this);
        cut = null;
    }

    @Override public void advance(float amount) {
        if (isExpired() || engine.isPaused() || amount <= 0f) return;
        // The engine scales this callback by global combat speed. Ignore the shooter's
        // own clock and undo all global slows, including an overlapping Facet freeze.
        float speed = engine.getTimeMult().getModifiedValue();
        if (speed <= 0f) return;
        float elapsed = amount / speed;
        age += elapsed;
        if (cut == null) {
            // Only the part of this frame after the whiteout counts toward the visible split.
            float visible = Math.max(0f, elapsed - whiteLeft);
            whiteLeft = Math.max(0f, whiteLeft - elapsed);
            flareLeft = Math.max(0f, flareLeft - visible);
            lineLeft = Math.max(0f, lineLeft - visible);
        } else if (age >= IMPACT - 0.00001f) {
            // Only the last simultaneous hit splits the scene.
            boolean last = cut.shots.size() == 1;
            release();
            flareLeft = FLARE;
            // Combat can advance without rendering. Sample the firing point on this tick.
            followMuzzle();
            impact.accept(new Vector2f(muzzle));
            if (last) {
                whiteLeft = WHITEOUT;
                lineLeft = SPLIT_DURATION + SHRINK_DURATION;
            }
        } else if (age > IMPACT - RECOVERY) {
            LonginiusTime.update(engine, this, source, (IMPACT - age) / RECOVERY);
        }
    }

    @Override public boolean isExpired() { return cut == null && flareLeft <= 0f && lineLeft <= 0.00001f; }
    @Override public float getRenderRadius() { return Float.MAX_VALUE; }
    @Override public void cleanup() {
        release();
        whiteLeft = flareLeft = lineLeft = 0f;
    }

    // Sample once per draw so the laser, glow and split share the same moving origin.
    // If the shooter disappears, retain its last valid position and let the shot finish.
    private boolean followMuzzle() {
        if (!engine.isEntityInPlay(source) || !source.isAlive()) return false;
        muzzle.set(weapon.getFirePoint(0));
        Vector2f.add(muzzle, midpointOffset, entity.getLocation());
        return true;
    }

    @Override public void render(CombatEngineLayers layer, ViewportAPI view) {
        if (isExpired() || layer != CombatEngineLayers.JUST_BELOW_WIDGETS) return;
        boolean attached = followMuzzle();
        if (whiteLeft > 0.00001f) {
            renderWhiteout();
            return;
        }
        boolean showLine = lineLeft > 0f && !isCutActive(engine);
        if (cut != null) {
            if (cut.shots.get(0) == this) LonginiusCharge.renderShade(view, angle, 1f);
        } else if (showLine) {
            if (lineLeft > SHRINK_DURATION) renderSplit(view);
        } else if (flareLeft <= 0f) {
            return;
        }
        // Clip the infinite firing line to the view, keeping the texture anchored to the shot.
        float w = view.getVisibleWidth() / 2f, h = view.getVisibleHeight() / 2f;
        float dx = view.getLLX() + w - muzzle.x, dy = view.getLLY() + h - muzzle.y;
        float along = dx * dirX + dy * dirY;
        float pixel = view.convertScreenWidthToWorldWidth(1f);
        float span = (float) Math.hypot(w, h) + 2f * pixel;
        float flash = flareLeft / FLARE;
        float scale = showLine ? lineScale() : 1f + FLARE_EXPANSION * flash * flash;
        float alpha = view.getAlphaMult() * (cut != null || showLine ? 1f : flash);
        renderBeam(muzzle, angle, along, span, age, 0.5f * BEAM_PIXELS * pixel * scale,
                alpha, flash, showLine ? pixel : 0f, Math.min(1f, scale));
        if (cut != null && attached) LonginiusCharge.renderGlow(view, muzzle, angle, 1f);
    }

    // Negative age runs straight into the cut at age zero, with the same
    // texture origin, scroll and final screen width at every zoom.
    static void renderSweep(ViewportAPI view, Vector2f muzzle, float angle, float start, float end, float elapsed) {
        float width = THREAD_PIXELS + (BEAM_PIXELS - THREAD_PIXELS) * LonginiusCharge.lanceGrowth(elapsed);
        renderBeam(muzzle, angle, (start + end) * 0.5f, (end - start) * 0.5f, elapsed - 1f,
                view.convertScreenWidthToWorldWidth(width * 0.5f), view.getAlphaMult(), 0f, 0f, 1f);
    }

    private static void renderBeam(Vector2f muzzle, float angle, float along, float span, float age,
                                   float halfWidth, float alpha, float flash, float seam, float coverage) {
        alpha *= Math.min(1f, 2f * coverage);
        float phase = along / TILE_LENGTH - age * SCROLL_PER_SECOND;
        float u0 = phase - span / TILE_LENGTH, u1 = phase + span / TILE_LENGTH;
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_CURRENT_BIT
                | GL11.GL_TEXTURE_BIT);
        GL11.glPushMatrix();
        try {
            GL11.glEnable(GL11.GL_TEXTURE_2D);
            GL11.glDisable(GL11.GL_CULL_FACE);
            GL11.glDisable(GL11.GL_ALPHA_TEST);
            GL11.glTranslatef(muzzle.x, muzzle.y, 0f);
            GL11.glRotatef(angle, 0f, 0f, 1f);
            GL11.glTranslatef(along, 0f, 0f);
            if (seam > 0f) {
                // Keep the seam opaque throughout the slide. Once aligned, reduce pixel coverage
                // smoothly so the last two rows don't blink out when the beam is subpixel thin.
                GL11.glDisable(GL11.GL_TEXTURE_2D);
                GL11.glEnable(GL11.GL_BLEND);
                GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
                GL11.glColor4f(1f, 1f, 1f, coverage);
                GL11.glRectf(-span, -seam, span, seam);
                GL11.glEnable(GL11.GL_TEXTURE_2D);
            }
            GL11.glEnable(GL11.GL_BLEND);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE);
            if (age < IMPACT && flash == 0f && seam == 0f) {
                // Only the strongest flecks in each mask tint the fringe. The white core
                // draws over them additively, so the center never darkens.
                float tint = 0.38f * alpha * Math.max(0f, Math.min(1f, (age + 0.84f) * 2f));
                GL11.glEnable(GL11.GL_ALPHA_TEST);
                GL11.glAlphaFunc(GL11.GL_GREATER, 0.83f * tint);
                drawBeam("graphics/fx/beamfringe.png", span, halfWidth * 1.65f,
                        u0 * 1.9f, u1 * 1.9f, tint, PLUM);
                GL11.glAlphaFunc(GL11.GL_GREATER, 0.8f * tint);
                drawBeam("graphics/fx/beam_chunky_core.png", span, halfWidth * 2f,
                        u0 * 1.3f, u1 * 1.3f, tint, UMBER);
                GL11.glDisable(GL11.GL_ALPHA_TEST);
            }
            if (flash > 0f) {
                drawBeam("graphics/fx/beamfringeb.png", span, halfWidth * 2.5f, u0, u1, 0.65f * flash * alpha, Color.WHITE);
            }
            drawBeam("graphics/fx/beamfringeb.png", span, halfWidth, u0, u1, (0.4f + 0.6f * flash) * alpha, Color.WHITE);
            drawBeam("graphics/fx/beamcoreb.png", span, halfWidth, u0, u1, alpha, Color.WHITE);
        } finally {
            GL11.glPopMatrix();
            GL11.glPopAttrib();
        }
    }

    // Cover the combat viewport even if the camera shakes on impact. The HUD draws later.
    private void renderWhiteout() {
        GL11.glGetInteger(GL11.GL_VIEWPORT, viewport);
        GL11.glPushAttrib(GL11.GL_SCISSOR_BIT | GL11.GL_COLOR_BUFFER_BIT);
        try {
            GL11.glEnable(GL11.GL_SCISSOR_TEST);
            GL11.glScissor(viewport.get(0), viewport.get(1), viewport.get(2), viewport.get(3));
            GL11.glColorMask(true, true, true, true);
            GL11.glClearColor(1f, 1f, 1f, 1f);
            GL11.glClear(GL11.GL_COLOR_BUFFER_BIT);
        } finally {
            GL11.glPopAttrib();
        }
    }

    // The halo flashes briefly, but the core narrows throughout the slide. Carry that
    // motion into the final quarter second and ease to zero at the centerline.
    private float lineScale() {
        if (lineLeft > SHRINK_DURATION) return 1f + FLARE_EXPANSION * splitRemaining();
        float t = lineLeft / SHRINK_DURATION;
        return t * t * (2f - t);
    }

    private float splitRemaining() {
        return Math.max(0f, lineLeft - SHRINK_DURATION) / SPLIT_DURATION;
    }

    private float splitOffset() {
        float t = splitRemaining();
        return OFFSET_PER_SIDE * t * t * (3f - 2f * t);
    }

    // A single smooth pulse. Pin the seam and leave the image behind each front undistorted.
    private static float wavePush(float distance, float progress) {
        float front = progress * WAVE_TRAVEL;
        float q = (distance - front) / WAVE_HALF_WIDTH;
        if (distance <= 0f || Math.abs(q) >= 1f) return 0f;
        float shape = 1f - q * q;
        float onset = Math.min(1f, Math.min(distance, front) / WAVE_HALF_WIDTH);
        float fade = 1f - progress * progress * (3f - 2f * progress);
        return WAVE_PUSH * onset * fade * shape * shape * shape;
    }

    private void renderSplit(ViewportAPI view) {
        float w = view.getVisibleWidth(), h = view.getVisibleHeight();
        float x = view.getLLX(), y = view.getLLY();
        float across = (y + h * 0.5f - muzzle.y) * dirX - (x + w * 0.5f - muzzle.x) * dirY;
        if (Math.abs(across) >= 0.5f * (w * Math.abs(dirY) + h * Math.abs(dirX))) return;
        float distance = splitOffset() * h;
        GL11.glGetInteger(GL11.GL_VIEWPORT, viewport);
        int width = viewport.get(2), height = viewport.get(3);
        if (width <= 0 || height <= 0) return;
        int texture = ShaderLib.getScreenTexture();
        int texW = ShaderLib.getInternalWidth(), texH = ShaderLib.getInternalHeight();
        boolean temporary = texture == 0 || width > texW || height > texH;
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_TRANSFORM_BIT | GL11.GL_CURRENT_BIT
                | GL11.GL_TEXTURE_BIT | GL11.GL_COLOR_BUFFER_BIT);
        try {
            GL13.glActiveTexture(GL13.GL_TEXTURE0);
            if (temporary) {
                // GraphicsLib can be installed with its shaders disabled.
                texture = GL11.glGenTextures();
                texW = width;
                texH = height;
                GL11.glBindTexture(GL11.GL_TEXTURE_2D, texture);
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
                GL11.glCopyTexImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGB8,
                        viewport.get(0), viewport.get(1), width, height, 0);
            } else {
                GL11.glBindTexture(GL11.GL_TEXTURE_2D, texture);
                GL11.glCopyTexSubImage2D(GL11.GL_TEXTURE_2D, 0, 0, 0,
                        viewport.get(0), viewport.get(1), width, height);
            }
            GL11.glDisable(GL11.GL_CULL_FACE);
            GL11.glDisable(GL11.GL_BLEND);
            GL11.glDisable(GL11.GL_ALPHA_TEST);
            GL11.glDisable(GL11.GL_TEXTURE_2D);
            // Leave black space at the outer edges exposed by the split.
            GL11.glColor4f(0f, 0f, 0f, 1f);
            GL11.glRectf(x, y, x + w, y + h);
            GL11.glEnable(GL11.GL_TEXTURE_2D);
            GL11.glColor4f(1f, 1f, 1f, 1f);
            float u = (float) width / texW, v = (float) height / texH;
            for (int side = -1; side <= 1; side += 2) {
                float left = x - side * dirX * distance, bottom = y - side * dirY * distance;
                renderWaveHalf(side, across * side, left, bottom, w, h, u, v);
            }
        } finally {
            if (temporary) GL11.glDeleteTextures(texture);
            GL11.glPopAttrib();
        }
    }

    // Slice the existing screen capture parallel to the beam. Only the moving band needs
    // subdivisions. Include each corner so the unwarped portions stay exact at oblique angles.
    private void renderWaveHalf(int side, float across, float left, float bottom,
                                float w, float h, float u, float v) {
        float nx = -side * dirY, ny = side * dirX;
        float a = Math.abs(nx) * w, b = Math.abs(ny) * h;
        float low = across - (a + b) * 0.5f;
        float high = low + a + b;
        float progress = 1f - splitRemaining();
        int count = 0;
        rows[count++] = 0f;
        if (low + a > 0f) rows[count++] = low + a;
        if (low + b > 0f) rows[count++] = low + b;
        rows[count++] = high;
        for (int i = 0; i <= WAVE_STEPS; i++) {
            float d = h * (progress * WAVE_TRAVEL + WAVE_HALF_WIDTH * (2f * i / WAVE_STEPS - 1f));
            if (d > 0f && d < high) rows[count++] = d;
        }
        Arrays.sort(rows, 0, count);

        GL11.glBegin(GL11.GL_TRIANGLE_STRIP);
        for (int i = 0; i < count; i++) {
            float d = rows[i], push = wavePush(d / h, progress) * h;
            // Intersect a*x + b*y = d-low with the unit texture rectangle, measured
            // from its nearest corner. A zero coefficient spans that entire axis.
            float q = d - low;
            for (int end = 0; end < 2; end++) {
                float tx = a < 0.001f ? end : Math.max(0f, Math.min(1f, (end == 0 ? q - b : q) / a));
                float ty = b < 0.001f ? 1 - end : Math.max(0f, Math.min(1f, (end == 0 ? q : q - a) / b));
                if (nx < 0f) tx = 1f - tx;
                if (ny < 0f) ty = 1f - ty;
                GL11.glTexCoord2f(u * tx, v * ty);
                GL11.glVertex2f(left + w * tx + nx * push, bottom + h * ty + ny * push);
            }
        }
        GL11.glEnd();
    }

    static void drawBeam(String texture, float span, float halfWidth, float u0, float u1, float alpha, Color color) {
        Global.getSettings().getSprite(texture).bindTexture();
        GL11.glColor4f(color.getRed() / 255f, color.getGreen() / 255f, color.getBlue() / 255f,
                alpha * color.getAlpha() / 255f);
        GL11.glBegin(GL11.GL_QUADS);
        GL11.glTexCoord2f(u0, 0f);
        GL11.glVertex2f(-span, -halfWidth);
        GL11.glTexCoord2f(u1, 0f);
        GL11.glVertex2f(span, -halfWidth);
        GL11.glTexCoord2f(u1, 1f);
        GL11.glVertex2f(span, halfWidth);
        GL11.glTexCoord2f(u0, 1f);
        GL11.glVertex2f(-span, halfWidth);
        GL11.glEnd();
    }
}
