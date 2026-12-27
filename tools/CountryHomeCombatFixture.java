import java.awt.Color;
import java.lang.reflect.Proxy;
import java.util.*;

import org.lwjgl.util.vector.Vector2f;

import com.fs.starfarer.api.*;
import com.fs.starfarer.api.combat.*;
import com.fs.starfarer.api.graphics.SpriteAPI;
import com.fs.starfarer.api.impl.combat.threat.*;


/** A stand-in combat engine that runs the real vanilla fragment swarms, for Country Home's tests. */
public class CountryHomeCombatFixture {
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
        ShipAIPlugin ai;
        boolean phased, holdFire;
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
                case "getShipAI": return ai; case "isHoldFire": return holdFire;
                case "isPhased": return phased; case "isTargetable": return alive;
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
    static Object sharedTarget(ShipAPI swarm) {
        Object d = swarm.getWing().getCustomData().get("SharedSwarmWingData");
        return d == null ? null : ((ThreatSwarmAI.SharedSwarmWingData) d).target;
    }
}
