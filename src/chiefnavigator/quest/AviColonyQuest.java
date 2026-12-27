package chiefnavigator.quest;

import chiefnavigator.campaign.DevouredRingEntityPlugin;
import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.CargoAPI;
import com.fs.starfarer.api.campaign.TextPanelAPI;
import com.fs.starfarer.api.campaign.rules.MemoryAPI;
import com.fs.starfarer.api.characters.PersonAPI;
import com.fs.starfarer.api.fleet.FleetMemberAPI;
import com.fs.starfarer.api.impl.campaign.ids.Commodities;
import com.fs.starfarer.api.impl.campaign.ids.Factions;
import com.fs.starfarer.api.impl.campaign.rulecmd.AddRemoveCommodity;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Random;

/** Avi's two mutually exclusive contracts at FOB Ithaca. */
public final class AviColonyQuest {
    public static final String CAPTURED = "$chief_navigator_avi_captured_v1";
    public static final String RECRUITED = "$chief_navigator_avi_recruited_v1";
    public static final String EXPEDITION_SENT = "$chief_navigator_avi_expedition_sent_v1";
    static final String RELEASED = "$chief_navigator_peregrinus_released_v1";
    static final String GREETINGS = "$chief_navigator_avi_greetings_v1";

    private static final String[] CARGO = {Commodities.CREW, Commodities.SUPPLIES, Commodities.FUEL,
            Commodities.HEAVY_MACHINERY, Commodities.PARTS};
    private static final int[] COST = {1000, 1000, 1000, 100, 60};
    private static final String[] CRUISERS = {"apogee", "venture"};
    private static final String[] FREIGHTERS = {"buffalo", "tarsus", "colossus"};

    private AviColonyQuest() { }

    // Retired Cambra capture hooks retained for older callers.
    public static boolean isCapturable() { return false; }
    public static boolean capture() { return false; }

    private static MemoryAPI memory() {
        return Global.getSector().getMemoryWithoutUpdate();
    }

    public static boolean isCaptured() {
        return Global.getSector() != null && memory().getBoolean(CAPTURED);
    }

    public static boolean isRecruited() {
        return Global.getSector() != null && memory().getBoolean(RECRUITED);
    }

    public static boolean isExpeditionSent() {
        return Global.getSector() != null && memory().getBoolean(EXPEDITION_SENT);
    }

    public static boolean isAtIthaca() {
        return isCaptured() && memory().getBoolean(HegemonyExpeditionQuest.DONE)
                && !memory().getBoolean(HegemonyExpeditionQuest.AVI_KILLED)
                && !isRecruited() && !isExpeditionSent();
    }

    static void arrest() {
        if (memory().getBoolean(HegemonyExpeditionQuest.AVI_KILLED)) return;
        memory().set(CAPTURED, true);
        FobIthacaContacts.getOrCreateMurataniAvi();
    }

    public static boolean vossAlive() {
        return !memory().getBoolean(HegemonyExpeditionQuest.VOSS_KILLED);
    }

    /** Draw without replacement. Save the return-only line for a later visit in the same draw. */
    public static int greeting(Random random, int count, int returnOnly) {
        if (count < 2 || count > 31 || returnOnly < 0 || returnOnly >= count) {
            throw new IllegalArgumentException("Invalid brig greeting set");
        }
        boolean first = !memory().contains(GREETINGS);
        int all = (1 << count) - 1;
        int bag = memory().getInt(GREETINGS) & all;
        if (bag == 0) bag = all;
        int eligible = first ? bag & ~(1 << returnOnly) : bag;
        int pick = random.nextInt(Integer.bitCount(eligible));
        while (pick-- > 0) eligible &= eligible - 1;
        int chosen = Integer.lowestOneBit(eligible);
        memory().set(GREETINGS, bag ^ chosen);
        return Integer.numberOfTrailingZeros(chosen);
    }

    public static boolean canRecruit() {
        return isAtIthaca() && Global.getSector().getPlayerFleet() != null;
    }

    /** The story point is charged by the Sign option. */
    public static boolean recruit(TextPanelAPI text) {
        if (!canRecruit()) return false;
        PersonAPI avi = FobIthacaContacts.getOrCreateMurataniAvi();
        if (avi == null) return false;
        FobIthacaContacts.makeAviOfficer(avi, new Random());
        CampaignFleetAPI player = Global.getSector().getPlayerFleet();
        player.getFleetData().addOfficer(avi);
        AviEagle.restore(player, avi, text);
        memory().set(RECRUITED, true);
        memory().set(RELEASED, true);
        FobIthacaContacts.releaseMurataniAvi();
        return true;
    }

    public static boolean fleetInteractionsUnlocked() {
        return isRecruited() && !isExpeditionSent();
    }

    /** Visibility depends on the actual Anatolia discovery, independently of eligibility. */
    public static boolean pathKnown() {
        return isAtIthaca() && DevouredRingEntityPlugin.hasPathInformation();
    }

    public static boolean isDreamOpen() {
        return pathKnown() && canRecruit();
    }

