package chiefnavigator.quest;

import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.CargoAPI;
import com.fs.starfarer.api.campaign.PlanetAPI;
import com.fs.starfarer.api.campaign.SectorEntityToken;
import com.fs.starfarer.api.campaign.SpecialItemData;
import com.fs.starfarer.api.campaign.StarSystemAPI;
import com.fs.starfarer.api.impl.campaign.DerelictShipEntityPlugin;
import com.fs.starfarer.api.impl.campaign.ids.Conditions;
import com.fs.starfarer.api.impl.campaign.ids.Entities;
import com.fs.starfarer.api.impl.campaign.ids.Factions;
import com.fs.starfarer.api.impl.campaign.ids.MemFlags;
import com.fs.starfarer.api.impl.campaign.ids.Tags;
import com.fs.starfarer.api.impl.campaign.procgen.themes.BaseThemeGenerator;
import com.fs.starfarer.api.impl.campaign.procgen.themes.SalvageEntityGeneratorOld;
import com.fs.starfarer.api.impl.campaign.rulecmd.salvage.special.BaseSalvageSpecial;
import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.impl.campaign.procgen.themes.BaseThemeGenerator.EntityLocation;
import com.fs.starfarer.api.impl.campaign.procgen.themes.BaseThemeGenerator.LocationType;

import java.util.*;
import static chiefnavigator.quest.SuperiorHistory.Past.*;
import static com.fs.starfarer.api.impl.campaign.procgen.themes.BaseThemeGenerator.LocationType.*;

/** One-time sites matched to the industry and settlement history of each association. */
final class SuperiorSalvage {
    // The similarly named constants in Entities point to the Remnant versions.
    private static final String LAB = "station_research", MINE = "station_mining", HAB = "orbital_habitat";
    record Site(String type, String title, String branch, LocationType wreckOrbit, List<String> variants) {}

    static void upgradeLoot(SectorEntityToken target, CargoAPI loot) {
        // The same UI opens for cargo pods and storage. Only touch newly rolled loot.
        if (target == null || Entities.CARGO_PODS.equals(target.getCustomEntityType())) return;
        if (Entities.DEBRIS_FIELD_SHARED.equals(target.getCustomEntityType())) {
            // ScavengeAbility detaches the temporary dialog target before opening it.
            upgradeDrops(Global.getSector().getPlayerFleet(), loot);
        } else if (target instanceof PlanetAPI || target instanceof CampaignFleetAPI
                || target.hasTag(Tags.SALVAGEABLE)) {
            upgradeDrops(target, loot);
        }
    }

    static void prepareWreck(SectorEntityToken target) {
        // ShipRecoverySpecial transfers stowed cargo directly before notifying cargo listeners.
        if (target == null || !(Entities.WRECK.equals(target.getCustomEntityType()) || target.hasTag(Tags.WRECK))
                || !inSuperior(target)) return;
        var extra = BaseSalvageSpecial.getExtraSalvage(target);
        var temp = BaseSalvageSpecial.getTempExtraSalvage(target);
        if (extra != null) upgradeDrops(target, extra.cargo);
        if (temp != null) upgradeDrops(target, temp.cargo);
    }

    private static boolean inSuperior(SectorEntityToken source) {
        return source != null && source.getContainingLocation() instanceof StarSystemAPI system
                && OrionFrontier.isGeneratedSystem(system);
    }

    static void upgradeDrops(SectorEntityToken source, CargoAPI loot) {
        if (loot == null || !inSuperior(source)) return;
        for (var stack : loot.getStacksCopy()) {
            var data = stack.getSpecialDataIfSpecial();
            if (data == null) continue;
            var model = SuperiorColonyItem.upgradeFor(data.getId());
            if (model == null) continue;
            loot.addSpecial(new SpecialItemData(model.id, data.getData()), stack.getSize());
            loot.removeStack(stack);
        }
    }

    static int stationWidth(SuperiorHistory h) {
        return switch (h.past()) {
            case COMMERCIAL -> h.rank() == 0 ? 94 : 32;
            case MILITARY -> h.rank() == 0 ? 104 : 76;
            case PARK -> 36;
            case QUARANTINE -> 58;
            case PENAL -> 82;
            case AGRICULTURE -> 66;
            default -> h.rank() == 0 ? 72 : 46;
        };
    }

