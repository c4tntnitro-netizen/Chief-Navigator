import java.awt.Color;
import java.lang.reflect.Proxy;
import java.util.*;

import org.lwjgl.util.vector.Vector2f;

import com.fs.starfarer.api.*;
import com.fs.starfarer.api.combat.*;
import com.fs.starfarer.api.graphics.SpriteAPI;
import com.fs.starfarer.api.impl.combat.threat.*;
import com.fs.starfarer.api.plugins.ShipSystemStatsScript.State;

import chiefnavigator.systems.SwarmDissipationAI;
import chiefnavigator.systems.SwarmDissipationSystem;
import chiefnavigator.weapons.CountryHomeCommandSwarmEffect;

/**
 * Runs Dissipation Protocol on the real vanilla fragment swarms, phase-mode script and
 * MutableStat, with a stand-in engine whose flux tracker vents by the installed
 * FluxTracker's formula (dissipation x 2 x vent rate multiplier).
 */
public class SwarmDissipationRegression {
    interface Call { Object invoke(String name, Object[] args); }
    static int checks;
    static void check(boolean ok, String what) { checks++; if (!ok) throw new AssertionError(what); }
    static <T> T mock(Class<T> type, Call call) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] {type}, (p, m, a) -> {
            if (m.getName().equals("hashCode")) return System.identityHashCode(p);
            if (m.getName().equals("equals")) return p == a[0];
            if (m.getName().equals("toString")) return type.getSimpleName();
            Object v = call.invoke(m.getName(), a);
            if (v != null) return v;
            Class<?> r = m.getReturnType();
            if (r == boolean.class) return false;
            if (r == float.class) return 0f;
            if (r == int.class) return 0;
            return null;
        }));
    }

    static final float DT = 1 / 60f, MAX_FLUX = 48000f, DISSIPATION = 2500f;
    static class Body {
        Vector2f loc = new Vector2f(), vel = new Vector2f();
        Map<String, Object> data = new HashMap<>();
        float facing, flux; int owner; boolean fighter, alive = true, venting, overloaded; int uses;
        MutableStat ventRate = new MutableStat(1f), time = new MutableStat(1f);
        ShipAPI ship, target; FighterWingAPI wing; List<ShipAPI> members = new ArrayList<>();
        MutableShipStatsAPI stats = mock(MutableShipStatsAPI.class, (n, a) -> n.equals("getTimeMult") ? time
                : n.equals("getVentRateMult") ? ventRate : n.equals("getZeroFluxSpeedBoost") ? new MutableStat(50f) : n.equals("getEntity") ? this.ship : null);
        FluxTrackerAPI tracker = mock(FluxTrackerAPI.class, (n, a) -> switch (n) {
            case "getCurrFlux" -> flux; case "getMaxFlux" -> MAX_FLUX; case "isVenting" -> venting;
            case "isOverloadedOrVenting" -> venting || overloaded; case "stopVenting" -> { venting = false; yield null; }
            case "setCurrFlux" -> { flux = (Float) a[0]; yield null; } default -> null; });
        Body(int owner, boolean fighter) {
            this.owner = owner; this.fighter = fighter;
            ship = mock(ShipAPI.class, (n, a) -> { switch (n) {
                case "getLocation": return loc; case "getVelocity": return vel; case "getFacing": return facing;
                case "getCustomData": return data; case "setCustomData": data.put((String) a[0], a[1]); return null;
                case "getOwner": case "getOriginalOwner": return this.owner; case "isFighter": return this.fighter;
                case "isAlive": return alive; case "isHulk": return !alive; case "getHullLevel": return 1f;
                case "getMutableStats": return stats; case "getFluxTracker": return tracker;
                case "getFluxLevel": return flux / MAX_FLUX; case "getShipTarget": return target;
                case "getHullSize": return this.fighter ? ShipAPI.HullSize.FIGHTER : ShipAPI.HullSize.CAPITAL_SHIP;
                case "getCollisionRadius": return this.fighter ? 8f : 380f; case "getMaxSpeed": case "getMaxSpeedWithoutBoost": return 250f;
                case "getAllWeapons": return Collections.emptyList(); case "getWing": return wing;
                case "getHullSpec": return mock(ShipHullSpecAPI.class, (x, y) -> x.equals("getBaseHullId") && this.fighter ? SwarmLauncherEffect.ATTACK_SWARM_HULL : null);
                case "getVariant": return mock(ShipVariantAPI.class, (x, y) -> x.equals("getHullVariantId") ? SwarmLauncherEffect.ATTACK_SWARM_VARIANT : null);
                case "getArmorGrid": return mock(ArmorGridAPI.class, (x, y) -> null);
                case "giveCommand": if (a[0] == ShipCommand.VENT_FLUX && !venting && !overloaded) venting = true; return null;
                case "useSystem": uses++; return null;
                default: return null; } });
        }
    }
    static Map<String, Object> data; static Set<ShipAPI> play; static List<EveryFrameCombatPlugin> plugins; static List<RoilingSwarmEffect> clouds;
    static Map<ShipAPI, Body> bodies; static int spawned; static boolean paused;
    static CombatEngineAPI engine;

    static void reset() {
        data = new HashMap<>(); play = new LinkedHashSet<>(); plugins = new ArrayList<>(); clouds = new ArrayList<>(); bodies = new IdentityHashMap<>(); spawned = 0; paused = false;
        CombatFleetManagerAPI manager = mock(CombatFleetManagerAPI.class, (n, a) -> {
            if (n.equals("spawnShipOrWing")) {
                check(a[0].equals(SwarmLauncherEffect.ATTACK_SWARM_WING), "spawns vanilla Attack Swarms");
                Body b = new Body(1, true); b.loc.set((Vector2f) a[1]); b.facing = (Float) a[2]; b.members.add(b.ship);
                Map<String, Object> wd = new HashMap<>();
                b.wing = mock(FighterWingAPI.class, (w, v) -> w.equals("getWingId") ? a[0] : w.equals("getWingMembers") ? b.members : w.equals("getCustomData") ? wd : null);
                play.add(b.ship); bodies.put(b.ship, b); spawned++; return b.ship;
            }
            if (n.equals("removeDeployed")) for (ShipAPI s : ((FighterWingAPI) a[0]).getWingMembers()) { play.remove(s); bodies.get(s).alive = false; }
            return null;
        });
        engine = mock(CombatEngineAPI.class, (n, a) -> { switch (n) {
            case "getCustomData": return data; case "isPaused": return paused; case "getFleetManager": return manager;
            case "getShips": return new ArrayList<>(play); case "isAwareOf": return true;
            case "isEntityInPlay": case "isShipAlive": return play.contains(a[0]) && ((ShipAPI) a[0]).isAlive();
            case "addPlugin": plugins.add((EveryFrameCombatPlugin) a[0]); return null;
            case "removePlugin": plugins.remove(a[0]); return null;
            case "addLayeredRenderingPlugin":
                Vector2f at = new Vector2f(); CombatEntityAPI e = mock(CombatEntityAPI.class, (x, y) -> x.equals("getLocation") ? at : null);
                ((CombatLayeredRenderingPlugin) a[0]).init(e); clouds.add((RoilingSwarmEffect) a[0]); return e;
            default: return null; } });
        Global.setCombatEngine(engine);
        Global.setSettings(mock(SettingsAPI.class, (n, a) -> n.startsWith("getAngleInDegrees") ? angle(a) : n.equals("getColor") ? Color.WHITE : n.equals("getSprite") ? mock(SpriteAPI.class, (x, y) -> null) : null));
        Global.setSoundPlayer(mock(SoundPlayerAPI.class, (n, a) -> null));
    }
    /** The game's settings object does Misc's angle maths; a stand-in has to as well. */
    static float angle(Object[] a) {
        Vector2f to = (Vector2f) a[a.length - 1], from = a.length == 2 ? (Vector2f) a[0] : new Vector2f();
        return ((float) Math.toDegrees(Math.atan2(to.y - from.y, to.x - from.x)) + 360f) % 360f;
    }
    static Body add(int owner, float x) { Body b = new Body(owner, false); b.loc.set(x, 0); play.add(b.ship); bodies.put(b.ship, b); return b; }
    static Body home(int fragments, float fluxLevel) {
        Body b = add(1, 0); b.flux = MAX_FLUX * fluxLevel;
        RoilingSwarmEffect c = FragmentSwarmHullmod.createSwarmFor(b.ship);
        c.getParams().withInitialMembers = false; c.getParams().withRespawn = false; c.addMembers(fragments);
        return b;
    }
    static void frame() {
        for (Body b : new ArrayList<>(bodies.values())) if (b.venting) { b.flux = Math.max(0, b.flux - DISSIPATION * 2f * b.ventRate.getModifiedValue() * DT); if (b.flux <= 0) b.venting = false; }
        for (RoilingSwarmEffect c : new ArrayList<>(clouds)) c.advance(DT);
        for (EveryFrameCombatPlugin p : new ArrayList<>(plugins)) p.advance(DT, Collections.emptyList());
    }
    /** Share of the bar vented, and seconds it took, from this flux with this many fragments. */
    static float[] vent(int fragments, float level) {
        reset(); Body h = home(fragments, level); new SwarmDissipationSystem().apply(h.stats, "x", State.IN, 0f);
        int f = 0; while (h.venting) { frame(); f++; }
        frame(); check(h.ventRate.getModifiedValue() == 1f, "vent rate restored");
        return new float[] {level - h.flux / MAX_FLUX, f * DT};
    }
    static boolean near(float a, float b) { return Math.abs(a - b) < .0005f; }
    static boolean usable(int fragments, float level) { reset(); return SwarmDissipationSystem.canDissipate(home(fragments, level).ship); }
    static Object sharedTarget(ShipAPI swarm) {
        Object d = swarm.getWing().getCustomData().get("SharedSwarmWingData");
        return d == null ? null : ((ThreatSwarmAI.SharedSwarmWingData) d).target;
    }

    public static void main(String[] args) {
        for (float level : new float[] {1f, .8f, .55f}) check(near(vent(100, level)[0], .5f), "100 fragments vent half the bar from " + level);
        check(near(vent(40, .9f)[0], .2f) && near(vent(1, .9f)[0], .005f), "every fragment vents the same flat amount");
        check(near(vent(100, .3f)[0], .3f) && near(vent(200, 1f)[0], 1f) && near(vent(250, 1f)[0], 1f), "stops at empty");
        check(Math.abs(vent(100, 1f)[1] - MAX_FLUX * .5f / (DISSIPATION * 10f)) < .05f, "at 10x dissipation");
        check(usable(1, 1f) && !usable(0, 1f), "usable with any fragments, not with none");
        check(!usable(100, 0f), "nothing to vent, not usable");
        reset(); Body o = home(100, .5f); o.overloaded = true; check(!SwarmDissipationSystem.canDissipate(o.ship), "not while overloaded");
        o.overloaded = false; o.venting = true; check(!SwarmDissipationSystem.canDissipate(o.ship), "not while venting");

        // Full use: cloud of 90, one near Attack Swarm, one far Attack Swarm.
        reset();
        Body h = home(90, 1f); Body enemy = add(0, 2000); Body other = add(0, 900); h.target = enemy.ship;
        ShipAPI near = CountryHomeCommandSwarmEffect.spawnSwarm(engine, 1, h.ship, new Vector2f(1000, 0), 0);
        ShipAPI far = CountryHomeCommandSwarmEffect.spawnSwarm(engine, 1, h.ship, new Vector2f(3000, 0), 0);
        RoilingSwarmEffect.getSwarmFor(near).addMembers(30); RoilingSwarmEffect.getSwarmFor(far).addMembers(30);
        List<ShipAPI> commanded = CountryHomeCommandSwarmEffect.commanded(h.ship, engine); commanded.add(near); commanded.add(far);
        check(SwarmDissipationSystem.availableFragments(h.ship, engine) == 120, "cloud and nearby swarms count, far ones do not");
        SwarmDissipationSystem sys = new SwarmDissipationSystem();
        sys.apply(h.stats, "x", State.IN, 0f);
        check(h.venting && h.ventRate.getModifiedValue() == 5f, "vents at 10x dissipation");
        sys.apply(h.stats, "x", State.ACTIVE, 1f); sys.apply(h.stats, "x", State.OUT, .5f); sys.unapply(h.stats, "x");
        check(spawned == 4, "released once, as two new swarms");
        check(RoilingSwarmEffect.getSwarmFor(h.ship).getNumActiveMembers() == 0, "whole cloud spent");
        int carried = 0, lit = 0;
        for (ShipAPI s : play) if (s.isFighter() && s != far) {
            RoilingSwarmEffect c = RoilingSwarmEffect.getSwarmFor(s);
            check(VoltaicDischargeOnFireEffect.isSwarmPhaseMode(s), "vanilla phase mode on");
            check(sharedTarget(s) == enemy.ship, "ordered at the ship's target");
            carried += c.getNumActiveMembers(); for (RoilingSwarmEffect.SwarmMember m : c.getMembers()) if (m.flash != null) lit++;
        }
        check(carried == 120 && lit == 120, "no fragment lost, all lit");
        check(!VoltaicDischargeOnFireEffect.isSwarmPhaseMode(far) && commanded.size() == 1 && commanded.get(0) == far, "far swarm untouched and still commanded");
        paused = true; for (int i = 0; i < 600; i++) for (EveryFrameCombatPlugin p : new ArrayList<>(plugins)) p.advance(DT, null); paused = false;
        check(play.contains(near), "pausing does not age the swarms");
        int f = 0; while (h.venting) { frame(); f++; }
        check(near(h.flux / MAX_FLUX, .4f) && Math.abs(f * DT - MAX_FLUX * .6f / (DISSIPATION * 10f)) < .05f, "cloud and nearby swarm, 120 fragments, vent 60%");
        frame(); check(h.ventRate.getModifiedValue() == 1f, "vent rate back to normal after the vent");
        while (f * DT < 4.8f) { frame(); f++; }
        check(play.contains(near), "still fighting just before five seconds");
        for (ShipAPI s : play) if (s.isFighter() && s != far) for (RoilingSwarmEffect.SwarmMember m : RoilingSwarmEffect.getSwarmFor(s).getMembers()) check(m.flash != null && m.flash.getBrightness() == 1f, "stays lit");
        while (f * DT < 5.2f) { frame(); f++; }
        check(!play.contains(near) && play.contains(far) && play.size() == 4, "energized swarms dead, everything else in play");
        for (; f * DT < 14f; f++) frame();
        check(plugins.isEmpty(), "no plugin left running");
        check(RoilingSwarmEffect.getSwarmFor(near) == null, "their fragments faded out");
        check(RoilingSwarmEffect.getSwarmFor(far).getNumActiveMembers() >= 30, "far swarm keeps its fragments");

        // Second use works, with only nearby Attack Swarms and no target in play.
        reset(); h = home(0, .3f); near = CountryHomeCommandSwarmEffect.spawnSwarm(engine, 1, h.ship, new Vector2f(200, 0), 0);
        RoilingSwarmEffect.getSwarmFor(near).addMembers(24); CountryHomeCommandSwarmEffect.commanded(h.ship, engine).add(near);
        check(SwarmDissipationSystem.canDissipate(h.ship), "nearby Attack Swarms alone can cover it");
        sys.apply(h.stats, "x", State.IN, 0f); check(h.venting && spawned == 1 && sharedTarget(near) == null, "releases again without a cloud or target");
        // Ship destroyed mid-vent.
        h.alive = false; h.venting = false; play.remove(h.ship); for (int i = 0; i < 900; i++) frame();
        check(plugins.isEmpty() && !play.contains(near), "cleans up after the ship dies");

        // AI.
        for (Object[] t : new Object[][] {{.4f, 100, false, 0}, {.5f, 100, false, 1}, {.6f, 39, false, 0}, {.6f, 40, false, 1}, {.6f, 100, true, 0}, {.9f, 20, true, 1}, {.9f, 19, false, 0}}) {
            reset(); Body a = home((Integer) t[1], (Float) t[0]);
            ShipSystemAPI ss = mock(ShipSystemAPI.class, (n, x) -> n.equals("getState") ? ShipSystemAPI.SystemState.IDLE : n.equals("canBeActivated") ? true : null);
            SwarmDissipationAI ai = new SwarmDissipationAI(); ai.init(a.ship, ss, null, engine);
            for (int i = 0; i < 60 && a.uses == 0; i++) ai.advance(DT, (Boolean) t[2] ? new Vector2f(1, 0) : null, null, null);
            check(a.uses == (Integer) t[3], "AI at flux " + t[0] + ", fragments " + t[1] + ", missiles " + t[2]);
        }
        System.out.println("SwarmDissipationRegression PASS: " + checks + " checks");
    }
}
