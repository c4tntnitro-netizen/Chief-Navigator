package chiefnavigator.quest;

import chiefnavigator.campaign.GateHaulerDepotVisual;
import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.SettingsAPI;
import com.fs.starfarer.api.campaign.*;
import com.fs.starfarer.api.combat.StatBonus;
import com.fs.starfarer.api.combat.ViewportAPI;
import com.fs.starfarer.api.graphics.SpriteAPI;
import com.fs.starfarer.api.impl.campaign.entities.GateHaulerEntityPlugin;
import com.fs.starfarer.api.impl.campaign.ids.*;
import com.fs.starfarer.api.impl.campaign.intel.misc.GateHaulerIntel;
import com.fs.starfarer.api.impl.campaign.procgen.Constellation;
import com.fs.starfarer.api.impl.campaign.procgen.NameAssigner;
import com.fs.starfarer.api.impl.campaign.procgen.StarAge;
import com.fs.starfarer.api.campaign.comm.IntelManagerAPI;
import com.fs.util.container.repo.ObjectRepository;
import com.fs.starfarer.api.impl.campaign.rulecmd.missions.GateHaulerCMD;
import com.fs.starfarer.campaign.rules.Memory;
import org.lwjgl.util.vector.Vector2f;

import java.awt.Color;
import java.util.*;

import static chiefnavigator.quest.OrionKnotChartRegression.check;
import static chiefnavigator.quest.OrionKnotChartRegression.mock;

/** Exercise a saved Superior sector with the installed game's movement, intel and memory. */
public final class GateHaulerDepotRegression {
    static final class Site {
        final Memory memory = new Memory();
        final Set<String> tags = new HashSet<>();
        final Map<String, SectorEntityToken> entities = new HashMap<>();
        final StarSystemAPI system;
        final Vector2f position;
        Constellation constellation;
        SectorEntityToken center, anchor;

        Site(String id, float x, String history) {
            position = new Vector2f(x, 100);
            if (history != null) {
                tags.add(OrionKnotChartPanelPlugin.WIDER_KNOT);
                tags.add(Tags.THEME_HIDDEN);
                memory.set(SuperiorSalvage.HISTORY, history);
            }
            system = mock(StarSystemAPI.class, (m, a) -> switch (m) {
                case "getName", "getBaseName" -> id;
                case "getOptionalUniqueId" -> history == null ? id : "chief_navigator_orion_frontier_" + (int)x;
                case "getConstellation" -> constellation;
                case "getTags" -> tags;
                case "addTag" -> tags.add((String)a[0]);
                case "hasTag" -> tags.contains(a[0]);
                case "getMemoryWithoutUpdate" -> memory;
                case "getLocation" -> position;
                case "getCenter" -> center;
                case "getHyperspaceAnchor" -> anchor;
                case "getEntityById" -> entities.get(a[0]);
                case "getEntitiesWithTag" -> entities.values().stream().filter(e -> e.hasTag((String)a[0])).toList();
                case "getCustomEntities" -> new ArrayList<>(entities.values());
                case "getJumpPoints" -> entities.containsKey("jump") ? List.of(entities.get("jump")) : List.of();
                case "getPlanets", "getTerrainCopy", "getEntities" -> new ArrayList<>();
                case "addCustomEntity" -> add((String)a[0], (String)a[1], (String)a[2]);
                default -> null;
            });
            center = add(id, id, "center");
            anchor = add(id + "_anchor", id, "anchor");
            anchor.getMemoryWithoutUpdate().set(MemFlags.STAR_SYSTEM_IN_ANCHOR_MEMORY, system);
        }

        CustomCampaignEntityAPI add(String id, String name, String type) {
            Memory flags = new Memory();
            var local = new HashSet<String>();
            var location = new Vector2f(900, 300);
            var velocity = new Vector2f();
            var range = new StatBonus();
            var plugin = Entities.DERELICT_GATEHAULER.equals(type) ? new GateHaulerEntityPlugin() : null;
            var focus = new SectorEntityToken[1];
            float[] orbit = new float[3];
            String[] desc = {type + "_standard"};
            var token = mock(CustomCampaignEntityAPI.class, (m, a) -> switch (m) {
                case "getId" -> id;
                case "getName" -> name;
                case "getMemoryWithoutUpdate" -> flags;
                case "getDetectedRangeMod" -> range;
                case "getCustomEntityType" -> type;
                case "getCustomPlugin" -> plugin;
                case "getCustomDescriptionId" -> desc[0];
                case "setCustomDescriptionId" -> desc[0] = (String)a[0];
                case "getOrbitFocus" -> focus[0];
                case "setCircularOrbit" -> {
                    focus[0] = (SectorEntityToken)a[0];
                    for (int i = 0; i < 3; i++) orbit[i] = (float)a[i+1];
                    yield null;
                }
                case "getCircularOrbitAngle" -> orbit[0];
                case "getCircularOrbitRadius" -> orbit[1];
                case "getCircularOrbitPeriod" -> orbit[2];
                case "setOrbit" -> focus[0] = null;
                case "getLocationInHyperspace" -> position;
                case "getLocation" -> location;
                case "getVelocity" -> velocity;
                case "getTags" -> local;
                case "hasTag" -> local.contains(a[0]);
                case "addTag" -> local.add((String)a[0]);
                case "getContainingLocation", "getStarSystem" -> system;
                case "getSensorFaderBrightness", "getSensorContactFaderBrightness" -> 1f;
                case "isAlive" -> true;
                default -> null;
            });
            if (plugin != null) plugin.init(token, null);
            check(entities.put(id, token) == null, "Duplicate entity " + id);
            return token;
        }
    }

