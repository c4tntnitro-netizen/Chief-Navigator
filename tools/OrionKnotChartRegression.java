package chiefnavigator.quest;

import chiefnavigator.campaign.OdysseyAbyssHolePlugin;
import chiefnavigator.campaign.OrionArm;
import com.fs.starfarer.api.impl.campaign.terrain.HyperspaceAbyssPlugin;
import com.fs.starfarer.api.impl.campaign.terrain.HyperspaceTerrainPlugin;
import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.SettingsAPI;
import com.fs.starfarer.api.SoundPlayerAPI;
import com.fs.starfarer.api.campaign.*;
import com.fs.starfarer.api.campaign.econ.MarketAPI;
import com.fs.starfarer.api.campaign.rules.MemoryAPI;
import com.fs.starfarer.api.graphics.SpriteAPI;
import com.fs.starfarer.api.input.InputEventAPI;
import com.fs.starfarer.api.impl.campaign.procgen.StarAge;
import com.fs.starfarer.api.impl.campaign.shared.WormholeManager;
import com.fs.starfarer.api.util.Misc;
import com.fs.starfarer.campaign.rules.Memory;
import com.fs.starfarer.api.ui.*;
import java.awt.Color;
import java.lang.reflect.*;
import java.util.*;
import org.lwjgl.util.vector.Vector2f;

/** Headless checks of live chart geometry, stock icons, system terrain, and the Abyss boundary. */
public final class OrionKnotChartRegression {
    interface Call { Object invoke(String name, Object[] args); }

