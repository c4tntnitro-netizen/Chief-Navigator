import java.util.*;

import org.lwjgl.util.vector.Vector2f;

import com.fs.starfarer.api.combat.*;
import com.fs.starfarer.api.impl.combat.threat.*;

import chiefnavigator.weapons.CountryHomeCommandSwarmEffect;

/**
 * Fires Country Home's Command Swarm launcher through the same onFire call the engine
 * makes, on the real vanilla fragment swarms: one attack swarm with its own lit fragments
 * leaves, Country Home's cloud stays, enemy swarms near it flip, and everything cleans up.
 */
public class CommandSwarmRegression extends CountryHomeCombatFixture {
    static boolean shotRemoved;
    static ShipAPI hidden, player;
    static void world() {
        reset(); shotRemoved = false; hidden = player = null; CombatEngineAPI base = engine;
        engine = mock(CombatEngineAPI.class, (n, a) -> {
            if (n.equals("getPlayerShip")) return player;
            if (n.equals("isAwareOf")) return a[1] != hidden;
            if (n.equals("removeEntity")) { if (bodies.containsKey(a[0])) { play.remove(a[0]); bodies.get(a[0]).alive = false; } else shotRemoved = true; return null; }
            for (java.lang.reflect.Method x : CombatEngineAPI.class.getMethods()) if (x.getName().equals(n) && x.getParameterCount() == (a == null ? 0 : a.length)) {
                try { return x.invoke(base, a); } catch (IllegalArgumentException e) { continue; } catch (Exception e) { throw new RuntimeException(e); } }
            return null; });
        com.fs.starfarer.api.Global.setCombatEngine(engine);
    }
    static final class Launcher {
        Object custom;
        boolean held, requested, disabled;
        int ammo = 1;
        float cooldown;
        final WeaponAPI weapon; final EveryFrameWeaponEffectPlugin limit = new chiefnavigator.weapons.CountryHomeCommandSwarmLimit();
        Launcher(Body home) { weapon = mock(WeaponAPI.class, (n, a) -> { switch (n) {
            case "getShip": return home.ship; case "getRange": return 1000f; case "getCustom": return custom; case "setCustom": custom = a[0]; return null;
            case "usesAmmo": return true; case "getAmmo": return ammo; case "getCooldownRemaining": return cooldown;
            case "isDisabled": return disabled;
            case "setForceFireOneFrame": requested = (Boolean) a[0]; return null;
            case "setForceNoFireOneFrame": held = (Boolean) a[0]; return null; default: return null; } }); }
        boolean holds() { held = requested = false; limit.advance(DT, engine, weapon); return held; }
        boolean launches() { return !holds() && requested; }
    }
    static Body fire(Body home, float x, float y) { return fire(new Launcher(home), x, y); }
    static Body fire(Launcher from, float x, float y) {
        Set<ShipAPI> before = new HashSet<>(play);
        MissileAPI shot = mock(MissileAPI.class, (n, a) -> n.equals("getLocation") ? new Vector2f(x, y) : n.equals("getOwner") ? 1 : null);
        new CountryHomeCommandSwarmEffect().onFire(shot, from.weapon, engine);
        List<ShipAPI> made = new ArrayList<>(play); made.removeAll(before); check(made.size() == 1, "one swarm per charge, got " + made.size());
        return bodies.get(made.get(0));
    }
    static Body enemySwarm(float x, float y) {
        ShipAPI s = CountryHomeCommandSwarmEffect.spawnSwarm(engine, 1, null, new Vector2f(x, y), 0); Body b = bodies.get(s); b.owner = 0;
        RoilingSwarmEffect.getSwarmFor(s).addMembers(50); return b;
    }
    static void fly(int frames, Body... moving) { for (int i = 0; i < frames; i++) { for (Body b : moving) { b.loc.x += b.vel.x * DT; b.loc.y += b.vel.y * DT; } frame(); } }
    static int fragments(Object of) { RoilingSwarmEffect c = RoilingSwarmEffect.getSwarmFor((CombatEntityAPI) of); return c == null ? 0 : c.getNumActiveMembers(); }

