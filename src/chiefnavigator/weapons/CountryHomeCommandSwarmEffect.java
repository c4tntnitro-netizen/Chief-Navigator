package chiefnavigator.weapons;

import java.awt.Color;
import java.util.ArrayList;
import java.util.List;

import org.lwjgl.util.vector.Vector2f;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.combat.AutofireAIPlugin;
import com.fs.starfarer.api.combat.BaseEveryFrameCombatPlugin;
import com.fs.starfarer.api.combat.CombatEngineAPI;
import com.fs.starfarer.api.combat.CombatFleetManagerAPI;
import com.fs.starfarer.api.combat.DamagingProjectileAPI;
import com.fs.starfarer.api.combat.FighterLaunchBayAPI;
import com.fs.starfarer.api.combat.FighterWingAPI;
import com.fs.starfarer.api.combat.OnFireEffectPlugin;
import com.fs.starfarer.api.combat.ShipAPI;
import com.fs.starfarer.api.combat.WeaponAPI;
import com.fs.starfarer.api.combat.WeaponGroupAPI;
import com.fs.starfarer.api.graphics.SpriteAPI;
import com.fs.starfarer.api.impl.combat.dweller.DwellerShroud;
import com.fs.starfarer.api.impl.combat.threat.FragmentSwarmHullmod;
import com.fs.starfarer.api.impl.combat.threat.RoilingSwarmEffect;
import com.fs.starfarer.api.impl.combat.threat.RoilingSwarmEffect.RoilingSwarmParams;
import com.fs.starfarer.api.impl.combat.threat.RoilingSwarmEffect.SwarmMember;
import com.fs.starfarer.api.impl.combat.threat.SwarmLauncherEffect;
import com.fs.starfarer.api.impl.combat.threat.ThreatSwarmAI;
import com.fs.starfarer.api.impl.combat.threat.VoltaicDischargeOnFireEffect;
import com.fs.starfarer.api.input.InputEventAPI;
import com.fs.starfarer.api.util.Misc;

/**
 * Country Home's built-in launcher sends out one command swarm per charge, with at most
 * two from each launcher alive at once (CountryHomeCommandSwarmLimit holds its fire).
 *
 * A command swarm is a vanilla Attack Swarm, launched the way SwarmLauncherEffect.onFire
 * launches them and flown by the vanilla swarm AI. It brings its own fifty fragments, lit
 * bright teal; Country Home's cloud and its other swarms are left alone.
 *
 * While it lives, enemy Attack Swarms within 500 units of it change sides: a fresh Attack
 * Swarm of Country Home's side takes over their fragments, the enemy body is removed the
 * way boarding pods remove a fighter, and the new swarm fights for Country Home for
 * 20 seconds before its fragments scatter.
 */
public final class CountryHomeCommandSwarmEffect implements OnFireEffectPlugin {
    public static final float FLIP_RADIUS = 500f;
    public static final float FLIPPED_LIFETIME = 20f;
    private static final String SHARED_TARGET_KEY = "SharedSwarmWingData";
    private static final String SPRITE_CAT = "misc";
    private static final String SPRITE_KEY = "chief_navigator_country_home_fragments";
    /** Vanilla fragments glow yellow; this is the teal counterpart, at half strength. */
    public static final Color COMMAND_TEAL = new Color(60, 255, 210, 128);
    private static final Color COMMAND_CORE = new Color(255, 255, 255, 128);
    /** Looser than an Attack Swarm's 20, so its lit fragments do not merge into one ball. */
    private static final float COMMAND_SPREAD = 60f;
    private static final float FLIP_CHECK = 0.1f;

