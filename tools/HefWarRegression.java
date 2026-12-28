package chiefnavigator.quest;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.*;
import com.fs.starfarer.api.campaign.CampaignEventListener.FleetDespawnReason;
import com.fs.starfarer.api.campaign.comm.IntelInfoPlugin;
import com.fs.starfarer.api.campaign.comm.IntelManagerAPI;
import com.fs.starfarer.api.campaign.listeners.ListenerManagerAPI;
import com.fs.starfarer.api.campaign.rules.MemoryAPI;
import com.fs.starfarer.api.impl.campaign.ids.MemFlags;
import com.fs.starfarer.api.util.Misc;
import java.util.*;

/**
 * December 17, 2026: Kleon's "Destroy the HEF" as a vanilla event screen. Runs the real
 * HefWarIntel (vanilla BaseEventIntel underneath) with a stand-in sector.
 */
public final class HefWarRegression {
    static int checks;
    static final MemoryAPI sector = new com.fs.starfarer.campaign.rules.Memory();
    static final List<IntelInfoPlugin> intel = new ArrayList<>();

    static void check(boolean ok, String message) {
        checks++;
        if (!ok) throw new AssertionError(message);
    }

    static <T> T mock(Class<T> type, HefBattleEventRegression.Call call) {
        return HefBattleEventRegression.mock(type, call);
    }

    static CampaignFleetAPI fleet(MemoryAPI memory) {
        return mock(CampaignFleetAPI.class, (n, a) -> "getMemoryWithoutUpdate".equals(n) ? memory : null);
    }

    static CampaignFleetAPI seeded(String key) {
        MemoryAPI memory = new com.fs.starfarer.campaign.rules.Memory();
        memory.set(OrionSeededPatrols.SEEDED_PATROL_MARKER, key);
        return fleet(memory);
    }

    static CampaignFleetAPI flagged(String key) {
        MemoryAPI memory = new com.fs.starfarer.campaign.rules.Memory();
        memory.set(key, true);
        return fleet(memory);
    }

    static BattleAPI battle(boolean player) {
        return mock(BattleAPI.class, (n, a) -> "isPlayerInvolved".equals(n) ? player : null);
    }

    static int progress() {
        return HefWarIntel.get().getProgress();
    }

