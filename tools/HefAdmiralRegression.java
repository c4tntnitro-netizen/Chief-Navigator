package chiefnavigator.quest;

import chiefnavigator.skills.VossSkills;
import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.SettingsAPI;
import com.fs.starfarer.api.characters.*;
import com.fs.starfarer.api.combat.*;
import com.fs.starfarer.api.combat.ShipAPI.HullSize;
import com.fs.starfarer.api.fleet.FleetMemberAPI;
import com.fs.starfarer.api.impl.campaign.ids.Tags;
import com.fs.starfarer.api.util.Misc;
import java.nio.file.*;
import java.util.*;
import org.json.JSONObject;
import static chiefnavigator.quest.HefBattleEventRegression.mock;

/** Load the actual skill definitions, exercise their stat changes and check recovery on cloned variants. */
public final class HefAdmiralRegression {
    static int count;
    static void check(boolean ok, String msg) {
        count++;
        if (!ok) throw new AssertionError(msg);
    }
    static void near(float actual, float expected) {
        check(Math.abs(actual - expected) < .001f, "expected " + expected + " saw " + actual);
    }

    @SuppressWarnings("unchecked")
    static ShipSkillEffect load(String id) throws Exception {
        Path dir = Path.of("data/characters/skills");
        JSONObject json = new JSONObject(Files.readString(dir.resolve(id + ".skill")));
        check(id.equals(json.getString("id")), "matching skill ID");
        String script = json.getJSONArray("effectGroups").getJSONObject(0).getJSONArray("effects")
                .getJSONObject(0).getString("script");
        Map<String,Class<?>> scripts = (Map<String,Class<?>>) Class.forName(
                "com.fs.starfarer.loading.scripts.ScriptStore").getField("void").get(null);
        scripts.put(script, Class.forName(script));
        SkillSpecAPI spec = (SkillSpecAPI) Class.forName("com.fs.starfarer.loading.SkillSpec")
                .getConstructor(JSONObject.class).newInstance(json);
        check(spec.isPermanent() && spec.getEffectsAPI().size()==1, "native skill spec " + id);
        if (id.equals(VossSkills.POSEIDON)) {
            check(spec.getScope()==LevelBasedEffect.ScopeDescription.PILOTED_SHIP
                    && spec.getEffectsAPI().get(0).getType()==SkillEffectType.SHIP,
                    "Star of Poseidon affects only the ship Voss captains");
        }
        check(Files.readString(dir.resolve("skill_data.csv")).lines().filter(s -> s.startsWith(id+",")
                && s.contains("player_only, npc_only, no_ai_core")).count()==1, "one exclusive definition");
        return spec.getEffectsAPI().get(0).getAsShipEffect();
    }

    static ShipVariantAPI fit(Set<String> tags, Set<String> smods) {
        return mock(ShipVariantAPI.class, (name,a) -> {
            switch (name) {
                case "addPermaMod": if (a.length==2 && Boolean.TRUE.equals(a[1])) smods.add((String)a[0]); break;
                case "addTag": tags.add((String)a[0]); break;
                case "removeTag": tags.remove(a[0]); break;
                case "hasTag": return tags.contains(a[0]);
                case "clone": return fit(new HashSet<>(tags), new LinkedHashSet<>(smods));
                case "getSMods": return smods;
                case "getTags": return tags;
            }
            return null;
        });
    }

