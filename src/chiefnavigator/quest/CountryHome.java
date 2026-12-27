package chiefnavigator.quest;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.BattleAPI;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.CampaignEventListener.FleetDespawnReason;
import com.fs.starfarer.api.campaign.FleetAssignment;
import com.fs.starfarer.api.campaign.FleetDataAPI;
import com.fs.starfarer.api.campaign.SectorEntityToken;
import com.fs.starfarer.api.campaign.StarSystemAPI;
import com.fs.starfarer.api.campaign.TextPanelAPI;
import com.fs.starfarer.api.campaign.comm.IntelInfoPlugin;
import com.fs.starfarer.api.campaign.econ.MarketAPI;
import com.fs.starfarer.api.campaign.listeners.FleetEventListener;
import com.fs.starfarer.api.campaign.rules.MemoryAPI;
import com.fs.starfarer.api.combat.BaseEveryFrameCombatPlugin;
import com.fs.starfarer.api.combat.CombatEngineAPI;
import com.fs.starfarer.api.combat.CombatFleetManagerAPI;
import com.fs.starfarer.api.combat.ShipVariantAPI;
import com.fs.starfarer.api.fleet.FleetMemberAPI;
import com.fs.starfarer.api.fleet.FleetMemberType;
import com.fs.starfarer.api.impl.campaign.DerelictShipEntityPlugin.DerelictShipData;
import com.fs.starfarer.api.impl.campaign.DModManager;
import com.fs.starfarer.api.impl.campaign.ids.Entities;
import com.fs.starfarer.api.impl.campaign.ids.HullMods;
import com.fs.starfarer.api.impl.campaign.skills.FieldRepairsScript;
import com.fs.starfarer.api.impl.campaign.ids.Factions;
import com.fs.starfarer.api.impl.campaign.procgen.themes.BaseThemeGenerator;
import com.fs.starfarer.api.impl.campaign.rulecmd.salvage.special.ShipRecoverySpecial.PerShipData;
import com.fs.starfarer.api.impl.campaign.rulecmd.salvage.special.ShipRecoverySpecial.ShipCondition;
import com.fs.starfarer.api.impl.campaign.rulecmd.salvage.special.ShipRecoverySpecial.ShipRecoverySpecialData;
import com.fs.starfarer.api.impl.campaign.ids.MemFlags;
import com.fs.starfarer.api.impl.campaign.ids.Submarkets;
import com.fs.starfarer.api.impl.campaign.ids.Tags;
import com.fs.starfarer.api.impl.campaign.intel.BaseIntelPlugin;
import com.fs.starfarer.api.input.InputEventAPI;
import com.fs.starfarer.api.loading.VariantSource;
import com.fs.starfarer.api.mission.FleetSide;
import com.fs.starfarer.api.ui.SectorMapAPI;
import com.fs.starfarer.api.ui.TooltipMakerAPI;
import com.fs.starfarer.api.util.Misc;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.Set;
import org.lwjgl.util.vector.Vector2f;

/**
 * Country Home in the campaign. Menelaus designed it at Pagasae, from Threat technology, to
 * destroy the Threat swarm nexus Tetsu Kannon; the HEF took it. It joins Voss's final
 * fleet at the Drifting Wall (HefArmadaYard.gatherFinal).
 *
 * Daud's stand-down starts the ROGUE_AFTER_DAYS countdown. When it expires, Country Home
 * leaves the armada. Menelaus asks for the player, and some time after his briefing it is found in
 * Anatolia inside a Starving Threat fleet. This class is also that mission's Intel entry.
 *
 * No script of its own: HegemonyExpeditionQuest.sync calls sync() about once a second.
 */
public final class CountryHome extends BaseIntelPlugin {
    public static final String HULL_ID = "chief_navigator_country_home";
    static final String VARIANT_ID = "chief_navigator_country_home_Standard";
    static final String AI_VARIANT_ID = "chief_navigator_country_home_Assault";
    static final String SHIP_NAME = "Country Home";
    static final String FLEET_ID = "chief_navigator_country_home_rogue";

