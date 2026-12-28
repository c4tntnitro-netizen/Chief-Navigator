package chiefnavigator.weapons;

import com.fs.starfarer.api.combat.BaseCombatLayeredRenderingPlugin;
import com.fs.starfarer.api.combat.CombatEngineAPI;
import com.fs.starfarer.api.combat.CombatEngineLayers;
import com.fs.starfarer.api.combat.ShipAPI;
import com.fs.starfarer.api.combat.ViewportAPI;
import com.fs.starfarer.api.combat.WeaponAPI;
import java.awt.Color;
import java.util.LinkedHashMap;
import java.util.Map;
import org.lwjgl.opengl.GL11;
import org.lwjgl.util.vector.Vector2f;

/** Track charging muzzles and share the slow and shade during the final second. */
public final class LonginiusCharge extends BaseCombatLayeredRenderingPlugin {
    private static final String KEY = LonginiusShard.ID + "_windup";
    private static final float SWEEP_END = 0.16f;
    private static final float FULL_WIDTH = 0.85f;
    private static final float EDGE_ALPHA = 0.8f;
    private final CombatEngineAPI engine;
    private final Map<WeaponAPI, Float> bearings = new LinkedHashMap<>();

    private LonginiusCharge(CombatEngineAPI engine) {
        super(CombatEngineLayers.JUST_BELOW_WIDGETS);
        this.engine = engine;
    }

    static LonginiusCharge begin(CombatEngineAPI engine, WeaponAPI weapon, float bearing) {
        LonginiusCharge active = (LonginiusCharge) engine.getCustomData().get(KEY);
        if (active == null) {
            active = new LonginiusCharge(engine);
            engine.getCustomData().put(KEY, active);
            active.bearings.put(weapon, bearing);
            engine.addLayeredRenderingPlugin(active);
        } else {
            active.bearings.put(weapon, bearing);
        }
        return active;
    }

    // The sweep and slowdown always start one second before the native release.
    private static float sweepElapsed(WeaponAPI weapon) {
        float duration = weapon.getSpec().getChargeTime();
        return weapon.getChargeLevel() * duration - (duration - 1f);
    }

    void slow(WeaponAPI weapon) {
        float elapsed = sweepElapsed(weapon);
        if (elapsed < 0f || !bearings.containsKey(weapon)) return;
        if (LonginiusTime.update(engine, weapon, weapon.getShip(), elapsed)) {
            LonginiusTime.playSlowdownSound();
        }
    }

    // Either the mount or the renderer can see an interruption first. Only the
    // callback that removes this bearing can finish the shot or start a sputter.
    boolean finish(WeaponAPI weapon) {
        if (!bearings.containsKey(weapon)) return false;
        detach(weapon);
        if (!weapon.getShip().getFluxTracker().isOverloaded()) return true;
        sputter(engine, weapon);
        return false;
    }

    private void detach(WeaponAPI weapon) {
        bearings.remove(weapon);
        LonginiusTime.remove(engine, weapon);
        if (bearings.isEmpty()) engine.getCustomData().remove(KEY, this);
    }

    @Override public void advance(float amount) {
        // A destroyed ship or interrupted charge can stop getting weapon callbacks.
        for (WeaponAPI weapon : bearings.keySet()) {
            ShipAPI ship = weapon.getShip();
            if (!ship.isAlive() || !engine.isEntityInPlay(ship) || weapon.isDisabled()
                    || !weapon.isFiring() || weapon.getCooldownRemaining() > 0f
                    || ship.getFluxTracker().isOverloadedOrVenting()) {
                finish(weapon);
                break;
            }
        }
    }

    @Override public void cleanup() {
        while (!bearings.isEmpty()) detach(bearings.keySet().iterator().next());
    }

    @Override public boolean isExpired() { return bearings.isEmpty(); }
    @Override public float getRenderRadius() { return Float.MAX_VALUE; }

    private WeaponAPI lead() {
        WeaponAPI lead = null;
        for (WeaponAPI weapon : bearings.keySet()) {
            if (lead == null || weapon.getChargeLevel() > lead.getChargeLevel()) lead = weapon;
        }
        return lead;
    }

    private static float progress(WeaponAPI weapon) {
        if (weapon == null) return 0f;
        // Reach the full gradient a tenth of a second before the native trigger.
        return smooth(sweepElapsed(weapon) / 0.9f);
    }

