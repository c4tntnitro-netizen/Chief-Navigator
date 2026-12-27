package chiefnavigator.quest;

import com.fs.starfarer.api.FactoryAPI;
import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.SettingsAPI;
import com.fs.starfarer.api.campaign.*;
import com.fs.starfarer.api.campaign.FactionProductionAPI.ItemInProductionAPI;
import com.fs.starfarer.api.campaign.FactionProductionAPI.ProductionItemType;
import com.fs.starfarer.api.campaign.rules.*;
import com.fs.starfarer.api.combat.ShipAPI.HullSize;
import com.fs.starfarer.api.combat.ShipHullSpecAPI;
import com.fs.starfarer.api.combat.ShipHullSpecAPI.ShipTypeHints;
import com.fs.starfarer.api.fleet.*;
import com.fs.starfarer.api.impl.campaign.RuleBasedInteractionDialogPluginImpl;
import com.fs.starfarer.api.util.Misc;
import com.fs.starfarer.campaign.rules.Memory;
import data.campaign.rulecmd.ChiefNavigatorShipyardCMD;
import java.awt.Color;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import static chiefnavigator.quest.PagasaeAssemblyYardRegression.mock;

/** Exercise the picker callback, quote and payment with real rule memory and stand-in cargo. */
public final class PagasaeShipyardRegression {
    int checks;
    final Memory state = new Memory(), local = new Memory();
    final Map<String, Integer> stored = new HashMap<>(), carried = new HashMap<>();
    final Set<String> known = new HashSet<>(List.of("wolf", "eagle", "module", "station", "fighter"));
    final List<String> delivered = new ArrayList<>(), triggers = new ArrayList<>();
    final Map<String, String> costs = new HashMap<>();
    final SectorEntityToken yard = mock(SectorEntityToken.class, (n,a) -> switch (n) {
        case "getId" -> OdysseyExpanseSystem.PAGASAE_SHIPYARD_ID;
        case "getMemoryWithoutUpdate", "getMemory" -> local;
        default -> null;
    });
    CustomProductionPickerDelegate picker;
    RuleBasedInteractionDialogPluginImpl plugin;
    InteractionDialogAPI dialog;
    boolean failedHull, enabled;

    void check(boolean condition, String why) {
        if (!condition) throw new AssertionError(why);
        checks++;
    }

    CargoAPI cargo(Map<String, Integer> counts, FleetDataAPI ships) {
        return mock(CargoAPI.class, (n,a) -> {
            if (n.equals("getCommodityQuantity")) return counts.getOrDefault(a[0], 0).floatValue();
            if (n.equals("getMothballedShips")) return ships;
            if (n.equals("removeCommodity")) {
                int amount = counts.merge((String)a[0], -((Float)a[1]).intValue(), Integer::sum);
                check(amount >= 0, "Only spend the available cargo");
            }
            return null;
        });
    }

    ShipHullSpecAPI hull(String id) {
        return mock(ShipHullSpecAPI.class, (n,a) -> switch (n) {
            case "getHullId", "getNameWithDesignationWithDashClass" -> id;
            case "getBaseValue" -> id.equals("eagle") ? 100000f : id.equals("wolf") ? 12000f : 1501f;
            case "getHullSize" -> id.equals("fighter") ? HullSize.FIGHTER : HullSize.FRIGATE;
            case "getHints" -> switch (id) {
                case "module" -> EnumSet.of(ShipTypeHints.MODULE);
                case "station" -> EnumSet.of(ShipTypeHints.STATION);
                default -> EnumSet.noneOf(ShipTypeHints.class);
            };
            default -> null;
        });
    }

    FleetMemberAPI member(String variant) {
        check(variant.endsWith("_Hull"), "Unfitted variant");
        if (failedHull && variant.equals("eagle_Hull")) return null;
        boolean[] mothballed = {false};
        var tracker = mock(RepairTrackerAPI.class, (n,a) -> {
            if (n.equals("setMothballed")) mothballed[0] = (boolean)a[0];
            return null;
        });
        return mock(FleetMemberAPI.class, (n,a) -> switch (n) {
            case "getHullSpec" -> hull(variant.substring(0, variant.length() - 5));
            case "getRepairTracker" -> tracker;
            case "isMothballed" -> mothballed[0];
            default -> null;
        });
    }

