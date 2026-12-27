package chiefnavigator.quest;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.FactionAPI;
import com.fs.starfarer.api.combat.BaseEveryFrameCombatPlugin;
import com.fs.starfarer.api.combat.CombatEngineAPI;
import com.fs.starfarer.api.combat.CombatFleetManagerAPI;
import com.fs.starfarer.api.combat.DeployedFleetMemberAPI;
import com.fs.starfarer.api.combat.EveryFrameCombatPlugin;
import com.fs.starfarer.api.combat.FighterWingAPI;
import com.fs.starfarer.api.combat.MutableShipStatsAPI;
import com.fs.starfarer.api.combat.ShipAPI;
import com.fs.starfarer.api.combat.ShipVariantAPI;
import com.fs.starfarer.api.fleet.CrewCompositionAPI;
import com.fs.starfarer.api.fleet.FleetMemberAPI;
import com.fs.starfarer.api.fleet.FleetMemberType;
import com.fs.starfarer.api.impl.campaign.ids.Factions;
import com.fs.starfarer.api.input.InputEventAPI;
import com.fs.starfarer.api.loading.VariantSource;
import com.fs.starfarer.api.mission.FleetSide;
import com.fs.starfarer.api.util.Misc;
import java.awt.Color;
import java.util.ArrayList;
import java.util.List;
import org.lwjgl.util.vector.Vector2f;

/**
 * Task Force Peregrinus's Long-Range Strike Group for one HEF/TFP battle (CN-055, CN-058,
 * CN-061): one to three Rapid Dragon transports deploy from the enemy's map edge, each
 * releasing two Broadsword, two Longbow and two Trident wings at once, and retreat off that
 * edge again once their fighters are home.
 *
 * The transports deploy as vanilla reinforcements do (spawned on the edge with the deploy
 * burn), keep their guns, and stop EDGE_INSET inside the edge while their fighters fly;
 * they can be intercepted and destroyed. Vanilla AI flies them and their fighters, and
 * their fighter engagement range is raised by the map's height so the wings reach across
 * it. Bombers come home on their own once they have dropped their payload (vanilla refit);
 * the group is then recalled with vanilla's forced carrier pull-back, which also keeps the
 * rearmed bombers on deck. Each transport is released and given a vanilla retreat order
 * once its fighters are back around it, or shortly after the recall; a transport that
 * gets off the map takes any stragglers with it. Combat Chatter's intro splash flashes the
 * Peregrinus sigil when the first transport deploys.
 *
 * Decided once per battle, on its first frame (PeregriniTransverseJump). The Strike Wing
 * Reinforcement Test mission adds the same group through forMission. Removes itself when
 * the strike group has gone or the battle ends.
 */
public final class HefStrikeWings extends BaseEveryFrameCombatPlugin {
    static final String GROUP_NAME = "Task Force Peregrinus - Long-Range Strike Group";
    static final String SIGIL = "graphics/chatter/chief_navigator_peregrini_sigil.png";
    private static final String STAT_ID = "chief_navigator_lrsg_carrier";
    static final String ANCHOR_ID = "chief_navigator_lrsg_anchor";
    /** How far inside the enemy's map edge the transports stop. */
    static final float EDGE_INSET = 1500f;
    private static final float CARRIER_SPACING = 1200f;
    private static final float ARRIVAL_FACING = 270f;
    private static final int CARRIER_BAYS = HefBattleReinforcements.STRIKE_WINGS.length
            * HefBattleReinforcements.WINGS_PER_TYPE;
    /** Seconds of deploy burn, as vanilla's normal deployment. */
    static final float DEPLOY_BURN = 6f;
    /** A transport stops at the latest this long after it deploys. */
    static final float ANCHOR_TIMEOUT = 10f;
    /** Pull-back time set at the recall; the transports leave long before it runs out. */
    private static final float RECALL_HOLD = 600f;
    /** The escorts are recalled at the latest this long after the last transport deploys. */
    static final float RECALL_TIMEOUT = 90f;
    /** A transport retreats at the latest this long after the recall. */
    static final float RETURN_TIMEOUT = 45f;
    /** A fighter this close to its transport, or landed, counts as home. */
    static final float HOME_RADIUS = 1500f;
    private static final Color MESSAGE_COLOR = new Color(120, 170, 255, 255);

    private final String sourceName;
    private final int dragons;
    private final float firstWaveAt;
    private CombatEngineAPI engine;
    private float elapsed = 0f;
    /** One entry per Rapid Dragon, in deployment order. */
    private final List<Transport> transports = new ArrayList<Transport>();
    private boolean flashed = false;
    private boolean recalled = false;
    /** Reported to HefIntercepts: transports on station, bombers away. */
    private boolean arrived = false;
    private boolean attacking = false;
    private float recalledAt = 0f;

