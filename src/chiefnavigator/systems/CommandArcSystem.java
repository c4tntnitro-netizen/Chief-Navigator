package chiefnavigator.systems;

import chiefnavigator.quest.DriftingWallEncounter;
import java.awt.Color;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.combat.BaseEveryFrameCombatPlugin;
import com.fs.starfarer.api.combat.CombatEngineAPI;
import com.fs.starfarer.api.combat.FluxTrackerAPI;
import com.fs.starfarer.api.combat.MutableShipStatsAPI;
import com.fs.starfarer.api.combat.ShipAPI;
import com.fs.starfarer.api.combat.ShipAPI.HullSize;
import com.fs.starfarer.api.combat.ShipSystemAPI;
import com.fs.starfarer.api.combat.ShipwideAIFlags.AIFlags;
import com.fs.starfarer.api.combat.WeaponAPI;
import com.fs.starfarer.api.impl.combat.threat.EnergyLashSystemScript;
import com.fs.starfarer.api.impl.combat.threat.ThreatShipConstructionScript;
import com.fs.starfarer.api.impl.combat.threat.VoltaicDischargeOnFireEffect;
import com.fs.starfarer.api.input.InputEventAPI;
import com.fs.starfarer.api.util.Misc;

/**
 * Command Arc, Country Home's ship system: vanilla Energy Lash with a different
 * effect on allies.
 *
 * On an enemy it is Energy Lash's attack: three arcs of 3,000 EMP, and a phased
 * target is knocked out of phase by Energy Lash's one-second overload. On an ally it
 * energizes the ship: +50 top speed and 25% faster fire for ten seconds. Cooldown is
 * ten seconds, twenty after hitting a phased ship.
 *
 * The arcs leave from the Command Swarm launchers, as Country Home has no system slots.
 */
public final class CommandArcSystem extends EnergyLashSystemScript {
    public static final String SYSTEM_ID = "chief_navigator_command_arc";
    private static final String LAUNCHER_ID = "chief_navigator_country_home_driver";
    private static final String ENERGIZED_KEY = SYSTEM_ID + "_energized";

    public static final int ARCS = 3;
    public static final float RANGE = 3000f;
    public static final float EMP_PER_ARC = 3000f;
    public static final float COOLDOWN = 10f;
    public static final float PHASED_COOLDOWN_MULT = 2f;
    public static final float ENERGIZED_TIME = 10f;
    public static final float SPEED_BONUS = 50f;
    public static final float FIRE_RATE_MULT = 1.25f;
    private static final Color ENERGIZED_COLOR = new Color(60, 255, 210, 255);

    /**
     * Energy Lash reads its EMP from a static field shared by every ship that has it, once,
     * as it fires. Command Arc's own value is in place only for the length of that call.
     */
    @Override
    public void apply(MutableShipStatsAPI stats, String id, State state, float effectLevel) {
        float vanilla = EMP_DAMAGE;
        EMP_DAMAGE = EMP_PER_ARC;
        try {
            super.apply(stats, id, state, effectLevel);
        } finally {
            EMP_DAMAGE = vanilla;
        }
    }

    @Override
    protected void findSlots(ShipAPI ship) {
        if (slots != null) return;
        List<WeaponAPI> from = new ArrayList<>();
        for (WeaponAPI w : ship.getAllWeapons()) if (LAUNCHER_ID.equals(w.getId())) from.add(w);
        if (from.isEmpty()) from.addAll(ship.getAllWeapons());
        slots = new ArrayList<>();
        for (int i = 0; i < ARCS; i++) slots.add(from.get(i % from.size()).getSlot());
        mainSlot = slots.get(0);
    }

