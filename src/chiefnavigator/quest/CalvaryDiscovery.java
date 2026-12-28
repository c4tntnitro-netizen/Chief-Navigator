package chiefnavigator.quest;

import chiefnavigator.campaign.OrionArm;
import com.fs.starfarer.api.EveryFrameScript;
import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.LocationAPI;
import com.fs.starfarer.api.campaign.StarSystemAPI;
import com.fs.starfarer.api.impl.campaign.DebugFlags;
import com.fs.starfarer.api.impl.campaign.ids.Tags;
import com.fs.starfarer.api.impl.campaign.procgen.StarSystemGenerator.StarSystemType;
import com.fs.starfarer.api.util.Misc;
import java.awt.Color;
import java.util.ArrayList;
import java.util.List;
import org.lwjgl.util.vector.Vector2f;

/** Sinni's discovery introduces Calvary and both ends of its passage together. */
public final class CalvaryDiscovery implements EveryFrameScript {
    public enum Result { STARTED, ALREADY_DISCOVERED, SUPERIOR_LOCKED, BLOCKED }

    private CalvaryDiscovery() {}

    static final String ID = "chief_navigator_calvary";
    static final String ENTRANCE = ID + "_hyper";
    static final String EXIT = ID + "_local";
    static final String BACKGROUND = "graphics/backgrounds/chief_navigator_calvary_v1.jpg";
    private static final String DISCOVERED = "$chief_navigator_calvary_discovered_v1";
    static final String SCENE_PENDING = "$chief_navigator_calvary_discovery_pending_v1";
    static final String SCENE_TRIGGER = "ChiefNavigatorCalvaryDiscovery";
    private boolean done;

    static void locationChanged(LocationAPI location, boolean loading) {
        var sector = Global.getSector();
        if (sector == null) return;
        if (location instanceof StarSystemAPI system && ID.equals(system.getOptionalUniqueId())
                && system.hasTag(ID)) {
            CalvaryOmega.place(system);
            if (!sector.hasTransientScript(Backdrop.class)) sector.addTransientScript(new Backdrop(system));
            CalvaryIntel.arrived();
            return;
        }
        if (!loading && !(location instanceof StarSystemAPI system && OrionFrontier.isGeneratedSystem(system))) return;
        var memory = sector.getMemoryWithoutUpdate();
        if (loading && memory.contains(DISCOVERED)) {
            CalvaryOmega.place(sector.getStarSystem(ID));
            if (memory.getBoolean(SCENE_PENDING)) queueScene();
        }
        if (memory.getBoolean(MenelausTrial.FINAL_DEBRIEF_COMPLETE) && !memory.contains(DISCOVERED)
                && !sector.hasTransientScript(CalvaryDiscovery.class)) {
            // CurrentLocationChanged precedes the fleet transfer and CoreScript's visit flag.
            // Also give an eligible older campaign its discovery on the first unpaused frame.
            sector.addTransientScript(new CalvaryDiscovery());
        }
    }

    @Override public boolean runWhilePaused() { return false; }
    @Override public boolean isDone() { return done; }

    @Override public void advance(float amount) {
        if (done) return;
        done = true;
        var sector = Global.getSector();
        var fleet = sector.getPlayerFleet();
        if (fleet != null && qualified(sector.getStarSystems(), fleet.getContainingLocation())) {
            start();
        }
    }

