package chiefnavigator.weapons;

import chiefnavigator.hullmods.LonginiusCore;
import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.combat.CollisionClass;
import com.fs.starfarer.api.combat.CombatEngineAPI;
import com.fs.starfarer.api.combat.CombatEntityAPI;
import com.fs.starfarer.api.combat.DamageType;
import com.fs.starfarer.api.combat.DamagingProjectileAPI;
import com.fs.starfarer.api.combat.EveryFrameWeaponEffectPluginWithAdvanceAfter;
import com.fs.starfarer.api.combat.OnFireEffectPlugin;
import com.fs.starfarer.api.combat.ShipAPI;
import com.fs.starfarer.api.combat.WeaponAPI;
import com.fs.starfarer.api.loading.ProjectileWeaponSpecAPI;
import com.fs.starfarer.api.util.Misc;
import java.util.ArrayList;
import java.util.List;
import org.lwjgl.util.vector.Vector2f;

/** One effect instance per mount. The native projectile tracker owns the charge. */
public final class LonginiusShard implements EveryFrameWeaponEffectPluginWithAdvanceAfter, OnFireEffectPlugin {
    public static final String ID = "chief_navigator_longinius_shard";
    // Stock Onslaught at full Burn Drive. The impact column supplies its 3,500 mass.
    private static final float RAM_SPEED = 25f + 200f;
    private float firingAngle;
    private float chargedDamage;
    private boolean fired;
    private boolean nextSoundB;
    private LonginiusCharge windup;

    // Post-shot cooldown is 90s at 15k and 60s at 25k, independent of the charge.
    static float recharge(float capacity) {
        return 1_800_000f / (capacity + 5_000f);
    }

    // Interpolate in log capacity through the stock Eagle, Onslaught and Paragon.
    // Below the Eagle, use log1p so a tiny flux pool gives proportionally little damage.
    private static float damageForCapacity(float capacity) {
        if (capacity <= 11_000f) {
            return (float) (10_000 * Math.log1p(capacity / 11_000d) / Math.log(2));
        }
        if (capacity <= 17_000f) {
            return (float) (10_000 + 7_500 * Math.log(capacity / 11_000d) / Math.log(17_000d / 11_000));
        }
        return (float) (17_500 + 2_500 * Math.log(capacity / 17_000d) / Math.log(25_000d / 17_000));
    }

    @Override
    public void advance(float amount, CombatEngineAPI engine, WeaponAPI weapon) {
        if (windup != null && (!weapon.isFiring() || weapon.getShip().getFluxTracker().isOverloaded())) {
            endWindup(weapon);
        }
        // The native tracker fires before it turns the mount. Save the bearing entering
        // the trigger frame and restore it before each subsequent tracker step.
        if (windup != null) weapon.setCurrAngle(firingAngle);
        else firingAngle = weapon.getCurrAngle();
    }

    @Override
    public void advanceAfter(float amount, CombatEngineAPI engine, WeaponAPI weapon) {
        if (fired) {
            // Finishing a burst restores the original delay after onFire returns.
            // Set both the native tracker and this mount's private HUD spec here.
            fired = false;
            weapon.ensureClonedSpec();
            var spec = (ProjectileWeaponSpecAPI) weapon.getSpec();
            float delay = LonginiusCore.installed(weapon.getShip())
                    ? LonginiusCore.COOLDOWN
                    : recharge(weapon.getShip().getFluxTracker().getMaxFlux());
            spec.setRefireDelay(delay);
            weapon.setRefireDelay(delay);
            return;
        }
        if (engine.isPaused() || weapon.getCooldownRemaining() > 0f) return;
        if (windup != null) {
            // Native turning also clamps the mount to its hull arc after the tracker step.
            weapon.setCurrAngle(firingAngle);
            windup.slow(weapon);
            return;
        }
        ShipAPI ship = weapon.getShip();
        var flux = ship.getFluxTracker();
        boolean powered = LonginiusCore.installed(ship);
        if (weapon.getChargeLevel() <= 0f) {
            if (!powered && flux.getCurrFlux() > 0f && automated(engine, weapon)) {
                weapon.setForceNoFireOneFrame(true);
            }
            return;
        }
        float capacity = flux.getMaxFlux();
        if (flux.isOverloadedOrVenting() || (!powered && capacity <= 0f)) {
            weapon.forceIdle();
            return;
        }
        if (!powered && flux.getCurrFlux() > 0f) {
            weapon.forceIdle();
            // Overload even if adding a tiny positive residual would round back to capacity.
            flux.increaseFlux(Math.nextUp(capacity), true);
            LonginiusCharge.sputter(engine, weapon);
            return;
        }
        if (powered || flux.increaseFlux(capacity, false)) {
            chargedDamage = damageForCapacity(capacity);
            weapon.setCurrAngle(firingAngle);
            windup = LonginiusCharge.begin(engine, weapon, firingAngle);
        } else weapon.forceIdle();
    }

