package chiefnavigator.quest;

import com.fs.starfarer.api.EveryFrameScript;
import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.BattleAPI;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.SectorEntityToken;
import com.fs.starfarer.api.campaign.StarSystemAPI;
import com.fs.starfarer.api.combat.ShipAPI.HullSize;
import com.fs.starfarer.api.combat.ShipHullSpecAPI.ShipTypeHints;
import com.fs.starfarer.api.combat.ShipVariantAPI;
import com.fs.starfarer.api.fleet.FleetMemberAPI;
import com.fs.starfarer.api.impl.campaign.fleets.BaseRouteFleetManager;
import com.fs.starfarer.api.impl.campaign.fleets.RouteManager;
import com.fs.starfarer.api.impl.campaign.fleets.RouteManager.RouteData;
import com.fs.starfarer.api.impl.campaign.ids.MemFlags;
import com.fs.starfarer.api.loading.VariantSource;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/**
 * Task Force Peregrinus Q-ship convoys: fleets that run the Hegemony Expeditionary Fleet's
 * hauler routes in Alpha Odyssey and look exactly like its haulers (same vanilla fleet,
 * name, flags and assignment AI), but whose freighters each hide a Peregrini warship.
 *
 * Each disguised freighter's variant carries DECOY_TAG plus the warship's variant id. In
 * battle QShipReveal blows the freighter apart and brings out that warship; the convoy's
 * fleet dialog (QShipInteractionDialog) turns "Order your second-in-command to handle it"
 * into a costly pursuit. Built on vanilla's route system like HefHaulerRouteManager, and added
 * to Alpha Odyssey beside it. No new convoys after the HEF stands down or is destroyed.
 */
public final class HefQShipRouteManager extends BaseRouteFleetManager {
    static final String ROUTE_SOURCE = "chief_navigator_tfp_qships";
    /** Set on a Q-ship convoy's fleet memory. */
    static final String MARKER = "$chief_navigator_tfp_qship_convoy";
    /** Variant tag prefix on a disguised freighter; the rest of the tag is the warship's variant id. */
    static final String DECOY_TAG = "chief_navigator_qship_decoy:";
    static final String CRUISER_A = "chief_navigator_eagle_peregrini_Elite";
    static final String CRUISER_B = "chief_navigator_falcon_peregrini_Elite";
    static final String SMALL = "chief_navigator_enforcer_peregrini_Elite";
    static final String ATLAS = "atlas_Standard";
    // Two existing Q-ship runs and one dedicated Atlas run.
    private static final int MAX_CONVOYS = 3;
    static final int MAX_DECOYS = 4;

    private final StarSystemAPI system;

    public HefQShipRouteManager(StarSystemAPI system) {
        super(5f, 10f);
        this.system = system;
    }

    /** Adds this manager to Alpha Odyssey once; it then lives in the save with the system. */
    static void ensureInstalled(StarSystemAPI alpha) {
        if (alpha == null) return;
        for (EveryFrameScript script : alpha.getScripts()) {
            if (script instanceof HefQShipRouteManager) return;
        }
        alpha.addScript(new HefQShipRouteManager(alpha));
    }

    static boolean isConvoy(SectorEntityToken entity) {
        return entity instanceof CampaignFleetAPI && !((CampaignFleetAPI) entity).isPlayerFleet()
                && entity.getMemoryWithoutUpdate().getBoolean(MARKER);
    }

    /** A Q-ship convoy fights on the side opposite the player. */
    static boolean hasConvoy(BattleAPI battle) {
        if (battle == null || battle.getNonPlayerSide() == null) return false;
        for (CampaignFleetAPI fleet : battle.getNonPlayerSide()) {
            if (isConvoy(fleet)) return true;
        }
        return false;
    }

    /** The variant id of the warship this freighter hides, or null. */
    static String warshipFor(ShipVariantAPI variant) {
        if (variant == null || variant.getTags() == null) return null;
        for (String tag : variant.getTags()) {
            if (tag != null && tag.startsWith(DECOY_TAG) && tag.length() > DECOY_TAG.length()) {
                return tag.substring(DECOY_TAG.length());
            }
        }
        return null;
    }

