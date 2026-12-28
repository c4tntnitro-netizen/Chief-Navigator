package chiefnavigator.quest;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.SoundAPI;
import com.fs.starfarer.api.graphics.SpriteAPI;
import com.fs.starfarer.api.ui.CustomPanelAPI;
import com.fs.starfarer.api.ui.LabelAPI;
import com.fs.starfarer.api.ui.TooltipMakerAPI;
import java.awt.Color;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.histidine.chatter.combat.ChatterCombatDrawer.FleetIntro;
import org.lwjgl.opengl.GL11;

/** Campaign presentation of the Domain chart grant. The dialog owns the clock and the sounds. */
final class NavigationAdvisory {
    private static final String TITLE = "DOMAIN NAVIGATION ADVISORY AUTHORIZATION";
    private static final String TRANSIT = "Domain Navigation Authorization - FOB Ithaca Transit";
    private static final String GRANTED = "NAVIGATION ACCESS GRANTED";
    private static final float LOADING_RATE = 2f;
    private static final float TRANSIT_START = 1f;
    // The confirmation chime starts at 24.49s in superior_data_loading.wav.
    private static final float FLASH = 24.49f / LOADING_RATE;
    private static final float STARS = FLASH + 1.4f;
    private static final float STEP = 0.135f / LOADING_RATE;
    private static final Color CYAN = new Color(141, 239, 255);
    private static final Color GOLD = new Color(255, 211, 116);

    // Reuse Chatter's actual crest fade and horizontal text animation without
    // starting its combat plugin or touching the combat message queue.
    private final FleetIntro intro = new FleetIntro(TITLE, null, null);
    private final int count;
    private final SpriteAPI crest;
    private final LabelAPI heading, transit, granted;
    private final LabelAPI[] commands, packets;
    private SoundAPI loadingSound;
    private float time;
    private int nextStar;
    private int typed = -1;

    NavigationAdvisory(CustomPanelAPI panel, int count) {
        this.count = count;
        crest = Global.getSettings().getSprite("chief_navigator_chatter", "domain_crest");
        TooltipMakerAPI text = panel.createUIElement(1000f, 40f, false);
        text.setParaFont(Global.getSettings().getString("chatter_introFont"));
        heading = text.createLabel(TITLE, Color.WHITE);
        granted = text.createLabel(GRANTED, CYAN);
        text.setParaFont("graphics/fonts/orbitron20aa.fnt");
        transit = text.createLabel(TRANSIT + "_", GOLD);
        text.setParaFont("graphics/fonts/victor16.fnt");
        var script = new ArrayList<>(List.of(
            "> nav.init()", "link.open(ITHACA)", "unit = FOB_ITHACA", "port.select(TRANSIT)",
            "read(unit.manifest)", "load(nav.advisory)", "verify(unit.seal)", "seal.match = TRUE",
            "> chart.mount()", "arm = ORION", "region = SUPERIOR", "read(region.index)",
            "entries = " + count, "load(ephemerides)", "epoch.sync()"));
        for (int i = 1; i <= count; i++) {
            String system = "star[" + i + "]";
            script.add("read(" + system + ".orbit)");
            script.add("solve(" + system + ".fix)");
            script.add("index(" + system + ")");
        }
        script.addAll(List.of(
            "route.bind(unit)", "check(transit.path)", "request(ADVISORY)", "await(domain.reply)",
            "reply.status = OK", "grant(TRANSIT)", "chart.commit()", "> nav.plot()"));
        commands = new LabelAPI[script.size()];
        packets = new LabelAPI[script.size()];
        for (int i = 0; i < script.size(); i++) {
            commands[i] = text.createLabel(script.get(i), CYAN);
            packets[i] = text.createLabel(String.format(Locale.ROOT, "%04X   %08X   [OK]",
                    i * 16, script.get(i).hashCode()), CYAN);
        }
    }

    boolean advance(float amount) {
        float previous = time;
        time += amount;
        // Preserve Chatter's opening and closing fades, holding the crest between them.
        intro.elapsed = Math.min(time, Math.max(1f, FleetIntro.TOTAL_TTL - (FLASH - time)));
        if (starAge(count - 1) >= 0.32f) return true;

        // Crossings, not render calls, trigger cues. Coalesce ticks on slow frames.
        if (previous == 0f && time > 0f && time < FLASH) {
            loadingSound = play("chief_navigator_superior_data_loading", LOADING_RATE, 0.6f);
        }
        if (previous < FLASH && time >= FLASH) play("ui_discovered_entity", 1f, 0.6f);
        if (nextStar < count && starAge(nextStar) >= 0f) {
            while (nextStar < count && starAge(nextStar) >= 0f) nextStar++;
            play("ui_button_mouseover", 0.96f + ((nextStar - 1) * 5 % 9) * 0.01f, 0.65f);
        }
        return false;
    }

    void stopAudio() {
        if (loadingSound != null) {
            loadingSound.stop();
            loadingSound = null;
        }
    }

    private static SoundAPI play(String cue, float pitch, float volume) {
        var player = Global.getSoundPlayer();
        return player == null ? null : player.playUISound(cue, pitch, volume);
    }

    private float progress() {
        float t = unit(time / FLASH);
        return t * (0.5f + 0.5f * t);
    }

