import java.util.*;

import org.lwjgl.util.vector.Vector2f;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.combat.*;
import com.fs.starfarer.api.loading.WeaponSlotAPI;
import com.fs.starfarer.api.plugins.ShipSystemStatsScript.State;

import chiefnavigator.quest.DriftingWallEncounter;
import chiefnavigator.systems.CommandArcAI;
import chiefnavigator.systems.CommandArcSystem;

/** Runs Command Arc through the state calls the engine makes, on vanilla Energy Lash's own script. */
public class CommandArcRegression {
    static int checks;
    static void check(boolean ok, String what) { checks++; if (!ok) throw new AssertionError(what); }
    static <T> T mock(Class<T> t, CountryHomeCombatFixture.Call c) { return CountryHomeCombatFixture.mock(t, c); }

    static class Unit {
        String hullId = "some_ship";
        final Vector2f loc; final int owner; Vector2f mouse; Unit parent; ShipAPI.HullSize size = ShipAPI.HullSize.CRUISER; ShipAPI target; final Map<String, Object> data = new HashMap<>();
        boolean phased, overloaded, alive = true, shieldsUp, fighter, piloted; float overload, cooldown, systemCooldown = 10f, emp; int arcs, uses;
        final Map<String, MutableStat> stat = new HashMap<>(); final List<WeaponAPI> weapons = new ArrayList<>(); final List<ShipAPI> modules = new ArrayList<>();
        CommandArcSystem script = new CommandArcSystem(); ShipAPI ship; ShipSystemAPI system;
        float value(String s) { return stat.get(s).getModifiedValue(); }
        Unit(int owner, float x) {
            this.owner = owner; loc = new Vector2f(x, 0);
            for (String s : new String[] {"getMaxSpeed", "getAcceleration", "getDeceleration"}) stat.put(s, new MutableStat(40));
            for (String s : new String[] {"getBallisticRoFMult", "getEnergyRoFMult", "getMissileRoFMult"}) stat.put(s, new MutableStat(1));
            MutableShipStatsAPI stats = mock(MutableShipStatsAPI.class, (n, a) -> n.equals("getEntity") ? this.ship : n.equals("getSystemRangeBonus") ? new StatBonus() : stat.get(n));
            FluxTrackerAPI flux = mock(FluxTrackerAPI.class, (n, a) -> { switch (n) {
                case "isOverloadedOrVenting": return overloaded; case "beginOverloadWithTotalBaseDuration": overloaded = true; overload = (Float) a[0]; phased = false; return null; default: return null; } });
            system = mock(ShipSystemAPI.class, (n, a) -> { switch (n) {
                case "setCooldown": systemCooldown = (Float) a[0]; return null; case "setCooldownRemaining": cooldown = (Float) a[0]; return null;
                case "getCooldownRemaining": return cooldown; case "getScript": return script; case "getState": return ShipSystemAPI.SystemState.IDLE; default: return null; } });
            ShipwideAIFlags flags = new ShipwideAIFlags();
            ShieldAPI shield = mock(ShieldAPI.class, (n, a) -> n.equals("isOn") ? shieldsUp : n.equals("getActiveArc") ? 360f : null);
            ship = mock(ShipAPI.class, (n, a) -> { switch (n) {
                case "getHullSpec": return mock(ShipHullSpecAPI.class, (u, v) -> u.equals("getHullId") ? hullId : null);
                case "getLocation": return loc; case "getOwner": return this.owner; case "isAlive": return alive; case "isHulk": return !alive; case "isPhased": return phased; case "isFighter": return fighter;
                case "getHullSize": return size; case "getCollisionRadius": return 100f; case "getMutableStats": return stats; case "getFluxTracker": return flux; case "getSystem": return system;
                case "getShipTarget": return target; case "getMouseTarget": return mouse; case "isStationModule": return parent != null; case "getParentStation": return parent == null ? null : parent.ship; case "getCustomData": return data; case "setCustomData": data.put((String) a[0], a[1]); return null; case "removeCustomData": data.remove(a[0]); return null;
                case "getAllWeapons": return weapons; case "getChildModulesCopy": return modules; case "getShield": return shield; case "getAIFlags": return flags;
                case "getShipAI": return piloted ? null : mock(ShipAIPlugin.class, (u, v) -> null);
                case "giveCommand": if (a[0] == ShipCommand.USE_SYSTEM) uses++; return null;
                case "getVariant": return mock(ShipVariantAPI.class, (u, v) -> u.equals("getHullVariantId") ? "some_ship" : null);
                case "getEngineController": return mock(ShipEngineControllerAPI.class, (u, v) -> null);
                default: return null; } });
            units.put(ship, this);
        }
        Unit size(ShipAPI.HullSize s) { size = s; return this; }
    }
    static Map<ShipAPI, Unit> units; static List<EveryFrameCombatPlugin> plugins; static List<Vector2f> starts; static CombatEngineAPI engine; static Unit home;

