package chiefnavigator.quest;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.BattleAPI;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.LocationAPI;
import com.fs.starfarer.api.campaign.PlanetAPI;
import com.fs.starfarer.api.campaign.SectorEntityToken;
import com.fs.starfarer.api.combat.BaseEveryFrameCombatPlugin;
import com.fs.starfarer.api.combat.CombatEngineAPI;
import com.fs.starfarer.api.combat.CombatTaskManagerAPI;
import com.fs.starfarer.api.combat.ShipAPI;
import com.fs.starfarer.api.combat.ViewportAPI;
import com.fs.starfarer.api.fleet.FleetMemberAPI;
import com.fs.starfarer.api.graphics.SpriteAPI;
import com.fs.starfarer.api.input.InputEventAPI;
import com.fs.starfarer.api.mission.FleetSide;
import com.fs.starfarer.api.util.Misc;
import java.awt.Color;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Random;
import org.lwjgl.opengl.Display;
import org.lwjgl.opengl.GL11;
import org.lwjgl.util.vector.Vector2f;

/**
 * Task Force Peregrinus transverse jumps into campaign battles against the Hegemony
 * Expeditionary Fleet (CN-050, from the Transverse Jump Reinforcement Test mission).
 *
 * Battles against HEF/TFP ships while the HEF is hostile and has not stood down are
 * counted ($chief_navigator_hef_hostile_fights). The first two never get a jump-in; the
 * third is guaranteed by one minute (CN-056), and retried on the next fight if it does not
 * land; once it has landed the debut cutscene is queued (PeregriniDebutScene). Battles for
 * Cambra Peregrini and against the HEF's Communications Fleets near an anchor get a jump-in
 * (HefBattleReinforcements.isAlwaysReinforced), which is the debut if none has landed yet.
 * An armed jump starts its five-second warning early if the enemy is losing.
 * Otherwise, while Cambra Peregrini still stands, each battle rolls once. The chance falls as the player's fleet grows: once in
 * 3 fights at 50 DP, once in 10 at 240 DP (linear in fights between ambushes). The force
 * that jumps in is built to the player's fleet DP (the Troy figure). Both scale only between
 * 50 and 240 DP: a smaller fleet counts as 50, a larger one as 240.
 *
 * A transverse jump needs a mass to fix on: a jump-in (debut included) only comes when the
 * player's fleet is within ANCHOR_RADIUS of a planet, star or jump point, edge to edge. A
 * debut fight out in open space is retried on the next fight. oddsFor() is the one place this
 * is decided, so the Transverse Wake Sensor's pre-battle readout (TransverseDetector) shows
 * the same chance the roll then uses.
 *
 * The jumping ships are combat-only: built from a Peregrini fleet that is never added to
 * the campaign, spawned with vanilla spawnFleetMember, as Ungaikyo's reflections are.
 * Registered in data/config/settings.json "plugins", so it is created for every battle;
 * it decides on the first frame and removes itself from the engine when it has nothing to
 * do. It also starts HefStrikeWings for battles with a launch point in range, and
 * QShipReveal for battles against a Q-ship convoy.
 */
public final class PeregriniTransverseJump extends BaseEveryFrameCombatPlugin {
    private static final float MIN_DP = 50f;
    private static final float MAX_DP = 240f;
    private static final float FIGHTS_AT_50 = 3f;
    private static final float FIGHTS_AT_240 = 10f;
    // Fallback deadlines in unpaused combat seconds. Losses can open the rifts sooner.
    private static final float JUMP_MIN_TIME = 60f;
    private static final float JUMP_MAX_TIME = 120f;
    private static final float WARNING_LEAD = 5f;
    /** The first jump-in is guaranteed on this HEF/TFP fight after hostilities start. */
    static final int DEBUT_FIGHT = 3;
    /** A jump-in needs a planet, star or jump point this close to the player's fleet, edge to edge. */
    static final float ANCHOR_RADIUS = 2000f;
    /** HEF/TFP battles fought while the HEF is hostile (saved in sector memory). */
    static final String HOSTILE_FIGHTS = "$chief_navigator_hef_hostile_fights";
    /** Set once the debut jump-in has put ships on the field. */
    static final String DEBUT_JUMPED = "$chief_navigator_peregrini_debut_jumped_v1";
    /** The battle music starts this many seconds before the first rift opens. */
    static final float MUSIC_LEAD = 1f;
    // Ships arrive smallest hull size first, up to 1.5 s apart, spread over at most 15 s.
    private static final float STAGGER_MAX = 1.5f;
    private static final float STAGGER_TOTAL = 15f;
    // Each ship's jump (TransverseJumpFx): a 6 s rift, then a 1.2 s fade-in (7.2 s).