    private static float smooth(float t) {
        t = Math.max(0f, Math.min(1f, t));
        return t * t * (3f - 2f * t);
    }

    /** Crossfade the Facet's tint without compounding the darkness at the edges. */
    public static float freezeOpacity(CombatEngineAPI engine, float base) {
        if (LonginiusImpulse.isCutActive(engine)) return 0f;
        if (!(engine.getCustomData().get(KEY) instanceof LonginiusCharge active)) return base;
        float t = progress(active.lead());
        return base * (1f - t) / (1f - EDGE_ALPHA * t);
    }

    @Override public void render(CombatEngineLayers layer, ViewportAPI viewport) {
        if (layer != CombatEngineLayers.JUST_BELOW_WIDGETS || LonginiusImpulse.isCutActive(engine)) return;
        WeaponAPI lead = lead();
        if (lead == null) return;
        renderShade(viewport, bearings.get(lead), progress(lead));
        for (var entry : bearings.entrySet()) {
            WeaponAPI weapon = entry.getKey();
            float elapsed = sweepElapsed(weapon);
            float angle = entry.getValue();
            var muzzle = weapon.getFirePoint(0);
            if (elapsed > 0f) {
                float span = sweepReach(viewport, muzzle.x, muzzle.y, angle, elapsed);
                LonginiusImpulse.renderSweep(viewport, muzzle, angle, -span, span, elapsed);
            }
            renderGlow(viewport, muzzle, angle, weapon.getChargeLevel());
        }
    }

    // Project the viewport onto the shot axis. Both tips travel at the same speed from
    // the muzzle until even the farther edge is covered. This is independent of hitscan range.
    private static float sweepReach(ViewportAPI view, float x, float y, float angle, float elapsed) {
        double radians = Math.toRadians(angle);
        float dx = (float) Math.cos(radians), dy = (float) Math.sin(radians);
        float w = view.getVisibleWidth() * 0.5f, h = view.getVisibleHeight() * 0.5f;
        float along = (view.getLLX() + w - x) * dx + (view.getLLY() + h - y) * dy;
        float far = Math.abs(along) + w * Math.abs(dx) + h * Math.abs(dy);
        return sweepLength(far + view.convertScreenWidthToWorldWidth(2f), elapsed);
    }

    static float sweepLength(float reach, float elapsed) {
        return reach * Math.max(0f, Math.min(1f, elapsed / SWEEP_END));
    }

    static float lanceGrowth(float elapsed) {
        return smooth((elapsed - SWEEP_END) / (FULL_WIDTH - SWEEP_END));
    }

    static void sputter(CombatEngineAPI engine, WeaponAPI weapon) {
        ShipAPI ship = weapon.getShip();
        if (ship.isAlive() && engine.isEntityInPlay(ship)) {
            engine.addLayeredRenderingPlugin(new Sputter(engine, weapon));
        }
    }

    // The native tracker clears charge on overload. Give only the muzzle light
    // its own short lifetime so the aborted shot never enters the laser sequence.
    private static final class Sputter extends BaseCombatLayeredRenderingPlugin {
        private static final float DURATION = 0.90f;
        private final CombatEngineAPI engine;
        private final WeaponAPI weapon;
        private float age;

        Sputter(CombatEngineAPI engine, WeaponAPI weapon) {
            super(CombatEngineLayers.JUST_BELOW_WIDGETS);
            this.engine = engine;
            this.weapon = weapon;
        }

        @Override public float getRenderRadius() { return Float.MAX_VALUE; }
        @Override public boolean isExpired() { return age >= DURATION; }

        @Override public void advance(float amount) {
            if (engine.isPaused()) return;
            ShipAPI ship = weapon.getShip();
            if (!ship.isAlive() || !engine.isEntityInPlay(ship)) age = DURATION;
            else age += amount;
        }

        private float brightness() {
            // Give each relight a bright plateau and a few fully dark frames between attempts.
            if (age < 0.30f) return 1f - smooth((age - 0.13f) / 0.07f);
            if (age < 0.56f) return 0.92f * smooth((age - 0.30f) / 0.025f)
                    * (1f - smooth((age - 0.41f) / 0.06f));
            return 0.80f * smooth((age - 0.56f) / 0.025f)
                    * (1f - smooth((age - 0.66f) / (DURATION - 0.66f)));
        }

