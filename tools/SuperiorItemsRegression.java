package chiefnavigator.quest;

import chiefnavigator.config.ChiefNavigatorSettings;
import com.fs.starfarer.api.*;
import com.fs.starfarer.api.campaign.*;
import com.fs.starfarer.api.campaign.econ.*;
import com.fs.starfarer.api.combat.*;
import com.fs.starfarer.api.fleet.MutableMarketStatsAPI;
import com.fs.starfarer.api.impl.campaign.econ.impl.ItemEffectsRepo;
import com.fs.starfarer.api.impl.campaign.econ.impl.Mining;
import com.fs.starfarer.api.impl.campaign.econ.impl.PopulationAndInfrastructure;
import com.fs.starfarer.api.impl.campaign.rulecmd.salvage.special.BaseSalvageSpecial;
import com.fs.starfarer.api.impl.campaign.ids.*;
import com.fs.starfarer.api.util.DynamicStatsAPI;
import com.fs.starfarer.campaign.rules.Memory;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.atomic.AtomicReference;
import javax.imageio.ImageIO;
import lunalib.backend.ui.settings.LunaSettingsLoader;
import lunalib.lunaSettings.LunaSettings;
import org.lazywizard.lazylib.JSONUtils.CommonDataJSONObject;

import static chiefnavigator.quest.OrionKnotChartRegression.*;

/** Exercise real LunaLib save callbacks and vanilla industry stats in an isolated JVM. */
public final class SuperiorItemsRegression {
    static final Map<String,String> text = new HashMap<>();
    static SpecialItemSpecAPI spec(String id) {
        return mock(SpecialItemSpecAPI.class, (m,a) -> switch (m) {
            case "getId", "getName" -> id;
            case "getDesc" -> text.getOrDefault(id, "standard " + id);
            case "setDesc" -> text.put(id,(String)a[0]);
            default -> null;
        });
    }

    static <T extends SectorEntityToken> T entity(Class<T> type, String original) {
        Memory memory = new Memory();
        var id = new AtomicReference<>(original);
        return mock(type, (m,a) -> switch (m) {
            case "getMemoryWithoutUpdate" -> memory;
            case "getCustomDescriptionId" -> id.get();
            case "setCustomDescriptionId" -> id.getAndSet((String)a[0]);
            default -> null;
        });
    }