    /** Sector memory. */
    static final String PEACE_SINCE = "$chief_navigator_country_home_peace_since";
    static final String ROGUE = "$chief_navigator_country_home_rogue_v1";
    static final String BRIEFED_AT = "$chief_navigator_country_home_briefed_at";
    static final String FOUND = "$chief_navigator_country_home_found_v1";
    static final String DESTROYED = "$chief_navigator_country_home_neutralized_v1";

    static final String WRECK_CREATED = "$chief_navigator_country_home_wreck_v1";
    static final String WRECK_ID = "chief_navigator_country_home_wreck";

    static final float ROGUE_AFTER_DAYS = 30f;
    static final float SEARCH_DAYS = 15f;
    /** OdysseyPredatorScript's Second Strike: twelve Starving Threat ships of every role. */
    private static final int ESCORT_TIER = 1;

    public CountryHome() { }

    private static MemoryAPI sector() {
        return Global.getSector().getMemoryWithoutUpdate();
    }

    private static float daysSince(String key) {
        return Global.getSector().getClock().getElapsedDaysSince(sector().getLong(key));
    }

    private static void stamp(String key) {
        sector().set(key, Global.getSector().getClock().getTimestamp());
    }

    // ----- The ship ----------------------------------------------------------------------

    static boolean isCountryHome(FleetMemberAPI member) {
        return member != null && member.getHullSpec() != null
                && HULL_ID.equals(member.getHullSpec().getBaseHullId());
    }

    static FleetMemberAPI findIn(CampaignFleetAPI fleet) {
        return fleet == null ? null : findShip(fleet.getFleetData());
    }

    private static FleetMemberAPI findShip(FleetDataAPI ships) {
        if (ships == null) return null;
        for (FleetMemberAPI member : ships.getMembersListCopy()) {
            if (isCountryHome(member)) return member;
        }
        return null;
    }

    public static boolean playerHasShip() {
        return findIn(Global.getSector().getPlayerFleet()) != null || storedShip() != null;
    }

    private static FleetMemberAPI storedShip() {
        FleetMemberAPI member = findShip(FobIthacaStorageDialog.peekStoredShips(OdysseyExpanseSystem.getFobIthaca()));
        if (member != null) return member;
        var yard = HefSiteDefense.findInPagasae(OdysseyExpanseSystem.PAGASAE_SHIPYARD_ID);
        member = findShip(FobIthacaStorageDialog.peekStoredShips(yard));
        if (member != null) return member;
        // Troy's anchorage is deliberately outside the economy.
        var troy = TroyArrivalScript.findDepartureStation(
                OdysseyExpanseSystem.findSystemById(TroyArrivalScript.SYSTEM_ID));
        if (troy != null && (member = storedAt(troy.getMarket())) != null) return member;
        var economy = Global.getSector().getEconomy();
        if (economy != null) {
            for (MarketAPI market : economy.getMarketsCopy()) {
                member = storedAt(market);
                if (member != null) return member;
            }
        }
        return null;
    }

    private static FleetMemberAPI storedAt(MarketAPI market) {
        var storage = market == null ? null : market.getSubmarket(Submarkets.SUBMARKET_STORAGE);
        var cargo = storage == null ? null : storage.getCargoNullOk();
        return cargo == null ? null : findShip(cargo.getMothballedShips());
    }

