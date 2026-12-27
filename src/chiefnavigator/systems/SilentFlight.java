package chiefnavigator.systems;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.combat.*;
import com.fs.starfarer.api.impl.combat.BaseShipSystemScript;
import com.fs.starfarer.api.util.Misc;
import com.fs.starfarer.api.graphics.SpriteAPI;
import org.lwjgl.util.vector.Vector2f;

public final class SilentFlight extends BaseShipSystemScript {
    private static final String WING = "chief_navigator_silent_flight_wing";
    private static final int LIMIT = 3;
    private static final float ENGAGE_RANGE = 3000f;

    private static final class Wing {
        final Decoy[] drones = new Decoy[LIMIT];
        ShipAPI fallback;
        float nextSearch;

        void launchOne(CombatEngineAPI engine, ShipAPI source) {
            // Fill a vacancy without changing the other drones' roles. A kill can
            // happen before the destroyed drone's next advance().
            for (int slot = 0; slot < drones.length; slot++) {
                Decoy current = drones[slot];
                if (current != null) {
                    if (current.inPlay()) continue;
                    current.retire();
                }
                Decoy drone = new Decoy(engine, source, this, slot);
                drones[slot] = drone;
                engine.addLayeredRenderingPlugin(drone).getLocation().set(source.getLocation());
                return;
            }
        }
    }

    private boolean running, wasPhased;
    private float initialAlpha;

    @Override public void apply(MutableShipStatsAPI stats, String id, State state, float level) {
        if (!(stats.getEntity() instanceof ShipAPI ship)) return;
        if (!ship.isAlive() || (state != State.IN && state != State.ACTIVE && state != State.OUT)) {
            unapply(stats, id);
            return;
        }
        if (!running) {
            if (state == State.OUT) return;
            running = true;
            wasPhased = ship.isPhased();
            initialAlpha = ship.getExtraAlphaMult();
            CombatEngineAPI engine = Global.getCombatEngine();
            Wing wing = (Wing) ship.getCustomData().get(WING);
            if (wing == null) {
                wing = new Wing();
                ship.setCustomData(WING, wing);
            }
            wing.launchOne(engine, ship);
            ship.setApplyExtraAlphaToEngines(true);
        }
        ShipAPI player = Global.getCombatEngine().getPlayerShip();
        if (player != null && player.getShipTarget() == ship) player.setShipTarget(null);
        ship.setPhased(true);
        float fade = level * level * (3f - 2f * level);
        ship.setExtraAlphaMult(initialAlpha * (1f - fade));
    }

    @Override public void unapply(MutableShipStatsAPI stats, String id) {
        if (!running || !(stats.getEntity() instanceof ShipAPI ship)) return;
        ship.setExtraAlphaMult(initialAlpha);
        ship.setApplyExtraAlphaToEngines(false);
        ship.setPhased(wasPhased);
        running = false;
    }

    // The renderer owns the disguise. A hidden FX drone runs the stock guns, as in DEMScript.
    static final class Decoy extends BaseCombatLayeredRenderingPlugin {
        static final float SENSOR_RADIUS = 350f;
        final CombatEngineAPI engine;
        final ShipAPI source, platform;
        final Wing wing;
        final int slot;
        final Vector2f drift;
        final float bearing;
        final boolean guard;
        final SpriteAPI eagle, drone;
        float age, reveal, facing;
        boolean exposed, expired;

        Decoy(CombatEngineAPI engine, ShipAPI source, Wing wing, int slot) {
            super(CombatEngineLayers.BELOW_SHIPS_LAYER);
            this.engine = engine;
            this.source = source;
            this.wing = wing;
            this.slot = slot;
            facing = source.getFacing();
            guard = slot == LIMIT - 1;
            bearing = guard ? 90f : 180f * slot;
            drift = Misc.getUnitVectorAtDegreeAngle(facing + 45f + 120f * slot);
            drift.scale(200f);
            platform = engine.createFXDrone(Global.getSettings().getVariant("ravelin_Standard").clone());
            platform.setOwner(source.getOwner());
            platform.setDrone(true);
            platform.setShipAI(null);
            // Keep the Ravelin's hull bounds under both sprites. Fighter collision lets
            // incoming fire hit it while it flies clear of the launching ship.
            platform.setCollisionClass(CollisionClass.FIGHTER);
            platform.setShield(ShieldAPI.ShieldType.NONE, 0f, 0f, 0f);
            platform.setDoNotRender(true);
            ShipwideAIFlags flags = platform.getAIFlags();
            if (flags != null) flags.setFlag(ShipwideAIFlags.AIFlags.DRONE_MOTHERSHIP, 100000f, source);
            platform.getLocation().set(source.getLocation());
            platform.setFacing(facing);
            engine.addEntity(platform);
            for (WeaponGroupAPI group : platform.getWeaponGroupsCopy()) group.toggleOff();
            eagle = sprite("chief_navigator_silent_raptor", 168, 218, 84, 86);
            drone = sprite("ravelin", 120, 120, 60, 59);
        }

