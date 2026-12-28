package chiefnavigator.quest;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.SettingsAPI;
import com.fs.starfarer.api.campaign.*;
import com.fs.starfarer.api.characters.ImportantPeopleAPI;
import com.fs.starfarer.api.characters.OfficerDataAPI;
import com.fs.starfarer.api.characters.PersonAPI;
import com.fs.starfarer.api.combat.*;
import com.fs.starfarer.api.fleet.FleetMemberAPI;
import com.fs.starfarer.api.mission.*;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import org.codehaus.janino.SimpleCompiler;
import org.lwjgl.util.vector.Vector2f;
import static chiefnavigator.quest.HefBattleEventRegression.mock;

/** Exercise the loose mission and the campaign entry point against the same combat stand-in. */
public final class PeregriniAsteroidRegression {
    static final String MISSION = "chief_navigator_asteroid_ambush_test";
    static int checks;
    static void check(boolean ok, String what) {
        if (!ok) throw new AssertionError(what);
        checks++;
    }

    record Shot(ShipAPI source, String weapon, Vector2f point, Vector2f velocity) {}
    record Alert(CombatEntityAPI rock, Vector2f pos, String label) {}

    static final class Fight {
        final List<CombatEntityAPI> rocks = new ArrayList<>();
        final List<ShipAPI> ships = new ArrayList<>();
        final List<Shot> shots = new ArrayList<>();
        final List<Alert> alerts = new ArrayList<>();
        final List<String> messages = new ArrayList<>();
        BattleAPI battle;
        boolean failedSpawn;
        final CombatUIAPI ui = mock(CombatUIAPI.class, (n,a) -> {
            if (n.equals("addMessage")) {
                Object[] parts = (Object[])a[1];
                messages.add(parts[1] + "" + parts[3]);
            }
            return null;
        });
        final List<CombatEntityAPI> locks = new ArrayList<>();
        final Vector2f playerPos = new Vector2f();
        boolean paused, over, phased, removed;
        EveryFrameCombatPlugin plugin;
        final ShipAPI player = ship(0, "player", false);
        final ShipAPI enemy = ship(1, "patrol", false);
        final CombatEngineAPI engine = mock(CombatEngineAPI.class, (n,a) -> {
            switch (n) {
                case "isPaused": return paused;
                case "isCombatOver": return over;
                case "isInCampaign": return battle != null;
                case "getCombatUI": return ui;
                case "addFloatingTextAlways":
                    alerts.add(new Alert((CombatEntityAPI)a[4], (Vector2f)a[0], (String)a[1]));
                    break;
                case "getMapWidth": case "getMapHeight": return 10000f;
                case "getShips": return ships;
                case "getPlayerShip": return player;
                case "getAsteroids": return rocks;
                case "isEntityInPlay": return ships.contains(a[0]) || rocks.contains(a[0]);
                case "addPlugin": install((EveryFrameCombatPlugin)a[0]); break;
                case "removePlugin": removed = a[0] == plugin; break;
                case "spawnProjectile":
                    if (failedSpawn) return null;
                    shots.add(new Shot((ShipAPI)a[0], (String)a[2], (Vector2f)a[3], (Vector2f)a[5]));
                    GuidedMissileAI ai = mock(GuidedMissileAI.class, (m,b) -> {
                        if (m.equals("setTarget")) locks.add((CombatEntityAPI)b[0]);
                        return null;
                    });
                    return mock(MissileAPI.class, (m,b) -> m.equals("getAI") ? ai : null);
            }
            return null;
        });
        Fight() { ships.add(player); ships.add(enemy); }
        ShipAPI ship(int side, String id, boolean fighter) {
            return mock(ShipAPI.class, (n,a) -> switch(n) {
                case "getOwner" -> side;
                case "getLocation" -> playerPos;
                case "getCollisionRadius" -> 100f;
                case "getFleetMemberId" -> id;
                case "isAlive" -> true;
                case "isPhased" -> side == 0 && phased;
                case "isFighter" -> fighter;
                default -> null;
            });
        }
        CombatEntityAPI rock(float x, float y) {
            return rock(x, y, 32f);
        }
        CombatEntityAPI rock(float x, float y, float radius) {
            Vector2f loc = new Vector2f(x, y);
            CombatEntityAPI rock = mock(CombatEntityAPI.class, (n,a) -> switch(n) {
                case "getLocation" -> loc;
                case "getVelocity" -> new Vector2f(35,0);
                case "getCollisionRadius" -> radius;
                case "getCollisionClass" -> CollisionClass.ASTEROID;
                default -> null;
            });
            rocks.add(rock);
            return rock;
        }
        void install(EveryFrameCombatPlugin p) {
            check(plugin == null, "one plugin");
            plugin = p;
            p.init(engine);
        }
        void advance(float time) { if (!removed) plugin.advance(time, List.of()); }
        void campaign(String faction) {
            FleetMemberAPI member = mock(FleetMemberAPI.class, (n,a) -> n.equals("getId") ? "patrol" : null);
            FleetDataAPI data = mock(FleetDataAPI.class, (n,a) -> n.equals("getMembersListCopy") ? List.of(member) : null);
            FactionAPI side = mock(FactionAPI.class, (n,a) -> n.equals("getId") ? faction : null);
            CampaignFleetAPI fleet = mock(CampaignFleetAPI.class, (n,a) -> switch(n) {
                case "getFleetData" -> data;
                case "getFaction" -> side;
                default -> null;
            });
            battle = mock(BattleAPI.class, (n,a) -> n.equals("getNonPlayerSide") ? List.of(fleet) : null);
            PeregriniAsteroidAmbush.addIfNeeded(engine, battle);
        }
    }