    static Site site(SuperiorHistory h) {
        boolean hub = h.rank() == 0;
        return switch (h.past()) {
            case MINING -> new Site(MINE, hub ? "Ore Exchange" : "Mine", "Haulage", IN_ASTEROID_BELT,
                    List.of("tarsus_Standard", "buffalo_Standard", "mule_Standard", "crig_Standard"));
            case SURVEY -> new Site(LAB, hub ? "Survey Institute" : "Observatory", "Survey", OUTER_SYSTEM,
                    List.of("shepherd_Frontier", "venture_Exploration", "wayfarer_Standard", "apogee_Balanced"));
            case EVACUATION -> new Site(HAB, hub ? "Evacuation Center" : "Transit Camp", "Relief", JUMP_ORBIT,
                    List.of("nebula_Standard", "mudskipper_Standard", "valkyrie_Elite"));
            case FUEL -> new Site(MINE, hub ? "Fuel Works" : "Fuel Depot", "Tankers", GAS_GIANT_ORBIT,
                    List.of("dram_Light", "phaeton_Standard"));
            case COMMERCIAL -> new Site(HAB, hub ? "Free Port" : "Bonded Warehouse", "Freight", JUMP_ORBIT,
                    List.of("colossus_Standard", "gemini_Standard", "buffalo_Standard", "cerberus_Standard"));
            case PARADISE -> new Site(HAB, hub ? "Grand Hotel" : "Passenger Terminal", "Excursions", JUMP_ORBIT,
                    List.of("starliner_Standard", "nebula_Standard", "kite_Standard"));
            case MILITARY -> new Site(HAB, hub ? "Naval Arsenal" : "Picket Station", "Patrol", JUMP_ORBIT,
                    List.of("enforcer_Escort", "lasher_Standard", "vigilance_Standard", "wolf_Assault"));
            case PARK -> new Site(LAB, "Natural Park Ranger Station", "Park Service", PLANET_ORBIT,
                    List.of("shepherd_Frontier", "kite_Standard", "wayfarer_Standard"));
            case QUARANTINE -> new Site(LAB, "Quarantine Station", "Medical", JUMP_ORBIT,
                    List.of("mudskipper_Standard", "nebula_Standard", "shepherd_Frontier"));
            case PENAL -> new Site(HAB, "Penal Colony Guard Station", "Corrections", PLANET_ORBIT,
                    List.of("valkyrie_Elite", "mudskipper_Standard", "enforcer_Escort"));
            case AGRICULTURE -> new Site(HAB, "Grain Terminal", "Grain", JUMP_ORBIT,
                    List.of("colossus_Standard", "tarsus_Standard", "buffalo_Standard"));
        };
    }

    static final String HISTORY = "$chief_navigator_superior_history";
    private final Map<String, List<String>> descriptions = new HashMap<>();
    private final EnumSet<SuperiorHistory.Past> rewarded = EnumSet.noneOf(SuperiorHistory.Past.class);
    private final Random prose;

    SuperiorSalvage(String seed) {
        prose = new Random(0x50524f5345L ^ seed.hashCode());
    }

    // Draw without replacement within each role. Save the id on the actual entity.
    String description(SuperiorHistory history, boolean world) {
        String role = world ? "world" : history.rank() == 0 ? "hub" : "outpost";
        return draw(history.past().name().toLowerCase(Locale.ROOT) + "_" + role, role.equals("outpost") ? 12 : 6);
    }

    String draw(String pool, int count) {
        String prefix = "chief_navigator_superior_" + pool + "_";
        var choices = descriptions.computeIfAbsent(prefix, key -> new ArrayList<>());
        if (choices.isEmpty()) {
            for (int i = 1; i <= count; i++) choices.add(prefix + i);
            Collections.shuffle(choices, prose);
        }
        return choices.remove(choices.size() - 1);
    }

