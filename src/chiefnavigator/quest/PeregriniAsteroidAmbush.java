package chiefnavigator.quest;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.BattleAPI;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.combat.BaseEveryFrameCombatPlugin;
import com.fs.starfarer.api.combat.CollisionClass;
import com.fs.starfarer.api.combat.CombatEngineAPI;
import com.fs.starfarer.api.combat.CombatEntityAPI;
import com.fs.starfarer.api.combat.GuidedMissileAI;
import com.fs.starfarer.api.combat.ShipAPI;
import com.fs.starfarer.api.fleet.FleetMemberAPI;
import com.fs.starfarer.api.input.InputEventAPI;
import java.awt.Color;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import org.lwjgl.util.vector.Vector2f;

/** One engagement's hidden launchers. All positions follow the actual combat rocks. */
public final class PeregriniAsteroidAmbush extends BaseEveryFrameCombatPlugin {
    static final int MAX_ROCKS = 3;
    static final int MIN_RANGE = 650;
    static final int MAX_RANGE = 1100;
    private static final float SCAN_INTERVAL = 0.5f;
    private static final float TORPEDO_DELAY = 2f;
    private static final Color FLASH = new Color(255, 188, 95);
    private static final Color DUST = new Color(149, 134, 119);
    private boolean warned;
    private float warningCheck = 1.5f;
    private final Set<String> sourceIds;
    private final Set<CombatEntityAPI> spent = new HashSet<>();
    private final Random random = new Random();
    private CombatEngineAPI engine;
    private CombatEntityAPI rock;
    private ShipAPI target;
    private float wait = 5f;

    private PeregriniAsteroidAmbush(Set<String> sourceIds) {
        this.sourceIds = sourceIds;
    }

    /** The standalone mission has only Peregrinus ships on the enemy side. */
    public static PeregriniAsteroidAmbush forMission() {
        return new PeregriniAsteroidAmbush(null);
    }

    // Vanilla creates combat asteroids in normal space. The actual shots depend on live positions.
    static boolean possible(BattleAPI battle, CampaignFleetAPI player) {
        return player != null && !player.isInHyperspace() && !sourceIds(battle).isEmpty();
    }

    private static Set<String> sourceIds(BattleAPI battle) {
        Set<String> ids = new HashSet<>();
        if (battle == null || battle.getNonPlayerSide() == null) return ids;
        for (CampaignFleetAPI fleet : battle.getNonPlayerSide()) {
            if (fleet == null || fleet.getFaction() == null
                    || !PeregriniFleets.TEMPLATE_FACTION.equals(fleet.getFaction().getId())) continue;
            for (FleetMemberAPI member : fleet.getFleetData().getMembersListCopy()) {
                if (!member.isFighterWing() && member.getId() != null) ids.add(member.getId());
            }
        }
        return ids;
    }

    static void addIfNeeded(CombatEngineAPI engine, BattleAPI battle) {
        Set<String> ids = sourceIds(battle);
        if (!ids.isEmpty()) engine.addPlugin(new PeregriniAsteroidAmbush(ids));
    }

    @Override
    public void init(CombatEngineAPI engine) {
        this.engine = engine;
    }

    @Override
    public void advance(float amount, List<InputEventAPI> events) {
        if (engine.isPaused() || amount <= 0f) return;
        try {
            step(amount);
        } catch (RuntimeException | LinkageError failure) {
            engine.removePlugin(this);
            Global.getLogger(PeregriniAsteroidAmbush.class).warn("Asteroid ambush cancelled", failure);
        }
    }

    private void step(float amount) {
        if (engine.isCombatOver()) {
            engine.removePlugin(this);
            return;
        }
        // Check the field before the first launcher can fire, even on the first encounter.
        // Recheck if the field initially contains only off-map or destroyed rocks.
        if (!warned && sourceIds != null && (warningCheck -= amount) <= 0f) {
            warningCheck = SCAN_INTERVAL;
            for (CombatEntityAPI candidate : engine.getAsteroids()) {
                if (!usable(candidate)) continue;
                warned = true;
                SinniAmbushWarning.say(engine, SinniAmbushWarning.ASTEROIDS);
                break;
            }
        }
        wait -= amount;
        if (wait > 0f) return;
        wait = SCAN_INTERVAL;
        List<CombatEntityAPI> rocks = engine.getAsteroids();
        if (rocks.isEmpty()) {
            engine.removePlugin(this);
            return;
        }
        ShipAPI source = null;
        for (ShipAPI ship : engine.getShips()) {
            if (eligible(ship, 1) && (sourceIds == null || sourceIds.contains(ship.getFleetMemberId()))) {
                source = ship;
                break;
            }
        }
        if (rock != null) {
            // Moving clear, phasing or destroying the launcher spoils its second shot.
            if (source != null && usable(rock)
                    && eligible(target, 0) && engine.isEntityInPlay(target)
                    && inRange(rock, target, 250f, 1200f)) {
                firePair(source, "atropos", "atropos_fire");
            }
            rock = null;
            target = null;
            if (spent.size() >= MAX_ROCKS) engine.removePlugin(this);
            else wait = 2f + random.nextFloat() * 2f;
            return;
        }
        if (source == null) return;
        // Prefer a rock near the flagship so the player can see the trap spring.
        ShipAPI player = engine.getPlayerShip();
        if (eligible(player, 0)) rock = pickRock(rocks, player);
        target = player;
        if (rock == null) {
            for (ShipAPI ship : engine.getShips()) {
                if (ship == player || !eligible(ship, 0)) continue;
                rock = pickRock(rocks, ship);
                if (rock != null) {
                    target = ship;
                    break;
                }
            }
        }
        if (rock == null) return;
        spent.add(rock);
        firePair(source, "sabot", "sabot_srm_fire");
        wait = TORPEDO_DELAY;
    }

