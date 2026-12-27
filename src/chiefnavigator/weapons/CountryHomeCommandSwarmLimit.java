package chiefnavigator.weapons;

import java.util.ArrayList;
import java.util.List;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.combat.CombatEngineAPI;
import com.fs.starfarer.api.combat.EveryFrameWeaponEffectPlugin;
import com.fs.starfarer.api.combat.ShipAPI;
import com.fs.starfarer.api.combat.WeaponAPI;

/**
 * Directs AI launches and holds a Command Swarm launcher's fire while two of its command swarms are alive, so it
 * keeps its charge. Converted swarms do not count. Vanilla's Swarm Launcher force-disables
 * itself here instead, which GraphicsLib draws as a damaged, smoking weapon.
 */
public final class CountryHomeCommandSwarmLimit implements EveryFrameWeaponEffectPlugin {
    public static final int MAX_PER_LAUNCHER = 2;

    private float searchDelay;

    @Override
    public void advance(float amount, CombatEngineAPI engine, WeaponAPI weapon) {
        ShipAPI ship = weapon.getShip();
        if (engine == null || ship == null) return;
        if (weapon.getCustom() instanceof List && alive(weapon, engine).size() >= MAX_PER_LAUNCHER) {
            weapon.setForceNoFireOneFrame(true);
            if (ship == engine.getPlayerShip()) {
                engine.maintainStatusForPlayerShip(this, Global.getSettings().getSpriteName("ui", "icon_tactical_swarm_launcher"),
                        weapon.getDisplayName(), "SWARMS ACTIVE: " + MAX_PER_LAUNCHER + " / " + MAX_PER_LAUNCHER, false);
            }
            return;
        }

        // The missile AI can leave a one-charge launcher idle. Use the same trigger as
        // vanilla Swarm Launcher, but only while a ship AI (including autopilot) is flying.
        if (ship.getShipAI() == null || engine.isPaused() || !ship.isAlive() || ship.isPhased()
                || ship.isHoldFire() || ship.isHoldFireOneFrame() || ship.getFluxTracker().isOverloadedOrVenting()
                || weapon.isDisabled() || weapon.isForceDisabled() || weapon.getCooldownRemaining() > 0f
                || (weapon.usesAmmo() && weapon.getAmmo() <= 0)) return;

        searchDelay -= amount;
        if (searchDelay <= 0f) {
            if (CountryHomeCommandSwarmEffect.findAITarget(ship, weapon, engine) != null) {
                weapon.setForceFireOneFrame(true);
                return;
            }
            searchDelay = 0.2f;
        }
        weapon.setForceNoFireOneFrame(true);
    }

    /** This launcher's command swarms that are still alive. */
    @SuppressWarnings("unchecked")
    static List<ShipAPI> alive(WeaponAPI weapon, CombatEngineAPI engine) {
        if (!(weapon.getCustom() instanceof List)) weapon.setCustom(new ArrayList<ShipAPI>());
        List<ShipAPI> swarms = (List<ShipAPI>) weapon.getCustom();
        swarms.removeIf(s -> !s.isAlive() || !engine.isEntityInPlay(s));
        return swarms;
    }
}
