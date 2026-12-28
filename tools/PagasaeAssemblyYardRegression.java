package chiefnavigator.quest;

import com.fs.starfarer.api.EveryFrameScript;
import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.*;
import com.fs.starfarer.api.campaign.rules.MemoryAPI;
import com.fs.starfarer.api.impl.campaign.ids.Terrain;
import com.fs.starfarer.api.impl.campaign.terrain.BaseRingTerrain.RingParams;
import com.fs.starfarer.api.impl.campaign.terrain.BaseTiledTerrain.TileParams;
import com.fs.starfarer.api.impl.campaign.terrain.NebulaTerrainPlugin;
import com.fs.starfarer.api.util.ColorShifterAPI;
import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.File;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.*;
import javax.imageio.ImageIO;
import org.json.JSONObject;
import org.lwjgl.util.vector.Vector2f;

/**
 * The assembly yard is placed over the saved Pagasae Shipyard once, and Cambra Peregrini
 * beside it once the HEF man Pagasae, through the real location hook.
 */
public final class PagasaeAssemblyYardRegression {
    interface Call { Object call(String name, Object[] args); }
    static int checks;

    static <T> T mock(Class<T> type, Call call) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, (p, m, a) -> {
            if (m.getName().equals("hashCode")) return System.identityHashCode(p);
            if (m.getName().equals("equals")) return p == a[0];
            if (m.getName().equals("toString")) return type.getSimpleName();
            Object v = call.call(m.getName(), a);
            if (v != null) return v;
            Class<?> r = m.getReturnType();
            if (r == boolean.class) return false;
            if (r == int.class) return 0;
            if (r == long.class) return 0L;
            if (r == float.class) return 0f;
            return null;
        }));
    }

    static void check(boolean yes, String message) {
        checks++;
        if (!yes) throw new AssertionError(message);
    }

    static final class Entity {
        final String id; final float radius; final Vector2f at; final List<String> calls = new ArrayList<>();
        SectorEntityToken focus; float height, days, angle, clickRadius; String name, faction;
        final Map<String, Object> values = new HashMap<>(); final Map<String, Float> expires = new HashMap<>();
        final MemoryAPI memory = memory(values, expires);
        final CustomCampaignEntityAPI api = mock(CustomCampaignEntityAPI.class, this::call);
        Entity(String id, float radius, Vector2f at) { this.id = id; this.radius = radius; this.at = at; }
        Object call(String n, Object[] a) {
            switch (n) {
                case "getId": return id;
                case "getRadius": return radius;
                case "getLocation": return at;
                case "getOrbitFocus": return focus;
                case "getMemoryWithoutUpdate": return memory;
                case "getCircularOrbitAngle": return angle;
                case "getCircularOrbitRadius": return height;
                case "getCircularOrbitPeriod": return days;
                case "setName": name = (String) a[0]; break;
                case "setFaction": faction = (String) a[0]; break;
                case "setRadius": clickRadius = (Float) a[0]; calls.add(n); break;
                case "setCircularOrbit": case "setCircularOrbitPointingDown":
                    focus = (SectorEntityToken) a[0]; angle = (Float) a[1];
                    height = (Float) a[2]; days = (Float) a[3]; calls.add(n); break;
                default: if (n.startsWith("set") || n.equals("addTag")) calls.add(n);
            }
            return null;
        }
    }

    static MemoryAPI memory(Map<String, Object> values, Map<String, Float> expires) {
        return mock(MemoryAPI.class, (n, a) -> {
            switch (n) {
                case "getBoolean": return Boolean.TRUE.equals(values.get(a[0]));
                case "contains": return values.containsKey(a[0]);
                case "get": case "getString": return values.get(a[0]);
                case "getExpire": return expires.getOrDefault(a[0], -1f);
                case "unset": values.remove(a[0]); expires.remove(a[0]); break;
                case "set":
                    values.put((String) a[0], a[1]);
                    if (a.length > 2) expires.put((String) a[0], (Float) a[2]);
            }
            return null;
        });
    }

    static final Map<String, Entity> entities = new LinkedHashMap<>();
    static final List<String> added = new ArrayList<>(), removed = new ArrayList<>();
    static int backgrounds;
    static EveryFrameScript backdrop;
    static float width = 2560f, height = 1440f, scale = 1f;
    static float offsetX, offsetY;
    static int starShifts;
    // A save from December 16, 2026, with the cloud decks Pagasae has since lost.
    static String background = PagasaeCloudDecks.RETIRED_BACKGROUND;
    static String systemId = OdysseyExpanseSystem.PAGASAE_ID;

    private static void verifyPagasaeWorlds(File root) throws Exception {
        String id = OdysseyExpanseSystem.PAGASAE_ID;
        String prefix = id + "_world_";
        Map<String, Object> flags = new HashMap<>();
        flags.put("$chief_navigator_generated_pagasae_v1", true);
        MemoryAPI memory = memory(flags, new HashMap<>());
        Color blue = new Color(80, 150, 210);
        PlanetSpecAPI yellowStar = mock(PlanetSpecAPI.class, (n, a) -> switch (n) {
            case "getPlanetType" -> "star_yellow";
            case "getTexture" -> "yellow.jpg";
            default -> throw new AssertionError("Shared stellar spec changed");
        });
        PlanetSpecAPI iceGiant = mock(PlanetSpecAPI.class, (n, a) -> switch (n) {
            case "getPlanetType" -> "ice_giant";
            case "getTexture" -> "blue.jpg";
            case "getCloudColor", "getIconColor", "getAtmosphereColor" -> blue;
            default -> throw new AssertionError("Shared giant spec changed");
        });
        Global.setSettings(mock(com.fs.starfarer.api.SettingsAPI.class,
                (n, a) -> n.equals("getAllPlanetSpecs") ? List.of(yellowStar, iceGiant) : null));

        Map<String, Object> sun = new HashMap<>(), giant = new HashMap<>();
        PlanetSpecAPI solarSpec = mock(PlanetSpecAPI.class, (n, a) -> sun.put(n, a[0]));
        PlanetSpecAPI peliasSpec = mock(PlanetSpecAPI.class, (n, a) -> giant.put(n, a[0]));
        PlanetAPI star = mock(PlanetAPI.class, (n, a) -> n.equals("getSpec") ? solarSpec : null);
        PlanetAPI pelias = mock(PlanetAPI.class, (n, a) -> switch (n) {
            case "getSpec" -> peliasSpec;
            case "applySpecChanges" -> null;
            default -> throw new AssertionError("Pelias changed beyond its appearance: " + n);
        });
        List<String> conversions = new ArrayList<>();
        PlanetAPI iolcus = mock(PlanetAPI.class, (n, a) -> switch (n) {
            case "getId" -> prefix + "iolcus";
            case "getTypeId" -> "barren-bombarded";
            case "changeType" -> { conversions.add((String) a[0]); yield null; }
            default -> throw new AssertionError("Unexpected change to saved Iolcus: " + n);
        });
        Map<String, PlanetAPI> worlds = new HashMap<>();
        worlds.put(prefix + "iolcus", iolcus);
        worlds.put(prefix + "pelias", pelias);
        worlds.put(prefix + "tiphys", mock(PlanetAPI.class, (n, a) -> null));
        List<Float> distances = new ArrayList<>();
        List<Float> moons = new ArrayList<>();
        List<Float> bands = new ArrayList<>();
        List<RingParams> rings = new ArrayList<>();
        List<TileParams> clouds = new ArrayList<>();
        List<SectorEntityToken> terrainFoci = new ArrayList<>();
        Set<String> terrainIds = new HashSet<>();
        Call terrain = (n, a) -> {
            if (n.equals("setId")) check(terrainIds.add((String) a[0]), "Unique terrain ID");
            if (n.equals("setCircularOrbit")) terrainFoci.add((SectorEntityToken) a[0]);
            return n.equals("getLocation") ? new Vector2f() : null;
        };
        StarSystemAPI pagasae = mock(StarSystemAPI.class, (n, a) -> switch (n) {
            case "getOptionalUniqueId" -> id;
            case "getStar" -> star;
            case "getMemoryWithoutUpdate" -> memory;
            case "getEntityById" -> worlds.get(a[0]);
            case "setLightColor", "setHasSystemwideNebula" -> null;
            case "addRingBand" -> {
                float middle = (Float) a[7], half = (Float) a[6] / 2f;
                check(a[0] == pelias && "rings_ice0".equals(a[2])
                        && middle - half > 300f && middle + half < 711f, "Ice band between Pelias and the yard");
                bands.add(middle);
                yield mock(RingBandAPI.class, terrain);
            }
            case "addTerrain" -> {
                if (Terrain.RING.equals(a[0])) rings.add((RingParams) a[1]);
                else if (Terrain.NEBULA.equals(a[0])) clouds.add((TileParams) a[1]);
                else throw new AssertionError("Unexpected terrain " + a[0]);
                yield mock(CampaignTerrainAPI.class, terrain);
            }
            case "addPlanet" -> {
                if (a[1] == pelias) {
                    float radius = (Float) a[5], orbit = (Float) a[6];
                    check(((String) a[3]).matches("frozen[123]?") && (Float) a[7] > 0
                            && orbit - radius > 1690 && orbit + radius < 2265, "Frozen moon clear of Cambra and Tiphys");
                    moons.add(orbit);
                    yield mock(PlanetAPI.class, (method, args) -> {
                        if (method.equals("setFixedLocation")) throw new AssertionError("Moon orbit cancelled");
                        return null;
                    });
                }
                check(a[1] == star && ((String) a[3]).matches("frozen[123]?"), "Frozen world around Pagasae");
                distances.add((Float) a[6]);
                PlanetAPI planet = mock(PlanetAPI.class, (method, args) -> null);
                check(worlds.put((String) a[0], planet) == null, "Existing worlds keep their identities");
                yield planet;
            }
            default -> throw new AssertionError("Unexpected system change: " + n);
        });
        OdysseyExpanseSystem.updatePagasaeWorlds(pagasae);
        OdysseyExpanseSystem.updatePagasaeWorlds(pagasae);
        check(moons.equals(List.of(1840f, 2090f)), "Two distinct moon orbits, once");
        check(bands.size() == 3 && rings.size() == 1 && rings.get(0).relatedEntity == pelias,
                "Three bands share one ring terrain");
        check(clouds.size() == 2 && terrainFoci.equals(List.of(pelias, pelias)),
                "The rings and local wisps follow Pelias");
        verifyNebulae(root, clouds);
        check(worlds.size() == 6 && distances.equals(List.of(2100f, 12800f, 15100f)), "Add three orbits once");
        check(conversions.equals(List.of("frozen1")), "Convert only Iolcus in an older campaign");
        check("blue.jpg".equals(giant.get("setTexture")) && blue.equals(giant.get("setCloudColor"))
                && blue.equals(giant.get("setIconColor")) && blue.equals(giant.get("setAtmosphereColor")),
                "Pelias has blue bands, air and map icon");
        Color halo = (Color) sun.get("setCoronaColor");
        check("yellow.jpg".equals(sun.get("setTexture")) && halo.getGreen() > halo.getBlue() * 2,
                "A saved Pagasae has a yellow sun and halo");
    }

    private static void verifyNebulae(File root, List<TileParams> clouds) throws Exception {
        JSONObject sprites = new JSONObject(Files.readString(new File(root, "data/config/settings.json").toPath()))
                .getJSONObject("graphics").getJSONObject("terrain");
        for (TileParams tiles : clouds) {
            check(tiles.tW == 4 && tiles.tH == 4 && tiles.tiles.length() == tiles.w * tiles.h
                    && tiles.tiles.indexOf('x') >= 0, "Native nebula grid");
            boolean local = tiles.w == 16;
            double nearest = Double.POSITIVE_INFINITY;
            for (int i = 0; i < tiles.tiles.length(); i++) {
                if (tiles.tiles.charAt(i) == ' ') continue;
                double x = (i % tiles.w + .5 - tiles.w / 2) * NebulaTerrainPlugin.TILE_SIZE;
                double y = (tiles.h / 2 - .5 - i / tiles.w) * NebulaTerrainPlugin.TILE_SIZE;
                double r = Math.hypot(x, y);
                if (local) nearest = Math.min(nearest, Math.min(r - 1690, 3350 - r));
                else {
                    nearest = Math.min(nearest, Math.abs(r - 7200) - 1690);
                    nearest = Math.min(nearest, Math.hypot(x - 8900, y + 6500));
                    nearest = Math.min(nearest, Math.hypot(x - 1200, y - 10600));
                    nearest = Math.min(nearest, Math.hypot(x + 10400, y - 1800));
                }
            }
            check(nearest > 500, "Nebulae leave the station and all three jump points clear");
        }
        for (String suffix : List.of("", "_map")) {
            BufferedImage atlas = ImageIO.read(new File(root, sprites.getString(clouds.get(0).key + suffix)));
            check(atlas.getWidth() == atlas.getHeight() && Integer.bitCount(atlas.getWidth()) == 1
                    && atlas.getColorModel().hasAlpha(), "Square RGBA nebula atlas");
        }
    }

    public static void main(String[] args) throws Exception {
        File root = new File(args.length > 0 ? args[0] : ".");
        verifyPagasaeWorlds(root);
        Map<String, Object> flags = new HashMap<>();
        java.lang.reflect.Field marker = OdysseyExpanseSystem.class.getDeclaredField("AUTHORED_SYSTEM_MARKER");
        marker.setAccessible(true);
        flags.put((String) marker.get(null), true);
        MemoryAPI memory = memory(flags, new HashMap<>());
        ColorShifterAPI stars = mock(ColorShifterAPI.class, (n, a) -> {
            if (n.equals("shift")) {
                int alpha = ((Color) a[1]).getAlpha();
                check(alpha == 140 && (Float) a[4] == 1f, "Halve the reduction from 200 to 80");
                starShifts++;
            }
            return null;
        });
        List<Object[]> belts = new ArrayList<>();
        StarSystemAPI system = mock(StarSystemAPI.class, (n, a) -> {
            switch (n) {
                case "getId": case "getOptionalUniqueId": return systemId;
                case "isCurrentLocation": return OdysseyExpanseSystem.PAGASAE_ID.equals(systemId);
                case "getBackgroundParticleColorShifter": return stars;
                case "getBackgroundColorShifter": throw new AssertionError("Keep the nebula at its original brightness");
                case "setBackgroundOffset": offsetX = (Float) a[0]; offsetY = (Float) a[1]; break;
                case "getMemoryWithoutUpdate": return memory;
                case "getEntityById": return entities.containsKey(a[0]) ? entities.get(a[0]).api : null;
                case "getBackgroundTextureFilename": return background;
                case "setBackgroundTextureFilename": background = (String) a[0]; backgrounds++; break;
                case "removeEntity":
                    if (entities.containsKey(PagasaeCloudDecks.VISUAL_ID) && a[0] == entities.get(PagasaeCloudDecks.VISUAL_ID).api) {
                        entities.remove(PagasaeCloudDecks.VISUAL_ID);
                        break;
                    }
                    removed.add("x"); break;
                case "addAsteroidBelt": belts.add(a); return null;
                case "addCustomEntity":
                    Entity e = new Entity((String) a[0], 10f, new Vector2f());
                    e.name = (String) a[1]; e.faction = (String) a[3];
                    entities.put(e.id, e);
                    added.add(a[0] + "|" + a[2] + "|" + a[3]);
                    return e.api;
            }
            return null;
        });
        ListenerStub.sector = mock(SectorAPI.class, (n, a) -> {
            switch (n) {
                case "hasTransientScript": return ((Class<?>) a[0]).isInstance(backdrop);
                case "addTransientScript":
                    if (a[0] instanceof PagasaeCloudDecks) {
                        check(backdrop == null, "Only one Pagasae backdrop script");
                        backdrop = (EveryFrameScript) a[0];
                    }
                    break;
                case "getStarSystems": return new ArrayList<>(Collections.singletonList(system));
                case "getStarSystem": return system;
                case "getMemoryWithoutUpdate": return memory;
                case "getClock": return mock(CampaignClockAPI.class, (x, y) -> null);
            }
            return null;
        });
        Global.setSettings(mock(com.fs.starfarer.api.SettingsAPI.class, (n, a) -> {
            if (n.equals("getScreenWidth")) return width / scale;
            if (n.equals("getScreenHeight")) return height / scale;
            if (n.equals("getScreenScaleMult")) return scale;
            if (n.startsWith("getAngleInDegrees") && a.length == 2) {
                Vector2f from = (Vector2f) a[0], to = (Vector2f) a[1];
                return (float) Math.toDegrees(Math.atan2(to.y - from.y, to.x - from.x));
            }
            Class<?> r = null;
            for (Method m : com.fs.starfarer.api.SettingsAPI.class.getMethods()) if (m.getName().equals(n)) r = m.getReturnType();
            return r == java.awt.Color.class ? java.awt.Color.WHITE : r == String.class ? "" : null;
        }));
        Global.setSector(ListenerStub.sector);

        // Pagasae's cloud decks are taken out on load, once.
        entities.put(PagasaeCloudDecks.VISUAL_ID, new Entity(PagasaeCloudDecks.VISUAL_ID, 10f, new Vector2f()));
        PagasaeCloudDecks.onLoad();
        PagasaeCloudDecks.onLoad();
        check(entities.isEmpty() && removed.isEmpty() && backgrounds == 1
                && PagasaeCloudDecks.BACKGROUND.equals(background), "Pagasae uses its new nebula without the retired decks");
        BufferedImage sky = ImageIO.read(new File(root, background));
        int side = sky.getWidth();
        check(side == sky.getHeight() && side == PagasaeCloudDecks.TEXTURE_SIZE
                && Integer.bitCount(side) == 1, "Square power-of-two texture avoids sampling black padding");
        check(backdrop != null && backdrop.runWhilePaused() && !backdrop.isDone(), "Frame a paused save in Pagasae");
        backdrop.advance(0f);
        check(offsetX == 0f && offsetY == 560f, "Center the 2560 by 1440 view");
        // The engine randomizes the offset when it swaps the texture at first draw.
        offsetY = 930f;
        backdrop.advance(0.016f);
        check(offsetY == 560f && starShifts == 2, "Recenter after the swap and dim the added stars");
        width = 1920f; height = 1080f; scale = 1.25f;
        backdrop.advance(0.016f);
        check(Math.abs(offsetX - 51.2f) < 0.01f && Math.abs(offsetY - 387.2f) < 0.01f,
                "Center a native-size texture in virtual screen pixels");

        // No shipyard in the save: nothing is created.
        enter(system);
        check(added.isEmpty(), "Nothing is created without the shipyard");

        // An existing campaign: the saved shipyard is kept and dressed.
        Entity pelias = new Entity("pelias", 300f, new Vector2f(1000f, 2000f));
        Entity yard = new Entity(OdysseyExpanseSystem.PAGASAE_SHIPYARD_ID, 50f, new Vector2f(1000f, 2680f));
        yard.focus = pelias.api;
        entities.put(yard.id, yard);

        systemId = OdysseyExpanseSystem.SYSTEM_ID;
        enter(system);
        check(added.isEmpty(), "Other Orion Knot systems do not place the yard");
        systemId = OdysseyExpanseSystem.PAGASAE_ID;
        enter(system);
        check(added.equals(Collections.singletonList("chief_navigator_pagasae_assembly_yard|"
                + "chief_navigator_orbital_assembly_yard|neutral")), "Entering Pagasae places one yard: " + added);
        check(removed.isEmpty() && entities.get(yard.id) == yard, "The saved shipyard stays");
        check(yard.focus == pelias.api && yard.height == 1100f && yard.days == 60f
                && Math.abs(yard.angle - 90f) < 0.01f, "The shipyard keeps its bearing, further out");
        check(yard.clickRadius == 300f, "The whole yard is clickable");
        check(yard.calls.equals(Arrays.asList("setCircularOrbitPointingDown", "setRadius")),
                "Name, faction and flags are untouched: " + yard.calls);
        Entity visual = entities.get(PagasaeAssemblyYard.VISUAL_ID);
        check(visual.focus == yard.api && visual.height == 0f, "The sprite stays centred on the shipyard");
        check(!visual.calls.contains("setFacing"), "The sprite stays upright");
        check(belts.size() == 1 && belts.get(0)[0] == yard.api, "Belt follows the moving yard");
        Object[] belt = belts.get(0);
        float radius = (float) belt[2], halfWidth = (float) belt[3] / 2;
        check((int) belt[1] == 90 && radius - halfWidth > HegemonyExpeditionSites.CAMBRA_DISTANCE + 80f
                && radius + halfWidth < PagasaeAssemblyYard.ORBIT_HEIGHT, "Belt clears Cambra and Pelias");
        // Simulate an existing campaign with the yard already installed.
        belts.clear();
        yard.memory.unset(PagasaeAssemblyYard.BELT);

        yard.calls.clear();
        for (int i = 0; i < 50; i++) enter(system);
        check(added.size() == 1 && yard.calls.isEmpty(), "Later visits change nothing");
        check(belts.size() == 1, "Older yards get exactly one belt across repeated visits");
        check(backgrounds == 1 && PagasaeCloudDecks.BACKGROUND.equals(background),
                "Entering Pagasae leaves its background alone");
        systemId = OdysseyExpanseSystem.SILENT_WAKE_ID;
        check(backdrop.isDone(), "Stop adjusting the view outside Pagasae");
        backdrop.advance(0.016f);
        check(starShifts == 3, "Leave the next system's stars alone");
        backdrop = null;
        OdysseyExpanseSystem.invalidateSystemLookupCache();
        enter(system);
        enter(system);
        check(backgrounds == 2 && chiefnavigator.campaign.SanzuCloudDecks.BACKGROUND.equals(background) && added.size() == 1,
                "Entering Sanzu gives it the blue one, once");
        systemId = OdysseyExpanseSystem.PAGASAE_ID;
        OdysseyExpanseSystem.invalidateSystemLookupCache();

        check(entities.get(HefSiteDefense.CAMBRA_ID) == null, "No battlestation before the HEF man Pagasae");

        Entity sleeper = new Entity(OdysseyExpanseSystem.PAGASAE_CRYOSLEEPER_ID, 40f, new Vector2f());
        entities.put(sleeper.id, sleeper);
        HegemonyExpeditionSites.markPagasaeSite(sleeper.api, "cryosleeper");
        enter(system);
        check(!sleeper.memory.getBoolean(HegemonyExpeditionSites.MANNED_KEY), "Dormant before HEF occupation");

        // The HEF arrive: the battlestation stands beside the yard.
        String manned = "$chief_navigator_hef_pagasae_manned_v1", engaged = HefSiteDefense.DEFENDERS;
        flags.put(manned, true);
        yard.values.put(HegemonyExpeditionSites.SITE_KEY, "shipyard");
        yard.values.put(HegemonyExpeditionSites.MANNED_KEY, true);
        yard.name = "Cambra Peregrini"; // as saves made before the split have it
        BattleAPI fight = mock(BattleAPI.class, (n, a) -> n.equals("getBothSides") ? List.of() : null);
        MemoryAPI fleetMemory = memory(new HashMap<>(), new HashMap<>());
        CampaignFleetAPI damaged = mock(CampaignFleetAPI.class, (n, a) -> switch (n) {
            case "getBattle" -> fight;
            case "getMemoryWithoutUpdate" -> fleetMemory;
            default -> null;
        });
        yard.memory.set(engaged, damaged, 6.5f);
        added.clear();
        enter(system);
        check(sleeper.memory.getBoolean(HegemonyExpeditionSites.MANNED_KEY)
                && HegemonyExpeditionFaction.ID.equals(sleeper.faction), "Occupation reactivates the cryosleeper");
        Entity cambra = entities.get(HefSiteDefense.CAMBRA_ID);
        check(added.equals(Collections.singletonList("chief_navigator_cambra_peregrini|chief_navigator_cambra_battlestation|"
                + PeregriniFleets.TEMPLATE_FACTION)), "One battlestation in Peregrinus colours: " + added);
        check(cambra.name.equals("Cambra Peregrini") && yard.name.equals("Pagasae Shipyard"),
                "Each has its own name: " + cambra.name + ", " + yard.name);
        check(cambra.focus == yard.api && cambra.angle == 35f && cambra.height == 510f
                && cambra.days >= 100000f, "It holds its spot up and to the right of the yard");
        check(yard.height - cambra.height - 80f > 300f, "It clears Pelias all the way round");
        check(cambra.calls.contains("setCircularOrbit") && !cambra.calls.contains("setCircularOrbitPointingDown")
                && !cambra.calls.contains("setFacing"), "It stands north to south: " + cambra.calls);
        check(cambra.values.get(engaged) == damaged && cambra.expires.get(engaged) == 6.5f
                && !yard.values.containsKey(engaged), "Damaged defenders move over with their repair time");
        check(HefSiteDefense.isCambra(cambra.api) && !HefSiteDefense.canEngage(cambra.api)
                && !HefSiteDefense.isCambra(yard.api) && !HefSiteDefense.canEngage(yard.api),
                "The battlestation and shipyard are protected before halfway");
        check(HefSiteDefense.findCambra() == cambra.api && !HefSiteDefense.isCambraDestroyed(), "Cambra stands");
        var pick = new TreadmillCampaignPlugin().pickBattleCreationPlugin(damaged);
        check(pick != null && pick.plugin instanceof HefArmadaBattleCreationPlugin rocks
                && rocks.countNearbyAsteroids(damaged) == 11f, "Cambra gets asteroids even inside the ring");
        check(new HefArmadaBattleCreationPlugin().countNearbyAsteroids(damaged) == 0f,
                "Armada fights elsewhere keep vanilla terrain");
        check(HegemonyExpeditionSites.isSite(cambra.api), "It opens its own dialog");
        added.clear();
        for (int visit = 0; visit < 50; visit++) enter(system);
        check(added.isEmpty(), "Only one is ever built");

        // It falls: both go dark.
        HefSiteDefense.abandonCambra(cambra.api);
        check(HefSiteDefense.isCambraDestroyed() && !HefSiteDefense.canEngage(cambra.api)
                && "neutral".equals(cambra.faction) && "neutral".equals(yard.faction)
                && Boolean.FALSE.equals(yard.values.get(HegemonyExpeditionSites.MANNED_KEY)),
                "Beaten, the battlestation and the yard are dark");

        check(!sleeper.memory.getBoolean(HegemonyExpeditionSites.MANNED_KEY)
                && com.fs.starfarer.api.impl.campaign.ids.Factions.DERELICT.equals(sleeper.faction)
                && !sleeper.memory.getBoolean(HefSiteDefense.DEFEATED), "The intact cryosleeper goes back to sleep");

        // Old save with an already destroyed battlestation and a still-active cryosleeper.
        sleeper.memory.set(HegemonyExpeditionSites.MANNED_KEY, true);
        sleeper.faction = HegemonyExpeditionFaction.ID;
        enter(system);
        check(!sleeper.memory.getBoolean(HegemonyExpeditionSites.MANNED_KEY)
                && com.fs.starfarer.api.impl.campaign.ids.Factions.DERELICT.equals(sleeper.faction),
                "Returning to Pagasae restores dormancy on old saves");

        // A save where Cambra (then the shipyard) had already fallen.
        entities.remove(HefSiteDefense.CAMBRA_ID);
        check(HefSiteDefense.isCambraDestroyed(), "The old defeat still counts before the battlestation is placed");
        yard.name = "Cambra Peregrini";
        enter(system);
        cambra = entities.get(HefSiteDefense.CAMBRA_ID);
        check(cambra.faction.equals("neutral") && HefSiteDefense.isCambraDestroyed()
                && !HefSiteDefense.canEngage(cambra.api) && yard.name.equals("Pagasae Shipyard"),
                "An earlier victory stays won");

        // Each state of each site has exactly one page, and only the battlestation's has the fight.
        for (String site : new String[]{"shipyard", "cambra", "cryosleeper"}) {
            for (int state = 0; state < 3; state++) {
                boolean isManned = state == 1, isBeaten = state == 2;
                if (site.equals("cambra") && state == 0 || site.equals("cryosleeper") && isBeaten) continue;
                String page = null, options = null;
                for (List<String> row : rows(root)) {
                    if (!row.get(1).equals("ChiefNavigatorHefSite")) continue;
                    boolean match = true;
                    for (String c : row.get(2).split("\\R")) {
                        if (c.startsWith("$chiefNavigatorHefSite ==")) match &= c.endsWith("== " + site);
                        else if (c.equals("$chiefNavigatorHefManned")) match &= isManned;
                        else if (c.equals("!$chiefNavigatorHefManned")) match &= !isManned;
                        else if (c.equals("$defenderFleetDefeated")) match &= isBeaten;
                        else if (c.equals("!$defenderFleetDefeated")) match &= !isBeaten;
                        // The close-orbit description is checked separately below.
                        else if (c.equals("ChiefNavigatorHegemonyCMD aviAtCambra score:100")
                                || c.equals(HefStations.REPAIRS + " score:400")) match = false;
                        else throw new AssertionError("Unknown condition " + c);
                    }
                    if (!match) continue;
                    check(page == null, site + " state " + state + " matches both " + page + " and " + row.get(0));
                    page = row.get(0);
                    options = row.get(5);
                    if (row.get(3).contains("FireAll ChiefNavigatorHefCambraBattleOptions")) {
                        for (List<String> option : rows(root)) {
                            if (!option.get(1).equals("ChiefNavigatorHefCambraBattleOptions")) continue;
                            if (option.get(5).contains("chief_navigator_hef_site_leave")) {
                                check(!options.contains("chief_navigator_hef_site_leave"), "One Leave option for Cambra");
                            }
                            options += option.get(5);
                        }
                    }
                }
                check(page != null, site + " state " + state + " has a page");
                if (site.equals("cryosleeper")) {
                    check(options.contains("chief_navigator_hef_sleeper_scout") == isManned
                            && options.contains(":Continue.") != isManned, "Scout only while awake: " + page);
                }
                check(options.contains("chief_navigator_hef_site_engage") == (site.equals("cambra") && isManned)
                        && options.contains("chief_navigator_hef_site_leave"), "Options of " + page);
            }
        }

        boolean aviInOrbit = false;
        for (List<String> row : rows(root)) {
            if (row.get(0).equals("chiefNavigatorHefCambraMannedAvi")) {
                aviInOrbit = row.get(1).equals("ChiefNavigatorHefSite")
                        && row.get(2).contains("ChiefNavigatorHegemonyCMD aviAtCambra score:100")
                        && row.get(3).contains("FireAll ChiefNavigatorHefCambraBattleOptions")
                        && row.get(4).contains("Nightraptor and her escorts are in close orbit.")
                        && row.get(5).isBlank();
            }
            check(!row.contains("chiefNavigatorHefCambraLure")
                    && !row.get(5).contains("chief_navigator_hef_cambra_lure"), "Retired distress call");
        }
        check(aviInOrbit, "Cambra reports its guard while keeping the normal battle options");

        // Data: the definition the game reads, and its sprite.
        String json = new String(Files.readAllBytes(new File(root,
                "data/config/custom_entities.json").toPath()), StandardCharsets.UTF_8);
        JSONObject spec = new JSONObject(json).getJSONObject(PagasaeAssemblyYard.VISUAL_TYPE);
        double size = spec.getDouble("spriteWidth");
        check(size == 800 && spec.getDouble("spriteHeight") == 800, "Drawn at 800 x 800");
        check(spec.getJSONArray("layers").getString(0).equals("ABOVE_STATIONS"), "Above the old dockyard, below fleets");
        check(CampaignEngineLayers.ABOVE_STATIONS.ordinal() < CampaignEngineLayers.FLEETS.ordinal(), "Fleets fly over it");
        check(spec.getJSONArray("tags").toString().contains("non_clickable"), "Clicks reach the shipyard");
        BufferedImage image = ImageIO.read(new File(root, spec.getString("sprite")));
        JSONObject station = new JSONObject(json).getJSONObject(HegemonyExpeditionSites.CAMBRA_TYPE);
        check(station.getDouble("spriteWidth") == 85 && !station.getBoolean("renderShadow")
                && station.getJSONArray("tags").toString().contains("station")
                && ImageIO.read(new File(root, station.getString("sprite"))).getWidth() == 170,
                "The battlestation is vanilla's size, with the yard's lighting");
        check(image.getWidth() == 1024 && image.getHeight() == 1024, "The game mipmaps it");
        double reach = 0;
        boolean covered = true;
        for (int y = 0; y < 1024; y++) for (int x = 0; x < 1024; x++) {
            int alpha = image.getRGB(x, y) >>> 24;
            double r = Math.hypot(x - 511.5, y - 511.5) * size / 1024;
            if (alpha > 40) reach = Math.max(reach, r);
            if (r < 43 && alpha < 250) covered = false;
        }
        check(covered, "The old 60-unit dockyard sprite is fully hidden");
        check(PagasaeAssemblyYard.ORBIT_HEIGHT > reach + 200, "The yard clears Pelias: reaches " + reach);
        System.out.println("PASS PagasaeAssemblyYardRegression " + checks + " checks; structure reaches "
                + Math.round(reach) + " units");
    }

    static List<List<String>> rows;

    static List<List<String>> rows(File root) throws Exception {
        if (rows != null) return rows;
        String text = new String(Files.readAllBytes(new File(root, "data/campaign/rules.csv").toPath()),
                StandardCharsets.UTF_8);
        rows = new ArrayList<>();
        List<String> row = new ArrayList<>();
        StringBuilder cell = new StringBuilder();
        boolean quoted = false;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '"') {
                if (quoted && i + 1 < text.length() && text.charAt(i + 1) == '"') { cell.append('"'); i++; }
                else quoted = !quoted;
            } else if (!quoted && (c == ',' || c == '\n')) {
                row.add(cell.toString()); cell.setLength(0);
                if (c == '\n') { if (row.size() >= 7) rows.add(row); row = new ArrayList<>(); }
            } else cell.append(c);
        }
        return rows;
    }

    static final class ListenerStub { static SectorAPI sector; }

    /** The private handler behind both load and every location change. */
    static void enter(StarSystemAPI system) throws Exception {
        OdysseyExpanseSystem.invalidateSystemLookupCache();
        Method hook = CampaignMaintenanceEvents.class.getDeclaredMethod(
                "trackPlayerLocation", LocationAPI.class, LocationAPI.class);
        hook.setAccessible(true);
        hook.invoke(null, system, null);
    }
}
