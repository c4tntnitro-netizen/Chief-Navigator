package chiefnavigator.hullmods;

import com.fs.starfarer.api.combat.MutableShipStatsAPI;
import com.fs.starfarer.api.combat.ShipAPI;
import com.fs.starfarer.api.combat.ShipAPI.HullSize;
import com.fs.starfarer.api.combat.WeaponAPI;
import com.fs.starfarer.api.impl.campaign.ids.HullMods;
import com.fs.starfarer.api.impl.combat.threat.FragmentSwarmHullmod;
import com.fs.starfarer.api.impl.combat.threat.SwarmLauncherEffect;

/**
 * Defense Swarm: the vanilla Fragment Swarm under its own ID, built into Country
 * Home. A ship has one fragment swarm, so the two are incompatible: Fragment Swarm
 * comes off any ship that has this.
 */
public final class DefenseSwarmHullmod extends FragmentSwarmHullmod {
    public static final String HULLMOD_ID = "chief_navigator_defense_swarm";
    private static final String LAUNCHER_ID = "chief_navigator_country_home_driver";

    @Override
    public void applyEffectsBeforeShipCreation(HullSize hullSize, MutableShipStatsAPI stats, String id) {
        super.applyEffectsBeforeShipCreation(hullSize, stats, id);
        if (stats.getVariant() != null && stats.getVariant().hasHullMod(HullMods.FRAGMENT_SWARM)) {
            stats.getVariant().removePermaMod(HullMods.FRAGMENT_SWARM);
            stats.getVariant().removeMod(HullMods.FRAGMENT_SWARM);
        }
    }

    /** A Command Swarm launcher holds one charge, whatever missile ammo bonuses the ship has. */
    @Override
    public void applyEffectsAfterShipCreation(ShipAPI ship, String id) {
        // The vanilla creation hook only paints the retrofit overlay. Generated D-hulls
        // lose their Threat tag, but Country Home's swarm is integral even when damaged.
        if (!chiefnavigator.quest.CountryHome.HULL_ID.equals(ship.getHullSpec().getBaseHullId())) {
            super.applyEffectsAfterShipCreation(ship, id);
        }
        for (WeaponAPI w : ship.getAllWeapons()) {
            if (LAUNCHER_ID.equals(w.getId())) w.setMaxAmmo(1);
        }
    }

    /**
     * A vanilla Swarm Launcher force-disables itself while it waits, and GraphicsLib smokes
     * any disabled weapon. The engine runs hullmods just after the ship's weapons, so the
     * flag is swapped here for holding fire until the launcher decides again next frame.
     * Real damage still disables and smokes.
     */
    @Override
    public void advanceInCombat(ShipAPI ship, float amount) {
        super.advanceInCombat(ship, amount);
        if (ship == null) return;
        for (WeaponAPI w : ship.getAllWeapons()) {
            if (!w.isForceDisabled() || !SwarmLauncherEffect.SWARM_LAUNCHER.equals(w.getId())) continue;
            w.setForceNoFireOneFrame(true);
            w.setForceFireOneFrame(false);
            w.setForceDisabled(false);
        }
    }

    @Override
    public boolean isApplicableToShip(ShipAPI ship) {
        if (hasFragmentSwarm(ship)) return false;
        return super.isApplicableToShip(ship);
    }

    @Override
    public String getUnapplicableReason(ShipAPI ship) {
        if (hasFragmentSwarm(ship)) return "Incompatible with Fragment Swarm";
        return super.getUnapplicableReason(ship);
    }

    private static boolean hasFragmentSwarm(ShipAPI ship) {
        return ship != null && ship.getVariant() != null && ship.getVariant().hasHullMod(HullMods.FRAGMENT_SWARM);
    }
}
