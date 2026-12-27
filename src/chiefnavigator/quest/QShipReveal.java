package chiefnavigator.quest;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.BattleAPI;
import com.fs.starfarer.api.combat.BaseEveryFrameCombatPlugin;
import com.fs.starfarer.api.combat.CollisionClass;
import com.fs.starfarer.api.combat.CombatEngineAPI;
import com.fs.starfarer.api.combat.CombatFleetManagerAPI;
import com.fs.starfarer.api.combat.DamageType;
import com.fs.starfarer.api.combat.ShipAPI;
import com.fs.starfarer.api.fleet.FleetMemberAPI;
import com.fs.starfarer.api.fleet.FleetMemberType;
import com.fs.starfarer.api.input.InputEventAPI;
import com.fs.starfarer.api.mission.FleetSide;
import com.fs.starfarer.api.util.Misc;
import java.awt.Color;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.lwjgl.util.vector.Vector2f;

/**
 * Springs a Task Force Peregrinus Q-ship convoy's decoys in a campaign battle, as the
 * Q-Ship Test mission does: when a player-side ship closes on a disguised freighter, or the
 * freighter takes hull damage, it blows apart and the Peregrini warship named in its
 * variant tag (HefQShipRouteManager) comes out of the debris.
 *
 * The freighter is destroyed for real, so the campaign records its loss as vanilla does.
 * The warship is combat-only, like the transverse jump-ins: it is not added to any campaign
 * fleet, and it is gone after the battle whether it survived or not.
 *
 * Added for one battle by PeregriniTransverseJump on the battle's first frame when a Q-ship
 * convoy is on the enemy side; removes itself when combat ends.
 */
public final class QShipReveal extends BaseEveryFrameCombatPlugin {
    /** Edge-to-edge distance at which a player-side ship springs a decoy. */
    static final float CONTACT_RANGE = 600f;
    /** A decoy below this hull level springs at once. */
    static final float DAMAGE_TRIGGER = 0.98f;
    /** The decoy's own death blast clears before the warship comes out of the debris. */
    static final float EMERGE_DELAY = 0.4f;
    private static final float REVEAL_FADE = 0.8f;
    private static final Color BLAST_COLOR = new Color(255, 170, 90, 255);
    private static final Color TEXT_COLOR = new Color(255, 200, 80, 255);

    private CombatEngineAPI engine;
    private final Set<ShipAPI> sprung = new HashSet<ShipAPI>();
    private final List<Emergence> emerging = new ArrayList<Emergence>();
    private final List<Reveal> reveals = new ArrayList<Reveal>();

    /** Adds the plugin to this battle when a Q-ship convoy is among the enemy fleets. */
    static void addIfNeeded(CombatEngineAPI engine, BattleAPI battle) {
        if (engine != null && HefQShipRouteManager.hasConvoy(battle)) engine.addPlugin(new QShipReveal());
    }

    @Override
    public void init(CombatEngineAPI engine) {
        this.engine = engine;
    }

    @Override
    public void advance(float amount, List<InputEventAPI> events) {
        if (engine == null || engine.isPaused()) return;
        if (engine.isCombatOver()) {
            engine.removePlugin(this);
            return;
        }
        try {
            step(amount);
        } catch (RuntimeException | LinkageError failure) {
            Global.getLogger(QShipReveal.class).warn("Q-ship reveal failed", failure);
            engine.removePlugin(this);
        }
    }

    private void step(float amount) {
        for (ShipAPI decoy : new ArrayList<ShipAPI>(engine.getShips())) {
            if (decoy.getOwner() != 1 || !decoy.isAlive() || decoy.isHulk() || decoy.isFighter()) continue;
            if (sprung.contains(decoy)) continue;
            String warship = HefQShipRouteManager.warshipFor(decoy.getVariant());
            if (warship == null) continue;
            if (decoy.getHullLevel() < DAMAGE_TRIGGER || hasContact(decoy)) {
                sprung.add(decoy);
                spring(decoy, warship);
            }
        }

        for (Emergence emergence : new ArrayList<Emergence>(emerging)) {
            emergence.t += amount;
            if (emergence.t < EMERGE_DELAY) continue;
            emerging.remove(emergence);
            // The shell's hulk would sit on top of the warship; its loss is already recorded.
            if (engine.isEntityInPlay(emergence.decoy)) engine.removeEntity(emergence.decoy);
            emerge(emergence);
        }

        for (Reveal reveal : reveals) {
            if (reveal.done) continue;
            reveal.t += amount;
            float fade = Math.min(1f, reveal.t / REVEAL_FADE);
            reveal.ship.setJitter(reveal, BLAST_COLOR, 1f - fade, 3, 0f, 20f * (1f - fade));
            if (fade >= 1f) reveal.done = true;
        }
    }