    private static boolean eligible(ShipAPI ship, int owner) {
        return ship != null && ship.getOwner() == owner && ship.isAlive() && !ship.isHulk()
                && !ship.isFighter() && !ship.isDrone() && !ship.isShuttlePod()
                && !ship.isStationModule() && !ship.isPhased() && !ship.isRetreating();
    }

    private static boolean inRange(CombatEntityAPI asteroid, ShipAPI ship, float min, float max) {
        float dx = ship.getLocation().x - asteroid.getLocation().x;
        float dy = ship.getLocation().y - asteroid.getLocation().y;
        float d2 = dx * dx + dy * dy;
        float radii = ship.getCollisionRadius() + asteroid.getCollisionRadius();
        return d2 >= (min + radii) * (min + radii) && d2 <= (max + radii) * (max + radii);
    }

    private CombatEntityAPI pickRock(List<CombatEntityAPI> rocks, ShipAPI ship) {
        CombatEntityAPI chosen = null;
        int count = 0;
        for (CombatEntityAPI candidate : rocks) {
            if (!inRange(candidate, ship, MIN_RANGE, MAX_RANGE) || spent.contains(candidate) || !usable(candidate)) continue;
            if (random.nextInt(++count) == 0) chosen = candidate;
        }
        return chosen;
    }

    private boolean usable(CombatEntityAPI asteroid) {
        return !asteroid.isExpired() && asteroid.getCollisionClass() == CollisionClass.ASTEROID
                && Math.abs(asteroid.getLocation().x) < engine.getMapWidth() / 2f
                && Math.abs(asteroid.getLocation().y) < engine.getMapHeight() / 2f
                && engine.isEntityInPlay(asteroid);
    }

    private void firePair(ShipAPI source, String weapon, String sound) {
        Vector2f aim = Vector2f.sub(target.getLocation(), rock.getLocation(), null);
        float facing = (float) Math.toDegrees(Math.atan2(aim.y, aim.x));
        aim.normalise();
        // Start beyond the asteroid and the missile's collision circle, on separate rails.
        float radius = rock.getCollisionRadius() + 22f;
        Vector2f origin = new Vector2f(rock.getLocation().x + aim.x * radius,
                rock.getLocation().y + aim.y * radius);
        Vector2f velocity = new Vector2f(rock.getVelocity());
        boolean launched = false;
        for (int side = -1; side <= 1; side += 2) {
            Vector2f muzzle = new Vector2f(origin.x - side * aim.y * 18f, origin.y + side * aim.x * 18f);
            CombatEntityAPI missile = engine.spawnProjectile(source, null, weapon, muzzle,
                    facing + side * 4f, new Vector2f(velocity));
            if (missile == null) continue;
            launched = true;
            if (missile.getAI() instanceof GuidedMissileAI guidance) {
                guidance.setTarget(target);
            }
        }
        if (!launched) return;
        engine.addHitParticle(origin, velocity, 95f, 1f, 0.24f, FLASH);
        engine.addSmokeParticle(origin, velocity, 85f, 0.65f, 1.3f, DUST);
        if (Global.getSoundPlayer() != null) Global.getSoundPlayer().playSound(sound, 1f, 1f, origin, velocity);
        announceLaunch("sabot".equals(weapon));
    }

    private void announceLaunch(boolean sabot) {
        try {
            Vector2f label = new Vector2f(rock.getLocation());
            label.y += rock.getCollisionRadius() + 16f;
            engine.addFloatingTextAlways(label, sabot ? "MANPADs launch!" : "Launch detected!",
                    20f, FLASH, rock, 0f, 0f, 0.45f, 0.5f, 0.45f, 1f);
        } catch (RuntimeException | LinkageError failure) {
            Global.getLogger(PeregriniAsteroidAmbush.class).warn("Could not show asteroid launch warning", failure);
        }
    }
}