    @Override
    public void onFire(DamagingProjectileAPI projectile, WeaponAPI weapon, CombatEngineAPI engine) {
        ShipAPI ship = weapon == null ? null : weapon.getShip();
        if (ship == null || projectile == null || engine == null) return;
        int owner = projectile.getOwner();
        ShipAPI target = findTarget(ship, weapon, projectile, engine);
        ShipAPI swarm = spawnSwarm(engine, owner, ship, projectile.getLocation(), projectile.getFacing());
        engine.removeEntity(projectile);
        if (swarm == null) return;

        Vector2f takeoff = Misc.getUnitVectorAtDegreeAngle(projectile.getFacing());
        takeoff.scale(swarm.getMaxSpeed());
        Vector2f.add(swarm.getVelocity(), takeoff, swarm.getVelocity());
        RoilingSwarmParams params = RoilingSwarmEffect.getSwarmFor(swarm).getParams();
        params.withInitialMembers = true; // its own fragments
        params.maxOffset = COMMAND_SPREAD;
        setTarget(swarm, target);
        CountryHomeCommandSwarmLimit.alive(weapon, engine).add(swarm);
        engine.addPlugin(new CommandSwarm(swarm, ship, owner));
    }

    public static boolean isEnemyShip(ShipAPI s, int owner) {
        return s != null && s.isAlive() && !s.isHulk() && !s.isFighter()
                && s.getOwner() != owner && s.getOwner() != 100;
    }

    // Swarms steer independently of the broadside mounts. Measure range between hulls
    // as Command Arc does, and use the same selection rule at trigger and launch.
    static ShipAPI findAITarget(ShipAPI ship, WeaponAPI weapon, CombatEngineAPI engine) {
        float range = weapon.getRange() + ship.getCollisionRadius();
        ShipAPI selected = ship.getShipTarget();
        if (targetDistance(ship, selected, range, engine) <= range) return selected;

        ShipAPI best = null;
        for (ShipAPI other : engine.getShips()) {
            float distance = targetDistance(ship, other, range, engine);
            if (distance <= range) {
                best = other;
                range = distance;
            }
        }
        return best;
    }

    private static float targetDistance(ShipAPI ship, ShipAPI other, float range, CombatEngineAPI engine) {
        if (!isEnemyShip(other, ship.getOwner()) || other.isPhased() || other.isShuttlePod()
                || !other.isTargetable()) return Float.POSITIVE_INFINITY;
        float distance = Misc.getDistance(ship.getLocation(), other.getLocation()) - other.getCollisionRadius();
        if (distance > range || !engine.isEntityInPlay(other) || !engine.isAwareOf(ship.getOwner(), other)) {
            return Float.POSITIVE_INFINITY;
        }
        return distance;
    }

    static ShipAPI findTarget(ShipAPI ship, WeaponAPI weapon, DamagingProjectileAPI projectile, CombatEngineAPI engine) {
        if (ship.getShipAI() != null) return findAITarget(ship, weapon, engine);
        int owner = projectile.getOwner();
        WeaponGroupAPI group = ship.getWeaponGroupFor(weapon);
        AutofireAIPlugin autofire = group == null ? null : group.getAutofirePlugin(weapon);
        ShipAPI target = autofire == null ? null : autofire.getTargetShip();
        if (isEnemyShip(target, owner)) return target;
        target = ship.getShipTarget();
        if (isEnemyShip(target, owner)) return target;

        // Nothing selected: the nearest enemy ship along the shot's line.
        ShipAPI best = null;
        float bestDist = weapon.getRange() + FLIP_RADIUS;
        for (ShipAPI s : engine.getShips()) {
            if (!isEnemyShip(s, owner)) continue;
            float angle = Misc.getAngleInDegrees(projectile.getLocation(), s.getLocation());
            if (Misc.getAngleDiff(angle, projectile.getFacing()) > 30f) continue;
            float dist = Misc.getDistance(projectile.getLocation(), s.getLocation());
            if (dist < bestDist) {
                best = s;
                bestDist = dist;
            }
        }
        return best;
    }

    public static void setTarget(ShipAPI swarm, ShipAPI target) {
        if (swarm == null || target == null || swarm.getWing() == null) return;
        Object data = swarm.getWing().getCustomData().get(SHARED_TARGET_KEY);
        ThreatSwarmAI.SharedSwarmWingData shared;
        if (data instanceof ThreatSwarmAI.SharedSwarmWingData) {
            shared = (ThreatSwarmAI.SharedSwarmWingData) data;
        } else {
            shared = new ThreatSwarmAI.SharedSwarmWingData();
            swarm.getWing().getCustomData().put(SHARED_TARGET_KEY, shared);
        }
        shared.target = target;
    }