    static void world() {
        CountryHomeCombatFixture.reset(); // the game's settings stand-in
        units = new LinkedHashMap<>(); plugins = new ArrayList<>(); starts = new ArrayList<>();
        engine = mock(CombatEngineAPI.class, (n, a) -> { switch (n) {
            case "getPlayerShip": return home != null && home.piloted ? home.ship : null;
            case "getShips": return new ArrayList<>(units.keySet()); case "isEntityInPlay": return units.containsKey(a[0]);
            case "addPlugin": plugins.add((EveryFrameCombatPlugin) a[0]); return null; case "removePlugin": plugins.remove(a[0]); return null;
            case "spawnEmpArc": case "spawnEmpArcPierceShields":
                Unit hit = units.get(a[3]); hit.arcs++; hit.emp += (Float) a[6]; starts.add((Vector2f) a[1]); check((Float) a[5] == 0f, "no ordinary damage"); return mock(EmpArcEntityAPI.class, (x, y) -> null);
            default: return null; } });
        Global.setCombatEngine(engine);
        home = new Unit(1, 0).size(ShipAPI.HullSize.CAPITAL_SHIP);
        for (float y : new float[] {70, -70}) {
            WeaponSlotAPI slot = mock(WeaponSlotAPI.class, (n, a) -> n.equals("computePosition") ? new Vector2f(50, y) : null);
            home.weapons.add(mock(WeaponAPI.class, (n, a) -> n.equals("getId") ? "pdlaser" : null));
            home.weapons.add(mock(WeaponAPI.class, (n, a) -> n.equals("getId") ? "chief_navigator_country_home_driver" : n.equals("getSlot") ? slot : null));
        }
    }
    static void run(float seconds) { for (int i = 0; i < Math.round(seconds * 60); i++) for (EveryFrameCombatPlugin p : new ArrayList<>(plugins)) p.advance(1 / 60f, null); }
    static void fire() {
        MutableShipStatsAPI s = home.ship.getMutableStats();
        home.script.apply(s, "x", State.IDLE, 0f); home.script.apply(s, "x", State.IN, .5f); home.script.apply(s, "x", State.ACTIVE, 1f); home.script.apply(s, "x", State.ACTIVE, 1f);
        home.script.apply(s, "x", State.OUT, .5f); home.script.apply(s, "x", State.COOLDOWN, 0f);
    }
    static Unit aiPicks() {
        CommandArcAI ai = new CommandArcAI(); ai.init(home.ship, home.system, home.ship.getAIFlags(), engine); home.uses = 0;
        for (int i = 0; i < 90 && home.uses == 0; i++) ai.advance(1 / 60f, null, null, home.target);
        return home.uses == 0 ? null : units.get(home.ship.getAIFlags().getCustom(ShipwideAIFlags.AIFlags.CUSTOM1));
    }