    HefStrikeWings(HefBattleReinforcements.StrikePlan plan) {
        this(plan.sourceName, plan.dragons, plan.firstWaveAt);
    }

    private HefStrikeWings(String sourceName, int dragons, float firstWaveAt) {
        this.sourceName = sourceName;
        this.dragons = dragons;
        this.firstWaveAt = firstWaveAt;
    }

    /**
     * The same strike group for a test mission: the first Rapid Dragon deploys firstWaveAt
     * seconds in, and dragons of them (1 to 3) follow 4 seconds apart.
     */
    public static EveryFrameCombatPlugin forMission(String sourceName, int dragons, float firstWaveAt) {
        return new HefStrikeWings(sourceName,
                Math.max(1, Math.min(HefBattleReinforcements.MAX_DRAGONS, dragons)), firstWaveAt);
    }

    @Override
    public void init(CombatEngineAPI engine) {
        this.engine = engine;
    }

    @Override
    public void advance(float amount, List<InputEventAPI> events) {
        if (engine == null || engine.isPaused()) return;
        try {
            step(amount);
        } catch (RuntimeException | LinkageError failure) {
            Global.getLogger(HefStrikeWings.class).warn("Long-range strike group failed", failure);
            for (Transport transport : transports) {
                if (inPlay(transport.ship)) {
                    engine.getFleetManager(FleetSide.ENEMY).removeDeployed(transport.ship, true);
                }
            }
            engine.removePlugin(this);
        }
    }

    private void step(float amount) {
        if (engine.isCombatOver()) {
            engine.removePlugin(this);
            return;
        }
        elapsed += amount;
        if (elapsed < firstWaveAt) return;
        if (transports.isEmpty()) {
            // The strike supports a fight in progress; it does not reopen a finished one.
            if (!enemyHasShips()) {
                engine.removePlugin(this);
                return;
            }
            engine.getCombatUI().addMessage(1, new Object[] { MESSAGE_COLOR,
                    "Long-range strike group launched from " + sourceName + "." });
            HefIntercepts.report(engine, HefIntercepts.LRSS_INCOMING, null);
            for (int index = 0; index < dragons; index++) transports.add(new Transport(index, deployPoint(index)));
        }

        boolean enemyLeft = enemyHasShips();
        if (!enemyLeft && !recalled) {
            // Nothing left to strike: the group retreats at once so the battle can end.
            recalled = true;
            recalledAt = elapsed;
        }
        for (Transport transport : transports) advanceTransport(transport, !enemyLeft);
        if (!flashed && anyDeployed()) {
            flashed = true;
            ChatterIntroSplash.show(GROUP_NAME, SIGIL, Factions.HEGEMONY, this);
        }

        if (!arrived && anyAnchored()) {
            arrived = true;
            HefIntercepts.reportStrike(engine, HefIntercepts.LRSS_ARRIVAL);
        }

        if (!recalled) {
            if (allDeployed() && (bombersDone() || elapsed >= deployAt(transports.size() - 1) + RECALL_TIMEOUT)) recall();
        } else {
            boolean timedOut = elapsed - recalledAt >= RETURN_TIMEOUT || !enemyLeft;
            for (Transport transport : transports) {
                if (transport.gone || transport.ship == null || transport.leaving) continue;
                if (timedOut || fightersHome(transport.ship)) leave(transport);
            }
        }

        for (Transport transport : transports) {
            if (!transport.gone) return;
        }
        engine.removePlugin(this);
    }

    /** When this transport deploys: the first at the strike time, the others 4 s apart. */
    private float deployAt(int index) {
        return firstWaveAt + index * HefBattleReinforcements.STRIKE_GROUP_GAP;
    }

    /** On the enemy's map edge, in a row centred on the player's flagship. */
    private Vector2f deployPoint(int index) {
        ShipAPI anchor = engine.getPlayerShip();
        float halfW = engine.getMapWidth() / 2f - 1000f;
        float x = (anchor != null && anchor.isAlive() ? anchor.getLocation().x : 0f)
                + (index - 1) * CARRIER_SPACING;
        x = Math.max(-halfW, Math.min(halfW, x));
        return new Vector2f(x, engine.getMapHeight() / 2f);
    }