    private static boolean automated(CombatEngineAPI engine, WeaponAPI weapon) {
        ShipAPI ship = weapon.getShip();
        // The 0.98.5a UI accessor negates the autopilot flag. Manual control clears the ship AI.
        if (ship != engine.getPlayerShip() || ship.getShipAI() != null) return true;
        var group = ship.getWeaponGroupFor(weapon);
        return group != null && group != ship.getSelectedGroupAPI() && group.isAutofiring();
    }

    private boolean endWindup(WeaponAPI weapon) {
        if (windup == null) return false;
        boolean completed = windup.finish(weapon);
        windup = null;
        return completed;
    }

    @Override
    public void onFire(DamagingProjectileAPI projectile, WeaponAPI weapon, CombatEngineAPI engine) {
        // The native projectile supplies damage and mass. It never travels.
        engine.removeEntity(projectile);
        if (!endWindup(weapon)) return;
        fired = true;
        float angle = firingAngle;
        Vector2f direction = Misc.getUnitVectorAtDegreeAngle(angle);
        float range = weapon.getSpec().getMaxRange();
        ShipAPI source = weapon.getShip();
        float mass = projectile.getProjectileSpec().getImpactMass();
        // Each projectile owns a copy of its damage, including the firing ship's modifiers.
        projectile.setDamageAmount(chargedDamage);
        float damage = projectile.getDamageAmount();
        var type = projectile.getDamageType();
        String sound = nextSoundB ? ID + "_fire_b" : ID + "_fire_a";
        nextSoundB = !nextSoundB;
        engine.addLayeredRenderingPlugin(new LonginiusImpulse(engine, weapon, angle, from -> {
            // Only the bearing is locked. Resolve the live hulls and shields once at impact.
            Vector2f to = new Vector2f(from.x + direction.x * range, from.y + direction.y * range);
            List<CombatEntityAPI> penetrable = new ArrayList<>();
            Hit hit = trace(engine, source, from, to, penetrable);
            // Limit destruction to the segment in front of the first solid contact, even
            // when the engine listed a fighter behind that contact before its blocker.
            penetrable.addAll(engine.getAsteroids());
            clearPath(engine, source, from, hit == null ? to : hit.point, penetrable);
            if (hit != null) {
                ram(hit.target, hit.point, direction, mass);
                engine.applyDamage(projectile, hit.target, hit.point, damage, type, 0f, !hit.shield, false, source, true);
            }
            // A miss still plays the report at the end of the cut.
            Global.getSoundPlayer().playSound(sound, 1f, 1f, from, source.getVelocity());
        }));
    }

    private record Hit(ShipAPI target, Vector2f point, boolean shield) {}

    /** Resolve one ship collision along the shot axis, including torque at the contact point. */
    private static void ram(ShipAPI target, Vector2f point, Vector2f direction, float mass) {
        float radius = target.getCollisionRadius();
        if (target.getStationSlot() != null && target.getParentStation() != null) {
            ShipAPI module = target;
            target = module.getParentStation();
            radius = Math.max(target.getCollisionRadius(),
                    Misc.getDistance(target.getLocation(), module.getLocation()) + radius);
        }
        if (target.getFixedLocation() != null) return;
        float targetMass = target.getMassWithModules();
        if (mass <= 0f || targetMass <= 0f || radius <= 0f) return;

        // Starsector uses I = m r² / 4 and scales the rotational velocity at contact by 1.5.
        // The virtual ram hits nose-first, so only the struck body has a lever arm.
        Vector2f offset = Vector2f.sub(point, target.getLocation(), null);
        float lever = offset.x * direction.y - offset.y * direction.x;
        float inertia = targetMass * radius * radius * 0.25f;
        float spin = (float) Math.toRadians(target.getAngularVelocity());
        Vector2f velocity = target.getVelocity();
        float closing = RAM_SPEED - Vector2f.dot(velocity, direction) - 1.5f * spin * lever;
        if (closing <= 0f) return;
        float impulse = closing / (1f / mass + 1f / targetMass + lever * lever / inertia);
        velocity.translate(direction.x * impulse / targetMass, direction.y * impulse / targetMass);
        target.setAngularVelocity((float) Math.toDegrees(spin + lever * impulse / inertia));
    }