    private static final String WARNING_TITLE = "\\\\ WARNING: TASK FORCE PEREGRINI \\\\";
    private static final String WARNING_SUBTITLE = "TRANSVERSE JUMP DETECTED";
    private static final String WARNING_SIGIL = "graphics/chatter/chief_navigator_peregrini_sigil.png";
    private static final float FLASH_TEXT_DELAY = 0.5f;
    private static final float FLASH_TEXT_IN = 0.5f;
    private static final float FLASH_TEXT_PEAK = 6f;
    private static final float FLASH_TEXT_OUT = 0.75f;
    private static final float FLASH_TOTAL = FLASH_TEXT_DELAY + FLASH_TEXT_IN + FLASH_TEXT_PEAK + FLASH_TEXT_OUT;
    private static final float FLASH_IMAGE_IN = 0.5f;
    private static final float FLASH_IMAGE_OUT = 0.75f;


    /** The last battle that rolled; re-engaging the same battle does not roll again. */
    private static WeakReference<BattleAPI> lastRolledBattle = new WeakReference<BattleAPI>(null);

    private CombatEngineAPI engine;
    private boolean decided = false;
    private boolean armed = false;
    private boolean warned = false;
    private boolean planned = false;
    private boolean finished = false;
    private float elapsed = 0f;
    private float jumpAt = 0f;
    private float targetDP = 0f;
    private boolean debut = false;
    /** Cambra already plays the Peregrini theme. Let it continue through the jump-in. */
    private boolean keepMusic = false;
    private float flashElapsed = -1f;
    private boolean flashSoundPlayed = false;
    private Object font;
    private boolean fontTried = false;
    private final List<Jump> jumps = new ArrayList<Jump>();

    @Override
    public void init(CombatEngineAPI engine) {
        this.engine = engine;
        // Clears a Peregrini track left over from an earlier battle.
        PeregriniMusic.release();
    }

    /** The fleet DP that scaling uses: held between 50 and 240. */
    static float scaledDP(float fleetDP) {
        return Math.max(MIN_DP, Math.min(MAX_DP, fleetDP));
    }

    /** Fights between ambushes for a fleet of the given DP. */
    static float fightsPerAmbush(float fleetDP) {
        return FIGHTS_AT_50 + (FIGHTS_AT_240 - FIGHTS_AT_50)
                * (scaledDP(fleetDP) - MIN_DP) / (MAX_DP - MIN_DP);
    }

    /** The chance of a jump-in for one HEF/TFP fight, and why. */
    static final class Odds {
        /** 0 to 1. */
        final float chance;
        /** The guaranteed first jump-in. */
        final boolean debut;
        final float fleetDP;
        final String reason;

        Odds(float chance, boolean debut, float fleetDP, String reason) {
            this.chance = chance;
            this.debut = debut;
            this.fleetDP = fleetDP;
            this.reason = reason;
        }

        boolean isPossible() {
            return chance > 0f;
        }

        @Override
        public String toString() {
            return Math.round(chance * 1000f) / 10f + "% (" + reason + ")";
        }
    }

    /**
     * The jump-in chance for the given HEF/TFP fight number since hostilities, at the
     * player's current fleet DP and position. The caller has already checked that the HEF
     * is hostile and this is a new HEF/TFP battle.
     */
    static Odds odds(CampaignFleetAPI player, int fight) {
        return oddsFor(null, player, fight);
    }