    float starAge(int index) {
        return time - (STARS + index * STEP);
    }

    float terrainVisibility() {
        return unit((time - FLASH) / (STARS - FLASH));
    }

    float visibility(int index) {
        float age = starAge(index);
        if (age < 0f) return 0f;
        if (age < 0.045f) return 1f;
        if (age < 0.085f) return 0.16f;
        return Math.min(1f, 0.16f + (age - 0.085f) * 18f);
    }

    private static float unit(float value) {
        return Math.min(1f, Math.max(0f, value));
    }

    void render(float x, float y, float w, float h, float alpha) {
        if (time >= STARS) return;
        float cx = x + w * 0.5f;
        float cy = y + h * 0.5f;
        float fade = unit(time / 0.36f) * unit((STARS - time) / 0.42f);
        float after = time - FLASH;
        float flash = after < 0f ? 0f : unit(1f - after / 0.28f);
        float size = Math.min(h * 0.53f, w * 0.38f);
        float center = y + h * 0.35f;
        float band = Math.min(h * 0.09f, 78f);

        GL11.glMatrixMode(GL11.GL_MODELVIEW);
        rect(x, y, w, h, Color.BLACK, 0.81f * alpha * fade);
        if (time < FLASH) {
            // Scroll the two ends of the same transfer behind the advisory.
            float cursor = progress() * commands.length;
            int last = Math.min((int) cursor, commands.length - 1);
            int rows = Math.min(16, (int)(h * 0.4f / 19f));
            float scroll = (cursor - last) * 19f;
            for (int i = last; i >= 0 && last - i < rows; i--) {
                int age = last - i;
                float py = cy + h * 0.02f + scroll + age * 19f;
                float a = alpha * fade * unit((FLASH - time) / 0.35f)
                        * (age == 0 ? 0.9f : 0.65f * (1f - (float) age / rows));
                line(commands[i], x + w * 0.09f + commands[i].getWidth() / 2f, py, 1f, w * 0.22f, 1f, a);
                line(packets[i], x + w * 0.91f - packets[i].getWidth() / 2f, py, 1f, w * 0.22f, 1f, a);
            }
        }
        GL11.glEnable(GL11.GL_TEXTURE_2D);
        crest.setAdditiveBlend();
        crest.setSize(size, size);
        crest.setAlphaMult(alpha * (after < 0 ? 0.54f * intro.getAlphaMult() : 0.35f * fade));
        crest.renderAtCenter(cx, cy + h * 0.16f);

        float expansion = after < 0f ? intro.getSizeMult() : unit(after / 0.14f) * fade;
        if (expansion > 0f) {
            float span = w * 0.82f * expansion;
            rect(cx - span / 2f, center - band, span, band * 2f, Color.BLACK, 0.89f * fade * alpha);
            for (int side = -1; side <= 1; side += 2) {
                rect(cx - span / 2f, center + side * band, span, 1f, CYAN, 0.55f * alpha * fade);
            }
            if (after < 0f) {
                rect(cx - span / 2f, center - band, span * progress(), 3f, CYAN, alpha * expansion);
                line(heading, cx, center + band * 0.27f, Math.max(1f, h / 600f), w * 0.76f, expansion, alpha);
                if (time >= TRANSIT_START) {
                    int letters = Math.min(TRANSIT.length(), (int)((time - TRANSIT_START) * 62f));
                    if (typed != letters) {
                        typed = letters;
                        transit.setText(TRANSIT.substring(0, typed) + (typed < TRANSIT.length() ? "_" : ""));
                    }
                    line(transit, cx, center - band * 0.37f, Math.max(0.92f, h / 770f), w * 0.67f, expansion, alpha);
                }
            } else {
                line(granted, cx, center, Math.max(1.25f, h / 480f), w * 0.72f, expansion, alpha * fade);
            }
        }
        if (flash > 0f) {
            rect(x, y, w, h, CYAN, 0.26f * alpha * flash * flash);
            rect(x, center - band * flash, w, 2 * band * flash, Color.WHITE, 0.74f * alpha * flash);
        }
    }

    private static void line(LabelAPI label, float x, float y, float scale, float max,
                             float stretch, float alpha) {
        scale = Math.min(scale, max / Math.max(1f, label.getWidth()));
        GL11.glPushMatrix();
        try {
            GL11.glTranslatef(Math.round(x), Math.round(y), 0f);
            GL11.glScalef(scale * stretch, scale, 1f);
            GL11.glTranslatef(-label.getWidth() / 2f, -label.getHeight() / 2f, 0f);
            label.render(alpha);
        } finally {
            GL11.glPopMatrix();
        }
    }

    private static void rect(float x, float y, float w, float h, Color color, float alpha) {
        GL11.glDisable(GL11.GL_TEXTURE_2D);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        GL11.glColor4f(color.getRed() / 255f, color.getGreen() / 255f, color.getBlue() / 255f, alpha);
        GL11.glBegin(GL11.GL_QUADS);
        GL11.glVertex2f(x, y);
        GL11.glVertex2f(x + w, y);
        GL11.glVertex2f(x + w, y + h);
        GL11.glVertex2f(x, y + h);
        GL11.glEnd();
        GL11.glEnable(GL11.GL_TEXTURE_2D);
    }
}
