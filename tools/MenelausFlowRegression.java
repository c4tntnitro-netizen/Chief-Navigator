package chiefnavigator.quest;

import chiefnavigator.weapons.IthacaResearchUpgrades;
import com.fs.starfarer.api.FactoryAPI;
import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.SettingsAPI;
import com.fs.starfarer.api.campaign.*;
import com.fs.starfarer.api.campaign.comm.IntelInfoPlugin;
import com.fs.starfarer.api.campaign.comm.IntelManagerAPI;
import com.fs.starfarer.api.campaign.econ.MarketAPI;
import com.fs.starfarer.api.campaign.rules.*;
import com.fs.starfarer.api.characters.FullName;
import com.fs.starfarer.api.characters.ImportantPeopleAPI;
import com.fs.starfarer.api.characters.PersonAPI;
import com.fs.starfarer.api.fleet.FleetMemberAPI;
import com.fs.starfarer.api.fleet.FleetMemberStatusAPI;
import com.fs.starfarer.api.fleet.RepairTrackerAPI;
import com.fs.starfarer.api.impl.campaign.rulecmd.FireAll;
import com.fs.starfarer.api.impl.campaign.rulecmd.FireBest;
import com.fs.starfarer.api.impl.campaign.rulecmd.SetTextHighlightColors;
import com.fs.starfarer.api.impl.campaign.rulecmd.SetTextHighlights;
import com.fs.starfarer.api.impl.campaign.rulecmd.PlaySound;
import com.fs.starfarer.api.util.Misc;
import com.fs.starfarer.campaign.rules.Memory;
import com.fs.starfarer.campaign.CampaignEngine;
import com.fs.starfarer.campaign.CampaignClock;
import data.campaign.rulecmd.ChiefNavigatorMenelausCMD;
import data.campaign.rulecmd.ChiefNavigatorPeopleCMD;
import java.awt.Color;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import org.json.JSONArray;
import org.json.JSONObject;
import org.lwjgl.util.vector.Vector2f;
import sun.misc.Unsafe;

/**
 * Parsed authored rules executed by vanilla FireAll/FireBest, native expressions
 * and native expiring memory. Only campaign/UI repositories are mocked. Engine
 * internals and reflection are confined to this external headless test harness.
 * Run in a separate JVM with -Xverify:none for the game's obfuscated engine
 * fields and -Dlog4j.defaultInitOverride=true to disable its file-log bootstrap.
 * Neither setting belongs in the game's launch options or production code.
 * Run this test in its own JVM with -Xverify:none: Starsector's internal engine
 * jar intentionally contains obfuscated identifiers rejected by stock verification.
 */
public final class MenelausFlowRegression {
    private static final String INTRO = "$chief_navigator_menelaus_intro_shown_v2";
    private static final String REPORTED = "$chief_navigator_menelaus_labor_";
    private static final String MIGRATION = "$chief_navigator_menelaus_labor_reports_migrated_v1";
    private static final String UPGRADE = "chief_navigator_fob_ithaca_upgrades";
    private static final String LABORS = "chief_navigator_ithaca_menelaus_labors";
    private static final String DIRECTORY = "chief_navigator_ithaca_directory_back";
    private static final String MOTHERSHIPS_REPORT_PAGE2 =
            "chief_navigator_auto_page_chief_navigator_fob_ithaca_motherships_report_2";
    private static final List<Row> ROWS = new ArrayList<>();
    private static int pagesVisited;

    interface Call { Object invoke(String name, Object[] args); }

