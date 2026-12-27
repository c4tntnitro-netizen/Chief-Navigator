package chiefnavigator.quest;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.InteractionDialogAPI;
import com.fs.starfarer.api.campaign.rules.MemKeys;
import com.fs.starfarer.api.campaign.rules.MemoryAPI;
import com.fs.starfarer.api.fleet.FleetMemberAPI;
import com.fs.starfarer.api.impl.campaign.HasslePlayerScript;
import com.fs.starfarer.api.impl.campaign.ids.MemFlags;
import com.fs.starfarer.api.impl.campaign.rulecmd.CargoScan;
import com.fs.starfarer.api.impl.campaign.rulecmd.CargoScanApplyResult;
import com.fs.starfarer.api.util.Misc;
import com.fs.starfarer.api.util.WeightedRandomPicker;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Task Force Peregrinus patrols bully the player while the HEF is at peace with them: one
 * comes over through vanilla's HasslePlayerScript and orders an inspection, which is
 * vanilla's "thorough" cargo inspection, damage included (CargoScan, CargoScanApplyResult).
 * Refusing starts a fight. Prose and choices live in rules.csv (chiefNavigatorPeregriniInspect*),
 * actions in ChiefNavigatorHefHailCMD.
 *
 * One inspection in INSPECT_DAYS from all of them together. A paid certificate, the run of
 * Voss's base, a stand-down or the fall of Cambra Peregrini ends them; a Hostile HEF's
 * patrols attack instead.
 */
public final class PeregriniInspections {
    /** Sector memory, vanilla's 30-day wait after a scan. */
    static final String INSPECTED = "$chief_navigator_peregrini_inspected";
    static final float INSPECT_DAYS = 30f;
    /** Fleet memory: the player refused this patrol. */
    static final String REFUSED = "$chief_navigator_peregrini_inspection_refused";
    static final String HASSLE_TYPE = "chief_navigator_peregrini_inspection";
    private static final String REASON = "chief_navigator_peregrini_inspection";

    private PeregriniInspections() { }

    static boolean isPatrol(CampaignFleetAPI fleet) {
        if (fleet == null) return false;
        String key = fleet.getMemoryWithoutUpdate().getString(OrionSeededPatrols.SEEDED_PATROL_MARKER);
        return PeregriniPatrols.PAGASAE_KEY.equals(key) || PeregriniPatrols.ALPHA_KEY.equals(key);
    }

    /** This patrol may stop the player for an inspection now. */
    public static boolean canInspect(CampaignFleetAPI fleet) {
        if (Global.getSector() == null || Global.getSector().getPlayerFleet() == null || !isPatrol(fleet)) return false;
        MemoryAPI sector = Global.getSector().getMemoryWithoutUpdate();
        return !sector.getBoolean(INSPECTED)
                && !sector.getBoolean(OdysseyStrandedFleetsScript.HEGEMONY_TRIBUTE_GRACE)
                && !HegemonyExpeditionQuest.isHefHostile() && !HegemonyExpeditionQuest.isStoodDown()
                && !HefVossTrust.hasAccess() && !PeregriniPatrols.isOver();
    }

    /** The hail: no other patrol asks for a while. */
    public static boolean begin(CampaignFleetAPI fleet) {
        if (!canInspect(fleet)) return false;
        Global.getSector().getMemoryWithoutUpdate().set(INSPECTED, true, INSPECT_DAYS);
        MemoryAPI memory = fleet.getMemoryWithoutUpdate();
        // Tells vanilla's hassle script that this patrol has had its say.
        if (memory.getBoolean(MemFlags.MEMORY_KEY_PURSUE_PLAYER)) {
            memory.set(HasslePlayerScript.HASSLE_COMPLETE_KEY, true);
        }
        return true;
    }

    /** Vanilla's result object, filled by us: its list of ships is protected. */
    private static final class Inspection extends CargoScan.CargoScanResult {
        Inspection(List<FleetMemberAPI> ships) {
            setLegalFound(Global.getFactory().createCargo(true));
            setIllegalFound(Global.getFactory().createCargo(true));
            shipsToDamage.addAll(ships);
        }
    }

    /** Damages ships as vanilla's inspection of a suspected smuggler does, with its own text. */
    public static boolean inspect(String ruleId, InteractionDialogAPI dialog, CampaignFleetAPI fleet,
            Map<String, MemoryAPI> memoryMap) {
        memoryMap.get(MemKeys.LOCAL).set(CargoScan.RESULT_KEY, new Inspection(pickShips(fleet)), 0f);
        return new CargoScanApplyResult().execute(ruleId, dialog, new ArrayList<Misc.Token>(), memoryMap);
    }

    /** Vanilla's pick (CargoScan): ships worth a fifth of the smaller fleet's points. */
    static List<FleetMemberAPI> pickShips(CampaignFleetAPI fleet) {
        CampaignFleetAPI player = Global.getSector().getPlayerFleet();
        WeightedRandomPicker<FleetMemberAPI> picker = new WeightedRandomPicker<FleetMemberAPI>();
        for (FleetMemberAPI member : player.getFleetData().getMembersListCopy()) {
            if (member.isMothballed() && member.getRepairTracker().getBaseCR() < 0.2f) continue;
            picker.add(member, member.getFleetPointCost());
        }
        float total = Math.min(player.getFleetPoints(), fleet.getFleetPoints()) * CargoScan.INSPECTION_DAMAGE_MULT;
        if (Misc.isExtended()) total *= Global.getSettings().getFloat("ext_cargoScanNumShipsMult");
        List<FleetMemberAPI> picked = new ArrayList<FleetMemberAPI>();
        float points = 0f;
        while (points < total && !picker.isEmpty()) {
            FleetMemberAPI member = picker.pickAndRemove();
            picked.add(member);
            points += member.getFleetPointCost();
        }
        return picked;
    }

    /** The patrol attacks. It started this, so the fight is not the player turning on the HEF. */
    public static void refuse(CampaignFleetAPI fleet) {
        MemoryAPI memory = fleet.getMemoryWithoutUpdate();
        memory.set(REFUSED, true);
        memory.unset(HegemonyExpeditionQuest.MET_NON_HOSTILE);
        Misc.setFlagWithReason(memory, MemFlags.MEMORY_KEY_MAKE_HOSTILE, REASON, true, -1f);
    }

    /** HefPatrolHails.sync, for each patrol near the player: whether it should come over. */
    static void sync(CampaignFleetAPI fleet) {
        MemoryAPI memory = fleet.getMemoryWithoutUpdate();
        // The player got away from the fight: that was it for this patrol.
        if (memory.getBoolean(REFUSED) && fleet.getBattle() == null) {
            memory.unset(REFUSED);
            Misc.setFlagWithReason(memory, MemFlags.MEMORY_KEY_MAKE_HOSTILE, REASON, false, 0f);
            if (!HegemonyExpeditionQuest.isHefHostile()) HefVossTrust.befriend(fleet, HefPatrolHails.ASK_AGAIN_DAYS);
        }
        boolean wants = canInspect(fleet);
        if (wants == memory.getBoolean(MemFlags.WILL_HASSLE_PLAYER)) return;
        if (wants) {
            memory.set(MemFlags.WILL_HASSLE_PLAYER, true);
            memory.set(MemFlags.HASSLE_TYPE, HASSLE_TYPE);
        } else {
            memory.unset(MemFlags.WILL_HASSLE_PLAYER);
        }
    }
}