    /** Even guaranteed reinforcements need a nearby jump anchor. */
    static Odds oddsFor(BattleAPI battle, CampaignFleetAPI player, int fight) {
        float fleetDP = TroyDepartureInteraction.getFleetDP(player);
        // Daud's interception is a single fleet, even with Cambra still operational.
        if (HefAztlanAmbush.isInterception(battle)) return new Odds(0f, false, fleetDP, "Aztlan interception");
        // Cambra Peregrini's fall ends the jump-ins.
        if (HefSiteDefense.cambraOffline()) return new Odds(0f, false, fleetDP, "Cambra Peregrini is offline");
        if (!nearJumpAnchor(player)) {
            return new Odds(0f, false, fleetDP, "no planet, star or jump point within " + (int) ANCHOR_RADIUS);
        }
        boolean debut = !Global.getSector().getMemoryWithoutUpdate().getBoolean(DEBUT_JUMPED);
        if (HefBattleReinforcements.isAlwaysReinforced(battle)) {
            return new Odds(1f, debut, fleetDP, "always reinforced");
        }
        if (debut) {
            // No jump-ins before the debut; the debut fight is guaranteed and is retried
            // on the next fight if the player withdraws first or the jump fails.
            if (fight < DEBUT_FIGHT) return new Odds(0f, false, fleetDP, "debut comes on fight " + DEBUT_FIGHT);
            return new Odds(1f, true, fleetDP, "debut");
        }
        float fights = fightsPerAmbush(fleetDP);
        return new Odds(1f / fights, false, fleetDP, "one in " + fights + " fights at " + fleetDP + " DP");
    }

    /**
     * The odds the coming roll for this battle will use, for the pre-battle readout; null
     * when the battle is not against the HEF or Task Force Peregrinus.
     */
    static Odds upcoming(BattleAPI battle, CampaignFleetAPI player) {
        if (battle == null || player == null || !HefBattleReinforcements.hasHefEnemy(battle)) return null;
        float fleetDP = TroyDepartureInteraction.getFleetDP(player);
        if (!HefBattleReinforcements.reinforcementsAllowed()
                && !HefBattleReinforcements.isAlwaysReinforced(battle)) {
            return new Odds(0f, false, fleetDP, "HEF not hostile");
        }
        if (lastRolledBattle.get() == battle) return new Odds(0f, false, fleetDP, "battle already rolled");
        int fight = Global.getSector().getMemoryWithoutUpdate().getInt(HOSTILE_FIGHTS) + 1;
        return oddsFor(battle, player, fight);
    }

    /** A planet, star or jump point within ANCHOR_RADIUS of the fleet, edge to edge. */
    static boolean nearJumpAnchor(CampaignFleetAPI fleet) {
        LocationAPI here = fleet == null ? null : fleet.getContainingLocation();
        if (here == null) return false;
        for (PlanetAPI planet : here.getPlanets()) {
            if (withinAnchorRadius(fleet, planet)) return true;
        }
        for (SectorEntityToken point : here.getJumpPoints()) {
            if (withinAnchorRadius(fleet, point)) return true;
        }
        return false;
    }

    private static boolean withinAnchorRadius(SectorEntityToken fleet, SectorEntityToken body) {
        return Misc.getDistance(fleet.getLocation(), body.getLocation())
                - fleet.getRadius() - body.getRadius() <= ANCHOR_RADIUS;
    }

