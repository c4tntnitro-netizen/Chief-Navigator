package chiefnavigator.quest;

import chiefnavigator.campaign.OrionArm;
import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.BaseCustomUIPanelPlugin;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.CampaignTerrainAPI;
import com.fs.starfarer.api.campaign.CampaignTerrainPlugin;
import com.fs.starfarer.api.campaign.JumpPointAPI;
import com.fs.starfarer.api.campaign.PlanetAPI;
import com.fs.starfarer.api.campaign.PlanetSpecAPI;
import com.fs.starfarer.api.campaign.SectorEntityToken;
import com.fs.starfarer.api.campaign.StarSystemAPI;
import com.fs.starfarer.api.campaign.econ.MarketAPI;
import com.fs.starfarer.api.graphics.SpriteAPI;
import com.fs.starfarer.api.impl.campaign.ids.Tags;
import com.fs.starfarer.api.impl.campaign.procgen.StarSystemGenerator;
import com.fs.starfarer.api.impl.campaign.terrain.HyperspaceTerrainPlugin;
import com.fs.starfarer.api.impl.campaign.terrain.NebulaTerrainPlugin;
import com.fs.starfarer.api.input.InputEventAPI;
import com.fs.starfarer.api.ui.Alignment;
import com.fs.starfarer.api.ui.ButtonAPI;
import com.fs.starfarer.api.ui.CustomPanelAPI;
import com.fs.starfarer.api.ui.CutStyle;
import com.fs.starfarer.api.ui.LabelAPI;
import com.fs.starfarer.api.ui.PositionAPI;
import com.fs.starfarer.api.ui.TooltipMakerAPI;
import com.fs.starfarer.api.util.Misc;
import java.awt.Color;
import java.nio.IntBuffer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.function.Consumer;
import org.lwjgl.BufferUtils;
import org.lwjgl.input.Keyboard;
import org.lwjgl.opengl.GL11;
import org.lwjgl.util.vector.Vector2f;

/**
 * Bounds-independent chart of the Orion Knot. This deliberately does not use
 * createSectorMap(), whose vanilla viewport clamps remote hyperspace regions.
 */
final class OrionKnotChartPanelPlugin extends BaseCustomUIPanelPlugin {
    private static final String STAR_ICON = "graphics/warroom/icon_star.png";
    private static final String STARLESS_ICON =
            "graphics/starscape/nebula_center.png";
    private static final float PLOT_SIDE = 5f;
    private static final float PLOT_BOTTOM = 32f;
    private static final float PLOT_TOP = 23f;
    private static final float GRID_UNITS = 2000f;
    private static final String MAP_FONT = "graphics/fonts/victor10.fnt";
    private static final float OVERVIEW_RADIUS = 10000f;
    private static final String[] SYSTEM_IDS = {
        OdysseyExpanseSystem.SYSTEM_ID,
        OdysseyExpanseSystem.MESSINA_ID,
        OdysseyExpanseSystem.SILENT_WAKE_ID,
        OdysseyExpanseSystem.ASHEN_VERGE_ID,
        OdysseyExpanseSystem.LAST_LIGHT_ID,
        OdysseyExpanseSystem.DEVOURED_REACH_ID,
        OdysseyExpanseSystem.PAGASAE_ID
    };
    private static final Color[] SYSTEM_COLORS = {
        new Color(245, 208, 105),
        new Color(178, 64, 86),
        new Color(175, 220, 235),
        new Color(235, 153, 82),
        new Color(190, 205, 235),
        new Color(159, 119, 190),
        new Color(255, 237, 110)
    };
    private static final float SIDE_PAD = 105f;
    private static final float TOP_PAD = 96f;
    private static final float BOTTOM_PAD = 104f;
    private static final float LABEL_WIDTH = 190f;
    private static final float LABEL_HEIGHT = 14f;
    private static final float NODE_RADIUS = 9f;

    private final float width;
    private final float height;
    private final List<Node> nodes = new ArrayList<Node>();
    private final List<StarscapeNebula> nebulae = new ArrayList<>();
    private RegularSpace regularSpace;
    private Vector2f knotCenter;
    private final RegionLabel northwest = new RegionLabel("Persean-Orion Abyss", -12400f, 8600f);
    private final RegionLabel southeast = new RegionLabel("Orion-Sagittarius Abyss", 14500f, -12100f);
    private final RegionLabel orion = new RegionLabel(OrionFrontier.REGION_NAME, 0f, 0f);
    private final SpriteAPI starLight;
    private final SpriteAPI courseArrow;
    private float courseTime;
    private final Color neutral;
    private final boolean gridEnabled;
    private final List<CampaignTerrainPlugin> systemTerrain = new ArrayList<>();
    private final IntBuffer scissor = BufferUtils.createIntBuffer(16);
    private PositionAPI position;
    private float worldMinX;
    private float worldMinY;
    private float chartOriginX;
    private float chartOriginY;
    private float worldScale = 1f;
    private Float playerX;
    private Float playerY;

    OrionKnotChartPanelPlugin(float width, float height) {
        this.width = width;
        this.height = height;
        this.starLight = Global.getSettings().getSprite("systemMap", "map_star");
        courseArrow = Global.getSettings().getSprite("graphics/warroom/ship_arrow.png");
        neutral = Global.getSettings().getBoolean("colorblindMode")
                ? new Color(155, 155, 155) : Global.getSettings().getColor("textNeutralColor");
        gridEnabled = Global.getSettings().getBoolean("enableCampaignMapGridLines");
    }

    static final String WIDER_KNOT = "chief_navigator_wider_orion_knot";
    private static final String[] FILTERS = {
        "Starscape", "Fuel range", "Exploration", "Names", "Constellations"
    };
    private final boolean[] enabled = {false, false, false, true, true};
    private final ButtonAPI[] filters = new ButtonAPI[FILTERS.length];
    private CustomPanelAPI panel;
    private StarSystemAPI selected;
    private Node coursePress;
    private boolean systemView, rebuild, dragging;
    private float panX, panY, zoom = 1f, grabX, grabY;
    private float gridX, gridY;
    private int hover = -1;
    private PositionAPI tooltipAnchor;
    static final String ACCESS_SEEN = "$chief_navigator_superior_chart_revealed_v1";
    private static final Color ACCESS_COLOR = new Color(141, 239, 255);
    private boolean superiorUnlocked, revealing, replayRequested;
    private NavigationAdvisory advisory;
    private LabelAPI location, rangeLabel;

    void init(CustomPanelAPI panel) {
        boolean opening = this.panel == null;
        this.panel = panel;
        coursePress = null;
        loadNodes();
        // Outer systems are loaded only after Menelaus's final debrief. Build
        // the full layout now so revealing stars never shifts the core systems.
        if ((opening || replayRequested) && nodes.stream().anyMatch(n -> n.outer) && showAdvisory()) {
            // Start at the southeast edge of Superior. Use world coordinates so
            // aspect ratio and zoom never change the order or the sound cues.
            List<Node> outer = nodes.stream().filter(n -> n.outer)
                    .sorted(Comparator.comparingDouble((Node n) -> n.worldY - n.worldX)
                            .thenComparing(n -> n.id)).toList();
            for (int i = 0; i < outer.size(); i++) outer.get(i).revealIndex = i;
            advisory = new NavigationAdvisory(panel, outer.size());
            revealing = true;
        }
        replayRequested = false;
        buildLabels(panel);
    }

    private boolean showAdvisory() {
        return replayRequested || !Global.getSector().getMemoryWithoutUpdate().getBoolean(ACCESS_SEEN);
    }