    public static void main(String[] args) throws Exception {
        var mods = mock(ModManagerAPI.class, (m,a) -> m.equals("isModEnabled") && a[0].equals("lunalib"));
        Global.setSettings(mock(SettingsAPI.class, (m,a) -> switch (m) {
            case "getModManager" -> mods;
            case "getSprite" -> throw new AssertionError("CargoStackView already draws the item and hover highlight");
            case "getSpecialItemSpec" -> spec((String)a[0]);
            case "getDescription" -> throw new AssertionError("Colony items must use special_items.csv");
            default -> null;
        }));
        String mod = ChiefNavigatorSettings.MOD_ID, key = ChiefNavigatorSettings.DISABLE_GENERATED_DESCRIPTIONS;
        LunaSettingsLoader.INSTANCE.setHasLoaded(true);
        var values = new CommonDataJSONObject("unused-superior-regression.json");
        LunaSettingsLoader.getSettings().put(mod, values);
        values.put(key, true);
        var station = entity(CustomCampaignEntityAPI.class, "orbital_habitat_abandoned");
        var world = entity(PlanetAPI.class, null);
        var other = entity(PlanetAPI.class, "other_mod");
        var system = mock(StarSystemAPI.class, (m,a) -> switch (m) {
            case "getTags" -> Set.of(OrionKnotChartPanelPlugin.WIDER_KNOT);
            case "getOptionalUniqueId" -> "test";
            case "getEntityById" -> a[0].equals("test_salvage_0") ? station : null;
            case "getPlanets" -> List.of(world,other);
            default -> null;
        });
        Global.setSector(mock(SectorAPI.class,(m,a) -> switch (m) {
            case "getStarSystems" -> List.of(system);
            case "getSeedString" -> throw new AssertionError("Colony item text must be independent of the seed");
            default -> null;
        }));
        var rows = SuperiorHistoryRegression.csv("data/campaign/special_items.csv");
        var icons = new HashMap<String,String>();
        for (int i = 0; i < rows.length(); i++) {
            var row = rows.getJSONObject(i);
            String id = row.optString("id");
            if (!id.startsWith("chief_navigator_superior_")) continue;
            if (id.equals(SuperiorColonyItem.Model.NONBARYONIC.id))
                check("Nonbaryonic Nanoforge".equals(row.getString("name")), "Top nanoforge name");
            String desc = row.getString("desc").replace("\r\n", "\n");
            check(text.put(id, desc) == null, "Duplicate item " + id);
            String[] parts = desc.split("\n\n", -1);
            check(parts.length == 2 && !parts[0].isBlank() && !parts[1].isBlank(), "Item paragraphs " + id);
            icons.put(id, row.getString("icon"));
        }
        var expected = Map.copyOf(text);
        check(expected.size() == 13 && !expected.containsKey("chief_navigator_superior_corrupted_nanoforge"),
                "Thirteen Superior items, including just one nanoforge");
        check(expected.get(SuperiorColonyItem.Model.PRAETORIAN.id).contains("board of inquiry"), "Praetorian text");
        check(expected.get(SuperiorColonyItem.Model.PRINCIPAL.id).contains("principal's chair"), "Holosuite text");
        SuperiorColonyItem.register();
        var originals = SuperiorHistoryRegression.csv("../../starsector-core/data/campaign/special_items.csv");
        int count = 0;
        for (int i = 0; i < originals.length(); i++) {
            var row = originals.getJSONObject(i);
            if (!row.optString("tags").contains(Items.TAG_COLONY_ITEM)) continue;
            var model = SuperiorColonyItem.upgradeFor(row.getString("id"));
            if (Items.CORRUPTED_NANOFORGE.equals(row.getString("id"))) {
                check(model == null, "Corrupted nanoforges remain vanilla");
                continue;
            }
            check(model != null && expected.containsKey(model.id), "Missing upgrade for " + row.getString("id"));
            for (int j = 0; j < rows.length(); j++) {
                var variant = rows.getJSONObject(j);
                if (!model.id.equals(variant.optString("id"))) continue;
                check(row.getString("plugin params").equals(variant.getString("plugin params")), "Same industries " + model);
                check(variant.getString("tags").contains("no_drop_salvage"), "No global drops");
            }
            count++;
        }
        check(count == expected.size(), "Every eligible colony item has its own variant");
        check(Arrays.stream(SuperiorColonyItem.Model.values()).filter(m -> m.past != null).count() == 8, "Same hubs");
        for (var model : SuperiorColonyItem.Model.values()) {
            String path = "graphics/icons/cargo/" + model.id + ".png";
            check(path.equals(icons.get(model.id)), "Dedicated inventory art for " + model.id);
            var icon = ImageIO.read(Path.of(path).toFile());
            check(icon.getWidth() == 80 && icon.getHeight() == 80 && icon.getColorModel().hasAlpha(),
                    "Native transparent icon size for " + model.id);
            var item = new SuperiorColonyItem();
            item.setId(model.id);
            for (float glow : new float[]{0f, .5f, 1f}) {
                item.render(-50f, -50f, 100f, 100f, 1f, glow, null);
            }
        }
        SuperiorDescriptions.install();
        SuperiorDescriptions.assign(station, "warehouse");
        SuperiorDescriptions.assign(world, "park");
        check(world.getCustomDescriptionId() == null, "Initial opt-out");
        for (boolean disabled : List.of(false,true,false,true,false)) {
            values.put(key,disabled);
            LunaSettings.reportSettingsChanged(mod);
            check(Objects.equals(world.getCustomDescriptionId(), disabled ? null : "park"), "Live planet");
            check(station.getCustomDescriptionId().equals(disabled ? "orbital_habitat_abandoned" : "warehouse"), "Live station");
            check(other.getCustomDescriptionId().equals("other_mod"), "Unowned description");
            checkItemText(expected, disabled);
            SuperiorDescriptions.install();
            checkItemText(expected, disabled);
        }
        var income = new MutableStat(1f);
        var access = new StatBonus();
        var hazard = new MutableStat(1f);
        int[] available = {10};
        var commodity = mock(CommodityOnMarketAPI.class, (m,a) -> m.equals("getAvailable") ? available[0] : null);
        Map<String,StatBonus> bonuses = new HashMap<>();
        Set<String> suppressed = new HashSet<>();
        Set<String> conditions = new HashSet<>();
        var dynamic = mock(DynamicStatsAPI.class, (m,a) -> m.equals("getMod")
                ? bonuses.computeIfAbsent((String)a[0], v -> new StatBonus()) : null);
        var stats = mock(MutableMarketStatsAPI.class, (m,a) -> m.equals("getDynamic") ? dynamic : null);
        var market = mock(MarketAPI.class,(m,a) -> switch (m) {
            case "getIncomeMult" -> income;
            case "getHazard" -> hazard;
            case "getCommodityData" -> commodity;
            case "getConditions" -> conditions.stream().map(id -> mock(MarketConditionAPI.class,
                    (n,b) -> n.equals("getId") ? id : null)).toList();
            case "getAccessibilityMod" -> access;
            case "getStats" -> stats;
            case "hasCondition" -> conditions.contains(a[0]);
            case "suppressCondition" -> suppressed.add((String)a[0]);
            case "unsuppressCondition" -> suppressed.remove(a[0]);
            default -> null;
        });
        for (var model : SuperiorColonyItem.Model.values()) {
            var industry = switch (model) {
                case DUPLEX, DAWNSTAR -> new PopulationAndInfrastructure();
                default -> new Mining();
            };
            industry.init("test", market);
            var supply = industry.getSupplyBonus();
            var effect = ItemEffectsRepo.ITEM_EFFECTS.get(model.id);
            check(effect.getRequirements(industry).equals(
                    ItemEffectsRepo.ITEM_EFFECTS.get(model.original).getRequirements(industry)), "Requirements");
            conditions.clear();
            conditions.add(Conditions.HOT);
            conditions.addAll(List.of(Conditions.ORE_RICH, Conditions.ORGANICS_COMMON, Conditions.VOLATILES_ABUNDANT));
            available[0] = 10;
            effect.apply(industry);
            effect.apply(industry);
            switch (model) {
                case LIFELINE -> near(access.computeEffective(0f),.40f,"Access");
                case PRINCIPAL -> near(income.getModifiedValue(),1.65f,"Income");
                case PERIHELION -> {
                    var fleet = dynamic.getMod(Stats.COMBAT_FLEET_SIZE_MULT);
                    near(fleet.computeEffective(0f),.35f,"Hot");
                    conditions.clear();
                    conditions.add(Conditions.VERY_HOT);
                    effect.apply(industry);
                    near(fleet.computeEffective(0f),1.25f,"Very hot");
                }
                case PRAETORIAN -> {
                    near(dynamic.getMod(Stats.GROUND_DEFENSES_MOD).computeEffective(1f),1.75f,"Defense");
                    check(suppressed.contains(Conditions.DECIVILIZED_SUBPOP), "Suppress");
                }
                case ARGENT, TWIN_RING -> near(supply.getModifiedValue(),4,"Production");
                case ELYSIAN, WILDTYPE -> near(supply.getModifiedValue(),3,"Production");
                case NONBARYONIC -> {
                    near(dynamic.getMod(Stats.PRODUCTION_QUALITY_MOD).computeEffective(0f), .65f, "Ship quality");
                    near(supply.getModifiedValue(), 4, "Forge output");
                }
                case MOHO, TEMPEST -> {
                    boolean bore = model == SuperiorColonyItem.Model.MOHO;
                    for (String id : List.of(Commodities.ORE, Commodities.ORGANICS))
                        near(industry.getSupply(id).getQuantity().getModifiedValue(), bore ? 4 : 0,"Deposit " + id);
                    near(industry.getSupply(Commodities.RARE_ORE).getQuantity().getModifiedValue(),0,"Absent deposit");
                    near(industry.getSupply(Commodities.VOLATILES).getQuantity().getModifiedValue(),bore ? 0 : 4,"Volatiles");
                }
                case DUPLEX -> {
                    var limit = dynamic.getMod(Stats.MAX_INDUSTRIES);
                    near(limit.computeEffective(0),2,"Extra slots");
                    near(industry.getDemand(Commodities.RARE_METALS).getQuantity().getModifiedValue(),10,"Demand");
                    available[0] = 9;
                    effect.apply(industry);
                    near(limit.computeEffective(0),0,"Shortage");
                }
                case DAWNSTAR -> {
                    check(suppressed.containsAll(ItemEffectsRepo.FUSION_LAMP_CONDITIONS), "Lamp conditions");
                    near(industry.getDemand(Commodities.VOLATILES).getQuantity().getModifiedValue(),8,"Lamp demand");
                    available[0] = 4;
                    effect.apply(industry);
                    near(hazard.getModifiedValue(),1.25f,"Lamp shortage");
                    available[0] = 8;
                    effect.apply(industry);
                    near(hazard.getModifiedValue(),1f,"Lamp shortage cleared");
                }
            }
            effect.unapply(industry);
            for (var q : industry.getAllDemand()) near(q.getQuantity().getModifiedValue(),0,"Demand removed");
            for (var q : industry.getAllSupply()) near(q.getQuantity().getModifiedValue(),0,"Supply removed");
            check(supply.getModifiedValue()==0 && income.getModifiedValue()==1 && access.isUnmodified()
                    && suppressed.isEmpty() && bonuses.values().stream().allMatch(StatBonus::isUnmodified), "Removal " + model);
        }
        checkDrops();
        for (String climate : List.of(Conditions.COLD, Conditions.VERY_COLD, "", Conditions.HOT, Conditions.VERY_HOT))
            checkLampSwap(climate);
        System.out.println("PASS 13 Superior items, vanilla corrupted nanoforges, icons, LunaLib, effects, removal and loot");
    }