    void setup() {
        var ships = mock(FleetDataAPI.class, (n,a) -> {
            if (n.equals("addFleetMember")) {
                var ship = (FleetMemberAPI)a[0];
                check(ship.isMothballed(), "Stored ships are mothballed");
                delivered.add(ship.getHullSpec().getHullId());
            }
            return null;
        });
        var fleetCargo = cargo(carried, null);
        var warehouse = cargo(stored, ships);
        var player = mock(CampaignFleetAPI.class, (n,a) -> n.equals("getCargo") ? fleetCargo : null);
        var faction = mock(FactionAPI.class, (n,a) -> n.equals("getKnownShips") ? known : null);
        var rules = mock(RulesAPI.class, (n,a) -> {
            if (n.equals("getBestMatching")) triggers.add((String)a[1]);
            return null;
        });
        Global.setSector(mock(SectorAPI.class, (n,a) -> switch (n) {
            case "getMemoryWithoutUpdate", "getMemory" -> state;
            case "getPlayerFleet" -> player;
            case "getPlayerFaction" -> faction;
            case "getRules" -> rules;
            default -> null;
        }));
        Global.setSettings(mock(SettingsAPI.class, (n,a) -> switch (n) {
            case "getColor" -> Color.WHITE;
            case "getHullSpec" -> hull((String)a[0]);
            default -> null;
        }));
        Global.setFactory(mock(FactoryAPI.class, (n,a) -> switch (n) {
            case "createCargo" -> warehouse;
            case "createFleetMember" -> member((String)a[1]);
            default -> null;
        }));
        plugin = new RuleBasedInteractionDialogPluginImpl("ChiefNavigatorHefSite");
        var panel = mock(ResourceCostPanelAPI.class, (n,a) -> {
            if (n.equals("addCost")) costs.put((String)a[0], a[1].toString());
            return null;
        });
        var text = mock(TextPanelAPI.class, (n,a) -> n.equals("addCostPanel") ? panel : null);
        var options = mock(OptionPanelAPI.class, (n,a) -> {
            if (n.equals("setEnabled")) enabled = (boolean)a[1];
            return null;
        });
        dialog = mock(InteractionDialogAPI.class, (n,a) -> {
            if (n.equals("showCustomProductionPicker")) picker = (CustomProductionPickerDelegate)a[0];
            return switch (n) {
                case "getInteractionTarget" -> yard;
                case "getTextPanel" -> text;
                case "getOptionPanel" -> options;
                case "getPlugin" -> plugin;
                default -> null;
            };
        });
    }

    boolean run(String action) {
        return new ChiefNavigatorShipyardCMD().execute("test", dialog, Misc.tokenize(action), Map.of());
    }

    ItemInProductionAPI item(String id, int count, ProductionItemType type) {
        return mock(ItemInProductionAPI.class, (n,a) -> switch (n) {
            case "getQuantity" -> count;
            case "getSpecId" -> id;
            case "getType" -> type;
            default -> null;
        });
    }

    void select(ItemInProductionAPI... items) {
        picker.notifyProductionSelected(mock(FactionProductionAPI.class,
                (n,a) -> n.equals("getCurrent") ? List.of(items) : null));
    }