        @Override public void render(CombatEngineLayers layer, ViewportAPI view) {
            if (layer != CombatEngineLayers.JUST_BELOW_WIDGETS || isExpired()) return;
            float light = brightness();
            if (light <= 0f) return;
            // Keep a white core over the hull and overload arcs, even when zoomed out.
            // The charge curve would square the brightness and discard the last glint.
            float pixel = view.convertScreenWidthToWorldWidth(1f);
            float radius = Math.max(64f * pixel, Math.min(96f * pixel, 72f)) * (0.46f + 0.54f * light);
            drawGlow(weapon.getFirePoint(0), weapon.getCurrAngle(), radius, light * view.getAlphaMult(), 1f);
        }
    }

    static void renderGlow(ViewportAPI view, Vector2f muzzle, float angle, float charge) {
        if (charge <= 0f) return;
        float light = charge * charge * view.getAlphaMult();
        float pixel = view.convertScreenWidthToWorldWidth(1f);
        float radius = Math.max(30f * pixel, Math.min(66f * pixel, 38f)) * (0.4f + 0.6f * charge);
        float glint = smooth((charge - 0.5f) * 2f);
        drawGlow(muzzle, angle, radius, light, glint);
    }

    private static void drawGlow(Vector2f muzzle, float angle, float radius, float light, float glint) {
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_CURRENT_BIT | GL11.GL_TEXTURE_BIT);
        GL11.glPushMatrix();
        try {
            GL11.glTranslatef(muzzle.x, muzzle.y, 0f);
            GL11.glRotatef(angle, 0f, 0f, 1f);
            GL11.glDisable(GL11.GL_CULL_FACE);
            GL11.glDisable(GL11.GL_ALPHA_TEST);
            GL11.glEnable(GL11.GL_TEXTURE_2D);
            GL11.glEnable(GL11.GL_BLEND);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE);
            // A soft halo builds first. A narrow glint shines across the barrel at release.
            LonginiusImpulse.drawBeam("graphics/fx/hit_glow.png", radius, radius, 0f, 1f, 0.54f * light, Color.WHITE);
            LonginiusImpulse.drawBeam("graphics/fx/starburst_glow1.png", radius, radius, 0f, 1f, light, Color.WHITE);
            if (glint > 0f) {
                LonginiusImpulse.drawBeam("graphics/fx/starburst_glow1.png", radius * 0.12f, radius * 1.7f,
                        0f, 1f, light * glint, Color.WHITE);
            }
        } finally {
            GL11.glPopMatrix();
            GL11.glPopAttrib();
        }
    }

    /** A clear strip through the screen center with a smooth falloff perpendicular to the shot. */
    static void renderShade(ViewportAPI view, float angle, float progress) {
        if (progress <= 0f) return;
        float halfW = view.getVisibleWidth() * 0.5f, halfH = view.getVisibleHeight() * 0.5f;
        double radians = Math.toRadians(angle);
        float x = halfW * (float) Math.abs(Math.sin(radians));
        float y = halfH * (float) Math.abs(Math.cos(radians));
        // Reach full shade by the midpoint of the two opposing screen edges.
        float edge = Math.max(x, y);
        if (edge <= 0f) return;
        float span = (float) Math.hypot(halfW, halfH);
        float alpha = EDGE_ALPHA * progress * view.getAlphaMult();
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_CURRENT_BIT | GL11.GL_LIGHTING_BIT);
        GL11.glPushMatrix();
        try {
            GL11.glTranslatef(view.getLLX() + halfW, view.getLLY() + halfH, 0f);
            GL11.glRotatef(angle, 0f, 0f, 1f);
            GL11.glDisable(GL11.GL_TEXTURE_2D);
            GL11.glDisable(GL11.GL_CULL_FACE);
            GL11.glEnable(GL11.GL_BLEND);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
            GL11.glShadeModel(GL11.GL_SMOOTH);
            GL11.glBegin(GL11.GL_QUAD_STRIP);
            for (int i = -33; i <= 33; i++) {
                float t = i / 32f;
                float offset = Math.abs(i) == 33 ? Math.copySign(x + y, t) : t * edge;
                float fade = smooth((Math.abs(t) - 0.18f) / 0.82f);
                GL11.glColor4f(0f, 0f, 0f, alpha * fade);
                GL11.glVertex2f(-span, offset);
                GL11.glVertex2f(span, offset);
            }
            GL11.glEnd();
        } finally {
            GL11.glPopMatrix();
            GL11.glPopAttrib();
        }
    }
}
