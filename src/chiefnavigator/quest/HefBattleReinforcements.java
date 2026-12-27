package chiefnavigator.quest;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.BattleAPI;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.InteractionDialogAPI;
import com.fs.starfarer.api.campaign.LocationAPI;
import com.fs.starfarer.api.campaign.SectorEntityToken;
import com.fs.starfarer.api.campaign.StarSystemAPI;
import com.fs.starfarer.api.fleet.FleetMemberAPI;
import com.fs.starfarer.api.impl.campaign.FleetEncounterContext;
import com.fs.starfarer.api.impl.campaign.FleetInteractionDialogPluginImpl;
import com.fs.starfarer.api.util.Misc;

/**
 * Battle-event reinforcements for fights against the Hegemony Expeditionary Fleet and
 * Task Force Peregrinus (CN-058). Nothing here runs on a timer: each piece is called
 * from an event that already happens once per battle.
 *
 * Strike wings: when a battle starts (first combat frame, from PeregriniTransverseJump),
 * the nearest launch point within STRIKE_RANGE sends Task Force Peregrinus's Long-Range
 * Strike Group (HefStrikeWings): one to three Rapid Dragons, each releasing two Broadsword,
 * two Longbow and two Trident wings at once, deploying from the enemy's edge. Launch points
 * are a hostile Task Force Peregrinus fleet carrying a Legion that is not already in the
 * battle, and Cambra Peregrini, its station. Closer means more Rapid Dragons and an earlier launch.
 * Cambra Peregrini always gets the full strike group. Both Cambra and Communications
 * Fleets get a guaranteed transverse jump-in within range of a jump anchor.
 */
public final class HefBattleReinforcements {
    /** Campaign units from the battle to a launch point, edge to edge. */
    static final float STRIKE_RANGE = 8000f;
    /** Rapid Dragons in the strike group at point-blank range; one at the edge of range. */
    static final int MAX_DRAGONS = 3;
    static final float STRIKE_FIRST_WAVE_MIN = 30f;
    static final float STRIKE_FIRST_WAVE_MAX = 90f;
    /** Seconds between successive Rapid Dragons of the one wave. */
    static final float STRIKE_GROUP_GAP = 4f;
    /** In bay order: escorts first, then the two bomber types. */
    static final String[] STRIKE_WINGS = { "broadsword_wing", "longbow_wing", "trident_wing" };
    /** Each Rapid Dragon carries this many wings of every type, released together. */
    static final int WINGS_PER_TYPE = 2;
    static final String STRIKE_CARRIER_VARIANT = "chief_navigator_rapid_dragon_Standard";

    private static final String LEGION_BASE_HULL = "legion";

    private HefBattleReinforcements() { }

    /** Rapid Dragons in the strike: three at point-blank, one at the edge of range. */
    static int dragonsFor(float distance) {
        float closeness = 1f - clamp01(distance / STRIKE_RANGE);
        return Math.max(1, Math.min(MAX_DRAGONS,
                1 + Math.round((MAX_DRAGONS - 1) * closeness)));
    }

    /** Seconds after the battle starts that the strike group launches. */
    static float firstWaveAt(float distance) {
        return STRIKE_FIRST_WAVE_MIN
                + (STRIKE_FIRST_WAVE_MAX - STRIKE_FIRST_WAVE_MIN) * clamp01(distance / STRIKE_RANGE);
    }

    private static float clamp01(float value) {
        if (Float.isNaN(value)) return 1f;
        return Math.max(0f, Math.min(1f, value));
    }

    /** True for a fleet member built on the Legion hull (vanilla, XIV or Peregrini). */
    static boolean isLegion(FleetMemberAPI member) {
        return member != null && member.getHullSpec() != null
                && LEGION_BASE_HULL.equals(member.getHullSpec().getBaseHullId());
    }

    static boolean hasHefEnemy(BattleAPI battle) {
        if (battle == null || battle.getNonPlayerSide() == null) return false;
        for (CampaignFleetAPI fleet : battle.getNonPlayerSide()) {
            if (fleet != null && HegemonyExpeditionFaction.isExpeditionFaction(fleet.getFaction())) {
                return true;
            }
        }
        return false;
    }

    static boolean reinforcementsAllowed() {
        return HegemonyExpeditionQuest.isHefHostile() && !HegemonyExpeditionQuest.isStoodDown()
                && !Global.getSector().getMemoryWithoutUpdate().getBoolean(HegemonyExpeditionQuest.DONE);
    }

    /** The player is fighting Cambra Peregrini's own defenders. */
    static boolean isCambraBattle(BattleAPI battle) {
        if (battle == null) return false;
        SectorEntityToken cambra = HefSiteDefense.findCambra();
        return cambra != null && defendersInBattle(cambra, HefSiteDefense.DEFENDERS, battle);
    }

    /**
     * Battles with Task Force Peregrinus on standby regardless of HEF standing or fight
     * count. PeregriniTransverseJump.oddsFor still checks for a nearby jump anchor.
     */
    static boolean isAlwaysReinforced(BattleAPI battle) {
        if (battle == null || Global.getSector().getMemoryWithoutUpdate()
                .getBoolean(HegemonyExpeditionQuest.DONE)) return false;
        if (isCambraBattle(battle)) return true;
        if (battle.getNonPlayerSide() == null) return false;
        for (CampaignFleetAPI fleet : battle.getNonPlayerSide()) {
            if (HefCommsRelays.isCommsFleet(fleet)) return !HefSiteDefense.cambraOffline();
        }
        return false;
    }