        private static SpriteAPI sprite(String id, int width, int height, int x, int y) {
            SpriteAPI sprite = Global.getSettings().getSprite(Global.getSettings().getHullSpec(id).getSpriteName());
            sprite.setSize(width, height);
            sprite.setCenter(x, y);
            sprite.setNormalBlend();
            return sprite;
        }

        @Override public float getRenderRadius() { return 182f; }
        @Override public boolean isExpired() { return expired; }

        private boolean inPlay() {
            return platform.isAlive() && engine.isEntityInPlay(platform);
        }

        private void retire() {
            expired = true;
            wing.drones[slot] = null;
            if (engine.isEntityInPlay(platform)) engine.removeEntity(platform);
        }

        @Override public void advance(float amount) {
            if (expired || engine.isPaused() || amount <= 0f) return;
            if (!source.isAlive() || source.isRetreating() || !engine.isEntityInPlay(source) || !inPlay()) {
                retire();
                return;
            }
            age += amount;
            Vector2f pos = entity.getLocation();
            ShipAPI target = guard ? closestThreat(pos, 500f, true) : attackTarget();
            if (target == null && platform.getShipTarget() != null) platform.setShipTarget(null);

            // Fan out on launch, then approach separate moving positions around the target.
            if (age > 0.75f) {
                ShipAPI anchor = guard || target == null ? source : target;
                // A shared clock keeps attackers opposite even when launched minutes apart.
                Vector2f goal = Misc.getUnitVectorAtDegreeAngle(bearing + engine.getTotalElapsedTime(false) * 12f);
                goal.scale(anchor.getCollisionRadius() + (guard ? 90f : 185f));
                Vector2f.add(goal, anchor.getLocation(), goal);
                Vector2f.sub(goal, pos, goal);
                goal.scale(2f);
                if (goal.lengthSquared() > 250f * 250f) goal.scale(250f / goal.length());
                float response = Math.min(1f, amount * 3f);
                drift.translate((goal.x - drift.x) * response, (goal.y - drift.y) * response);
            }
            pos.translate(drift.x * amount, drift.y * amount);
            platform.getLocation().set(pos);
            platform.getVelocity().set(drift);
            if (target != null) {
                float delta = Misc.getAngleInDegreesStrict(pos, target.getLocation()) - facing;
                delta = Misc.normalizeAngle(delta);
                if (delta > 180f) delta -= 360f;
                facing = Misc.normalizeAngle(facing + Math.max(-90f * amount, Math.min(90f * amount, delta)));
                platform.setFacing(facing);
                attack(target);
            }
            if (!exposed) {
                for (ShipAPI other : engine.getShips()) {
                    if (!hostile(source, other) || other.isPhased() || other.isFighter()
                            || other.getCollisionClass() == CollisionClass.NONE) continue;
                    if (Misc.getDistance(pos, other.getLocation()) <= SENSOR_RADIUS + other.getCollisionRadius()) {
                        exposed = true;
                        break;
                    }
                }
            }
            if (exposed) reveal = Math.min(1f, reveal + amount / 0.25f);
        }

