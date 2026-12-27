package chiefnavigator.quest;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CampaignUIAPI;
import com.fs.starfarer.api.campaign.CargoAPI;
import com.fs.starfarer.api.campaign.CoreInteractionListener;
import com.fs.starfarer.api.campaign.CoreUITabId;
import com.fs.starfarer.api.campaign.FleetDataAPI;
import com.fs.starfarer.api.campaign.InteractionDialogAPI;
import com.fs.starfarer.api.campaign.SectorEntityToken;
import com.fs.starfarer.api.campaign.econ.MarketAPI;
import com.fs.starfarer.api.campaign.rules.MemoryAPI;
import com.fs.starfarer.api.impl.campaign.ids.Factions;
import com.fs.starfarer.api.impl.campaign.ids.Industries;
import com.fs.starfarer.api.impl.campaign.ids.Submarkets;
import com.fs.starfarer.api.impl.campaign.submarkets.StoragePlugin;

/** Native cargo/ship storage over a station's own persistent cargo: FOB Ithaca or the HEF forward base. */
final class FobIthacaStorageDialog {
    private static final String CARRIER_MARKET_ID =
            "chief_navigator_fob_ithaca_storage_view";
    private static final String CARGO_KEY = "$chief_navigator_ithaca_storage_cargo";

    private FobIthacaStorageDialog() { }

    static CargoAPI getStoredCargo(SectorEntityToken station) {
        MemoryAPI memory = station.getMemoryWithoutUpdate();
        CargoAPI stored = (CargoAPI) memory.get(CARGO_KEY);
        if (stored == null) {
            // CustomCampaignEntity prunes empty native cargo on save, and its
            // getCargo() is not guaranteed to recreate it. Retain one durable
            // station-owned store independently of that nullable native field.
            stored = station.getCargo();
            if (stored == null) stored = Global.getFactory().createCargo(true);
            memory.set(CARGO_KEY, stored);
        }
        stored.setFreeTransfer(true);
        if (stored.getMothballedShips() == null) {
            stored.initMothballedShips(Factions.PLAYER);
        }
        return stored;
    }

    /** Dialogue checks should never create an empty store or change its transfer settings. */
    static FleetDataAPI peekStoredShips(SectorEntityToken station) {
        if (station == null) return null;
        Object stored = station.getMemoryWithoutUpdate().get(CARGO_KEY);
        return stored instanceof CargoAPI cargo ? cargo.getMothballedShips() : null;
    }

    /** True once something has opened this station's store. */
    static boolean hasStore(SectorEntityToken station) {
        return station.getMemoryWithoutUpdate().contains(CARGO_KEY);
    }

    static void show(InteractionDialogAPI dialog, CoreUITabId tab,
            CoreInteractionListener listener) {
        show(dialog, tab, CARRIER_MARKET_ID, "FOB Ithaca", TaskForceSpartanFaction.ID, listener);
    }

    static void show(InteractionDialogAPI dialog, CoreUITabId tab, String marketId,
            String name, String factionId, final CoreInteractionListener listener) {
        final SectorEntityToken station = dialog.getInteractionTarget();
        final MarketAPI previous = station.getMarket();
        CargoAPI stored = getStoredCargo(station);

        final MarketAPI carrier = Global.getFactory().createMarket(
                marketId, name, 0);
        carrier.setFactionId(factionId);
        carrier.setHidden(true);
        carrier.setInvalidMissionTarget(true);
        carrier.setForceNoConvertOnSave(true);
        // Storage permissions only: the station is not made a player colony.
        carrier.setPlayerOwned(true);
        carrier.addSubmarket(Submarkets.SUBMARKET_STORAGE);
        StoragePlugin storage = (StoragePlugin) carrier.getSubmarket(
                Submarkets.SUBMARKET_STORAGE).getPlugin();
        storage.setPlayerPaidToUnlock(true);
        // Alias the persistent store, including its mothballed ships. Never
        // copy cargo into a temporary market that will disappear on closing.
        storage.setCargo(stored);
        // Native hullmods require a station/spaceport-tagged industry in the
        // refit market. Instantiate only: addIndustry() applies colony effects
        // and notifies economy listeners, neither of which belongs on this UI
        // carrier. Its live industry list also covers switching into Refit.
        carrier.getIndustries().add(carrier.instantiateIndustry(Industries.SPACEPORT));
        carrier.setPrimaryEntity(station);
        station.setMarket(carrier);

        try {
            dialog.getVisualPanel().showCore(tab, station,
                    CampaignUIAPI.CoreUITradeMode.OPEN,
                    new CoreInteractionListener() {
                        private boolean closed;

                        @Override
                        public void coreUIDismissed() {
                            if (closed) return;
                            closed = true;
                            release(station, carrier, previous);
                            listener.coreUIDismissed();
                        }
                    });
        } catch (RuntimeException | Error failure) {
            release(station, carrier, previous);
            throw failure;
        }
        // Keep the carrier attached until dismissal: native cargo/fleet tab
        // switches resolve the interaction target's market again. It is never
        // registered with the economy or retained outside this UI session.
    }

    private static void release(SectorEntityToken station, MarketAPI carrier,
            MarketAPI previous) {
        if (station.getMarket() == carrier) station.setMarket(previous);
        // Native dismissal starts a fade; the panel and mod callbacks can
        // still hold this unregistered carrier. Keep its model valid until
        // those references expire. setPrimaryEntity(null) also adds a null
        // entry to the native market's connected-entity list.
    }
}