    @Override
    public void advance(float amount, List<InputEventAPI> events) {
        if (engine == null) return;
        if (finished) {
            // Registered for every battle; it leaves the engine once it has nothing to do.
            engine.removePlugin(this);
            return;
        }
        if (!decided) {
            decided = true;
            try {
                decide();
            } catch (Throwable t) {
                finished = true;
                Global.getLogger(PeregriniTransverseJump.class).warn(
                        "Task Force Peregrinus jump-in check failed", t);
            }
            if (!armed) {
                finished = true;
                engine.removePlugin(this);
                return;
            }
        }
        if (flashElapsed >= 0f && !engine.isPaused()) {
            flashElapsed += amount;
            if (!flashSoundPlayed && flashElapsed >= FLASH_TEXT_DELAY) {
                flashSoundPlayed = true;
                Global.getSoundPlayer().playUISound("chatter_fleet_intro", 1f, 1f);
            }
            if (flashElapsed > FLASH_TOTAL) flashElapsed = -1f;
        }
        if (engine.isPaused() || amount <= 0f) return;
        try {
            advanceArmed(amount);
        } catch (Throwable t) {
            finished = true;
            Global.getLogger(PeregriniTransverseJump.class).warn(
                    "Task Force Peregrinus jump-in failed", t);
        }
    }

    /**
     * Runs once, on the battle's first combat frame. Also starts the long-range strike
     * wings (HefStrikeWings) when a launch point is in range.
     */
    private void decide() {
        if (!engine.isInCampaign() || engine.isInCampaignSim() || Global.getSector() == null) return;
        CampaignFleetAPI player = Global.getSector().getPlayerFleet();
        BattleAPI battle = player == null ? null : player.getBattle();
        if (battle == null) return;
        // Ordinary fleet engagements use the native dialog, including combined fleets.
        // Update standing before this battle rolls for HEF reinforcements.
        if (engine.getContext() != null
                && engine.getContext().getPlayerGoal() == com.fs.starfarer.api.fleet.FleetGoal.ATTACK
                && HefReputation.playerAttacksExpedition(battle)) {
            HegemonyExpeditionQuest.commitAttack(null);
        }
        // Q-ships spring whatever the HEF's standing, on every engagement of the battle.
        QShipReveal.addIfNeeded(engine, battle);
        CountryHome.Deployment.addIfNeeded(engine, battle);
        DriftingWallBattleCreationPlugin.reinforceVoss(engine, battle);
        PeregriniAsteroidAmbush.addIfNeeded(engine, battle);
        if (!HefBattleReinforcements.hasHefEnemy(battle)) return;
        HefIntercepts.addIfNeeded(engine, battle, player);
        VossChatter.addIfNeeded(engine, battle, player);
        boolean hostile = HefBattleReinforcements.reinforcementsAllowed();
        if (!hostile && !HefBattleReinforcements.isAlwaysReinforced(battle)) return;
        // Re-engaging the same battle (pursuit) neither counts nor rolls again.
        if (lastRolledBattle.get() == battle) return;
        lastRolledBattle = new WeakReference<BattleAPI>(battle);

        HefBattleReinforcements.StrikePlan strike = HefBattleReinforcements.planStrike(battle, player);
        if (strike != null) {
            engine.addPlugin(new HefStrikeWings(strike));
            Global.getLogger(PeregriniTransverseJump.class).info("Long-range strike from "
                    + strike.sourceName + ", " + Math.round(strike.distance) + " units: "
                    + strike.dragons + " Rapid Dragons, first at " + strike.firstWaveAt + " s");
        }

        com.fs.starfarer.api.campaign.rules.MemoryAPI memory =
                Global.getSector().getMemoryWithoutUpdate();
        int fight = memory.getInt(HOSTILE_FIGHTS) + 1;
        if (hostile) memory.set(HOSTILE_FIGHTS, fight);
        keepMusic = HefBattleReinforcements.isCambraBattle(battle);
        Odds odds = oddsFor(battle, player, fight);
        if (!odds.isPossible() || odds.debut) {
            Global.getLogger(PeregriniTransverseJump.class).info("Task Force Peregrinus: HEF fight "
                    + fight + " since hostilities, jump-in " + odds);
        }
        if (!odds.isPossible()) return;
        targetDP = scaledDP(odds.fleetDP);
        if (odds.debut) {
            debut = true;
            armed = true;
            jumpAt = JUMP_MIN_TIME;
            return;
        }
        boolean hit = Math.random() < odds.chance;
        Global.getLogger(PeregriniTransverseJump.class).info("Task Force Peregrinus jump-in roll: "
                + odds + ", " + (hit ? "jumping in" : "no jump"));
        if (!hit) return;
        armed = true;
        jumpAt = JUMP_MIN_TIME + (float) Math.random() * (JUMP_MAX_TIME - JUMP_MIN_TIME);
    }