        private ShipAPI attackTarget() {
            ShipAPI order = source.getShipTarget();
            if (valid(order)) return order;
            // AI-controlled Raptors often maneuver on a target without setting a manual lock.
            ShipwideAIFlags flags = source.getAIFlags();
            if (flags != null && flags.getCustom(ShipwideAIFlags.AIFlags.MANEUVER_TARGET) instanceof ShipAPI ai
                    && valid(ai)) return ai;

            // Share one fallback search while the Raptor has no orders.
            float now = engine.getTotalElapsedTime(false);
            if (now >= wing.nextSearch) {
                wing.nextSearch = now + 0.25f;
                wing.fallback = closestThreat(source.getLocation(), ENGAGE_RANGE, false);
            }
            return valid(wing.fallback) ? wing.fallback : null;
        }

        private ShipAPI closestThreat(Vector2f pos, float best, boolean guardDuty) {
            ShipAPI nearest = null;
            FogOfWarAPI fog = engine.getFogOfWar(source.getOwner());
            for (ShipAPI other : engine.getShips()) {
                if (!hostile(source, other) || other.isPhased() || (!guardDuty && other.isFighter())
                        || other.getCollisionClass() == CollisionClass.NONE
                        || (fog != null && !fog.isVisible(other))) continue;
                float gap = Misc.getDistance(pos, other.getLocation()) - other.getCollisionRadius();
                if (gap < best) {
                    best = gap;
                    nearest = other;
                }
            }
            return nearest;
        }

        private boolean valid(ShipAPI target) {
            return hostile(source, target) && !target.isPhased()
                    && target.getCollisionClass() != CollisionClass.NONE && engine.isEntityInPlay(target);
        }

        private void attack(ShipAPI target) {
            platform.setShipTarget(target);
            for (WeaponAPI gun : platform.getAllWeapons()) {
                if (gun.isDecorative()) continue;
                float distance = Misc.getDistance(gun.getLocation(), target.getLocation());
                if (distance > gun.getRange() + target.getCollisionRadius()) continue;
                Vector2f aim = Vector2f.sub(target.getVelocity(), drift, null);
                aim.scale(distance / Math.max(1f, gun.getProjectileSpeed()));
                Vector2f.add(aim, target.getLocation(), aim);
                if (gun.distanceFromArc(aim) > 0f) continue;
                gun.setCurrAngle(Misc.normalizeAngle(Misc.getAngleInDegreesStrict(gun.getLocation(), aim)));
                gun.setForceFireOneFrame(true);
            }
        }

        @Override public void render(CombatEngineLayers layer, ViewportAPI viewport) {
            if (expired) return;
            Vector2f pos = platform.getLocation();
            FogOfWarAPI fog = engine.getFogOfWar(0);
            if (fog != null && !fog.isVisible(pos)) return;
            float alpha = viewport.getAlphaMult() * Math.min(1f, age / 0.35f);
            draw(eagle, pos, alpha * (1f - reveal));
            draw(drone, pos, alpha * reveal);
        }

        private void draw(SpriteAPI sprite, Vector2f pos, float alpha) {
            if (alpha <= 0f) return;
            sprite.setAngle(platform.getFacing() - 90f);
            sprite.setAlphaMult(alpha);
            sprite.renderAtCenter(pos.x, pos.y);
        }
    }

    static boolean hostile(ShipAPI ship, ShipAPI other) {
        return other != null && other.isAlive() && other.getOwner() != ship.getOwner() && other.getOwner() != 100;
    }

    public static final class AI implements ShipSystemAIScript {
        private ShipAPI ship;
        private CombatEngineAPI engine;
        private ShipSystemAPI system;
        private float wait;
        public void init(ShipAPI ship, ShipSystemAPI system, ShipwideAIFlags flags, CombatEngineAPI engine) {
            this.ship = ship;
            this.engine = engine;
            this.system = system;
        }
        public void advance(float amount, Vector2f missile, Vector2f collision, ShipAPI target) {
            if ((wait -= amount) > 0) return;
            wait = 0.2f;
            if (!ship.isAlive() || ship.isRetreating() || system.isActive() || system.isCoolingDown()
                    || ship.getFluxTracker().isOverloadedOrVenting()) return;
            ShipAPI player = engine.getPlayerShip();
            if ((hostile(ship, player) && player.getShipTarget() == ship
                    && Misc.getDistance(player.getLocation(), ship.getLocation()) < ENGAGE_RANGE)
                    || (hostile(ship, target) && Misc.getDistance(ship.getLocation(), target.getLocation()) < 1700f)) ship.useSystem();
        }
    }
}
