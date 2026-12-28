package chiefnavigator.systems;

import chiefnavigator.weapons.LonginiusCharge;
import chiefnavigator.weapons.LonginiusTime;
import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.combat.BaseCombatLayeredRenderingPlugin;
import com.fs.starfarer.api.combat.CombatEngineAPI;
import com.fs.starfarer.api.combat.CombatEngineLayers;
import com.fs.starfarer.api.combat.CombatEntityAPI;
import com.fs.starfarer.api.combat.MutableShipStatsAPI;
import com.fs.starfarer.api.combat.ShipAPI;
import com.fs.starfarer.api.combat.ShipSystemAPI;
import com.fs.starfarer.api.combat.ViewportAPI;
import com.fs.starfarer.api.impl.combat.BaseShipSystemScript;
import com.fs.starfarer.api.plugins.ShipSystemStatsScript.State;
import java.util.EnumSet;
import org.lwjgl.opengl.GL11;

/** Stops local combat time while leaving the activating Facet synchronized. */
public final class OmegaTimeFreezeSystem extends BaseShipSystemScript {
    private static final String TIME_KEY = "chief_navigator_omega_time_freeze_system";
    private static final String VISUAL_KEY = "chief_navigator_omega_time_freeze_visual";
    private static final String EFFECT_KEY = "chief_navigator_omega_time_freeze_level";
    private static final String SOUND_KEY = "chief_navigator_omega_time_freeze_sound_played";
    private static final String IMMUNITY_VISUAL_KEY =
            "chief_navigator_omega_time_freeze_immune";
    private static final String AMATERASU_HULL_ID = "zea_boss_amaterasu";
    private static final float MIN_TIME_MULT = 0.01f;
    private ShipAPI temporalShellImmune;
    private boolean stopped;

    @Override
    public void apply(MutableShipStatsAPI stats, String id, State state, float effectLevel) {
        if (stats == null || !(stats.getEntity() instanceof ShipAPI)) return;
        CombatEngineAPI engine = Global.getCombatEngine();
        if (engine == null) return;

        ShipAPI source = (ShipAPI) stats.getEntity();
        if (!source.isAlive() || source.isHulk()) {
            unapply(stats, id);
            return;
        }
        if (effectLevel > 0f && !source.getCustomData().containsKey(SOUND_KEY)) {
            LonginiusTime.playSlowdownSound();
            source.setCustomData(SOUND_KEY, Boolean.TRUE);
        }
        // Charge-up and recovery only fade the display. The five active seconds
        // belong to the Facet's clock, which stays synchronized with real time.
        source.setCustomData(EFFECT_KEY, effectLevel);
        if (!source.getCustomData().containsKey(VISUAL_KEY)) {
            engine.addLayeredRenderingPlugin(new TimeFreezeDimming(source, engine));
            source.setCustomData(VISUAL_KEY, Boolean.TRUE);
        }
        if (state != State.ACTIVE) {
            if (state == State.OUT) releaseTime(stats, engine);
            return;
        }
        if (!stopped) {
            stopped = true;
            // Clear each refire timer once, leaving live charges, bursts and ammo alone.
            for (var weapon : source.getAllWeapons()) {
                if (weapon.getCooldownRemaining() > 0f) weapon.setRemainingCooldownTo(0f);
            }
        }
        engine.getTimeMult().modifyMult(TIME_KEY, MIN_TIME_MULT);
        // Temporal Shell also changes global time. The Sword manages its own paired clocks.
        synchronizeShip(source, engine);

        ShipAPI flagship = engine.getPlayerShip();
        if (temporalShellImmune == null && hasActiveTemporalShell(flagship)) {
            temporalShellImmune = flagship;
            temporalShellImmune.setCustomData(IMMUNITY_VISUAL_KEY, Boolean.TRUE);
        }
        if (temporalShellImmune != null && temporalShellImmune.isAlive()
                && !temporalShellImmune.isHulk()) {
            // Cancel this freeze's multiplier directly. Temporal Shell's own
            // local/global pair then cancels itself without modifier-order risk.
            temporalShellImmune.getMutableStats().getTimeMult().modifyMult(
                    TIME_KEY, 1f / MIN_TIME_MULT);
        }
        for (ShipAPI candidate : engine.getShips()) {
            if (isAmaterasu(candidate)) cancelGlobalSlowdown(candidate, engine);
        }
    }

    @Override
    public void unapply(MutableShipStatsAPI stats, String id) {
        releaseTime(stats, Global.getCombatEngine());
        if (stats != null && stats.getEntity() instanceof ShipAPI source) {
            source.setCustomData(EFFECT_KEY, 0f);
            source.removeCustomData(SOUND_KEY);
        }
    }

    private void releaseTime(MutableShipStatsAPI stats, CombatEngineAPI engine) {
        if (!stopped) return;
        stopped = false;
        if (engine != null) {
            engine.getTimeMult().unmodify(TIME_KEY);
            ShipAPI flagship = engine.getPlayerShip();
            if (flagship != null) flagship.getMutableStats().getTimeMult().unmodify(TIME_KEY);
            if (temporalShellImmune != null) {
                temporalShellImmune.getMutableStats().getTimeMult().unmodify(TIME_KEY);
                temporalShellImmune.removeCustomData(IMMUNITY_VISUAL_KEY);
                temporalShellImmune = null;
            }
            for (ShipAPI candidate : engine.getShips()) {
                if (isAmaterasu(candidate)) {
                    candidate.getMutableStats().getTimeMult().unmodify(TIME_KEY);
                }
            }
        }
        if (stats != null) stats.getTimeMult().unmodify(TIME_KEY);
    }

