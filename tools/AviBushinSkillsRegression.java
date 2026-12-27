package chiefnavigator.quest;

import chiefnavigator.skills.AdeptOfTheStarsSkill;
import chiefnavigator.skills.AdeptOfTheWavesSkill;
import chiefnavigator.skills.BushinNoHoshiSkill;
import chiefnavigator.skills.BushinNoUmiSkill;
import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.SettingsAPI;
import com.fs.starfarer.api.characters.ShipSkillEffect;
import com.fs.starfarer.api.characters.SkillSpecAPI;
import com.fs.starfarer.api.combat.MutableShipStatsAPI;
import com.fs.starfarer.api.combat.ShipAPI.HullSize;
import java.awt.Color;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Muratani Avi's level and her two Bushin skills: exact numbers, stronger than Sinni's
 * Adept skills, stacking with them, cleanup, and the game's own skill loader.
 * Run like SinniOfficerSkillsRegression (separate JVM, -Xverify:none).
 */
public final class AviBushinSkillsRegression {
    private static void check(boolean ok, String what) { SinniOfficerSkillsRegression.check(ok, what); }
    private static void near(float want, float got, String what) { SinniOfficerSkillsRegression.near(want, got, what); }

    private static MutableShipStatsAPI with(HullSize size, Object... effectsAndIds) {
        MutableShipStatsAPI stats = new SinniOfficerSkillsRegression.ShipStats().stats;
        for (int i = 0; i < effectsAndIds.length; i += 2) {
            ShipSkillEffect effect = (ShipSkillEffect) effectsAndIds[i];
            effect.apply(stats, size, (String) effectsAndIds[i + 1], 2f);
            effect.apply(stats, size, (String) effectsAndIds[i + 1], 2f);
        }
        return stats;
    }

    private static void testUmi() {
        HullSize[] sizes = {HullSize.FRIGATE, HullSize.DESTROYER, HullSize.CRUISER, HullSize.CAPITAL_SHIP};
        float[] speeds = {105f, 60f, 45f, 35f};
        String id = BushinNoUmiSkill.ID;
        for (int i = 0; i < sizes.length; i++) {
            MutableShipStatsAPI avi = with(sizes[i], new BushinNoUmiSkill.Level1(), id, new BushinNoUmiSkill.Elite(), id);
            MutableShipStatsAPI sinni = with(sizes[i], new AdeptOfTheWavesSkill.Level1(), AdeptOfTheWavesSkill.ID,
                    new AdeptOfTheWavesSkill.Elite(), AdeptOfTheWavesSkill.ID);
            near(125f + speeds[i], avi.getMaxSpeed().getModifiedValue(), "Umi speed " + sizes[i]);
            check(avi.getMaxSpeed().getModifiedValue() > sinni.getMaxSpeed().getModifiedValue(), "faster than Waves");
            near(175f, avi.getAcceleration().getModifiedValue(), "Umi acceleration");
            near(175f, avi.getDeceleration().getModifiedValue(), "Umi deceleration");
            near(175f, avi.getMaxTurnRate().getModifiedValue(), "Umi turn rate");
            near(250f, avi.getTurnAcceleration().getModifiedValue(), "Umi turn acceleration");
            near(1f, avi.getAllowZeroFluxAtAnyLevel().getModifiedValue(), "Umi zero-flux boost");
            new BushinNoUmiSkill.Level1().unapply(avi, sizes[i], id);
            new BushinNoUmiSkill.Elite().unapply(avi, sizes[i], id);
            near(100f, avi.getMaxSpeed().getModifiedValue(), "Umi speed cleanup");
            near(100f, avi.getTurnAcceleration().getModifiedValue(), "Umi turn cleanup");
            near(0f, avi.getAllowZeroFluxAtAnyLevel().getModifiedValue(), "Umi zero-flux cleanup");
        }
    }

