package data.missions.chief_navigator_transverse_jump_test;

import java.awt.Color;
import java.util.ArrayList;
import java.util.List;

import org.lwjgl.util.vector.Vector2f;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.combat.BaseEveryFrameCombatPlugin;
import com.fs.starfarer.api.combat.CombatEngineAPI;
import com.fs.starfarer.api.combat.CombatFleetManagerAPI;
import com.fs.starfarer.api.combat.ShipAPI;
import com.fs.starfarer.api.fleet.FleetGoal;
import com.fs.starfarer.api.fleet.FleetMemberType;
import com.fs.starfarer.api.mission.FleetSide;
import com.fs.starfarer.api.mission.MissionDefinitionAPI;
import com.fs.starfarer.api.mission.MissionDefinitionPlugin;
import com.fs.starfarer.api.util.Misc;

import org.lazywizard.lazylib.ui.LazyFont;
import org.lwjgl.opengl.Display;
import org.lwjgl.opengl.GL11;

import com.fs.starfarer.api.combat.ViewportAPI;
import com.fs.starfarer.api.graphics.SpriteAPI;

/**
 * Test mission for CN-050: an ordinary skirmish, then after one minute of
 * unpaused combat four enemy Task Force Peregrinus ships (one of each type) transverse jump into the middle of the
 * battlefield near the player's flagship.
 */
public class MissionDefinition implements MissionDefinitionPlugin {
    private static final float FIRST_JUMP_AT = 60f;
    private static final float STAGGER = 1.5f;
    private static final float RIFT_TIME = 6f;
    private static final float FADE_IN_TIME = 1.2f;
    private static final String WARNING_TITLE = "\\\\ WARNING: TASK FORCE PEREGRINUS \\\\";
    private static final String WARNING_SUBTITLE = "TRANSVERSE JUMP DETECTED";
    // Flash timing, modelled on Combat Chatter's fleet-intro splash but held longer (Chatter's is about 4 s).
    private static final float FLASH_TEXT_DELAY = 0.5f;
    private static final float FLASH_TEXT_IN = 0.5f;
    private static final float FLASH_TEXT_PEAK = 6f;
    private static final float FLASH_TEXT_OUT = 0.75f;
    private static final float FLASH_TOTAL = FLASH_TEXT_DELAY + FLASH_TEXT_IN + FLASH_TEXT_PEAK + FLASH_TEXT_OUT;
    private static final float FLASH_IMAGE_IN = 0.5f;
    private static final float FLASH_IMAGE_OUT = 0.75f;
    // Task Force Peregrinus sigil (registered in settings.json as chief_navigator_chatter.peregrini_sigil).
    private static final String WARNING_SIGIL = "graphics/chatter/chief_navigator_peregrini_sigil.png";