    private void advanceTransport(Transport transport, boolean cancel) {
        if (transport.gone) return;
        if (transport.ship == null) {
            if (cancel) {
                // Not deployed yet; it never comes.
                transport.gone = true;
                return;
            }
            if (elapsed < deployAt(transport.index)) return;
            transport.ship = deploy(transport);
            if (transport.ship == null) transport.gone = true;
            return;
        }
        ShipAPI ship = transport.ship;
        if (!engine.isEntityInPlay(ship)) {
            // Off the map after its retreat: its stragglers go with it. A destroyed
            // transport's fighters are left to vanilla.
            if (transport.leaving && !ship.isHulk()) removeStragglers(ship);
            transport.gone = true;
            return;
        }
        if (!ship.isAlive()) {
            transport.gone = true;
            return;
        }
        if (!transport.anchored && !transport.leaving
                && (ship.getLocation().y <= engine.getMapHeight() / 2f - EDGE_INSET
                        || elapsed - deployAt(transport.index) >= ANCHOR_TIMEOUT)) {
            anchor(transport);
        }
    }

    /** Vanilla reinforcement deployment on the enemy side, at maximum CR, with the deploy burn. */
    private ShipAPI deploy(Transport transport) {
        FleetMemberAPI member = buildTransport();
        CombatFleetManagerAPI fleet = engine.getFleetManager(FleetSide.ENEMY);
        member.setOwner(fleet.getOwner());
        member.getRepairTracker().setCR(member.getRepairTracker().getMaxCR());
        boolean suppressed = fleet.isSuppressDeploymentMessages();
        fleet.setSuppressDeploymentMessages(true);
        ShipAPI ship;
        try {
            ship = fleet.spawnFleetMember(member, transport.loc, ARRIVAL_FACING, DEPLOY_BURN);
        } finally {
            fleet.setSuppressDeploymentMessages(suppressed);
        }
        if (ship != null) ship.getMutableStats().getFighterWingRange().modifyFlat(STAT_ID, engine.getMapHeight());
        return ship;
    }

    /** Holds the transport where it is while its fighters fly; it can still turn and fire. */
    private void anchor(Transport transport) {
        ShipAPI ship = transport.ship;
        MutableShipStatsAPI stats = ship.getMutableStats();
        stats.getMaxSpeed().modifyMult(ANCHOR_ID, 0f);
        stats.getAcceleration().modifyMult(ANCHOR_ID, 0f);
        stats.getZeroFluxSpeedBoost().modifyMult(ANCHOR_ID, 0f);
        ship.turnOffTravelDrive();
        transport.anchored = true;
    }

    /** Released, then a vanilla retreat order: its AI flies it back off the enemy's edge. */
    private void leave(Transport transport) {
        ShipAPI ship = transport.ship;
        MutableShipStatsAPI stats = ship.getMutableStats();
        stats.getMaxSpeed().unmodify(ANCHOR_ID);
        stats.getAcceleration().unmodify(ANCHOR_ID);
        stats.getZeroFluxSpeedBoost().unmodify(ANCHOR_ID);
        transport.anchored = false;
        transport.leaving = true;
        CombatFleetManagerAPI fleet = engine.getFleetManager(FleetSide.ENEMY);
        DeployedFleetMemberAPI deployed = fleet.getDeployedFleetMember(ship);
        if (deployed != null) {
            fleet.getTaskManager(false).orderRetreat(deployed, false, false);
        } else {
            ship.setRetreating(true, false);
        }
    }

    /** True once every transport's bombers have launched and none of them is still attacking. */
    private boolean bombersDone() {
        boolean anyCarrier = false;
        for (Transport transport : transports) {
            ShipAPI carrier = transport.ship;
            if (!inPlay(carrier)) continue;
            anyCarrier = true;
            for (FighterWingAPI wing : wings(carrier)) {
                if (!isBomber(wing)) continue;
                if (!wing.getWingMembers().isEmpty() || !wing.getReturning().isEmpty()) {
                    transport.launched = true;
                    if (!attacking) {
                        attacking = true;
                        HefIntercepts.reportStrike(engine, HefIntercepts.LRSS_ATTACK);
                    }
                }
                // Vanilla moves a bomber from the attacking members to the returning list
                // once it needs a refit, which is right after it drops its payload.
                if (!wing.getWingMembers().isEmpty()) return false;
            }
            if (!transport.launched) return false;
        }
        return anyCarrier;
    }

    /** Broadswords escort; every other wing on the transport is a bomber. Unknown wings count as bombers. */
    private static boolean isBomber(FighterWingAPI wing) {
        return !HefBattleReinforcements.STRIKE_WINGS[0].equals(wing.getWingId());
    }

    /** Vanilla forced pull-back: the transports' AI calls every fighter home and launches none. */
    private void recall() {
        HefIntercepts.reportStrike(engine, HefIntercepts.LRSS_DEPARTURE);
        recalled = true;
        recalledAt = elapsed;
        for (Transport transport : transports) {
            if (inPlay(transport.ship)) transport.ship.setForceCarrierPullBackTime(RECALL_HOLD);
        }
    }