    private static void testHoshi() {
        String id = BushinNoHoshiSkill.ID;
        MutableShipStatsAPI avi = with(HullSize.CRUISER, new BushinNoHoshiSkill.Level1(), id, new BushinNoHoshiSkill.Elite(), id);
        near(75f, avi.getArmorDamageTakenMult().getModifiedValue(), "Hoshi armor");
        near(75f, avi.getHullDamageTakenMult().getModifiedValue(), "Hoshi hull");
        near(75f, avi.getShieldDamageTakenMult().getModifiedValue(), "Hoshi shields");
        near(2f, avi.getSystemUsesBonus().computeEffective(0f), "Hoshi charges");
        near(150f, avi.getSystemRegenBonus().computeEffective(100f), "Hoshi regeneration");
        near(150f, avi.getSystemRangeBonus().computeEffective(100f), "Hoshi range");
        near(50f, avi.getSystemCooldownBonus().computeEffective(100f), "Hoshi cooldown");
        check(BushinNoHoshiSkill.DAMAGE_TAKEN_MULT < AdeptOfTheStarsSkill.DAMAGE_TAKEN_MULT
                && BushinNoHoshiSkill.COOLDOWN_MULT < AdeptOfTheStarsSkill.COOLDOWN_MULT
                && BushinNoHoshiSkill.BONUS_CHARGES > AdeptOfTheStarsSkill.BONUS_CHARGES
                && BushinNoHoshiSkill.REGEN_PERCENT > AdeptOfTheStarsSkill.REGEN_PERCENT
                && BushinNoHoshiSkill.RANGE_PERCENT > AdeptOfTheStarsSkill.RANGE_PERCENT, "stronger than Stars throughout");
        new BushinNoHoshiSkill.Level1().unapply(avi, HullSize.CRUISER, id);
        new BushinNoHoshiSkill.Elite().unapply(avi, HullSize.CRUISER, id);
        near(100f, avi.getShieldDamageTakenMult().getModifiedValue(), "Hoshi damage cleanup");
        near(100f, avi.getSystemCooldownBonus().computeEffective(100f), "Hoshi cooldown cleanup");
        near(0f, avi.getSystemUsesBonus().computeEffective(0f), "Hoshi charge cleanup");
    }

    private static void testTraining() {
        SinniOfficerSkillsRegression.Officer avi = new SinniOfficerSkillsRegression.Officer();
        avi.skills.put("gunnery_implants", 1f);
        FobIthacaContacts.trainAvi(avi.stats);
        check(avi.level == 8, "Avi is level 8");
        check(avi.skills.equals(Map.of("gunnery_implants", 1f, BushinNoHoshiSkill.ID, 2f, BushinNoUmiSkill.ID, 2f)),
                "both Bushin skills elite, vanilla skills kept");
    }

    private static void testDefinitions(Path root) throws Exception {
        String csv = Files.readString(root.resolve("data/characters/skills/skill_data.csv"));
        String[][] skills = {{BushinNoHoshiSkill.ID, "Star of Ares"}, {BushinNoUmiSkill.ID, "Sea of Ares"}};
        for (String[] skill : skills) {
            JSONObject json = new JSONObject(Files.readString(root.resolve("data/characters/skills/" + skill[0] + ".skill")));
            check(skill[0].equals(json.getString("id")), "skill ID");
            @SuppressWarnings("unchecked")
            Map<String, Class<?>> scripts = (Map<String, Class<?>>) Class.forName(
                    "com.fs.starfarer.loading.scripts.ScriptStore").getField("void").get(null);
            JSONArray groups = json.getJSONArray("effectGroups");
            for (int g = 0; g < groups.length(); g++) {
                String script = groups.getJSONObject(g).getJSONArray("effects").getJSONObject(0).getString("script");
                scripts.put(script, Class.forName(script));
            }
            SkillSpecAPI spec = (SkillSpecAPI) Class.forName("com.fs.starfarer.loading.SkillSpec")
                    .getConstructor(JSONObject.class).newInstance(json);
            check(spec.isElite() && spec.isPermanent() && spec.getEffectsAPI().size() == 2, "native skill load");
            for (SkillSpecAPI.SkillEffectSpecAPI effect : spec.getEffectsAPI()) {
                check(effect.getAsShipEffect() != null, "ship effect");
            }
            check(csv.lines().filter(line -> line.startsWith(skill[0] + "," + skill[1] + ",")
                    && line.contains("player_only, npc_only, no_ai_core")).count() == 1, "one row, never picked at random");
        }
    }

    public static void main(String[] args) throws Exception {
        Global.setSettings(SinniOfficerSkillsRegression.mock(SettingsAPI.class, (name, values) -> {
            if (name.equals("getColor")) return Color.CYAN;
            if (name.equals("getFloat")) return 1f;
            return null;
        }));
        testUmi();
        testHoshi();
        testTraining();
        testDefinitions(Path.of(args.length > 0 ? args[0] : "."));
        System.out.println("PASS: Avi is level 8 with elite Star of Ares and Sea of Ares.");
    }
}
