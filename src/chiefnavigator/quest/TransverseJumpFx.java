package chiefnavigator.quest;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.combat.CombatEngineAPI;
import com.fs.starfarer.api.combat.CombatFleetManagerAPI;
import com.fs.starfarer.api.combat.ShipAPI;
import com.fs.starfarer.api.fleet.FleetMemberAPI;
import com.fs.starfarer.api.mission.FleetSide;
import com.fs.starfarer.api.util.Misc;
import java.awt.Color;
import org.lwjgl.util.vector.Vector2f;

/**
 * Task Force Peregrinus's transverse jump effect for the jump-in ambush
 * (PeregriniTransverseJump): a purple rift that grows for six seconds, the ship spawned
 * through vanilla spawnFleetMember with a flash and the jump-point sounds, then a short
 * fade-in.
 */
final class TransverseJumpFx {
    static final float RIFT_TIME = 6f;
    static final float FADE_IN_TIME = 1.2f;
    /** How often the rift adds particles while it opens. */
    static final float PARTICLE_INTERVAL = 0.08f;
    static final Color RIFT_COLOR = new Color(140, 50, 255, 255);
    static final Color CORE_COLOR = new Color(235, 215, 255, 255);

    private TransverseJumpFx() {
    }

    /** One burst of the opening rift; progress runs from 0 to 1. */
    static void riftParticles(CombatEngineAPI engine, Vector2f loc, float progress) {
        float size = 80f + 220f * progress;
        engine.addSwirlyNebulaParticle(loc, new Vector2f(), size, 1.6f, 0.3f, 0.3f,
                0.6f, Misc.setAlpha(RIFT_COLOR, (int) (90 + 120 * progress)), true);
        engine.addNegativeParticle(loc, new Vector2f(), size * 0.6f, 0.4f, 0.4f,
                new Color(255, 255, 255, 160));
        if (Math.random() < 0.35f + 0.5f * progress) {
            Vector2f from = Misc.getUnitVectorAtDegreeAngle((float) (Math.random() * 360f));
            from.scale(size * 1.3f);
            Vector2f.add(from, loc, from);
            engine.spawnEmpArcVisual(from, null, loc, null, 6f, RIFT_COLOR, CORE_COLOR);
        }
    }

    /**
     * The ship comes through the rift: spawned on the enemy side at its maximum CR, invisible
     * and moving forward, with the arrival flash. Null if vanilla does not spawn it.
     */
    static ShipAPI arrive(CombatEngineAPI engine, FleetMemberAPI member, Vector2f loc, float facing) {
        CombatFleetManagerAPI fleet = engine.getFleetManager(FleetSide.ENEMY);
        member.setOwner(fleet.getOwner());
        member.getRepairTracker().setCR(member.getRepairTracker().getMaxCR());
        boolean suppressed = fleet.isSuppressDeploymentMessages();
        fleet.setSuppressDeploymentMessages(true);
        ShipAPI ship;
        try {
            ship = fleet.spawnFleetMember(member, loc, facing, 0f);
        } finally {
            fleet.setSuppressDeploymentMessages(suppressed);
        }
        if (ship == null) return null;
        ship.setExtraAlphaMult(0f);
        Vector2f push = Misc.getUnitVectorAtDegreeAngle(facing);
        push.scale(250f);
        ship.getVelocity().set(push);
        burst(engine, loc, ship.getCollisionRadius(), ship);
        return ship;
    }

    /** The flash, sparks and sounds of a ship passing through the rift. */
    static void burst(CombatEngineAPI engine, Vector2f loc, float radius, ShipAPI ship) {
        engine.addSmoothParticle(loc, new Vector2f(), radius * 6f, 1f, 0.05f, 0.6f, CORE_COLOR);
        engine.addHitParticle(loc, new Vector2f(), radius * 3f, 1f, 0.4f, RIFT_COLOR);
        for (int i = 0; i < 8; i++) {
            Vector2f vel = Misc.getUnitVectorAtDegreeAngle((float) (Math.random() * 360f));
            vel.scale(80f + (float) Math.random() * 160f);
            engine.addNebulaParticle(loc, vel, radius * 1.5f, 2f, 0.1f, 0.3f, 1.4f,
                    Misc.setAlpha(RIFT_COLOR, 140));
        }
        for (int i = 0; i < 6; i++) {
            Vector2f to = Misc.getUnitVectorAtDegreeAngle((float) (Math.random() * 360f));
            to.scale(radius * 2.5f);
            Vector2f.add(to, loc, to);
            engine.spawnEmpArcVisual(loc, ship, to, null, 8f, RIFT_COLOR, CORE_COLOR);
        }
        playJumpSound("jump_point_open", 1f);
        playJumpSound("jump_point_close", 0.8f);
        engine.addFloatingText(loc, "Transverse jump", 28f, RIFT_COLOR, ship, 0f, 0f);
    }

    /** Fades the ship in after it arrives; true once it is fully visible. */
    static boolean fadeIn(ShipAPI ship, Object key, float sinceArrival) {
        float fade = Math.min(1f, sinceArrival / FADE_IN_TIME);
        ship.setExtraAlphaMult(fade);
        ship.setJitter(key, RIFT_COLOR, 1f - fade, 4, 0f, 30f * (1f - fade));
        if (fade >= 1f) {
            ship.setExtraAlphaMult(1f);
            return true;
        }
        return false;
    }

    /** Three copies at once: triple loudness where one sound's volume is capped at 1. */
    static void playJumpSound(String id, float volume) {
        for (int i = 0; i < 3; i++) Global.getSoundPlayer().playUISound(id, 1f, volume);
    }
}