    public static void main(String[] args) {
        // Enemy.
        world(); Unit enemy = new Unit(0, 3100); home.target = enemy.ship; check(home.script.isUsable(home.system, home.ship), "in range");
        fire(); run(.2f);
        check(enemy.arcs == 3 && enemy.emp == 9000f, "three arcs of 3,000 EMP"); check(home.cooldown == 10f && home.systemCooldown == 10f, "ten-second cooldown"); check(!enemy.overloaded, "no overload when not phased");
        check(starts.stream().allMatch(v -> Math.abs(v.y) == 70f) && starts.get(0).y != starts.get(1).y, "arcs leave from both launchers");
        world(); enemy = new Unit(0, 3100); enemy.phased = true; home.target = enemy.ship; fire(); run(.2f);
        check(enemy.arcs == 3 && !enemy.phased && enemy.overload == 1f && home.cooldown == 20f, "phased: dephased, doubled cooldown");
        enemy.overloaded = false; run(.1f); check(plugins.isEmpty(), "nothing left running");
        world(); enemy = new Unit(0, 3300); home.target = enemy.ship; check(!home.script.isUsable(home.system, home.ship), "out of range beyond 3,000 between hulls");

        // Ally.
        world(); Unit ally = new Unit(1, 900); Unit module = new Unit(1, 900); units.remove(module.ship); ally.modules.add(module.ship); home.target = ally.ship; fire(); run(.1f);
        check(ally.arcs == 1 && ally.emp == 0f, "one harmless arc"); check(ally.value("getMaxSpeed") == 90f && ally.value("getAcceleration") == 140f, "+50 speed, and the acceleration to use it");
        for (String r : new String[] {"getBallisticRoFMult", "getEnergyRoFMult", "getMissileRoFMult"}) check(ally.value(r) == 1.25f && module.value(r) == 1.25f, "25% faster fire " + r);
        check(home.cooldown == 10f && !home.script.isUsable(home.system, home.ship), "cooldown ten, and an energized ally is not hit again");
        run(9.8f); check(ally.value("getMaxSpeed") == 90f, "still on just before ten seconds"); run(.2f);
        check(ally.value("getMaxSpeed") == 40f && ally.value("getAcceleration") == 40f && ally.value("getEnergyRoFMult") == 1f && module.value("getBallisticRoFMult") == 1f && plugins.isEmpty() && ally.data.isEmpty(), "fully gone after ten seconds");
        fire(); run(1f); ally.alive = false; run(.1f); check(plugins.isEmpty(), "ends if the ally dies");

        // Targets it must refuse.
        world(); Unit fighter = new Unit(0, 300); fighter.fighter = true; home.target = fighter.ship; check(!home.script.isUsable(home.system, home.ship), "not fighters");
        world(); Unit hulk = new Unit(0, 300); hulk.alive = false; home.target = hulk.ship; check(!home.script.isUsable(home.system, home.ship), "not wrecks");
        world(); check(!home.script.isUsable(home.system, home.ship), "not itself");

        // Player targeting: R first, friend or foe, then the cursor.
        world(); home.piloted = true; enemy = new Unit(0, 900); ally = new Unit(1, -900); home.mouse = new Vector2f(900, 0); home.target = ally.ship;
        check("READY".equals(home.script.getInfoText(home.system, home.ship)), "READY on an ally"); fire(); run(.1f); check(ally.arcs == 1 && enemy.arcs == 0, "the R target wins over the cursor");
        check("NO TARGET".equals(home.script.getInfoText(home.system, home.ship)), "an energized ally in range is not called out of range");
        home.target = enemy.ship; home.mouse = new Vector2f(-900, 0); fire(); run(.2f); check(enemy.arcs == 3 && ally.arcs == 1, "and R on an enemy likewise");
        home.target = null; home.mouse = new Vector2f(900, 0); fire(); run(.2f); check(enemy.arcs == 6, "nothing selected: nearest the cursor");
        Unit far = new Unit(0, 5000); home.target = far.ship; check(!home.script.isUsable(home.system, home.ship) && "OUT OF RANGE".equals(home.script.getInfoText(home.system, home.ship)), "a far R target is not swapped for another");
        world(); home.piloted = true; ally = new Unit(1, 900); module = new Unit(1, 950); module.parent = ally; ally.modules.add(module.ship); home.target = module.ship; fire(); run(.1f);
        check(ally.arcs == 1 && ally.value("getMaxSpeed") == 90f && module.value("getEnergyRoFMult") == 1.25f, "R on an ally's module energizes the whole ship");

        // AI.
        world(); check(aiPicks() == null, "AI waits with nothing in range");
        world(); enemy = new Unit(0, 1000); check(aiPicks() == enemy, "AI hits an open enemy");
        world(); enemy = new Unit(0, 3100); check(aiPicks() == enemy, "AI uses the full range"); world(); new Unit(0, 3300); check(aiPicks() == null, "and no further");
        check(com.fs.starfarer.api.impl.combat.threat.EnergyLashSystemScript.MAX_LASH_RANGE == 1500f && com.fs.starfarer.api.impl.combat.threat.EnergyLashSystemScript.EMP_DAMAGE == 1500f, "vanilla Energy Lash untouched");
        world(); enemy = new Unit(0, 1000); enemy.shieldsUp = true; check(aiPicks() == null, "AI does not waste arcs on shields");
        Unit wall = new Unit(1, 850).size(ShipAPI.HullSize.CAPITAL_SHIP);
        wall.hullId = DriftingWallEncounter.BASE_HULL_ID;
        Unit reactor = new Unit(1, 900);
        reactor.hullId = DriftingWallEncounter.REACTOR_HULL_ID;
        reactor.parent = wall;
        wall.modules.add(reactor.ship);
        home.target = reactor.ship;
        check(!home.script.isUsable(home.system, home.ship), "Selecting the reactor cannot energize the Wall");
        home.target = null;
        check(aiPicks() == null, "Country Home skips the occupied Wall even with an enemy beside it");
        ally = new Unit(1, 800); check(aiPicks() == ally, "AI energizes an ally in the fight instead");
        fire(); run(.1f);
        check(ally.arcs == 1 && wall.arcs == 0 && reactor.arcs == 0
                && reactor.value("getEnergyRoFMult") == 1f, "Only the escort receives the boost");
        world(); ally = new Unit(1, 800); check(aiPicks() == null, "AI leaves idle allies alone");
        world(); ally = new Unit(1, 800).size(ShipAPI.HullSize.CAPITAL_SHIP); enemy = new Unit(0, 1300); enemy.phased = true; check(aiPicks() == enemy, "AI puts a phased enemy first");
        fire(); run(.2f); check(enemy.arcs == 3 && ally.arcs == 0, "and the arcs go where the AI picked");
        System.out.println("CommandArcRegression PASS: " + checks + " checks");
    }
}