    /** Never take the flagship or a fighter. Prefer leaving assigned officers on their ships. */
    private static FleetMemberAPI findShip(List<FleetMemberAPI> ships, String... hulls) {
        FleetMemberAPI staffed = null;
        for (String hull : hulls) {
            for (FleetMemberAPI member : ships) {
                if (member.isFlagship() || member.isFighterWing() || member.getHullSpec() == null
                        || !hull.equals(member.getHullSpec().getBaseHullId())) continue;
                PersonAPI captain = member.getCaptain();
                if (captain == null || captain.isDefault()) return member;
                if (staffed == null) staffed = member;
            }
        }
        return staffed;
    }

    /** A null selection previews any eligible combination. A payment must name both hulls. */
    static List<FleetMemberAPI> manifest(String selection) {
        String[] cruisers = CRUISERS, freighters = FREIGHTERS;
        if (selection != null) {
            String[] ids = selection.split("_", -1);
            if (ids.length != 2 || !List.of(CRUISERS).contains(ids[0])
                    || !List.of(FREIGHTERS).contains(ids[1])) return null;
            cruisers = new String[]{ids[0]};
            freighters = new String[]{ids[1]};
        }
        List<FleetMemberAPI> ships = Global.getSector().getPlayerFleet().getFleetData().getMembersListCopy();
        List<FleetMemberAPI> result = new ArrayList<>(4);
        result.add(findShip(ships, cruisers));
        result.add(findShip(ships, "phaeton"));
        result.add(findShip(ships, freighters));
        result.add(findShip(ships, HefArmadaYard.SILENT_RAPTOR_HULL));
        return result;
    }

    public static boolean hasDreamCargo() {
        CargoAPI cargo = Global.getSector().getPlayerFleet().getCargo();
        for (int i = 0; i < CARGO.length; i++) {
            if (cargo.getCommodityQuantity(CARGO[i]) < COST[i]) return false;
        }
        return true;
    }

    public static boolean canFulfilDream(String selection) {
        if (!isDreamOpen() || !hasDreamCargo()) return false;
        List<FleetMemberAPI> ships = manifest(selection);
        return ships != null && !ships.contains(null);
    }

    /** Tooltip lists actual offered ships and current amounts. Never show it before the scan. */
    public static String requirements(String selection) {
        StringBuilder result = new StringBuilder();
        result.append("Ships to transfer (excluding your flagship)");
        List<FleetMemberAPI> ships = manifest(selection);
        String[] labels = {"Apogee or Venture", "Phaeton", "Buffalo, Tarsus or Colossus", "Eagle (Silent)"};
        for (int i = 0; i < labels.length; i++) {
            FleetMemberAPI ship = ships.get(i);
            result.append("\n").append(labels[i]).append(" — ").append(ship == null ? "missing" : ship.getShipName());
        }
        CargoAPI cargo = Global.getSector().getPlayerFleet().getCargo();
        result.append("\n\nCargo aboard / required");
        for (int i = 0; i < CARGO.length; i++) {
            result.append("\n").append(Global.getSettings().getCommoditySpec(CARGO[i]).getName())
                    .append(String.format(Locale.US, "  %,d / %,d", (int)cargo.getCommodityQuantity(CARGO[i]), COST[i]));
        }
        return result.toString();
    }

    /** Recheck the chosen four hulls and every cost together before moving any assets. */
    public static boolean fulfilDream(String selection, TextPanelAPI text) {
        if (selection == null || !isDreamOpen() || !hasDreamCargo()) return false;
        List<FleetMemberAPI> ships = manifest(selection);
        if (ships == null || ships.contains(null)) return false;
        CampaignFleetAPI player = Global.getSector().getPlayerFleet();
        PersonAPI avi = FobIthacaContacts.getOrCreateMurataniAvi();
        if (avi == null) return false;
        CampaignFleetAPI wing = Global.getFactory().createEmptyFleet(Factions.INDEPENDENT, "HorusWing", true);
        if (wing == null) return false;
        wing.setNoFactionInName(true);
        for (FleetMemberAPI ship : ships) {
            ship.setCaptain(null);
            player.getFleetData().removeFleetMember(ship);
            wing.getFleetData().addFleetMember(ship);
            if (text != null) AddRemoveCommodity.addFleetMemberLossText(ship, text);
        }
        avi.setFaction(Factions.INDEPENDENT);
        wing.setCommander(avi);
        wing.getFleetData().setFlagship(ships.get(3));
        ships.get(3).setCaptain(avi);
        for (int i = 0; i < CARGO.length; i++) {
            player.getCargo().removeCommodity(CARGO[i], COST[i]);
            wing.getCargo().addCommodity(CARGO[i], COST[i]);
            if (text != null) AddRemoveCommodity.addCommodityLossText(CARGO[i], COST[i], text);
        }
        player.getFleetData().syncIfNeeded();
        memory().set(EXPEDITION_SENT, true);
        memory().set(RELEASED, true);
        FobIthacaContacts.releaseMurataniAvi();
        FobIthacaContacts.retireMenelaus();
        HorusWingIntel.start(wing, text);
        return true;
    }
}