    private void advanceArmed(float amount) {
        elapsed += amount;
        if (!planned) {
            CombatTaskManagerAPI tasks = engine.getFleetManager(FleetSide.PLAYER).getTaskManager(false);
            if (tasks != null && tasks.isInFullRetreat()) {
                finished = true;
                return;
            }
            // Keep the battle open until the jump, so it still happens if the HEF ships die first.
            engine.setCombatNotOverForAtLeast(1f);
            if (!warned && (elapsed >= jumpAt - WARNING_LEAD || HefChatter.isEnemyLosing(engine, 0.5f))) {
                warned = true;
                // Heavy losses start the same countdown as a timed jump, including the full warning.
                jumpAt = elapsed + WARNING_LEAD;
                if (!SinniAmbushWarning.say(engine, SinniAmbushWarning.JUMP)) {
                    engine.getCombatUI().addMessage(1, new Object[] {
                            TransverseJumpFx.RIFT_COLOR, "Transverse jump signatures detected." });
                }
                HefIntercepts.reportIncoming(engine, "Avi", "Peregrinus");
            }
            if (elapsed >= jumpAt - MUSIC_LEAD && !keepMusic) PeregriniMusic.playJumpIn();
            // The enemy roster can still be empty during initial deployment.
            if (elapsed >= jumpAt) {
                planned = true;
                if (!planJumps()) {
                    PeregriniMusic.release();
                    finished = true;
                    return;
                }
                flashElapsed = 0f;
                flashSoundPlayed = false;
                if (debut) {
                    // The cutscene opens once the player's fleet is out of combat.
                    Global.getSector().getMemoryWithoutUpdate().set(DEBUT_JUMPED, true);
                    PeregriniDebutScene.queue();
                }
            }
            return;
        }

        boolean allDone = true;
        for (Jump jump : jumps) {
            advanceJump(jump, amount);
            if (!jump.done) allDone = false;
        }
        if (allDone) {
            finished = flashElapsed < 0f;
            if (finished) HefIntercepts.watchJumpIn(engine, landedShips());
        } else {
            engine.setCombatNotOverForAtLeast(1f);
        }
    }

    private List<ShipAPI> landedShips() {
        List<ShipAPI> ships = new ArrayList<>();
        for (Jump jump : jumps) {
            if (jump.ship != null) ships.add(jump.ship);
        }
        return ships;
    }

    private boolean planJumps() {
        CampaignFleetAPI player = Global.getSector().getPlayerFleet();
        Random random = new Random();
        CampaignFleetAPI source = PeregriniFleets.createAmbushFleet(
                player.getLocationInHyperspace(), targetDP, random);
        if (source == null || source.isEmpty()) return false;
        List<FleetMemberAPI> members = source.getFleetData().getMembersListCopy();
        // Smaller ships first, larger ships after.
        Collections.sort(members, new Comparator<FleetMemberAPI>() {
            @Override
            public int compare(FleetMemberAPI a, FleetMemberAPI b) {
                int bySize = Integer.compare(a.getHullSpec().getHullSize().ordinal(),
                        b.getHullSpec().getHullSize().ordinal());
                return bySize != 0 ? bySize
                        : Float.compare(a.getDeploymentPointsCost(), b.getDeploymentPointsCost());
            }
        });
        // Arrival positions are shuffled so each size class is spread around the player.
        List<Integer> slots = new ArrayList<>();
        for (int i = 0; i < members.size(); i++) slots.add(i);
        Collections.shuffle(slots, random);

        ShipAPI anchor = engine.getPlayerShip();
        Vector2f center = anchor != null && anchor.isAlive()
                ? new Vector2f(anchor.getLocation()) : new Vector2f(0f, 0f);
        float halfW = engine.getMapWidth() / 2f - 600f;
        float halfH = engine.getMapHeight() / 2f - 600f;
        float baseAngle = random.nextFloat() * 360f;
        float stagger = Math.min(STAGGER_MAX, STAGGER_TOTAL / Math.max(1, members.size()));
        float ring = 1300f + 60f * members.size();
        for (int i = 0; i < members.size(); i++) {
            float angle = baseAngle + slots.get(i) * (360f / members.size());
            float dist = ring + random.nextFloat() * 500f;
            Vector2f loc = Misc.getUnitVectorAtDegreeAngle(angle);
            loc.scale(dist);
            Vector2f.add(loc, center, loc);
            loc.x = Math.max(-halfW, Math.min(halfW, loc.x));
            loc.y = Math.max(-halfH, Math.min(halfH, loc.y));
            float facing = Misc.getAngleInDegrees(loc, center);
            jumps.add(new Jump(members.get(i), loc, facing, -i * stagger));
        }
        Global.getLogger(PeregriniTransverseJump.class).info("Task Force Peregrinus transverse jump: "
                + PeregriniFleets.getDeploymentPoints(source) + " of " + targetDP + " DP, "
                + members.size() + " ships");
        return true;
    }