    /** Repair the unique recovered ship once on load, including crew damage rolled before automation. */
    public static void reconcileRecoveredShip() {
        FleetMemberAPI member = findIn(Global.getSector().getPlayerFleet());
        if (member == null && sector().getBoolean(WRECK_CREATED)) member = storedShip();
        if (member == null || member.getVariant() == null) return;
        ShipVariantAPI original = member.getVariant();
        ShipVariantAPI fit = null;
        if (!original.hasHullMod(HullMods.AUTOMATED) && !original.getSuppressedMods().contains(HullMods.AUTOMATED)) {
            fit = original.clone();
            fit.addMod(HullMods.AUTOMATED);
        }
        // Use the same exclusion as vanilla's DModManager.removeUnsuitedMods.
        for (String id : original.getHullMods()) {
            var mod = DModManager.getMod(id);
            if (mod == null || !mod.hasTag(Tags.HULLMOD_DMOD) || !mod.hasTag(Tags.HULLMOD_NOT_AUTO)) continue;
            if (fit == null) fit = original.clone();
            DModManager.removeDMod(fit, id);
        }
        if (fit == null) return;
        if (fit.getHullSpec().isDefaultDHull() && DModManager.getNumNonBuiltInDMods(fit) == 0) {
            FieldRepairsScript.restoreToNonDHull(fit);
        }
        fit.setSource(VariantSource.REFIT);
        member.setVariant(fit, false, true);
    }

    static boolean isRogue() {
        return sector().getBoolean(ROGUE);
    }

    /** Built as authored, at full readiness; tagged so vanilla's inflater leaves it alone. */
    static FleetMemberAPI addTo(CampaignFleetAPI fleet) {
        ShipVariantAPI variant = Global.getSettings().getVariant(AI_VARIANT_ID).clone();
        variant.setSource(VariantSource.REFIT);
        variant.addTag(Tags.TAG_NO_AUTOFIT);
        // Only the hostile copy skips the ordinary post-battle roll.
        variant.addTag(Tags.VARIANT_UNBOARDABLE);
        FleetMemberAPI member = Global.getFactory().createFleetMember(FleetMemberType.SHIP, variant);
        member.setShipName(SHIP_NAME);
        fleet.getFleetData().addFleetMember(member);
        member.getRepairTracker().setCR(member.getRepairTracker().getMaxCR());
        return member;
    }

    /**
     * Puts Country Home on the field if the enemy admiral has kept it in reserve. Added on a
     * battle's first frame; removes itself after one check.
     */
    static final class Deployment extends BaseEveryFrameCombatPlugin {
        static final float WAIT = 8f;
        private final CombatEngineAPI engine;
        private float elapsed = 0f;

        Deployment(CombatEngineAPI engine) {
            this.engine = engine;
        }

        static void addIfNeeded(CombatEngineAPI engine, BattleAPI battle) {
            if (battle == null || battle.getNonPlayerSide() == null) return;
            for (CampaignFleetAPI fleet : battle.getNonPlayerSide()) {
                if (findIn(fleet) == null) continue;
                engine.addPlugin(new Deployment(engine));
                return;
            }
        }

        @Override
        public void advance(float amount, List<InputEventAPI> events) {
            if (engine.isPaused()) return;
            elapsed += amount;
            if (elapsed < WAIT) return;
            engine.removePlugin(this);
            CombatFleetManagerAPI enemy = engine.getFleetManager(FleetSide.ENEMY);
            if (engine.isCombatOver() || enemy == null) return;
            for (FleetMemberAPI member : enemy.getReservesCopy()) {
                if (!isCountryHome(member)) continue;
                enemy.spawnFleetMember(member, new Vector2f(0f, engine.getMapHeight() * 0.44f), 270f, 1.5f);
                return;
            }
        }
    }

    /** Losing the carrier is sufficient, even if the rest of the armada gets away. */
    static void onBattle(BattleAPI battle) {
        if (sector().getBoolean(WRECK_CREATED)) return;
        for (CampaignFleetAPI fleet : battle.getNonPlayerSideSnapshot()) {
            if (!OdysseyStrandedFleetsScript.HEGEMONY_FLEET_ID.equals(fleet.getId())
                    && !FLEET_ID.equals(fleet.getId())) continue;
            FleetDataAPI data = fleet.getFleetData();
            if (data == null || findShip(data) != null) continue;
            var before = data.getSnapshot();
            if (before != null && before.stream().anyMatch(CountryHome::isCountryHome)) {
                dropWreck(Global.getSector().getPlayerFleet());
                return;
            }
        }
    }