    public static void main(String[] args) {
        var flags = new Memory();
        var systems = new ArrayList<StarSystemAPI>();
        var scripts = new ArrayList<Object>();
        var repo = new ObjectRepository();
        var manager = mock(IntelManagerAPI.class, (m, a) -> switch (m) {
            case "getIntel" -> repo.getList((Class<?>)a[0]);
            case "addIntel" -> repo.add(a[0]);
            default -> null;
        });
        var fortressSpec = mock(CustomEntitySpecAPI.class, (m,a) -> switch (m) {
            case "getSpriteName" -> "graphics/stations/station_lowtech3.png";
            case "getSpriteWidth" -> 120f;
            case "getSpriteHeight" -> 125f;
            default -> null;
        });
        var draws = new ArrayList<String>();
        var fortress = mock(SpriteAPI.class, (m,a) -> {
            if (m.equals("setSize")) draws.add(a[0] + "x" + a[1]);
            if (m.equals("renderAtCenter")) draws.add("render");
            return null;
        });
        Global.setSettings(mock(SettingsAPI.class, (m, a) -> switch (m) {
            case "getColor" -> Color.WHITE;
            case "getCustomEntitySpec" -> a[0].equals("station_lowtech3") ? fortressSpec : null;
            case "getSprite" -> a[0].equals(fortressSpec.getSpriteName()) ? fortress : null;
            case "getFloat" -> switch ((String)a[0]) {
                case "sectorWidth" -> 164000f;
                case "sectorHeight" -> 104000f;
                default -> 2000f;
            };
            default -> null;
        }));
        Global.setSector(mock(SectorAPI.class, (m, a) -> switch (m) {
            case "getMemoryWithoutUpdate" -> flags;
            case "getIntelManager" -> manager;
            case "addScript" -> scripts.add(a[0]);
            case "getStarSystems" -> systems;
            case "getSeedString" -> "depot";
            default -> null;
        }));
        var expanse = new Site(OdysseyExpanseSystem.SYSTEM_ID, 0, null);
        expanse.memory.set("$chief_navigator_odyssey_authored_system_v1", true);
        expanse.memory.set("$chief_navigator_orion_frontier_v2", true);
        var mine = new Site("mining", 10000, "MINING");
        var near = new Site("near", 11500, "MILITARY");
        var far = new Site("far", 70000, "COMMERCIAL");
        far.tags.remove(Tags.THEME_HIDDEN); // Still excluded if another mod reveals Superior.
        var secret = new Site("secret", 19000, null);
        secret.tags.add(Tags.THEME_HIDDEN);
        var candidates = List.of(mine.system, near.system, far.system);
        Random random = new Random(45);
        int hits = 0;
        for (int n = 0; n < 1000; n++) {
            var host = GateHaulerDepot.choose(candidates, random);
            if (host == mine.system) hits++;
            else check(host == near.system, "Use the nearest neighbor");
        }
        check(hits > 740 && hits < 860, "Mining preference " + hits);
        check(GateHaulerDepot.choose(List.of(far.system), random) == far.system, "No mine fallback");
        systems.addAll(candidates);
        systems.add(secret.system);
        systems.add(expanse.system);
        systems.add(new Site("outside", 92000, null).system);
        var persean = new ArrayList<Site>();
        for (int n = 0; n < 5; n++) {
            var site = new Site(n == 4 ? "Limbo" : "core" + n, 30000 + n * 5000, null);
            if (n == 4) site.tags.add(Tags.THEME_HIDDEN);
            persean.add(site);
            systems.add(site.system);
        }
        OrionFrontier.ensureGenerated(expanse.system);
        check(!expanse.memory.contains(GateHaulerDepot.INSTALLED), "Locked before debrief");
        flags.set(MenelausTrial.FINAL_DEBRIEF_COMPLETE, true);
        OrionFrontier.ensureGenerated(expanse.system);
        var host = mine.entities.containsKey(GateHaulerDepot.ID) ? mine : near;
        var depot = host.entities.get(GateHaulerDepot.ID);
        check(depot != null && host.entities.size() == 18 && host.tags.contains(GateHaulerDepot.ID), "One full depot");
        var visual = new GateHaulerDepotVisual();
        visual.init(depot, null);
        visual.render(CampaignEngineLayers.STATIONS, mock(ViewportAPI.class, (m,a) -> 1f));
        check(draws.equals(List.of("240.0x250.0", "render")), "Double-size low-tech Star Fortress");
        // Earlier saves already have a depot and a shared display name, but no native NamePick.
        host.entities.values().removeIf(e -> GateHaulerDepot.SILENT_GATE.equals(e.getCustomEntityType()));
        depot.getMemoryWithoutUpdate().unset("$chief_navigator_depot_gates_v1");
        String siteId = host.system.getOptionalUniqueId() + "_salvage_0";
        host.add(siteId, "Ore Exchange", "station_mining").setCircularOrbit(host.center, 45f, 4000f, 170f);
        host.add("jump", "Fringe Jump-point", "jump").setCircularOrbit(host.center, 150f, 5000f, 250f);
        var group = new Constellation(Constellation.ConstellationType.NORMAL, StarAge.OLD);
        group.setNameOverride(OrionFrontier.REGION_NAME);
        group.getSystems().addAll(candidates);
        mine.constellation = near.constellation = far.constellation = group;
        OrionFrontier.ensureGenerated(expanse.system);
        var rings = host.entities.values().stream()
                .filter(e -> GateHaulerDepot.SILENT_GATE.equals(e.getCustomEntityType())).toList();
        check(rings.size() == 14 && rings.stream().filter(e -> e.getOrbitFocus() == depot
                && e.getCircularOrbitRadius() == 960f && e.getCircularOrbitPeriod() == 180f).count() == 10,
                "Two Gates at each berth");
        for (float period : new float[]{170f, 250f})
            check(rings.stream().filter(e -> e.getOrbitFocus() == host.center && e.getCircularOrbitPeriod() == period)
                    .count() == 2, "Two co-orbiting Gates per site");
        host.entities.remove(siteId);
        for (var system : candidates) {
            check(NameAssigner.isNameSpecial(system), "Native destination map label " + system.getBaseName());
        }
        var pick = group.getNamePick();
        check(OrionFrontier.REGION_NAME.equals(pick.spec.getName()) && group.getSystems().equals(candidates),
                "Repair the constellation name without changing systems");
        var options = new ArrayList<SectorEntityToken>();
        var picker = new CampaignEntityPickerListener[1];
        var dialog = mock(InteractionDialogAPI.class, (m, a) -> {
            if (m.equals("showCampaignEntityPicker")) {
                options.clear();
                for (var obj : (List<?>)a[4]) options.add((SectorEntityToken)obj);
                picker[0] = (CampaignEntityPickerListener)a[5];
            }
            return null;
        });
        for (int n = 1; n <= 5; n++) {
            String id = GateHaulerDepot.shipId(n);
            var ship = GateHaulerDepotDialog.docked(depot, id);
            check(ship != null && ((GateHaulerEntityPlugin)ship.getCustomPlugin()).isActivated(), "Ready " + n);
            GateHaulerDepotDialog.selectDestination(dialog, ship);
            check(options.equals(persean.stream().map(p -> p.anchor).toList()), "Only Persean destinations");
            check(!picker[0].canConfirmSelection(far.anchor), "Reject Superior selection");
            picker[0].pickedEntity(far.anchor);
            var intel = GateHaulerIntel.get(ship);
            check(intel != null && intel == GateHaulerDepotDialog.track(ship) && intel.getName().equals(ship.getName()),
                    "Native lookup and individual assignment " + n);
            var target = options.get(n-1);
            check(picker[0].canConfirmSelection(target), "Can send " + n);
            picker[0].pickedEntity(target);
            check(intel.getAction() == GateHaulerIntel.GateHaulerAction.OUTBOUND
                    && ship.getMemoryWithoutUpdate().getBoolean("$inTransit"), "Outbound " + n);
            check(!picker[0].canConfirmSelection(target) && GateHaulerDepotDialog.docked(depot, id) == null,
                    "Dispatched once " + n);
            host.entities.remove(id);
        }
        check(scripts.size() == 5, "One travel script per Hauler");
        Collections.reverse(systems);
        OrionFrontier.ensureGenerated(expanse.system);
        check(group.getNamePick() == pick, "Preserve an existing constellation name");
        check(host.entities.size() == 18 && depot == host.entities.get(GateHaulerDepot.ID)
                && host.entities.values().containsAll(rings), "Keep the same Gates and empty berths on reload");
        // A parked Hauler can also use the vanilla deployment command without a transit.
        var destination = persean.get(0);
        var parked = destination.add(GateHaulerDepot.shipId(1), "Gate Hauler 01", Entities.DERELICT_GATEHAULER);
        parked.getMemoryWithoutUpdate().set("$activated", true);
        var tracked = GateHaulerDepotDialog.track(parked);
        var point = destination.add("stable", "Stable location", "stable_location");
        point.addTag(Tags.STABLE_LOCATION);
        new GateHaulerCMD() {
            void test() {
                entity = parked;
                stableLocation = findNearestStableLocation();
                check(stableLocation == point && canDeploy(), "Stock command locates the parked Hauler");
                deploy();
            }
        }.test();
        check(tracked.getAction() == GateHaulerIntel.GateHaulerAction.DEPLOYING
                && point.hasTag(Tags.NON_CLICKABLE) && parked.getMemoryWithoutUpdate().getBoolean("$deploying"),
                "Deployment reserves the point");
        System.out.println("Gate Hauler Depot OK. " + hits + "/1000 mines, five departures and stock deployment.");
    }
}