    static <T> T mock(Class<T> type, Call call) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(),
                new Class<?>[]{type}, (proxy, method, args) -> {
                    if (method.getName().equals("hashCode")) return System.identityHashCode(proxy);
                    if (method.getName().equals("equals")) return proxy == args[0];
                    Object result = call.invoke(method.getName(), args);
                    if (result != null) return result;
                    Class<?> returns = method.getReturnType();
                    if (returns == boolean.class) return false;
                    if (returns == int.class) return 0;
                    if (returns == long.class) return 0L;
                    if (returns == float.class) return 0f;
                    if (returns == double.class) return 0d;
                    return null;
                }));
    }

    static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    static void near(float actual, float expected, String message) {
        check(Math.abs(actual - expected) < .02f,
                message + ": " + actual + " != " + expected);
    }

    static Object field(Object object, String name) throws Exception {
        Field field = object.getClass().getDeclaredField(name);
        field.setAccessible(true);
        return field.get(object);
    }

    static float number(Object object, String name) throws Exception {
        return ((Number) field(object, name)).floatValue();
    }

    static Object call(Object object, String name, Class<?>[] types, Object... args)
            throws Exception {
        Method method = object.getClass().getDeclaredMethod(name, types);
        method.setAccessible(true);
        return method.invoke(object, args);
    }

    @SuppressWarnings("unchecked")
    static List<Object> list(Object object, String name) throws Exception {
        return (List<Object>) field(object, name);
    }

    static void readOnly(String name) {
        check(!name.matches("^(set|add|remove|create|clear|advance|update|generate).*"),
                "Chart attempted a campaign mutation: " + name);
    }

    static final class SpriteRecord {
        final String path;
        Color color;
        float width, height, firstX, firstY, angle;
        int rendered, additive, regions;
        final SpriteAPI sprite;

        SpriteRecord(String path) {
            this.path = path;
            sprite = mock(SpriteAPI.class, (name, args) -> {
                if (name.equals("setColor")) color = (Color) args[0];
                if (name.equals("setSize")) {
                    width = (Float) args[0]; height = (Float) args[1];
                }
                if (name.equals("setAngle")) angle = (float) args[0];
                if (name.equals("renderAtCenter") && rendered++ == 0) {
                    firstX = (float) args[0];
                    firstY = (float) args[1];
                }
                if (name.equals("setAdditiveBlend")) additive++;
                if (name.equals("renderRegionAtCenter")) {
                    near((float) args[4], .25f, "One atlas column");
                    near((float) args[5], .25f, "One atlas row");
                    regions++;
                }
                if (name.equals("getTexWidth") || name.equals("getTexHeight")) return 1f;
                return null;
            });
        }
    }

    static final class Fixture {
        final List<StarSystemAPI> systems = new ArrayList<>();
        final List<Vector2f> locations = new ArrayList<>();
        final Map<SpriteAPI, SpriteRecord> sprites = new IdentityHashMap<>();
        final List<CampaignTerrainAPI> localTerrain = new ArrayList<>();
        final List<SectorEntityToken> jumps = new ArrayList<>();
        final List<PlanetAPI> planets = new ArrayList<>();
        final List<SectorEntityToken> courses = new ArrayList<>();
        SectorEntityToken destination, step, calvaryEntrance;
        final CampaignUIAPI ui = mock(CampaignUIAPI.class, (name, args) -> switch (name) {
            case "getUltimateCourseTarget" -> destination;
            case "getCurrentCourseTarget" -> step;
            default -> null;
        });
        TooltipMakerAPI.TooltipCreator hoverTip;
        final LocationAPI hyperspace;
        LocationAPI playerLocation;
        final Vector2f playerPosition = new Vector2f(154250f, -96250f);
        CampaignFleetAPI player;
        boolean completed, accessSeen;
        float superiorOpacity, superiorX, superiorY;
        final Map<String,ButtonAPI> buttons = new HashMap<>();
        int dismissed, canceled;
        Object[] shown;

        Fixture() {
            HyperspaceTerrainPlugin terrain = new HyperspaceTerrainPlugin() {
                @Override public void advance(float amount) { throw new AssertionError("Terrain advanced"); }
                @Override public int[][] getTiles() { throw new AssertionError("Tiles are not regular space"); }
            };
            terrain.setAbyssPlugin(mock(HyperspaceAbyssPlugin.class, (n,a) ->
                    n.equals("getAbyssalDepth") ? 1f : null));
            OdysseyAbyssHolePlugin.install(terrain, 150000f, -94000f, 7400f, 9600f);
            CampaignTerrainAPI hyper = mock(CampaignTerrainAPI.class, (name, args) ->
                    name.equals("getPlugin") ? terrain : null);
            hyperspace = mock(LocationAPI.class, (name, args) -> {
                readOnly(name);
                if (name.equals("getEntityById") && CalvaryDiscovery.ENTRANCE.equals(args[0])) return calvaryEntrance;
                return name.equals("getTerrainCopy") ? List.of(hyper) : null;
            });
            playerLocation = hyperspace;
            player = mock(CampaignFleetAPI.class, (name, args) -> {
                readOnly(name);
                if (name.equals("getContainingLocation")) return playerLocation;
                if (name.equals("getLocation")) return playerPosition;
                return null;
            });
            Global.setSettings(mock(SettingsAPI.class, (name, args) -> {
                if (name.equals("getColor")) return Color.CYAN;
                if (name.equals("getScreenWidth")) return 1600f;
                if (name.equals("getScreenHeight")) return 1080f;
                if (name.equals("getScreenScaleMult")) return 1f;
                if (name.equals("getBoolean")) return "enableCampaignMapGridLines".equals(args[0]);
                if (name.equals("getSprite")) {
                    String path = (String) args[args.length - 1];
                    SpriteRecord sprite = new SpriteRecord(path);
                    sprites.put(sprite.sprite, sprite);
                    return sprite.sprite;
                }
                return null;
            }));
            Global.setSector(mock(SectorAPI.class, (name, args) -> {
                readOnly(name);
                if (name.equals("layInCourseFor")) {
                    destination = (SectorEntityToken) args[0];
                    courses.add(destination);
                    return null;
                }
                if (name.equals("getMemoryWithoutUpdate")) return mock(MemoryAPI.class, (n,a) -> {
                    if (n.equals("getBoolean") && a[0].equals(MenelausTrial.FINAL_DEBRIEF_COMPLETE)) return completed;
                    if (a != null && a.length > 0 && OrionKnotChartPanelPlugin.ACCESS_SEEN.equals(a[0])) {
                        if (n.equals("set")) accessSeen = (boolean) a[1];
                        if (n.equals("getBoolean")) return accessSeen;
                    }
                    return null;
                });
                if (name.equals("getPlayerFaction")) return mock(FactionAPI.class,
                        (called, values) -> called.endsWith("UIColor") ? Color.CYAN : null);
                if (name.equals("getStarSystems")) return systems;
                if (name.equals("getSeedString")) return "MN-123456789";
                if (name.equals("getPlayerFleet")) return player;
                if (name.equals("getCampaignUI")) return ui;
                if (name.equals("getHyperspace")) return hyperspace;
                return null;
            }));
            String[] ids = {OdysseyExpanseSystem.SYSTEM_ID, OdysseyExpanseSystem.MESSINA_ID,
                    OdysseyExpanseSystem.SILENT_WAKE_ID, OdysseyExpanseSystem.ASHEN_VERGE_ID,
                    OdysseyExpanseSystem.LAST_LIGHT_ID, OdysseyExpanseSystem.DEVOURED_REACH_ID};
            float[][] positions = {{2000,1000},{6500,-5500},{4250,-2250},
                    {5900,1000},{800,-2700},{5250,4845}};
            String[] icons = {"graphics/icons/nebula_map_icon.png", "graphics/icons/blackhole.png",
                    "graphics/warroom/icon_star.png", "graphics/warroom/icon_star.png",
                    "graphics/warroom/icon_star.png", null};
            for (int i = 0; i < ids.length; i++) {
                locations.add(new Vector2f(150000f + positions[i][0], -94000f + positions[i][1]));
                systems.add(system(ids[i], "System " + i + " Star System", locations.get(i),
                        icons[i], i == 5 ? null : new Color(40 + i * 30, 120, 180)));
            }
        }

        StarSystemAPI system(String id, String title, Vector2f point, String icon, Color color) {
            SectorEntityToken anchor = mock(SectorEntityToken.class, (n,a) ->
                    n.equals("getContainingLocation") ? hyperspace : null);
            MemoryAPI memory = mock(MemoryAPI.class, (name, args) -> {
                readOnly(name); return name.equals("getBoolean") ? true : null;
            });
            PlanetSpecAPI spec = "null-spec".equals(icon) ? null : mock(PlanetSpecAPI.class, (name, args) -> {
                readOnly(name);
                if (name.equals("getIconTexture")) return icon;
                if (name.equals("getScaleMultStarscapeIcon") || name.equals("getScaleMultMapIcon")) return 1f;
                if (name.equals("isNebulaCenter")) return id.equals(OdysseyExpanseSystem.SYSTEM_ID);
                if (name.equals("getStarscapeIcon") && id.equals(OdysseyExpanseSystem.SYSTEM_ID)) {
                    return "graphics/starscape/nebula_center.png";
                }
                if (name.equals("getIconColor")) return color;
                return null;
            });
            PlanetAPI star = icon == null ? null : mock(PlanetAPI.class, (name, args) -> {
                readOnly(name);
                if (name.equals("getLocation")) return new Vector2f();
                if (name.equals("getName")) return title;
                if (name.equals("getRadius")) return 450f;
                if (name.equals("isStar")) return true;
                if (name.equals("getId")) return id + "_primary";
                return name.equals("getSpec") ? spec : null;
            });
            return mock(StarSystemAPI.class, (name, args) -> {
                readOnly(name);
                if (name.equals("getTags")) return id.startsWith("outer") || CalvaryDiscovery.ID.equals(id) ?
                        Set.of(OrionKnotChartPanelPlugin.WIDER_KNOT) : Set.of();
                boolean expanse = id.equals(OdysseyExpanseSystem.SYSTEM_ID);
                if (name.equals("getJumpPoints")) return jumps;
                if (name.equals("getEntities") && args[0] == JumpPointAPI.class) return jumps;
                if (name.equals("getEntityById")) {
                    for (var jump : jumps) if (args[0].equals(jump.getId())) return jump;
                }
                if (name.equals("getPlanets")) return star == null || expanse ? planets : List.of(star);
                if (name.equals("getTerrainCopy")) return localTerrain;
                if (name.equals("hasSystemwideNebula")) return expanse || id.equals(OdysseyExpanseSystem.ASHEN_VERGE_ID);
                if (name.equals("getAge")) return expanse ? StarAge.OLD : StarAge.YOUNG;
                if (name.equals("getMapGridWidthOverride")) return 36000f;
                if (name.equals("getMapGridHeightOverride")) return 30000f;
                if (name.equals("getOptionalUniqueId")) return id;
                if (name.equals("getHyperspaceAnchor")) return anchor;
                if (name.equals("getName")) return title;
                if (name.equals("getLocation")) return point;
                if (name.equals("getStar")) return star;
                if (name.equals("getMemoryWithoutUpdate")) return memory;
                return null;
            });
        }

        CustomPanelAPI panel() {
            LabelAPI label = mock(LabelAPI.class, (name, args) ->
                    name.equals("computeTextWidth") ? ((String) args[0]).length() * 6f : null);
            boolean[] title = {false};
            LabelAPI superior = mock(LabelAPI.class, (name, args) -> {
                if (name.equals("setOpacity")) superiorOpacity = (float) args[0];
                return name.equals("computeTextWidth") ? 255f : null;
            });
            TooltipMakerAPI tooltip = mock(TooltipMakerAPI.class,
                    (name, args) -> {
                        if (name.equals("addPara") && OrionFrontier.REGION_NAME.equals(args[0])) {
                            title[0] = true;
                            return superior;
                        }
                        if (name.equals("addTooltipTo")) {
                            if (args[1] instanceof ButtonAPI) return null;
                            hoverTip = (TooltipMakerAPI.TooltipCreator) args[0];
                            check(args[1] instanceof CustomPanelAPI && args[2] == TooltipMakerAPI.TooltipLocation.ABOVE,
                                    "Use a native tooltip above the marker");
                            return null;
                        }
                        if (name.equals("addAreaCheckbox") || name.equals("addButton")) {
                            boolean[] state = {false};
                            ButtonAPI button = mock(ButtonAPI.class, (n,a) -> {
                                if (n.equals("setChecked")) state[0]=(boolean)a[0];
                                if (n.equals("isChecked")) return state[0];
                                return null;
                            });
                            buttons.put((String)args[1],button);
                            return button;
                        }
                        return name.startsWith("add") || name.equals("createLabel") ? label : null;
                    });
            final PositionAPI[] position = new PositionAPI[1];
            position[0] = mock(PositionAPI.class, (name, args) -> position[0]);
            return mock(CustomPanelAPI.class, (name, args) -> {
                if (name.equals("createUIElement")) return tooltip;
                if (name.equals("createCustomPanel")) return mock(CustomPanelAPI.class, (n,a) -> null);
                if (name.equals("addUIElement") && title[0]) {
                    title[0] = false;
                    return mock(PositionAPI.class, (n,a) -> {
                        if (n.equals("inTL")) {
                            superiorX = (float)a[0] + 210f;
                            superiorY = (float)a[1] + 14f;
                        }
                        return null;
                    });
                }
                if (name.equals("addUIElement") || name.equals("addComponent")) return position[0];
                return null;
            });
        }

        OrionKnotChartPanelPlugin chart() {
            OrionKnotChartPanelPlugin chart = new OrionKnotChartPanelPlugin(1000f, 820f);
            chart.init(panel());
            return chart;
        }
    }

    static void checkGeometry(Fixture fixture) throws Exception {
        OrionKnotChartPanelPlugin chart = fixture.chart();
        List<Object> nodes = list(chart, "nodes");
        check(nodes.size() == 6, "The chart must display all six owned real systems");
        float scale = number(chart, "worldScale");
        for (int i = 0; i < nodes.size(); i++) {
            Object node = nodes.get(i);
            near(number(node, "worldX"), fixture.locations.get(i).x, "Uses serialized system x");
            near(number(node, "worldY"), fixture.locations.get(i).y, "Uses serialized system y");
            check(("System " + i).equals(field(node, "name")), "Clean only the native system suffix");
            check(number(node, "x") >= 105f && number(node, "x") <= 895f,
                    "System icon has horizontal panel clearance");
            check(number(node, "y") >= 104f && number(node, "y") <= 724f,
                    "System icon has vertical panel clearance");
            if (i > 0) {
                near(number(node, "x") - number(nodes.get(0), "x"),
                        (fixture.locations.get(i).x - fixture.locations.get(0).x) * scale,
                        "Preserve horizontal bearings under a uniform scale");
                near(number(node, "y") - number(nodes.get(0), "y"),
                        (fixture.locations.get(i).y - fixture.locations.get(0).y) * scale,
                        "Preserve vertical bearings under a uniform scale");
            }
        }
        Object sanzu = nodes.get(2);
        near(number(chart, "playerX"), number(sanzu, "x"), "Hyperspace player x");
        near(number(chart, "playerY"), number(sanzu, "y"), "Hyperspace player y");
        fixture.playerLocation = fixture.systems.get(3);
        chart = fixture.chart();
        near(number(chart, "playerX"), number(list(chart, "nodes").get(3), "x"),
                "A realspace fleet is marked at its containing system");
        fixture.playerLocation = fixture.hyperspace;
        fixture.playerPosition.set(0f, 0f);
        check(field(fixture.chart(), "playerX") == null, "Hide fleets outside the Knot");
        fixture.playerLocation = fixture.system("foreign", "Foreign", new Vector2f(), null, null);
        check(field(fixture.chart(), "playerX") == null, "Hide fleets in unrelated systems");
        fixture.playerLocation = fixture.hyperspace;
        fixture.playerPosition.set(154250f, -96250f);
        fixture.locations.get(3).x += 325f;
        near(number(list(fixture.chart(), "nodes").get(3), "worldX"), 156225f,
                "Reopening reads current serialized coordinates rather than constants");
    }

    static void checkIcons(Fixture fixture) throws Exception {
        OrionKnotChartPanelPlugin chart = fixture.chart();
        List<Object> nodes = list(chart, "nodes");
        String[] expected = {"graphics/icons/nebula_map_icon.png", "graphics/icons/blackhole.png",
                "graphics/warroom/icon_star.png", "graphics/warroom/icon_star.png",
                "graphics/warroom/icon_star.png", "graphics/starscape/nebula_center.png"};
        for (int i = 0; i < nodes.size(); i++) {
            Object node = nodes.get(i);
            SpriteRecord sprite = fixture.sprites.get(field(node, "icon"));
            check(expected[i].equals(sprite.path), "Use the primary's stock map icon");
            if (i < 5) check(field(node, "iconColor").equals(new Color(40 + i * 30, 120, 180)),
                    "Icon coloring follows the live planet spec");
            call(chart, "drawSystemGlyph", new Class<?>[]{node.getClass(), float.class,
                    float.class, float.class}, node, 500f, 400f, 1f);
            check(sprite.color.equals(field(node, "iconColor")) && sprite.rendered == 1,
                    "The stock map glyph renders with its selected icon color");
            near(sprite.width, i == 5 ? 26f : 18f, "Legible map glyph size");
        }
        fixture.systems.set(0, fixture.system(OdysseyExpanseSystem.SYSTEM_ID, "Fallback",
                fixture.locations.get(0), "", null));
        Object fallback = list(fixture.chart(), "nodes").get(0);
        check(fixture.sprites.get(field(fallback, "icon")).path.equals("graphics/warroom/icon_star.png"),
                "Missing native texture falls back to the stock sun");
        check(field(fallback, "iconColor").equals(field(fallback, "color")),
                "Missing native icon color uses the chart's regional color");
        fixture.systems.set(0, fixture.system(OdysseyExpanseSystem.SYSTEM_ID, "No spec",
                fixture.locations.get(0), "null-spec", null));
        fallback = list(fixture.chart(), "nodes").get(0);
        check(fixture.sprites.get(field(fallback, "icon")).path.equals("graphics/starscape/nebula_center.png")
                        && field(fallback, "iconColor").equals(field(fallback, "color")),
                "A primary with no spec safely uses the regional fallback icon and color");
    }

    static void checkClouds() throws Exception {
        Fixture f = new Fixture();
        var before = f.chart();
        var locked = field(before, "regularSpace");
        float[][] depths = (float[][])field(locked, "depth");
        int mid = depths.length / 2;
        float spacing = number(locked, "step");
        int sx = mid - Math.round(16000f / spacing), sy = mid - Math.round(8000f / spacing);
        near(depths[sx][sy], 1f, "Superior is black until Menelaus's debrief");
        near(depths[mid][mid], 0f, "Core remains visible");
        check(!(boolean)field(before, "superiorUnlocked"), "Superior label locked");
        f.completed = true;
        f.accessSeen = true;
        OrionKnotChartPanelPlugin chart = f.chart();
        Object field = field(chart,"regularSpace");
        float[][] depth = (float[][])field(field, "depth");
        float step = number(field, "step");
        int center = depth.length / 2;
        near(depth[center][center], 0f, "The pocket is cloudy ordinary space");
        near(depth[0][0], 1f, "Northwest and southeast margins are black");
        near(depth[0][center*2], 1f, "NW Abyss");
        near(depth[center*2][0], 1f, "SE Abyss");
        near(depth[center - Math.round(16000f / step)][center - Math.round(8000f / step)], 0f, "SW arm");
        near(depth[center + Math.round(10500f / step)][center + Math.round(8300f / step)], 0f, "NE arm");
        float transition = depth[center + Math.round(9700f / step)][center];
        check(transition > .1f && transition < .9f, "Feather the real campaign boundary");
        List<Object> cells = list(field,"cells");
        check(cells.size() > 3500 && cells.size() < 8500, "Bounded regular-space cloud field");
        check(f.sprites.get(field(field,"atlas")).path.equals("deep_hyperspace_map"),
                "Use the stock blue hyperspace map texture");
        Object reopened = field(f.chart(),"regularSpace");
        List<Object> again = list(reopened,"cells");
        check(cells.equals(again), "The texture stays fixed between chart opens");
        float[][] opacity = new float[depth.length][depth.length];
        for (Object cell : cells) {
            int i = center + Math.round((number(cell,"x") - 150000f) / step);
            int j = center + Math.round((number(cell,"y") + 94000f) / step);
            check(depth[i][j] < 1f,
                    "No cloud seeds in the surrounding Abyss");
            opacity[i][j] = number(cell, "opacity");
            check(opacity[i][j] > 0f && opacity[i][j] <= 1f, "Valid map tile opacity");
        }
        // Measure entire patches so isolated dim tiles can't pass for a broad clearing.
        int clear = 0, dense = 0;
        for (int i = 3; i < depth.length - 3; i++) {
            for (int j = 3; j < depth.length - 3; j++) {
                float sum = 0f;
                boolean interior = true;
                for (int x = i - 3; x <= i + 3; x++) {
                    for (int y = j - 3; y <= j + 3; y++) {
                        if (depth[x][y] > 0f) interior = false;
                        sum += opacity[x][y];
                    }
                }
                if (!interior) continue;
                if (sum / 49f < 0.055f) clear++;
                if (sum / 49f > 0.42f) dense++;
            }
        }
        check(clear > 20 && dense > 20, "Broad clearings and dense storm banks inside the arm");
        for (Vector2f loc : f.locations) {
            // Regular space between stars must remain cloudy too.
            for (int i = 0; i <= 10; i++) {
                float x = 150000f + (loc.x - 150000f) * i / 10f;
                float y = -94000f + (loc.y + 94000f) * i / 10f;
                boolean covered = false;
                for (Object cell : cells) {
                    if (Math.hypot(number(cell,"x")-x,number(cell,"y")-y) <= number(cell,"radius")) {
                        covered = true;
                        break;
                    }
                }
                check(covered, "Gap in regular-space cloud field");
            }
        }
        Object nw = field(chart,"northwest"), se = field(chart,"southeast"), sw = field(chart,"orion");
        check(field(nw,"name").equals("Persean-Orion Abyss") && number(nw,"dx") < 0 && number(nw,"dy") > 0,
                "Persean-Orion name at the upper left");
        check(field(se,"name").equals("Orion-Sagittarius Abyss") && number(se,"dx") > 0 && number(se,"dy") < 0,
                "Orion-Sagittarius name at the lower right");
        near(OrionArm.abyssFraction(number(se,"dx"),number(se,"dy")),1f,"Sagittarius label in the Abyss");
        check(field(sw,"name").equals("Orion Knot Sector - Superior") && f.superiorOpacity == 0f,
                "No Superior title without any Superior systems");
        f.playerPosition.set(135000f,-102000f);
        check(field(f.chart(),"playerX") != null, "Keep the player visible along the new southwest route");
    }

    static void checkArm() {
        for (String id : List.of(OdysseyExpanseSystem.SYSTEM_ID, OdysseyExpanseSystem.PAGASAE_ID,
                OdysseyExpanseSystem.MESSINA_ID, OdysseyExpanseSystem.ASHEN_VERGE_ID,
                OdysseyExpanseSystem.DEVOURED_REACH_ID, OdysseyExpanseSystem.SILENT_WAKE_ID,
                OdysseyExpanseSystem.LAST_LIGHT_ID)) {
            float[] p = OdysseyExpanseSystem.getAuthoredHyperspaceOffset(id);
            near(OrionArm.abyssFraction(p[0],p[1]),0f,id + " primary in ordinary space");
            for (int i=0;i<OdysseyExpanseSystem.getAuthoredHyperspaceEndpointCount(id);i++) {
                float[] offset = OdysseyExpanseSystem.getStableHyperspaceEndpointOffset(id,i);
                near(OrionArm.abyssFraction(p[0]+offset[0],p[1]+offset[1]),0f,id + " jump " + i);
            }
        }
        near(OrionArm.abyssFraction(-12000,5500),1f,"Outside the NW curve");
        near(OrionArm.abyssFraction(12000,-8000),1f,"Outside the opposite curve");
        near(OrionArm.abyssFraction(-16300,-10700),0f,"Orion Sector approach");
        near(OrionArm.abyssFraction(-32000,-20000),0f,"Expanded Superior interior");
        near(OrionArm.abyssFraction(150000,80000),1f,"Distant terrain is unchanged");
        int n=201;
        int[][] tiles = new int[n][n];
        for(int i=0;i<n;i++) for(int j=0;j<n;j++) {
            tiles[i][j] = Math.hypot(i-100,j-100)*400 < 9600 ? -1 : 7;
        }
        Vector2f center = new Vector2f(150000,-94000);
        OdysseyExpanseSystem.shapeArmTiles(tiles,400,center,center,true);
        check(tiles[60][80]==-1 && tiles[125][120]==-1, "New arm cleared in both directions");
        check(tiles[85][115]==7, "Former circular clearing restored on the NW side");
        check(tiles[0][0]==7 && tiles[200][200]==7, "Migration stays within the arm");
        int hash = Arrays.deepHashCode(tiles);
        OdysseyExpanseSystem.shapeArmTiles(tiles,400,center,center,true);
        check(hash == Arrays.deepHashCode(tiles), "Reapplying arm migration is stable");
        for (int i=0;i<360;i++) {
            Vector2f point = new Vector2f(center.x+70000f*(float)Math.cos(i),center.y+70000f*(float)Math.sin(i));
            Vector2f staged = OrionArm.clamp(center,point,OrionArm.OUTER+2250f);
            check(OrionArm.clearance(staged.x-center.x,staged.y-center.y) >= -OrionArm.OUTER-2250f,
                    "Staged fleet inside the arm buffer");
        }
    }

    static void checkMissing(Fixture fixture) throws Exception {
        fixture.systems.remove(1);
        check(list(fixture.chart(),"nodes").size() == 5, "Missing systems are omitted without generation");
        while (fixture.systems.size() > 1) fixture.systems.remove(fixture.systems.size() - 1);
        Object node = list(fixture.chart(),"nodes").get(0);
        near(number(node,"x"), 500f, "A lone system is centered horizontally");
        near(number(node,"y"), 414f, "A lone system is centered in the vertical plot");
        fixture.systems.clear();
        OrionKnotChartPanelPlugin chart = fixture.chart();
        check(list(chart,"nodes").isEmpty() && field(chart,"regularSpace") == null
                        && field(chart,"playerX") == null,
                "No owned systems produces a safe empty chart");
    }

    static void checkAccessReveal() throws Exception {
        Fixture f = new Fixture();
        f.systems.add(f.system("outer","Outer",new Vector2f(141000,-105000),null,null));
        check(Boolean.FALSE.equals(field(f.chart(),"revealing")), "No access before final debrief");
        near(f.superiorOpacity, 0f, "No title before debrief");
        f.completed = true;
        OrionKnotChartPanelPlugin first = f.chart();
        first.advance(1f);
        var clouds = field(first, "regularSpace");
        int mid = ((float[][])field(clouds,"depth")).length / 2;
        float step = number(clouds,"step");
        int x = mid - Math.round(16000f / step), y = mid - Math.round(8000f / step);
        var mask = new Class<?>[]{int.class, int.class, float.class};
        var grant = (NavigationAdvisory)field(first, "advisory");
        near((float)call(clouds,"maskDepth",mask,x,y,grant.terrainVisibility()),1f,"Grant pending");
        near((float)call(clouds,"maskDepth",mask,x,y,0.5f),0.5f,"Terrain fades in");
        near((float)call(clouds,"maskDepth",mask,x,y,1f),0f,"Superior revealed");
        List<Object> nodes = list(first, "nodes");
        Object outer = nodes.get(nodes.size()-1);
        Class<?>[] signature = {outer.getClass()};
        near((float)call(first,"visibility",signature,outer),0f,"New stars hidden during grant");
        near((float)call(first,"visibility",signature,nodes.get(0)),1f,"Original stars stay visible");
        check(!f.accessSeen,"Closing early keeps the grant pending");
        OrionKnotChartPanelPlugin retry = f.chart();
        check(Boolean.TRUE.equals(field(retry,"revealing")), "Replay interrupted grant");
        retry.advance(12.24f);
        near(f.superiorOpacity, 0f, "No title before authorization");
        var loading = (NavigationAdvisory)field(retry, "advisory");
        near(loading.terrainVisibility(), 0f, "Terrain hidden until confirmation");
        retry.advance(0.2f);
        check(loading.terrainVisibility() > 0f, "Terrain fades in on the chime");
        near(f.superiorOpacity, 0.85f * loading.terrainVisibility(), "Title fades in with the region");
        check(!f.accessSeen && Boolean.TRUE.equals(field(retry, "revealing")), "Hold grant before plotting");
        retry.advance(1.6f);
        check(f.accessSeen && Boolean.FALSE.equals(field(f.chart(),"revealing")), "Persist completed reveal");
        near((float)call(retry,"visibility",signature,outer),1f,"Outer star visible after grant");
        near(f.superiorOpacity, 0.85f, "Title stays on the reopened map");
    }

    static void checkSuperiorTitle() throws Exception {
        Fixture f = new Fixture();
        f.completed = f.accessSeen = true;
        int core = f.systems.size();
        for (int seed = 0; seed < 16; seed++) {
            f.systems.subList(core, f.systems.size()).clear();
            for (var plan : OrionFrontier.layout("Title" + seed, List.of())) {
                f.systems.add(f.system("outer" + plan.name(), plan.name(),
                        new Vector2f(150000 + plan.x(), -94000 + plan.y()), "star", Color.WHITE));
            }
            for (int[] size : new int[][]{{940, 622}, {1282, 622}, {1836, 934}, {2476, 1294}}) {
                var chart = new OrionKnotChartPanelPlugin(size[0], size[1]);
                chart.init(f.panel());
                near(f.superiorOpacity, .85f, "Title visible in a crowded region");
                float x = f.superiorX, y = size[1] - f.superiorY;
                float center = 0;
                for (var n : list(chart, "nodes")) {
                    if ((boolean)field(n,"outer")) center += number(n,"x");
                    check(Math.abs(x - number(n,"x")) >= 133 + number(n,"size") / 2f
                            || Math.abs(y - number(n,"y")) >= 16f + number(n,"size") / 2f,
                            "Title clears glyphs");
                    if ((boolean)field(n,"shown")) check(Math.abs(x - number(n,"labelX")) >= 133 + number(n,"textWidth") / 2f
                            || Math.abs(f.superiorY - number(n,"labelY") - 7f) >= 23f, "Title clears names");
                }
                near(x, Math.max(215, center / (f.systems.size() - core)), "Centered over Superior");
                check(y > 60 && y < size[1] - 30, "Title clears controls");
                f.buttons.get("Constellations").setChecked(false);
                chart.buttonPressed("Constellations");
                near(f.superiorOpacity, 0, "Constellations hides the title");
            }
        }
    }

    static void checkAdvisory() throws Exception {
        Fixture f = new Fixture();
        f.completed = true;
        for (int i = 0; i < 30; i++) {
            f.systems.add(f.system("outer" + i, "Superior " + i,
                    new Vector2f(120000f + 300 * i, -102000f - 250 * i), null, null));
        }
        var old = Global.getSoundPlayer();
        List<String> sounds = new ArrayList<>();
        String loading = "chief_navigator_superior_data_loading";
        int[] stops = {0};
        var handle = mock(com.fs.starfarer.api.SoundAPI.class, (name, args) -> {
            if (name.equals("stop")) stops[0]++;
            return null;
        });
        Global.setSoundPlayer(mock(SoundPlayerAPI.class, (name, args) -> {
            if (name.equals("playUISound")) {
                sounds.add((String)args[0]);
                if (loading.equals(args[0])) {
                    near((float)args[1], 2f, "Play the loading sound at double speed");
                    return handle;
                }
            }
            return null;
        }));
        try {
            for (int fps : new int[]{24, 60, 144}) {
                f.accessSeen = false;
                sounds.clear();
                OrionKnotChartPanelPlugin chart = f.chart();
                NavigationAdvisory a = (NavigationAdvisory)field(chart, "advisory");
                List<Object> nodes = list(chart, "nodes");
                check((int)field(nodes.get(35), "revealIndex") == 0
                        && (int)field(nodes.get(6), "revealIndex") == 29, "Southeast first");
                int lit = 0;
                int chimeFrame = (int)Math.ceil(12.245 * fps) - 1;
                chart.advance(0f);
                for (int frame = 0; frame < 16 * fps; frame++) {
                    chart.advance(1f / fps);
                    if (f.accessSeen) {
                        check((frame + 1f) / fps >= 15.9f, "Finish the last star's ring");
                        break;
                    }
                    int visible = 0;
                    for (int i = 0; i < 30; i++) if (a.visibility(i) > 0f) visible++;
                    check(visible == lit || visible == lit + 1, "Reveal one system at a time");
                    if (frame == 0) check(sounds.equals(List.of(loading)), "Start loading on the first frame");
                    if (frame == 6 * fps) {
                        var intro = (org.histidine.chatter.combat.ChatterCombatDrawer.FleetIntro)field(a, "intro");
                        near(intro.getAlphaMult(), 1f, "Crest remains visible during loading");
                        near(intro.getSizeMult(), 1f, "Authorization remains expanded during loading");
                    }
                    if (frame == chimeFrame - 1) check(sounds.equals(List.of(loading)) && a.terrainVisibility() == 0f,
                            "One uninterrupted loading cue before confirmation");
                    if (frame == chimeFrame) check(sounds.equals(List.of(loading, "ui_discovered_entity"))
                            && a.terrainVisibility() > 0f, "Flash and terrain start on the double-speed chime");
                    if (frame < 13 * fps) check(visible == 0, "Stars wait for grant");
                    lit = visible;
                }
                check(f.accessSeen && lit == 30 && sounds.size() == 32
                        && sounds.get(0).equals(loading)
                        && sounds.get(1).equals("ui_discovered_entity")
                        && Collections.frequency(sounds, "ui_button_mouseover") == 30,
                        "Timed Superior sounds at " + fps + " fps");
            }
            f.accessSeen = false;
            OrionKnotChartPanelPlugin skip = f.chart();
            skip.positionChanged(mock(PositionAPI.class, (n,a) -> null));
            skip.advance(3f);
            int stopped = stops[0];
            int before = sounds.size();
            skip.processInput(List.of(mock(com.fs.starfarer.api.input.InputEventAPI.class, (n,a) ->
                    n.equals("isMouseEvent") || n.equals("isLMBDownEvent") ? true : null)));
            skip.advance(12f);
            near(f.superiorOpacity,.85f,"Skipping reveals the title");
            check(f.accessSeen && sounds.size() == before && field(skip,"advisory") == null && stops[0] == stopped + 1,
                    "Skipping ends sounds and marks the unlock complete");
            var replay = routingChart(f);
            check(field(replay, "advisory") == null, "Completed save opens the chart normally");
            sounds.clear();
            replay.processInput(List.of(mock(InputEventAPI.class, (name,args) -> switch(name) {
                case "isKeyDownEvent" -> true;
                case "getEventValue" -> org.lwjgl.input.Keyboard.KEY_R;
                default -> null;
            })));
            replay.advance(0.01f);
            check(f.accessSeen && field(replay,"advisory") != null, "R replays without resetting a saved grant");
            replay.advance(0.01f);
            check(sounds.equals(List.of(loading)), "Replay starts the accelerated cue once");
            replay.closeAdvisory();
            for (boolean cancel : new boolean[]{false, true}) {
                f.accessSeen = false;
                var delegate = openDialog(f);
                delegate.createCustomDialog(f.panel(), null);
                var chart = (OrionKnotChartPanelPlugin)delegate.getCustomPanelPlugin();
                chart.advance(10f);
                stopped = stops[0];
                if (cancel) delegate.customDialogCancel(); else delegate.customDialogConfirm();
                check(!f.accessSeen && stops[0] == stopped + 1, "Close stops playback and keeps grant pending");
            }
        } finally {
            Global.setSoundPlayer(old);
        }
    }

    static void checkControls() throws Exception {
        Fixture f = new Fixture();
        f.systems.add(f.system(OdysseyExpanseSystem.PAGASAE_ID,"Pagasae",new Vector2f(148500,-90400),"graphics/warroom/icon_star.png",Color.YELLOW));
        f.systems.add(f.system("outer","Outer",new Vector2f(141000,-105000),null,null));
        OrionKnotChartPanelPlugin chart = f.chart();
        check(list(chart,"nodes").size()==7,"outer systems hidden before final debrief");
        check(f.buttons.keySet().equals(Set.of("Sector","System","Starscape","Fuel range","Exploration",
                "Names","Constellations")), "map controls");
        f.buttons.get("Names").setChecked(false);
        chart.buttonPressed("Names");
        check(Boolean.FALSE.equals(field(list(chart,"nodes").get(0),"showName")),"hide names");
        chart.buttonPressed("System");
        chart.advance(.01f);
        check(list(chart,"nodes").size()==1 && field(chart,"regularSpace") == null,"live local system");
        f.completed = true;
        chart.buttonPressed("Sector");
        chart.advance(.01f);
        check(list(chart,"nodes").size()==8,"wider sector after completion");
        check(!f.buttons.get("Names").isChecked(),"filter survives tab change");
        chart.positionChanged(mock(PositionAPI.class,(n,a)->null));
        chart.processInput(List.of(mock(com.fs.starfarer.api.input.InputEventAPI.class,(n,a)->switch(n){
            case "getX","getY" -> 400;
            case "getEventValue" -> 1;
            case "isMouseEvent","isMouseScrollEvent" -> true;
            default -> null;
        })));
        near(number(chart,"zoom"),1.25f,"wheel zoom");
    }

    static void checkNativeMapDetails() throws Exception {
        Fixture f = new Fixture();
        MarketAPI market = mock(MarketAPI.class, (n,a) -> switch (n) {
            case "getSurveyLevel" -> MarketAPI.SurveyLevel.SEEN;
            case "isPlanetConditionMarketOnly" -> true;
            default -> null;
        });
        PlanetSpecAPI spec = mock(PlanetSpecAPI.class, (n,a) -> n.equals("getIconTexture") ? "planet" : null);
        f.planets.add(mock(PlanetAPI.class, (n,a) -> switch (n) {
            case "getName" -> "Test II";
            case "getTypeNameWithWorld" -> "Barren World";
            case "getLocation" -> new Vector2f(4000f, 0f);
            case "getMarket" -> market;
            case "getSpec" -> spec;
            case "getRadius" -> 180f;
            default -> null;
        }));
        f.jumps.add(mock(JumpPointAPI.class, (n,a) -> switch (n) {
            case "getName" -> "Outer Jump-point";
            case "getLocation" -> new Vector2f(-4000f, 0f);
            default -> null;
        }));
        f.jumps.add(mock(JumpPointAPI.class, (n,a) -> n.equals("isDiscoverable") ? true : null));
        f.jumps.add(mock(JumpPointAPI.class, (n,a) -> switch (n) {
            case "hasSensorProfile", "isVisibleToPlayerFleet" -> true;
            case "getVisibilityLevelToPlayerFleet" -> SectorEntityToken.VisibilityLevel.SENSOR_CONTACT;
            default -> null;
        }));
        OrionKnotChartPanelPlugin chart = f.chart();
        chart.positionChanged(mock(PositionAPI.class,(n,a) -> null));
        List<String> lines = new ArrayList<>();
        TooltipMakerAPI tip = mock(TooltipMakerAPI.class, (n,a) -> {
            if (n.equals("addPara")) lines.add((String)a[0]);
            return null;
        });
        Object system = list(chart, "nodes").get(0);
        call(chart, "updateHover", new Class<?>[]{float.class,float.class,boolean.class},
                number(system,"x"), number(system,"y"), false);
        f.hoverTip.createTooltip(tip, false, null);
        check(lines.equals(List.of("System 0", "System unexplored")), "Keep unexplored system details private");
        chart.buttonPressed("System");
        chart.advance(.01f);
        List<Object> nodes = list(chart, "nodes");
        check(nodes.size() == 3, "Show public jumps remotely, hide undiscovered and sensor contacts");
        Object planet = nodes.get(1), jump = nodes.get(2);
        check(f.sprites.get(field(jump,"icon")).path.equals("icon_jump_point")
                && Color.MAGENTA.equals(field(jump,"iconColor")), "Vanilla jump marker");
        check(number(planet, "labelY") < 820f - number(planet, "y"), "Place clear labels above bodies");
        check(!((boolean)field(jump,"showName")), "Jump names are hover-only");
        Class<?>[] grid = {int.class, float.class};
        near((float)call(chart,"gridOpacity",grid,3,100f),160f / 255f,"Third grid line");
        near((float)call(chart,"gridOpacity",grid,-1,100f),100f / 255f,"Minor grid line");
        f.buttons.get("Names").setChecked(false);
        chart.buttonPressed("Names");
        f.buttons.get("Exploration").setChecked(true);
        chart.buttonPressed("Exploration");
        check((boolean)field(planet,"showName") && !(boolean)field(nodes.get(0),"showName"),
                "Show survey symbols independently of names");
        int x = Math.round(number(planet,"x")), y = Math.round(number(planet,"y"));
        chart.processInput(List.of(mock(com.fs.starfarer.api.input.InputEventAPI.class,(n,a)->switch(n){
            case "getX" -> x;
            case "getY" -> y;
            case "isMouseEvent","isMouseMoveEvent" -> true;
            default -> null;
        })));
        lines.clear();
        f.hoverTip.createTooltip(tip, false, null);
        check(lines.equals(List.of("Test II, barren world", "Unsurveyed")), "Planet hover details");
        call(chart,"updateHover",new Class<?>[]{float.class,float.class,boolean.class},0f,0f,false);
        check((int)field(chart,"hover") == -1, "Clear hover beyond plot");
    }

    static void checkLocalTerrainAndStarscape() throws Exception {
        Fixture f = new Fixture();
        List<String> passes = new ArrayList<>();
        CampaignTerrainPlugin terrain = mock(CampaignTerrainPlugin.class, (method, args) -> {
            readOnly(method);
            if (method.equals("hasMapIcon")) return true;
            if (method.startsWith("renderOnMap")) {
                near((float) args[0], 620f / 30000f, "Terrain uses the local chart scale");
                near((float) args[1], .8f, "Map alpha reaches the terrain plugin");
                if (args.length > 2) check(Boolean.FALSE.equals(args[2]), "Map pass, not radar");
                passes.add(method);
            }
            return null;
        });
        f.localTerrain.add(mock(CampaignTerrainAPI.class, (name, args) ->
                name.equals("getPlugin") ? terrain : null));
        f.localTerrain.add(mock(CampaignTerrainAPI.class, (name, args) -> switch (name) {
            case "getPlugin" -> terrain;
            case "isDiscoverable" -> true;
            default -> null;
        }));
        OrionKnotChartPanelPlugin chart = f.chart();
        chart.buttonPressed("System");
        chart.advance(.01f);
        Object primary = list(chart, "nodes").get(0);
        check(field(primary, "body") == f.systems.get(0).getStar(), "Include a detached nebula primary");
        near(number(primary,"x"), 500f, "Local origin X");
        near(number(primary,"y"), 414f, "Local origin Y");
        call(chart, "drawSystemGlyph", new Class<?>[]{primary.getClass(), float.class,
                float.class, float.class}, primary, 500f, 414f, 1f);
        SpriteRecord center = f.sprites.get(field(primary,"icon"));
        check(center.width >= 36f && center.rendered == 1, "Visible nebula center on the System tab");
        for (boolean above : new boolean[]{false,true}) {
            call(chart, "drawTerrainPass", new Class<?>[]{float.class,boolean.class}, .8f, above);
        }
        check(passes.equals(List.of("renderOnMap","renderOnMapAbove")), "Both terrain layers, visible only");

        f.buttons.get("Starscape").setChecked(true);
        chart.buttonPressed("Starscape");
        chart.advance(.01f);
        check(list(chart,"systemTerrain").isEmpty() && field(chart,"regularSpace") != null && list(chart,"nebulae").size() == 3,
                "Starscape shows only system nebulae and the Sanzu current");
        List<Object> nodes = list(chart,"nodes");
        check(nodes.size() == 6, "Starscape from System opens the sector");
        Map<Object,Object> nebulae = new IdentityHashMap<>();
        for (Object cloud : list(chart,"nebulae")) nebulae.put(field(cloud,"node"),cloud);
        Object old = nebulae.get(nodes.get(0));
        SpriteRecord amber = f.sprites.get(field(old, "atlas"));
        check(amber.path.equals("nebula_amber"), "Old systems use vanilla amber clouds");
        check(f.sprites.get(field(nebulae.get(nodes.get(3)),"atlas")).path.equals("nebula_blue"),
                "Young systems use vanilla blue clouds");
        check(!nebulae.containsKey(nodes.get(4)), "Clear systems stay clear in Starscape");
        check(f.sprites.get(field(nebulae.get(nodes.get(2)),"atlas")).path.equals("sanzu_combat_nebula"),
                "Sanzu shows its own current");
        call(old,"draw",new Class<?>[]{float.class,float.class,float.class,float.class},500f,414f,.01f,1f);
        check(amber.regions == 1, "Only the chosen nebula cell renders");
        check(f.sprites.get(field(nodes.get(0),"starscape")).path.equals("graphics/starscape/nebula_center.png"),
                "Respect special Starscape icons");
        Object sun = nodes.get(2);
        SpriteRecord sprite = f.sprites.get(field(sun,"starscape"));
        call(chart,"drawSystemGlyph",new Class<?>[]{sun.getClass(),float.class,float.class,float.class},
                sun,500f,414f,1f);
        check("map_star".equals(sprite.path) && sprite.rendered == 2 && sprite.additive == 1,
                "Ordinary stars use the vanilla normal and additive passes");
        f.buttons.get("Starscape").setChecked(false);
        chart.buttonPressed("Starscape");
        chart.advance(.01f);
        check(field(chart,"regularSpace") != null && list(chart,"nebulae").isEmpty(), "Return to regular space");

        f.playerLocation = f.systems.get(2);
        chart = f.chart();
        chart.buttonPressed("System");
        chart.advance(.01f);
        check(list(chart,"nodes").size() == 1 && field(list(chart,"nodes").get(0),"body")
                == f.systems.get(2).getStar(), "A primary in getPlanets appears just once");
    }

    static CustomDialogDelegate openDialog(Fixture fixture) {
        InteractionDialogAPI dialog = mock(InteractionDialogAPI.class, (name, args) -> {
            if (name.equals("showCustomDialog")) fixture.shown = args;
            if (name.equals("dismiss")) fixture.dismissed++;
            if (name.equals("dismissAsCancel")) fixture.canceled++;
            return null;
        });
        OrionKnotMapDialog.show(dialog);
        near(((Number) fixture.shown[0]).floatValue(),1516f,"Full-size chart width contract");
        near(((Number) fixture.shown[1]).floatValue(),934f,"Full-size chart height contract");
        CustomDialogDelegate delegate = (CustomDialogDelegate) fixture.shown[2];
        check("Close chart.".equals(delegate.getConfirmText()) && !delegate.hasCancelButton(),
                "Retain the existing single Close chart action");
        check(delegate.getCustomPanelPlugin() instanceof OrionKnotChartPanelPlugin,
                "Dialog retains the bounds-independent panel");
        return delegate;
    }

    static void checkDialog(Fixture fixture) {
        CustomDialogDelegate delegate = openDialog(fixture);
        delegate.createCustomDialog(fixture.panel(), null);
        delegate.customDialogConfirm();
        delegate.customDialogCancel();
        check(fixture.dismissed == 1 && fixture.canceled == 1,
                "Existing confirm and cancel dismissal behavior remains unchanged");
    }

    static OrionKnotChartPanelPlugin routingChart(Fixture f) {
        CustomDialogDelegate delegate = openDialog(f);
        delegate.createCustomDialog(f.panel(), option -> {
            throw new AssertionError("Routing must keep the chart open");
        });
        var chart = (OrionKnotChartPanelPlugin) delegate.getCustomPanelPlugin();
        chart.positionChanged(mock(PositionAPI.class, (n,a) -> switch (n) {
            case "getX" -> 38f;
            case "getY" -> 54f;
            default -> null;
        }));
        return chart;
    }

    static void click(OrionKnotChartPanelPlugin chart, Object node, String action) throws Exception {
        int x = 38 + (node == null ? 12 : Math.round(number(node, "x")));
        int y = 54 + (node == null ? 42 : Math.round(number(node, "y")));
        boolean[] consumed = {false};
        chart.processInput(List.of(mock(InputEventAPI.class,(n,a) -> switch (n) {
            case "getX" -> x;
            case "getY" -> y;
            case "isMouseEvent" -> true;
            case "consume" -> consumed[0] = true;
            default -> n.equals(action);
        })));
        check(consumed[0], "chart consumes " + action);
    }

    static void rightClick(OrionKnotChartPanelPlugin chart, Object node) throws Exception {
        click(chart, node, "isRMBDownEvent");
        click(chart, node, "isRMBUpEvent");
    }

    static SpriteRecord arrows(Fixture f, OrionKnotChartPanelPlugin chart) throws Exception {
        SpriteRecord sprite = f.sprites.get(field(chart, "courseArrow"));
        check("graphics/warroom/ship_arrow.png".equals(sprite.path), "Vanilla course sprite");
        sprite.rendered = 0;
        call(chart, "drawCourse", new Class<?>[]{float.class, float.class, float.class}, 38f, 54f, 1f);
        return sprite;
    }

    static void checkLeg(Fixture f, OrionKnotChartPanelPlugin chart, Object target) throws Exception {
        SpriteRecord sprite = arrows(f, chart);
        check(sprite.rendered > 1 && Color.CYAN.equals(sprite.color), "Moving player-color arrows");
        float x = number(chart, "playerX"), y = number(chart, "playerY");
        float dx = number(target, "x") - x, dy = number(target, "y") - y;
        near(sprite.angle, (float) Math.toDegrees(Math.atan2(dy, dx)) - 90f, "Point to target");
        float start = sprite.width + 5f;
        float length = (float) Math.hypot(dx, dy);
        near(sprite.firstX, 38f + x + start * dx / length, "Start at the fleet, including panel offset");
        near(sprite.firstY, 54f + y + start * dy / length, "Follow the plotted course");
        chart.advance(.05f);
        arrows(f, chart);
        float travel = .05f * 1000f * number(chart, "worldScale");
        near(sprite.firstX, 38f + x + (start + travel) * dx / length, "Arrow motion X");
        near(sprite.firstY, 54f + y + (start + travel) * dy / length, "Arrow motion Y");
    }

    static void checkCalvary() throws Exception {
        Fixture f = new Fixture();
        f.completed = f.accessSeen = true;
        f.calvaryEntrance = mock(JumpPointAPI.class, (n,a) -> switch (n) {
            case "getId" -> CalvaryDiscovery.ENTRANCE;
            case "getContainingLocation" -> f.hyperspace;
            default -> null;
        });
        f.destination = f.calvaryEntrance;
        var chart = routingChart(f);
        check(arrows(f, chart).rendered == 0, "No Calvary route before discovery");
        f.systems.add(f.system(CalvaryDiscovery.ID, "Calvary", new Vector2f(118000,-117000), null, null));
        chart = routingChart(f);
        Object marker = list(chart, "nodes").get(6);
        check("Calvary".equals(field(marker, "name")) && (boolean) field(marker, "shown"),
                "Visible Calvary label in the southwest");
        checkLeg(f, chart, marker);
        rightClick(chart, marker);
        check(f.courses.size() == 1 && f.destination == f.calvaryEntrance, "Chart and Intel target the same jump");
    }

    static JumpPointAPI routePoint(StarSystemAPI system, String id, float x) {
        Memory memory = new Memory();
        return mock(JumpPointAPI.class, (n,a) -> switch (n) {
            case "getId", "getName" -> id;
            case "getContainingLocation" -> system;
            case "getLocation" -> new Vector2f(x, 2000f);
            case "getMemoryWithoutUpdate" -> memory;
            case "isWormhole" -> memory.getBoolean(WormholeManager.WORMHOLE);
            default -> null;
        });
    }

    static void checkTroyRouting() throws Exception {
        for (boolean inTroy : List.of(false, true)) {
            Fixture f = new Fixture();
            StarSystemAPI system = f.systems.get(0);
            if (inTroy) {
                system = f.system(TroyArrivalScript.SYSTEM_ID, "Waypoint Troy", new Vector2f(), null, null);
                f.systems.add(system);
            }
            f.playerLocation = system;
            f.playerPosition.set(1500f, 2000f);
            var portal = routePoint(system, inTroy ? TroyArrivalScript.WORMHOLE_ID : OdysseyExpanseSystem.ENTRY_ID, 1700f);
            var exit = routePoint(system, inTroy ? TroyArrivalScript.ACCESS_JUMP_ID : "ordinary_exit", -4000f);
            f.jumps.addAll(List.of(portal, routePoint(system, "far_exit", 10000f), exit));
            // Use the same installed vanilla selector as the course widget, including on a saved route.
            check(Misc.findNearestJumpPointTo(f.player) == portal, "Reproduce a legacy course into the terminus");
            TroyArrivalScript.restoreTerminusRouting();
            TroyArrivalScript.restoreTerminusRouting();
            check(Misc.findNearestJumpPointTo(f.player) == exit, "Use the nearest ordinary exit from " + system.getName());
            check(Misc.findNearestJumpPointTo(f.player, true) == portal, "Troy passage remains accessible");
            if (!inTroy) {
                var chart = routingChart(f);
                rightClick(chart, list(chart, "nodes").get(1));
                check(f.destination == f.systems.get(1).getHyperspaceAnchor(), "Keep the chosen system as destination");
                f.step = Misc.findNearestJumpPointTo(f.player);
                chart.buttonPressed("System");
                chart.advance(0f); // Rebuild the tab at the start of the course animation.
                var nodes = list(chart, "nodes");
                check(f.sprites.get(field(nodes.get(1), "icon")).path.equals("icon_wormhole"),
                        "Keep Foxtrot visible as a wormhole");
                checkLeg(f, chart, nodes.get(3));
            }
            f.jumps.removeIf(jump -> jump != portal);
            check(Misc.findNearestJumpPointTo(f.player) == null, "Never fall back to the Troy passage");
        }
    }

    static void checkRouting() throws Exception {
        Fixture f = new Fixture();
        StarSystemAPI outer = f.system("outer_route", "Superior", new Vector2f(144000,-98000), null, null);
        f.systems.add(outer);
        var chart = routingChart(f);
        List<Object> nodes = list(chart, "nodes");
        check(nodes.size() == 6, "locked Superior has no route targets");
        f.destination = outer.getHyperspaceAnchor();
        check(arrows(f, chart).rendered == 0, "A course cannot disclose locked Superior");
        rightClick(chart, null);
        click(chart, nodes.get(0), "isRMBDownEvent");
        click(chart, nodes.get(1), "isRMBUpEvent");
        f.playerLocation = f.systems.get(0);
        rightClick(chart, nodes.get(0));
        check(f.courses.isEmpty() && f.dismissed == 0, "empty space, drag and current system preserve course");
        chart.processInput(List.of(mock(InputEventAPI.class,(n,a) -> switch(n) {
            case "getX" -> 800;
            case "getY" -> 520;
            case "isMouseEvent","isMouseScrollEvent" -> true;
            case "getEventValue" -> 1;
            default -> null;
        })));
        near(number(chart, "zoom"), 1.25f, "zoom before routing");
        rightClick(chart, nodes.get(1));
        check(f.courses.equals(List.of(f.systems.get(1).getHyperspaceAnchor())) && f.dismissed == 0,
                "right click plots to the anchor once and keeps the chart open");
        checkLeg(f, chart, nodes.get(1));
        rightClick(chart, nodes.get(4));
        check(f.destination == f.systems.get(4).getHyperspaceAnchor(), "Retarget in place");
        checkLeg(f, chart, nodes.get(4));

        f.playerLocation = f.hyperspace;
        f.completed = true;
        chart = routingChart(f);
        Object marker = list(chart, "nodes").get(6);
        rightClick(chart, marker);
        check(f.courses.size() == 2 && f.dismissed == 0 && !f.accessSeen
                && arrows(f, chart).rendered == 0, "reveal blocks routing");
        click(chart, marker, "isLMBDownEvent");
        check(f.accessSeen, "finish the first reveal");
        rightClick(chart, marker);
        check(f.courses.get(2) == outer.getHyperspaceAnchor() && f.dismissed == 0,
                "starless Superior routes after access is granted");
        checkLeg(f, chart, marker);

        PlanetSpecAPI spec = mock(PlanetSpecAPI.class, (n,a) -> n.equals("getIconTexture") ? "planet" : null);
        PlanetAPI planet = mock(PlanetAPI.class,(n,a) -> switch (n) {
            case "getName" -> "Superior II";
            case "getLocation" -> new Vector2f(4000f, 0f);
            case "getContainingLocation" -> outer;
            case "getSpec" -> spec;
            case "getRadius" -> 180f;
            default -> null;
        });
        f.planets.add(planet);
        JumpPointAPI entry = mock(JumpPointAPI.class, (n,a) -> switch (n) {
            case "getName" -> "Entry";
            case "getLocation" -> new Vector2f(-4000f, 0f);
            default -> null;
        });
        f.jumps.add(entry);
        chart = routingChart(f);
        checkLeg(f, chart, list(chart,"nodes").get(6));
        click(chart, list(chart,"nodes").get(6), "isLMBDownEvent");
        chart.advance(.01f);
        check((boolean)field(chart, "systemView") && field(chart, "selected") == outer
                && f.courses.size() == 3 && f.dismissed == 0, "left click only opens the system");
        rightClick(chart, list(chart,"nodes").get(0));
        check(f.courses.size() == 4 && f.courses.get(3) == planet && f.dismissed == 0 && f.canceled == 0,
                "planet is the actual endpoint after a tab rebuild");
        check(arrows(f, chart).rendered == 1, "Mark a remote planet until an entry jump is known");
        f.step = mock(JumpPointAPI.class, (n,a) -> n.equals("getDestinations")
                ? List.of(new JumpPointAPI.JumpDestination(entry, "Entry")) : null);
        SpriteRecord leg = arrows(f, chart);
        check(leg.rendered > 1, "Preview the final leg from the game's entry jump");
        near(leg.angle, -90f, "Fly east from entry to planet");
        chart.buttonPressed("Sector");
        chart.advance(.01f);
        check(arrows(f, chart).rendered > 1, "Sector route to a planet survives tab switch");

        f.playerLocation = outer;
        f.playerPosition.set(0f, 3000f);
        f.step = planet;
        chart = routingChart(f);
        chart.buttonPressed("System");
        chart.advance(.01f);
        rightClick(chart, list(chart,"nodes").get(0));
        checkLeg(f, chart, list(chart,"nodes").get(0));
        f.step = entry;
        f.destination = f.systems.get(0).getHyperspaceAnchor();
        check(arrows(f, chart).rendered > 1, "Show local departure jump on an intersystem route");
        f.destination = null;
        check(arrows(f, chart).rendered == 0, "Clearing the native course clears arrows");
    }

    public static void main(String[] args) throws Exception {
        SettingsAPI previousSettings = Global.getSettings();
        SectorAPI previousSector = Global.getSector();
        try {
            Fixture fixture = new Fixture();
            checkGeometry(fixture);
            checkIcons(fixture);
            checkDialog(fixture);
            checkMissing(fixture);
            checkRouting();
            checkTroyRouting();
            checkCalvary();
            checkArm();
            checkClouds();
            checkControls();
            checkNativeMapDetails();
            checkAccessReveal();
            checkSuperiorTitle();
            checkAdvisory();
            checkLocalTerrainAndStarscape();
        } finally {
            Global.setSettings(previousSettings);
            Global.setSector(previousSector);
        }
        System.out.println("Orion Knot chart regression passed: live system geometry, fleet marker, "
                + "native icons/colors, arm shape, jumps, tile migration, Abyss labels, missing systems, "
                + "tabs, filters, native tooltips, survey markers, grid weights, jump visibility, "
                + "system terrain, primary stars, Starscape, zoom, right-click courses, and post-debrief expansion.");
    }
}