    private static Vector2f shieldContact(ShipAPI ship, Vector2f from, Vector2f to) {
        var shield = ship.getShield();
        if (shield == null || !shield.isOn()
                || Misc.getDistance(from, shield.getLocation()) <= shield.getRadius()) return null;
        Vector2f p = Misc.intersectSegmentAndCircle(from, to, shield.getLocation(), shield.getRadius());
        return p != null && shield.isWithinArc(p) ? p : null;
    }

    private static Hit trace(CombatEngineAPI engine, ShipAPI source, Vector2f from, Vector2f to,
                             List<CombatEntityAPI> penetrable) {
        Hit hit = null;
        ShipAPI root = source.getParentStation() == null ? source : source.getParentStation();
        for (ShipAPI ship : engine.getShips()) {
            ShipAPI parent = ship.getParentStation();
            if (ship == root || ship == source || parent == root || ship.isExpired()
                    || ship.isPhased() || ship.getCollisionClass() == CollisionClass.NONE
                    || !engine.isEntityInPlay(ship)) continue;
            // The Alysse marks intact armor as hulks. Detached plates can retain a parent but lose their slot.
            boolean attached = parent != null && ship.getStationSlot() != null && parent.isAlive();
            if (ship.isPiece() || (!attached && (ship.isHulk() || ship.isFighter()))) {
                penetrable.add(ship);
                continue;
            }
            if (attached ? ship.getHitpoints() <= 0f : !ship.isAlive()) continue;
            Vector2f shield = shieldContact(ship, from, to);
            if (shield != null) {
                to = shield;
                hit = new Hit(ship, shield, true);
            }
            Vector2f hull = ship.checkCollisionVsRay(from, to);
            if (hull != null) {
                to = hull;
                hit = new Hit(ship, hull, false);
            }
        }
        return hit;
    }

    private static boolean crosses(CombatEntityAPI entity, Vector2f from, Vector2f to) {
        if (entity instanceof ShipAPI ship && ship.isFighter() && !ship.isHulk()
                && shieldContact(ship, from, to) != null) return true;
        // Reject distant objects before testing detailed hull outlines. Asteroids and
        // fragments without outlines use the circle itself for collision.
        float radius = entity.getCollisionRadius();
        if (radius <= 0f) return false;
        boolean startsInside = Misc.getDistance(from, entity.getLocation()) <= radius;
        if (!startsInside && Misc.intersectSegmentAndCircle(from, to, entity.getLocation(), radius) == null) {
            return false;
        }
        if (entity instanceof ShipAPI ship && ship.getExactBounds() != null) {
            return ship.checkCollisionVsRay(from, to) != null || (startsInside && ship.isPointInBounds(from));
        }
        return true;
    }

    private static void clearPath(CombatEngineAPI engine, ShipAPI source, Vector2f from, Vector2f to,
                                  List<CombatEntityAPI> candidates) {
        for (CombatEntityAPI entity : candidates) {
            if (entity.isExpired() || entity.getCollisionClass() == CollisionClass.NONE
                    || !engine.isEntityInPlay(entity) || !crosses(entity, from, to)) continue;
            if (entity instanceof ShipAPI ship) {
                if (ship.isPiece() || ship.isHulk()) {
                    // Removing wreckage directly prevents it from splitting into more debris.
                    engine.removeEntity(ship);
                    continue;
                }
                // Use native fighter deaths so the carrier records losses and replaces its wing.
                ship.setHulkChanceOverride(0f);
                engine.applyDamage(ship, ship.getLocation(), 1_000_000f, DamageType.ENERGY,
                        0f, true, false, source, false);
                if (engine.isEntityInPlay(ship)) engine.removeEntity(ship);
            } else {
                // Lethal asteroid damage triggers the native breakup effect and removal.
                engine.applyDamage(entity, entity.getLocation(), Math.max(1f, entity.getHitpoints()),
                        DamageType.ENERGY, 0f, true, false, source, false);
            }
        }
    }
}