    private void advanceJump(Jump jump, float amount) {
        if (jump.done) return;
        jump.t += amount;
        if (jump.t < 0f) return;

        if (!jump.opened) {
            jump.opened = true;
            TransverseJumpFx.playJumpSound("jump_point_open", 0.8f);
            if (!keepMusic) PeregriniMusic.playJumpIn();
        }
        if (jump.t < TransverseJumpFx.RIFT_TIME) {
            jump.particleTimer -= amount;
            if (jump.particleTimer <= 0f) {
                jump.particleTimer = TransverseJumpFx.PARTICLE_INTERVAL;
                TransverseJumpFx.riftParticles(engine, jump.loc, jump.t / TransverseJumpFx.RIFT_TIME);
            }
            return;
        }
        if (jump.ship == null) {
            jump.ship = TransverseJumpFx.arrive(engine, jump.member, jump.loc, jump.facing);
            if (jump.ship == null) {
                jump.done = true;
            } else {
                HefIntercepts.landed(engine, jump.member);
            }
            return;
        }
        if (TransverseJumpFx.fadeIn(jump.ship, jump, jump.t - TransverseJumpFx.RIFT_TIME)) jump.done = true;
    }

    @Override
    public void renderInUICoords(ViewportAPI viewport) {
        if (flashElapsed < 0f || engine == null) return;
        if (!engine.isUIShowingHUD() || engine.getCombatUI().isShowingCommandUI()) return;
        try {
            drawFlash();
        } catch (Throwable t) {
            flashElapsed = -1f;
            Global.getLogger(PeregriniTransverseJump.class).warn(
                    "Could not draw the transverse jump warning", t);
        }
    }