    static void mission() throws Exception {
        Fight f = new Fight();
        Path dir = Path.of("data/missions", MISSION);
        SimpleCompiler compiler = new SimpleCompiler();
        compiler.setParentClassLoader(PeregriniAsteroidRegression.class.getClassLoader());
        compiler.cook(Files.readString(dir.resolve("MissionDefinition.java")));
        MissionDefinitionPlugin mission = (MissionDefinitionPlugin) compiler.getClassLoader()
                .loadClass("data.missions." + MISSION + ".MissionDefinition").getConstructor().newInstance();
        int[] count = new int[3];
        mission.defineMission(mock(MissionDefinitionAPI.class, (n,a) -> {
            if (n.equals("addPlugin")) f.install((EveryFrameCombatPlugin)a[0]);
            if (n.equals("addAsteroidField")) count[2] += (Integer)a[6];
            if (n.equals("addToFleet")) count[a[0]==FleetSide.PLAYER ? 0 : 1]++;
            return null;
        }));
        check(count[0]==4 && count[1]==3 && count[2]>0, "both fleets and belt");
        check(f.plugin instanceof PeregriniAsteroidAmbush, "mission uses campaign implementation");
        f.rock(950,0); f.rock(-950,0); f.rock(0,950);
        f.paused=true; f.advance(50); f.paused=false;
        f.advance(4); check(f.shots.isEmpty(), "paused time excluded");
        Set<CombatEntityAPI> used = new HashSet<>();
        for (int i=0;i<3;i++) {
            f.advance(5);
            int start=i*4;
            check(f.shots.size()==start+2, "two initial missiles");
            Shot first=f.shots.get(start);
            CombatEntityAPI origin=f.rocks.stream().filter(r ->
                    Vector2f.sub(r.getLocation(),first.point(),null).length()<75f).findFirst().orElseThrow();
            check(used.add(origin), "new rock per salvo");
            check(f.alerts.size() == i*2+1 && f.alerts.get(i*2).rock() == origin
                    && f.alerts.get(i*2).label().equals("HIMARS launch!"), "One Sabot label on the firing rock");
            float x = f.alerts.get(i*2).pos().x;
            origin.getLocation().x += 70f;
            f.advance(1.9f); check(f.shots.size()==start+2, "torpedoes delayed");
            f.advance(0.11f);
            Alert second = f.alerts.get(i*2+1);
            check(f.alerts.size() == i*2+2 && second.rock() == origin && second.pos().x == x+70f
                    && second.label().equals("HIMARS torpedoes!"), "One label at the moving Atropos launcher");
            for(int j=0;j<4;j++) {
                Shot s=f.shots.get(start+j);
                check(s.source()==f.enemy && s.weapon().equals(j<2 ? "sabot":"atropos"), "owner and weapon");
                check(f.locks.get(start+j)==f.player && s.velocity().x==35f, "guidance and drift");
                if (j>=2) {
                    float d=Vector2f.sub(origin.getLocation(),s.point(),null).length();
                    check(d>56f && d<75f, "launch clears moving rock");
                }
            }
        }
        check(f.removed && f.shots.size()==12, "ambush ends after three rocks");
    }