    private static void dropWreck(SectorEntityToken anchor) {
        if (sector().getBoolean(WRECK_CREATED) || anchor == null || anchor.getContainingLocation() == null) return;
        var location = anchor.getContainingLocation();
        if (location.getEntityById(WRECK_ID) != null || playerHasShip()) {
            sector().set(WRECK_CREATED, true);
            return;
        }
        PerShipData ship = new PerShipData(VARIANT_ID, ShipCondition.GOOD, 0f);
        ship.shipName = SHIP_NAME;
        ship.nameAlwaysKnown = true;
        ShipRecoverySpecialData recovery = new ShipRecoverySpecialData(null);
        recovery.addShip(ship.clone());
        SectorEntityToken wreck = BaseThemeGenerator.addSalvageEntity(location, Entities.WRECK,
                Factions.NEUTRAL, new DerelictShipData(ship, false));
        wreck.setId(WRECK_ID);
        wreck.setName(SHIP_NAME);
        Misc.setSalvageSpecial(wreck, recovery);
        Vector2f point = OrionSeededPatrols.offset(anchor.getLocation(), anchor.getFacing(), anchor.getRadius() + 120f);
        wreck.setFixedLocation(point.x, point.y);
        wreck.setDiscoverable(null);
        wreck.setSensorProfile(null);
        Misc.makeImportant(wreck, WRECK_ID);
        sector().set(WRECK_CREATED, true);
    }

    // ----- Going rogue -------------------------------------------------------------------

    static void sync() {
        MemoryAPI memory = sector();
        // Finished battles in older saves have no remaining fleet snapshot.
        if (!memory.getBoolean(WRECK_CREATED)) {
            if (memory.getBoolean(DESTROYED)) {
                var anatolia = OdysseyExpanseSystem.findSystemById(OdysseyExpanseSystem.DEVOURED_REACH_ID);
                if (anatolia != null) dropWreck(anatolia.getCenter());
            } else if (memory.getBoolean(HegemonyExpeditionQuest.DEFEATED)
                    && memory.getBoolean(HefArmadaYard.COUNTRY_HOME_JOINED) && !isRogue()) {
                dropWreck(DriftingWallEncounter.find());
            }
        }
        if (memory.getBoolean(DESTROYED)) return;
        if (memory.getBoolean(ROGUE)) {
            if (!memory.getBoolean(FOUND) && memory.contains(BRIEFED_AT)
                    && daysSince(BRIEFED_AT) >= SEARCH_DAYS) {
                appearInAnatolia();
            }
            return;
        }
        CampaignFleetAPI armada = HefBattleReinforcements.findArmada();
        FleetMemberAPI ship = findIn(armada);
        // Migrate an older armada without changing the clean recovery variant.
        if (ship != null && ship.getVariant() != null && !ship.getVariant().hasTag(Tags.VARIANT_UNBOARDABLE)
                && !TroyArrivalScript.isFleetBusyForMutation(armada)) {
            var enemy = ship.getVariant().clone();
            enemy.setSource(VariantSource.REFIT);
            enemy.addTag(Tags.VARIANT_UNBOARDABLE);
            ship.setVariant(enemy, false, true);
        }
        if (ship == null || !isVossAtPeace()) {
            memory.unset(PEACE_SINCE);
            return;
        }
        if (!memory.contains(PEACE_SINCE)) stamp(PEACE_SINCE);
        if (daysSince(PEACE_SINCE) < ROGUE_AFTER_DAYS) return;
        // Menelaus has no time for it while the Threat are at Ithaca's walls.
        if (MenelausTrial.isFinalLaborActive() || TroyArrivalScript.isFleetBusyForMutation(armada)
                || isPlayerNear(armada, 5000f)) return;
        armada.getFleetData().removeFleetMember(ship);
        armada.getFleetData().sort();
        armada.forceSync();
        memory.set(ROGUE, true);
        CountryHome intel = new CountryHome();
        intel.setImportant(Boolean.TRUE);
        Global.getSector().getIntelManager().addIntel(intel, false, null);
    }

