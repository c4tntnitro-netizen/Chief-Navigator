package chiefnavigator.quest;

import chiefnavigator.config.ChiefNavigatorSettings;
import com.fs.starfarer.api.*;
import com.fs.starfarer.api.campaign.*;
import com.fs.starfarer.api.campaign.econ.*;
import com.fs.starfarer.api.combat.*;
import com.fs.starfarer.api.fleet.MutableMarketStatsAPI;
import com.fs.starfarer.api.impl.campaign.econ.impl.ItemEffectsRepo;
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
            String desc = row.getString("desc").replace("\r\n", "\n");
            check(text.put(id, desc) == null, "Duplicate item " + id);
            String[] parts = desc.split("\n\n", -1);
            check(parts.length == 2 && !parts[0].isBlank() && !parts[1].isBlank(), "Item paragraphs " + id);
            icons.put(id, row.getString("icon"));
        }
        var expected = Map.copyOf(text);
        check(expected.size() == 8, "One entry per Superior item");
        check(expected.get(SuperiorColonyItem.Model.PRAETORIAN.id).contains("board of inquiry"), "Praetorian text");
        check(expected.get(SuperiorColonyItem.Model.PRINCIPAL.id).contains("principal's chair"), "Holosuite text");
        SuperiorColonyItem.register();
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
        var supply = new MutableStat(0f);
        var income = new MutableStat(1f);
        var access = new StatBonus();
        Map<String,StatBonus> bonuses = new HashMap<>();
        Set<String> suppressed = new HashSet<>();
        Set<String> conditions = new HashSet<>();
        var dynamic = mock(DynamicStatsAPI.class, (m,a) -> m.equals("getMod")
                ? bonuses.computeIfAbsent((String)a[0], v -> new StatBonus()) : null);
        var stats = mock(MutableMarketStatsAPI.class, (m,a) -> m.equals("getDynamic") ? dynamic : null);
        var market = mock(MarketAPI.class,(m,a) -> switch (m) {
            case "getIncomeMult" -> income;
            case "getAccessibilityMod" -> access;
            case "getStats" -> stats;
            case "hasCondition" -> conditions.contains(a[0]);
            case "suppressCondition" -> suppressed.add((String)a[0]);
            case "unsuppressCondition" -> suppressed.remove(a[0]);
            default -> null;
        });
        var industry = mock(Industry.class,(m,a) -> switch (m) {
            case "getMarket" -> market;
            case "getSupplyBonus" -> supply;
            default -> null;
        });
        for (var model : SuperiorColonyItem.Model.values()) {
            var effect = ItemEffectsRepo.ITEM_EFFECTS.get(model.id);
            check(effect.getRequirements(industry).equals(
                    ItemEffectsRepo.ITEM_EFFECTS.get(model.original).getRequirements(industry)), "Requirements");
            conditions.clear();
            conditions.add(Conditions.HOT);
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
            }
            effect.unapply(industry);
            check(supply.getModifiedValue()==0 && income.getModifiedValue()==1 && access.isUnmodified()
                    && suppressed.isEmpty() && bonuses.values().stream().allMatch(StatBonus::isUnmodified), "Removal " + model);
        }
        System.out.println("PASS 8 fixed item descriptions, icons and hover, live LunaLib switches and reloading, item effects, restrictions and removal");
    }

    static void checkItemText(Map<String,String> expected, boolean disabled) {
        for (var model : SuperiorColonyItem.Model.values()) {
            String wanted = disabled ? "standard " + model.original : expected.get(model.id);
            check(wanted.equals(text.get(model.id)), "Item description " + model);
        }
    }
}