    // ----- Strike wings ------------------------------------------------------------------

    /** The launch point chosen for a battle's strike. */
    static final class StrikePlan {
        final String sourceName;
        final float distance;
        final int dragons;
        final float firstWaveAt;

        StrikePlan(String sourceName, float distance) {
            this.sourceName = sourceName;
            this.distance = distance;
            this.dragons = HefBattleReinforcements.dragonsFor(distance);
            this.firstWaveAt = HefBattleReinforcements.firstWaveAt(distance);
        }
    }

    /** The nearest launch point in range of the player's battle, or null. */
    static StrikePlan planStrike(BattleAPI battle, CampaignFleetAPI player) {
        if (HefAztlanAmbush.isInterception(battle)) return null;
        // At Cambra Peregrini the whole strike group launches from the station itself.
        if (player != null && isCambraBattle(battle)) return new StrikePlan(HefSiteDefense.CAMBRA_NAME, 0f);
        if (battle == null || player == null || !reinforcementsAllowed() || !hasHefEnemy(battle)) {
            return null;
        }
        LocationAPI here = player.getContainingLocation();
        if (here == null) return null;
        String bestName = null;
        float best = Float.MAX_VALUE;

        for (CampaignFleetAPI fleet : here.getFleets()) {
            if (fleet == null || fleet == player || fleet.isPlayerFleet()) continue;
            if (fleet.getBattle() != null || !fleet.isAlive() || fleet.isEmpty()) continue;
            // Only Task Force Peregrinus's own Legions launch the strike group.
            if (fleet.getFaction() == null
                    || !PeregriniFleets.TEMPLATE_FACTION.equals(fleet.getFaction().getId())) continue;
            if (!fleet.isHostileTo(player) || !carriesLegion(fleet)) continue;
            float d = edgeDistance(player, fleet);
            if (d < best) {
                best = d;
                bestName = fleet.getName();
            }
        }

        SectorEntityToken cambra = HefSiteDefense.findCambra();
        if (cambra != null && cambra.getContainingLocation() == here
                && cambra.getMemoryWithoutUpdate().getBoolean(HegemonyExpeditionSites.MANNED_KEY)
                && !HefSiteDefense.cambraOffline()
                && !defendersInBattle(cambra, HefSiteDefense.DEFENDERS, battle)) {
            float d = edgeDistance(player, cambra);
            if (d < best) {
                best = d;
                bestName = HefSiteDefense.CAMBRA_NAME;
            }
        }

        if (bestName == null || best > STRIKE_RANGE) return null;
        return new StrikePlan(bestName, best);
    }

    private static boolean carriesLegion(CampaignFleetAPI fleet) {
        for (FleetMemberAPI member : fleet.getFleetData().getMembersListCopy()) {
            if (isLegion(member)) return true;
        }
        return false;
    }

    /** A site whose own defenders are fighting this battle does not also send wings. */
    static boolean defendersInBattle(SectorEntityToken site, String key, BattleAPI battle) {
        Object defenders = site.getMemoryWithoutUpdate().get(key);
        return defenders instanceof CampaignFleetAPI
                && ((CampaignFleetAPI) defenders).getBattle() == battle;
    }

    private static float edgeDistance(SectorEntityToken a, SectorEntityToken b) {
        return Math.max(0f, Misc.getDistance(a.getLocation(), b.getLocation())
                - a.getRadius() - b.getRadius());
    }

    // ----- Voss's armada -----------------------------------------------------------------

    static CampaignFleetAPI findArmada() {
        StarSystemAPI alpha = OdysseyExpanseSystem.findSystemById(OdysseyExpanseSystem.SYSTEM_ID);
        SectorEntityToken token = OdysseyStrandedFleetsScript.armadaToken(alpha);
        if (!(token instanceof CampaignFleetAPI)) return null;
        CampaignFleetAPI armada = (CampaignFleetAPI) token;
        return armada.isAlive() && !armada.isEmpty() ? armada : null;
    }

    /** Report sensor risks without changing the fleets in the battle. */
    public static void onEncounterShown(InteractionDialogAPI dialog) {
        BattleAPI encounter = encounterBattle(dialog);
        try {
            TransverseDetector.report(dialog, encounter);
        } catch (RuntimeException | LinkageError failure) {
            Global.getLogger(HefBattleReinforcements.class).warn(
                    "Could not show the Transverse Wake Sensor readout", failure);
        }
    }

    /** The battle of a vanilla fleet battle dialog, or null. */
    private static BattleAPI encounterBattle(InteractionDialogAPI dialog) {
        if (dialog == null || !(dialog.getPlugin() instanceof FleetInteractionDialogPluginImpl)) return null;
        Object context = ((FleetInteractionDialogPluginImpl) dialog.getPlugin()).getContext();
        return context instanceof FleetEncounterContext ? ((FleetEncounterContext) context).getBattle() : null;
    }

    /** The battle a battle-creation opponent belongs to. */
    static BattleAPI battleOf(SectorEntityToken opponent) {
        if (opponent instanceof CampaignFleetAPI && ((CampaignFleetAPI) opponent).getBattle() != null) {
            return ((CampaignFleetAPI) opponent).getBattle();
        }
        CampaignFleetAPI player = Global.getSector() == null ? null : Global.getSector().getPlayerFleet();
        return player == null ? null : player.getBattle();
    }
}
