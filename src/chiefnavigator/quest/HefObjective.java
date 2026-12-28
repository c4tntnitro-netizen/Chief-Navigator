package chiefnavigator.quest;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.SectorEntityToken;
import com.fs.starfarer.api.campaign.StarSystemAPI;
import com.fs.starfarer.api.campaign.econ.MarketAPI;
import com.fs.starfarer.api.campaign.rules.MemoryAPI;

/** A recommendation, never a prerequisite. Resolve fresh tokens for each Intel view.
 * Do not store a fleet or a station in the save after its destruction. */
final class HefObjective {
    enum Step {
        CONTACT("Voss has established a forward base"),
        TRUST("Voss has opened the forward base"),
        RELAY("Extract a sample from an Expeditionary Comm Relay"),
        SUPPLY("Intercept a convoy or destroy the marked depot"),
        PAGASAE("Destroy Cambra Peregrini and defeat Avi's fleet"),
        LURE("Defeat Avi's fleet above Pelias"),
        YARD("Shut down the Pagasae megashipyard"),
        PALATINE("Palatine"),
        CAMBRA("Destroy Cambra Peregrini above Pelias"),
        HUNT("Hunt Expeditionary Patrols and salvage crews"),
        BEACON("Read the warning beacon before docking at Troy"),
        REPORT_PALATINE("Report Palatine's destruction at FOB Ithaca"),
        MUSTER("Keep clear of the Drifting Wall while Voss gathers his fleet"),
        VOSS("Defeat Voss's final fleet at the Drifting Wall"),
        AZTLAN("Travel to Aztlan to reach Baikal Daud"),
        AMBUSH("Defeat the Peregrinus interception fleet in Aztlan"),
        FIXER("Meet the fixer at Chicomoztoc's bar"),
        DAUD("Call Baikal Daud at Chicomoztoc");

        final String title;
        Step(String title) { this.title = title; }
    }

    final Step step;
    final SectorEntityToken target;

    private HefObjective(Step step, SectorEntityToken target) {
        this.step = step;
        this.target = target;
    }

    private static MemoryAPI memory() {
        return Global.getSector().getMemoryWithoutUpdate();
    }

    private static boolean here(StarSystemAPI system) {
        CampaignFleetAPI player = Global.getSector().getPlayerFleet();
        return system != null && player != null && player.getContainingLocation() == system;
    }

    private static SectorEntityToken relay(StarSystemAPI system) {
        if (system == null) return null;
        for (SectorEntityToken relay : HefCommsRelays.findRelays(system)) {
            if (HefCommsRelays.canSample(relay)) return relay;
        }
        return null;
    }

    static boolean preferDaud(Boolean preference) {
        if (!HefAztlanAmbush.enabled()) return false;
        if (preference != null) return preference;
        return HefAztlanAmbush.isBeaten() || here(HefAztlanAmbush.aztlan());
    }

    private static HefObjective diplomacy() {
        StarSystemAPI aztlan = HefAztlanAmbush.aztlan();
        MarketAPI market = Global.getSector().getEconomy() == null ? null
                : Global.getSector().getEconomy().getMarket(HefAztlanAmbush.CHICOMOZTOC);
        SectorEntityToken target = market == null ? null : market.getPrimaryEntity();
        if (target == null && aztlan != null) target = aztlan.getCenter();
        if (!HefAztlanAmbush.isBeaten()) {
            SectorEntityToken ambush = aztlan == null ? null : aztlan.getEntityById(HefAztlanAmbush.FLEET_ID);
            if (ambush != null || here(aztlan)) return new HefObjective(Step.AMBUSH, ambush == null ? target : ambush);
            return new HefObjective(Step.AZTLAN, target);
        }
        return new HefObjective(HegemonyExpeditionQuest.hasDaudAccess() ? Step.DAUD : Step.FIXER, target);
    }

    static HefObjective current(int points, Boolean trackDaud) {
        boolean war = HegemonyExpeditionQuest.isActive();
        boolean finale = war && memory().getBoolean(HefWarIntel.FINAL_READY);
        boolean diplomatic = finale && preferDaud(trackDaud);
        // A local safety warning takes priority on the return trip, only until the beacon is read.
        if (war && TroyAnchorageSiege.armed() && TroyAnchorageSiege.isPlayerInTroy()) {
            SectorEntityToken beacon = Global.getSector().getPlayerFleet().getContainingLocation()
                    .getEntityById(TroyAnchorageSiege.BEACON_ID);
            if (beacon != null) return new HefObjective(Step.BEACON, beacon);
        }
        if (HefStations.reportPending()) {
            return new HefObjective(Step.REPORT_PALATINE, OdysseyExpanseSystem.getFobIthaca());
        }
        if (diplomatic) return diplomacy();
        StarSystemAPI alpha = OdysseyExpanseSystem.findSystemById(OdysseyExpanseSystem.SYSTEM_ID);
        SectorEntityToken base = alpha == null ? null : OdysseyExpanseSystem.findHegemonyFobBattlestation(alpha);
        SectorEntityToken center = alpha == null ? null : alpha.getCenter();
        if (finale) {
            if (!memory().getBoolean(HefArmadaYard.FINAL_ASSEMBLED)) return new HefObjective(Step.MUSTER, DriftingWallEncounter.find());
            CampaignFleetAPI armada = HefBattleReinforcements.findArmada();
            return new HefObjective(Step.VOSS, armada == null ? DriftingWallEncounter.find() : armada);
        }
        if (war && points >= HefWarIntel.LURE) {
            if (!HefWarIntel.pastPagasae()) {
                SectorEntityToken cambra = HefSiteDefense.findCambra();
                if (HefAviFleet.defeated()) return new HefObjective(Step.CAMBRA, cambra);
                CampaignFleetAPI fleet = HefAviFleet.find();
                Step step = memory().getBoolean(HegemonyExpeditionQuest.TFP_DEFEATED) ? Step.LURE : Step.PAGASAE;
                return new HefObjective(step, fleet != null ? fleet : cambra != null ? cambra : HefAviFleet.yard());
            }
            if (points >= HefWarIntel.MAX) return new HefObjective(Step.PALATINE, base == null ? center : base);
            SectorEntityToken yard = HefAviFleet.yard();
            if (HefStations.canShutdown(yard)) return new HefObjective(Step.YARD, yard);
        }
        if (!war) return new HefObjective(HefVossTrust.hasAccess() ? Step.TRUST : Step.CONTACT, base);
        if (points < HefWarIntel.CONVOY_POINTS && !HefCommsRelays.isEncryptionBroken()) {
            StarSystemAPI pagasae = OdysseyExpanseSystem.findSystemById(OdysseyExpanseSystem.PAGASAE_ID);
            boolean local = here(pagasae);
            SectorEntityToken relay = relay(local ? pagasae : alpha);
            if (relay == null) relay = relay(local ? alpha : pagasae);
            if (relay != null) return new HefObjective(Step.RELAY, relay);
        }
        if (alpha != null) {
            for (SectorEntityToken depot : HegemonyExpeditionSites.findDepots(alpha)) {
                if (HefSiteDefense.canEngage(depot)) return new HefObjective(Step.SUPPLY, depot);
            }
        }
        return new HefObjective(Step.HUNT, center);
    }
}