    public void defineMission(MissionDefinitionAPI api) {
        api.initFleet(FleetSide.PLAYER, "ISS", FleetGoal.ATTACK, false);
        api.initFleet(FleetSide.ENEMY, "HSS", FleetGoal.ATTACK, true);
        api.setFleetTagline(FleetSide.PLAYER, "Survey escort");
        api.setFleetTagline(FleetSide.ENEMY, "Hegemony patrol");
        api.addBriefingItem("Fight the patrol as normal.");
        api.addBriefingItem("After one minute, an Enforcer, an Eagle, a Falcon and a Legion of Task Force Peregrinus transverse jump into the battlefield near your flagship, smallest first. TODO");

        api.addToFleet(FleetSide.PLAYER, "eagle_Assault", FleetMemberType.SHIP, "ISS Wayfinder", true);
        api.addToFleet(FleetSide.PLAYER, "falcon_CS", FleetMemberType.SHIP, false);
        api.addToFleet(FleetSide.PLAYER, "hammerhead_Balanced", FleetMemberType.SHIP, false);
        api.addToFleet(FleetSide.PLAYER, "hammerhead_Balanced", FleetMemberType.SHIP, false);

        api.addToFleet(FleetSide.ENEMY, "enforcer_Assault", FleetMemberType.SHIP, true);
        api.addToFleet(FleetSide.ENEMY, "lasher_CS", FleetMemberType.SHIP, false);
        api.addToFleet(FleetSide.ENEMY, "lasher_CS", FleetMemberType.SHIP, false);

        api.initMap(-6000f, 6000f, -6000f, 6000f);

        api.addPlugin(new BaseEveryFrameCombatPlugin() {
            private final String[] variants = new String[] {
                    // Smaller ships first, larger ships after.
                    "chief_navigator_enforcer_peregrini_Elite", "chief_navigator_eagle_peregrini_Elite",
                    "chief_navigator_falcon_peregrini_Elite", "chief_navigator_legion_peregrini_Elite" };
            // Jump-point purple, from the vanilla wormhole band texture (62,18,135) brightened for additive particles.
            private final Color riftColor = new Color(140, 50, 255, 255);
            private final Color coreColor = new Color(235, 215, 255, 255);

            private CombatEngineAPI engine;
            private float elapsed = 0f;
            private boolean warned = false;
            private boolean planned = false;
            private float flashElapsed = -1f;
            private boolean flashSoundPlayed = false;
            private LazyFont flashFont;
            private boolean flashFontTried = false;
            private final List jumps = new ArrayList();

            public void init(CombatEngineAPI engine) {
                this.engine = engine;
                chiefnavigator.quest.PeregriniMusic.release();
                // Keep the fight open until the reinforcements have arrived.
                engine.setDoNotEndCombat(true);
            }

            public void advance(float amount, List events) {
                if (engine == null) return;
                if (engine.isCombatOver()) {
                    chiefnavigator.quest.PeregriniMusic.release();
                    return;
                }
                if (engine.isPaused()) return;
                elapsed += amount;

                if (!warned && elapsed >= FIRST_JUMP_AT - 5f) {
                    warned = true;
                    engine.getCombatUI().addMessage(1, new Object[] {
                            riftColor, "Transverse jump signatures detected." });
                }
                // The battle music starts one second before the first rift opens.
                if (!planned && elapsed >= FIRST_JUMP_AT - 1f) {
                    chiefnavigator.quest.PeregriniMusic.playJumpIn();
                }
                if (!planned && elapsed >= FIRST_JUMP_AT) {
                    planned = true;
                    planJumps();
                    startFlash();
                }

                if (flashElapsed >= 0f) {
                    flashElapsed += amount;
                    if (!flashSoundPlayed && flashElapsed >= FLASH_TEXT_DELAY) {
                        flashSoundPlayed = true;
                        // Combat Chatter's own fleet-intro trill.
                        Global.getSoundPlayer().playUISound("chatter_fleet_intro", 1f, 1f);
                    }
                    if (flashElapsed > FLASH_TOTAL) flashElapsed = -1f;
                }

                boolean allDone = planned;
                for (int i = 0; i < jumps.size(); i++) {
                    Jump jump = (Jump) jumps.get(i);
                    advanceJump(jump, amount);
                    if (!jump.done) allDone = false;
                }
                if (allDone) engine.setDoNotEndCombat(false);
            }

            /** Starts the warning flash, only when Combat Chatter is enabled; presentation only. */
            private void startFlash() {
                if (!Global.getSettings().getModManager().isModEnabled("chatter")) return;
                flashElapsed = 0f;
            }

            public void renderInUICoords(ViewportAPI viewport) {
                if (flashElapsed < 0f || engine == null) return;
                if (!engine.isUIShowingHUD() || engine.getCombatUI().isShowingCommandUI()) return;
                try {
                    drawFlash();
                } catch (Throwable t) {
                    flashElapsed = -1f;
                    Global.getLogger(MissionDefinition.class).warn("Could not draw the transverse jump warning", t);
                }
            }

            /** Draws the sigil and warning text the way Combat Chatter draws its fleet-intro splash. */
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

                    LazyFont font = getFlashFont();
                    if (font != null && textScale > 0f) {
                        float alpha = 0.75f * Math.min(imageAlpha, 1f);
                        float size = Math.round(0.1f * height / 2f);
                        float maxWidth = 0.6f * width;
                        float y = height * 0.35f;
                        drawLine(font, "-- CAUTION --", new Color(255, 255, 0, (int) (255 * alpha)),
                                size, maxWidth, width / 2f, y + size * 1.1f, textScale);
                        drawLine(font, WARNING_TITLE, new Color(255, 255, 255, (int) (255 * alpha)),
                                size, maxWidth, width / 2f, y, textScale);
                        drawLine(font, WARNING_SUBTITLE, new Color(255, 255, 255, (int) (255 * alpha)),
                                size * 0.7f, maxWidth, width / 2f, y - size * 1.0f, textScale);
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

            private void drawLine(LazyFont font, String text, Color color, float size, float maxWidth,
                                  float centerX, float y, float scaleX) {
                LazyFont.DrawableString str = font.createText(text, color, size, maxWidth);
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

            /**
             * Jump sounds at triple loudness: three identical copies started together add up to three times
             * the amplitude, which still works where a single sound's volume is capped at 1.
             */
            private void playJumpSound(String id, float volume) {
                Global.getSoundPlayer().playUISound(id, 1f, volume);
                Global.getSoundPlayer().playUISound(id, 1f, volume);
                Global.getSoundPlayer().playUISound(id, 1f, volume);
            }

            private LazyFont getFlashFont() {
                if (flashFontTried) return flashFont;
                flashFontTried = true;
                try {
                    flashFont = LazyFont.loadFont(Global.getSettings().getString("chatter_introFont"));
                } catch (Throwable t) {
                    Global.getLogger(MissionDefinition.class).warn("Could not load Combat Chatter's intro font", t);
                }
                return flashFont;
            }

            private void planJumps() {
                ShipAPI anchor = engine.getPlayerShip();
                Vector2f center = anchor != null && anchor.isAlive()
                        ? new Vector2f(anchor.getLocation()) : new Vector2f(0f, 0f);
                float baseAngle = (float) (Math.random() * 360f);
                for (int i = 0; i < variants.length; i++) {
                    float angle = baseAngle + i * (360f / variants.length);
                    float dist = 1300f + (float) Math.random() * 500f;
                    Vector2f loc = Misc.getUnitVectorAtDegreeAngle(angle);
                    loc.scale(dist);
                    Vector2f.add(loc, center, loc);
                    float facing = Misc.getAngleInDegrees(loc, center);
                    jumps.add(new Jump(variants[i], loc, facing, -i * STAGGER));
                }
            }

            private void advanceJump(Jump jump, float amount) {
                if (jump.done) return;
                jump.t += amount;
                if (jump.t < 0f) return;

                if (!jump.opened) {
                    jump.opened = true;
                    playJumpSound("jump_point_open", 0.8f);
                    chiefnavigator.quest.PeregriniMusic.playJumpIn();
                }

                if (jump.t < RIFT_TIME) {
                    float progress = jump.t / RIFT_TIME;
                    jump.particleTimer -= amount;
                    if (jump.particleTimer <= 0f) {
                        jump.particleTimer = 0.08f;
                        float size = 80f + 220f * progress;
                        engine.addSwirlyNebulaParticle(jump.loc, new Vector2f(), size, 1.6f, 0.3f, 0.3f,
                                0.6f, Misc.setAlpha(riftColor, (int) (90 + 120 * progress)), true);
                        engine.addNegativeParticle(jump.loc, new Vector2f(), size * 0.6f, 0.4f, 0.4f,
                                new Color(255, 255, 255, 160));
                        if (Math.random() < 0.35f + 0.5f * progress) {
                            float a = (float) (Math.random() * 360f);
                            Vector2f from = Misc.getUnitVectorAtDegreeAngle(a);
                            from.scale(size * 1.3f);
                            Vector2f.add(from, jump.loc, from);
                            engine.spawnEmpArcVisual(from, null, jump.loc, null, 6f, riftColor, coreColor);
                        }
                    }
                    return;
                }

                if (jump.ship == null) {
                    arrive(jump);
                    return;
                }

                float fade = Math.min(1f, (jump.t - RIFT_TIME) / FADE_IN_TIME);
                jump.ship.setExtraAlphaMult(fade);
                jump.ship.setJitter(jump, riftColor, 1f - fade, 4, 0f, 30f * (1f - fade));
                if (fade >= 1f) {
                    jump.ship.setExtraAlphaMult(1f);
                    jump.done = true;
                }
            }

            private void arrive(Jump jump) {
                CombatFleetManagerAPI fleet = engine.getFleetManager(FleetSide.ENEMY);
                boolean suppressed = fleet.isSuppressDeploymentMessages();
                fleet.setSuppressDeploymentMessages(true);
                ShipAPI ship = fleet.spawnShipOrWing(jump.variant, jump.loc, jump.facing, 0f);
                fleet.setSuppressDeploymentMessages(suppressed);
                if (ship == null) {
                    jump.done = true;
                    return;
                }
                jump.ship = ship;
                ship.setExtraAlphaMult(0f);
                Vector2f push = Misc.getUnitVectorAtDegreeAngle(jump.facing);
                push.scale(250f);
                ship.getVelocity().set(push);

                float radius = ship.getCollisionRadius();
                engine.addSmoothParticle(jump.loc, new Vector2f(), radius * 6f, 1f, 0.05f, 0.6f, coreColor);
                engine.addHitParticle(jump.loc, new Vector2f(), radius * 3f, 1f, 0.4f, riftColor);
                for (int i = 0; i < 8; i++) {
                    Vector2f vel = Misc.getUnitVectorAtDegreeAngle((float) (Math.random() * 360f));
                    vel.scale(80f + (float) Math.random() * 160f);
                    engine.addNebulaParticle(jump.loc, vel, radius * 1.5f, 2f, 0.1f, 0.3f, 1.4f,
                            Misc.setAlpha(riftColor, 140));
                }
                for (int i = 0; i < 6; i++) {
                    float a = (float) (Math.random() * 360f);
                    Vector2f to = Misc.getUnitVectorAtDegreeAngle(a);
                    to.scale(radius * 2.5f);
                    Vector2f.add(to, jump.loc, to);
                    engine.spawnEmpArcVisual(jump.loc, ship, to, null, 8f, riftColor, coreColor);
                }
                // Transverse Jump's own sound (abilities.csv worldOn: jump_point_open) on arrival too.
                playJumpSound("jump_point_open", 1f);
                playJumpSound("jump_point_close", 0.8f);
                engine.addFloatingText(jump.loc, "Transverse jump", 28f, riftColor, ship, 0f, 0f);
            }
        });
    }

    /** One pending reinforcement arrival. */
    private static final class Jump {
        final String variant;
        final Vector2f loc;
        final float facing;
        float t;
        float particleTimer = 0f;
        boolean opened = false;
        boolean done = false;
        ShipAPI ship;

        Jump(String variant, Vector2f loc, float facing, float t) {
            this.variant = variant;
            this.loc = loc;
            this.facing = facing;
            this.t = t;
        }
    }
}
