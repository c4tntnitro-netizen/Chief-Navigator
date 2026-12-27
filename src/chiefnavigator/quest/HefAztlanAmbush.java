package chiefnavigator.quest;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.BattleAPI;
import com.fs.starfarer.api.campaign.CampaignEventListener.FleetDespawnReason;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.FleetAssignment;
import com.fs.starfarer.api.campaign.LocationAPI;
import com.fs.starfarer.api.campaign.StarSystemAPI;
import com.fs.starfarer.api.campaign.econ.MarketAPI;
import com.fs.starfarer.api.campaign.rules.MemoryAPI;
import com.fs.starfarer.api.impl.campaign.ids.MemFlags;
import com.fs.starfarer.api.util.Misc;
import java.util.Random;
import org.lwjgl.util.vector.Vector2f;

/**
 * Task Force Peregrinus's last trick. Once the HEF war screen is full, the player's first
 * arrival in Aztlan (on the way to ask Baikal Daud for the stand-down order) brings a
 * Peregrinus fleet out to meet them, as large as the player's fleet (50 to 240 DP, like the
 * transverse jump-ins). Daud gives the order only once it has been destroyed. A fleet that
 * survives keeps hunting the player in Aztlan; one that is gone without being destroyed is
 * replaced on the next arrival.
 *
 * No script of its own: HegemonyExpeditionQuest.sync calls sync() about once a second, and
 * HegemonyExpeditionFaction reports the fleet's destruction.
 */
public final class HefAztlanAmbush {
    static final String FLEET_ID = "chief_navigator_tfp_aztlan_ambush";
    static final String MARKER = "$chief_navigator_tfp_aztlan_ambush";
    /** Sector memory: the ambush fleet has been destroyed; Daud can be asked now. */
    public static final String BEATEN = "$chief_navigator_tfp_aztlan_ambush_beaten_v1";
    private static final String WITHDRAWN = "$chief_navigator_tfp_aztlan_withdrawn_v1";
    static final String REASON = "chief_navigator_tfp_aztlan_ambush";
    static final String CHICOMOZTOC = "chicomoztoc";
    static final float MIN_DP = 50f;
    static final float MAX_DP = 240f;

    private HefAztlanAmbush() { }

    // Parked with CN-059. Existing interception fleets retire on the next safe update.
    public static boolean enabled() { return false; }

    static boolean isInterception(BattleAPI battle) {
        if (battle == null || battle.getNonPlayerSide() == null) return false;
        for (CampaignFleetAPI enemy : battle.getNonPlayerSide()) {
            if (enemy != null && enemy.getMemoryWithoutUpdate() != null
                    && enemy.getMemoryWithoutUpdate().getBoolean(MARKER)) return true;
        }
        return false;
    }

    static boolean isBeaten() {
        return Global.getSector().getMemoryWithoutUpdate().getBoolean(BEATEN);
    }

    static StarSystemAPI aztlan() {
        MarketAPI market = Global.getSector().getEconomy() == null
                ? null : Global.getSector().getEconomy().getMarket(CHICOMOZTOC);
        return market == null ? null : market.getStarSystem();
    }

    /** The war screen is full, the ambush still stands, and the player is in Aztlan. */
    static boolean isDue() {
        if (!enabled()) return false;
        MemoryAPI memory = Global.getSector().getMemoryWithoutUpdate();
        if (!memory.getBoolean(HefWarIntel.FINAL_READY) || isBeaten() || !HegemonyExpeditionQuest.isActive()
                || HegemonyExpeditionQuest.isStoodDown()) return false;
        CampaignFleetAPI player = Global.getSector().getPlayerFleet();
        StarSystemAPI aztlan = aztlan();
        return player != null && aztlan != null && player.getContainingLocation() == aztlan;
    }