    static void checkLampSwap(String climate) {
        var population = new PopulationAndInfrastructure();
        var conditions = new HashMap<String,MarketConditionAPI>();
        var suppressed = new HashSet<String>();
        var memory = new Memory();
        var controllers = new ArrayList<EveryFrameScript>();
        var location = mock(StarSystemAPI.class,(n,a) -> n.equals("addScript")
                ? controllers.add((EveryFrameScript)a[0]) : null);
        var volatiles = mock(CommodityOnMarketAPI.class,(n,a) -> n.equals("getAvailable") ? 8 : null);
        var hazard = new MutableStat(1);
        var market = mock(MarketAPI.class, (m,a) -> switch (m) {
            case "isInEconomy" -> true;
            case "getIndustry" -> population;
            case "getMemoryWithoutUpdate" -> memory;
            case "getCommodityData" -> volatiles;
            case "getHazard" -> hazard;
            case "getContainingLocation" -> location;
            case "hasCondition", "hasSpecificCondition" -> conditions.containsKey(a[0]);
            case "getSpecificCondition" -> conditions.get(a[0]);
            case "suppressCondition" -> suppressed.add((String)a[0]);
            case "unsuppressCondition" -> suppressed.remove(a[0]);
            case "isConditionSuppressed" -> suppressed.contains(a[0]);
            case "removeCondition", "removeSpecificCondition" -> conditions.remove(a[0]);
            case "addCondition" -> {
                var condition = a[0] instanceof MarketConditionAPI c ? c : mock(MarketConditionAPI.class,
                        (n,b) -> n.equals("getId") || n.equals("getIdForPluginModifications") ? a[0] : null);
                check(conditions.put(condition.getId(), condition) == null, "Duplicate heat");
                yield condition.getId();
            }
            default -> null;
        });
        if (!climate.isEmpty()) market.addCondition(climate);
        var initial = Set.copyOf(conditions.keySet());
        population.init(Industries.POPULATION, market);
        var id = SuperiorColonyItem.Model.DAWNSTAR.id;
        var effect = ItemEffectsRepo.ITEM_EFFECTS.get(id);
        population.setSpecialItem(new SpecialItemData(id, null));
        for (int i = 0; i < 3; i++) {
            effect.apply(population);
            effect.apply(population);
            if (climate.isEmpty()) check(market.hasCondition(Conditions.HOT), "Lamp warms temperate world");
            else if (climate.equals(Conditions.HOT))
                check(market.hasCondition(Conditions.VERY_HOT) && suppressed.contains(Conditions.HOT), "Extreme heat");
            else check(conditions.keySet().equals(initial), "Keep climate " + climate);
            if (i < 2) effect.unapply(population);
        }
        check(controllers.size() == 1, "Single lamp lifecycle");
        // Replace and remove a stock lamp before the next frame.
        population.setSpecialItem(new SpecialItemData(Items.ORBITAL_FUSION_LAMP, null));
        population.setSpecialItem(null);
        check(conditions.keySet().equals(initial) && suppressed.isEmpty(), "Restore initial climate " + climate);
        controllers.get(0).advance(1f);
        check(controllers.get(0).isDone() && conditions.keySet().equals(initial), "Lamp retires safely");
    }