    /** Only Daud's order starts the countdown. */
    static boolean isVossAtPeace() {
        return HegemonyExpeditionQuest.isStoodDown();
    }

    static boolean isPlayerNear(SectorEntityToken entity, float range) {
        CampaignFleetAPI player = Global.getSector().getPlayerFleet();
        return player != null && player.getContainingLocation() == entity.getContainingLocation()
                && Misc.getDistance(player.getLocation(), entity.getLocation()) < range;
    }

    /** Menelaus has something to say about it (rules.csv). */
    public static boolean canBrief() {
        return Global.getSector() != null && isRogue()
                && !sector().contains(BRIEFED_AT) && !sector().getBoolean(DESTROYED);
    }

    public static boolean brief(TextPanelAPI text) {
        if (!canBrief()) return false;
        stamp(BRIEFED_AT);
        CountryHome intel = findIntel();
        if (intel != null) intel.sendUpdateIfPlayerHasIntel("briefed", text);
        return true;
    }

    private static void appearInAnatolia() {
        StarSystemAPI anatolia = OdysseyExpanseSystem.findSystemById(OdysseyExpanseSystem.DEVOURED_REACH_ID);
        if (anatolia == null || anatolia.getEntityById(FLEET_ID) != null) return;
        Random random = new Random();
        SectorEntityToken target = OdysseyExpanseSystem.getDevouredWorld(random.nextInt(3));
        if (target == null) target = anatolia.getEntityById(OdysseyExpanseSystem.DEVOURED_RING_ID);
        if (target == null) target = anatolia.getCenter();
        if (isPlayerNear(target, 5000f)) return;

        CampaignFleetAPI fleet = Global.getFactory().createEmptyFleet(Factions.THREAT, SHIP_NAME, true);
        fleet.setId(FLEET_ID);
        fleet.setName(SHIP_NAME);
        fleet.setNoFactionInName(true);
        fleet.setTransponderOn(false);
        FleetMemberAPI ship = addTo(fleet);
        OdysseyPredatorScript.addStrikeRoster(fleet, ESCORT_TIER);
        fleet.getFleetData().setFlagship(ship);
        fleet.getFleetData().setSyncNeeded();
        fleet.getFleetData().syncIfNeeded();

        anatolia.addEntity(fleet);
        Vector2f location = OrionSeededPatrols.offset(target.getLocation(), random.nextFloat() * 360f,
                target.getRadius() + 500f);
        fleet.setLocation(location.x, location.y);
        OdysseyPredatorScript.configureStarvingThreatIdentity(fleet);
        EncounterCombatChatter.configure(fleet, SHIP_NAME);
        fleet.setNoAutoDespawn(true);
        fleet.setAbortDespawn(true);
        MemoryAPI memory = fleet.getMemoryWithoutUpdate();
        memory.set(MemFlags.MEMORY_KEY_MAKE_HOSTILE, true);
        memory.set(MemFlags.MEMORY_KEY_MAKE_AGGRESSIVE, true);
        memory.set(MemFlags.MEMORY_KEY_NO_REP_IMPACT, true);
        memory.set(MemFlags.MEMORY_KEY_NO_SHIP_RECOVERY, true);
        memory.set(MemFlags.MEMORY_KEY_NO_JUMP, true);
        fleet.addAssignment(FleetAssignment.ORBIT_AGGRESSIVE, target, 1000000f,
                "gathering the swarms at " + target.getName());
        fleet.addEventListener(new DefeatListener());
        sector().set(FOUND, true);
        CountryHome intel = findIntel();
        if (intel != null) intel.sendUpdateIfPlayerHasIntel("found", null);
    }

    static final class DefeatListener implements FleetEventListener {
        @Override
        public void reportBattleOccurred(CampaignFleetAPI fleet, CampaignFleetAPI winner, BattleAPI battle) {
            if (fleet == null || findIn(fleet) != null) return;
            // What is left of the escort is an ordinary Starving Threat fleet.
            dropWreck(fleet);
            fleet.setNoAutoDespawn(false);
            fleet.setAbortDespawn(false);
            onDestroyed();
        }