    public static void main(String[] args) throws Exception {
        Global.setSettings(mock(SettingsAPI.class, (n,a) -> switch(n) {
            case "getColor" -> java.awt.Color.CYAN;
            case "getFloat" -> 1f;
            default -> null;
        }));
        Map<String,Float> skills = new HashMap<>();
        MutableCharacterStatsAPI officer = mock(MutableCharacterStatsAPI.class, (n,a) -> {
            if (n.equals("setSkillLevel")) skills.put((String)a[0], (Float)a[1]);
            if (n.equals("getSkillLevel")) return skills.getOrDefault(a[0],0f);
            return null;
        });
        VossSkills.train(officer);
        check(skills.keySet().equals(Set.of(VossSkills.SALVO, VossSkills.LINE,
                VossSkills.POSEIDON, VossSkills.SCREEN)), "four skills");
        skills.remove(VossSkills.POSEIDON); // Voss in an older campaign
        skills.put(VossSkills.LINE, 2f);
        VossSkills.train(officer);
        check(skills.get(VossSkills.POSEIDON)==1f && skills.get(VossSkills.LINE)==2f,
                "add the medal to an existing officer without resetting his other skills");
        Map<String,MutableStat> values = new HashMap<>();
        StatBonus ammo = new StatBonus();
        MutableShipStatsAPI stats = mock(MutableShipStatsAPI.class, (n,a) -> {
            if (n.equals("getMissileAmmoBonus")) return ammo;
            return values.computeIfAbsent(n,k -> new MutableStat(100f));
        });
        for (String id : skills.keySet()) {
            ShipSkillEffect e = load(id);
            check(e!=null && e.getEffectDescription(1)!=null, "loaded effect");
            for (HullSize size : List.of(HullSize.FRIGATE,HullSize.DESTROYER,HullSize.CRUISER,HullSize.CAPITAL_SHIP)) {
                e.apply(stats,size,id,1);
                e.apply(stats,size,id,1);
                switch (id) {
                    case VossSkills.SALVO -> {
                        near(stats.getMissileAmmoBonus().computeEffective(100),150);
                        near(stats.getMissileRoFMult().getModifiedValue(),125);
                        near(stats.getFighterRefitTimeMult().getModifiedValue(),65);
                    }
                    case VossSkills.LINE -> {
                        near(stats.getBallisticWeaponDamageMult().getModifiedValue(),115);
                        near(stats.getHullDamageTakenMult().getModifiedValue(),80);
                        near(stats.getArmorDamageTakenMult().getModifiedValue(),75);
                        near(stats.getCombatWeaponRepairTimeMult().getModifiedValue(),60);
                        near(stats.getCombatEngineRepairTimeMult().getModifiedValue(),60);
                    }
                    case VossSkills.POSEIDON -> {
                        near(stats.getShieldDamageTakenMult().getModifiedValue(),50);
                        near(stats.getArmorDamageTakenMult().getModifiedValue(),50);
                        near(stats.getHullDamageTakenMult().getModifiedValue(),50);
                    }
                    case VossSkills.SCREEN -> {
                        boolean small = size==HullSize.FRIGATE || size==HullSize.DESTROYER;
                        near(stats.getMaxSpeed().getModifiedValue(),small ? 115 : 100);
                        near(stats.getDamageToFighters().getModifiedValue(),small ? 130 : 100);
                        near(stats.getDamageToMissiles().getModifiedValue(),small ? 130 : 100);
                    }
                }
                e.unapply(stats,size,id);
                near(ammo.computeEffective(100),100);
                for (MutableStat s : values.values()) near(s.getModifiedValue(),100);
            }
        }

        ShipSkillEffect line = load(VossSkills.LINE);
        ShipSkillEffect medal = load(VossSkills.POSEIDON);
        line.apply(stats,HullSize.CAPITAL_SHIP,VossSkills.LINE,1);
        medal.apply(stats,HullSize.CAPITAL_SHIP,VossSkills.POSEIDON,1);
        near(stats.getShieldDamageTakenMult().getModifiedValue(),50);
        near(stats.getArmorDamageTakenMult().getModifiedValue(),37.5f);
        near(stats.getHullDamageTakenMult().getModifiedValue(),40);
        medal.unapply(stats,HullSize.CAPITAL_SHIP,VossSkills.POSEIDON);
        near(stats.getShieldDamageTakenMult().getModifiedValue(),100);
        near(stats.getArmorDamageTakenMult().getModifiedValue(),75);
        near(stats.getHullDamageTakenMult().getModifiedValue(),80);
        line.unapply(stats,HullSize.CAPITAL_SHIP,VossSkills.LINE);

        Set<String> smods = new LinkedHashSet<>();
        ShipVariantAPI stock=fit(new HashSet<>(),smods);
        OdysseyStrandedFleetsScript.addLegionSMods(stock);
        OdysseyStrandedFleetsScript.addLegionSMods(stock);
        check(smods.size()==8 && smods.containsAll(List.of("heavyarmor","armoredweapons","expanded_deck_crew")), "eight S-mods");
        var saved = new com.fs.starfarer.campaign.rules.Memory();
        var original = new LinkedHashSet<>(List.of("heavyarmor", "armoredweapons", "expanded_deck_crew"));
        ShipVariantAPI[] older = {fit(new HashSet<>(), original)};
        ShipHullSpecAPI xiv = mock(ShipHullSpecAPI.class,(n,a)->n.equals("getHullId") ? "legion_xiv" : null);
        PersonAPI voss = mock(PersonAPI.class,(n,a)->null);
        PersonAPI[] captain = {null};
        FleetMemberAPI legion = mock(FleetMemberAPI.class,(n,a)->{
            if (n.equals("getHullSpec")) return xiv;
            if (n.equals("getVariant")) return older[0];
            if (n.equals("setVariant")) older[0]=(ShipVariantAPI)a[0];
            if (n.equals("setCaptain")) captain[0]=(PersonAPI)a[0];
            return null;
        });
        var fleet = mock(com.fs.starfarer.api.campaign.CampaignFleetAPI.class,(n,a)->switch(n) {
            case "getFlagship" -> legion;
            case "getMemoryWithoutUpdate" -> saved;
            default -> null;
        });
        OdysseyStrandedFleetsScript.refitVoss(fleet,voss);
        var upgraded=older[0];
        OdysseyStrandedFleetsScript.refitVoss(fleet,voss);
        check(older[0]==upgraded && captain[0]==voss && upgraded.getSMods().equals(smods)
                && original.size()==3 && upgraded.hasTag(Tags.TAG_NO_AUTOFIT),"migrate one saved Legion without modifying stock");
        ShipVariantAPI[] current = {stock};
        ShipHullSpecAPI hull=mock(ShipHullSpecAPI.class,(n,a)->n.equals("getHints") ? EnumSet.noneOf(ShipHullSpecAPI.ShipTypeHints.class) : null);
        FleetMemberAPI eagle=mock(FleetMemberAPI.class,(n,a)->{
            if(n.equals("getVariant")) return current[0];
            if(n.equals("setVariant")) current[0]=(ShipVariantAPI)a[0];
            if(n.equals("getHullSpec")) return hull;
            return null;
        });
        HefAviFleet.recovery(eagle,false);
        check(Misc.isUnboardable(eagle) && !stock.hasTag(Tags.VARIANT_UNBOARDABLE), "early Eagle blocked, stock unchanged");
        HefAviFleet.recovery(eagle,true);
        check(!Misc.isUnboardable(eagle) && current[0].hasTag(Tags.VARIANT_ALWAYS_RECOVERABLE)
                && !stock.hasTag(Tags.VARIANT_ALWAYS_RECOVERABLE), "Voss battle unlocks recovery");
        System.out.println("PASS HefAdmiralRegression ("+count+" checks)");
    }
}