    private void loadNodes() {
        nodes.clear();
        nebulae.clear();
        regularSpace = null;
        knotCenter = null;
        systemTerrain.clear();
        if (systemView) {
            // Generated nebulae retain a map primary outside getPlanets().
            // Binaries can also have a separate, non-stellar orbit center.
            PlanetAPI primary = selected.getStar();
            if (primary == null && selected.getCenter() instanceof PlanetAPI center && center.isStar()) {
                primary = center;
            }
            addBody(primary, true);
            addBody(selected.getSecondary(), true);
            addBody(selected.getTertiary(), true);
            for (PlanetAPI body : selected.getPlanets()) {
                if (body.isDiscoverable() && !body.isVisibleToPlayerFleet()) continue;
                addBody(body, body.isStar());
            }
            for (SectorEntityToken token : selected.getJumpPoints()) {
                if (!(token instanceof JumpPointAPI jump) || jump.isExpired()) continue;
                // isVisibleToPlayerFleet() alone would hide even public jumps in remote systems.
                if ((jump.hasSensorProfile() || jump.isDiscoverable()) && (!jump.isVisibleToPlayerFleet()
                        || jump.getVisibilityLevelToPlayerFleet() == SectorEntityToken.VisibilityLevel.SENSOR_CONTACT)) continue;
                String key = jump.isWormhole() ? "icon_wormhole"
                        : jump.isGasGiantAnchor() ? "icon_gas_giant_well"
                        : jump.isStarAnchor() ? "icon_black_hole_well" : "icon_jump_point";
                Vector2f point = jump.getLocation();
                Node node = new Node(jump.getId(), jump.getName() == null ? "Jump Point" : jump.getName(),
                        false, point.x, point.y, Color.MAGENTA, Color.MAGENTA,
                        Global.getSettings().getSprite("systemMap", key));
                node.jump = jump;
                node.system = selected;
                nodes.add(node);
            }
            for (CampaignTerrainAPI terrain : selected.getTerrainCopy()) {
                CampaignTerrainPlugin plugin = terrain.getPlugin();
                if (plugin == null || !plugin.hasMapIcon()) continue;
                if (terrain.isDiscoverable() && !terrain.isVisibleToPlayerFleet()) continue;
                systemTerrain.add(plugin);
            }
        } else {
            // Read a fresh snapshot on opening. The campaign population cache can
            // outlive a removed system. Never generate or repair systems from UI.
            StarSystemAPI[] core = new StarSystemAPI[SYSTEM_IDS.length];
            List<StarSystemAPI> outer = new ArrayList<>();
            superiorUnlocked = OrionKnotMapDialog.isSuperiorUnlocked();
            for (StarSystemAPI system : Global.getSector().getStarSystems()) {
                String id = system.getOptionalUniqueId();
                if (id == null) continue;
                if (OdysseyExpanseSystem.isInside(system)) {
                    for (int i = 0; i < SYSTEM_IDS.length; i++) {
                        if (SYSTEM_IDS[i].equals(id)) core[i] = system;
                    }
                } else if (superiorUnlocked && system.getTags().contains(WIDER_KNOT)) {
                    outer.add(system);
                }
            }
            for (int i = 0; i < core.length; i++) if (core[i] != null) addSystem(core[i], i);
            for (StarSystemAPI system : outer) addSystem(system, -1);
            if (!nodes.isEmpty()) {
                knotCenter = OdysseyExpanseSystem.getOdysseyHoleCenter();
                if (starscape()) loadStarscapeNebulae();
            }
            if (selected == null && !nodes.isEmpty()) selected = nodes.get(0).system;
        }
        layoutNodes();
        if (knotCenter != null) {
            HyperspaceTerrainPlugin terrain = Misc.getHyperspaceTerrainPlugin();
            if (terrain != null) {
                regularSpace = new RegularSpace(terrain, knotCenter.x, knotCenter.y);
            }
        }
        locatePlayer();
    }

    private void addBody(PlanetAPI body, boolean stellar) {
        if (body == null) return;
        for (Node node : nodes) if (node.body == body) return;
        Vector2f point = body.getLocation();
        String name = body.getName();
        if (stellar && body.getSpec() != null && body.getSpec().isNebulaCenter()) {
            if (selected.getCenter() != null) point = selected.getCenter().getLocation();
            name = selected.getName();
        }
        addNode(selected, body, body.getId(), cleanSystemName(name), point, -1, stellar);
    }

    private void addSystem(StarSystemAPI system, int index) {
        addNode(system, system.getStar(), system.getOptionalUniqueId(), cleanSystemName(system.getName()),
                system.getLocation(), index, true);
        CampaignFleetAPI fleet = Global.getSector().getPlayerFleet();
        if (selected == null && fleet != null && system == fleet.getContainingLocation()) {
            selected = system;
        }
    }

    private void addNode(StarSystemAPI system, PlanetAPI body, String id, String name,
                         Vector2f point, int index, boolean stellar) {
        PlanetSpecAPI spec = body == null ? null : body.getSpec();
        String path = spec == null ? STARLESS_ICON : spec.getIconTexture();
        if (path == null || path.isEmpty()) path = STAR_ICON;
        Color fallback = index < 0 ? Color.LIGHT_GRAY : SYSTEM_COLORS[index];
        Color tint = spec == null || spec.getIconColor() == null ? fallback : spec.getIconColor();
        Node node = new Node(id, name, stellar, point.x, point.y, fallback, tint,
                Global.getSettings().getSprite(path));
        node.system = system;
        node.outer = !systemView && index < 0;
        node.body = body;
        if (starscape()) {
            String override = spec == null ? STARLESS_ICON : spec.getStarscapeIcon();
            node.starscape = override == null || override.isBlank()
                    ? Global.getSettings().getSprite("systemMap", "map_star")
                    : Global.getSettings().getSprite(override);
        }
        nodes.add(node);
    }

    private boolean starscape() {
        return !systemView && enabled[0];
    }

    private void loadStarscapeNebulae() {
        // Match vanilla's campaign ordering even when most systems aren't plotted.
        // Each qualifying system consumes one seed, without touching the campaign RNG.
        IdentityHashMap<StarSystemAPI, Node> plotted = new IdentityHashMap<>();
        for (Node node : nodes) plotted.put(node.system, node);
        String seed = Global.getSector().getSeedString();
        long value = 0L;
        if (seed != null && seed.length() > 3) {
            try {
                value = Long.parseLong(seed.substring(3));
            } catch (NumberFormatException ex) {
                value = seed.hashCode();
            }
        }
        Random sequence = value == 0L ? new Random(0L) : Misc.getRandom(value, 10);
        for (StarSystemAPI system : Global.getSector().getStarSystems()) {
            if (!Boolean.TRUE.equals(system.hasSystemwideNebula()) || system.getAge() == null) continue;
            long cellSeed = sequence.nextLong();
            Node node = plotted.get(system);
            if (node == null) continue;
            addNebula(node, cellSeed);
        }
        for (Node node : nodes) {
            if (Boolean.TRUE.equals(node.system.hasSystemwideNebula()) && node.system.getAge() != null) continue;
            if (OdysseyExpanseSystem.SILENT_WAKE_ID.equals(node.id)) {
                addNebula(node, value ^ node.id.hashCode());
            }
        }
    }

    private void addNebula(Node node, long seed) {
        SpriteAPI atlas = null;
        if (OdysseyExpanseSystem.SILENT_WAKE_ID.equals(node.id)) {
            atlas = Global.getSettings().getSprite("chief_navigator_terrain", "sanzu_combat_nebula");
        } else {
            // Respect authored palettes such as Lacedaemon's red clouds.
            for (CampaignTerrainAPI terrain : node.system.getTerrainCopy()) {
                if (terrain.isDiscoverable() && !terrain.isVisibleToPlayerFleet()) continue;
                if (terrain.getPlugin() instanceof NebulaTerrainPlugin nebula && nebula.getParams() != null) {
                    var params = nebula.getParams();
                    if (params.tW == 4 && params.tH == 4 && "terrain".equals(params.cat)) {
                        atlas = Global.getSettings().getSprite(params.cat, params.key);
                        break;
                    }
                }
            }
        }
        if (atlas == null) {
            String key = StarSystemGenerator.nebulaTypes.get(node.system.getAge());
            if (key == null) return;
            atlas = Global.getSettings().getSprite("terrain", key);
        }
        nebulae.add(new StarscapeNebula(node, atlas, seed));
    }

    private void layoutNodes() {
        if (!systemView && nodes.isEmpty()) return;
        float minX = Float.MAX_VALUE;
        float maxX = -Float.MAX_VALUE;
        float minY = Float.MAX_VALUE;
        float maxY = -Float.MAX_VALUE;
        for (Node node : nodes) {
            minX = Math.min(minX, node.worldX);
            maxX = Math.max(maxX, node.worldX);
            minY = Math.min(minY, node.worldY);
            maxY = Math.max(maxY, node.worldY);
        }
        if (!systemView && nodes.size() > 1) {
            // Keep the initial scale of the seven systems. Zoom out for the rest of the arm.
            minX = Math.min(minX, knotCenter.x - OVERVIEW_RADIUS);
            maxX = Math.max(maxX, knotCenter.x + OVERVIEW_RADIUS);
            minY = Math.min(minY, knotCenter.y - OVERVIEW_RADIUS);
            maxY = Math.max(maxY, knotCenter.y + OVERVIEW_RADIUS);
        }
        if (systemView) {
            SectorEntityToken center = selected.getCenter();
            float cx = center == null ? 0f : center.getLocation().x;
            float cy = center == null ? 0f : center.getLocation().y;
            Float w = selected.getMapGridWidthOverride(), h = selected.getMapGridHeightOverride();
            float rx = Math.max(w == null ? 6000f : w * 0.5f, Math.max(cx - minX, maxX - cx));
            float ry = Math.max(h == null ? 6000f : h * 0.5f, Math.max(cy - minY, maxY - cy));
            minX = cx - rx;
            maxX = cx + rx;
            minY = cy - ry;
            maxY = cy + ry;
        }
        float worldWidth = Math.max(1f, maxX - minX);
        float worldHeight = Math.max(1f, maxY - minY);
        float plotWidth = Math.max(1f, width - SIDE_PAD * 2f);
        float plotHeight = Math.max(1f, height - TOP_PAD - BOTTOM_PAD);
        worldScale = Math.min(plotWidth / worldWidth,
                plotHeight / worldHeight);
        if (worldWidth <= 1f && worldHeight <= 1f) worldScale = 0.04f;
        worldScale *= zoom;
        worldMinX = minX;
        worldMinY = minY;
        float usedWidth = (maxX - minX) * worldScale;
        float usedHeight = (maxY - minY) * worldScale;
        chartOriginX = (width - usedWidth) * 0.5f + panX;
        chartOriginY = BOTTOM_PAD + (plotHeight - usedHeight) * 0.5f + panY;
        gridX = chartOriginX + usedWidth * 0.5f;
        gridY = chartOriginY + usedHeight * 0.5f;
        for (Node node : nodes) {
            node.x = chartX(node.worldX);
            node.y = chartY(node.worldY);
            node.size = glyphSize(node);
        }
    }