    private static ShipAPI getTarget(ShipAPI swarm) {
        Object data = swarm.getWing() == null ? null : swarm.getWing().getCustomData().get(SHARED_TARGET_KEY);
        return data instanceof ThreatSwarmAI.SharedSwarmWingData ? ((ThreatSwarmAI.SharedSwarmWingData) data).target : null;
    }

    /** A vanilla Attack Swarm on Country Home's side, set up as SwarmLauncherEffect.onFire does. */
    public static ShipAPI spawnSwarm(CombatEngineAPI engine, int owner, ShipAPI source, Vector2f loc, float facing) {
        CombatFleetManagerAPI manager = engine.getFleetManager(owner);
        if (manager == null) return null;
        boolean suppressed = manager.isSuppressDeploymentMessages();
        manager.setSuppressDeploymentMessages(true);
        ShipAPI leader;
        try {
            leader = manager.spawnShipOrWing(SwarmLauncherEffect.ATTACK_SWARM_WING, loc, facing, 0f, null);
        } finally {
            manager.setSuppressDeploymentMessages(suppressed);
        }
        if (leader == null || leader.getWing() == null) return null;
        leader.getWing().setSourceShip(source);
        for (ShipAPI member : leader.getWing().getWingMembers()) {
            member.setDoNotRender(true);
            member.setExplosionScale(0f);
            member.setHulkChanceOverride(0f);
            member.setImpactVolumeMult(SwarmLauncherEffect.IMPACT_VOLUME_MULT);
            member.getArmorGrid().clearComponentMap();
        }
        RoilingSwarmEffect swarm = FragmentSwarmHullmod.createSwarmFor(leader);
        // Exactly the fragments it is given: no free initial fill.
        swarm.getParams().withInitialMembers = false;
        swarm.getParams().spriteCat = SPRITE_CAT;
        swarm.getParams().spriteKey = SPRITE_KEY;
        // Fragments of this sheet stay out of vanilla's swaps between swarms.
        RoilingSwarmEffect.getExchangeMap().remove(swarm.getParams().memberExchangeClass, swarm);
        swarm.getParams().memberExchangeClass = null;
        return leader;
    }

    static boolean isFlippable(ShipAPI s, int owner) {
        if (s == null || !s.isFighter() || !s.isAlive() || s.isHulk()) return false;
        if (s.getOwner() == owner || s.getOwner() == 100) return false;
        if (s.getHullSpec() == null || !SwarmLauncherEffect.ATTACK_SWARM_HULL.equals(s.getHullSpec().getBaseHullId())) return false;
        return !ThreatSwarmAI.isConstructionSwarm(s) && !ThreatSwarmAI.isReclamationSwarm(s);
    }

    static void resprite(RoilingSwarmEffect swarm) {
        for (SwarmMember member : swarm.getMembers()) {
            SpriteAPI sprite = Global.getSettings().getSprite(SPRITE_CAT, SPRITE_KEY);
            sprite.setTexWidth(0.25f);
            sprite.setTexHeight(0.25f);
            sprite.setTexX(Misc.random.nextInt(4) * 0.25f);
            sprite.setTexY(Misc.random.nextInt(4) * 0.25f);
            sprite.setNormalBlend();
            member.sprite = sprite;
        }
    }

    /** Lights one command swarm, flips enemy swarms near it, then retires the ones it flipped. */
    static final class CommandSwarm extends BaseEveryFrameCombatPlugin {
        private final ShipAPI swarm;
        private final ShipAPI source;
        private final int owner;
        private final List<ShipAPI> flipped = new ArrayList<>();
        private final List<Float> remaining = new ArrayList<>();
        private float sinceFlipCheck = FLIP_CHECK;

        CommandSwarm(ShipAPI swarm, ShipAPI source, int owner) {
            this.swarm = swarm;
            this.source = source;
            this.owner = owner;
        }

