package chiefnavigator.quest;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.LocationAPI;
import com.fs.starfarer.api.campaign.SectorEntityToken;
import com.fs.starfarer.api.campaign.rules.MemoryAPI;
import com.fs.starfarer.api.impl.campaign.ExplosionEntityPlugin.ExplosionParams;
import com.fs.starfarer.api.impl.campaign.ids.Entities;
import com.fs.starfarer.api.impl.campaign.ids.Factions;
import com.fs.starfarer.api.impl.campaign.ids.Industries;
import com.fs.starfarer.api.util.Misc;
import java.awt.Color;
import org.lwjgl.util.vector.Vector2f;

/** HEF stations are custom entities, so mirror OrbitalStation.disrupt without adding markets. */
public final class HefStations {
    static final String REPAIRS = "$chief_navigator_hef_repairs";
    static final String CAMBRA_LOST_AT = "$chief_navigator_cambra_lost_at";
    static final String PALATINE_LOST = "$chief_navigator_palatine_destroyed_v1";
    static final String PALATINE_REPORTED = "$chief_navigator_hef_palatine_reported_v1";
    static final String YARD_OFF = "$chief_navigator_pagasae_shutdown_v1";

    private HefStations() {}

    private static MemoryAPI state() {
        return Global.getSector().getMemoryWithoutUpdate();
    }

    // Palatine's loss stops rebuilding immediately. Only the report at Ithaca releases the reserves.
    static boolean reportPending() {
        return HegemonyExpeditionQuest.isActive() && state().getBoolean(HefWarIntel.FINAL_READY)
                && !state().getBoolean(PALATINE_REPORTED);
    }

    public static boolean reportPalatine() {
        if (!reportPending()) return false;
        state().set(PALATINE_REPORTED, true);
        DriftingWallEncounter.occupy();
        return true;
    }

    static boolean isCambra(SectorEntityToken station) {
        return station != null && HefSiteDefense.CAMBRA_ID.equals(station.getId());
    }

    static boolean isPalatine(SectorEntityToken station) {
        return station != null && OdysseyExpanseSystem.HEGEMONY_FOB_ID.equals(station.getId());
    }

    static boolean repairing(SectorEntityToken station) {
        return station != null && station.getMemoryWithoutUpdate().getBoolean(REPAIRS);
    }

    static float repairDays(boolean cambra) {
        var spec = Global.getSettings().getIndustrySpec(cambra ? Industries.BATTLESTATION : Industries.STARFORTRESS);
        return spec != null && spec.getBuildTime() > 0f ? spec.getBuildTime() * 0.5f : (cambra ? 60f : 90f);
    }

    private static String timer(boolean cambra) {
        return cambra ? CAMBRA_LOST_AT : HefArmadaYard.PALATINE_LOST_AT;
    }

    static String status(boolean cambra) {
        String key = timer(cambra);
        if (!state().contains(key)) return "Standing";
        float elapsed = Global.getSector().getClock().getElapsedDaysSince(state().getLong(key));
        int left = Math.max(1, (int) Math.ceil(repairDays(cambra) - elapsed));
        return "Reconstruction in " + left + (left == 1 ? " day" : " days");
    }

    public static void showCountdown(com.fs.starfarer.api.campaign.InteractionDialogAPI dialog) {
        SectorEntityToken station = dialog.getInteractionTarget();
        if (repairing(station) && (isCambra(station) || isPalatine(station))) {
            dialog.getTextPanel().addPara(status(isCambra(station)) + ".", Misc.getHighlightColor());
        }
    }

    static boolean unlocked(boolean cambra) {
        if (!cambra && !HefWarIntel.pastPagasae()) return false;
        HefWarIntel war = HefWarIntel.get();
        if (war != null) return war.getProgress() >= (cambra ? HefWarIntel.LURE : HefWarIntel.MAX);
        return state().getBoolean(cambra ? HefWarIntel.LURE_READY : HefWarIntel.PALATINE_READY);
    }

    /** Read the threshold before awarding points. A threshold-crossing strike leaves a choice. */
    static void victory(SectorEntityToken station) {
        boolean cambra = isCambra(station);
        if (!cambra && !isPalatine(station)) return;
        MemoryAPI local = station.getMemoryWithoutUpdate();
        if (local.getBoolean(HefSiteDefense.DEFEATED)) return;
        local.unset(HefSiteDefense.DEFENDERS);
        local.set(HefSiteDefense.DEFEATED, true);
        if (unlocked(cambra) && HegemonyExpeditionQuest.isActive()) {
            destroy(station, cambra);
        } else {
            local.set(REPAIRS, true);
            state().set(timer(cambra), Global.getSector().getClock().getTimestamp());
            HefWarIntel.credit(cambra ? HefWarIntel.Action.CAMBRA_EARLY : HefWarIntel.Action.BASE);
        }
    }