    private float chartX(float worldX) {
        return chartOriginX + (worldX - worldMinX) * worldScale;
    }

    private float chartY(float worldY) {
        return chartOriginY + (worldY - worldMinY) * worldScale;
    }

    private void locatePlayer() {
        playerX = null;
        playerY = null;
        if ((!systemView && nodes.isEmpty()) || Global.getSector() == null) return;
        CampaignFleetAPI fleet = Global.getSector().getPlayerFleet();
        if (fleet == null) return;

        if (systemView) {
            if (fleet.getContainingLocation() == selected) {
                playerX = chartX(fleet.getLocation().x);
                playerY = chartY(fleet.getLocation().y);
            }
            return;
        }
        Vector2f location = null;
        if (fleet.getContainingLocation() instanceof StarSystemAPI) {
            String systemId = ((StarSystemAPI) fleet.getContainingLocation())
                    .getOptionalUniqueId();
            for (Node node : nodes) {
                if (node.id.equals(systemId)) {
                    playerX = node.x;
                    playerY = node.y;
                    return;
                }
            }
        } else if (fleet.getContainingLocation()
                == Global.getSector().getHyperspace()) {
            location = fleet.getLocation();
        }
        if (location == null) return;

        float minWorldX = Float.MAX_VALUE;
        float maxWorldX = -Float.MAX_VALUE;
        float minWorldY = Float.MAX_VALUE;
        float maxWorldY = -Float.MAX_VALUE;
        for (Node node : nodes) {
            minWorldX = Math.min(minWorldX, node.worldX);
            maxWorldX = Math.max(maxWorldX, node.worldX);
            minWorldY = Math.min(minWorldY, node.worldY);
            maxWorldY = Math.max(maxWorldY, node.worldY);
        }
        float marginX = Math.max(1f, (maxWorldX - minWorldX) * 0.15f);
        float marginY = Math.max(1f, (maxWorldY - minWorldY) * 0.15f);
        boolean inArm = knotCenter != null && OrionArm.clearance(
                location.x - knotCenter.x, location.y - knotCenter.y) >= -OrionArm.OUTER - 2500f;
        if (!inArm && (location.x < minWorldX - marginX
                || location.x > maxWorldX + marginX
                || location.y < minWorldY - marginY
                || location.y > maxWorldY + marginY)) {
            return;
        }
        playerX = chartX(location.x);
        playerY = chartY(location.y);
    }

    private void buildLabels(CustomPanelAPI panel) {
        tab("Sector", Keyboard.KEY_Q, 4f, !systemView);
        tab("System", Keyboard.KEY_W, 135f, systemView);
        TooltipMakerAPI title = panel.createUIElement(320f, 20f, false);
        title.setParaSmallOrbitron();
        LabelAPI heading = title.addPara(systemView ? cleanSystemName(selected.getName()) : "Hyperspace",
                Misc.getBasePlayerColor(), 0f);
        heading.setAlignment(Alignment.MID);
        panel.addUIElement(title).inTMid(1f);

        TooltipMakerAPI range = panel.createUIElement(210f, 20f, false);
        range.setParaSmallOrbitron();
        rangeLabel = range.addPara("Fuel range", Misc.getHighlightColor(), 0f);
        rangeLabel.setAlignment(Alignment.RMID);
        panel.addUIElement(range).inTR(6f, 1f);

        float cell = Math.min(123f, (width - 8f) / FILTERS.length);
        for (int i = 0; i < FILTERS.length; i++) {
            TooltipMakerAPI strip = panel.createUIElement(cell, 26f, false);
            if (cell < 116f || i == 4) strip.setAreaCheckboxFont(MAP_FONT);
            ButtonAPI button = strip.addAreaCheckbox(FILTERS[i], FILTERS[i], Misc.getBasePlayerColor(),
                    Misc.getDarkPlayerColor(), Misc.getBrightPlayerColor(), cell - 3f, 25f, 0f);
            button.setShortcut(Keyboard.KEY_1 + i, true);
            boolean available = !systemView || (i != 1 && i != 4);
            button.setChecked(available && (i != 0 || !systemView) && enabled[i]);
            button.setEnabled(available);
            if (available) {
                int filter = i;
                strip.addTooltipTo(new ChartTip(tip -> describeFilter(tip, filter)), button,
                        TooltipMakerAPI.TooltipLocation.ABOVE, false);
            }
            filters[i] = button;
            panel.addUIElement(strip).inBL(4f + cell * i, 2f);
        }
        float space = width - cell * FILTERS.length - 16f;
        TooltipMakerAPI status = panel.createUIElement(Math.max(space, 300f), 20f, false);
        status.setParaSmallOrbitron();
        location = status.addPara(" ", Misc.getBasePlayerColor(), 0f);
        location.setAlignment(Alignment.RMID);
        panel.addUIElement(status).inBR(8f, space >= 300f ? 4f : 30f);

        if (!systemView) {
            northwest.create(panel);
            southeast.create(panel);
            orion.create(panel);
        }
        for (Node node : nodes) {
            TooltipMakerAPI t = panel.createUIElement(LABEL_WIDTH, LABEL_HEIGHT, false);
            t.setParaFont(MAP_FONT);
            node.label = t.addPara(node.name, 0f);
            node.label.setAlignment(Alignment.MID);
            Color labelColor = CalvaryDiscovery.ID.equals(node.id) ? ACCESS_COLOR : neutral;
            if (systemView && node.body != null && node.body.getFaction() != null
                    && !node.body.getFaction().isNeutralFaction()) {
                labelColor = node.body.getFaction().getBaseUIColor();
            }
            node.label.setColor(labelColor);
            node.labelPosition = panel.addUIElement(t);
        }
        // Let the game's tooltip manager handle delay, border, and screen edges.
        // Only the nearest marker gets a target, even in a tightly packed system.
        CustomPanelAPI target = panel.createCustomPanel(1f, 1f, null);
        tooltipAnchor = panel.addComponent(target).inBL(-width, -height);
        title.addTooltipTo(new ChartTip(tip -> {
            if (hover >= 0 && hover < nodes.size()) describe(tip, nodes.get(hover));
        }), target, TooltipMakerAPI.TooltipLocation.ABOVE, true);
        refreshLabels();
    }

    private record ChartTip(Consumer<TooltipMakerAPI> content) implements TooltipMakerAPI.TooltipCreator {
        @Override public boolean isTooltipExpandable(Object param) { return false; }
        @Override public float getTooltipWidth(Object param) { return 300f; }
        @Override public void createTooltip(TooltipMakerAPI tip, boolean expanded, Object param) {
            content.accept(tip);
        }
    }

    private void describeFilter(TooltipMakerAPI tip, int filter) {
        switch (filter) {
            case 0 -> tip.addPara("Show the stars and nebulae of the Orion Knot in normal space.", 0f);
            case 1 -> tip.addPara("The outer circle shows how far your fuel will take you. "
                    + "The inner circle leaves enough fuel for the return trip.", 0f);
            case 2 -> {
                tip.addPara(systemView ? "Planet surveys" : "System exploration", neutral, 0f);
                for (MarketAPI.SurveyLevel level : MarketAPI.SurveyLevel.values()) {
                    if (systemView && level == MarketAPI.SurveyLevel.NONE) continue;
                    String meaning = switch (level) {
                        case NONE -> "Unvisited system";
                        case SEEN -> systemView ? "Unsurveyed" : "Some planets unsurveyed";
                        case PRELIMINARY -> "Preliminary survey completed";
                        case FULL -> systemView ? "Fully surveyed" : "All planets surveyed";
                    };
                    tip.addPara(Misc.getSurveyLevelString(level, true) + "  " + meaning, 3f);
                }
            }
            case 3 -> tip.addPara(systemView ? "Show star and planet names." : "Show system names.", 0f);
            case 4 -> tip.addPara("Show the names of regions and the surrounding Abyss.", 0f);
        }
    }