        @Override
        public void advance(float amount, List<InputEventAPI> events) {
            CombatEngineAPI engine = Global.getCombatEngine();
            if (engine == null || engine.isPaused()) return;
            light();
            boolean alive = swarm.isAlive() && engine.isEntityInPlay(swarm);
            sinceFlipCheck += amount;
            if (alive && sinceFlipCheck >= FLIP_CHECK) {
                sinceFlipCheck = 0f;
                flipNear(engine, swarm.getLocation());
            }
            for (int i = flipped.size() - 1; i >= 0; i--) {
                float left = remaining.get(i) - amount;
                ShipAPI s = flipped.get(i);
                if (left <= 0f || !s.isAlive() || !engine.isEntityInPlay(s)) {
                    retire(engine, s);
                    flipped.remove(i);
                    remaining.remove(i);
                } else {
                    remaining.set(i, left);
                }
            }
            if (!alive && flipped.isEmpty()) engine.removePlugin(this);
        }

        /**
         * Every fragment keeps a small teal glow. The swarm sets its glow from its weapons
         * each frame; the engine runs this afterwards, before drawing.
         */
        private void light() {
            RoilingSwarmEffect cloud = RoilingSwarmEffect.getSwarmFor(swarm);
            if (cloud == null || VoltaicDischargeOnFireEffect.isSwarmPhaseMode(swarm)) return;
            RoilingSwarmParams params = cloud.getParams();
            params.flashFringeColor = COMMAND_TEAL;
            params.flashCoreColor = COMMAND_CORE;
            params.flashRadius = 20f;
            params.flashCoreRadiusMult = 0.2f;
            for (SwarmMember p : cloud.getMembers()) {
                p.flash();
                p.flash.setBounceDown(false); // stays lit
            }
        }

        private void flipNear(CombatEngineAPI engine, Vector2f at) {
            List<ShipAPI> found = new ArrayList<>();
            for (ShipAPI s : engine.getShips()) {
                if (!isFlippable(s, owner)) continue;
                if (Misc.getDistance(at, s.getLocation()) <= FLIP_RADIUS) found.add(s);
            }
            for (ShipAPI enemy : found) flip(engine, enemy);
        }

        private void flip(CombatEngineAPI engine, ShipAPI enemy) {
            ShipAPI mine = spawnSwarm(engine, owner, source, enemy.getLocation(), enemy.getFacing());
            if (mine == null) return;
            mine.getVelocity().set(enemy.getVelocity());
            RoilingSwarmEffect theirs = RoilingSwarmEffect.getSwarmFor(enemy);
            if (theirs != null && !(theirs instanceof DwellerShroud)) {
                resprite(theirs);
                theirs.transferMembersTo(RoilingSwarmEffect.getSwarmFor(mine), theirs.getMembers().size());
            }

            // Remove the enemy body the way a boarding pod leaves its wing: the
            // bay (if any) counts it as lost and the wing drops it.
            FighterWingAPI wing = enemy.getWing();
            if (wing != null) {
                FighterLaunchBayAPI bay = wing.getSource();
                wing.removeMember(enemy);
                if (bay != null) bay.setNumLost(bay.getNumLost() + 1);
                if (wing.getWingMembers().isEmpty()) {
                    CombatFleetManagerAPI manager = engine.getFleetManager(enemy.getOwner());
                    if (manager != null) manager.removeDeployed(wing, false);
                }
            }
            engine.removeEntity(enemy);

            setTarget(mine, getTarget(swarm));
            flipped.add(mine);
            remaining.add(FLIPPED_LIFETIME);
        }
    }

    /** Scatter its fragments and take the body out, as the Exodus swarms retire. */
    public static void retire(CombatEngineAPI engine, ShipAPI swarm) {
        RoilingSwarmEffect cloud = RoilingSwarmEffect.getSwarmFor(swarm);
        if (cloud != null) cloud.setForceDespawn(true);
        if (!engine.isEntityInPlay(swarm)) return;
        FighterWingAPI wing = swarm.getWing();
        CombatFleetManagerAPI manager = engine.getFleetManager(swarm.getOwner());
        if (manager != null && wing != null && wing.getWingMembers().size() <= 1) {
            manager.removeDeployed(wing, true);
        } else {
            if (wing != null) wing.removeMember(swarm);
            engine.removeEntity(swarm);
        }
    }
}