    /** The campaign checks visits before calling this. StartCalvary skips only that check. */
    public static Result start() {
        var sector = Global.getSector();
        if (sector == null || sector.getPlayerFleet() == null) return Result.BLOCKED;
        var memory = sector.getMemoryWithoutUpdate();
        if (memory.contains(DISCOVERED)) return Result.ALREADY_DISCOVERED;
        if (!memory.getBoolean(MenelausTrial.FINAL_DEBRIEF_COMPLETE)
                || !OrionFrontier.isReady(OdysseyExpanseSystem.findExisting())) return Result.SUPERIOR_LOCKED;

        // A foreign claim or a partial installation is never a repair request.
        if (sector.getStarSystem(ID) != null || sector.getEntityById(ENTRANCE) != null
                || sector.getEntityById(EXIT) != null || sector.getIntelManager().hasIntelOfClass(CalvaryIntel.class)) {
            return Result.BLOCKED;
        }
        Vector2f center = OdysseyExpanseSystem.getOdysseyHoleCenter();
        List<Vector2f> occupied = new ArrayList<>();
        for (StarSystemAPI other : sector.getStarSystems()) {
            occupied.add(Vector2f.sub(other.getLocation(), center, null));
        }
        for (var other : sector.getHyperspace().getJumpPoints()) {
            occupied.add(Vector2f.sub(other.getLocation(), center, null));
        }
        Vector2f offset = southwestOffset(occupied);
        if (offset == null) return Result.BLOCKED;

        memory.set(DISCOVERED, true);
        var system = sector.createStarSystem("Calvary");
        system.setOptionalUniqueId(ID);
        system.setName("Calvary");
        system.setType(StarSystemType.DEEP_SPACE);
        system.getLocation().set(center.x + offset.x, center.y + offset.y);
        system.initNonStarCenter().addTag(Tags.AMBIENT_LS);
        system.setLightColor(new Color(225, 210, 220));
        system.setBackgroundTextureFilename(BACKGROUND);
        OdysseyExpanseSystem.applyClusterTags(system);
        system.addTag(ID);
        system.addTag(OrionKnotChartPanelPlugin.WIDER_KNOT);
        system.generateAnchorIfNeeded();

        var exit = OdysseyExpanseSystem.ensureLocalPassage(system, EXIT, "Calvary Jump-point", 0f, -2400f);
        var entrance = OdysseyExpanseSystem.ensureClusterHyperEndpoint(sector.getHyperspace(), system,
                exit, ENTRANCE, "Calvary Jump-point", 0f, 0f, false, true);
        CalvaryOmega.place(system);
        CalvaryIntel.start(entrance);
        memory.set(SCENE_PENDING, true);
        queueScene();
        return Result.STARTED;
    }

    private static void queueScene() {
        var sector = Global.getSector();
        if (!sector.hasTransientScript(DiscoveryScene.class)) sector.addTransientScript(new DiscoveryScene());
    }

    /** The final reply clears the pending flag. A save made while the UI is busy keeps the scene. */
    private static final class DiscoveryScene implements EveryFrameScript {
        private boolean done;

        @Override public boolean isDone() { return done; }
        @Override public boolean runWhilePaused() { return true; }

        @Override public void advance(float amount) {
            if (done) return;
            var sector = Global.getSector();
            if (!sector.getMemoryWithoutUpdate().getBoolean(SCENE_PENDING)) {
                done = true;
                return;
            }
            var player = sector.getPlayerFleet();
            var ui = sector.getCampaignUI();
            if (player == null || player.getBattle() != null || player.isInHyperspaceTransition()
                    || ui == null || ui.isShowingDialog() || ui.isShowingMenu() || ui.getCurrentCoreTab() != null) return;
            done = Misc.showRuleDialog(player, SCENE_TRIGGER);
        }
    }

    static boolean qualified(List<StarSystemAPI> systems, LocationAPI current) {
        int total = 0, visited = 0;
        for (var system : systems) {
            if (!OrionFrontier.isGeneratedSystem(system)) continue;
            total++;
            if (system == current || visited(system)) visited++;
        }
        return total > 0 && 4 * visited >= 3 * total;
    }

    static boolean visited(StarSystemAPI system) {
        // In dev mode isEnteredByPlayer() can expose every map. The timestamp
        // still records real visits, including arrivals without a jump event.
        return system.getLastPlayerVisitTimestamp() != 0L
                || (!DebugFlags.ALLOW_VIEW_UNEXPLORED_SYSTEM_MAP && system.isEnteredByPlayer());
    }

    /** The southwest quarter of Superior's placement bounds, relative to the saved Knot. */
    static Vector2f southwestOffset(List<Vector2f> occupied) {
        Vector2f best = null;
        float bestGap = 0f;
        for (int x = -38500; x <= -21500; x += 500) {
            for (int y = -29000; y <= -15500; y += 500) {
                if (!OrionFrontier.insideFrontier(x, y)) continue;
                float gap = OrionArm.clearance(x, y);
                gap *= gap;
                for (var other : occupied) {
                    float dx = other.x - x, dy = other.y - y;
                    gap = Math.min(gap, dx * dx + dy * dy);
                    if (gap <= bestGap) break;
                }
                if (gap > bestGap) {
                    bestGap = gap;
                    best = new Vector2f(x, y);
                }
            }
        }
        return best;
    }

    private static final class Backdrop implements EveryFrameScript {
        private final StarSystemAPI system;
        Backdrop(StarSystemAPI system) { this.system = system; }
        @Override public boolean isDone() { return !system.isCurrentLocation(); }
        @Override public boolean runWhilePaused() { return true; }
        @Override public void advance(float amount) {
            if (!isDone() && BACKGROUND.equals(system.getBackgroundTextureFilename())) {
                PagasaeCloudDecks.centerBackground(system);
            }
        }
    }
}