    private void describe(TooltipMakerAPI tip, Node node) {
        String type = node.body == null ? null : node.body.getTypeNameWithWorld();
        String title = type == null || type.isBlank() ? node.name : node.name + ", " + type.toLowerCase(Locale.ROOT);
        tip.addPara(title, Misc.getTextColor(), 0f);
        if (node.jump != null) return;
        if (!systemView) {
            if (!node.system.isEnteredByPlayer()) {
                tip.addPara("System unexplored", 3f);
                return;
            }
            int surveyed = 0, total = 0;
            for (PlanetAPI planet : node.system.getPlanets()) {
                if (planet.isStar() || planet.getMarket() == null
                        || planet.isDiscoverable() && !planet.isVisibleToPlayerFleet()) continue;
                total++;
                if (planet.getMarket().getSurveyLevel() == MarketAPI.SurveyLevel.FULL) surveyed++;
            }
            if (total > 0) tip.addPara(surveyed + " of " + total + (total == 1 ? " planet surveyed" : " planets surveyed"), 3f);
        } else if (!node.stellar && node.body.getMarket() != null) {
            MarketAPI market = node.body.getMarket();
            if (!market.isPlanetConditionMarketOnly() && market.getFaction() != null
                    && !market.getFaction().isNeutralFaction()) {
                tip.addPara(market.getFaction().getDisplayName(), market.getFaction().getBaseUIColor(), 3f);
            } else if (market.getSurveyLevel() != null) {
                tip.addPara(switch (market.getSurveyLevel()) {
                    case FULL -> "Fully surveyed";
                    case PRELIMINARY -> "Preliminary survey completed";
                    default -> "Unsurveyed";
                }, 3f);
            }
        }
    }

    private void tab(String name, int key, float x, boolean current) {
        TooltipMakerAPI t = panel.createUIElement(131f, 21f, false);
        ButtonAPI b = t.addButton(name, name, Misc.getBasePlayerColor(),
                current ? Misc.getDarkPlayerColor() : new Color(35, 34, 30),
                Alignment.MID, CutStyle.TOP, 131f, 20f, 0f);
        b.setShortcut(key, true);
        b.setEnabled(!"System".equals(name) || selected != null);
        if (current) b.highlight();
        panel.addUIElement(t).inTL(x, 0f);
    }

    private float rangeLY;

    private void refreshLabels() {
        rangeLabel.setOpacity(!systemView && enabled[1] ? 1f : 0f);
        if (!systemView && enabled[1]) {
            CampaignFleetAPI fleet = Global.getSector().getPlayerFleet();
            float cost = fleet.getLogistics().getFuelCostPerLightYear();
            rangeLY = cost > 0f ? fleet.getCargo().getFuel() / cost : 0f;
            rangeLabel.setText(cost > 0f ? String.format(java.util.Locale.ROOT,
                    "Fuel range: %.1f ly", rangeLY) : "Unlimited fuel range");
        }
        for (Node node : nodes) {
            String text = enabled[3] && node.jump == null ? node.name : "";
            if (enabled[2] && node.jump == null && (!systemView || !node.stellar)) {
                MarketAPI.SurveyLevel level = !systemView ? Misc.getMinSystemSurveyLevel(node.system)
                        : node.body.getMarket() == null ? null : node.body.getMarket().getSurveyLevel();
                if (level != null) text = (text + " " + Misc.getSurveyLevelString(level, true)).trim();
            }
            node.label.setText(text.isEmpty() ? " " : text);
            node.textWidth = node.label.computeTextWidth(text);
            node.showName = !text.isEmpty();
        }
        placeLabels();
    }

    private void placeLabels() {
        if (!systemView) {
            northwest.place();
            southeast.place();
        }
        for (int i = 0; i < nodes.size(); i++) {
            Node node = nodes.get(i);
            float half = node.textWidth * 0.5f;
            float x = Math.max(PLOT_SIDE + half, Math.min(width - PLOT_SIDE - half, node.x));
            float offset = node.size * 0.5f + 3f;
            if (playerX != null && Math.abs(playerX - node.x) < 20f
                    && Math.abs(playerY - node.y) < 20f) offset = Math.max(26f, offset);
            node.shown = false;
            if (node.showName && visible(node.x, node.y)) {
                // Prefer the space above the glyph. Crowded moons still have a tooltip.
                for (int attempt = 0; attempt < 2; attempt++) {
                    float y = height - node.y + (attempt == 0 ? -offset - LABEL_HEIGHT : offset);
                    if (y < PLOT_TOP || y + LABEL_HEIGHT > height - PLOT_BOTTOM) continue;
                    if (!labelFits(i, x, y, half)) continue;
                    node.labelX = x;
                    node.labelY = y;
                    node.labelPosition.inTL(Math.round(x - LABEL_WIDTH * 0.5f), Math.round(y));
                    node.shown = true;
                    break;
                }
            }
            node.label.setOpacity(node.shown ? visibility(node) : 0f);
        }
        if (!systemView) orion.placeSuperior();
    }

    private boolean labelFits(int index, float x, float y, float half) {
        for (int j = 0; j < nodes.size(); j++) {
            if (j == index) continue;
            Node other = nodes.get(j);
            if (j < index && other.shown && Math.abs(other.labelY - y) < LABEL_HEIGHT
                    && Math.abs(other.labelX - x) < half + other.textWidth * 0.5f + 6f) return false;
            float radius = other.size * 0.5f + 2f;
            if (Math.abs(other.x - x) < half + radius
                    && Math.abs(height - other.y - y - LABEL_HEIGHT * 0.5f) < LABEL_HEIGHT * 0.5f + radius) return false;
        }
        return true;
    }

    private boolean visible(float x, float y) {
        return x >= PLOT_SIDE && x <= width - PLOT_SIDE && y >= PLOT_BOTTOM && y <= height - PLOT_TOP;
    }

    @Override public void buttonPressed(Object id) {
        if (revealing) finishReveal();
        if ("System".equals(id) || "Sector".equals(id)) {
            boolean next = "System".equals(id);
            if (next == systemView || next && selected == null) return;
            changeView(next);
        } else {
            for (int i = 0; i < FILTERS.length; i++) {
                if (!FILTERS[i].equals(id)) continue;
                enabled[i] = filters[i].isChecked();
                if (i == 0) {
                    // Starscape is a sector view. From System, open it directly.
                    if (systemView) {
                        enabled[0] = true;
                        changeView(false);
                    } else {
                        rebuild = true;
                    }
                } else {
                    refreshLabels();
                }
                return;
            }
        }
    }

    private void changeView(boolean local) {
        systemView = local;
        zoom = 1f;
        panX = panY = 0f;
        rebuild = true;
    }

    @Override public void advance(float amount) {
        courseTime += amount;
        if (revealing) {
            if (advisory.advance(amount)) finishReveal();
            else {
                orion.updateOpacity();
                for (Node n : nodes) if (n.outer && n.shown) n.label.setOpacity(visibility(n));
            }
        }
        if (!rebuild) return;
        rebuild = false;
        dragging = false;
        hover = -1;
        panel.clearChildren();
        init(panel);
    }

    private static float fade(float t) {
        t = Math.max(0f, Math.min(1f, t));
        return t * t * (3f - 2f * t);
    }

    private float visibility(Node n) {
        if (!revealing || !n.outer) return 1f;
        return advisory.visibility(n.revealIndex);
    }

    void closeAdvisory() {
        if (advisory != null) advisory.stopAudio();
        revealing = false;
        advisory = null;
        replayRequested = false;
    }

    private void finishReveal() {
        closeAdvisory();
        placeLabels();
        Global.getSector().getMemoryWithoutUpdate().set(ACCESS_SEEN, true);
    }

    private void reposition() {
        float limitX = width * 0.5f * zoom - SIDE_PAD;
        float limitY = height * 0.5f * zoom - TOP_PAD;
        if (!systemView) {
            float reach = Math.min(width - 2f * SIDE_PAD, height - TOP_PAD - BOTTOM_PAD)
                    * zoom * OrionArm.EXTENT / (2f * OVERVIEW_RADIUS);
            limitX = Math.max(limitX, reach);
            limitY = Math.max(limitY, reach);
        }
        panX = Math.max(-limitX, Math.min(limitX, panX));
        panY = Math.max(-limitY, Math.min(limitY, panY));
        layoutNodes();
        locatePlayer();
        placeLabels();
    }

    private void updateHover(float x, float y, boolean moved) {
        int closest = -1;
        float best = Float.MAX_VALUE;
        float radius = 0f;
        if (!dragging && visible(x, y)) {
            for (int i = 0; i < nodes.size(); i++) {
                Node node = nodes.get(i);
                if (!visible(node.x, node.y)) continue;
                float hit = Math.max(21f, node.size * 0.5f + 5f);
                float d = (x - node.x) * (x - node.x) + (y - node.y) * (y - node.y);
                if (d < hit * hit && d < best) {
                    closest = i;
                    best = d;
                    radius = hit;
                }
            }
        }
        if (hover == closest && !moved) return;
        if (hover != closest) {
            hover = closest;
            location.setText(hover < 0 ? " " : nodes.get(hover).name);
        }
        if (hover < 0) {
            tooltipAnchor.setSize(1f, 1f).inBL(-width, -height);
        } else {
            Node node = nodes.get(hover);
            tooltipAnchor.setSize(radius * 2f, radius * 2f).inBL(node.x - radius, node.y - radius);
        }
    }

    private SectorEntityToken courseTarget(Node node) {
        if (systemView) {
            if (node.stellar || node.body == null || node.body.hasTag(Tags.NON_CLICKABLE)) return null;
            return node.body;
        }
        CampaignFleetAPI fleet = Global.getSector().getPlayerFleet();
        if (fleet == null || node.system == fleet.getContainingLocation()) return null;
        if (CalvaryDiscovery.ID.equals(node.id)) {
            return Global.getSector().getHyperspace().getEntityById(CalvaryDiscovery.ENTRANCE);
        }
        // Includes starless systems. The chart's drawn coordinates are not world coordinates.
        return node.system.getHyperspaceAnchor();
    }