    public static boolean canFinish(SectorEntityToken station) {
        return (isCambra(station) || isPalatine(station)) && repairing(station)
                && HegemonyExpeditionQuest.isActive() && unlocked(isCambra(station))
                && station.getMemoryWithoutUpdate().getBoolean(HefSiteDefense.DEFEATED);
    }

    public static boolean finish(SectorEntityToken station) {
        if (!canFinish(station)) return false;
        destroy(station, isCambra(station));
        return true;
    }

    private static void destroy(SectorEntityToken station, boolean cambra) {
        MemoryAPI local = station.getMemoryWithoutUpdate();
        local.unset(REPAIRS);
        state().unset(timer(cambra));
        if (cambra) {
            HefSiteDefense.goDark(station);
            HegemonyExpeditionQuest.onTaskForceDefeated();
            HefWarIntel.reconcileObjectives();
        } else {
            state().set(PALATINE_LOST, true);
            state().set(HefWarIntel.FINAL_READY, true);
            removePalatine(station, true);
            HefAviFleet.sync();
        }
    }

    /** Only the permanent loss gets a blast. The vanilla effect expires on its own and defaults to no fleet damage. */
    private static void removePalatine(SectorEntityToken station, boolean explode) {
        LocationAPI location = station.getContainingLocation();
        if (location == null || location.getEntityById(station.getId()) != station) return;
        HefStationGarrison.retirePalatine(location);
        if (!explode) {
            location.removeEntity(station);
            return;
        }
        Vector2f pos = new Vector2f(station.getLocation());
        ExplosionParams params = new ExplosionParams(new Color(255, 170, 95), location, pos,
                Math.max(450f, station.getRadius() * 6f), 1f);
        location.removeEntity(station);
        SectorEntityToken blast = location.addCustomEntity(Misc.genUID(), "Explosion",
                Entities.EXPLOSION, Factions.NEUTRAL, params);
        if (blast != null) blast.setLocation(pos.x, pos.y);
    }

    /** Called by the existing HEF upkeep. Adopt an earlier build's temporary Palatine loss. */
    static void sync(SectorEntityToken station) {
        if (station == null) return;
        boolean cambra = isCambra(station);
        MemoryAPI local = station.getMemoryWithoutUpdate();
        if (isPalatine(station)) {
            if (state().getBoolean(PALATINE_LOST)) {
                // Older saves kept the destroyed station as an interactable wreck.
                removePalatine(station, false);
                return;
            }
            if (local.getBoolean("$chief_navigator_hegemony_fob_restored")
                    && !"HEF Expeditionary Base Palatine".equals(station.getName())) {
                station.setName("HEF Expeditionary Base Palatine");
            }
            if (local.getBoolean(HefSiteDefense.DEFEATED) && !repairing(station)
                    && !state().getBoolean(HefWarIntel.FINAL_READY) && !state().getBoolean(HegemonyExpeditionQuest.DONE)) {
                local.set(REPAIRS, true);
            }
        }
        if (!repairing(station)) return;
        String key = timer(cambra);
        var clock = Global.getSector().getClock();
        if (!state().contains(key)) state().set(key, clock.getTimestamp());
        if (clock.getElapsedDaysSince(state().getLong(key)) < repairDays(cambra)) return;
        var ui = Global.getSector().getCampaignUI();
        if (ui != null && ui.getCurrentInteractionDialog() != null) return;
        local.unset(REPAIRS);
        local.unset(HefSiteDefense.DEFEATED);
        local.unset(HefSiteDefense.DEFENDERS);
        state().unset(key);
        if (ui != null && HegemonyExpeditionQuest.isActive()) {
            ui.addMessage((cambra ? "Cambra Peregrini" : "Palatine") + " has completed repairs.",
                    Misc.getNegativeHighlightColor());
        }
    }

    static boolean yardOff() {
        return state().getBoolean(YARD_OFF);
    }

    public static boolean canShutdown(SectorEntityToken yard) {
        return yard != null && OdysseyExpanseSystem.PAGASAE_SHIPYARD_ID.equals(yard.getId())
                && HegemonyExpeditionQuest.isActive() && !yardOff()
                && state().getBoolean(HefAviFleet.CODES) && !state().getBoolean(HefWarIntel.FINAL_READY)
                && yard.getMemoryWithoutUpdate().getBoolean(HegemonyExpeditionSites.MANNED_KEY);
    }

    public static boolean shutdown(SectorEntityToken yard) {
        if (!canShutdown(yard)) return false;
        state().set(YARD_OFF, true);
        HefSiteDefense.goDark(yard);
        HefWarIntel.credit(HefWarIntel.Action.YARD);
        return true;
    }
}