    @Override
    public boolean isValidLashTarget(ShipAPI ship, ShipAPI other) {
        if (other == null || other == ship || other.isFighter() || other.isShuttlePod()) return false;
        if (!other.isAlive() || other.isHulk() || other.getOwner() == 100) return false;
        if (other.hasTag(ThreatShipConstructionScript.SHIP_UNDER_CONSTRUCTION)) return false;
        if (other.getOwner() == ship.getOwner()) {
            if (whole(other) != other) return false; // a module is energized with its ship
            // The occupied Wall is an allied capital to the AI, including its exposed reactor.
            String hull = other.getHullSpec().getHullId();
            if (DriftingWallEncounter.BASE_HULL_ID.equals(hull) || DriftingWallEncounter.CORE_HULL_ID.equals(hull)
                    || DriftingWallEncounter.REACTOR_HULL_ID.equals(hull)
                    || DriftingWallEncounter.BERTH_HULL_ID.equals(hull)) return false;
            return !isEnergized(other) && !other.getFluxTracker().isOverloadedOrVenting();
        }
        return true;
    }

    /** Between hulls, as Energy Lash measures it. */
    public static float arcRange(ShipAPI ship) {
        return ship.getMutableStats().getSystemRangeBonus().computeEffective(RANGE);
    }

    @Override
    public boolean isInRange(ShipAPI ship, ShipAPI target) {
        return Misc.getDistance(ship.getLocation(), target.getLocation())
                <= arcRange(ship) + ship.getCollisionRadius() + target.getCollisionRadius();
    }

    /** The ship a module belongs to, or the ship itself. */
    private static ShipAPI whole(ShipAPI ship) {
        return ship.isStationModule() && ship.getParentStation() != null ? ship.getParentStation() : ship;
    }

    /**
     * The ship selected with R, friend or foe. With nothing selected, the nearest ship to
     * the cursor. The AI passes its own pick instead.
     */
    @Override
    protected ShipAPI findTarget(ShipAPI ship) {
        ShipAPI picked = ship.getShipTarget();
        float slack = 0f;
        if (ship.getShipAI() != null && ship.getAIFlags().hasFlag(AIFlags.CUSTOM1)) {
            picked = (ShipAPI) ship.getAIFlags().getCustom(AIFlags.CUSTOM1);
            slack = 500f; // it may drift a little during the windup
        }
        float range = arcRange(ship);
        if (picked != null && picked.getOwner() == ship.getOwner()) picked = whole(picked);
        if (picked != null) {
            float reach = range + slack + ship.getCollisionRadius() + picked.getCollisionRadius();
            boolean inRange = Misc.getDistance(ship.getLocation(), picked.getLocation()) <= reach;
            return inRange && isValidLashTarget(ship, picked) ? picked : null;
        }
        boolean player = ship == Global.getCombatEngine().getPlayerShip() && ship.getMouseTarget() != null;
        return Misc.findClosestShipTo(ship, player ? ship.getMouseTarget() : ship.getLocation(),
                HullSize.FRIGATE, range, true, false, s -> isValidLashTarget(ship, s));
    }

    @Override
    public String getInfoText(ShipSystemAPI system, ShipAPI ship) {
        String text = super.getInfoText(system, ship);
        // Vanilla says this for any selected ship it cannot use, such as one already energized.
        if ("OUT OF RANGE".equals(text) && isInRange(ship, ship.getShipTarget())) return "NO TARGET";
        return text;
    }

    @Override
    public boolean isUsable(ShipSystemAPI system, ShipAPI ship) {
        return !ship.getAllWeapons().isEmpty() && super.isUsable(system, ship);
    }

    @Override
    protected void applyEffectToTarget(ShipAPI ship, ShipAPI target) {
        if (ship == null || ship.isHulk() || target == null || target.isHulk()) return;
        cooldownToSet = COOLDOWN;
        if (ship.getOwner() == target.getOwner()) {
            energize(target);
        } else if (target.isPhased()) {
            dephase(ship, target);
            cooldownToSet = COOLDOWN * PHASED_COOLDOWN_MULT;
        }
    }