    static void singleWave(float radius, int count, String label) {
        Fight f = new Fight();
        f.campaign(PeregriniFleets.TEMPLATE_FACTION);
        CombatEntityAPI origin = f.rock(950, 0, radius);
        f.advance(5);
        check(f.shots.size() == count, "initial shot count at radius " + radius);
        check(f.alerts.size() == 1 && f.alerts.get(0).rock() == origin
                && f.alerts.get(0).label().equals(label), "one label on the correct rock");
        for (int i = 0; i < count; i++) {
            Shot shot = f.shots.get(i);
            check(shot.weapon().equals("atropos") && shot.source() == f.enemy, "Peregrinus torpedo");
            check(f.locks.get(i) == f.player && shot.velocity().x == 35f, "torpedo guidance and drift");
            check(shot.point().x < 950 - radius, "torpedo clears the rock");
        }
        if (count == 1) check(f.shots.get(0).point().y == 0, "single shot centered");
        else {
            float separation = Math.abs(f.shots.get(0).point().y - f.shots.get(1).point().y);
            check(Math.abs(separation - 36f) < 0.001f, "separate rails, got " + separation);
        }
        f.advance(2);
        f.advance(5);
        check(f.shots.size() == count && f.alerts.size() == 1, "no follow-up or reuse at radius " + radius);
    }

    static void mixedField() {
        Fight f = new Fight();
        f.campaign(PeregriniFleets.TEMPLATE_FACTION);
        f.rock(950, 0, 8f);
        f.advance(5);
        check(f.shots.size() == 1 && !f.removed, "MANPAD uses one rock");
        f.rock(0, 950, 25f);
        f.advance(5);
        check(f.shots.size() == 3 && f.shots.get(1).weapon().equals("sabot")
                && f.shots.get(2).weapon().equals("sabot"), "HIMARS starts at radius 25");
        f.advance(2);
        check(f.shots.size() == 5 && f.shots.get(3).weapon().equals("atropos")
                && f.shots.get(4).weapon().equals("atropos"), "HIMARS second wave");
        f.rock(-950, 0, 20f);
        f.advance(5);
        check(f.removed && f.shots.size() == 7 && f.alerts.size() == 4, "third launcher ends mixed ambush");
    }

