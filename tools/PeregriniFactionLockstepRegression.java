package chiefnavigator.quest;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.SettingsAPI;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.FactionAPI;
import com.fs.starfarer.api.campaign.InteractionDialogAPI;
import com.fs.starfarer.api.campaign.RepLevel;
import com.fs.starfarer.api.campaign.SectorAPI;
import com.fs.starfarer.api.campaign.TextPanelAPI;
import com.fs.starfarer.api.campaign.rules.MemKeys;
import com.fs.starfarer.api.characters.RelationshipAPI;
import com.fs.starfarer.api.impl.campaign.CoreReputationPlugin.CustomRepImpact;
import com.fs.starfarer.api.impl.campaign.CoreReputationPlugin.RepActionEnvelope;
import com.fs.starfarer.api.impl.campaign.CoreReputationPlugin.RepActions;
import com.fs.starfarer.api.impl.campaign.rulecmd.AdjustRep;
import com.fs.starfarer.api.util.Misc;
import com.fs.starfarer.campaign.rules.Memory;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Task Force Peregrini is a hidden faction kept in lockstep with the HEF: it copies every
 * HEF relationship (player included, both directions) and is allied with the HEF itself.
 */
public final class PeregriniFactionLockstepRegression {
    static final String HEF = "chief_navigator_hegemony_expedition";
    static final String TFP = "chief_navigator_task_force_peregrini";
    static final Map<String, Map<String, Float>> RELATIONS = new LinkedHashMap<>();
    static final Map<String, FactionAPI> FACTIONS = new LinkedHashMap<>();
    static final List<Float> reports = new ArrayList<>();
    static int failures;

    static FactionAPI faction(String id) {
        RELATIONS.put(id, new HashMap<>());
        RelationshipAPI relationship = HefBattleEventRegression.mock(RelationshipAPI.class, (n, a) -> switch (n) {
            case "getRel" -> rel(id, "player");
            case "getLevel" -> RepLevel.getLevelFor(rel(id, "player"));
            case "getTarget" -> new RelationshipAPI.RelationshipTarget(RelationshipAPI.RelationshipTargetType.PLAYER);
            case "adjustRelationship" -> {
                RELATIONS.get(id).merge("player", (Float) a[0], Float::sum);
                RELATIONS.get("player").put(id, rel(id, "player"));
                yield true;
            }
            case "ensureAtWorst" -> throw new AssertionError("raised minimum reached the real relationship");
            default -> null;
        });
        FactionAPI f = (FactionAPI) Proxy.newProxyInstance(FactionAPI.class.getClassLoader(),
                new Class<?>[] {FactionAPI.class}, (p, m, a) -> {
                    switch (m.getName()) {
                        case "getId": return id;
                        case "getDisplayName": case "getDisplayNameWithArticle": return id;
                        case "getRelationshipLevel": return RepLevel.getLevelFor(rel(id, (String) a[0]));
                        case "getRelToPlayer": return relationship;
                        case "getRelationship":
                            return RELATIONS.get(id).getOrDefault((String) a[0], 0f);
                        case "setRelationship":
                            RELATIONS.get(id).put((String) a[0], (Float) a[1]);
                            return null;
                        case "adjustRelationship":
                            RELATIONS.get(id).merge((String) a[0], (Float) a[1], Float::sum);
                            return null;
                        case "hashCode": return id.hashCode();
                        case "equals": return p == a[0];
                        default: return null;
                    }
                });
        FACTIONS.put(id, f);
        return f;
    }

    static void check(String what, boolean ok) {
        System.out.println((ok ? "  ok   " : "  FAIL ") + what);
        if (!ok) failures++;
    }

    static float rel(String a, String b) {
        return RELATIONS.get(a).getOrDefault(b, 0f);
    }

