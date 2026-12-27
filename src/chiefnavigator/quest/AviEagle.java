package chiefnavigator.quest;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.CargoAPI;
import com.fs.starfarer.api.campaign.FleetDataAPI;
import com.fs.starfarer.api.campaign.SectorEntityToken;
import com.fs.starfarer.api.campaign.TextPanelAPI;
import com.fs.starfarer.api.characters.PersonAPI;
import com.fs.starfarer.api.fleet.FleetMemberAPI;
import com.fs.starfarer.api.fleet.FleetMemberType;
import com.fs.starfarer.api.impl.campaign.rulecmd.AddRemoveCommodity;
import com.fs.starfarer.api.util.Misc;

/** The Silent Eagle may have been recovered in combat, transferred by Daud, or stored. */
final class AviEagle {
    static final String ISSUED = "$chief_navigator_avi_eagle_issued_v1";

    private AviEagle() { }

    static FleetMemberAPI find(FleetDataAPI ships) {
        if (ships == null) return null;
        for (FleetMemberAPI member : ships.getMembersListCopy()) {
            if (HefArmadaYard.isSilentRaptor(member)) return member;
        }
        return null;
    }

    /** The diplomatic ending hands over the actual ship as soon as its fleet is safe to edit. */
    static void handOver(CampaignFleetAPI armada) {
        var state = Global.getSector().getMemoryWithoutUpdate();
        if (state.getBoolean(HegemonyExpeditionQuest.DEFEATED) || state.getBoolean(ISSUED) || !state.getBoolean(HegemonyExpeditionQuest.VOSS_ARRESTED)
                || AviColonyQuest.isRecruited() || AviColonyQuest.isExpeditionSent()
                || armada != null && TroyArrivalScript.isFleetBusyForMutation(armada)) return;
        CampaignFleetAPI player = Global.getSector().getPlayerFleet();
        if (player == null) return;
        FleetMemberAPI member = armada == null ? null : find(armada.getFleetData());
        if (member != null) {
            member.setCaptain(null);
            armada.getFleetData().removeFleetMember(member);
        } else {
            // Old stand-down saves removed her ship altogether. Repair that once at Ithaca.
            if (find(player.getFleetData()) != null || storedAt() != null) {
                state.set(ISSUED, true);
                return;
            }
            member = build();
        }
        player.getFleetData().addFleetMember(member);
        state.set(ISSUED, true);
        ready(member);
        player.getFleetData().syncIfNeeded();
        Global.getSector().getCampaignUI().addMessage("Received the Eagle (Silent) "
                + member.getShipName() + ".", Misc.getPositiveHighlightColor());
    }

    private static FleetMemberAPI build() {
        FleetMemberAPI ship = Global.getFactory().createFleetMember(FleetMemberType.SHIP,
                HefSiteDefense.SILENT_RAPTOR_VARIANT);
        ship.setShipName(HefSiteDefense.SILENT_RAPTOR_NAME);
        return ship;
    }

    private static void ready(FleetMemberAPI ship) {
        var tracker = ship.getRepairTracker();
        tracker.setMothballed(false);
        tracker.performRepairsFraction(1f);
        tracker.setCR(tracker.getMaxCR());
    }

    private static FleetDataAPI storage(SectorEntityToken site) {
        if (site == null || !FobIthacaStorageDialog.hasStore(site)) return null;
        return FobIthacaStorageDialog.getStoredCargo(site).getMothballedShips();
    }

    private static FleetDataAPI storedAt() {
        FleetDataAPI local = storage(OdysseyExpanseSystem.getFobIthaca());
        if (find(local) != null) return local;
        local = storage(HefSiteDefense.findInPagasae(OdysseyExpanseSystem.PAGASAE_SHIPYARD_ID));
        if (find(local) != null) return local;
        for (var market : Global.getSector().getEconomy().getMarketsCopy()) {
            CargoAPI cargo = Misc.getStorageCargo(market);
            if (cargo != null && find(cargo.getMothballedShips()) != null) return cargo.getMothballedShips();
        }
        return null;
    }

    /** Recruitment restores her ship. Funding never calls this and requires the Eagle aboard. */
    static void restore(CampaignFleetAPI player, PersonAPI avi, TextPanelAPI text) {
        FleetMemberAPI ship = find(player.getFleetData());
        if (ship == null) {
            FleetDataAPI store = storedAt();
            if (store != null) {
                ship = find(store);
                store.removeFleetMember(ship);
            } else {
                ship = build();
            }
            player.getFleetData().addFleetMember(ship);
            if (text != null) AddRemoveCommodity.addFleetMemberGainText(ship, text);
        }
        ready(ship);
        if (!ship.isFlagship() && (ship.getCaptain() == null || ship.getCaptain().isDefault())) {
            ship.setCaptain(avi);
        }
        player.getFleetData().syncIfNeeded();
    }
}