    /** As EnergyLashSystemScript does it, for phase ships without a ship system too. */
    private static void dephase(ShipAPI ship, final ShipAPI target) {
        CombatEngineAPI engine = Global.getCombatEngine();
        FluxTrackerAPI flux = target.getFluxTracker();
        target.setOverloadColor(VoltaicDischargeOnFireEffect.EMP_FRINGE_COLOR_BRIGHT);
        flux.beginOverloadWithTotalBaseDuration(PHASE_OVERLOAD_DUR);
        if (flux.showFloaty() || ship == engine.getPlayerShip() || target == engine.getPlayerShip()) {
            flux.playOverloadSound();
            flux.showOverloadFloatyIfNeeded("Phase Field Disruption!", VoltaicDischargeOnFireEffect.EMP_FRINGE_COLOR, 4f, true);
        }
        engine.addPlugin(new BaseEveryFrameCombatPlugin() {
            @Override
            public void advance(float amount, List<InputEventAPI> events) {
                if (!target.getFluxTracker().isOverloadedOrVenting()) {
                    target.resetOverloadColor();
                    Global.getCombatEngine().removePlugin(this);
                }
            }
        });
    }

    public static boolean isEnergized(ShipAPI ship) {
        return ship.getCustomData().containsKey(ENERGIZED_KEY);
    }

    private static void energize(ShipAPI ally) {
        if (isEnergized(ally)) return;
        ally.setCustomData(ENERGIZED_KEY, true);
        Global.getCombatEngine().addPlugin(new Energized(ally));
    }

    /** The ten-second boost on one allied ship and its modules. */
    static final class Energized extends BaseEveryFrameCombatPlugin {
        private final ShipAPI ship;
        private final Set<ShipAPI> parts = new LinkedHashSet<>();
        private float left = ENERGIZED_TIME;

        Energized(ShipAPI ship) {
            this.ship = ship;
            parts.add(ship);
            if (ship.getChildModulesCopy() != null) parts.addAll(ship.getChildModulesCopy());
            for (ShipAPI part : parts) {
                MutableShipStatsAPI stats = part.getMutableStats();
                stats.getBallisticRoFMult().modifyMult(SYSTEM_ID, FIRE_RATE_MULT);
                stats.getEnergyRoFMult().modifyMult(SYSTEM_ID, FIRE_RATE_MULT);
                stats.getMissileRoFMult().modifyMult(SYSTEM_ID, FIRE_RATE_MULT);
            }
            MutableShipStatsAPI stats = ship.getMutableStats();
            stats.getMaxSpeed().modifyFlat(SYSTEM_ID, SPEED_BONUS);
            // As vanilla's speed systems: without this a capital never reaches the bonus in time.
            stats.getAcceleration().modifyFlat(SYSTEM_ID, 2f * SPEED_BONUS);
            stats.getDeceleration().modifyFlat(SYSTEM_ID, 2f * SPEED_BONUS);
        }

        @Override
        public void advance(float amount, List<InputEventAPI> events) {
            CombatEngineAPI engine = Global.getCombatEngine();
            if (engine == null || engine.isPaused()) return;
            left -= amount;
            if (left <= 0f || !ship.isAlive() || !engine.isEntityInPlay(ship)) {
                end();
                engine.removePlugin(this);
                return;
            }
            float level = Math.min(1f, left);
            ship.setJitter(SYSTEM_ID, ENERGIZED_COLOR, 0.6f * level, 1, 0f, 4f);
            ship.setJitterShields(false);
            ship.setCircularJitter(true);
            ship.getEngineController().extendFlame(SYSTEM_ID, 0.5f * level, 0f, 0.5f * level);
            if (ship == engine.getPlayerShip()) {
                engine.maintainStatusForPlayerShip(SYSTEM_ID, "graphics/icons/hullsys/energy_lash.png",
                        "Command Arc", "+" + (int) SPEED_BONUS + " top speed, +25% rate of fire", false);
            }
        }

        private void end() {
            for (ShipAPI part : parts) {
                MutableShipStatsAPI stats = part.getMutableStats();
                stats.getBallisticRoFMult().unmodify(SYSTEM_ID);
                stats.getEnergyRoFMult().unmodify(SYSTEM_ID);
                stats.getMissileRoFMult().unmodify(SYSTEM_ID);
            }
            MutableShipStatsAPI stats = ship.getMutableStats();
            stats.getMaxSpeed().unmodify(SYSTEM_ID);
            stats.getAcceleration().unmodify(SYSTEM_ID);
            stats.getDeceleration().unmodify(SYSTEM_ID);
            ship.removeCustomData(ENERGIZED_KEY);
        }
    }
}