    void populate(StarSystemAPI system, SuperiorHistory h, Random random, boolean saved) {
        Site spec = site(h);
        var memory = system.getMemoryWithoutUpdate();
        memory.set(HISTORY, h.past().name());
        memory.set("$chief_navigator_superior_hub", h.hub());
        PlanetAPI anchor = h.anchor(system);
        if (!saved) {
            if (h.past() == AGRICULTURE) {
                var hazards = new ArrayList<>(List.of(Conditions.HIGH_GRAVITY, Conditions.INIMICAL_BIOSPHERE,
                        Conditions.EXTREME_WEATHER));
                Collections.shuffle(hazards, random);
                for (int i = 0; i < hazards.size(); i++) {
                    var world = i == 0 ? anchor : (PlanetAPI) system.getEntityById(system.getOptionalUniqueId() + "_farm_" + i);
                    cultivate(world, hazards.get(i), random);
                }
            } else landscape(anchor, h, random);
        }
        boolean hub = h.rank() == 0;
        String name = h.hub() + " " + spec.title() + (hub ? "" : " " + h.rank());
        EntityLocation loc = null;
        if (h.past() == MILITARY || h.past() == COMMERCIAL || (h.past() == EVACUATION && !hub))
            loc = prefer(system, random, JUMP_ORBIT, 300f);
        if (loc == null && anchor != null)
            loc = BaseThemeGenerator.createLocationAtRandomGap(random, anchor, 300f);
        if (loc == null) loc = BaseThemeGenerator.pickCommonLocation(random, system, 300f, true, null);
        // The stock salvage helper fixes every station sprite at 40 units.
        // Use the sized entity overload, retaining its stock salvage and sensor spec.
        int width = stationWidth(h);
        var site = system.addCustomEntity(system.getOptionalUniqueId() + "_salvage_0", name,
                spec.type(), Factions.NEUTRAL, width * 0.65f, width, width);
        site.setSensorProfile(1f);
        site.setDiscoverable(true);
        site.getMemoryWithoutUpdate().set(MemFlags.SALVAGE_SEED, random.nextLong());
        site.getDetectedRangeMod().modifyFlat("gen",
                SalvageEntityGeneratorOld.getSalvageSpec(spec.type()).getDetectionRange());
        place(site, system, random, 0, spec.type(), loc);
        SuperiorDescriptions.assign(site, description(h, false));
        if (hub && rewarded.add(h.past())) {
            for (var model : SuperiorColonyItem.Model.values()) {
                if (model.past != h.past()) continue;
                var cargo = Global.getFactory().createCargo(true);
                cargo.addSpecial(new SpecialItemData(model.id, null), 1f);
                BaseSalvageSpecial.addExtraSalvage(site, cargo);
            }
        }

        int wrecks = h.past() == PARK ? 1 : (hub ? 2 : 1) + random.nextInt(2);
        for (int i = 1; i <= wrecks; i++) {
            float sMods = DerelictShipEntityPlugin.getDefaultSModProb();
            var ship = i == 1 ? null : DerelictShipEntityPlugin.createRandom(Factions.INDEPENDENT,
                    h.past() == MILITARY ? DerelictShipEntityPlugin.DerelictType.SMALL
                            : DerelictShipEntityPlugin.DerelictType.CIVILIAN, random, sMods);
            if (ship == null) {
                var pool = spec.variants();
                ship = DerelictShipEntityPlugin.createVariant(pool.get(random.nextInt(pool.size())), random, sMods);
                ship.ship.shipName = h.hub() + " " + spec.branch() + " " + (h.rank() + 1);
                ship.ship.nameAlwaysKnown = true;
            }
            EntityLocation wreckLoc = i == 1 ? prefer(system, random, spec.wreckOrbit(), 120f) : null;
            addSite(system, random, i, Entities.WRECK, ship, wreckLoc);
        }
        if (hub && h.past() == MILITARY)
            addSite(system, random, 4, Entities.WEAPONS_CACHE, null, null);
        if (hub && h.past() == COMMERCIAL)
            addSite(system, random, 4, Entities.SUPPLY_CACHE, null, null);
        if (h.past() == QUARANTINE || h.past() == PENAL) {
            for (int i = 0; i < 6; i++) {
                var satellite = system.getEntityById(system.getOptionalUniqueId() + "_ring_" + i);
                if (satellite == null) break;
                if (i % 2 != 0) continue;
                var post = addSite(system, random, 5 + i, h.past() == PENAL ? Entities.WEAPONS_CACHE_SMALL
                        : Entities.SUPPLY_CACHE_SMALL, null, BaseThemeGenerator.createLocationAtRandomGap(random, satellite, 100f));
                post.setName(h.hub() + (h.past() == PENAL ? " Guard Post " : " Inspection Post ") + (1 + i / 2));
            }
        }
    }