    void test() throws Exception {
        setup();
        check(!run("available") && !run("pick"), "Lockout");
        local.set(HegemonyExpeditionSites.MANNED_KEY, true);
        state.set(HegemonyExpeditionQuest.TFP_DEFEATED, true);
        check(!run("available"), "Cambra is independent of the yard");
        state.set(HegemonyExpeditionQuest.DONE, true);
        check(run("available"), "Both war endings");
        state.unset(HegemonyExpeditionQuest.DONE);
        local.set(HefSiteDefense.DEFEATED, true);
        check(!run("available"), "Legacy yard defeat alone keeps construction locked");
        state.set(HefStations.YARD_OFF, true);
        for (String action : List.of("available", "stock", "cargo", "fleet", "pick", "quote", "build")) {
            check(!run(action), "Shutdown alone keeps " + action + " locked");
        }
        check(!FobIthacaStorageDialog.hasStore(yard), "No store initialized during the war");
        state.set(HegemonyExpeditionQuest.DONE, true);
        check(run("available") && !PagasaeShipyard.canUse(null), "War ending unlocks the shut-down yard");
        check(run("pick") && picker.getMaximumValue() == 0, "Can browse before delivering cargo");
        check(picker.getAvailableShipHulls().equals(Set.of("wolf", "eagle"))
                && picker.getAvailableFighters().isEmpty() && picker.getAvailableWeapons().isEmpty(), "Known ships only");
        check(!picker.isUseCreditSign() && picker.getCostOverride(hull("wolf")) == 12
                && picker.getCostOverride(hull("other")) == 2, "Cost and rounding");
        select(item("unknown", 1, ProductionItemType.SHIP));
        select(item("eagle", 1, ProductionItemType.WEAPON));
        select(item("eagle", 0, ProductionItemType.SHIP));
        select();
        check(plugin.getCustom1() == null && triggers.isEmpty(), "Reject invalid and empty selections");
        stored.putAll(Map.of("metals", 1000, "rare_metals", 125, "heavy_machinery", 20));
        carried.putAll(Map.of("metals", 240, "rare_metals", 9, "heavy_machinery", 104));
        var wolves = item("wolf", 2, ProductionItemType.SHIP);
        var eagle = item("eagle", 1, ProductionItemType.SHIP);
        check(run("pick") && picker.getMaximumValue() == 124, "Combined cargo");
        select(wolves, eagle);
        check(triggers.contains("ChiefNavigatorShipyardQuote") && run("quote") && enabled
                && costs.get("metals").equals("1240 (1240)") && costs.get("rare_metals").equals("124 (134)")
                && costs.get("heavy_machinery").equals("124 (124)"), "Exact preview");
        run("stock");
        check(plugin.getCustom1() == null && delivered.isEmpty() && stored.get("metals") == 1000, "Cancel");
        for (String id : List.of("metals", "rare_metals", "heavy_machinery")) {
            select(wolves, eagle);
            int initial = stored.get(id);
            stored.put(id, initial - (id.equals("rare_metals") ? 11 : 1));
            check(run("quote") && !enabled, "Short " + id);
            var before = Map.copyOf(stored);
            run("build");
            check(stored.equals(before) && delivered.isEmpty(), "Revalidate " + id);
            stored.put(id, initial);
        }
        select(wolves, eagle);
        known.remove("eagle");
        run("build");
        known.add("eagle");
        check(delivered.isEmpty(), "Lost blueprint");
        failedHull = true;
        select(wolves, eagle);
        run("build");
        check(delivered.isEmpty() && stored.get("metals") == 1000, "Broken last hull cancels entire order");
        failedHull = false;
        select(wolves, eagle);
        run("build");
        check(delivered.equals(List.of("wolf", "wolf", "eagle"))
                && triggers.contains("ChiefNavigatorShipyardBuilt"), "Complete multi-hull order");
        check(stored.equals(Map.of("metals", 0, "rare_metals", 1, "heavy_machinery", 0))
                && carried.equals(Map.of("metals", 0, "rare_metals", 9, "heavy_machinery", 0)), "Yard first");
        carried.putAll(Map.of("metals", 1240, "rare_metals", 124, "heavy_machinery", 124));
        run("build");
        check(delivered.size() == 3 && carried.get("metals") == 1240 && HefStations.yardOff(), "Single use");
        var rows = DialoguePortraitCoverageRegression.readRules(Files.readString(Path.of("data/campaign/rules.csv")));
        for (String page : List.of("ShipyardDerelict", "ShipyardBeaten", "ShipyardManned", "YardShutdown")) {
            var row = rows.get("chiefNavigatorHef" + page);
            check(row.get(3).contains("FireBest ChiefNavigatorHefYardOptions")
                    && row.get(5).contains("hef_site_leave"), "Preserve options on " + page);
        }
        for (String id : List.of("chiefNavigatorYardAccess", "chiefNavigatorHefYardShutdownOffer")) {
            String labels = rows.get(id).get(5);
            check(labels.contains("hef_yard_inspect") && labels.endsWith("hef_site_leave:Leave."), id);
        }
        System.out.println("PASS PagasaeShipyardRegression (" + checks + " checks)");
    }

    public static void main(String[] args) throws Exception {
        new PagasaeShipyardRegression().test();
    }
}