    @Override public void processInput(List<InputEventAPI> events) {
        if (position == null || rebuild) return;
        for (InputEventAPI event : events) {
            if (event.isConsumed()) continue;
            if (superiorUnlocked && !systemView && !revealing && event.isKeyDownEvent()
                    && !event.isRepeat() && event.getEventValue() == Keyboard.KEY_R) {
                replayRequested = true;
                rebuild = true;
                event.consume();
                return;
            }
            if (!event.isMouseEvent()) continue;
            if (revealing) {
                if (event.isRMBDownEvent() || event.isRMBUpEvent()) event.consume();
                if (event.isMouseScrollEvent() || event.isLMBDownEvent()) {
                    finishReveal();
                    event.consume();
                    return;
                }
                continue;
            }
            float x = event.getX() - position.getX(), y = event.getY() - position.getY();
            if (event.isRMBDownEvent() || event.isLMBDownEvent() || event.isMouseScrollEvent()) coursePress = null;
            if (event.isLMBUpEvent()) dragging = false;
            if (!visible(x, y)) {
                if (hover >= 0) updateHover(x, y, false);
                continue;
            }
            if (event.isRMBDownEvent() || event.isRMBUpEvent()) {
                updateHover(x, y, false);
                Node hit = hover < 0 ? null : nodes.get(hover);
                event.consume();
                if (event.isRMBDownEvent()) {
                    coursePress = hit;
                } else {
                    Node pressed = coursePress;
                    coursePress = null;
                    if (hit == null || hit != pressed) continue;
                    SectorEntityToken target = courseTarget(hit);
                    if (target == null || target.isExpired()) continue;
                    Global.getSector().layInCourseFor(target);
                    courseTime = 0f;
                    return;
                }
            } else if (event.isMouseScrollEvent()) {
                float old = zoom;
                float minimum = systemView ? 1f : 0.35f;
                zoom = Math.max(minimum, Math.min(8f, zoom * (event.getEventValue() > 0 ? 1.25f : 0.8f)));
                panX += (x - gridX) * (1f - zoom / old);
                panY += (y - gridY) * (1f - zoom / old);
                if (zoom == minimum) panX = panY = 0f;
                reposition();
                updateHover(x, y, true);
                event.consume();
            } else if (event.isMouseMoveEvent() && dragging) {
                if (grabX == x && grabY == y) continue;
                panX += x - grabX;
                panY += y - grabY;
                grabX = x;
                grabY = y;
                reposition();
            } else if (event.isMouseMoveEvent() || event.isLMBDownEvent() || event.isLMBUpEvent()) {
                updateHover(x, y, false);
                if (event.isLMBDownEvent()) {
                    if (hover >= 0 && !systemView) {
                        selected = nodes.get(hover).system;
                        buttonPressed("System");
                    } else {
                        dragging = true;
                        updateHover(x, y, false);
                        grabX = x;
                        grabY = y;
                    }
                    event.consume();
                    if (rebuild) return;
                }
            }
        }
    }

    @Override
    public void positionChanged(PositionAPI position) {
        this.position = position;
    }

    @Override
    public void renderBelow(float alphaMult) {
        if (position == null || rebuild) return;
        float left = position.getX();
        float bottom = position.getY();
        float right = left + position.getWidth();
        float top = bottom + position.getHeight();
        float plotLeft = left + PLOT_SIDE;
        float plotRight = right - PLOT_SIDE;
        float plotBottom = bottom + PLOT_BOTTOM;
        float plotTop = top - PLOT_TOP;

        GL11.glPushAttrib(GL11.GL_ALL_ATTRIB_BITS);
        try {
            renderMap(alphaMult, left, bottom, right, top, plotLeft, plotRight, plotBottom, plotTop);
        } finally {
            GL11.glPopAttrib();
        }
    }

    private void renderMap(float alphaMult, float left, float bottom, float right, float top,
                           float plotLeft, float plotRight, float plotBottom, float plotTop) {
        GL11.glDisable(GL11.GL_TEXTURE_2D);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);

        color(Color.BLACK, alphaMult);
        quad(left, bottom, right, top);

        color(Misc.getDarkPlayerColor(), alphaMult);
        lineLoop(left + 3f, bottom + 30f, right - 3f, top - 21f);
        clipPlot(left, bottom);