    static void warnings() throws Exception {
        Global.setSettings(mock(SettingsAPI.class, (n,a) -> n.equals("getColor") ? java.awt.Color.WHITE : null));
        HefChatterRegression.lines(SinniAmbushWarning.TRIGGER, SinniAmbushWarning.class, Set.of());
        var rules = Global.getSector().getRules();
        var memory = new com.fs.starfarer.campaign.rules.Memory();
        memory.set(SinniBarEvent.STARTED, true);
        PersonAPI sinni = mock(PersonAPI.class, (n,a) -> null);
        boolean[] aboard = {true};
        ImportantPeopleAPI people = mock(ImportantPeopleAPI.class, (n,a) ->
                n.equals("getPerson") && SinniContact.PERSON_ID.equals(a[0]) ? sinni : null);
        FleetDataAPI roster = mock(FleetDataAPI.class, (n,a) ->
                n.equals("getOfficerData") && a[0] == sinni && aboard[0]
                        ? mock(OfficerDataAPI.class, (m,b) -> null) : null);
        CampaignFleetAPI player = mock(CampaignFleetAPI.class, (n,a) -> n.equals("getFleetData") ? roster : null);
        Global.setSector(mock(SectorAPI.class, (n,a) -> switch (n) {
            case "getRules" -> rules;
            case "getImportantPeople" -> people;
            case "getPlayerFleet" -> player;
            case "getMemoryWithoutUpdate" -> memory;
            default -> null;
        }));
        List<String> warning = List.of("Sinni: \"Enemy personnel on the asteroids! Watch for ManPADs and Self-Propelled Launchers!\"");
        Fight clear = new Fight();
        clear.campaign(PeregriniFleets.TEMPLATE_FACTION);
        clear.advance(6);
        check(clear.messages.isEmpty(), "No asteroids, no warning");
        for (int i=0; i<4; i++) {
            aboard[0] = i != 2;
            List<String> expected = aboard[0] ? warning : List.of();
            Fight f = new Fight();
            f.campaign(PeregriniFleets.TEMPLATE_FACTION);
            f.rock(950,0); f.rock(-950,0);
            f.paused = true;
            f.advance(10);
            check(f.messages.isEmpty(), "Wait through deployment");
            f.paused = false;
            f.advance(2);
            check(f.messages.equals(expected) && f.shots.isEmpty(), "First and repeat alerts precede contact");
            f.advance(3); f.advance(2); f.advance(5); f.advance(2);
            check(f.alerts.size() == 4 && f.messages.equals(expected), "Four launch alerts but one sensor call");
            Fight pursuit = new Fight();
            pursuit.battle = f.battle;
            PeregriniAsteroidAmbush.addIfNeeded(pursuit.engine, pursuit.battle);
            pursuit.rock(3000,0); pursuit.advance(2);
            check(pursuit.messages.equals(expected) && pursuit.shots.isEmpty(), "New field, even if out of range");
            check(SinniAmbushWarning.say(f.engine, SinniAmbushWarning.JUMP) == aboard[0], "Jump warning without cipher");
            if (aboard[0]) check(f.messages.get(1).equals("Sinni: \"Transverse jump, Captain! Five seconds!\""), "Jump warning");
        }
    }

    public static void main(String[] args) throws Exception {
        mission();
        singleWave(9.99f, 1, "MANPADs launch!");
        singleWave(10f, 2, "Twin torpedo launch!");
        singleWave(24.99f, 2, "Twin torpedo launch!");
        mixedField();
        Fight other=new Fight();
        other.campaign("hegemony");
        check(other.plugin==null, "ordinary fleet");
        Fight empty=new Fight();
        empty.campaign(PeregriniFleets.TEMPLATE_FACTION);
        empty.advance(5);
        check(empty.removed && empty.shots.isEmpty(), "empty maps");
        for (String stop : List.of("rock","target","phase","range","source","over")) {
            Fight f=new Fight();
            f.campaign(PeregriniFleets.TEMPLATE_FACTION);
            f.rock(200,0); f.rock(3000,0);
            f.advance(5); check(f.shots.isEmpty(),"range limits");
            CombatEntityAPI rock=f.rock(0,-970);
            f.ships.remove(f.enemy);
            f.ships.add(f.ship(1,"ally",false));
            f.advance(1); check(f.shots.isEmpty(),"other faction cannot launch");
            f.ships.add(f.enemy);
            f.advance(1); check(f.shots.size()==2,"campaign launch");
            switch(stop) {
                case "rock" -> f.rocks.remove(rock);
                case "target" -> f.ships.remove(f.player);
                case "phase" -> f.phased=true;
                case "range" -> f.playerPos.y=1200f;
                case "source" -> f.ships.remove(f.enemy);
                case "over" -> f.over=true;
            }
            f.advance(2);
            check(f.shots.size()==2,"cancel follow-up: "+stop);
            check(f.alerts.size()==1,"No false torpedo label: "+stop);
        }
        warnings();
        System.out.println("PASS PeregriniAsteroidRegression ("+checks+" checks)");
    }
}