    private boolean hasContact(ShipAPI decoy) {
        for (ShipAPI ship : engine.getShips()) {
            if (ship.getOwner() != 0 || !ship.isAlive() || ship.isHulk() || ship.isFighter()) continue;
            float edge = Misc.getDistance(ship.getLocation(), decoy.getLocation())
                    - ship.getCollisionRadius() - decoy.getCollisionRadius();
            if (edge < CONTACT_RANGE) return true;
        }
        return false;
    }

    /** The decoy shell blows apart; the warship comes out after EMERGE_DELAY. */
    private void spring(ShipAPI decoy, String warship) {
        Vector2f loc = new Vector2f(decoy.getLocation());
        Vector2f vel = new Vector2f(decoy.getVelocity());
        float radius = decoy.getCollisionRadius();

        engine.spawnExplosion(loc, vel, BLAST_COLOR, radius * 2.5f, 1.2f);
        engine.addSmoothParticle(loc, vel, radius * 5f, 1f, 0.05f, 0.5f, Color.white);
        for (int i = 0; i < 14; i++) {
            Vector2f debrisVel = Misc.getUnitVectorAtDegreeAngle((float) (Math.random() * 360f));
            debrisVel.scale(100f + (float) Math.random() * 250f);
            Vector2f.add(debrisVel, vel, debrisVel);
            engine.addNebulaParticle(loc, debrisVel, radius * (0.5f + (float) Math.random()),
                    2f, 0.1f, 0.3f, 1.5f + (float) Math.random(), new Color(90, 80, 70, 170));
        }
        // Hull plating from the shell, thrown in all directions (vanilla combat debris).
        engine.spawnDebrisSmall(loc, vel, 30, 0f, 360f, 60f, 260f, 720f);
        engine.spawnDebrisMedium(loc, vel, 14, 0f, 360f, 40f, 180f, 360f);
        engine.spawnDebrisLarge(loc, vel, 5, 0f, 360f, 20f, 100f, 180f);

        HefIntercepts.report(engine, HefIntercepts.QSHIP, decoy.getName());
        emerging.add(new Emergence(decoy, warship, loc, vel, decoy.getFacing(), decoy.getName()));
        // Destroyed for real, so vanilla records the freighter as lost.
        decoy.setCollisionClass(CollisionClass.NONE);
        engine.applyDamage(decoy, loc, decoy.getMaxHitpoints() * 100f + 1000000f,
                DamageType.HIGH_EXPLOSIVE, 0f, true, false, null, false);
    }

    /** The warship comes out on the decoy's heading: combat-only, at maximum CR. */
    private void emerge(Emergence emergence) {
        CombatFleetManagerAPI fleet = engine.getFleetManager(FleetSide.ENEMY);
        FleetMemberAPI member = Global.getFactory().createFleetMember(FleetMemberType.SHIP, emergence.warship);
        member.setOwner(fleet.getOwner());
        if (emergence.name != null) member.setShipName(emergence.name);
        HefStrikeWings.fillCrew(member);
        member.getRepairTracker().setCR(member.getRepairTracker().getMaxCR());
        boolean suppressed = fleet.isSuppressDeploymentMessages();
        fleet.setSuppressDeploymentMessages(true);
        ShipAPI ship;
        try {
            ship = fleet.spawnFleetMember(member, emergence.loc, emergence.facing, 0f);
        } finally {
            fleet.setSuppressDeploymentMessages(suppressed);
        }
        if (ship == null) return;
        ship.getVelocity().set(emergence.vel);
        reveals.add(new Reveal(ship));
        engine.addFloatingText(emergence.loc, "Q-ship revealed", 28f, TEXT_COLOR, ship, 0f, 0f);
        engine.getCombatUI().addMessage(1, new Object[] {
                TEXT_COLOR, emergence.name != null ? emergence.name : "A freighter",
                Misc.getTextColor(), " was a Q-ship: ",
                TEXT_COLOR, ship.getHullSpec().getHullName(), Misc.getTextColor(), "." });
    }

    /** A sprung decoy waiting for its warship to come out. */
    private static final class Emergence {
        final ShipAPI decoy;
        final String warship;
        final Vector2f loc;
        final Vector2f vel;
        final float facing;
        final String name;
        float t = 0f;

        Emergence(ShipAPI decoy, String warship, Vector2f loc, Vector2f vel, float facing, String name) {
            this.decoy = decoy;
            this.warship = warship;
            this.loc = loc;
            this.vel = vel;
            this.facing = facing;
            this.name = name;
        }
    }

    /** A freshly revealed warship shaking off its decoy shell. */
    private static final class Reveal {
        final ShipAPI ship;
        float t = 0f;
        boolean done = false;

        Reveal(ShipAPI ship) {
            this.ship = ship;
        }
    }
}