    private void cultivate(PlanetAPI planet, String hazard, Random random) {
        var market = planet.getMarket();
        for (var id : List.of(Conditions.FARMLAND_POOR, Conditions.FARMLAND_ADEQUATE, Conditions.FARMLAND_RICH,
                Conditions.FARMLAND_BOUNTIFUL, Conditions.MILD_CLIMATE, Conditions.LOW_GRAVITY,
                Conditions.HIGH_GRAVITY, Conditions.INIMICAL_BIOSPHERE, Conditions.EXTREME_WEATHER)) {
            if (market.hasCondition(id)) market.removeCondition(id);
        }
        if (!market.hasCondition(Conditions.HABITABLE)) market.addCondition(Conditions.HABITABLE);
        String farm = random.nextBoolean() ? Conditions.FARMLAND_BOUNTIFUL : Conditions.FARMLAND_RICH;
        market.getSpecificCondition(market.addCondition(farm)).setSurveyed(false);
        market.getSpecificCondition(market.addCondition(hazard)).setSurveyed(true);
        market.reapplyConditions();
        SuperiorDescriptions.assign(planet, draw("agriculture_" + hazard, 2));
    }

    private void landscape(PlanetAPI planet, SuperiorHistory h, Random random) {
        if (planet == null || planet.isGasGiant()) return;
        if (h.past() == PENAL || h.past() == QUARANTINE) {
            OdysseyExpanseSystem.ensureRuins(planet, Conditions.RUINS_EXTENSIVE);
            SuperiorDescriptions.assign(planet, description(h, true));
        } else if (h.rank() == 0 && (h.past() == PARK || h.past() == PARADISE)) {
            var market = planet.getMarket();
            for (String id : List.of(Conditions.RUINS_SCATTERED, Conditions.RUINS_WIDESPREAD,
                    Conditions.RUINS_EXTENSIVE, Conditions.RUINS_VAST, Conditions.POLLUTION,
                    Conditions.EXTREME_WEATHER, Conditions.INIMICAL_BIOSPHERE)) {
                if (market.hasCondition(id)) market.removeCondition(id);
            }
            if (!market.hasCondition(Conditions.MILD_CLIMATE)) market.addCondition(Conditions.MILD_CLIMATE);
            if (h.past() == PARADISE)
                OdysseyExpanseSystem.ensureRuins(planet, random.nextBoolean() ? Conditions.RUINS_EXTENSIVE : Conditions.RUINS_VAST);
            SuperiorDescriptions.assign(planet, description(h, true));
            market.reapplyConditions();
        } else if (h.past() == EVACUATION || random.nextFloat() < (h.rank() == 0 ? 0.75f : 0.35f)) {
            OdysseyExpanseSystem.ensureRuins(planet, h.rank() == 0 ? Conditions.RUINS_EXTENSIVE
                    : random.nextBoolean() ? Conditions.RUINS_SCATTERED : Conditions.RUINS_WIDESPREAD);
        }
    }

    private static EntityLocation prefer(StarSystemAPI system, Random random, LocationType type, float gap) {
        var weights = new LinkedHashMap<LocationType, Float>();
        weights.put(type, 1f);
        return BaseThemeGenerator.getLocations(random, system, gap, weights).pick();
    }

    private static SectorEntityToken addSite(StarSystemAPI system, Random random, int index,
                                             String type, Object params, EntityLocation loc) {
        if (loc == null) loc = BaseThemeGenerator.pickAnyLocation(random, system, 100f, null);
        var entity = BaseThemeGenerator.addSalvageEntity(random, system, type, Factions.NEUTRAL, params);
        entity.setId(system.getOptionalUniqueId() + "_salvage_" + index);
        entity.setDiscoverable(true);
        place(entity, system, random, index, type, loc);
        return entity;
    }

    private static void place(SectorEntityToken entity, StarSystemAPI system, Random random,
                              int index, String type, EntityLocation loc) {
        if (loc != null) BaseThemeGenerator.setEntityLocation(entity, loc, type);
        else entity.setCircularOrbit(system.getCenter(), 360f * random.nextFloat(),
                23000f + 1200f * index, 900f + 60f * index);
    }
}