    @Override
    public StatusData getStatusData(int index, State state, float effectLevel) {
        if (index != 0) return null;
        return new StatusData("local time arrested", false);
    }

    private static boolean hasActiveTemporalShell(ShipAPI ship) {
        if (ship == null) return false;
        ShipSystemAPI system = ship.getSystem();
        if (system == null || !"temporalshell".equals(system.getId())) return false;
        ShipSystemAPI.SystemState state = system.getState();
        return system.isOn() || system.isActive() || system.isChargeup()
                || system.isChargedown()
                || state == ShipSystemAPI.SystemState.IN
                || state == ShipSystemAPI.SystemState.ACTIVE
                || state == ShipSystemAPI.SystemState.OUT;
    }

    private static boolean isAmaterasu(ShipAPI ship) {
        return ship != null && ship.getHullSpec() != null
                && AMATERASU_HULL_ID.equals(ship.getHullSpec().getBaseHullId());
    }

    private static void synchronizeShip(ShipAPI ship, CombatEngineAPI engine) {
        if (ship == null) return;
        ship.getMutableStats().getTimeMult().unmodify(TIME_KEY);
        float otherLocalMult = LonginiusTime.withoutSword(ship.getMutableStats().getTimeMult());
        float aggregateGlobalMult = LonginiusTime.withoutSword(engine.getTimeMult());
        float netWithoutCorrection = otherLocalMult * aggregateGlobalMult;
        if (netWithoutCorrection > 0.000001f) {
            ship.getMutableStats().getTimeMult().modifyMult(
                    TIME_KEY, 1f / netWithoutCorrection);
        }
    }

    private static void cancelGlobalSlowdown(ShipAPI ship, CombatEngineAPI engine) {
        ship.getMutableStats().getTimeMult().unmodify(TIME_KEY);
        float aggregateGlobalMult = LonginiusTime.withoutSword(engine.getTimeMult());
        if (aggregateGlobalMult > 0.000001f) {
            ship.getMutableStats().getTimeMult().modifyMult(
                    TIME_KEY, 1f / aggregateGlobalMult);
        }
    }

    /** Darkens the combat world while leaving the HUD readable. */
    private final class TimeFreezeDimming extends BaseCombatLayeredRenderingPlugin {
        private final ShipAPI source;
        private final CombatEngineAPI engine;

        private TimeFreezeDimming(ShipAPI source, CombatEngineAPI engine) {
            this.source = source;
            this.engine = engine;
        }

        @Override
        public void init(CombatEntityAPI entity) {
            super.init(entity);
            if (this.entity != null) this.entity.getLocation().set(source.getLocation());
        }

        @Override
        public void advance(float amount) {
            if (isExpired()) {
                releaseTime(source.getMutableStats(), engine);
            } else if (entity != null) {
                entity.getLocation().set(source.getLocation());
            }
        }

        @Override
        public void cleanup() {
            releaseTime(source.getMutableStats(), engine);
        }

        @Override
        public boolean isExpired() {
            return !source.isAlive() || source.isHulk() || !engine.isEntityInPlay(source);
        }

        @Override
        public float getRenderRadius() {
            return Float.MAX_VALUE;
        }

        @Override
        public EnumSet<CombatEngineLayers> getActiveLayers() {
            return EnumSet.of(CombatEngineLayers.JUST_BELOW_WIDGETS);
        }

        @Override
        public void render(CombatEngineLayers layer, ViewportAPI viewport) {
            if (layer != CombatEngineLayers.JUST_BELOW_WIDGETS || isExpired()) return;
            Object value = source.getCustomData().get(EFFECT_KEY);
            float effectLevel = value instanceof Number ? ((Number) value).floatValue() : 0f;
            if (effectLevel <= 0f) return;
            float opacity = LonginiusCharge.freezeOpacity(engine, 0.80f * effectLevel);
            if (opacity <= 0f) return;

            float left = viewport.getLLX();
            float bottom = viewport.getLLY();
            float right = left + viewport.getVisibleWidth();
            float top = bottom + viewport.getVisibleHeight();
            GL11.glPushAttrib(GL11.GL_ALL_ATTRIB_BITS);
            GL11.glDisable(GL11.GL_TEXTURE_2D);
            GL11.glEnable(GL11.GL_BLEND);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
            GL11.glColor4f(0.015f, 0.025f, 0.06f, opacity);
            GL11.glBegin(GL11.GL_QUADS);
            GL11.glVertex2f(left, bottom);
            GL11.glVertex2f(right, bottom);
            GL11.glVertex2f(right, top);
            GL11.glVertex2f(left, top);
            GL11.glEnd();
            GL11.glPopAttrib();

            renderShipAboveOverlay(source);
            ShipAPI flagship = engine.getPlayerShip();
            if (flagship != source && flagship != null
                    && (flagship.getCustomData().containsKey(IMMUNITY_VISUAL_KEY)
                            || hasActiveTemporalShell(flagship))) {
                renderShipAboveOverlay(flagship);
            }
        }

        private void renderShipAboveOverlay(ShipAPI ship) {
            if (ship == null || ship.getSpriteAPI() == null || !ship.isAlive()) return;
            ship.getSpriteAPI().renderAtCenter(ship.getLocation().x, ship.getLocation().y);
        }
    }
}