    /** The Combat Chatter-style warning splash from the test mission. */
    private void drawFlash() {
        float t = flashElapsed;
        float imageAlpha;
        if (t < FLASH_IMAGE_IN) imageAlpha = t / FLASH_IMAGE_IN;
        else if (t > FLASH_TOTAL - FLASH_IMAGE_OUT) imageAlpha = Math.max(0f, (FLASH_TOTAL - t) / FLASH_IMAGE_OUT);
        else imageAlpha = 1f;
        float textScale;
        if (t < FLASH_TEXT_DELAY) textScale = 0f;
        else if (t < FLASH_TEXT_DELAY + FLASH_TEXT_IN) textScale = (t - FLASH_TEXT_DELAY) / FLASH_TEXT_IN;
        else if (t < FLASH_TOTAL - FLASH_TEXT_OUT) textScale = 1f;
        else textScale = Math.max(0f, (FLASH_TOTAL - t) / FLASH_TEXT_OUT);

        int width = Display.getWidth();
        int height = Display.getHeight();
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT);
        GL11.glMatrixMode(GL11.GL_PROJECTION);
        GL11.glPushMatrix();
        GL11.glLoadIdentity();
        GL11.glViewport(0, 0, width, height);
        GL11.glOrtho(0.0, width, 0.0, height, -1.0, 1.0);
        GL11.glMatrixMode(GL11.GL_MODELVIEW);
        GL11.glPushMatrix();
        GL11.glLoadIdentity();
        GL11.glEnable(GL11.GL_TEXTURE_2D);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        try {
            SpriteAPI sprite = Global.getSettings().getSprite(WARNING_SIGIL);
            if (sprite != null && sprite.getHeight() > 0f) {
                float mult = height / sprite.getHeight() * 0.6f;
                GL11.glPushMatrix();
                try {
                    GL11.glTranslatef(width / 2f, height / 2f, 0f);
                    GL11.glScalef(mult, mult, 1f);
                    sprite.setAlphaMult(0.35f * imageAlpha);
                    sprite.renderAtCenter(0f, 0f);
                } finally {
                    GL11.glPopMatrix();
                }
            }
            if (textScale > 0f) {
                if (!fontTried) {
                    fontTried = true;
                    font = FlashText.loadFont();
                }
                if (font != null) {
                    float alpha = 0.75f * Math.min(imageAlpha, 1f);
                    float size = Math.round(0.1f * height / 2f);
                    float maxWidth = 0.6f * width;
                    float y = height * 0.35f;
                    FlashText.draw(font, "-- CAUTION --", new Color(255, 255, 0, (int) (255 * alpha)),
                            size, maxWidth, width / 2f, y + size * 1.1f, textScale);
                    FlashText.draw(font, WARNING_TITLE, new Color(255, 255, 255, (int) (255 * alpha)),
                            size, maxWidth, width / 2f, y, textScale);
                    FlashText.draw(font, WARNING_SUBTITLE, new Color(255, 255, 255, (int) (255 * alpha)),
                            size * 0.7f, maxWidth, width / 2f, y - size * 1.0f, textScale);
                }
            }
        } finally {
            GL11.glMatrixMode(GL11.GL_MODELVIEW);
            GL11.glPopMatrix();
            GL11.glMatrixMode(GL11.GL_PROJECTION);
            GL11.glPopMatrix();
            GL11.glMatrixMode(GL11.GL_MODELVIEW);
            GL11.glPopAttrib();
        }
    }

    /** LazyLib text (loaded with Combat Chatter); kept separate so a missing LazyLib only drops the text. */
    private static final class FlashText {
        static Object loadFont() {
            try {
                return org.lazywizard.lazylib.ui.LazyFont.loadFont(
                        Global.getSettings().getString("chatter_introFont"));
            } catch (Throwable t) {
                Global.getLogger(PeregriniTransverseJump.class).warn(
                        "Could not load Combat Chatter's intro font", t);
                return null;
            }
        }

        static void draw(Object fontObject, String text, Color color, float size, float maxWidth,
                float centerX, float y, float scaleX) {
            org.lazywizard.lazylib.ui.LazyFont font = (org.lazywizard.lazylib.ui.LazyFont) fontObject;
            org.lazywizard.lazylib.ui.LazyFont.DrawableString str =
                    font.createText(text, color, size, maxWidth);
            GL11.glPushMatrix();
            try {
                GL11.glTranslatef(centerX, y, 0f);
                GL11.glScalef(scaleX, 1f, 1f);
                GL11.glTranslatef(-str.getWidth() / 2f, str.getHeight(), 0f);
                str.draw(0f, 0f);
            } finally {
                GL11.glPopMatrix();
            }
        }
    }

    /** One pending arrival. */
    private static final class Jump {
        final FleetMemberAPI member;
        final Vector2f loc;
        final float facing;
        float t;
        float particleTimer = 0f;
        boolean opened = false;
        boolean done = false;
        ShipAPI ship;

        Jump(FleetMemberAPI member, Vector2f loc, float facing, float t) {
            this.member = member;
            this.loc = loc;
            this.facing = facing;
            this.t = t;
        }
    }
}