    /**
     * Disguises up to MAX_DECOYS of the fleet's freighters, largest first: a cruiser-size or
     * larger freighter hides an Eagle or a Falcon (alternating), a smaller one an Enforcer,
     * as in the Q-Ship Test mission. Each gets its own copy of its variant. Returns how many.
     */
    static int disguise(CampaignFleetAPI fleet) {
        List<FleetMemberAPI> freighters = new ArrayList<FleetMemberAPI>();
        FleetMemberAPI support = null;
        for (FleetMemberAPI member : fleet.getFleetData().getMembersListCopy()) {
            if (member.isCivilian() && !member.isFighterWing()) support = member;
            if (member.getHullSpec() != null
                    && member.getHullSpec().getHints().contains(ShipTypeHints.FREIGHTER)) {
                freighters.add(member);
            }
        }
        // Small salvage crews sometimes have only a utility ship for cover.
        if (freighters.isEmpty() && support != null) freighters.add(support);
        Collections.sort(freighters, new Comparator<FleetMemberAPI>() {
            @Override
            public int compare(FleetMemberAPI a, FleetMemberAPI b) {
                return Integer.compare(b.getHullSpec().getHullSize().ordinal(),
                        a.getHullSpec().getHullSize().ordinal());
            }
        });
        int cruisers = 0;
        int count = 0;
        for (FleetMemberAPI member : freighters) {
            if (count >= MAX_DECOYS) break;
            boolean large = member.getHullSpec().getHullSize().ordinal() >= HullSize.CRUISER.ordinal();
            String warship = large ? (cruisers++ % 2 == 0 ? CRUISER_A : CRUISER_B) : SMALL;
            ShipVariantAPI variant = member.getVariant().clone();
            variant.setSource(VariantSource.REFIT);
            variant.addTag(DECOY_TAG + warship);
            member.setVariant(variant, false, true);
            count++;
        }
        return count;
    }

    @Override
    protected String getRouteSourceId() {
        return ROUTE_SOURCE;
    }

    @Override
    protected int getMaxFleets() {
        if (HefRequisitionCrews.isOver()) return 0;
        if (Global.getSector().getMemoryWithoutUpdate().getBoolean(HefStations.PALATINE_LOST)) return 0;
        return HegemonyExpeditionSites.findDepots(system).isEmpty() ? 0 : MAX_CONVOYS;
    }

    @Override
    protected void addRouteFleetIfPossible() {
        RouteData run = HefHaulerRouteManager.addRun(ROUTE_SOURCE, system, this);
        if (run != null) assignAtlasRun(run, RouteManager.getInstance().getRoutesForSource(ROUTE_SOURCE));
    }

    @Override
    public CampaignFleetAPI spawnFleet(RouteData route) {
        CampaignFleetAPI fleet = HefHaulerRouteManager.createHaulerFleet(route, system);
        if (fleet == null) return null;
        fleet.addScript(new HefHaulerRouteManager.HaulerAssignmentAI(fleet, route));
        return fleet;
    }

    /** Route data survives the fleet despawning and returning as the player moves around. */
    static void assignAtlasRun(RouteData run, List<RouteData> routes) {
        for (RouteData other : routes) {
            if (ATLAS.equals(other.getCustom())) return;
        }
        run.setCustom(ATLAS);
    }

    static boolean prepareHauler(CampaignFleetAPI fleet, RouteData route) {
        boolean atlas = false;
        for (FleetMemberAPI member : fleet.getFleetData().getMembersListCopy()) {
            if (member.getHullSpec() != null && "atlas".equals(member.getHullSpec().getBaseHullId())) {
                atlas = true;
                break;
            }
        }
        if (!atlas && ATLAS.equals(route.getCustom())) {
            fleet.inflateIfNeeded();
            FleetMemberAPI freighter = fleet.getFleetData().addFleetMember(ATLAS);
            freighter.getRepairTracker().setCR(freighter.getRepairTracker().getMaxCR());
            fleet.getFleetData().sort();
            fleet.forceSync();
            atlas = true;
        }
        if (!atlas && !ROUTE_SOURCE.equals(route.getSource())) return true;
        return prepareConvoy(fleet);
    }

    static boolean prepareConvoy(CampaignFleetAPI fleet) {
        // Fit the escort now and keep the fleet from being refitted later, so the
        // disguised freighters keep their tagged variants.
        fleet.inflateIfNeeded();
        if (disguise(fleet) == 0) return false;
        fleet.setInflater(null);
        fleet.getMemoryWithoutUpdate().set(MARKER, true);
        // The shells blow apart when they reveal; nothing of the convoy is recoverable.
        fleet.getMemoryWithoutUpdate().set(MemFlags.MEMORY_KEY_NO_SHIP_RECOVERY, true);
        return true;
    }

    @Override
    public boolean shouldCancelRouteAfterDelayCheck(RouteData route) {
        return false;
    }

    @Override
    public boolean shouldRepeat(RouteData route) {
        return false;
    }

    @Override
    public void reportAboutToBeDespawnedByRouteManager(RouteData route) {
    }
}