    static void patrolWarning() throws Exception {
        Global.setSettings(HefBattleEventRegression.mock(SettingsAPI.class, (n, a) ->
                n.equals("getColor") ? java.awt.Color.WHITE : null));
        var rules = DialoguePortraitCoverageRegression.readRules(Files.readString(Path.of("data/campaign/rules.csv")));
        var listener = new HegemonyExpeditionFaction();
        List<String> lines = new ArrayList<>();
        TextPanelAPI panel = HefBattleEventRegression.mock(TextPanelAPI.class, (n, a) -> {
            if (n.equals("addParagraph")) lines.add((String) a[0]);
            return null;
        });
        for (String faction : List.of("hegemony", HEF)) {
            CampaignFleetAPI fleet = HefBattleEventRegression.mock(CampaignFleetAPI.class, (n, a) ->
                    n.equals("getFaction") ? FACTIONS.get(faction) : null);
            InteractionDialogAPI dialog = HefBattleEventRegression.mock(InteractionDialogAPI.class, (n, a) -> switch (n) {
                case "getInteractionTarget" -> fleet;
                case "getTextPanel" -> panel;
                default -> null;
            });
            RELATIONS.get(HEF).put("player", -0.15f);
            RELATIONS.get("player").put(HEF, -0.15f);
            listener.reportShownInteractionDialog(dialog);
            if (!HEF.equals(faction)) {
                check("Core Hegemony encounter leaves the expedition hidden", lines.isEmpty());
                continue;
            }
            check("one standing line on contact", lines.size() == 1 && lines.get(0).contains(HEF)
                    && lines.get(0).contains("-15/100 (suspicious)"));
            Memory memory = new Memory();
            memory.set("$id", HEF);
            for (String reply : List.of("Acknowledge", "Refuse")) {
                String id = "chiefNavigatorHefHail" + reply;
                String script = rules.get(id).get(3);
                lines.clear();
                for (String line : script.lines().toList()) {
                    if (line.startsWith("AdjustRep ")) new AdjustRep().execute(id, dialog,
                            Misc.tokenize(line.substring("AdjustRep ".length())), Map.of(MemKeys.FACTION, memory));
                }
                int expected = reply.equals("Acknowledge") ? -16 : -18;
                check(reply + " applies and reports a single HEF loss", lines.size() == 1
                        && lines.get(0).contains(HEF) && lines.get(0).contains(expected + "/100")
                        && RepLevel.getRepInt(rel(HEF, "player")) == expected && rel("hegemony", "player") == 0f);
            }
        }
    }

