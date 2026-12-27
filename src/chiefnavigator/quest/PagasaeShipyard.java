package chiefnavigator.quest;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CargoAPI;
import com.fs.starfarer.api.campaign.CoreUITabId;
import com.fs.starfarer.api.campaign.FactionProductionAPI;
import com.fs.starfarer.api.campaign.FactionProductionAPI.ProductionItemType;
import com.fs.starfarer.api.campaign.InteractionDialogAPI;
import com.fs.starfarer.api.campaign.SectorEntityToken;
import com.fs.starfarer.api.combat.ShipAPI.HullSize;
import com.fs.starfarer.api.combat.ShipHullSpecAPI;
import com.fs.starfarer.api.combat.ShipHullSpecAPI.ShipTypeHints;
import com.fs.starfarer.api.fleet.FleetMemberAPI;
import com.fs.starfarer.api.fleet.FleetMemberType;
import com.fs.starfarer.api.impl.campaign.ids.Commodities;
import com.fs.starfarer.api.impl.campaign.ids.Factions;
import com.fs.starfarer.api.util.Misc;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/** Orders stay in the interaction dialog. Only the yard's cargo and completed hulls persist. */
public final class PagasaeShipyard {
    public static boolean canUse(SectorEntityToken yard) {
        return yard != null && OdysseyExpanseSystem.PAGASAE_SHIPYARD_ID.equals(yard.getId())
                && Global.getSector().getMemoryWithoutUpdate().getBoolean(HegemonyExpeditionQuest.DONE);
    }

    public static void openStorage(InteractionDialogAPI dialog, CoreUITabId tab, Runnable onClose) {
        dialog.getOptionPanel().clearOptions();
        FobIthacaStorageDialog.show(dialog, tab, "chief_navigator_pagasae_storage_view",
                HegemonyExpeditionSites.SHIPYARD_NAME, Factions.PLAYER, onClose::run);
        Misc.stopPlayerFleet();
    }

    // The production picker takes a single budget. Each batch consumes all three inputs.
    public enum Material {
        METALS(Commodities.METALS, 10),
        TRANSPLUTONICS(Commodities.RARE_METALS, 1),
        MACHINERY(Commodities.HEAVY_MACHINERY, 1);

        public final String id;
        public final int units;

        Material(String id, int units) {
            this.id = id;
            this.units = units;
        }
    }

    public static int batches(ShipHullSpecAPI hull) {
        return Math.max(1, (int) Math.ceil(hull.getBaseValue() / 1000d));
    }

    // As in vanilla custom production, the known set includes learned restricted blueprints
    // such as the Peregrini package. Do not offer station parts or fighter hulls as ships.
    public static Set<String> blueprints() {
        Set<String> ships = new LinkedHashSet<>();
        for (String id : Global.getSector().getPlayerFaction().getKnownShips()) {
            ShipHullSpecAPI spec = Global.getSettings().getHullSpec(id);
            if (spec == null || spec.getHullSize() == HullSize.FIGHTER || spec.isDefaultDHull()
                    || spec.getHints().contains(ShipTypeHints.STATION)
                    || spec.getHints().contains(ShipTypeHints.MODULE)) continue;
            ships.add(id);
        }
        return ships;
    }

    public record Order(Map<String, Integer> hulls, int batches) {}

    public static Order quote(FactionProductionAPI selection) {
        Map<String, Integer> hulls = new LinkedHashMap<>();
        for (var item : selection.getCurrent()) {
            if (item.getType() != ProductionItemType.SHIP || item.getQuantity() <= 0) return null;
            hulls.merge(item.getSpecId(), item.getQuantity(), Integer::sum);
        }
        return quote(Collections.unmodifiableMap(hulls));
    }

    private static Order quote(Map<String, Integer> hulls) {
        if (hulls.isEmpty()) return null;
        Set<String> known = blueprints();
        long total = 0;
        for (var entry : hulls.entrySet()) {
            if (!known.contains(entry.getKey()) || entry.getValue() <= 0) return null;
            total += (long) batches(Global.getSettings().getHullSpec(entry.getKey())) * entry.getValue();
            if (total > Integer.MAX_VALUE / Material.METALS.units) return null;
        }
        return new Order(hulls, (int) total);
    }

    private final CargoAPI store;
    private final CargoAPI fleet;

    public PagasaeShipyard(SectorEntityToken yard) {
        store = FobIthacaStorageDialog.getStoredCargo(yard);
        fleet = Global.getSector().getPlayerFleet().getCargo();
    }

    public int available(Material material) {
        return (int) store.getCommodityQuantity(material.id) + (int) fleet.getCommodityQuantity(material.id);
    }

    public int capacity() {
        int count = Integer.MAX_VALUE;
        for (Material material : Material.values()) {
            count = Math.min(count, available(material) / material.units);
        }
        return count;
    }

    /** Recheck the whole order, then create every bare hull before consuming any materials. */
    public boolean build(Order order) {
        if (order == null || !order.equals(quote(order.hulls())) || order.batches() > capacity()) return false;
        var ships = new ArrayList<FleetMemberAPI>();
        for (var entry : order.hulls().entrySet()) {
            for (int i = 0; i < entry.getValue(); i++) {
                var ship = Global.getFactory().createFleetMember(FleetMemberType.SHIP, entry.getKey() + "_Hull");
                if (ship == null || !entry.getKey().equals(ship.getHullSpec().getHullId())) return false;
                ship.getRepairTracker().setMothballed(true);
                ships.add(ship);
            }
        }
        for (Material material : Material.values()) {
            int required = order.batches() * material.units;
            int stored = Math.min(required, (int) store.getCommodityQuantity(material.id));
            if (stored > 0) store.removeCommodity(material.id, stored);
            if (required > stored) fleet.removeCommodity(material.id, required - stored);
        }
        for (var ship : ships) store.getMothballedShips().addFleetMember(ship);
        return true;
    }
}
