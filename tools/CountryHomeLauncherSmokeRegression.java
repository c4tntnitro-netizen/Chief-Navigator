import java.lang.reflect.*;
import java.util.*;

import org.dark.graphics.plugins.WeaponDamageSmoke;
import org.json.JSONObject;

import com.fs.starfarer.api.*;
import com.fs.starfarer.api.combat.*;
import com.fs.starfarer.api.impl.combat.threat.*;
import com.fs.starfarer.api.util.DynamicStatsAPI;

import chiefnavigator.hullmods.DefenseSwarmHullmod;

/** Runs GraphicsLib's own smoke plugin against vanilla's own Swarm Launcher code on Country Home, in the engine's order: weapon, hullmod, smoke. */
public class CountryHomeLauncherSmokeRegression extends CountryHomeCombatFixture {
    static final class Mount {
        boolean scripted, fire, noFire, broken; final WeaponAPI weapon; SwarmLauncherEffect effect;
        Mount(ShipAPI ship, String id) { weapon = mock(WeaponAPI.class, (n, a) -> { switch (n) {
            case "getShip": return ship; case "getId": return id; case "getSize": return WeaponAPI.WeaponSize.LARGE; case "getLocation": return ship.getLocation();
            case "getEffectPlugin": return effect; case "isDisabled": return scripted || broken; case "isForceDisabled": return scripted; case "setForceDisabled": scripted = (Boolean) a[0]; return null;
            case "setForceFireOneFrame": fire = (Boolean) a[0]; return null; case "setForceNoFireOneFrame": noFire = (Boolean) a[0]; return null; default: return null; } }); }
    }
    static int smoke;
    public static void main(String[] args) throws Exception {
        reset(); CombatEngineAPI base = engine; Body body = home(100, .2f);
        engine = (CombatEngineAPI) Proxy.newProxyInstance(CombatEngineAPI.class.getClassLoader(), new Class<?>[] {CombatEngineAPI.class}, (p, m, a) -> { if (m.getName().equals("addSmokeParticle")) { smoke++; return null; } return m.invoke(base, a); });
        Global.setCombatEngine(engine);
        SettingsAPI old = Global.getSettings();
        // GraphicsLib reads these once at startup. Load them in this standalone JVM, too.
        JSONObject ini = new JSONObject(java.nio.file.Files.readString(
                java.nio.file.Path.of("../GraphicsLib/GRAPHICS_OPTIONS.ini")).replaceAll("#[^\\n]*", ""))
                .put("enableShaders", false).put("enableWeaponSmoke", true).put("drawOffscreenParticles", true);
        ModManagerAPI mods = mock(ModManagerAPI.class, (n, a) -> null);
        Global.setSettings((SettingsAPI) Proxy.newProxyInstance(SettingsAPI.class.getClassLoader(),
                new Class<?>[] {SettingsAPI.class}, (p, m, a) -> switch (m.getName()) {
                    case "loadJSON" -> ini;
                    case "getModManager" -> mods;
                    default -> m.invoke(old, a);
                }));
        org.dark.shaders.util.GraphicsLibSettings.load();
        List<WeaponAPI> guns = new ArrayList<>(); DynamicStatsAPI dynamic = mock(DynamicStatsAPI.class, (n, a) -> n.equals("getValue") ? (a.length == 2 ? a[1] : 1f) : null);
        MutableShipStatsAPI stats = mock(MutableShipStatsAPI.class, (n, a) -> n.equals("getDynamic") ? dynamic : n.equals("getTimeMult") ? new MutableStat(1f) : null);
        ShipVariantAPI variant = mock(ShipVariantAPI.class, (n, a) -> null);
        ShipAPI ship = (ShipAPI) Proxy.newProxyInstance(ShipAPI.class.getClassLoader(), new Class<?>[] {ShipAPI.class}, (p, m, a) -> switch (m.getName()) {
            case "getAllWeapons" -> guns; case "getMutableStats" -> stats; case "getVariant" -> variant; case "equals" -> p == a[0]; case "hashCode" -> 7; default -> m.invoke(body.ship, a); });
        RoilingSwarmEffect cloud = RoilingSwarmEffect.getSwarmFor(body.ship); RoilingSwarmEffect.getShipMap().put(ship, cloud); play.remove(body.ship); play.add(ship);

        Mount launcher = new Mount(ship, "swarm_launcher"), other = new Mount(ship, "something_else"); guns.add(launcher.weapon); guns.add(other.weapon);
        SwarmLauncherEffect effect = launcher.effect = new SwarmLauncherEffect(); DefenseSwarmHullmod mod = new DefenseSwarmHullmod(); WeaponDamageSmoke glib = new WeaponDamageSmoke(); glib.init(engine);
        cloud.getMembers().subList(60, 100).clear(); // sixty left: below the ninety it waits for
        effect.advance(1.1f, engine, launcher.weapon); check(launcher.scripted, "vanilla launcher switches itself off while it waits");
        glib.advance(.11f, List.of()); check(smoke == 2, "and GraphicsLib smokes it");
        for (int i = 0; i < 10; i++) {
            launcher.fire = launcher.noFire = false; effect.advance(.1f, engine, launcher.weapon); check(launcher.scripted && !launcher.fire, "still waiting");
            mod.advanceInCombat(ship, .1f); check(!launcher.scripted && launcher.noFire && !launcher.fire, "holding fire instead of switched off"); glib.advance(.11f, List.of());
        }
        check(smoke == 2, "no more smoke");
        launcher.broken = true; glib.advance(.11f, List.of()); check(smoke == 4, "real damage still smokes"); launcher.broken = false;
        cloud.addMembers(40); launcher.fire = launcher.noFire = false; effect.advance(.1f, engine, launcher.weapon); mod.advanceInCombat(ship, .1f);
        check(launcher.fire && !launcher.noFire && !launcher.scripted, "fires as vanilla does once the fragments are back");
        other.scripted = true; mod.advanceInCombat(ship, .1f); check(other.scripted && !other.noFire, "other weapons left alone");
        System.out.println("CountryHomeLauncherSmokeRegression PASS: " + checks + " checks");
    }
}