    static void aiLaunches() {
        world();
        Body home = home(100, .2f);
        Launcher left = new Launcher(home), right = new Launcher(home);
        // The shot points along +X. A swarm can turn toward a ship on the bow (+Y).
        Body enemy = add(0, 0); enemy.loc.y = 900;
        home.target = enemy.ship;
        check(!left.holds() && !left.requested, "manual control leaves the trigger alone");
        home.ai = mock(ShipAIPlugin.class, (n, a) -> null);
        check(left.launches() && right.launches(), "both AI launchers fire without a prior shot or a weapon-group target");
        Body one = fire(left, 100, 0);
        check(sharedTarget(one.ship) == enemy.ship, "AI swarms receive the ship's target outside the launch arc");

        left.ammo = 0;
        check(!left.launches(), "no charge");
        left.ammo = 1; left.cooldown = 1f;
        check(!left.launches(), "cooling down");
        left.cooldown = 0; left.disabled = true;
        check(!left.launches(), "disabled launcher");
        left.disabled = false; home.holdFire = true;
        check(!left.launches(), "respects hold fire");
        home.holdFire = false; home.venting = true;
        check(!left.launches(), "no launches while venting");
        home.venting = false; paused = true;
        check(!left.launches(), "no launches while paused");
        paused = false;
        Body nearer = add(0, 500);
        check(left.launches(), "fires again when ready");
        check(sharedTarget(fire(left, 100, 0).ship) == enemy.ship, "prefers selected enemy over nearer contact");
        check(left.holds() && !left.requested && right.launches(), "each AI launcher has its own two-swarm limit");
        one.alive = false;
        home.target = add(0, 4000).ship;
        check(left.launches(), "replaces a destroyed swarm even if primary target is too far away");
        check(sharedTarget(fire(left, 100, 0).ship) == nearer.ship, "replacement goes to nearest eligible enemy");

        home.target = null;
        nearer.phased = true; hidden = enemy.ship;
        add(1, 200); add(100, 300); add(0, 400).alive = false; enemySwarm(0, 100);
        check(!right.launches(), "ignores phased, hidden, friendly, neutral, dead, fighter and distant ships");
        hidden = null;
        boolean reacquired = false;
        for (int i = 0; i < 20 && !reacquired; i++) reacquired = right.launches();
        check(reacquired && sharedTarget(fire(right, 100, 0).ship) == enemy.ship, "acquires off-axis contact without a lock");
        home.ai = null;
        check(!right.holds() && !right.requested, "removing the AI returns control");

        world();
        home = home(100, .2f); home.owner = 0; player = home.ship;
        home.ai = mock(ShipAIPlugin.class, (n, a) -> null);
        float reach = 1000f + 2 * home.ship.getCollisionRadius();
        enemy = add(1, reach + 1f); home.target = enemy.ship;
        left = new Launcher(home);
        check(left.holds() && !left.requested, "player-side autopilot saves its charge beyond hull-to-hull range");
        enemy.loc.x = reach;
        for (int i = 0; i < 20 && !left.requested; i++) left.launches();
        check(left.requested && !left.held, "player-side autopilot launches at effective range");
        home.ai = null;
        check(!left.holds() && !left.requested, "switching to manual restores trigger control");
    }