    static <T> T mock(Class<T> type, Call call) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type},
                (proxy, method, args) -> {
                    if (method.getName().equals("hashCode")) return System.identityHashCode(proxy);
                    if (method.getName().equals("equals")) return proxy == args[0];
                    Object value = call.invoke(method.getName(), args);
                    if (value != null) return value;
                    Class<?> result = method.getReturnType();
                    if (result == boolean.class) return false;
                    if (result == int.class) return 0;
                    if (result == float.class) return 0f;
                    if (result == long.class) return 0L;
                    if (result == double.class) return 0d;
                    return null;
                }));
    }

    static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    private static String field(Class<?> type, String name) throws Exception {
        Field f = type.getDeclaredField(name);
        f.setAccessible(true);
        return (String) f.get(null);
    }

    /** Native expression's static package inventory needs a headless settings document. */
    // Some game builds give this class a Java keyword as its obfuscated name.
    // Resolve it from the native rule's condition list in the test JVM only.
    static ExpressionAPI expression(String line) {
        try {
            var list = (java.lang.reflect.ParameterizedType) com.fs.starfarer.campaign.rules.ooOO.class
                    .getMethod("getConditions").getGenericReturnType();
            Class<?> type = (Class<?>) list.getActualTypeArguments()[0];
            return (ExpressionAPI) type.getConstructor(String.class).newInstance(line);
        } catch (ReflectiveOperationException ex) {
            throw new AssertionError(line, ex);
        }
    }

    static boolean matchesCondition(String line, String id, InteractionDialogAPI dialog,
                                    Map<String, MemoryAPI> memory) {
        ExpressionAPI condition = expression(line);
        try {
            return (boolean) condition.getClass()
                    .getMethod("isTrueFor", String.class, InteractionDialogAPI.class, Map.class)
                    .invoke(condition, id, dialog, memory);
        } catch (ReflectiveOperationException ex) {
            throw new AssertionError(line, ex);
        }
    }

    static void initializeExpressions() throws Exception {
        JSONObject settings = new JSONObject().put("ruleCommandPackages", new JSONArray()
                .put("com.fs.starfarer.api.impl.campaign.rulecmd").put("data.campaign.rulecmd"));
        Class<?> nativeSettings = Class.forName("com.fs.starfarer.settings.StarfarerSettings");
        for (Field f : nativeSettings.getDeclaredFields()) {
            if (f.getType() == JSONObject.class && Modifier.isStatic(f.getModifiers())) {
                f.setAccessible(true);
                f.set(null, settings);
            }
        }
        // A native memory tick reads only the engine pause bit and clock. Avoid
        // constructing the whole graphics/economy/game engine in this process.
        Field unsafeField = Unsafe.class.getDeclaredField("theUnsafe");
        unsafeField.setAccessible(true);
        Unsafe unsafe = (Unsafe) unsafeField.get(null);
        CampaignEngine engine = (CampaignEngine) unsafe.allocateInstance(CampaignEngine.class);
        Field clock = CampaignEngine.class.getDeclaredField("clock");
        clock.setAccessible(true);
        clock.set(engine, new CampaignClock());
        Field engineInstance = CampaignEngine.class.getDeclaredField("instance");
        engineInstance.setAccessible(true);
        engineInstance.set(null, engine);
        // Crucially, zero is an immediate-expiry interval, not a persistent flag.
        Memory proof = new Memory();
        Map<String, MemoryAPI> scope = Map.of(MemKeys.LOCAL, proof, MemKeys.GLOBAL, proof);
        expression("$global.expiring = true 0").execute("expiry_proof", null, scope);
        check(proof.getBoolean("$expiring"), "Native assignment must initially exist");
        proof.advance(0.1f);
        check(!proof.contains("$expiring"), "Native trailing zero must expire after unpause");
        expression("$global.durable = true").execute("durability_proof", null, scope);
        proof.advance(100f);
        check(proof.getBoolean("$durable"), "Native omitted duration must be durable");
    }

    private static final class Row {
        final String id, trigger, conditions, script, text;
        final List<Option> options = new ArrayList<>();
        Row(List<String> cells) {
            id = cells.get(0); trigger = cells.get(1); conditions = cells.get(2);
            script = cells.get(3); text = cells.get(4);
            for (String line : cells.get(5).split("\\R")) {
                if (line.isBlank()) continue;
                String[] pieces = line.split(":", 3);
                check(pieces.length == 3, "Malformed authored option in " + id);
                Option option = new Option();
                option.order = Float.parseFloat(pieces[0]);
                option.id = pieces[1]; option.text = pieces[2];
                options.add(option);
            }
        }

        boolean matches(Fixture f, Map<String, MemoryAPI> memory) {
            for (String line : conditions.split("\\R")) {
                if (line.isBlank()) continue;
                line = line.replaceAll("\\s+score:[0-9]+$", "");
                boolean negated = line.startsWith("!ChiefNavigatorMenelausCMD ");
                String commandLine = negated ? line.substring(1) : line;
                if (commandLine.startsWith("ChiefNavigatorMenelausCMD ")) {
                    boolean result = new ChiefNavigatorMenelausCMD().execute(id, null,
                            Misc.tokenize(commandLine.substring("ChiefNavigatorMenelausCMD ".length())), memory);
                    if (result == negated) {
                        return false;
                    }
                } else if (commandLine.equals("ChiefNavigatorIthacaIsaCMD")) {
                    if (!new data.campaign.rulecmd.ChiefNavigatorIthacaIsaCMD().execute(
                            id, f.dialog, List.of(), memory)) return false;
                } else {
                    check(line.startsWith("$") || line.startsWith("!$"),
                            "Unrecognized condition in tested authored graph: " + id + ": " + line);
                    if (!matchesCondition(line, id, f.dialog, memory)) return false;
                }
            }
            return true;
        }

        RuleAPI nativeRule(Fixture f) {
            return mock(RuleAPI.class, (name, args) -> {
                if (name.equals("getId")) return id;
                if (name.equals("getTrigger")) return trigger;
                if (name.equals("getOptions")) return options;
                if (name.equals("pickText")) { f.applied.add(id); pagesVisited++; return text; }
                if (name.equals("getText")) return List.of(text);
                if (name.equals("getScriptCopy")) return List.of();
                if (name.equals("runScript")) {
                    @SuppressWarnings("unchecked")
                    Map<String, MemoryAPI> memory = (Map<String, MemoryAPI>) args[1];
                    f.runScript(this, memory);
                }
                return null;
            });
        }
    }

    static void readRules() throws Exception {
        String csv = Files.readString(Path.of("data/campaign/rules.csv"), StandardCharsets.UTF_8);
        List<String> row = new ArrayList<>();
        StringBuilder cell = new StringBuilder();
        boolean quoted = false;
        for (int i = 0; i < csv.length(); i++) {
            char c = csv.charAt(i);
            if (c == '"') {
                if (quoted && i + 1 < csv.length() && csv.charAt(i + 1) == '"') { cell.append(c); i++; }
                else quoted = !quoted;
            } else if (!quoted && (c == ',' || c == '\n' || c == '\r')) {
                row.add(cell.toString()); cell.setLength(0);
                if (c != ',') {
                    if (!row.get(0).isBlank() && !row.get(0).equals("id")) ROWS.add(new Row(row));
                    row.clear();
                    if (c == '\r' && i + 1 < csv.length() && csv.charAt(i + 1) == '\n') i++;
                }
            } else cell.append(c);
        }
        check(!quoted && row.isEmpty(), "Authored rules must end with balanced CSV fields");
    }

    static final class Fixture {
        final Memory global = new Memory(), local = new Memory(), entity = new Memory();
        final Map<String, MemoryAPI> scope = new LinkedHashMap<>();
        final Map<String, Memory> castMemory = new LinkedHashMap<>();
        final Map<String, PersonAPI> castPeople = new LinkedHashMap<>();
        final List<ImportantPeopleAPI.PersonDataAPI> registeredPeople = new ArrayList<>();
        final Map<String, String> options = new LinkedHashMap<>();
        final Map<String, String> tooltips = new HashMap<>();
        final Set<String> disabledOptions = new HashSet<>();
        final List<String> applied = new ArrayList<>(), history = new ArrayList<>();
        final List<IntelInfoPlugin> intel = new ArrayList<>();
        int dismissals, directoryOpens;
        int availableComponents;
        int availableMask = -1;
        int componentRemovals;
        float hegemonyRelationship;
        String playerPronoun = "he";
        final List<FleetMemberAPI> playerMembers = new ArrayList<>();
        String[] textHighlights = new String[0];
        Color[] textHighlightColors = new Color[0];
        InteractionDialogPlugin plugin;
        PersonAPI active;
        MarketAPI attached;
        final PersonAPI person = mock(PersonAPI.class, (name, args) -> {
            if (name.equals("getId")) return MenelausTrial.PERSON_ID;
            if (name.equals("getName")) return new FullName("Menelaus", "", FullName.Gender.ANY);
            if (name.equals("getMemoryWithoutUpdate")) return local;
            return null;
        });
        final PersonAPI player = castPerson("player", "Avery", "Kestrel");
        final PersonAPI sinni = castPerson(SinniContact.PERSON_ID, "Sinni", "");
        final PersonAPI aias = castPerson(FobIthacaContacts.SPARTAN_CAPTAIN_PERSON_ID, "Aias", "Kleon");
        final PersonAPI voss = castPerson(OdysseyStrandedFleetsScript.VOSS_PERSON_ID, "Oren", "Voss");

        private PersonAPI castPerson(String id, String first, String last) {
            Memory memory = new Memory();
            castMemory.put(id, memory);
            PersonAPI result = mock(PersonAPI.class, (name, args) -> {
                if (name.equals("getStats")) return mock(com.fs.starfarer.api.characters.MutableCharacterStatsAPI.class,
                        (method, values) -> method.equals("getSkillLevel") ? 0f : null);
                if (name.equals("getId")) return id;
                if (name.equals("getName")) return new FullName(first, last, FullName.Gender.ANY);
                if (name.equals("getNameString")) return last.isEmpty() ? first : first + " " + last;
                if (name.equals("getHeOrShe")) return id.equals("player") ? playerPronoun : "he";
                if (name.equals("getMemoryWithoutUpdate")) return memory;
                if (name.equals("getPortraitSprite")) return "graphics/portraits/regression_" + id + ".png";
                return null;
            });
            castPeople.put(id, result);
            return result;
        }
        final SectorEntityToken station = mock(SectorEntityToken.class, (name, args) -> {
            if (name.equals("getLocation")) return new Vector2f();
            if (name.equals("getId")) return "chief_navigator_fob_ithaca";
            if (name.equals("getCustomEntityType")) return "chief_navigator_fob_ithaca_campaign";
            if (name.equals("getMemoryWithoutUpdate")) return entity;
            if (name.equals("getActivePerson")) return active;
            if (name.equals("setActivePerson")) active = (PersonAPI) args[0];
            if (name.equals("getMarket")) return attached;
            if (name.equals("setMarket")) attached = (MarketAPI) args[0];
            return null;
        });
        final OptionPanelAPI optionPanel = mock(OptionPanelAPI.class, (name, args) -> {
            if (name.equals("clearOptions")) {
                options.clear();
                tooltips.clear();
                disabledOptions.clear();
            }
            if (name.equals("setEnabled")) {
                if ((boolean) args[1]) disabledOptions.remove(args[0]);
                else disabledOptions.add((String) args[0]);
            }
            if (name.equals("setTooltip")) tooltips.put((String) args[0], (String) args[1]);
            if (name.equals("addOption")) {
                String prior = options.put((String) args[1], (String) args[0]);
                check(prior == null, "Overlapping rules added duplicate option: " + args[1]);
            }
            return null;
        });
        final TextPanelAPI textPanel = mock(TextPanelAPI.class, (name, args) -> {
            if (name.equals("clear")) throw new AssertionError("Conversation must retain history");
            if (name.equals("addParagraph") || name.equals("addPara")) {
                history.add((String) args[0]);
                textHighlights = new String[0];
                textHighlightColors = new Color[0];
            }
            if (name.equals("highlightInLastPara")) {
                textHighlights = ((String[]) args[args.length - 1]).clone();
            }
            if (name.equals("setHighlightColorsInLastPara")) {
                textHighlightColors = ((Color[]) args[0]).clone();
            }
            return null;
        });
        Object displayed;
        final VisualPanelAPI visual = mock(VisualPanelAPI.class, (name, args) -> {
            if (name.equals("showPersonInfo") || name.equals("showFleetMemberInfo")) displayed = args[0];
            return null;
        });
        final CommDirectoryAPI directory = mock(CommDirectoryAPI.class, (name, args) -> null);
        final MarketAPI carrier = mock(MarketAPI.class, (name, args) -> name.equals("getCommDirectory") ? directory : null);
        final InteractionDialogAPI dialog = mock(InteractionDialogAPI.class, (name, args) -> {
            if (name.equals("getInteractionTarget")) return station;
            if (name.equals("getOptionPanel")) return optionPanel;
            if (name.equals("getTextPanel")) return textPanel;
            if (name.equals("getVisualPanel")) return visual;
            if (name.equals("getPlugin")) return plugin;
            if (name.equals("setPlugin")) plugin = (InteractionDialogPlugin) args[0];
            if (name.equals("showCommDirectoryDialog")) directoryOpens++;
            if (name.equals("dismiss")) dismissals++;
            if (name.equals("addOptionSelectedText")) history.add(options.get(args[0]));
            return null;
        });

        Fixture() throws Exception {
            global.set(MIGRATION, true);
            global.set("$chief_navigator_menelaus_created_v1", true);
            global.set("$chief_navigator_ithaca_spartan_captain_created_v1", true);
            global.set(field(IthacaResearchUpgrades.class, "CONSUMABLE_MIGRATION_KEY"), true);
            local.set(FobIthacaContacts.MENELAUS_MARKER, true);
            local.set("$chief_navigator_ithaca_contact_resident", true);
            entity.set("$chief_navigator_fob_ithaca_owned_v1", true);
            castMemory.get(SinniContact.PERSON_ID).set("$chief_navigator_sinni_owned_v1", true);
            castMemory.get(FobIthacaContacts.SPARTAN_CAPTAIN_PERSON_ID)
                    .set(FobIthacaContacts.SPARTAN_CAPTAIN_MARKER, true);
            castMemory.get(OdysseyStrandedFleetsScript.VOSS_PERSON_ID)
                    .set("$chief_navigator_admiral_voss_owned_v1", true);
            scope.put(MemKeys.GLOBAL, global); scope.put(MemKeys.PLAYER, global);
            scope.put(MemKeys.ENTITY, entity); scope.put(MemKeys.LOCAL, local);
        }

        void install() {
            ImportantPeopleAPI people = mock(ImportantPeopleAPI.class, (name, args) -> {
                if (name.equals("getPerson") && MenelausTrial.PERSON_ID.equals(args[0])) return person;
                if (name.equals("getPerson") && castPeople.containsKey(args[0])) return castPeople.get(args[0]);
                if (name.equals("getPerson")) return mock(PersonAPI.class, (personMethod, personArgs) -> {
                    if (personMethod.equals("getId")) return args[0];
                    if (personMethod.equals("getMemoryWithoutUpdate")) return new Memory();
                    if (personMethod.equals("getName")) return new FullName("Other", "", FullName.Gender.ANY);
                    return null;
                });
                if (name.equals("getPeopleCopy")) return List.copyOf(registeredPeople);
                return null;
            });
            CargoAPI cargo = mock(CargoAPI.class, (name, args) -> {
                if (!name.equals("getQuantity") && !name.equals("removeItems")) return null;
                if (availableMask < 0) return name.equals("getQuantity")
                        ? (availableComponents > 0 ? 1f : 0f) : false;
                int index = Arrays.asList(IthacaResearchUpgrades.COMPONENT_IDS)
                        .indexOf(((SpecialItemData) args[1]).getId());
                boolean present = index >= 0 && (availableMask & (1 << index)) != 0;
                if (name.equals("getQuantity")) return present ? 1f : 0f;
                if (present) { availableMask &= ~(1 << index); componentRemovals++; }
                return present;
            });
            FleetDataAPI data = mock(FleetDataAPI.class, (name, args) -> name.equals("getMembersListCopy")
                    ? List.copyOf(playerMembers) : null);
            CampaignFleetAPI fleet = mock(CampaignFleetAPI.class, (name, args) -> {
                if (name.equals("getLocation")) return new Vector2f();
                if (name.equals("getMemoryWithoutUpdate")) return global;
                if (name.equals("getCargo")) return cargo;
                if (name.equals("getFleetData")) return data;
                return null;
            });
            IntelManagerAPI manager = mock(IntelManagerAPI.class, (name, args) -> {
                if (name.equals("getIntel")) return List.copyOf(intel);
                if (name.equals("addIntel")) intel.add((IntelInfoPlugin) args[0]);
                return null;
            });
            RulesAPI rules = mock(RulesAPI.class, (name, args) -> {
                if (name.equals("performTokenReplacement")) {
                    @SuppressWarnings("unchecked")
                    Map<String, MemoryAPI> memory = (Map<String, MemoryAPI>) args[3];
                    return Misc.replaceTokensFromMemory((String) args[1], memory);
                }
                if (name.equals("getAllMatching") || name.equals("getBestMatching")) {
                    String trigger = (String) args[1];
                    if (trigger.equals("FireAllIntercept")) return null;
                    @SuppressWarnings("unchecked")
                    Map<String, MemoryAPI> memory = (Map<String, MemoryAPI>) args[3];
                    List<Row> matches = ROWS.stream().filter(r -> r.trigger.equals(trigger))
                            .filter(r -> r.id.startsWith("chiefNavigator"))
                            .filter(r -> r.matches(this, memory)).toList();
                    if (name.equals("getAllMatching")) return matches.stream().map(r -> r.nativeRule(this)).toList();
                    check(matches.size() <= 1, "Ambiguous native best match for " + trigger + ": "
                            + matches.stream().map(r -> r.id).toList());
                    return matches.isEmpty() ? null : matches.get(0).nativeRule(this);
                }
                return null;
            });
            Global.setFactory(mock(FactoryAPI.class, (name, args) -> {
                if (name.equals("createMemory")) return new Memory();
                if (name.equals("createMarket")) return carrier;
                if (name.equals("createPerson")) {
                    Map<String, Object> fields = new HashMap<>();
                    return mock(PersonAPI.class, (method, values) -> {
                        if (method.startsWith("set") && values.length == 1) {
                            fields.put(method.substring(3), values[0]);
                        }
                        if (method.equals("getNameString")) {
                            FullName fullName = (FullName) fields.get("Name");
                            return fullName == null ? "" : fullName.getFirst();
                        }
                        if (method.startsWith("get")) return fields.get(method.substring(3));
                        return null;
                    });
                }
                return null;
            }));
            Global.setSector(mock(SectorAPI.class, (name, args) -> {
                if (name.equals("getMemoryWithoutUpdate") || name.equals("getPlayerMemoryWithoutUpdate")) return global;
                if (name.equals("getPlayerFleet")) return fleet;
                if (name.equals("getPlayerPerson")) return player;
                if (name.equals("getPlayerFaction")) return mock(FactionAPI.class, (method, values) ->
                        method.equals("getRelationship") ? hegemonyRelationship : null);
                if (name.equals("getImportantPeople")) return people;
                if (name.equals("getStarSystems") || name.equals("getAllLocations")) return List.of();
                if (name.equals("getIntelManager")) return manager;
                if (name.equals("getListenerManager")) return mock(
                        com.fs.starfarer.api.campaign.listeners.ListenerManagerAPI.class, (n,a) -> null);
                if (name.equals("getClock")) return mock(CampaignClockAPI.class, (n,a) -> null);
                if (name.equals("getRules")) return rules;
                return null;
            }));
        }

        void runScript(Row row, Map<String, MemoryAPI> memory) {
            for (String line : row.script.split("\\R")) {
                if (line.isBlank()) continue;
                if (line.startsWith("$")) expression(line).execute(row.id, dialog, memory);
                else if (line.startsWith("FireAll ")) FireAll.fire(row.id, dialog, memory, line.substring(8));
                else if (line.startsWith("FireBest ")) FireBest.fire(row.id, dialog, memory, line.substring(9));
                else if (line.startsWith("SetTextHighlightColors ")) {
                    new SetTextHighlightColors().execute(row.id, dialog,
                            Misc.tokenize(line.substring("SetTextHighlightColors ".length())), memory);
                } else if (line.startsWith("SetTextHighlights ")) {
                    new SetTextHighlights().execute(row.id, dialog,
                            Misc.tokenize(line.substring("SetTextHighlights ".length())), memory);
                }
                else if (line.startsWith("ChiefNavigatorMenelausCMD ")) {
                    boolean result = new ChiefNavigatorMenelausCMD().execute(row.id, dialog,
                            Misc.tokenize(line.substring("ChiefNavigatorMenelausCMD ".length())), memory);
                    check(result, "Authored command could not execute: " + row.id + ": " + line);
                } else if (line.startsWith("ChiefNavigatorPeopleCMD ")) {
                    // Exercise the presentation-only command as authored; the
                    // native visual methods are mocked, not the dispatcher.
                    boolean result = new ChiefNavigatorPeopleCMD().execute(row.id, dialog,
                            Misc.tokenize(line.substring("ChiefNavigatorPeopleCMD ".length())), memory);
                    check(result, "Authored portrait command could not execute: " + row.id + ": " + line);
                } else if (line.equals("DismissDialog")) dialog.dismiss();
                else if (line.startsWith("PlaySound ")) {
                    new PlaySound().execute(row.id, dialog,
                            Misc.tokenize(line.substring("PlaySound ".length())), memory);
                }
                else if (line.startsWith("SetOptionColor ") || line.startsWith("SetShortcut ")) { /* Presentation only. */ }
                else throw new AssertionError("Unexercised authored command: " + row.id + ": " + line);
            }
        }

        void fire(String trigger) {
            install(); options.clear(); applied.clear();
            check(FireAll.fire(null, dialog, scope, trigger), "No authored entry for " + trigger);
            check(!options.isEmpty() || dismissals > 0, "Entry leaves no usable options: " + trigger + " " + applied);
        }

        void choose(String id) {
            check(options.containsKey(id), "Expected visible choice " + id + ", got " + options.keySet());
            local.set("$option", id, 0f); options.clear(); applied.clear();
            check(FireBest.fire(null, dialog, scope, "DialogOptionSelected"), "Unhandled authored choice: " + id);
            check(!options.isEmpty() || dismissals > 0 || directoryOpens > 0,
                    "Choice leaves an empty dialog: " + id + " -> " + applied);
        }

        void settle() { global.advance(0.5f); local.advance(0.5f); entity.advance(0.5f); }

        void stage(int stage, boolean complete, boolean briefed) throws Exception {
            // Dialogue fixtures isolate report routing. LaborEventRegression exercises the point gates.
            global.set("$chief_navigator_labor_event_field", 400);
            global.set(INTRO, true); global.set(MenelausTrial.ACCEPTED, true);
            if (stage != MenelausTrial.LABOR_MOTHERSHIPS) {
                global.set(MenelausTrial.MOTHERSHIPS_CLEARED, true); global.set(REPORTED + "i_reported_v1", true);
            }
            if (stage == MenelausTrial.LABOR_RESEARCH && complete) global.set(field(IthacaResearchUpgrades.class, "UNLOCKED_MASK_KEY"), 15);
            if (stage != MenelausTrial.LABOR_MOTHERSHIPS && stage != MenelausTrial.LABOR_RESEARCH) {
                global.set(REPORTED + "ii_reported_v1", true);
            }
            if (stage == MenelausTrial.LABOR_WALL && complete) global.set(MenelausTrial.WALL_FRIENDLY, true);
            if (stage == MenelausTrial.LABOR_SENSOR || stage == MenelausTrial.LABOR_GAUTAMA || stage == MenelausTrial.LABOR_COMPLETE) {
                global.set(MenelausTrial.WALL_FRIENDLY, true); global.set(REPORTED + "iii_reported_v1", true);
            }
            if (stage == MenelausTrial.LABOR_SENSOR && complete || stage == MenelausTrial.LABOR_GAUTAMA || stage == MenelausTrial.LABOR_COMPLETE) {
                global.set(MenelausSensorLabor.DEPLOYED, true);
            }
            if (stage == MenelausTrial.LABOR_GAUTAMA || stage == MenelausTrial.LABOR_COMPLETE) global.set(REPORTED + "iv_reported_v1", true);
            if (stage == MenelausTrial.LABOR_MOTHERSHIPS && complete) global.set(MenelausTrial.MOTHERSHIPS_CLEARED, true);
            if (stage == MenelausTrial.LABOR_GAUTAMA && complete || stage == MenelausTrial.LABOR_COMPLETE) global.set(MenelausTrial.GAUTAMA_DEFEATED, true);
            if (stage == MenelausTrial.LABOR_COMPLETE) global.set(MenelausTrial.FINAL_DEBRIEF_COMPLETE, true);
            if (briefed) {
                global.set("$chief_navigator_menelaus_labor_two_briefed", true);
                global.set("$chief_navigator_menelaus_labor_three_briefed", true);
                global.set("$chief_navigator_menelaus_labor_four_briefed", true);
                if (stage == MenelausTrial.LABOR_GAUTAMA || stage == MenelausTrial.LABOR_COMPLETE) global.set(MenelausTrial.FINAL_LABOR_BRIEFED, true);
            }
        }
    }

    private static void verifyUnifiedHelenTopic() throws Exception {
        String helen = "chief_navigator_menelaus_labor_one_helen";
        String oldIntro = "$chief_navigator_menelaus_helen_intro_shown_v1";
        String record2 = "chief_navigator_auto_page_chief_navigator_menelaus_labor_one_helen_2";
        for (boolean accepted : List.of(false, true)) {
            for (boolean previouslyIntroduced : List.of(false, true)) {
                for (String response : List.of("pat", "owe")) {
                    Fixture f = new Fixture();
                    f.global.set(INTRO, true);
                    f.global.set(MenelausTrial.ACCEPTED, accepted);
                    if (previouslyIntroduced) f.global.set(oldIntro, true);
                    f.fire("ChiefNavigatorFobIthaca");
                    for (int visit = 0; visit < 2; visit++) {
                        int visitStart = f.history.size();
                        f.choose(helen);
                        check(f.applied.contains("chiefNavigatorMenelausFirstSinniHelen")
                                        && !f.applied.contains("chiefNavigatorMenelausLaborOneHelen"),
                                "First/repeat/legacy Helen selections must share one introduction");
                        f.choose("chief_navigator_auto_page_chief_navigator_menelaus_first_sinni_helen_2");
                        f.choose("chief_navigator_auto_page_chief_navigator_menelaus_first_sinni_helen_3");
                        f.choose("chief_navigator_menelaus_first_helen_sinni");
                        f.choose("chief_navigator_menelaus_first_helen_" + response);
                        check(f.options.containsKey(record2) && !f.options.containsKey(helen),
                                "Both responses must immediately segue into the record, not the hub");
                        check(f.applied.contains("chiefNavigatorMenelausLaborOneHelen"),
                                "Both responses must dispatch the same service-record page");
                        if (response.equals("owe")) {
                            String transcript = String.join("\n", f.history.subList(visitStart, f.history.size()));
                            check(transcript.contains("Very well.")
                                            && transcript.indexOf("Very well.")
                                                    < transcript.indexOf("Lieutenant Commander Helen Argyros."),
                                    "Very well must precede the service record in the actual transcript");
                        }
                        f.choose(record2);
                        f.choose("chief_navigator_auto_page_chief_navigator_menelaus_labor_one_helen_3");
                        check(f.options.containsKey("chief_navigator_menelaus_labor_one_helen_collapse")
                                        && f.options.containsKey("chief_navigator_menelaus_labor_one_helen_enough"),
                                "Keep both existing record follow-ups");
                        long descriptions = f.history.stream().filter(
                                text -> text.contains("There is a beautiful woman")).count();
                        check(descriptions == visit + 1,
                                "Describe Helen exactly once per complete visit");
                        check(f.history.stream().noneMatch(text -> text.contains("I am aware.")
                                        || text.contains("When circumstances permit")
                                        || text.contains("You knew her?")),
                                "No deferred promise or repeated recognition question");
                        f.choose(visit == 0
                                ? "chief_navigator_menelaus_labor_one_helen_collapse"
                                : "chief_navigator_menelaus_labor_one_helen_enough");
                        check(f.options.containsKey(helen)
                                        && f.global.getBoolean(MenelausTrial.ACCEPTED) == accepted,
                                "Return to the repeatable hub without accepting or advancing a Labor");
                        f.settle();
                    }
                    check(f.global.getBoolean(oldIntro) == previouslyIntroduced
                                    && (previouslyIntroduced || !f.global.contains(oldIntro)),
                            "Leave old introduction history untouched and unused");
                }
            }
        }
    }

    private static void verifyUpgradeLedgerHighlights() throws Exception {
        for (int mask = 0; mask <= IthacaResearchUpgrades.ALL_UPGRADES; mask++) {
            for (int recovered : new int[] {0, IthacaResearchUpgrades.ALL_UPGRADES, 42}) {
                Fixture f = new Fixture();
                f.global.set(field(IthacaResearchUpgrades.class, "UNLOCKED_MASK_KEY"), mask);
                f.availableMask = recovered;
                f.install();
                check(new ChiefNavigatorMenelausCMD().execute("ledger_setup", f.dialog,
                                Misc.tokenize("initUpgrades"), f.scope),
                        "Ledger setup must retain its existing variables");
                f.fire("ChiefNavigatorFobIthacaUpgrades");
                List<String> expected = new ArrayList<>();
                List<Color> colors = new ArrayList<>();
                for (int index = 0; index < IthacaResearchUpgrades.COMPONENT_IDS.length; index++) {
                    int bit = 1 << index;
                    if ((mask & bit) != 0) {
                        expected.add("Installed"); colors.add(Color.GREEN);
                    } else if ((recovered & bit) == 0) {
                        expected.add("Not recovered"); colors.add(Color.RED);
                    }
                }
                check(Arrays.equals(f.textHighlights, expected.toArray(new String[0]))
                                && Arrays.equals(f.textHighlightColors, colors.toArray(new Color[0])),
                        "Every repeated/mixed ledger status must get its ordered green/red highlight: "
                                + mask + "/" + recovered);
                String ledger = f.local.getString("$chiefNavigatorUpgradeLedger");
                int cursor = 0;
                for (String highlight : f.textHighlights) {
                    int next = ledger.indexOf(highlight, cursor);
                    check(next >= cursor, "Highlight strings must follow native paragraph order");
                    cursor = next + highlight.length();
                }
                check(f.options.containsKey("chief_navigator_fob_ithaca_upgrades_back")
                                && f.options.containsKey("chief_navigator_fob_ithaca_upgrades_install")
                                        == ((recovered & ~mask & IthacaResearchUpgrades.ALL_UPGRADES) != 0),
                        "Coloring must preserve Back and component-install availability");
                check(f.global.getInt(field(IthacaResearchUpgrades.class, "UNLOCKED_MASK_KEY")) == mask,
                        "Coloring must not install components or change progress");
            }
        }
    }

    private static void verifyVossAftermathHighlight() throws Exception {
        String withdrawal = "Voss withdraws to a make-shift Forward Operating Base in the Alpha Odyssey Sector.";
        Fixture f = new Fixture();
        f.fire("ChiefNavigatorVossAftermath");
        check(f.history.stream().anyMatch(text -> text.contains(withdrawal)),
                "Voss's withdrawal must use the revised player-facing wording");
        check(Arrays.equals(f.textHighlights, new String[] {withdrawal})
                        && Arrays.equals(f.textHighlightColors, new Color[] {Misc.getHighlightColor()}),
                "Highlight only the revised withdrawal sentence in standard yellow");
        check(f.options.containsKey("chief_navigator_hegemony_ithaca_continue"),
                "Preserve the continuation to Menelaus's Labor-IV briefing");
        check(Files.readString(Path.of("dialogue/voss_ithaca_confrontation.ink"),
                        StandardCharsets.UTF_8).contains(withdrawal),
                "Keep the confrontation Ink excerpt synchronized");
    }

    private static void continueVossTo(Fixture f, String target, Set<String> visited,
            String... expectedChoices) {
        int index = 0;
        while (!f.options.containsKey(target)) {
            check(index < expectedChoices.length, "Voss must retain the reviewed Continue boundaries before " + target);
            check(f.options.size() == 1, "Intermediate Voss pages must offer one Continue: " + f.options);
            String next = f.options.keySet().iterator().next();
            check(next.equals(expectedChoices[index++]),
                    "Voss must follow the reviewed Continue sequence: " + next);
            f.choose(next);
            for (String id : f.applied) {
                check(visited.add(id), "Voss pagination must not repeat a rule: " + id);
            }
        }
        check(index == expectedChoices.length, "Voss must not skip a reviewed Continue boundary before " + target);
    }

    /** Enter through Labor II with only its required 200 points and an existing event. */
    private static void finishResearch(Fixture f, boolean wallDown, boolean acknowledged, int field) throws Exception {
        f.stage(MenelausTrial.LABOR_RESEARCH, true, false);
        f.global.set("$chief_navigator_labor_event_field", field);
        if (wallDown) {
            f.global.set(MenelausTrial.WALL_FRIENDLY, true);
            f.global.set("$chief_navigator_drifting_wall_cleared_early_v1", true);
        }
        f.install();
        if (acknowledged) MenelausTrial.acknowledgeEarlyWall();
        MenelausTrialIntel.syncProgress(false);
        f.fire("ChiefNavigatorFobIthaca");
        if (wallDown && !acknowledged) f.choose("chief_navigator_menelaus_early_wall_continue");
        check(f.applied.contains("chiefNavigatorFobIthacaResearchReport")
                        && !MenelausTrial.isLaborReported(MenelausTrial.LABOR_RESEARCH)
                        && !MenelausTrial.isLaborReported(MenelausTrial.LABOR_WALL)
                        && !f.global.getBoolean("$chief_navigator_hegemony_ithaca_command_scene_shown"),
                "The Labor II report must precede Voss and the Wall report");
        f.choose("chief_navigator_menelaus_report_research");
    }

    private static void verifyWallHandoff() throws Exception {
        Fixture normal = new Fixture();
        finishResearch(normal, false, false, 140);
        check(normal.applied.contains("chiefNavigatorFobIthacaWallBriefing")
                        && !normal.applied.contains("chiefNavigatorHegemonyIthacaArrival"),
                "A standing Wall still gets its ordinary Labor III briefing");
        normal.global.set(MenelausTrial.WALL_FRIENDLY, true);
        MenelausTrialIntel.syncProgress(false);
        check(LaborEventIntel.remaining(MenelausTrial.LABOR_WALL) == 40
                        && !MenelausTrial.isLaborReportPending(MenelausTrial.LABOR_WALL),
                "A victory during Labor III retains its ordinary field point requirement");
        for (int field : List.of(140, 157, 180, 205)) {
            Fixture f = new Fixture();
            finishResearch(f, true, false, field);
            check(f.applied.contains("chiefNavigatorHegemonyIthacaArrival")
                            && !f.applied.contains("chiefNavigatorFobIthacaWallBriefing")
                            && MenelausTrial.isLaborReported(MenelausTrial.LABOR_WALL),
                    "An early Wall win must go straight from Labor II to Voss at " + field + ": " + f.applied);
            MenelausTrialIntel.syncProgress(false);
            check(LaborEventIntel.current().getProgress() == Math.max(300, field + 120),
                    "Keep surplus points without double credit");
        }
    }

    private static void verifyVossConfrontation(boolean earlyWall) throws Exception {
        String[] rankChoices = {"salute", "charge", "boss"};
        String[] navigationChoices = {"better", "safer", "skill"};
        String[] defeatedChoices = {"heard", "food", "silent"};
        String[] branches = {"Hostile", "Neutral", "Friendly"};
        float[] relationships = {-0.75f, 0f, 0.75f};
        int paths = 0;
        for (int reputation = 0; reputation < branches.length; reputation++) {
            for (boolean saraDead : List.of(false, true)) {
                for (String rank : rankChoices) {
                    for (String navigation : navigationChoices) {
                        for (String defeated : defeatedChoices) {
                            Fixture f = new Fixture();
                            f.hegemonyRelationship = relationships[reputation];
                            f.global.set("$chief_navigator_sara_dead", saraDead);
                            if (earlyWall) {
                                finishResearch(f, true, true, 140);
                            } else {
                                f.stage(MenelausTrial.LABOR_WALL, true, false);
                                f.fire("ChiefNavigatorFobIthaca");
                            }
                            check(f.applied.contains("chiefNavigatorFobIthacaWallReport")
                                            && f.applied.contains("chiefNavigatorHegemonyIthacaArrival")
                                            && f.global.getBoolean(REPORTED + "iii_reported_v1"),
                                    "Completing Labor III must commit its report and enter Voss's confrontation");
                            check(f.global.getBoolean("$chief_navigator_hegemony_ithaca_command_scene_shown"),
                                    "Opening the inline confrontation must suppress fallback replay");
                            Set<String> visited = new HashSet<>(f.applied);
                            continueVossTo(f, "chief_navigator_voss_rank_salute", visited,
                                    "chief_navigator_auto_page_chief_navigator_hegemony_ithaca_arrival_2",
                                    "chief_navigator_auto_page_chief_navigator_hegemony_ithaca_arrival_4",
                                    "chief_navigator_auto_page_chief_navigator_hegemony_ithaca_arrival_5",
                                    "chief_navigator_auto_page_chief_navigator_hegemony_ithaca_arrival_6",
                                    "chief_navigator_auto_page_chief_navigator_hegemony_ithaca_arrival_11");
                            check(f.options.keySet().equals(Set.of(
                                            "chief_navigator_voss_rank_salute", "chief_navigator_voss_rank_charge",
                                            "chief_navigator_voss_rank_boss")),
                                    "The final hierarchy page must offer exactly the three authored responses");
                            f.choose("chief_navigator_voss_rank_" + rank);
                            String recognition = "chiefNavigatorVossRecognition" + branches[reputation];
                            check(f.applied.contains(recognition)
                                            && f.applied.stream().filter(id -> id.startsWith(
                                                    "chiefNavigatorVossRecognition")).count() == 1,
                                    "Every rank response must render exactly the current reputation branch");
                            check(f.options.keySet().equals(Set.of(
                                            "chief_navigator_voss_nav_better", "chief_navigator_voss_nav_safer",
                                            "chief_navigator_voss_nav_skill")),
                                    "All reputation branches must offer the three distinct navigation aliases");
                            visited.addAll(f.applied);
                            f.choose("chief_navigator_voss_nav_" + navigation);
                            visited.addAll(f.applied);
                            continueVossTo(f, "chief_navigator_voss_defeated_heard", visited,
                                    "chief_navigator_auto_page_chief_navigator_voss_rank_continue_3",
                                    "chief_navigator_auto_page_chief_navigator_voss_rank_continue_5",
                                    "chief_navigator_auto_page_chief_navigator_voss_rank_continue_7",
                                    "chief_navigator_auto_page_chief_navigator_voss_rank_continue_9");
                            check(visited.contains("chiefNavigatorVossRankContinuePage9") == !saraDead
                                            && visited.contains("chiefNavigatorVossRankContinuePage9WithoutSara") == saraDead,
                                    "Exactly the Sara page matching her durable survival state must execute");
                            String transcript = String.join("\n", f.history);
                            check(transcript.contains("you hear Sara mutter") == !saraDead,
                                    "Sara's aside must appear only while she is alive");
                            check(transcript.contains("\"...HUMAN.\"")
                                            && transcript.indexOf("\"...HUMAN.\"")
                                                    < transcript.indexOf("Your request to assume command is denied"),
                                    "Menelaus's declaration must precede his denial and relief offer");
                            check(f.options.keySet().equals(Set.of(
                                            "chief_navigator_voss_defeated_heard", "chief_navigator_voss_defeated_food",
                                            "chief_navigator_voss_defeated_silent")),
                                    "The relief offer must wait for one of its three authored responses");
                            f.choose("chief_navigator_voss_defeated_" + defeated);
                            check(f.applied.contains("chiefNavigatorVossAftermath")
                                            && f.options.keySet().equals(Set.of("chief_navigator_hegemony_ithaca_continue")),
                                    "Every defeated response must converge on the aftermath's Continue");
                            f.choose("chief_navigator_hegemony_ithaca_continue");
                            check(f.applied.contains("chiefNavigatorHegemonyIthacaContinue")
                                            && f.applied.contains("chiefNavigatorFobIthacaSensorBriefing"),
                                    "Closing Voss must execute the apology and resume the unbriefed Labor IV");
                            check(f.history.stream().filter(text -> text.contains(
                                            "Menelaus, for once, apologizes.")).count() == 1,
                                    "The apology must appear exactly once on closing the confrontation");
                            check(f.global.getBoolean(REPORTED + "iii_reported_v1")
                                            && !f.global.getBoolean(REPORTED + "iv_reported_v1")
                                            && f.global.getBoolean("$chief_navigator_sara_dead") == saraDead,
                                    "The confrontation must preserve Labor III completion, Labor IV progress and Sara's state");
                            paths++;
                        }
                    }
                }
            }
        }
        check(paths == 162, "Exercise every reputation, Sara and response combination");
        verifyVossAftermathHighlight();
    }

    private static void verifySinniIdentityRoutes() throws Exception {
        LaborFourNativeRegression.verify();
    }

    private static void verifyVictoryDebrief() throws Exception {
        Fixture f = new Fixture(); f.stage(MenelausTrial.LABOR_GAUTAMA, true, true);
        f.fire("ChiefNavigatorFobIthaca");
        String leave = "chief_navigator_fob_ithaca_debrief_leave";
        check(f.options.keySet().equals(Set.of(leave))
                        && f.history.get(0).startsWith("\"Ithaca remains.")
                        && String.join("\n", f.history).contains("Thank you, Captain.")
                        && String.join("\n", f.history).contains("Your labors are done. But our battles never end."),
                "The supplied victory acknowledgement leads directly to its closing departure");
        String grant = "Menelaus grants you augmented Domain Interstellar Navigation Access and sends you the star charts for Orion Knot Sector - Superior.";
        check(String.join("\n", f.history).contains("see what your labors have wrought.")
                        && String.join("\n", f.history).contains(grant)
                        && Arrays.equals(f.textHighlights, new String[] {grant}),
                "Menelaus grants the access denied by Sinni's archive at the farewell");
        check(!MenelausTrial.isComplete() && !f.global.getBoolean(MenelausCompletionDialogPlugin.PENDING),
                "Reading the victory text cannot commit completion or queue the ending");
        f.settle(); f.fire("ChiefNavigatorFobIthaca");
        check(f.options.keySet().equals(Set.of(leave)) && !MenelausTrial.isComplete(),
                "Reopening before departure preserves pending completion");
        f.choose(leave);
        check(MenelausTrial.isComplete() && f.dismissals == 1
                        && f.global.getBoolean(MenelausCompletionDialogPlugin.PENDING),
                "The unchanged departure callback commits Labor V and queues the cinematic");
    }

    private static void verifyMenuVisibility() throws Exception {
        Fixture f = new Fixture(); f.global.set(INTRO, true); f.fire("ChiefNavigatorFobIthaca");
        check(!f.options.containsKey(UPGRADE), "Upgrade ledger must not appear before Labor II acceptance");
        check(f.options.containsKey("chief_navigator_menelaus_labor_one")
                && f.options.containsKey("chief_navigator_menelaus_labor_one_helen")
                && f.options.containsKey("chief_navigator_menelaus_labor_one_repair"),
                "Gating upgrades must preserve current Labor, topics, repairs and Leave");
        f.stage(MenelausTrial.LABOR_RESEARCH, false, false);
        f.fire("ChiefNavigatorFobIthacaServiceOptions");
        check(!f.options.containsKey(UPGRADE), "Reading the Labor II briefing is not acceptance");
        f.global.set("$chief_navigator_menelaus_labor_two_briefed", true);
        f.fire("ChiefNavigatorFobIthacaServiceOptions");
        check(f.options.containsKey(UPGRADE), "Accepted Labor II exposes its ledger");
    }

    private static void verifyContactEntryAndReports() throws Exception {
        for (int stage : List.of(MenelausTrial.LABOR_MOTHERSHIPS, MenelausTrial.LABOR_RESEARCH,
                MenelausTrial.LABOR_WALL, MenelausTrial.LABOR_SENSOR,
                MenelausTrial.LABOR_GAUTAMA, MenelausTrial.LABOR_COMPLETE)) {
            for (boolean complete : List.of(false, true)) {
                Fixture f = new Fixture(); f.stage(stage, complete, true);
                f.fire("PopulateOptions");
                check(f.options.containsKey(LABORS), "Native contact must expose Labors at stage " + stage
                        + ", report-pending=" + complete);
                f.choose(LABORS);
                check(!f.options.keySet().equals(Set.of(DIRECTORY)), "Menelaus must not dead-end at stage " + stage);
                check(!f.applied.contains("chiefNavigatorFobIthacaBriefing"), "Accepted saves must never replay station introduction");
            }
        }
        Fixture report = new Fixture(); report.stage(MenelausTrial.LABOR_MOTHERSHIPS, true, true);
        report.fire("ChiefNavigatorFobIthaca");
        check(report.options.keySet().equals(Set.of(MOTHERSHIPS_REPORT_PAGE2))
                        && !MenelausTrial.isLaborReported(MenelausTrial.LABOR_MOTHERSHIPS),
                "The paged Labor I report must wait for its authored continuation without committing the report");
        report.choose(MOTHERSHIPS_REPORT_PAGE2);
        check(report.history.get(report.history.size() - 1).contains(
                        "Your first-Labor reward was the Automated Ships skill, or one skill point if you already had it. Normal automated ship limits apply.")
                        && Arrays.equals(report.textHighlights, new String[] {
                                "Your first-Labor reward was the Automated Ships skill, or one skill point if you already had it. Normal automated ship limits apply."})
                        && Arrays.equals(report.textHighlightColors, new Color[] {Color.WHITE}),
                "The reward notice must retain its native highlight on the continuation page containing it");
        check(report.options.containsKey("chief_navigator_menelaus_report_motherships"), "Completed Labor I needs its report option");
        report.choose("chief_navigator_menelaus_report_motherships");
        check(MenelausTrial.isLaborReported(MenelausTrial.LABOR_MOTHERSHIPS), "Labor I report commits durable stage state");
        report.settle();
        check(MenelausTrial.getCurrentLaborStage() == MenelausTrial.LABOR_RESEARCH, "Report unlocks Labor II without replaying intro");
    }

    private static void verifyDurableIntroAndBriefings() throws Exception {
        Fixture f = new Fixture(); f.install();
        f.global.set(INTRO, true, 0f);
        f.global.set("$chief_navigator_menelaus_intro_shown_v1", true, 0f);
        Row finish = ROWS.stream().filter(r -> r.id.equals("chiefNavigatorMenelausFirstFinishOption")).findFirst().orElseThrow();
        f.runScript(finish, f.scope);
        check(f.global.getBoolean(INTRO) && !MenelausTrial.isAccepted(), "Finishing introduction must not accept Labor I");
        f.settle(); f.fire("ChiefNavigatorFobIthaca");
        check(!f.applied.contains("chiefNavigatorFobIthacaBriefing"), "Leaving before accepting must not replay intro after unpause");
        check(f.global.getExpire(INTRO) == -1f
                        && f.global.getExpire("$chief_navigator_menelaus_intro_shown_v1") == -1f,
                "Finishing introduction clears any preexisting legacy zero-duration expirations");

        Fixture accepted = new Fixture(); accepted.install();
        accepted.global.set(INTRO, true, 0f);
        accepted.global.set("$chief_navigator_menelaus_intro_shown_v1", true, 0f);
        check(new ChiefNavigatorMenelausCMD().execute("native_acceptance", null,
                        Misc.tokenize("accept"), accepted.scope), "Actual Labor-I acceptance executes");
        accepted.settle();
        check(MenelausTrial.isAccepted() && accepted.global.getBoolean(INTRO)
                        && accepted.global.getExpire(INTRO) == -1f,
                "Labor-I acceptance cancels legacy zero-duration introduction expirations");
        for (String number : List.of("two", "three", "four")) {
            Fixture briefing = new Fixture(); briefing.install();
            Row acceptance = ROWS.stream().filter(r -> r.id.equals("chiefNavigatorMenelausLabor"
                    + Character.toUpperCase(number.charAt(0)) + number.substring(1) + "Accept")).findFirst().orElseThrow();
            briefing.runScript(acceptance, briefing.scope); briefing.settle();
            check(briefing.global.getBoolean("$chief_navigator_menelaus_labor_" + number + "_briefed"),
                    "Labor " + number + " acceptance must survive campaign unpause/reopen");
        }
    }

    private static void verifyAcceptedLegacyContactWithoutMarker() throws Exception {
        Fixture f = new Fixture(); f.stage(MenelausTrial.LABOR_MOTHERSHIPS, true, true);
        f.global.unset(INTRO);
        f.global.unset("$chief_navigator_menelaus_intro_shown_v1");
        f.install();
        Set<String> before = Set.copyOf(f.global.getKeys());
        check(new ChiefNavigatorMenelausCMD().execute("legacy_query", null,
                        Misc.tokenize("introduced"), f.scope),
                "Accepted Labor progress proves an introduction even with lost legacy marker");
        check(before.equals(Set.copyOf(f.global.getKeys())) && !f.global.contains(INTRO),
                "Introduced condition is pure and does not recreate or mutate old markers");
        f.fire("PopulateOptions");
        check(f.options.containsKey(LABORS), "Completed Labor I must be reportable even after legacy intro flag expires");
        f.choose(LABORS);
        check(f.options.keySet().equals(Set.of(MOTHERSHIPS_REPORT_PAGE2)),
                "The legacy missing-marker contact opens the actual first report page");
        f.choose(MOTHERSHIPS_REPORT_PAGE2);
        check(f.options.containsKey("chief_navigator_menelaus_report_motherships"),
                "The exact legacy missing-marker state opens the Labor I report, not an empty contact");
        check(!f.applied.contains("chiefNavigatorFobIthacaBriefing"), "Legacy accepted save never replays introductory scene");
    }

    private static void verifyInterruptedTopics() throws Exception {
        String[][] topics = {
            {"chiefNavigatorMenelausLaborTwoCollapse", "chiefNavigatorMenelausLaborTwoCollapsePage3", "$chiefNavigatorMenelausL2AskedCollapse"},
            {"chiefNavigatorMenelausLaborTwoCryo", "chiefNavigatorMenelausLaborTwoGautamaEndPage2", "$chiefNavigatorMenelausL2AskedCryo"},
            {"chiefNavigatorMenelausLaborTwoHelen", "chiefNavigatorMenelausLaborTwoHelenEndPage2", "$chiefNavigatorMenelausL2AskedHelen"},
            {"chiefNavigatorMenelausLaborThreeHistory", "chiefNavigatorMenelausLaborThreeHistoryPage4", "$chiefNavigatorMenelausL3AskedHistory"},
            {"chiefNavigatorMenelausLaborThreeHelen", "chiefNavigatorMenelausLaborThreeHelenEnd", "$chiefNavigatorMenelausL3AskedHelen"},
            {"chiefNavigatorMenelausLaborFourReach", "chiefNavigatorMenelausLaborFourReachPage3", "$chiefNavigatorMenelausL4AskedReach"},
            {"chiefNavigatorMenelausLaborFourThreat", "chiefNavigatorMenelausLaborFourStarving", "$chiefNavigatorMenelausL4AskedThreat"},
            {"chiefNavigatorMenelausLaborFourHelen", "chiefNavigatorMenelausLaborFourHelenEnd", "$chiefNavigatorMenelausL4AskedHelen"}
        };
        for (String[] topic : topics) {
            Fixture f = new Fixture(); f.install();
            Row start = ROWS.stream().filter(r -> r.id.equals(topic[0])).findFirst().orElseThrow();
            Row end = ROWS.stream().filter(r -> r.id.equals(topic[1])).findFirst().orElseThrow();
            f.runScript(start, f.scope);
            check(!f.local.getBoolean(topic[2]), "Interrupting mandatory follow-ups must not hide topic: " + topic[0]);
            f.runScript(end, f.scope);
            check(f.local.getBoolean(topic[2]), "Completing mandatory follow-ups consumes one-shot topic: " + topic[1]);
        }
    }

    private static void verifyNestedOptionGroups() throws Exception {
        for (boolean saraDead : List.of(false, true)) {
            Fixture f = new Fixture(); f.global.set("$chief_navigator_sara_dead", saraDead);
            f.fire("ChiefNavigatorMenelausFirstSinniInsists");
            check(f.options.size() == 1 && f.options.containsKey(saraDead
                    ? "chief_navigator_menelaus_first_sinni_insists_go_yvan"
                    : "chief_navigator_menelaus_first_sinni_insists_go"),
                    "The authored insistence offers exactly the living guard route");
        }
        for (boolean components : List.of(false, true)) {
            Fixture f = new Fixture(); f.stage(MenelausTrial.LABOR_RESEARCH, false, true);
            f.availableComponents = components ? 1 : 0;
            f.fire("ChiefNavigatorFobIthacaUpgrades");
            check(f.options.containsKey("chief_navigator_fob_ithaca_upgrades_back"),
                    "Conditional Install must never overwrite the ledger Back option");
            check(f.options.containsKey("chief_navigator_fob_ithaca_upgrades_install") == components,
                    "Install follows actual recovered cargo availability");
            f.choose("chief_navigator_fob_ithaca_upgrades_back");
            check(!f.options.isEmpty(), "Ledger Back returns to a functional Labor menu");
        }
    }

    private static void verifyGuardAssignment(Fixture f, boolean saraDead,
            String guardChoice, String route) {
        String guard = saraDead ? "Yvan" : "Sara";
        String otherGuard = saraDead ? "Sara" : "Yvan";
        check(f.options.keySet().equals(Set.of(guardChoice)),
                route + " must require the explicit " + guard + " guard order, got " + f.options);
        String order = f.options.get(guardChoice);
        check(order.contains(guard) && !order.contains(otherGuard)
                        && (order.contains("Chief Nav alive") || order.contains("Sinni out of your sight")),
                route + " must visibly order the living guard to protect Sinni: " + order);
        String beforeOrder = String.join("\n", f.history);
        check(!beforeOrder.contains("Sara rises and checks her sidearm")
                        && !beforeOrder.contains("Yvan rises and checks his sidearm"),
                route + " must not acknowledge a guard order before the player gives it");
        check(!f.global.getBoolean(INTRO) && !MenelausTrial.isAccepted(),
                route + " must not advance quest state while awaiting the guard order");

        f.choose(guardChoice);
        check(f.options.keySet().equals(Set.of("chief_navigator_menelaus_first_disembark")),
                route + " must retain the existing disembark continuation after the guard responds");
        String afterOrder = String.join("\n", f.history);
        check(afterOrder.contains(guard + " rises and checks")
                        && !afterOrder.contains(otherGuard + " rises and checks"),
                route + " must show only the assigned living guard's acknowledgment");
        f.choose("chief_navigator_menelaus_first_disembark");
        check(f.options.keySet().equals(Set.of(
                        "chief_navigator_menelaus_first_reception_name",
                        "chief_navigator_menelaus_first_reception_red_carpet")),
                route + " must rejoin the original first-contact reception choices");
        check(!f.global.getBoolean(INTRO) && !MenelausTrial.isAccepted()
                        && f.dismissals == 0 && f.directoryOpens == 0,
                route + " must keep first contact open without accepting a Labor");
    }

    /** Every shuttle reply must stop at an explicit guard order before disembarking. */
    private static void verifyFirstContactGuardOrders() throws Exception {
        String prefix = "chief_navigator_menelaus_first_sinni_";
        String[][] routes = {
            {prefix + "stay", prefix + "stay_no"},
            {prefix + "stay", prefix + "stay_insubordination"},
            {prefix + "assume"},
            {prefix + "ready"}
        };
        for (boolean saraDead : List.of(false, true)) {
            String suffix = saraDead ? "_yvan" : "";
            for (String[] route : routes) {
                Fixture f = new Fixture();
                f.global.set("$chief_navigator_sara_dead", saraDead);
                f.fire("ChiefNavigatorFobIthaca");
                f.choose("chief_navigator_menelaus_first_shuttle_continue");
                f.choose("chief_navigator_auto_page_chief_navigator_menelaus_first_shuttle_continue_2");
                check(f.options.keySet().equals(Set.of(prefix + "stay", prefix + "assume", prefix + "ready")),
                        "All three authored shuttle replies must remain available");
                for (String choice : route) f.choose(choice);
                verifyGuardAssignment(f, saraDead, prefix + "insists_go" + suffix,
                        Arrays.toString(route) + " (saraDead=" + saraDead + ")");
            }

            // Old saved dialogs may still retain the removed request choice.
            // Dispatch that saved choice through the same native selector.
            Fixture legacy = new Fixture();
            legacy.global.set("$chief_navigator_sara_dead", saraDead);
            legacy.install();
            legacy.options.put(prefix + "request", "Ask Sinni to stay in the shuttle.");
            legacy.choose(prefix + "request");
            verifyGuardAssignment(legacy, saraDead, prefix + "request_go" + suffix,
                    "Legacy request (saraDead=" + saraDead + ")");
        }
        System.out.println("Guard orders verified for all four shuttle routes and the legacy request, with Sara alive or dead.");
    }

    private static void verifyEarlyWallPriority() throws Exception {
        for (int stage : List.of(MenelausTrial.LABOR_MOTHERSHIPS, MenelausTrial.LABOR_COMPLETE)) {
            Fixture f = new Fixture(); f.stage(stage, false, true);
            f.global.set("$chief_navigator_drifting_wall_cleared_early_v1", true);
            f.global.set(MenelausTrial.WALL_FRIENDLY, true);
            f.fire("ChiefNavigatorFobIthaca");
            check(f.options.containsKey("chief_navigator_menelaus_early_wall_continue"),
                    "Pending early-Wall acknowledgement takes precedence without an ordinary menu overwriting it");
            check(f.applied.stream().filter(id -> id.startsWith("chiefNavigatorFobIthaca")).count() == 1,
                    "Exactly one Menelaus phase may render per dispatch");
            f.choose("chief_navigator_menelaus_early_wall_continue");
            check(f.options.containsKey(stage == MenelausTrial.LABOR_MOTHERSHIPS
                    ? "chief_navigator_menelaus_labor_one" : "chief_navigator_menelaus_helen_final"),
                    "Acknowledging early Wall returns to the unchanged durable Labor phase");
        }
    }

    private static void copyMemory(Memory source, Memory target) {
        target.clear();
        for (String key : source.getKeys()) {
            float expiry = source.getExpire(key);
            if (expiry < 0f) target.set(key, source.get(key));
            else target.set(key, source.get(key), expiry);
        }
    }

    private static Fixture fork(Fixture source) throws Exception {
        Fixture f = new Fixture();
        copyMemory(source.global, f.global); copyMemory(source.local, f.local); copyMemory(source.entity, f.entity);
        f.options.putAll(source.options); f.availableComponents = source.availableComponents;
        f.plugin = new FobIthacaStationInteraction();
        f.install();
        return f;
    }

    private static String fingerprint(Fixture f) {
        StringBuilder result = new StringBuilder(f.options.keySet().toString());
        for (Memory memory : List.of(f.global, f.local)) {
            for (String key : new TreeSet<>(memory.getKeys())) {
                // Presentation variables and dispatch bookkeeping do not affect
                // graph reachability; retaining them turns harmless loops into
                // an unbounded transcript walk.
                if (key.equals("$option") || key.equals("$fireAllTrigger")
                        || key.startsWith("$chiefNavigatorUpgrade")
                        || key.startsWith("$chiefNavigatorResearch")
                        || key.startsWith("$chiefNavigatorMothership")
                        || key.startsWith("$chiefNavigatorFriendly")
                        || key.startsWith("$chiefNavigatorWallStatus")
                        || key.startsWith("$chiefNavigatorGautamaStatus")) continue;
                result.append('|').append(key).append('=').append(memory.get(key));
            }
        }
        return result.toString();
    }

    /** Walk all selectable first-contact paths using the installed native rules dispatcher. */
    private static void verifyFirstContactTraversal() throws Exception {
        Deque<Fixture> queue = new ArrayDeque<>();
        for (boolean saraDead : List.of(false, true)) {
            Fixture opening = new Fixture();
            opening.global.set("$chief_navigator_sara_dead", saraDead);
            opening.fire("ChiefNavigatorFobIthaca");
            queue.addLast(opening);
        }
        Set<String> seen = new HashSet<>(), selected = new HashSet<>();
        Set<Boolean> completedSaraStates = new HashSet<>();
        while (!queue.isEmpty()) {
            Fixture current = queue.removeFirst();
            if (!seen.add(fingerprint(current))) continue;
            check(seen.size() < 2000, "First-contact routes must remain bounded");
            current.install();
            check(!current.options.isEmpty(),
                    "Every intermediate first-contact state must expose a usable continuation");
            check(!current.global.getBoolean(INTRO) && !MenelausTrial.isAccepted(),
                    "Only the terminal Continue may finish first contact, and it must not accept a Labor");
            check(!current.options.containsKey("chief_navigator_menelaus_first_need")
                            && !current.options.containsKey("chief_navigator_menelaus_first_sinni_request")
                            && !current.options.containsKey("chief_navigator_menelaus_first_quiet_watch")
                            && !current.options.containsKey("chief_navigator_menelaus_first_onslaught_3"),
                    "Removed choices must not reappear in the authored introduction");
            if (current.options.containsKey("chief_navigator_menelaus_first_losing")) {
                check(current.options.size() == 1,
                        "The strategic display must require the losing/Gautama explanation");
            }
            if (current.options.containsKey("chief_navigator_menelaus_first_reception_name")) {
                check(current.options.get("chief_navigator_menelaus_first_reception_name")
                                .equals("\"Captain Avery Kestrel.\""),
                        "Reception must render the live player's full name after initializing its native memory tokens: "
                                + current.options.get("chief_navigator_menelaus_first_reception_name"));
            }
            if (current.options.containsKey("chief_navigator_menelaus_first_need_accept_direct")) {
                String transcript = String.join("\n", current.history);
                int gautama = transcript.indexOf("For two hundred and forty-six cycles");
                int cryo = transcript.indexOf("reactivated Task Force Spartan from cryosuspension");
                int offer = transcript.indexOf("These are my Labors.");
                check(gautama >= 0 && cryo > gautama && offer > cryo,
                        "Every offer/accept path must first explain Gautama and Spartan cryosuspension");
            }
            for (String choice : current.options.keySet()) {
                Fixture next = fork(current);
                next.history.addAll(current.history);
                next.choose(choice);
                selected.add(choice);
                if (choice.equals("chief_navigator_menelaus_first_finish")) {
                    check(next.global.getBoolean(INTRO)
                                    && next.global.getBoolean("$chief_navigator_menelaus_intro_shown_v1")
                                    && next.global.getExpire(INTRO) == -1f
                                    && !MenelausTrial.isAccepted()
                                    && next.plugin instanceof FobIthacaStationInteraction,
                            "The terminal Continue durably completes the introduction and opens the station without accepting Labor I");
                    completedSaraStates.add(next.global.getBoolean("$chief_navigator_sara_dead"));
                    String transcript = String.join("\n", next.history);
                    if (next.global.getBoolean("$chief_navigator_sara_dead")) {
                        check(!transcript.contains("Sara rises and checks her sidearm.")
                                        && !transcript.contains("Sara's pistol clears its holster"),
                                "Sara must not act in any post-Kshaya first-contact branch");
                        check(transcript.contains("Yvan rises and checks his sidearm"),
                                "Yvan must escort the player when Sara is dead");
                    } else {
                        check(transcript.contains("Sara rises and checks her sidearm."),
                                "Sara's living first-contact branch must retain her escort exchange");
                    }
                } else {
                    check(!next.global.getBoolean(INTRO) && !MenelausTrial.isAccepted(),
                            "Intermediate first-contact choices must not commit quest progression: " + choice);
                    check(next.dismissals == 0 && next.directoryOpens == 0,
                            "First contact must remain open until its station handoff: " + choice);
                    queue.addLast(next);
                }
            }
        }
        check(completedSaraStates.equals(Set.of(false, true)),
                "First contact must finish with either Sara continuity state");
        check(selected.containsAll(Set.of(
                        "chief_navigator_menelaus_first_sinni_stay",
                        "chief_navigator_menelaus_first_sinni_assume",
                        "chief_navigator_menelaus_first_sinni_ready",
                        "chief_navigator_menelaus_first_losing",
                        "chief_navigator_menelaus_first_need_mercenary",
                        "chief_navigator_menelaus_first_need_authority",
                        "chief_navigator_menelaus_first_need_refuse",
                        "chief_navigator_menelaus_first_need_return",
                        "chief_navigator_menelaus_first_finish")),
                "Traversal must exercise every opening, mandatory explanation, offer follow-up, and station handoff");
        System.out.println("First contact traversed " + seen.size() + " native dialogue states and "
                + selected.size() + " distinct choices, including both Sara continuity states.");
    }

    /** Explore every authored selectable route, including question and service loops. */
    private static void verifyBranchTraversal() throws Exception {
        Deque<Fixture> queue = new ArrayDeque<>();
        Fixture opening = new Fixture(); opening.fire("ChiefNavigatorFobIthaca"); queue.add(opening);
        Fixture openingWithoutSara = new Fixture();
        openingWithoutSara.global.set("$chief_navigator_sara_dead", true);
        openingWithoutSara.fire("ChiefNavigatorFobIthaca"); queue.add(openingWithoutSara);
        Fixture offer = new Fixture(); offer.global.set(INTRO, true);
        offer.fire("ChiefNavigatorFobIthaca"); queue.add(offer);
        for (int stage : List.of(MenelausTrial.LABOR_MOTHERSHIPS, MenelausTrial.LABOR_RESEARCH,
                MenelausTrial.LABOR_WALL, MenelausTrial.LABOR_SENSOR,
                MenelausTrial.LABOR_GAUTAMA, MenelausTrial.LABOR_COMPLETE)) {
            for (boolean complete : List.of(false, true)) {
                for (boolean briefed : List.of(false, true)) {
                    Fixture f = new Fixture(); f.stage(stage, complete, briefed);
                    f.fire("ChiefNavigatorFobIthaca"); queue.add(f);
                }
            }
        }
        Set<String> seen = new HashSet<>(), selected = new HashSet<>();
        while (!queue.isEmpty()) {
            Fixture current = queue.removeFirst();
            if (!seen.add(fingerprint(current))) continue;
            check(seen.size() < 5000, "Authored graph traversal must remain bounded");
            for (String choice : current.options.keySet()) {
                // Station services and the native directory use their own shell,
                // already covered by FobIthacaDirectoryReturnRegression.
                if (choice.equals(DIRECTORY) || choice.equals("chief_navigator_fob_ithaca_directory")
                        || choice.equals("chief_navigator_fob_ithaca_fleet")
                        || choice.equals("chief_navigator_fob_ithaca_storage")
                        || choice.equals("chief_navigator_fob_ithaca_refit")
                        || choice.equals("chief_navigator_fob_ithaca_station_leave")) continue;
                Fixture next = fork(current);
                next.choose(choice); selected.add(choice);
                if (next.dismissals == 0 && next.directoryOpens == 0) queue.addLast(next);
            }
        }
        check(selected.contains("chief_navigator_menelaus_labor_one_accept")
                        && selected.contains("chief_navigator_menelaus_report_motherships")
                        && selected.contains("chief_navigator_menelaus_report_research")
                        && selected.contains("chief_navigator_menelaus_report_sensor")
                        && selected.contains("chief_navigator_menelaus_accept_final")
                        && selected.contains("chief_navigator_menelaus_labor_four_report_eating")
                        && selected.contains("chief_navigator_menelaus_labor_four_report_destroy")
                        && selected.contains("chief_navigator_fob_ithaca_debrief_leave")
                        && selected.contains("chief_navigator_menelaus_helen_end"),
                "Full graph traversal must exercise every Labor handoff and the final Helen ending; selected " + selected);
        System.out.println("Traversed " + seen.size() + " authored dialogue states and " + selected.size() + " distinct choices.");
    }

    private static final String LABOR_TWO_BRIEFED =
            "$chief_navigator_menelaus_labor_two_briefed";
    private static final String LABOR_TWO_PREFIX = "chief_navigator_menelaus_labor_two_";

    private static void laborTwoAutoPages(Fixture f) {
        Set<String> visited = new HashSet<>();
        while (f.options.size() == 1) {
            String choice = f.options.keySet().iterator().next();
            if (!choice.startsWith("chief_navigator_auto_page_")) return;
            check(visited.add(choice) && visited.size() < 20,
                    "Labor II pagination must terminate without repeating a page");
            f.choose(choice);
        }
    }

    private static Fixture laborTwoContact(boolean briefed) throws Exception {
        Fixture f = new Fixture();
        f.stage(MenelausTrial.LABOR_RESEARCH, false, briefed);
        f.plugin = new FobIthacaContactInteraction(f.person);
        f.fire("ChiefNavigatorFobIthaca");
        laborTwoAutoPages(f);
        return f;
    }

    private static void laborTwoHub(Fixture f) {
        check(f.options.keySet().containsAll(Set.of(LABOR_TWO_PREFIX + "active", UPGRADE,
                        LABOR_TWO_PREFIX + "repair", LABOR_TWO_PREFIX + "leave")),
                "Every Labor II branch must return to its operational hub: " + f.options);
        check(!f.options.containsKey(LABOR_TWO_PREFIX + "understood")
                        && !f.options.containsKey(LABOR_TWO_PREFIX + "accept"),
                "The active hub must not replay briefing acknowledgement");
        check(f.global.getBoolean(LABOR_TWO_BRIEFED),
                "The active Labor II hub must preserve explicit acknowledgement");
    }

    private static long laborTwoIntroCount(Fixture f) {
        return f.history.stream().filter(text -> text.contains("Your first Labor was successful.")).count();
    }

    private static void verifyLaborTwoDialogue() throws Exception {
        for (List<String> questionOrder : List.of(List.of("all", "what"), List.of("what", "all"))) {
            Fixture f = laborTwoContact(false);
            check(laborTwoIntroCount(f) == 1 && !f.global.getBoolean(LABOR_TWO_BRIEFED)
                            && !f.options.containsKey(UPGRADE),
                    "Reading the opening must not acknowledge Labor II or expose upgrades");
            for (String topic : questionOrder) {
                f.choose(LABOR_TWO_PREFIX + topic);
                laborTwoAutoPages(f);
                check(f.options.containsKey(LABOR_TWO_PREFIX + "understood")
                                && !f.options.containsKey(LABOR_TWO_PREFIX + topic)
                                && laborTwoIntroCount(f) == 1
                                && !f.global.getBoolean(LABOR_TWO_BRIEFED),
                        "Briefing questions return only remaining choices without replaying intro");
            }
            f.choose(LABOR_TWO_PREFIX + "understood");
            check(f.global.getBoolean(LABOR_TWO_BRIEFED)
                            && f.global.getExpire(LABOR_TWO_BRIEFED) == -1f,
                    "Understood must durably acknowledge the Labor before its closing Continue");
            check(f.options.keySet().equals(Set.of(LABOR_TWO_PREFIX + "accept"))
                            && f.options.get(LABOR_TWO_PREFIX + "accept").equals("Continue."),
                    "The final briefing response keeps one ordinary Continue");
            f.settle();
            Fixture interrupted = new Fixture();
            copyMemory(f.global, interrupted.global);
            interrupted.fire("ChiefNavigatorFobIthaca");
            laborTwoHub(interrupted);
            check(laborTwoIntroCount(interrupted) == 0,
                    "Reopening after Understood skips the completed introduction even before Continue");
            f.install();
            f.choose(LABOR_TWO_PREFIX + "accept");
            laborTwoHub(f);
            check(laborTwoIntroCount(f) == 1, "Closing Continue must not replay the introduction");
            f.choose(LABOR_TWO_PREFIX + "active");
            laborTwoAutoPages(f);
            laborTwoHub(f);
            check(laborTwoIntroCount(f) == 1,
                    "Status returns to the hub without replaying the accepted briefing");
        }

        for (String response : List.of("many", "transfer", "destroy")) {
            Fixture f = laborTwoContact(true);
            f.choose(LABOR_TWO_PREFIX + "cryo");
            laborTwoAutoPages(f);
            check(!f.local.getBoolean("$chiefNavigatorMenelausL2AskedCryo"),
                    "An interrupted cryosuspension exchange must remain available");
            f.choose(LABOR_TWO_PREFIX + "gautama");
            laborTwoAutoPages(f);
            check(f.options.keySet().equals(Set.of(LABOR_TWO_PREFIX + "gautama_many",
                            LABOR_TWO_PREFIX + "gautama_transfer", LABOR_TWO_PREFIX + "gautama_destroy")),
                    "All three authored Gautama answers must remain available");
            f.choose(LABOR_TWO_PREFIX + "gautama_" + response);
            laborTwoAutoPages(f);
            laborTwoHub(f);
            check(f.local.getBoolean("$chiefNavigatorMenelausL2AskedCryo")
                            && !f.options.containsKey(LABOR_TWO_PREFIX + "cryo")
                            && laborTwoIntroCount(f) == 0,
                    "Each Gautama answer completes its topic and returns to the existing hub");
        }
        for (String response : List.of("why", "sinni")) {
            Fixture f = laborTwoContact(true);
            f.choose(LABOR_TWO_PREFIX + "helen");
            laborTwoAutoPages(f);
            check(!f.local.getBoolean("$chiefNavigatorMenelausL2AskedHelen")
                            && f.options.keySet().equals(Set.of(LABOR_TWO_PREFIX + "helen_why",
                                    LABOR_TWO_PREFIX + "helen_sinni")),
                    "Helen's two answers must be available before completion");
            f.choose(LABOR_TWO_PREFIX + "helen_" + response);
            laborTwoAutoPages(f);
            laborTwoHub(f);
            check(f.local.getBoolean("$chiefNavigatorMenelausL2AskedHelen")
                            && !f.options.containsKey(LABOR_TWO_PREFIX + "helen")
                            && laborTwoIntroCount(f) == 0,
                    "Both Helen answers complete their topic and return to the existing hub");
        }
        Fixture history = laborTwoContact(true);
        history.choose(LABOR_TWO_PREFIX + "collapse");
        laborTwoAutoPages(history);
        laborTwoHub(history);
        check(history.local.getBoolean("$chiefNavigatorMenelausL2AskedCollapse")
                        && !history.options.containsKey(LABOR_TWO_PREFIX + "collapse"),
                "Collapse history completes through its authored pagination");
        history.settle();
        Fixture revisit = new Fixture();
        copyMemory(history.global, revisit.global);
        revisit.fire("ChiefNavigatorFobIthaca");
        laborTwoHub(revisit);
        check(laborTwoIntroCount(revisit) == 0
                        && revisit.options.containsKey(LABOR_TWO_PREFIX + "collapse"),
                "New contact preserves acceptance while making optional local topics available again");

        Fixture services = laborTwoContact(true);
        int[] repairs = {0};
        float[] cr = {.15f};
        FleetMemberStatusAPI status = mock(FleetMemberStatusAPI.class, (name, values) -> {
            if (name.equals("repairFully")) repairs[0]++;
            return null;
        });
        RepairTrackerAPI repair = mock(RepairTrackerAPI.class, (name, values) -> {
            if (name.equals("getCR")) return cr[0];
            if (name.equals("getMaxCR")) return .7f;
            if (name.equals("setCR")) cr[0] = (float) values[0];
            return null;
        });
        services.playerMembers.add(mock(FleetMemberAPI.class, (name, values) ->
                name.equals("getStatus") ? status : name.equals("getRepairTracker") ? repair : null));
        services.choose(LABOR_TWO_PREFIX + "repair");
        laborTwoHub(services);
        check(repairs[0] == 1 && cr[0] == .7f,
                "The hub repair option must execute native repair and restore maximum CR");
        services.choose(UPGRADE);
        check(services.options.containsKey("chief_navigator_fob_ithaca_upgrades_back")
                        && !services.options.containsKey("chief_navigator_fob_ithaca_upgrades_install"),
                "An empty ledger must keep Back without offering nonexistent cargo");
        services.choose("chief_navigator_fob_ithaca_upgrades_back");
        laborTwoHub(services);
        check(MenelausTrial.getResearchObjectiveTarget() == 4,
                "The dialogue revision must preserve the four-distinct-upgrade objective");
        for (int component = 0; component < 4; component++) {
            services.availableMask = 1 << component;
            services.choose(UPGRADE);
            services.choose("chief_navigator_fob_ithaca_upgrades_install");
            check(services.componentRemovals == component + 1 && services.availableMask == 0
                            && MenelausTrial.getResearchObjectiveProgress() == component + 1,
                    "Each physical component must be consumed once and count as a distinct installation");
            check(!services.options.containsKey("chief_navigator_fob_ithaca_upgrades_install"),
                    "An installed component cannot be installed repeatedly");
            services.choose("chief_navigator_fob_ithaca_upgrades_back");
            if (component < 3) laborTwoHub(services);
            if (component == 0) {
                services.availableMask = 1;
                services.choose(UPGRADE);
                check(!services.options.containsKey("chief_navigator_fob_ithaca_upgrades_install")
                                && MenelausTrial.getResearchObjectiveProgress() == 1
                                && services.componentRemovals == 1 && services.availableMask == 1,
                        "A duplicate of an installed component must not be consumed or count again");
                services.choose("chief_navigator_fob_ithaca_upgrades_back");
                laborTwoHub(services);
            }
        }
        check(services.options.containsKey("chief_navigator_menelaus_report_research")
                        && !MenelausTrial.isLaborReported(MenelausTrial.LABOR_RESEARCH),
                "Fourth installation opens the existing report without auto-committing completion");
        Fixture leaving = laborTwoContact(true);
        leaving.choose(LABOR_TWO_PREFIX + "leave");
        check(leaving.directoryOpens == 1 && leaving.dismissals == 0,
                "Labor II Leave must return the owned contact to Ithaca's native directory");
    }

    public static void main(String[] args) throws Exception {
        SectorAPI oldSector = Global.getSector(); FactoryAPI oldFactory = Global.getFactory();
        SettingsAPI oldSettings = Global.getSettings();
        try {
            Global.setSettings(mock(SettingsAPI.class, (name, values) -> {
                if (!name.equals("getColor")) return null;
                if (values[0].equals("textFriendColor")) return Color.GREEN;
                if (values[0].equals("textEnemyColor")) return Color.RED;
                return Color.WHITE;
            }));
            initializeExpressions(); readRules();
            if (Arrays.asList(args).contains("--labor-four-debrief")) {
                LaborFourDebriefNativeRegression.verify();
                verifyVictoryDebrief();
                System.out.println("PASS: native Labor IV debrief, all converging branches, explicit Labor V acceptance, Kleon replies and victory departure.");
                return;
            }
            if (Arrays.asList(args).contains("--voss")) {
                Fixture early = new Fixture();
                early.stage(MenelausTrial.LABOR_WALL, true, false);
                early.global.set(HegemonyExpeditionQuest.DEFEATED, true);
                early.fire("ChiefNavigatorFobIthaca");
                check(early.applied.contains("chiefNavigatorHefEarlyWallReport")
                        && !early.applied.contains("chiefNavigatorHegemonyIthacaArrival")
                        && early.global.getBoolean(REPORTED + "iii_reported_v1")
                        && MenelausTrial.getCurrentLaborStage() == MenelausTrial.LABOR_SENSOR,
                        "an early HEF victory goes straight from the Wall report to Labor IV");
                verifyWallHandoff();
                verifyVossConfrontation(true);
                verifyVossConfrontation(false);
                System.out.println("PASS: 324 native Voss paths across reputation, Sara continuity and all response aliases; early and ordinary Wall entry, pagination, aftermath highlight and Labor IV handoff ("
                        + pagesVisited + " authored rules executed).");
                return;
            }
            if (Arrays.asList(args).contains("--labor-two")) {
                verifyLaborTwoDialogue();
                System.out.println("PASS: native Labor II acknowledgement, all optional branches, services, four distinct installations, revisits and directory return ("
                        + pagesVisited + " authored rules executed).");
                return;
            }
            if (Arrays.asList(args).contains("--first-contact-guards")) {
                verifyFirstContactGuardOrders();
                System.out.println("PASS: every shuttle path requires the correct living guard's explicit assignment.");
                return;
            }
            if (Arrays.asList(args).contains("--first-contact")) {
                verifyFirstContactGuardOrders();
                verifyFirstContactTraversal();
                verifyUnifiedHelenTopic();
                verifyDurableIntroAndBriefings();
                verifyAcceptedLegacyContactWithoutMarker();
                verifyNestedOptionGroups();
                System.out.println("PASS: first-contact native routing, bodyguard continuity, durable completion, and legacy contact access ("
                        + pagesVisited + " authored rules executed).");
                return;
            }
            verifyFirstContactGuardOrders();
            verifyFirstContactTraversal();
            verifyMenuVisibility(); verifyContactEntryAndReports(); verifyUnifiedHelenTopic();
            verifyUpgradeLedgerHighlights();
            verifyVossAftermathHighlight();
            verifySinniIdentityRoutes();
            verifyVictoryDebrief();
            verifyDurableIntroAndBriefings(); verifyInterruptedTopics();
            verifyAcceptedLegacyContactWithoutMarker();
            verifyNestedOptionGroups(); verifyEarlyWallPriority();
            verifyBranchTraversal();
            System.out.println("PASS: Menelaus parsed rules, native expressions/expiry, preacceptance reopen, all-stage contact access, Labor I report, upgrade gate, and interrupted topics ("
                    + pagesVisited + " authored rules executed).");
        } finally { Global.setSector(oldSector); Global.setFactory(oldFactory); Global.setSettings(oldSettings); }
    }
}