    static void sync() {
        MemoryAPI state = Global.getSector().getMemoryWithoutUpdate();
        if (!enabled() || state.getBoolean(HegemonyExpeditionQuest.DEFEATED)) {
            if (state.getBoolean(WITHDRAWN)) return;
            // A player can evade this fleet, leave Aztlan and defeat Voss instead.
            StarSystemAPI location = aztlan();
            if (location != null && location.getEntityById(FLEET_ID) instanceof CampaignFleetAPI fleet
                    && fleet.getMemoryWithoutUpdate().getBoolean(MARKER)) {
                if (TroyArrivalScript.isFleetBusyForMutation(fleet)) return;
                fleet.despawn(FleetDespawnReason.OTHER, null);
            }
            state.set(WITHDRAWN, true);
            return;
        }
        if (!isDue()) return;
        StarSystemAPI aztlan = aztlan();
        if (aztlan.getEntityById(FLEET_ID) != null) return;
        CampaignFleetAPI player = Global.getSector().getPlayerFleet();
        if (player.isInHyperspaceTransition() || player.getBattle() != null) return;
        spawn(aztlan, player);
    }

    static float targetDP(float playerDP) {
        return Math.max(MIN_DP, Math.min(MAX_DP, playerDP));
    }

    private static void spawn(LocationAPI location, CampaignFleetAPI player) {
        Random random = new Random();
        float dp = targetDP(TroyDepartureInteraction.getFleetDP(player));
        CampaignFleetAPI fleet = PeregriniFleets.createAmbushFleet(player.getLocationInHyperspace(), dp, random);
        if (fleet == null) return;
        fleet.setId(FLEET_ID);
        MemoryAPI memory = fleet.getMemoryWithoutUpdate();
        memory.set(MARKER, true);
        memory.set(MemFlags.MEMORY_KEY_NO_JUMP, true);
        memory.unset(MemFlags.MEMORY_KEY_MAKE_ALLOW_DISENGAGE);
        Misc.setFlagWithReason(memory, MemFlags.MEMORY_KEY_MAKE_HOSTILE, REASON, true, -1f);
        Misc.setFlagWithReason(memory, MemFlags.MEMORY_KEY_MAKE_AGGRESSIVE, REASON, true, -1f);
        Misc.setFlagWithReason(memory, MemFlags.MEMORY_KEY_MAKE_ALWAYS_PURSUE, REASON, true, -1f);
        location.addEntity(fleet);
        Vector2f loc = Misc.getPointAtRadius(player.getLocation(), player.getSensorStrength() + 600f, random);
        fleet.setLocation(loc.x, loc.y);
        fleet.setFacing(Misc.getAngleInDegrees(loc, player.getLocation()));
        fleet.addAssignment(FleetAssignment.INTERCEPT, player, 1000f, "hunting you");
        Global.getLogger(HefAztlanAmbush.class).info("Task Force Peregrinus ambush in Aztlan: "
                + fleet.getFleetData().getNumMembers() + " ships, about " + dp + " DP");
    }

    /** From HegemonyExpeditionFaction: the ambush fleet destroyed in the player's battle. */
    static void onFleetDespawned(CampaignFleetAPI fleet, FleetDespawnReason reason, Object param) {
        if (!enabled() || !HegemonyExpeditionQuest.isActive() || isBeaten()
                || !Global.getSector().getMemoryWithoutUpdate().getBoolean(HefWarIntel.FINAL_READY)
                || !HefWarIntel.playerDestroyed(fleet, reason, param)
                || !fleet.getMemoryWithoutUpdate().getBoolean(MARKER)) return;
        Global.getSector().getMemoryWithoutUpdate().set(BEATEN, true);
        Global.getSector().getCampaignUI().addMessage(
                HegemonyExpeditionQuest.hasDaudAccess()
                        ? "Peregrinus defeated. Call Baikal Daud at Chicomoztoc."
                        : "Peregrinus defeated. A fixer at Chicomoztoc's bar can get you a meeting with Daud.",
                Misc.getPositiveHighlightColor());
    }
}