    public static void main(String[] args) {
        Global.setSettings(mock(com.fs.starfarer.api.SettingsAPI.class, (n, a) -> {
            if (n.equals("getColor")) return java.awt.Color.WHITE;
            if (n.equals("getSpecialItemSpec") && TransverseDetector.ITEM_ID.equals(a[0])) {
                return mock(SpecialItemSpecAPI.class, (method, args2) ->
                        method.equals("getIconName") ? "scanner.png" : null);
            }
            return null;
        }));
        IntelManagerAPI manager = mock(IntelManagerAPI.class, (n, a) -> {
            switch (n) {
                case "addIntel": intel.add((IntelInfoPlugin) a[0]); return null;
                case "removeIntel": intel.remove(a[0]); return null;
                case "getIntel": {
                    List<IntelInfoPlugin> found = new ArrayList<>();
                    for (IntelInfoPlugin item : intel) if (((Class<?>) a[0]).isInstance(item)) found.add(item);
                    return found;
                }
            }
            return null;
        });
        ListenerManagerAPI listeners = mock(ListenerManagerAPI.class, (n, a) -> null);
        CampaignClockAPI clock = mock(CampaignClockAPI.class, (n, a) -> null);
        Global.setSector(mock(SectorAPI.class, (n, a) -> {
            switch (n) {
                case "getMemoryWithoutUpdate": case "getMemory": return sector;
                case "getIntelManager": return manager;
                case "getListenerManager": return listeners;
                case "getClock": return clock;
            }
            return null;
        }));

        // An older save's quest Intel is swapped for the screen; there is only ever one.
        sector.set(HegemonyExpeditionQuest.STARTED, true);
        HegemonyExpeditionQuest old = new HegemonyExpeditionQuest();
        intel.add(old);
        HefWarIntel war = HefWarIntel.ensure(null);
        check("Hegemony Expeditionary Conflict".equals(war.getName()) && old.getName().equals(war.getName()),
                "Current and legacy event titles match");
        check(war != null && HefWarIntel.get() == war, "the war screen is created and found again");
        check(war.getIntelTags(null).containsAll(List.of("FOB Ithaca", "Major events", "Missions", "Accepted")),
                "HEF appears under FOB Ithaca and its existing filters");
        check(!intel.contains(old) && intel.contains(war), "the old quest Intel is retired, the screen added");
        check(HefWarIntel.ensure(null) == war && intel.size() == 1, "ensure never makes a second screen");
        check(war.getMaxProgress() == 100 && war.getStages().size() == 5, "a 100-point bar with five stages");
        check(war.getRequiredProgress(HefWarIntel.Stage.SENSOR) == 25
                && war.getRequiredProgress(HefWarIntel.Stage.SENSOR_DETAIL) == 75, "sensor milestones");
        check(war.getRequiredProgress(HefWarIntel.Stage.LURE_AVI) == 50, "Cambra unlocks at halfway");
        check(war.getRequiredProgress(HefWarIntel.Stage.FINAL_FLEET) == 100, "the final fleet comes at full");

        for (HefWarIntel.Stage stage : List.of(HefWarIntel.Stage.SENSOR, HefWarIntel.Stage.SENSOR_DETAIL,
                HefWarIntel.Stage.LURE_AVI)) {
            List<String> text = new ArrayList<>();
            var view = mock(com.fs.starfarer.api.ui.TooltipMakerAPI.class, (n, a) -> {
                if (n.equals("addTitle") || n.equals("addPara")) text.add((String) a[0]);
                return null;
            });
            war.getStageTooltipImpl(stage).createTooltip(view, false, null);
            check(text.size() == 3, "milestone tooltip with requirement");
            if (stage != HefWarIntel.Stage.LURE_AVI) {
                check("scanner.png".equals(war.getStageIconImpl(stage)), "sensor marker icon");
                war.setListInfoParam(war.getDataFor(stage));
                war.addBulletPoints(view, null, true, java.awt.Color.WHITE, 0f);
                check(text.size() == 4 && text.get(3).endsWith("unlocked"), "sensor milestone update");
            } else {
                check(text.get(1).contains("Cambra Peregrini"), "Avi's objective identifies the location");
            }
            String preview = String.join(" ", text).toLowerCase(java.util.Locale.ROOT);
            for (String spoiler : List.of("transverse", "jump", "ambush", "asteroid", "launcher", "q-ship",
                    "reinforcement", "takes command")) {
                check(!preview.contains(spoiler), stage + " keeps Avi's tactics out of the crisis page and alerts");
            }
            war.setListInfoParam(null);
        }

        // What counts.
        check("patrol".equals(HefWarIntel.kindOf(seeded(OdysseyStrandedFleetsScript.HEGEMONY_PATROL_KEY))),
                "an Alpha Odyssey patrol is a patrol");
        check("patrol".equals(HefWarIntel.kindOf(seeded(HegemonyExpeditionSites.PAGASAE_PATROL_KEY))),
                "a Pagasae patrol is a patrol");
        check("patrol".equals(HefWarIntel.kindOf(seeded(OdysseyStrandedFleetsScript.FOXTROT_PATROL_KEY))),
                "a Foxtrot Terminus patrol is a patrol");
        check("patrol".equals(HefWarIntel.kindOf(seeded(PeregriniPatrols.PAGASAE_KEY)))
                        && "patrol".equals(HefWarIntel.kindOf(seeded(PeregriniPatrols.ALPHA_KEY))),
                "Task Force Peregrinus patrols are patrols");
        check("patrol".equals(HefWarIntel.kindOf(flagged("$chief_navigator_hegemony_troy_patrol"))),
                "an older Foxtrot patrol marked the old way is a patrol");
        check("crew".equals(HefWarIntel.kindOf(flagged(HefRequisitionCrews.MARKER))), "a salvage crew");
        check("convoy".equals(HefWarIntel.kindOf(flagged(HefQShipRouteManager.MARKER))), "a Q-ship convoy");
        MemoryAPI hauler = new com.fs.starfarer.campaign.rules.Memory();
        Misc.setFlagWithReason(hauler, MemFlags.MEMORY_KEY_MAKE_NON_AGGRESSIVE,
                HefHaulerRouteManager.ROUTE_SOURCE, true, -1f);
        check("convoy".equals(HefWarIntel.kindOf(fleet(hauler))), "a hauler convoy");
        check(HefWarIntel.kindOf(seeded("sanzu_league")) == null, "other fleets do not count");
        check(HefWarIntel.kindOf(fleet(new com.fs.starfarer.campaign.rules.Memory())) == null,
                "the armada and unmarked fleets do not count");

        // Only fleets destroyed in a battle the player fought.
        HefWarIntel.onFleetDespawned(seeded(OdysseyStrandedFleetsScript.HEGEMONY_PATROL_KEY),
                FleetDespawnReason.DESTROYED_BY_BATTLE, battle(false));
        check(progress() == 0, "a patrol killed without the player adds nothing");
        HefWarIntel.onFleetDespawned(seeded(OdysseyStrandedFleetsScript.HEGEMONY_PATROL_KEY),
                FleetDespawnReason.PLAYER_FAR_AWAY, battle(true));
        check(progress() == 0, "a patrol that despawns far away adds nothing");
        HefWarIntel.onFleetDespawned(seeded(OdysseyStrandedFleetsScript.HEGEMONY_PATROL_KEY),
                FleetDespawnReason.DESTROYED_BY_BATTLE, battle(true));
        check(progress() == 1, "a patrol the player destroys adds 1");
        HefWarIntel.onFleetDespawned(flagged(HefRequisitionCrews.MARKER),
                FleetDespawnReason.DESTROYED_BY_BATTLE, battle(true));
        check(progress() == 6, "a salvage crew adds 5");
        HefWarIntel.onFleetDespawned(fleet(hauler), FleetDespawnReason.DESTROYED_BY_BATTLE, battle(true));
        check(progress() == 16, "a convoy adds 10");
        check(!sector.getBoolean(HefWarIntel.LURE_READY), "Cambra is still locked");
        HefWarIntel.onDepotDestroyed(null);
        check(progress() == 31 && TransverseDetector.level() == 1, "a depot adds 15 and crosses 25");
        HefWarIntel.credit(HefWarIntel.Action.BASE);
        check(progress() == 50 && sector.getBoolean(HefWarIntel.LURE_READY), "Large awards stop at 50");
        check(war.getFactors().size() == 5, "each kill is listed under the bar");
        war.getStages().removeIf(s -> s.id == HefWarIntel.Stage.SENSOR || s.id == HefWarIntel.Stage.SENSOR_DETAIL);
        war.readResolve();
        check(progress() == 50 && TransverseDetector.level() == 1 && war.getFactors().size() == 5
                && !war.getDataFor(HefWarIntel.Stage.SENSOR_DETAIL).wasEverReached,
                "a mid-war save gains the first reading and keeps the second locked");
        check(!sector.getBoolean(HefWarIntel.FINAL_READY), "the final fleet waits for a full bar");
        HefWarIntel.onDepotDestroyed(null);
        check(progress() == 50 && !sector.getBoolean(HefWarIntel.PALATINE_READY), "No depot bypass");
        sector.set(HegemonyExpeditionQuest.TFP_DEFEATED, true);
        sector.set(HefAviFleet.CODES, true);
        HefWarIntel.reconcileObjectives();
        check(progress() == 75, "Both victories pay 25");
        for (int i = 0; i < 4; i++) HefWarIntel.onDepotDestroyed(null);
        check(progress() == 100 && sector.getBoolean(HefWarIntel.PALATINE_READY)
                && !sector.getBoolean(HefWarIntel.FINAL_READY), "100 opens Palatine, the endgame still waits");

        // Existing three-stage saves acquire both markers without replaying awards.
        int factors = war.getFactors().size();
        war.getStages().removeIf(s -> s.id == HefWarIntel.Stage.SENSOR || s.id == HefWarIntel.Stage.SENSOR_DETAIL);
        war.readResolve();
        war.readResolve();
        check(progress() == 100 && war.getFactors().size() == factors && war.getStages().size() == 5
                && war.getDataFor(HefWarIntel.Stage.SENSOR_DETAIL).wasEverReached && TransverseDetector.level() == 2,
                "old event migrates once and keeps points, factors and tier");

        check(HefWarIntel.addConsolePoints(1) == 0 && war.getFactors().size() == factors, "full crisis ignores console credit");
        sector.unset(HefWarIntel.LURE_READY);
        war.setProgress(40);
        check(HefWarIntel.addConsolePoints(-1) == 0 && progress() == 40, "reject negative credit");
        check(HefWarIntel.addConsolePoints(10) == 10 && progress() == 50
                && sector.getBoolean(HefWarIntel.LURE_READY), "console triggers the 50-point milestone");
        check(HefWarIntel.addConsolePoints(Integer.MAX_VALUE) == 50 && progress() == 100,
                "console caps credit before adding");

        // After a stand-down the bar no longer moves; the screen closes when the war ends.
        sector.unset(HefWarIntel.LURE_READY);
        HefWarIntel.get().setProgress(40);
        sector.set(HegemonyExpeditionQuest.STOOD_DOWN, true);
        HefWarIntel.onDepotDestroyed(null);
        check(HefWarIntel.addConsolePoints(20) == 0 && progress() == 40, "nothing counts once the HEF has stood down");
        sector.unset(HegemonyExpeditionQuest.STOOD_DOWN);
        HefWarIntel.end("destroyed", null);
        check(war.isEnding() && "Hegemony Expeditionary Conflict - Complete".equals(war.getName()),
                "Completed conflict keeps its title");
        HefWarIntel.onDepotDestroyed(null);
        check(progress() == 40, "nothing counts once the screen is closing");

        System.out.println("PASS HefWarRegression (" + checks + " checks)");
    }
}
