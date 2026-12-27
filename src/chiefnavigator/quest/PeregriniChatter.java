package chiefnavigator.quest;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.BattleAPI;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.combat.CombatFleetManagerAPI;
import com.fs.starfarer.api.combat.ShipHullSpecAPI;
import com.fs.starfarer.api.fleet.FleetMemberAPI;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Task Force Peregrinus traffic on the enemy side of a single engagement. */
final class PeregriniChatter {
    static final String TRIGGER = "ChiefNavigatorPeregriniChatter";
    static final String INTRO = "avi_intro";
    static final String START = "tfp_start";
    private static WeakReference<BattleAPI> introduced = new WeakReference<>(null);
    private static WeakReference<BattleAPI> greeted = new WeakReference<>(null);

    private final BattleAPI battle;
    private final HefChatter chatter;
    private final Set<String> members = new HashSet<>();
    private boolean opened, started;

    PeregriniChatter(BattleAPI battle, HefChatter chatter) {
        this.battle = battle;
        this.chatter = chatter;
        // A Peregrinus fleet also fields ordinary hulls. Keep their identity through
        // deployment, fleet combination, losses and pursuit, just like the asteroid ambush.
        if (battle == null) return;
        opened = introduced.get() == battle;
        started = greeted.get() == battle;
        for (CampaignFleetAPI fleet : battle.getNonPlayerSide()) {
            if (fleet == null || fleet.getFaction() == null
                    || !PeregriniFleets.TEMPLATE_FACTION.equals(fleet.getFaction().getId())) continue;
            for (FleetMemberAPI member : fleet.getFleetData().getMembersListCopy()) {
                if (member.getId() != null) members.add(member.getId());
            }
        }
    }

    /** Also covers Q-ships after reveal, strike carriers, and Nightraptor in Voss's fleet. */
    boolean owns(FleetMemberAPI member) {
        if (members.contains(member.getId())) return true;
        ShipHullSpecAPI hull = member.getHullSpec();
        return hull != null && (hull.hasTag("chief_navigator_peregrini_bp")
                || "chief_navigator_rapid_dragon".equals(hull.getBaseHullId())
                || HefArmadaYard.isSilentRaptor(member));
    }

    void landed(FleetMemberAPI member) {
        if (member.getId() != null) members.add(member.getId());
        if (isAvi(member)) introduce();
    }

    private static boolean isAvi(FleetMemberAPI member) {
        if (!HefArmadaYard.isSilentRaptor(member)) return false;
        var captain = member.getCaptain();
        // Her combat officer is generated per fleet and does not share the prisoner's id.
        return captain != null && (FobIthacaContacts.AVI_PERSON_ID.equals(captain.getId())
                || (captain.getName() != null && "Muratani".equals(captain.getName().getFirst())
                    && "Avi".equals(captain.getName().getLast())));
    }

    private void introduce() {
        if (opened) return;
        opened = true;
        if (battle != null) introduced = new WeakReference<>(battle);
        chatter.print("Commodore Avi", chatter.pick(INTRO));
    }

    /** The start hail is clear even before the player gets the relay key. */
    private void start(List<FleetMemberAPI> ships) {
        started = true;
        if (battle != null) greeted = new WeakReference<>(battle);
        FleetMemberAPI speaker = ships.get(chatter.random.nextInt(ships.size()));
        String pronoun = "their";
        if (battle != null && Global.getSector() != null && Global.getSector().getPlayerPerson() != null) {
            pronoun = Global.getSector().getPlayerPerson().getHisOrHer();
        }
        chatter.print(nameOf(speaker), chatter.pick(START), "his/her", pronoun);
    }

    private static String nameOf(FleetMemberAPI member) {
        String name = member.getShipName();
        return name == null || name.isBlank() ? PeregriniFleets.FLEET_NAME : name;
    }

    /** Only the two open hails need to check deployments. */
    void check(CombatFleetManagerAPI enemy) {
        if (opened && started) return;
        List<FleetMemberAPI> ships = started ? null : new ArrayList<>();
        for (FleetMemberAPI member : enemy.getDeployedCopy()) {
            if (member.isStation() || member.isFighterWing() || !owns(member)) continue;
            if (!opened && isAvi(member)) introduce();
            if (!started) ships.add(member);
        }
        if (!started && !ships.isEmpty() && chatter.isQuiet(1.5f)) start(ships);
    }
}