    /** One Rapid Dragon carrying WINGS_PER_TYPE wings of each type, in bay order. */
    private FleetMemberAPI buildTransport() {
        ShipVariantAPI variant = Global.getSettings()
                .getVariant(HefBattleReinforcements.STRIKE_CARRIER_VARIANT).clone();
        // An edited copy, not the stock variant of that id.
        variant.setSource(VariantSource.REFIT);
        for (int bay = 0; bay < CARRIER_BAYS; bay++) {
            variant.setWingId(bay, HefBattleReinforcements.STRIKE_WINGS[bay / HefBattleReinforcements.WINGS_PER_TYPE]);
        }
        FleetMemberAPI member = Global.getFactory().createFleetMember(FleetMemberType.SHIP, variant);
        FactionAPI tfp = Global.getSector() == null ? null
                : Global.getSector().getFaction(PeregriniFleets.TEMPLATE_FACTION);
        if (tfp != null) member.setShipName(tfp.pickRandomShipName());
        fillCrew(member);
        return member;
    }

    /** Factory members have no crew; vanilla then caps CR low, so fill crew first (as Ungaikyo's mirrors do). */
    static void fillCrew(FleetMemberAPI member) {
        CrewCompositionAPI crew = member.getCrewComposition();
        if (crew == null) return;
        float missing = member.getMinCrew() - crew.getCrew();
        if (Float.isFinite(missing) && missing > 0f) {
            crew.addCrew(missing);
            member.setStatUpdateNeeded(true);
            member.updateStats();
        }
    }

    /** Fighters still out when their transport leaves the map go with it. */
    private void removeStragglers(ShipAPI ship) {
        for (FighterWingAPI wing : wings(ship)) {
            for (ShipAPI fighter : new ArrayList<ShipAPI>(wing.getWingMembers())) removeFighter(fighter);
            for (FighterWingAPI.ReturningFighter back : new ArrayList<FighterWingAPI.ReturningFighter>(wing.getReturning())) {
                removeFighter(back.fighter);
            }
        }
    }

    private void removeFighter(ShipAPI fighter) {
        if (fighter != null && engine.isEntityInPlay(fighter)) engine.removeEntity(fighter);
    }

    private boolean inPlay(ShipAPI ship) {
        return ship != null && engine.isEntityInPlay(ship) && ship.isAlive();
    }

    private static List<FighterWingAPI> wings(ShipAPI carrier) {
        List<FighterWingAPI> result = new ArrayList<FighterWingAPI>();
        List<FighterWingAPI> all = carrier.getAllWings();
        if (all == null) return result;
        for (FighterWingAPI wing : all) {
            if (wing != null) result.add(wing);
        }
        return result;
    }

    /** Every fighter of this transport still in the battle is close around it (or has landed). */
    private boolean fightersHome(ShipAPI carrier) {
        for (FighterWingAPI wing : wings(carrier)) {
            for (ShipAPI fighter : wing.getWingMembers()) {
                if (away(fighter, carrier)) return false;
            }
            for (FighterWingAPI.ReturningFighter back : wing.getReturning()) {
                if (away(back.fighter, carrier)) return false;
            }
        }
        return true;
    }

    private boolean away(ShipAPI fighter, ShipAPI carrier) {
        return fighter != null && engine.isEntityInPlay(fighter)
                && Misc.getDistance(fighter.getLocation(), carrier.getLocation()) > HOME_RADIUS;
    }

    private boolean anyDeployed() {
        for (Transport transport : transports) {
            if (transport.ship != null) return true;
        }
        return false;
    }

    private boolean anyAnchored() {
        for (Transport transport : transports) {
            if (transport.anchored) return true;
        }
        return false;
    }

    /** Every transport has deployed (or will not come). */
    private boolean allDeployed() {
        for (Transport transport : transports) {
            if (transport.ship == null && !transport.gone) return false;
        }
        return true;
    }

    /** A real enemy ship is still fighting; the strike group's own transports do not count. */
    private boolean enemyHasShips() {
        for (ShipAPI ship : engine.getShips()) {
            if (ship.getOwner() != 1 || !ship.isAlive() || ship.isHulk() || ship.isFighter()) continue;
            if (isTransport(ship)) continue;
            return true;
        }
        return false;
    }

    private boolean isTransport(ShipAPI ship) {
        for (Transport transport : transports) {
            if (transport.ship == ship) return true;
        }
        return false;
    }

    /** One transport's deployment, stay and retreat. */
    private static final class Transport {
        final int index;
        final Vector2f loc;
        ShipAPI ship;
        boolean anchored = false;
        boolean leaving = false;
        boolean gone = false;
        /** Set once any of this transport's bombers has flown. */
        boolean launched = false;

        Transport(int index, Vector2f loc) {
            this.index = index;
            this.loc = loc;
        }
    }
}