        @Override
        public void reportFleetDespawnedToListener(CampaignFleetAPI fleet, FleetDespawnReason reason, Object param) {
            if (reason == FleetDespawnReason.DESTROYED_BY_BATTLE) {
                dropWreck(fleet);
                onDestroyed();
            }
        }
    }

    static void onDestroyed() {
        if (sector().getBoolean(DESTROYED)) return;
        sector().set(DESTROYED, true);
        CountryHome intel = findIntel();
        if (intel != null) {
            intel.sendUpdateIfPlayerHasIntel("completed", false);
            intel.endAfterDelay();
        }
    }

    // ----- Intel -------------------------------------------------------------------------

    private static CountryHome findIntel() {
        for (IntelInfoPlugin item : new ArrayList<IntelInfoPlugin>(
                Global.getSector().getIntelManager().getIntel(CountryHome.class))) {
            if (!item.isEnded() && !item.isEnding()) return (CountryHome) item;
        }
        return null;
    }

    static String status() {
        if (sector().getBoolean(DESTROYED)) return "Country Home is destroyed";
        if (sector().getBoolean(FOUND)) return "Destroy Country Home in Anatolia";
        return sector().contains(BRIEFED_AT) ? "Menelaus is searching for Country Home"
                : "Speak to Menelaus at FOB Ithaca";
    }

    @Override
    public void createIntelInfo(TooltipMakerAPI info, ListInfoMode mode) {
        info.addPara(getName(), getTitleColor(mode), 0f);
        info.addPara(status(), 3f, sector().getBoolean(DESTROYED) ? Misc.getPositiveHighlightColor()
                : Misc.getHighlightColor(), status());
    }

    @Override
    public void createSmallDescription(TooltipMakerAPI info, float width, float height) {
        if (sector().getBoolean(DESTROYED)) {
            info.addPara("Country Home has been destroyed.", 10f);
        } else if (sector().getBoolean(FOUND)) {
            info.addPara("Menelaus has found Country Home in %s, surrounded by Starving Threat. "
                    + "Destroy it.", 10f, Misc.getTextColor(), Misc.getHighlightColor(), "Anatolia");
        } else if (sector().contains(BRIEFED_AT)) {
            info.addPara("Menelaus designed Country Home from Threat technology to destroy the swarm "
                    + "nexus Tetsu Kannon. It has broken away from the expedition, and Menelaus is "
                    + "searching the Orion Knot for it.", 10f);
        } else {
            info.addPara("A battlecarrier has left the Expeditionary Armada on its own. %s wants to see "
                    + "you at %s.", 10f, Misc.getTextColor(), Misc.getHighlightColor(),
                    "Menelaus", "FOB Ithaca");
        }
    }

    @Override
    public SectorEntityToken getMapLocation(SectorMapAPI map) {
        if (sector().getBoolean(DESTROYED)) return null;
        if (!sector().contains(BRIEFED_AT)) return OdysseyExpanseSystem.getFobIthaca();
        if (!sector().getBoolean(FOUND)) return null;
        StarSystemAPI anatolia = OdysseyExpanseSystem.findSystemById(OdysseyExpanseSystem.DEVOURED_REACH_ID);
        if (anatolia == null) return null;
        SectorEntityToken fleet = anatolia.getEntityById(FLEET_ID);
        return fleet == null ? anatolia.getCenter() : fleet;
    }

    @Override
    public Set<String> getIntelTags(SectorMapAPI map) {
        Set<String> tags = super.getIntelTags(map);
        tags.add(Tags.INTEL_MISSIONS);
        tags.add(Tags.INTEL_ACCEPTED);
        return tags;
    }

    @Override
    public String getName() {
        return "Country Home" + (sector().getBoolean(DESTROYED) ? " - Complete" : "");
    }

    @Override
    public String getIcon() {
        return Global.getSettings().getSpriteName("characters", "chief_navigator_menelaus");
    }
}