    public static void main(String[] args) {
        aiLaunches();
        world(); Body home = home(100, .2f); Body enemy = add(0, 3000); home.target = enemy.ship;
        Body near = enemySwarm(1500, 300), far = enemySwarm(1500, 1500);
        Body swarm = fire(home, 200, 0);
        check(shotRemoved, "the projectile itself is gone"); check(swarm.vel.length() == 250f, "leaves at full speed");
        check(sharedTarget(swarm.ship) == enemy.ship, "given the target");
        fly(120, swarm);
        check(fragments(swarm.ship) == 50, "fifty fragments of its own"); check(fragments(home.ship) == 100, "Country Home's cloud untouched");
        RoilingSwarmEffect cloud = RoilingSwarmEffect.getSwarmFor(swarm.ship);
        double worst = 0, mean = 0; int lit = 0;
        for (RoilingSwarmEffect.SwarmMember p : cloud.getMembers()) {
            double d = Math.hypot(p.loc.x - swarm.loc.x, p.loc.y - swarm.loc.y); worst = Math.max(worst, d); mean += d / cloud.getMembers().size();
            if (p.flash != null && p.flash.getBrightness() == 1f && p.fader.getBrightness() == 1f) lit++;
        }
        check(lit == 50 && cloud.getParams().flashFringeColor.equals(CountryHomeCommandSwarmEffect.COMMAND_TEAL), "all lit bright teal: " + lit);
        check(mean > 15 && worst < 150, "a loose cloud: mean " + mean + ", worst " + worst);
        System.out.printf("in flight: 50 fragments, %.0f units from the body on average, %.0f at most%n", mean, worst);
        check(near.alive, "nothing flips from far away"); Set<ShipAPI> before = new HashSet<>(play);
        fly(180, swarm);
        check(!near.alive && far.alive, "enemy swarm within 500 flips, one 1,500 away does not");
        List<ShipAPI> made = new ArrayList<>(play); made.removeAll(before); check(made.size() == 1, "one flipped swarm");
        Body flipped = bodies.get(made.get(0));
        check(flipped.owner == 1 && fragments(flipped.ship) == 50 && sharedTarget(flipped.ship) == enemy.ship, "with its fifty fragments and the command swarm's target");
        swarm.vel.set(0, 0);
        fly(19 * 60 - 180); check(flipped.alive, "flipped swarm still fighting"); fly(5 * 60);
        check(!flipped.alive && swarm.alive, "flipped swarm dies after twenty seconds, the command swarm does not");

        Body late = enemySwarm(swarm.loc.x, 400); fly(10); check(!late.alive, "still converting while it lives");
        Body second = fire(home, 200, 0); check(second != swarm && swarm.alive && fragments(home.ship) == 100, "a second charge is a second swarm");
        for (Body b : new Body[] {swarm, second}) { play.remove(b.ship); b.alive = false; }
        Body after = enemySwarm(swarm.loc.x, 0); fly(30); check(after.alive, "a dead command swarm converts nothing");
        fly(25 * 60); check(plugins.isEmpty(), "nothing left running"); check(fragments(swarm.ship) == 0, "its fragments are gone");

        // Two per launcher.
        world(); home = home(100, .2f); home.target = add(0, 3000).ship; Launcher left = new Launcher(home), right = new Launcher(home);
        check(!left.holds(), "free to fire at the start"); Body one = fire(left, 200, 0); check(!left.holds(), "and with one out"); fire(left, 200, 0);
        check(left.holds() && left.holds(), "holds its charge with two out"); check(!right.holds(), "the other launcher has its own two");
        enemySwarm(200, 100); fly(10); check(left.holds() && !right.holds(), "converted swarms do not count");
        play.remove(one.ship); one.alive = false; check(!left.holds(), "free again when one dies");

        // One charge, whatever the ship's missile ammo bonus.
        int[] ammo = {2, 8}; WeaponAPI[] guns = new WeaponAPI[2];
        for (int i = 0; i < 2; i++) { int k = i; guns[i] = mock(WeaponAPI.class, (n, a) -> { if (n.equals("setMaxAmmo")) ammo[k] = (Integer) a[0]; return n.equals("getId") ? (k == 0 ? "chief_navigator_country_home_driver" : "other") : null; }); }
        var defense = new chiefnavigator.hullmods.DefenseSwarmHullmod();
        for (boolean damaged : new boolean[]{false, true}) {
            ShipHullSpecAPI hull = mock(ShipHullSpecAPI.class, (n,a) -> switch(n) {
                case "hasTag" -> !damaged && "threat".equals(a[0]);
                case "getBaseHullId" -> "chief_navigator_country_home";
                case "isDefaultDHull" -> damaged;
                default -> null;
            });
            ShipAPI carrier = mock(ShipAPI.class, (n,a) -> switch(n) {
                case "getAllWeapons" -> Arrays.asList(guns);
                case "getHullSpec" -> hull;
                case "setExtraOverlay" -> throw new AssertionError("Threat overlay on Country Home");
                default -> null;
            });
            ammo[0] = 2;
            defense.applyEffectsAfterShipCreation(carrier, "chief_navigator_defense_swarm");
            check(ammo[0] == 1, "swarm launcher works without overlay on damaged=" + damaged);
        }
        check(ammo[0] == 1 && ammo[1] == 8, "launcher capped at one charge, other weapons left alone");
        System.out.println("CommandSwarmRegression PASS: " + checks + " checks");
    }
}
