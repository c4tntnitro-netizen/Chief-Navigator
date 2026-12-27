package chiefnavigator.campaign;

import chiefnavigator.topography.SinniHyperspaceTopographyEventIntel;
import chiefnavigator.topography.SinniHyperspaceTopographyEventIntel.SinniStage;
import com.fs.starfarer.api.EveryFrameScript;
import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.fleet.FleetMemberAPI;
import com.fs.starfarer.api.impl.campaign.ids.Stats;
import com.fs.starfarer.api.util.IntervalUtil;
import java.util.List;

/**
 * Applies Sinni's final-tier storm resistance while the fleet is in hyperspace.
 * Recomputes on the player's location change (entering or leaving hyperspace) and
 * otherwise checks once a second for a tier unlock or a change in the fleet, so ship
 * stats are only rewritten when something actually changed.
 */
public final class SinniStormRiderScript implements EveryFrameScript {
    private static final String MOD_ID = "chief_navigator_storm_rider";
    private static boolean refreshRequested = true;

    private final IntervalUtil check = new IntervalUtil(1f, 1f);
    private boolean appliedActive;
    private int appliedFleetSignature;
    private boolean applied;

    /** Called when the player's location changes. */
    public static void requestRefresh() {
        refreshRequested = true;
    }

    @Override public boolean isDone() { return false; }
    @Override public boolean runWhilePaused() { return false; }

    @Override
    public void advance(float amount) {
        if (Global.getSector() == null) return;
        CampaignFleetAPI player = Global.getSector().getPlayerFleet();
        if (player == null) return;
        check.advance(amount);
        if (!refreshRequested && !check.intervalElapsed()) return;
        refreshRequested = false;

        boolean active = player.isInHyperspace()
                && SinniHyperspaceTopographyEventIntel.isTierActive(
                        SinniStage.EXTENDED_TOPOGRAPHIC_DATA);
        List<FleetMemberAPI> members = player.getFleetData().getMembersListCopy();
        int signature = members.size();
        for (FleetMemberAPI member : members) {
            signature = 31 * signature + System.identityHashCode(member);
        }
        if (applied && active == appliedActive && signature == appliedFleetSignature) return;

        for (FleetMemberAPI member : members) {
            if (active) {
                member.getStats().getDynamic().getStat(Stats.CORONA_EFFECT_MULT)
                        .modifyMult(MOD_ID, 0.5f);
            } else {
                member.getStats().getDynamic().getStat(Stats.CORONA_EFFECT_MULT)
                        .unmodify(MOD_ID);
            }
        }
        applied = true;
        appliedActive = active;
        appliedFleetSignature = signature;
    }
}