        if (systemView) {
            renderTerrain(left, bottom, alphaMult, false);
            // Dense clouds can be the same color as the system primary.
            GL11.glDisable(GL11.GL_TEXTURE_2D);
            color(Color.BLACK, 0.36f * alphaMult);
            quad(left, bottom, right, top);
        } else {
            if (regularSpace != null) {
                regularSpace.draw(left, bottom, alphaMult * (starscape() ? 0.26f : 1f));
            }
            for (StarscapeNebula nebula : nebulae) {
                nebula.draw(left + nebula.node.x, bottom + nebula.node.y, starscapeScale(), alphaMult);
            }
            if (regularSpace != null) regularSpace.maskAbyss(left, bottom);
        }
        GL11.glDisable(GL11.GL_TEXTURE_2D);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);

        GL11.glDisable(GL11.GL_ALPHA_TEST);
        GL11.glShadeModel(GL11.GL_SMOOTH);
        if (gridEnabled) drawGrid(left, bottom, plotLeft, plotRight, plotBottom, plotTop, alphaMult);

        if (systemView) {
            for (Node n : nodes) {
                if (n.body == null || n.body.getOrbitFocus() == null || n.body.getCircularOrbitRadius() <= 0) continue;
                Vector2f focus = n.body.getOrbitFocus().getLocation();
                drawRing(left + chartX(focus.x), bottom + chartY(focus.y),
                        n.body.getCircularOrbitRadius() * worldScale, neutral, 0.15f * alphaMult);
            }
        } else if (enabled[1] && playerX != null) {
            if (rangeLY > 0f) {
                float range = rangeLY * Misc.getUnitsPerLightYear() * worldScale;
                drawRing(left + playerX, bottom + playerY, range, Misc.getHighlightColor(), 0.8f * alphaMult);
                drawRing(left + playerX, bottom + playerY, range * 0.5f, Misc.getHighlightColor(), 0.4f * alphaMult);
            }
        }
        GL11.glEnable(GL11.GL_TEXTURE_2D);
        drawCourse(left, bottom, alphaMult);
        for (Node node : nodes) {
            float shown = visibility(node);
            if (shown > 0 && visible(node.x, node.y)) {
                drawSystemGlyph(node, left + node.x, bottom + node.y, alphaMult * shown);
            }
        }
        if (systemView) renderTerrain(left, bottom, alphaMult, true);
        GL11.glDisable(GL11.GL_TEXTURE_2D);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glDisable(GL11.GL_ALPHA_TEST);
        GL11.glShadeModel(GL11.GL_SMOOTH);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        if (revealing) {
            for (Node n : nodes) {
                if (!n.outer) continue;
                float age = advisory.starAge(n.revealIndex);
                if (age < 0f || age >= 0.32f) continue;
                float t = age / 0.32f;
                drawRing(left + n.x, bottom + n.y, 9f + 17f * t, ACCESS_COLOR, alphaMult * (1f - t));
            }
        }
        if (!systemView && !revealing) {
            for (Node n : nodes) {
                if (CalvaryDiscovery.ID.equals(n.id) && !CalvaryDiscovery.visited(n.system)) {
                    drawRing(left + n.x, bottom + n.y, n.size * 0.5f + 5f, ACCESS_COLOR, alphaMult);
                }
            }
        }
        if (hover >= 0 && hover < nodes.size()) {
            Node n = nodes.get(hover);
            drawRing(left + n.x, bottom + n.y, Math.max(15f, n.size * 0.5f + 5f),
                    Misc.getBasePlayerColor(), alphaMult);
        }
        if (playerX != null && visible(playerX, playerY)) {
            float x = left + playerX, y = bottom + playerY;
            drawRing(x, y, 28f, FLEET_COLOR, 0.8f * alphaMult);
            drawCross(x, y, 24f, 1f, alphaMult);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE);
            drawCross(x, y, 16f, 2f, alphaMult);
        }
    }

    private Node localNode(SectorEntityToken token) {
        if (token == null) return null;
        for (Node node : nodes) {
            if (node.body == token || node.jump == token) return node;
        }
        return null;
    }

    // Read vanilla's route, including courses plotted before the chart opened.
    // Resolve endpoints through the chart so hidden systems and jumps stay hidden.
    private void drawCourse(float left, float bottom, float alpha) {
        var ui = Global.getSector().getCampaignUI();
        if (ui == null || revealing) return;
        SectorEntityToken target = ui.getUltimateCourseTarget();
        if (target == null || target.isExpired()) return;

        if (!systemView) {
            var location = target.getContainingLocation();
            for (Node node : nodes) {
                if (node.system != location && node.system.getHyperspaceAnchor() != target
                        && !(CalvaryDiscovery.ID.equals(node.id)
                        && CalvaryDiscovery.ENTRANCE.equals(target.getId()))) continue;
                if (playerX != null) {
                    drawCourseLeg(left, bottom, playerX, playerY, node, alpha);
                } else {
                    // A fleet outside the Knot can plot an inbound course from off the chart.
                    CampaignFleetAPI fleet = Global.getSector().getPlayerFleet();
                    Vector2f from = fleet == null ? null : fleet.getLocationInHyperspace();
                    if (from != null) drawCourseLeg(left, bottom, chartX(from.x), chartY(from.y), node, alpha);
                }
                return;
            }
            return;
        }

        SectorEntityToken step = ui.getCurrentCourseTarget();
        if (playerX != null) {
            Node to = localNode(target.getContainingLocation() == selected ? target : step);
            if (to != null) drawCourseLeg(left, bottom, playerX, playerY, to, alpha);
            return;
        }

        Node to = localNode(target);
        if (to == null) return;
        // When vanilla has selected an entrance, preview the leg from its other end.
        if (step instanceof JumpPointAPI jump && !jump.getDestinations().isEmpty()) {
            Node entry = localNode(jump.getDestinations().get(0).getDestination());
            if (entry != null && entry != to) {
                drawCourseLeg(left, bottom, entry.x, entry.y, to, alpha);
                return;
            }
        }
        // The entrance may only be known once the fleet reaches hyperspace.
        courseArrow.setColor(Misc.getBasePlayerColor());
        courseArrow.setAngle(180f);
        courseArrow.setSize(13f, 13f);
        courseArrow.setAlphaMult(alpha);
        courseArrow.renderAtCenter(left + to.x, bottom + to.y + to.size * 0.5f + 10f);
    }

    private void drawCourseLeg(float left, float bottom, float x, float y, Node to, float alpha) {
        float dx = to.x - x, dy = to.y - y;
        float length = (float) Math.hypot(dx, dy);
        // Vanilla's map uses 10px arrows at 0.0375 pixels/unit, moving at 1000 units/s.
        float size = Math.max(7f, Math.min(10f / 0.75f, 10f * worldScale / 0.0375f));
        int count = (int) (length / (1.3f * size));
        if (count == 0) return;
        float spacing = length / count;
        float offset = courseTime * 1000f * worldScale % spacing;
        courseArrow.setNormalBlend();
        courseArrow.setColor(Misc.getBasePlayerColor());
        courseArrow.setSize(size, size);
        courseArrow.setAngle((float) Math.toDegrees(Math.atan2(dy, dx)) - 90f);
        for (int i = 0; i < count; i++) {
            float d = size + offset + i * spacing;
            if (d >= length) break;
            float t = (d + 5f) / length;
            float ax = x + dx * t, ay = y + dy * t;
            if (ax < -size || ax > width + size || ay < -size || ay > height + size) continue;
            float fade = Math.min(1f, Math.min(d, length - d) / (4f * size));
            courseArrow.setAlphaMult(alpha * 0.5f * fade);
            courseArrow.renderAtCenter(left + ax, bottom + ay);
        }
    }

    private static final Color FLEET_COLOR = new Color(100, 150, 255);

    private static void drawCross(float x, float y, float span, float halfWidth, float alpha) {
        GL11.glBegin(GL11.GL_QUADS);
        for (int sign = -1; sign <= 1; sign += 2) {
            color(FLEET_COLOR, alpha);
            GL11.glVertex2f(x, y - halfWidth);
            GL11.glVertex2f(x, y + halfWidth);
            color(FLEET_COLOR, 0f);
            GL11.glVertex2f(x + sign * span, y + halfWidth);
            GL11.glVertex2f(x + sign * span, y - halfWidth);
            GL11.glVertex2f(x - halfWidth, y + sign * span);
            GL11.glVertex2f(x + halfWidth, y + sign * span);
            color(FLEET_COLOR, alpha);
            GL11.glVertex2f(x + halfWidth, y);
            GL11.glVertex2f(x - halfWidth, y);
        }
        GL11.glEnd();
    }

    private void drawGrid(float left, float bottom, float x0, float x1, float y0, float y1, float alpha) {
        // Local system origin or the Knot's hyperspace anchor, independent of plotted bounds.
        float gx = left + chartX(knotCenter == null ? 0f : knotCenter.x);
        float gy = bottom + chartY(knotCenter == null ? 0f : knotCenter.y);
        float step = GRID_UNITS * worldScale;
        if (!(step > 0f)) return;
        float pixel = 1f / Global.getSettings().getScreenScaleMult();
        GL11.glBegin(GL11.GL_QUADS);
        for (int i = (int)Math.ceil((x0 - gx) / step); i <= (x1 - gx) / step; i++) {
            float opacity = gridOpacity(i, step);
            if (opacity == 0f) continue;
            color(neutral, alpha * opacity);
            float x = Math.round((gx + i * step) / pixel) * pixel;
            rectangleVertices(x, y0, x + pixel, y1);
        }
        for (int i = (int)Math.ceil((y0 - gy) / step); i <= (y1 - gy) / step; i++) {
            float opacity = gridOpacity(i, step);
            if (opacity == 0f) continue;
            color(neutral, alpha * opacity);
            float y = Math.round((gy + i * step) / pixel) * pixel;
            rectangleVertices(x0, y, x1, y + pixel);
        }
        GL11.glEnd();
    }

    private float gridOpacity(int index, float step) {
        boolean major = index % 3 == 0;
        if (starscape()) return major ? 0.33f * 200f / 255f : 0f;
        if (major) return 0.8f * 200f / 255f;
        return 0.5f * 200f / 255f * fade((step - 10f) / 12f);
    }

    private void clipPlot(float left, float bottom) {
        float scale = Global.getSettings().getScreenScaleMult();
        int x = Math.round((left + PLOT_SIDE) * scale);
        int y = Math.round((bottom + PLOT_BOTTOM) * scale);
        int right = Math.round((left + width - PLOT_SIDE) * scale);
        int top = Math.round((bottom + height - PLOT_TOP) * scale);
        if (GL11.glIsEnabled(GL11.GL_SCISSOR_TEST)) {
            scissor.clear();
            GL11.glGetInteger(GL11.GL_SCISSOR_BOX, scissor);
            x = Math.max(x, scissor.get(0));
            y = Math.max(y, scissor.get(1));
            right = Math.min(right, scissor.get(0) + scissor.get(2));
            top = Math.min(top, scissor.get(1) + scissor.get(3));
        }
        GL11.glEnable(GL11.GL_SCISSOR_TEST);
        GL11.glScissor(x, y, Math.max(0, right - x), Math.max(0, top - y));
    }

    private void renderTerrain(float left, float bottom, float alpha, boolean above) {
        if (systemTerrain.isEmpty()) return;
        GL11.glPushAttrib(GL11.GL_ALL_ATTRIB_BITS);
        GL11.glMatrixMode(GL11.GL_MODELVIEW);
        GL11.glPushMatrix();
        try {
            // Terrain plugins scale their own world coordinates around (0, 0).
            GL11.glTranslatef(left + chartX(0f), bottom + chartY(0f), 0f);
            drawTerrainPass(alpha, above);
        } finally {
            GL11.glMatrixMode(GL11.GL_MODELVIEW);
            GL11.glPopMatrix();
            GL11.glPopAttrib();
        }
    }

    private void drawTerrainPass(float alpha, boolean above) {
        for (CampaignTerrainPlugin plugin : systemTerrain) {
            if (above) plugin.renderOnMapAbove(worldScale, alpha, false);
            else plugin.renderOnMap(worldScale, alpha);
        }
    }

    private float starscapeScale() {
        // The Knot is much smaller than the vanilla sector. Keep a quarter-atlas
        // cloud near one sixth of the short screen dimension at the initial zoom.
        return Math.min(worldScale, Math.min(width, height) * zoom / 60000f);
    }

    private float glyphSize(Node node) {
        if (node.jump != null) {
            float diameter = node.jump.isStarAnchor() || node.jump.isGasGiantAnchor() ? 600f : 700f;
            return Math.max(14f, Math.min(48f, diameter * worldScale));
        }
        PlanetSpecAPI spec = node.body == null ? null : node.body.getSpec();
        if (spec == null) return 26f;
        float radius = node.body.getRadius();
        if (starscape()) {
            float diameter = spec.isNebulaCenter() ? 1500f : spec.isBlackHole()
                    ? radius * 7.5f : Math.max(400f, radius) * 2f;
            float size = diameter * starscapeScale() * 1.5f * spec.getScaleMultStarscapeIcon();
            return Math.max(14f, Math.min(68f, size));
        }
        if (!systemView) return Math.min(42f, NODE_RADIUS * 2f * Math.max(1f, zoom));
        if (spec.isNebulaCenter()) return Math.max(36f, Math.min(100f, 1500f * worldScale * spec.getScaleMultMapIcon()));
        // Vanilla compresses the part of a body's radius above 100 units.
        float size = (Math.min(100f, radius) + Math.max(0f, radius - 100f) * 0.5f) * worldScale * 3.5f;
        if (node.stellar) size *= 1.4f;
        if (spec.isBlackHole()) size *= 2f;
        return node.stellar ? Math.max(32f, Math.min(160f, size)) : Math.max(10f, Math.min(64f, size));
    }

    @Override public void render(float alphaMult) {
        // Draw over the map labels but leave the tabs and controls accessible.
        if (!revealing || position == null || rebuild) return;
        GL11.glPushAttrib(GL11.GL_ALL_ATTRIB_BITS);
        try {
            clipPlot(position.getX(), position.getY());
            advisory.render(position.getX() + PLOT_SIDE, position.getY() + PLOT_BOTTOM,
                    width - 2 * PLOT_SIDE, height - PLOT_TOP - PLOT_BOTTOM, alphaMult);
        } finally {
            GL11.glPopAttrib();
        }
    }

    private void drawSystemGlyph(Node node, float x, float y, float alphaMult) {
        SpriteAPI icon = starscape() ? node.starscape : node.icon;
        float size = node.size;
        icon.setNormalBlend();
        icon.setColor(node.iconColor);
        icon.setAlphaMult(alphaMult);
        icon.setAngle(0f);
        icon.setSize(size, size);
        icon.renderAtCenter(x, y);
        if (!starscape() && node.stellar && node.body != null
                && node.body.getSpec() != null && node.body.getSpec().isNebulaCenter()) {
            // The stock nebula marker is hollow. Keep its ring and light its center.
            starLight.setAdditiveBlend();
            starLight.setSize(size * 1.6f, size * 1.6f);
            starLight.setColor(Misc.interpolateColor(node.iconColor, Color.WHITE, 0.7f));
            starLight.setAlphaMult(alphaMult);
            starLight.renderAtCenter(x, y);
        }
        if (starscape()) {
            icon.setColor(Misc.interpolateColor(node.iconColor, Color.WHITE, 0.5f));
            icon.setAdditiveBlend();
            icon.renderAtCenter(x, y);
            icon.setNormalBlend();
        }
    }

    private static String cleanSystemName(String name) {
        if (name == null) return "Unknown system";
        String suffix = " Star System";
        return name.endsWith(suffix)
                ? name.substring(0, name.length() - suffix.length()) : name;
    }

    private static void color(Color color, float alpha) {
        GL11.glColor4f(color.getRed() / 255f, color.getGreen() / 255f,
                color.getBlue() / 255f, Math.max(0f, Math.min(1f, alpha)));
    }

    private static void quad(float left, float bottom,
            float right, float top) {
        GL11.glBegin(GL11.GL_QUADS);
        rectangleVertices(left, bottom, right, top);
        GL11.glEnd();
    }

    private static void lineLoop(float left, float bottom,
            float right, float top) {
        GL11.glBegin(GL11.GL_LINE_LOOP);
        rectangleVertices(left, bottom, right, top);
        GL11.glEnd();
    }

    private static void rectangleVertices(float left, float bottom, float right, float top) {
        GL11.glVertex2f(left, bottom);
        GL11.glVertex2f(right, bottom);
        GL11.glVertex2f(right, top);
        GL11.glVertex2f(left, top);
    }

    private void drawRing(float x, float y, float radius, Color tint, float alpha) {
        // The plot scissor clips intersecting arcs without gaps at the edges.
        if (radius < 2f || Math.abs(Math.hypot(x - position.getCenterX(), y - position.getCenterY())
                - radius) > Math.hypot(width, height) * 0.5 + 2f) return;
        // Fade to transparent one physical pixel either side of the centerline.
        float pixel = 1f / Global.getSettings().getScreenScaleMult();
        int segments = Math.max(96, Math.min(1024, (int)Math.ceil(8 * Math.sqrt(radius / pixel))));
        for (int band = -1; band <= 0; band++) {
            float inner = radius + band * pixel;
            float outer = radius + (band + 1) * pixel;
            GL11.glBegin(GL11.GL_QUAD_STRIP);
            for (int i = 0; i <= segments; i++) {
                double angle = i * (2d * Math.PI / segments);
                float dx = (float) Math.cos(angle), dy = (float) Math.sin(angle);
                color(tint, band == 0 ? alpha : 0f);
                GL11.glVertex2f(x + dx * inner, y + dy * inner);
                color(tint, band == -1 ? alpha : 0f);
                GL11.glVertex2f(x + dx * outer, y + dy * outer);
            }
            GL11.glEnd();
        }
    }

    private static final class Node {
        private final String id;
        private final String name;
        private final boolean stellar;
        private final float worldX;
        private final float worldY;
        private final Color color;
        private final Color iconColor;
        private final SpriteAPI icon;
        private boolean showName, shown, outer;
        private int revealIndex;
        private float labelX, labelY, textWidth;
        private StarSystemAPI system;
        private PlanetAPI body;
        private JumpPointAPI jump;
        private SpriteAPI starscape;
        private float size;
        private LabelAPI label;
        private PositionAPI labelPosition;
        private float x;
        private float y;

        private Node(String id, String name, boolean stellar,
                float worldX, float worldY, Color color, Color iconColor,
                SpriteAPI icon) {
            this.id = id;
            this.name = name;
            this.stellar = stellar;
            this.worldX = worldX;
            this.worldY = worldY;
            this.color = color;
            this.iconColor = iconColor;
            this.icon = icon;
        }
    }

    /**
     * Warp a Voronoi diagram of scattered clearings to get branching storm paths.
     * Sampled once in chart tiles, independent of pan and zoom.
     */
    private static final class StormPaths {
        private final Vector2f[] centers = new Vector2f[170];
        private final float[][] noise = new float[32][32];

        StormPaths() {
            Random random = new Random(0x53544f524dL);
            for (int i = 0; i < centers.length; i++) {
                centers[i] = new Vector2f(random.nextFloat() * RegularSpace.N,
                        random.nextFloat() * RegularSpace.N);
            }
            for (float[] row : noise) {
                for (int j = 0; j < row.length; j++) row[j] = random.nextFloat() * 2f - 1f;
            }
        }

        private float sample(float x, float y) {
            int i = (int)x, j = (int)y;
            float u = fade(x - i), v = fade(y - j);
            float a = noise[i][j] * (1f - u) + noise[i + 1][j] * u;
            float b = noise[i][j + 1] * (1f - u) + noise[i + 1][j + 1] * u;
            return a * (1f - v) + b * v;
        }

        float opacity(float x, float y) {
            // Sample different parts of the noise field for the bends and the width.
            float u = x / RegularSpace.N, v = y / RegularSpace.N;
            float px = x + 3.6f * sample(24f * u, 24f * v);
            float py = y + 3.6f * sample(24f * v + 5f, 24f * u);
            float first = Float.MAX_VALUE, second = Float.MAX_VALUE;
            for (Vector2f center : centers) {
                float dx = px - center.x, dy = py - center.y;
                float d = dx * dx + dy * dy;
                if (d < first) {
                    second = first;
                    first = d;
                } else if (d < second) {
                    second = d;
                }
            }
            // The path peaks where the two closest clearings are equally distant.
            float gap = (float)(Math.sqrt(second) - Math.sqrt(first));
            float width = 3.25f + 2.3f * sample(17f * u, 17f * v + 13f);
            float distance = gap / width;
            return 0.035f + 0.58f * fade(1.1f - distance) + 0.14f * fade(1f - distance * 0.5f);
        }
    }

    /**
     * The campaign clears the deep-hyperspace tiles inside the Knot. They would
     * invert this chart's legend. Sample the live Abyss depth instead, then use
     * the vanilla blue map atlas as a continuous field beneath that boundary.
     */
    private final class RegularSpace {
        private static final int N = 168;
        private final float[][] depth = new float[N + 1][N + 1];
        private final float[][] sealed;
        private final float x0, y0, step;
        private final SpriteAPI atlas = Global.getSettings().getSprite("terrain", "deep_hyperspace_map");
        private final List<CloudCell> cells = new ArrayList<>();

        RegularSpace(HyperspaceTerrainPlugin terrain, float cx, float cy) {
            sealed = superiorUnlocked && showAdvisory()
                    ? new float[N + 1][N + 1] : null;
            step = OrionArm.EXTENT / (N / 2 - 5);
            x0 = cx - step * N / 2;
            y0 = cy - step * N / 2;
            Vector2f point = new Vector2f();
            Random random = new Random(0x4f52494f4eL);
            StormPaths paths = new StormPaths();
            for (int i = 0; i <= N; i++) {
                for (int j = 0; j <= N; j++) {
                    point.set(x0 + i * step, y0 + j * step);
                    float clearance = OrionArm.clearance(point.x - cx, point.y - cy);
                    float d = clearance < -OrionArm.OUTER ? 1f : terrain.getAbyssalDepth(point);
                    depth[i][j] = Math.max(0f, Math.min(1f, d));
                    if (!superiorUnlocked || sealed != null) {
                        // Close the southwest arm with a rounded, feathered end. Mask both
                        // chart layers without changing navigable terrain in an existing save.
                        float dx = point.x - cx, dy = point.y - cy;
                        float sw = -(dx + dy) * 0.70710678f;
                        float cap = fade((sw + (dx - dy) * (dx - dy) / 32000f - 5400f) / 2400f);
                        float hidden = Math.max(depth[i][j], cap);
                        if (sealed != null) sealed[i][j] = hidden;
                        else depth[i][j] = hidden;
                    }
                    if (d >= 1f || i < 3 || j < 3 || i > N - 3 || j > N - 3) continue;
                    float x = point.x + (random.nextFloat() - 0.5f) * step;
                    float y = point.y + (random.nextFloat() - 0.5f) * step;
                    float density = paths.opacity((x - x0) / step, (y - y0) / step);
                    // A faint fringe keeps clearings distinct from the surrounding Abyss.
                    density = Math.max(density, 0.16f * fade(1f - clearance / (3f * step)));
                    cells.add(new CloudCell(x, y, step * (1.05f + random.nextFloat() * 0.65f),
                            random.nextInt(16), density * (0.55f + random.nextFloat() * 0.45f)));
                }
            }
        }

        void draw(float left, float bottom, float alpha) {
            float x = left + chartX(x0), y = bottom + chartY(y0);
            float extent = N * step * worldScale;
            GL11.glDisable(GL11.GL_TEXTURE_2D);
            GL11.glColor4f(0.004f, 0.012f, 0.028f, alpha);
            quad(x, y, x + extent, y + extent);
            GL11.glEnable(GL11.GL_TEXTURE_2D);
            atlas.bindTexture();
            GL11.glBegin(GL11.GL_QUADS);
            for (CloudCell cell : cells) {
                float px = chartX(cell.x), py = chartY(cell.y), r = cell.radius * worldScale;
                if (px + r < PLOT_SIDE || px - r > width - PLOT_SIDE
                        || py + r < PLOT_BOTTOM || py - r > height - PLOT_TOP) continue;
                px += left;
                py += bottom;
                float u = (cell.tile % 4) * 0.25f, v = (cell.tile / 4) * 0.25f;
                GL11.glColor4f(1f, 1f, 1f, cell.opacity * alpha);
                GL11.glTexCoord2f(u, v); GL11.glVertex2f(px - r, py - r);
                GL11.glTexCoord2f(u + 0.25f, v); GL11.glVertex2f(px + r, py - r);
                GL11.glTexCoord2f(u + 0.25f, v + 0.25f); GL11.glVertex2f(px + r, py + r);
                GL11.glTexCoord2f(u, v + 0.25f); GL11.glVertex2f(px - r, py + r);
            }
            GL11.glEnd();
        }

        float maskDepth(int i, int j, float visible) {
            if (sealed == null || visible >= 1f) return depth[i][j];
            return sealed[i][j] + (depth[i][j] - sealed[i][j]) * visible;
        }

        void maskAbyss(float left, float bottom) {
            // Fade the entire cloud layer together so overlapping tiles and
            // Starscape sprites cannot brighten the surrounding Abyss.
            GL11.glDisable(GL11.GL_TEXTURE_2D);
            GL11.glEnable(GL11.GL_BLEND);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
            GL11.glShadeModel(GL11.GL_SMOOTH);
            float dx = step * worldScale, x = chartX(x0), y = chartY(y0);
            float visible = revealing ? advisory.terrainVisibility() : 1f;
            int first = Math.max(0, (int)Math.floor((PLOT_SIDE - x) / dx));
            int last = Math.min(N, (int)Math.ceil((width - PLOT_SIDE - x) / dx));
            for (int j = 0; j < N; j++) {
                float py = y + j * dx;
                if (py + dx < PLOT_BOTTOM || py > height - PLOT_TOP) continue;
                GL11.glBegin(GL11.GL_QUAD_STRIP);
                for (int i = first; i <= last; i++) {
                    float px = left + x + i * dx;
                    GL11.glColor4f(0f, 0f, 0f, maskDepth(i, j, visible));
                    GL11.glVertex2f(px, bottom + py);
                    GL11.glColor4f(0f, 0f, 0f, maskDepth(i, j + 1, visible));
                    GL11.glVertex2f(px, bottom + py + dx);
                }
                GL11.glEnd();
            }
        }
    }

    private record CloudCell(float x, float y, float radius, int tile, float opacity) { }

    /** Regional names use the same coordinate transform as the star markers. */
    private final class RegionLabel {
        final String name;
        final float dx, dy;
        LabelAPI label;
        PositionAPI position;
        float labelWidth;
        boolean placed;

        RegionLabel(String name, float dx, float dy) {
            this.name = name;
            this.dx = dx;
            this.dy = dy;
        }

        void create(CustomPanelAPI panel) {
            labelWidth = Math.min(420f, this == orion ? width - 2f * PLOT_SIDE : width * 0.42f);
            TooltipMakerAPI t = panel.createUIElement(labelWidth, 36f, false);
            if (width >= 1100f && this != orion) t.setParaOrbitronVeryLarge();
            else t.setParaOrbitronLarge();
            label = t.addPara(name, this == orion ? new Color(165, 201, 227) : new Color(78, 121, 178), 0f);
            label.setAlignment(Alignment.MID);
            position = panel.addUIElement(t);
        }

        // Keep the title over the actual cluster. Find a clear line once per layout,
        // accounting for the final positions of even the stars still being revealed.
        void placeSuperior() {
            placed = false;
            label.setOpacity(0f);
            if (!superiorUnlocked || !enabled[4]) return;
            float x = 0f, y = 0f;
            int count = 0;
            for (Node node : nodes) {
                if (!node.outer || CalvaryDiscovery.ID.equals(node.id)) continue;
                x += node.x;
                y += node.y;
                count++;
            }
            if (count == 0 || !visible(x / count, y / count)) return;
            float inset = PLOT_SIDE + labelWidth * 0.5f;
            x = Math.max(inset, Math.min(width - inset, x / count));
            y /= count;
            float half = label.computeTextWidth(name) * 0.5f + 6f;
            for (int step = 0; step * 2f < height; step++) {
                float cy = y + ((step + 1) / 2) * (step % 2 == 0 ? 4f : -4f);
                if (cy < PLOT_BOTTOM + 34f || cy > height - PLOT_TOP - 18f) continue;
                if (!clearLine(x, cy, half)) continue;
                position.inTL(x - labelWidth * 0.5f, height - cy - 14f);
                placed = true;
                updateOpacity();
                return;
            }
        }

        private boolean clearLine(float x, float y, float half) {
            if (playerX != null && Math.abs(playerX - x) < half + 16f && Math.abs(playerY - y) < 32f) return false;
            for (Node node : nodes) {
                float radius = node.size * 0.5f;
                if (Math.abs(node.x - x) < half + radius && Math.abs(node.y - y) < 17f + radius) return false;
                if (node.shown && Math.abs(node.labelX - x) < half + node.textWidth * 0.5f
                        && Math.abs(height - node.labelY - LABEL_HEIGHT * 0.5f - y) < 24f) return false;
            }
            return true;
        }

        void updateOpacity() {
            if (placed) label.setOpacity(0.85f * (revealing ? advisory.terrainVisibility() : 1f));
        }

        void place() {
            if (knotCenter == null) {
                label.setOpacity(0f);
                return;
            }
            float x = chartX(knotCenter.x + dx);
            float y = chartY(knotCenter.y + dy);
            if (zoom <= 1f) {
                float inset = PLOT_SIDE + labelWidth * 0.5f;
                x = Math.max(inset, x);
                if (this == southeast) {
                    x = Math.min(width - inset, x);
                    y = Math.max(PLOT_BOTTOM + 40f, y);
                }
            }
            boolean show = enabled[4] && !nodes.isEmpty() && visible(x, y)
                    && x >= labelWidth / 2f && x <= width - labelWidth / 2f;
            for (Node node : nodes) {
                if (Math.abs(node.x - x) < labelWidth / 2f && Math.abs(node.y - y) < 42f) show = false;
            }
            if (show) position.inTL(x - labelWidth / 2f, height - y - 14f);
            label.setOpacity(show ? 0.72f : 0f);
        }
    }

    /** Vanilla Starscape uses one seeded, rotated cell of a 4x4 atlas. */
    private static final class StarscapeNebula {
        final Node node;
        final SpriteAPI atlas;
        final Color tint;
        final float u, v, angle, span;

        StarscapeNebula(Node node, SpriteAPI atlas, long seed) {
            this.node = node;
            this.atlas = atlas;
            tint = Misc.interpolateColor(Color.WHITE, node.iconColor, 0.33f);
            Random random = new Random(seed);
            u = random.nextInt(4) * 0.25f;
            v = random.nextInt(4) * 0.25f;
            angle = random.nextFloat() * 360f;
            span = 10000f * (1f + random.nextFloat() * random.nextFloat());
        }

        void draw(float x, float y, float factor, float alpha) {
            float size = 4f * span * factor;
            atlas.setNormalBlend();
            atlas.setColor(tint);
            atlas.setAlphaMult(alpha);
            atlas.setSize(size, size);
            atlas.setAngle(angle);
            atlas.setCenter((u + 0.125f) * size, (v + 0.125f) * size);
            atlas.renderRegionAtCenter(x, y, u, v, 0.25f, 0.25f);
        }
    }
}
