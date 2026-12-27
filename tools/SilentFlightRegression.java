package chiefnavigator.systems;

import com.fs.starfarer.api.*;
import com.fs.starfarer.api.combat.*;
import com.fs.starfarer.api.plugins.ShipSystemStatsScript.State;
import java.util.*;
import com.fs.starfarer.api.graphics.SpriteAPI;
import chiefnavigator.systems.SilentFlight.Decoy;
import java.lang.reflect.Proxy;
import org.lwjgl.util.vector.Vector2f;

public class SilentFlightRegression {
    interface Call { Object invoke(String name, Object[] args); }
    static int checks;
    static void check(boolean value, String msg) { checks++; if (!value) throw new AssertionError(msg); }
    static <T> T stub(Class<T> type, Call call) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class[]{type}, (p,m,a) -> {
            if (m.getName().equals("hashCode")) return System.identityHashCode(p);
            if (m.getName().equals("equals")) return p == a[0];
            Object answer = call.invoke(m.getName(),a);
            if (answer != null) return answer;
            if (m.getReturnType() == boolean.class) return false;
            if (m.getReturnType() == float.class) return 0f;
            if (m.getReturnType() == int.class) return 0;
            return null;
        }));
    }
    static float alpha = 0.8f;
    static boolean phased;
    static ShipAPI target, order;
    static List<Decoy> images = new ArrayList<>();
    static List<String> drawn = new ArrayList<>();
    static Set<Vector2f> velocities = new HashSet<>();

    static int shots, removed;
    static final Set<ShipAPI> destroyed = Collections.newSetFromMap(new IdentityHashMap<>());
    static boolean retreat, alive = true;

    static ShipAPI platform() {
        Vector2f pos = new Vector2f(), velocity = new Vector2f();
        MutableStat hullDamage = new MutableStat(1f);
        ShipAPI[] aim = {null}, self = {null};
        CollisionClass[] collision = {CollisionClass.SHIP}; // Ravelin is a frigate hull.
        WeaponAPI gun = stub(WeaponAPI.class,(n,a)->switch(n) {
            case "getLocation" -> pos;
            case "getRange" -> 450f;
            case "getProjectileSpeed" -> 800f;
            case "setForceFireOneFrame" -> { if ((boolean)a[0]) shots++; yield null; }
            default -> null;
        });
        return self[0] = stub(ShipAPI.class,(n,a)->switch(n) {
            case "getLocation" -> pos;
            case "getVelocity" -> velocity;
            case "getAIFlags" -> null;
            case "isAlive" -> !destroyed.contains(self[0]);
            case "isTargetable" -> hullDamage.getModifiedValue() > 0f && !destroyed.contains(self[0]);
            case "setShipTarget" -> aim[0] = (ShipAPI)a[0];
            case "getShipTarget" -> aim[0];
            case "getMutableStats" -> stub(MutableShipStatsAPI.class,(k,b)->hullDamage);
            case "getWeaponGroupsCopy" -> List.of();
            case "getAllWeapons" -> List.of(gun);
            case "setCollisionClass" -> collision[0] = (CollisionClass)a[0];
            case "getCollisionClass" -> collision[0];
            default -> null;
        });
    }

    public static void main(String[] args) {
        Map<String,Object> data = new HashMap<>();
        ShipAPI ship = stub(ShipAPI.class, (n,a) -> switch(n) {
            case "isAlive" -> alive;
            case "isRetreating" -> retreat;
            case "getCustomData" -> data;
            case "setCustomData" -> data.put((String)a[0],a[1]);
            case "isPhased" -> phased;
            case "setPhased" -> phased = (boolean)a[0];
            case "getExtraAlphaMult" -> alpha;
            case "setExtraAlphaMult" -> alpha = (float)a[0];
            case "getLocation" -> new Vector2f();
            case "getShipTarget" -> order;
            default -> null;
        });
        Vector2f location = new Vector2f(500,500);
        ShipAPI player = stub(ShipAPI.class,(n,a)->switch(n) {
            case "getOwner" -> 1;
            case "isAlive" -> true;
            case "getLocation" -> location;
            case "getVelocity" -> new Vector2f();
            case "getCollisionRadius" -> 25f;
            case "getCollisionClass" -> CollisionClass.SHIP;
            case "getShipTarget" -> target;
            case "setShipTarget" -> target = (ShipAPI)a[0];
            default -> null;
        });
        order = player;
        Global.setCombatEngine(stub(CombatEngineAPI.class,(n,a)-> {
            if (n.equals("createFXDrone")) return platform();
            if (n.equals("addEntity")) {
                check(((ShipAPI)a[0]).getCollisionClass() == CollisionClass.FIGHTER, "hittable without ramming the Raptor on launch");
                return null;
            }
            if (n.equals("removeEntity")) { removed++; return null; }
            if (n.equals("isEntityInPlay")) return true;
            if (n.equals("getPlayerShip")) return player;
            if (n.equals("getTotalElapsedTime")) return 1f;
            if (n.equals("getShips")) return List.of(ship, player);
            if (n.equals("getFogOfWar")) return null;
            if (n.equals("isPaused")) return false;
            if (n.equals("addLayeredRenderingPlugin")) {
                Decoy d = (Decoy)a[0];
                images.add(d);
                velocities.add(new Vector2f(d.drift));
                Vector2f pos = new Vector2f();
                CombatEntityAPI marker = stub(CombatEntityAPI.class,(k,b)->k.equals("getLocation")?pos:null);
                d.init(marker);
                return marker;
            }
            throw new AssertionError("unexpected engine call " + n);
        }));
        MutableShipStatsAPI stats = stub(MutableShipStatsAPI.class,(n,a)->n.equals("getEntity")?ship:null);
        SilentFlight system = new SilentFlight();
        Global.setSettings(stub(SettingsAPI.class,(n,a)->switch(n) {
            case "getVariant" -> {
                check(a[0].equals("ravelin_Standard"),"standard weapons");
                yield stub(ShipVariantAPI.class,(k,b)->stub(ShipVariantAPI.class,(x,y)->null));
            }
            case "getHullSpec" -> stub(ShipHullSpecAPI.class,(k,b)->k.equals("getSpriteName")?a[0]:null);
            case "getSprite" -> stub(SpriteAPI.class,(k,b)-> {
                if (k.equals("renderAtCenter")) drawn.add((String)a[0]);
                return null;
            });
            default -> null;
        }));
        target = ship;
        system.apply(stats,"test",State.IN,0.5f);
        check(target == null && phased && alpha == 0.4f,"lock break and fade");
        system.apply(stats,"test",State.ACTIVE,1f);
        check(alpha == 0f,"hidden");
        system.apply(stats,"test",State.OUT,0.5f);
        check(alpha == 0.4f && images.size() == 1 && !images.get(0).guard,"one attacker across all activation phases");
        system.unapply(stats,"test");
        check(!phased && alpha == 0.8f,"restored");
        target = player;
        phased = true;
        system.apply(stats,"test",State.IN,0.3f);
        system.unapply(stats,"test");
        check(phased && alpha == 0.8f && target == player && images.size() == 2 && !images.get(1).guard,"second use adds one attacker");
        phased = false;
        ViewportAPI view = stub(ViewportAPI.class,(n,a)->n.equals("getAlphaMult")?1f:null);
        system.apply(stats,"test",State.IN,0.2f);
        system.unapply(stats,"test");
        check(images.size() == 3 && velocities.size() == 3 && images.get(2).guard,"third use adds the guard");
        target = ship;
        system.apply(stats,"test",State.ACTIVE,1f);
        check(images.size() == 3 && phased && target == null && removed == 0, "at cap, phase and break lock without replacing survivors");
        system.unapply(stats,"test");
        for (Decoy d : images) d.advance(0.7f);
        check(shots == 0,"out of range");
        Decoy first = images.get(0);
        first.render(null,view);
        check(drawn.equals(List.of("chief_navigator_silent_raptor")), "concealed at range");
        drawn.clear();
        location.set(first.getEntity().getLocation());
        location.x += 377f;
        first.advance(0.001f);
        check(!first.exposed && shots == 1,"disguised attack outside trigger");
        check(first.platform.isTargetable() && first.platform.getCollisionClass() == CollisionClass.FIGHTER,
                "disguised drone can be locked and hit");
        check(first.platform.getLocation().equals(first.getEntity().getLocation()), "hitbox follows the decoy");
        target = first.platform;
        order = null;
        first.advance(0.001f);
        check(shots == 2 && first.platform.getShipTarget() == player, "Fires without the Eagle's manual lock");
        location.x -= 4f;
        for (Decoy d : images) d.advance(0.001f);
        check(first.exposed && images.subList(1,3).stream().noneMatch(d->d.exposed),"individual reveal");
        int before = shots;
        location.x -= 160f;
        first.advance(0.25f);
        check(shots > before,"revealed attack");
        check(first.platform.isTargetable() && target == first.platform
                && first.platform.getCollisionClass() == CollisionClass.FIGHTER, "reveal preserves lock and collision");
        location.set(500,500);
        first.advance(0.3f);
        first.render(null,view);
        check(drawn.equals(List.of("ravelin")), "drone remains after departure");
        check(!first.isExpired(),"active");
        check(images.stream().filter(d->d.guard).count()==1,"one escort in a full wing");
        Decoy escort = images.get(2);
        order = stub(ShipAPI.class,(n,a)->switch(n) {
            case "getOwner" -> 1;
            case "isAlive" -> true;
            case "getLocation" -> new Vector2f(-900,0);
            case "getVelocity" -> new Vector2f();
            default -> null;
        });
        float start = first.getEntity().getLocation().length();
        for (int i=0;i<400;i++) {
            first.advance(0.05f);
            escort.advance(0.05f);
        }
        check(first.getEntity().getLocation().x < -600f,"attacker switches to mother's target");
        check(escort.getEntity().getLocation().length()<120f,"guard stays with mother");
        check(!first.isExpired() && first.getEntity().getLocation().length()>start,"persistent pursuit");
        Decoy second = images.get(1);
        destroyed.add(second.platform);
        system.apply(stats,"test",State.IN,0.1f);
        system.unapply(stats,"test");
        second.advance(0.1f);
        check(second.isExpired() && removed == 1 && images.size() == 4, "same-frame loss opens exactly one slot");
        check(!images.get(3).guard && images.get(3).bearing == second.bearing && !escort.isExpired(),
                "replaces the lost attacker without duplicating the escort");
        destroyed.add(escort.platform);
        escort.advance(0.05f);
        check(escort.isExpired() && removed == 2, "destroyed drone and disguise clear together");
        system.apply(stats,"test",State.IN,0.1f);
        system.unapply(stats,"test");
        check(images.size() == 5 && images.get(4).guard && images.stream().filter(d->!d.isExpired()).count() == 3,
                "next activation replaces the guard");
        Map<String,Object> otherData = new HashMap<>();
        ShipAPI other = stub(ShipAPI.class,(n,a)->switch(n) {
            case "isAlive" -> true;
            case "getLocation" -> new Vector2f();
            case "getCustomData" -> otherData;
            case "setCustomData" -> otherData.put((String)a[0],a[1]);
            default -> null;
        });
        MutableShipStatsAPI otherStats = stub(MutableShipStatsAPI.class,(n,a)->n.equals("getEntity")?other:null);
        SilentFlight otherSystem = new SilentFlight();
        otherSystem.apply(otherStats,"test",State.IN,0.1f);
        otherSystem.unapply(otherStats,"test");
        check(images.size() == 6 && images.get(5).source == other && !images.get(5).guard, "limit belongs to each Eagle");
        retreat = true;
        first.advance(0.1f);
        check(first.isExpired() && removed==3,"retreat cleanup");
        retreat = false;
        alive = false;
        for (Decoy d : images) d.advance(0.1f);
        check(removed == 5 && images.subList(0,5).stream().allMatch(Decoy::isExpired)
                && !images.get(5).isExpired(),"destruction only clears that Eagle's wing");
        System.out.println("Silent Flight passed " + checks + " checks");
    }
}