    static void checkDrops() {
        var stacks = new ArrayList<CargoStackAPI>();
        var loot = mock(CargoAPI.class, (m,a) -> switch (m) {
            case "getStacksCopy" -> List.copyOf(stacks);
            case "removeStack" -> stacks.remove(a[0]);
            case "addSpecial" -> stacks.add(mock(CargoStackAPI.class, (n,b) -> switch(n) {
                case "getSpecialDataIfSpecial" -> a[0];
                case "getSize" -> a[1];
                default -> null;
            }));
            default -> null;
        });
        var id = new AtomicReference<>(CalvaryDiscovery.ID);
        var system = mock(StarSystemAPI.class, (m,a) -> switch(m) {
            case "getOptionalUniqueId" -> id.get();
            case "hasTag" -> OrionKnotChartPanelPlugin.WIDER_KNOT.equals(a[0]);
            default -> null;
        });
        var type = new AtomicReference<>("station_research");
        var memory = new Memory();
        var target = mock(CustomCampaignEntityAPI.class, (m,a) -> switch(m) {
            case "getCustomEntityType" -> type.get();
            case "getContainingLocation" -> system;
            case "getMemoryWithoutUpdate" -> memory;
            case "hasTag" -> Tags.SALVAGEABLE.equals(a[0]) && !type.get().equals("storage");
            default -> null;
        });
        for (var model : SuperiorColonyItem.Model.values())
            loot.addSpecial(new SpecialItemData(model.original, "data"), 2);
        int firstUnchanged = stacks.size();
        loot.addSpecial(new SpecialItemData(Items.CORRUPTED_NANOFORGE, "data"), 2);
        var special = new SpecialItemData("another_mod", null);
        loot.addSpecial(special, 1);
        loot.addSpecial(new SpecialItemData(SuperiorColonyItem.Model.ARGENT.id, null), 1);
        stacks.add(mock(CargoStackAPI.class, (m,a) -> null));
        var before = List.copyOf(stacks);
        SuperiorSalvage.upgradeLoot(target, loot);
        id.set(OdysseyExpanseSystem.SYSTEM_ID);
        SuperiorSalvage.upgradeLoot(target, loot);
        id.set("chief_navigator_orion_frontier_4");
        for (String kind : List.of(Entities.CARGO_PODS, "storage")) {
            type.set(kind);
            SuperiorSalvage.upgradeLoot(target, loot);
        }
        check(stacks.equals(before), "Calvary, Odyssey, storage and pods preserved");
        type.set("station_research");
        SuperiorSalvage.upgradeLoot(target, loot);
        var after = List.copyOf(stacks);
        SuperiorSalvage.upgradeLoot(target, loot);
        check(after.equals(stacks) && stacks.size() == before.size()
                        && stacks.containsAll(before.subList(firstUnchanged, before.size())),
                "Conversion is idempotent and only touches original items");
        for (var model : SuperiorColonyItem.Model.values()) {
            var expected = new SpecialItemData(model.id, "data");
            check(stacks.stream().filter(s -> expected.equals(s.getSpecialDataIfSpecial()) && s.getSize() == 2).count() == 1,
                    "Preserve type, quantity and data for " + model);
        }
        for (String path : List.of("planet","fleet","wreck")) {
            stacks.clear();
            loot.addSpecial(new SpecialItemData(Items.CORRUPTED_NANOFORGE, null), 1);
            var corrupted = stacks.get(0);
            loot.addSpecial(new SpecialItemData(Items.PRISTINE_NANOFORGE, null), 1);
            if (path.equals("wreck")) {
                type.set(Entities.WRECK);
                BaseSalvageSpecial.addExtraSalvage(target, loot);
                SuperiorSalvage.prepareWreck(target);
            } else {
                Call location = (n,a) -> n.equals("getContainingLocation") ? system : null;
                SuperiorSalvage.upgradeLoot(path.equals("planet") ? mock(PlanetAPI.class, location)
                        : mock(CampaignFleetAPI.class, location), loot);
            }
            check(stacks.size() == 2 && stacks.contains(corrupted), "Keep corrupted forge from " + path);
            check(stacks.stream().anyMatch(s -> SuperiorColonyItem.Model.NONBARYONIC.id
                    .equals(s.getSpecialDataIfSpecial().getId())), "Upgrade pristine forge from " + path);
        }
    }

    static void checkItemText(Map<String,String> expected, boolean disabled) {
        for (var model : SuperiorColonyItem.Model.values()) {
            String wanted = disabled ? "standard " + model.original : expected.get(model.id);
            check(wanted.equals(text.get(model.id)), "Item description " + model);
        }
    }
}