    public static void main(String[] args) throws Exception {
        faction("player");
        faction(HEF);
        faction(TFP);
        faction("hegemony");
        faction("pirates");
        Memory state = new Memory();
        Global.setSector((SectorAPI) Proxy.newProxyInstance(SectorAPI.class.getClassLoader(),
                new Class<?>[] {SectorAPI.class}, (p, m, a) -> {
                    if (m.getName().equals("getMemoryWithoutUpdate")) return state;
                    if (m.getName().equals("adjustPlayerReputation")) {
                        String id = (String) a[1];
                        var pick = new TreadmillCampaignPlugin().pickReputationActionResponsePlugin(a[0], id);
                        return pick.plugin.handlePlayerReputationAction(a[0], id);
                    }
                    if (m.getName().equals("reportPlayerReputationChange")) reports.add((Float) a[1]);
                    if (m.getName().equals("getFaction")) return FACTIONS.get((String) a[0]);
                    if (m.getName().equals("getAllFactions")) {
                        List<FactionAPI> all = new ArrayList<>(FACTIONS.values());
                        return all;
                    }
                    return null;
                }));

        RELATIONS.get(HEF).put("player", -0.6f);
        RELATIONS.get(HEF).put("hegemony", 0.2f);
        RELATIONS.get(HEF).put("pirates", -1f);
        RELATIONS.get(TFP).put("player", 0.5f); // stale value from before the sync
        PeregriniFleets.syncFactionRelations();
        check("player relation copied from the HEF", rel(TFP, "player") == -0.6f);
        check("player side sees the same value", rel("player", TFP) == -0.6f);
        check("other factions copied", rel(TFP, "hegemony") == 0.2f && rel(TFP, "pirates") == -1f);
        check("allied with the HEF both ways", rel(TFP, HEF) == 1f && rel(HEF, TFP) == 1f);
        check("no self relationship written", !RELATIONS.get(TFP).containsKey(TFP));
        check("HEF's own player relation untouched", rel(HEF, "player") == -0.6f);

        FactionAPI hef = FACTIONS.get(HEF);
        RELATIONS.get(TFP).put("player", 0f);
        PeregriniFleets.onPeregriniReputationChange(0.6f);
        check("a Peregrinus gain cannot lift either faction", rel(TFP, "player") == -0.6f && rel(HEF, "player") == -0.6f);
        hef.setRelationship("player", -0.78f);
        PeregriniFleets.syncFactionRelations();
        hef.setRelationship("player", -0.6f);
        PeregriniFleets.syncFactionRelations();
        check("even a gain within hostile ranks is reversed", rel(TFP, "player") == -0.78f && rel("player", TFP) == -0.78f);
        RELATIONS.get(TFP).put("player", -0.9f);
        PeregriniFleets.syncFactionRelations();
        check("direct Peregrinus losses stick too", rel(HEF, "player") == -0.9f && rel(TFP, "player") == -0.9f);

        TreadmillCampaignPlugin picker = new TreadmillCampaignPlugin();
        check("Core Hegemony stays on vanilla reputation",
                picker.pickReputationActionResponsePlugin(RepActions.COMBAT_HELP_MAJOR, "hegemony") == null);
        for (String id : List.of(HEF, TFP)) {
            var plugin = picker.pickReputationActionResponsePlugin(RepActions.COMBAT_HELP_MAJOR, id).plugin;
            reports.clear();
            check(id + " cannot be raised to Suspicious",
                    plugin.handlePlayerReputationAction(RepActions.MAKE_SUSPICOUS_AT_WORST, id).delta == 0f);
            RELATIONS.get(id).put("player", 0f);
            check(id + " refuses vanilla combat help",
                    plugin.handlePlayerReputationAction(RepActions.COMBAT_HELP_MAJOR, id).delta == 0f);
            CustomRepImpact impact = new CustomRepImpact();
            impact.delta = -0.12f;
            var action = new RepActionEnvelope(RepActions.CUSTOM, impact, null, true, false);
            check(id + " reports losses", plugin.handlePlayerReputationAction(action, id).delta == -0.12f);
            impact.delta = 0.04f;
            check(id + " no partial recovery or gain report",
                    plugin.handlePlayerReputationAction(action, id).delta == 0f
                    && rel(id, "player") == -0.12f && reports.equals(List.of(-0.12f)));
        }

        patrolWarning();
        for (String id : List.of(HEF, TFP)) {
            RELATIONS.get(HEF).put("player", 0f);
            RELATIONS.get(TFP).put("player", 0f);
            reports.clear();
            var combat = new RepActionEnvelope(RepActions.COMBAT_NORMAL_TOFF, null, null, false, false);
            var plugin = picker.pickReputationActionResponsePlugin(combat, id).plugin;
            check(id + " attacking with transponder off applies -100 immediately",
                    plugin.handlePlayerReputationAction(combat, id).delta == -1f
                    && rel(HEF, "player") == -1f && rel(TFP, "player") == -1f
                    && rel("hegemony", "player") == 0f);
            check(id + " repeats add no further penalty",
                    plugin.handlePlayerReputationAction(RepActions.COMBAT_NORMAL, id).delta == 0f
                    && reports.equals(List.of(-1f)));
        }
        System.out.println(failures == 0 ? "PASS PeregriniFactionLockstepRegression"
                : "FAIL PeregriniFactionLockstepRegression (" + failures + ")");
        if (failures != 0) System.exit(1);
    }
}
