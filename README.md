# Chief Navigator

**Starsector RC10 hotfix (0.6.7.1):** Starsector 0.98.5a-RC10 changed how Threat ships are constructed. Gautama's reincarnation, Ungaikyo's reflections and Tetsu Kannon's factory now use the new construction call, which fixes the crash when Gautama is destroyed in the final Labor. This version requires Starsector 0.98.5a-RC10. See the [0.6.7.1 release notes](docs/RELEASE_NOTES_0.6.7.1.md).

**Sinni's vignettes update (0.6.7):** Sinni's black hole, neutron star, white dwarf, main-sequence, giant and trinary scenes are rewritten, each with an illustration credited below it, and One More Horizon has a new closing scene. Every vignette reward is larger: Main Sequence now pays Gramato Sales income, Trinary lowers survey cost, a giant-star system sends pirates after you with a pristine Kite as the prize, and One More Horizon gives +2 base Burn. See the [0.6.7 release notes](docs/RELEASE_NOTES_0.6.7.md).

**Hyperspace burn and Sanzu update (0.6.6):** Completing One More Horizon now lets your fleet's burn exceed 20 in hyperspace, up to 30. Ithaca's wall modules stay in place, Sanzu's clouds render about twice as fast with an optional LunaLib switch to turn them off, and Sinni's nebula vignette is a new scene ending with a NASA nebula image. See the [0.6.6 release notes](docs/RELEASE_NOTES_0.6.6.md).

**Campaign upkeep fix (0.6.5):** After Ungaikyo is defeated, the leftover-encounter cleanup stops once a pass finds nothing left, and FOB Ithaca's Spartan guard upkeep runs once per campaign tick instead of once per Lacedaemon patrol. See the [0.6.5 release notes](docs/RELEASE_NOTES_0.6.5.md).

**Campaign performance update (0.6.4):** Background campaign work now uses cached lookups and relevant events for research tracking, objective markers, fleet repairs and replacement scheduling. Sinni checks for vignettes once per second; overlapping systems offer an unfinished matching category. One More Horizon lists the categories to discover without recommending destinations. Research components remain in cargo until installed through dialogue. See the [0.6.4 release notes](docs/RELEASE_NOTES_0.6.4.md).

**Tetsu Kannon prototype:** In Missions → **Tetsu Kannon Test**, strip three breakaway Threat wall modules from an inert, protected core. The exposed core then wakes up and pursues hostile ships at70 base speed, firing its own weapons and fabricating Exodus Assault Units and stock Fabricators. Its broad1,500-fragment cloud retains the denser center; no engine flares are rendered. Assault priority and separate caps of three Assault Units/three Fabricators include unfinished builds. The original555x502 core pixels,146-point collision outline and twelve gun mounts remain intact; internal `threatxus` IDs remain compatible and new art/code filenames use `threaxus`. Each wall uses the exact supplied513x225 sprite and fourteen stock Threat guns, including two fixed Swarm Launchers; a local200-fragment reserve powers the launchers. The earlier512x224 pixel-only art study and its provenance remain archived. Healthy wall launchers no longer generate false GraphicsLib damage smoke while waiting at their swarm cap. Restart Starsector for the new mission/runtime. See [prototype settings and validation](docs/THREATXUS_PROTOTYPE.md).

**Threat boss systems:** All three Gautama configurations retain native Extraction Protocol. Threatxus uses assault fabrication, while its special units carry Exodus Plague: twin tapered streams, independent jitter, 400 packets per activation, kinetic impacts and Defabricate conversion, with a twenty-second cooldown. The former standalone stream weapon and its old mission remain removed. See [system settings and verification](docs/EXODUS_PLAGUE.md).

**Version 0.6.7.1 (hotfix) — Starsector 0.98.5a-RC10.**

[Download Chief Navigator 0.6.7.1](https://github.com/c4tntnitro-netizen/Chief-Navigator/releases/tag/v0.6.7.1-hotfix).
See the [0.6.7.1 release notes](docs/RELEASE_NOTES_0.6.7.1.md).

**Peerless Skills is optional.** When it is enabled, finishing Menelaus's final Labor debrief grants one Peerless point. Train using **Peerless skills...** above vanilla skill reassignment or **Intel > Contacts > [your character] - Peerless training**. SiC uses the contact route; Menelaus and Sinni do not offer training.

**Onslaught (ITH) prototype:** uses the supplied Ithaca sprite and two built-in naval lasers in the stock TPC hardpoints. Each ship-mounted laser deals 1,000 energy DPS for five seconds, half the fortress laser's base damage. Each laser costs 900 flux per second while firing (1,800 for both). Base cooldown is 30 seconds; the Naval Cycling Regulator reduces it to 12 seconds. Base range is 1,200 units, and beam thickness matches Ithaca's full-size naval lasers. During charge-up, each gun emits thin 100-energy-damage laser bolts (10% of the main beam's 1,000 damage rating), with independently randomized cadence that becomes denser near firing. Charge-up pulses are three times wider, twice their previous visible length at the installed 60-FPS setting, and independently vary in length by up to +/-50%. Their native 6,000-speed length floor is accounted for: width 9, central length 300, random variants from 150 to 450. Charging and firing send teal lightning along both side hulls; the central coaxial arc is removed. Post-fire steam is disabled pending visual rework because the previous plume looked wrong in-game. Installed Macroservos, Naval Cycling Regulator, Caged-Arc Projector, and Abyssal Focusing Lens apply to these lasers; Isa's existing naval package also applies when unlocked. After finishing Menelaus's Labor V debrief, speak to Aias Kleon in FOB Ithaca's comm directory and select **Discuss the Ithaca Onslaught prototype.** Accept the transfer to receive the ship once, or leave it for later. The offer is also available in already-completed saves until claimed.

**Odyssey (Ithaca), Domaindessy prototype:** uses the supplied Domain Odyssey sprite, four fixed wings and built-in Surveying Equipment. Its base air group is two Broadsword wings and two Khopesh wings. Interception Command Matrix replaces the Broadswords with recolored Thunder-based Lightning Superiority Fighters carrying miniature Cloudswarm PD, a Light Dual Autocannon and the high-delay fighter Ion Cannon. Siege Munitions Compiler replaces the Khopeshes with Tridents; Fortress Autoloader Core then upgrades those Tridents into recolored Poseidons with two double Atropos racks each (four torpedoes per bomber). The large energy mounts take conventional weapons and the aft medium missile mount remains removed. Research selects the fixed wings while ordinary fighter/bomber behavior and carrier systems remain. Restart before using `AddShip chief_navigator_odyssey_ith_Standard`. See [air-group settings and verification](docs/DOMAINDESSY_AIR_GROUP.md). Both Ithaca prototypes are excluded from normal production, generated market stock (including black markets), arms dealers and random fleet spawns; Kleon's scripted Onslaught transfer is retained.

Avici retains three Lesser, two Greater and one Transcendent Manifestation patrols, now using vanilla Dweller ships only. The SEP-derived Banshee, Brain and Hunter encounters are disabled. Existing owned patrols convert only their surviving imported members when idle, without replenishing casualties. Budai has a vanilla Transcendent escort with no additional Maws; its one-time replacement also updates saved SEP escorts. See the [development notes](docs/DEV_AVICI_DWELLERS.md) for compatibility details.

After completing Labor V's final debrief, **Hunt Budai** and **Hunt Ungaikyo** begin as separate missions. Speak to **Captain Aias Kleon** through FOB Ithaca's comm directory for each location: Avici for Budai, and the derelict Guardian in Bouvo Olympus for Ungaikyo. Each briefing updates its own quest and map marker; each permanent boss defeat completes only that hunt. Already defeated targets are skipped. The missions add no fleets or rewards and leave existing encounter gates, rosters and the ending cinematic unchanged.

Chief Navigator is a standalone Starsector quest mod centered on **Adept of the Stars and Waves**, a quest about trusting a master smuggler-navigator named Sinni with an expedition fleet and following her through a once-in-a-lifetime route across the Abyss.

Sinni reconstructs that route from the surviving account of her ancestor Helen, a Task Force Spartan servicewoman who left FOB Ithaca with the withdrawing Fourteenth Battlegroup. Helen recorded the journey from Ithaca to the Persean Sector; Sinni leads the player back along it in reverse.

The route begins at a transient departure point called **Waypoint Troy** and ends at **FOB Ithaca**, a planet-scale Domain military macrobase associated with the Fourteenth Battlegroup's arrival in the Persean Sector. The crossing is meant to be a long attritional test of navigation, supplies, and fleet preparation rather than a normal point-to-point trip.

At Ithaca, the apparent derelict field awakens into an Explorarium defense reserve fighting a new THREAT incursion. These deliberately limited, post-THREAT Domain drones cannot win unaided. The player's climactic objective is not merely to destroy the enemy, but to make the derelicts win and preserve as much of Ithaca's irreplaceable reserve as possible.

The inherited concept and its decision boundaries are recorded in [docs/CONCEPT.md](docs/CONCEPT.md).

## Included content

- Newly created Sinni starts at level 2 with an eight-level officer cap and her two permanent, initially non-elite skills. **Adept of the Waves** grants +50% maneuverability and +70/+40/+30/+25 su/second flat speed for frigates/destroyers/cruisers/capital ships; elite adds another +15 su/second and the native Helmsmanship-style zero-flux boost at any flux level while not generating flux or while venting/overloaded. **Adept of the Stars** reduces shield, armor and hull damage taken by 15%; elite grants +1 system charge, +25% charge regeneration, +25% system range and -33% system cooldown. Both stack with Helmsmanship and Systems Expertise, and support the normal officer elite upgrade. Existing saved Sinni characters retain their level, XP, skills, points and cap; no load-time skill or stat migration is applied.
- Starsector `0.98.5a-RC10` compatibility
- Java mod plugin and priority bar quest introducing Sinni
- Sinni's proposal appears at market bars after integrating a Janus Device into the fleet, completing the vanilla Hyperspace Topography ability tree (Generate Slipsurge at 700 points), and installing the THREAT-detection sensor calibration during the Onslaught Mk.I investigation. Carrying an unintegrated Janus Device does not qualify. It then remains an always-shown native `PortsideBarEvent` until accepted, with the normal thirty-day timeout after declining. Its creator is registered and repaired with the same lifecycle used by Hall of Triumph, while all dialogue remains authored in `rules.csv`; accepting adds her directly to the player's officer roster, creates a permanent callable Contacts-menu entry, and marks a private tea meeting at Eventide. Her contact briefing names the live quest objective and system and supplies a compass course from the player's current location. After the expedition arrives in the Orion Knot, her contact can launch a full-size custom chart menu of its six systems using the same dialog pattern as Hall of Triumph's Ship Gallery, without creating or selecting another Intel entry. The Eventide office briefing reveals the expedition details and marks Waypoint Troy only after the meeting is complete
- A bounds-independent Orion Knot chart launched from Sinni's contact after arrival, drawn from the six authored systems' relative campaign coordinates and showing the player's position while inside the Knot
- Required Combat Chatter integration with a unique Sinni voice set and distinct opening alerts for Scylla Strike, Siren Strike, Cyclops Strike, Heavenly Strike, Budai, Ungaikyo, and the Hegemony/Persean League Expeditionary Fleets. A successful ordinary Gautama reincarnation flashes `WARNING: Reincarnation`, then `Retreat Advised.` on a separate line. In the final Labor fight, his first successful reincarnation instead flashes `WARNING: Multiple Reincarnations Detected` once per battle.
- Recruiting Sinni extends the vanilla Hyperspace Topography tree with tiers at 1,050, 1,200, 1,350, 1,550, and 1,750 points: Generate Slipsurge becomes usable at any gravity well; Ambush Stance increases Running Dark's detection-range reduction to 65%; Slipsurge Mastery makes generated currents twice as wide and three times as long; Storm Rider halves hyperspace-storm CR damage; and Echo Mapping drops a temporary Remnant-style warning beacon that refires Active Sensor Burst around its fixed location after 3, 6, and 9 days, revealing local contacts and drawing nearby hostiles to the beacon
- Persistent Waypoint Troy system at the southeast edge of the Sector
- Troy expedition anchorage and a marketless colony-style FOB Ithaca station with fleet, cargo, station refit facilities (including removal of hullmods that require docking), Starsector's native Comm Directory, free persistent storage, and free full-fleet repairs, plus a configurable fleet-DP limit in both directions through Troy Terminus (50 DP by default; optional LunaLib setting from 1 to 1,000 DP)
- Recoverable, one-time Rogue Combat Guard flotillas confined to the Odyssey Expanse, Lacedaemon, and Bouvo Olympus as the expedition's local source of replacement hulls
- At most two neutral Persean exploration patrols in comparatively safe Sanzu, joined by at most two battered Hegemony exile patrols only after the main expedition arrives; the exiles periodically choose between aggression and flight
- Six one-use derelict research stations across the Odyssey Expanse, Sanzu, and Lacedaemon, plus a seventh in Avici revealed after all six original components have been recovered. Its Abyssal Focusing Lens gives Ithaca naval beams a teal fringe at the muzzle that transitions to red by the midpoint, preserves their white cores, and adds the native Abyssal Glare rift explosions
- Five separate, sequential Menelaus Labor Intel entries: Guard Motherships, delivery and installation of any four distinct Ithaca defense components, Drifting Wall, a stealth sensor-package deployment in Anatolia, and the four-wave defense of Ithaca. All seven research stations and components remain individually tracked and recoverable, with upgrades beyond the required four optional. Accepting Labor I grants a Domain-Security IFF Transponder that makes recovered Domain derelict drones usable without Automated Ships while leaving recovery access unchanged. Sinni's live guidance mentions the optional TTS Penumbra hunt before recovery and, afterward, recommends the phase ship for the Mara survey-communications deployment without replacing Mara as the primary objective. Each completed required entry closes as the next opens.
- Six recoverable frigate-to-cruiser wrecks caught in the planetary wakes of Sanzu
- Sanzu's drifting cloud banks can be turned off for performance with the optional LunaLib setting **Chief Navigator → Campaign → Sanzu clouds**; the glints and the vapor flowing off its planets stay
- Every Sanzu battle uses softly rendered natural nebula terrain plus a sparse layer of large irregular cloud banks, drawn from an exact-alpha baked blue color grade of vanilla's atlas
- Troy Terminus wormhole, opened by Sinni after the anchorage manifest check
- A reserved six-system Odyssey Sector hole in remote Abyssal hyperspace, far southeast and beyond the vanilla campaign-map rectangle: the Odyssey Expanse, Avici, Sanzu, Lacedaemon, Bouvo Olympus, and the starless Anatolia
- Sixteen permanently visible, map-marked normal jump points: three for every Odyssey system except Anatolia, whose sole threshold is kept clear of Starving Threat feeding masses; Avici's trio sits wholly inside the pocket's clear terrain and its primary jump point retains its larger size
- The Troy route's Alpha Odyssey endpoint is the single nonstandard entrance: **Foxtrot Terminus Aperture**
- Permanent hyperspace system anchors for all six Odyssey systems, plus permanently rendered hollow worlds in Anatolia
- A moving clear pocket around Avici's orbital habitat that removes both the black fog and its Abyssal campaign penalties throughout the approach
- Avici's black hole uses a native Event Horizon with inward pull, no solar flares, and vanilla black-hole CR loss; existing campaigns receive the correction once
- The Naval Cycling Regulator reduces the live naval-beam firing timer as well as the weapon spec, including on the Onslaught (ITH) with the `MaxUpgradeWallModules` combat override. The Onslaught's full 30-second cooldown (12 seconds with the Regulator) begins after its visible beam ends, including lingering engine-managed rays. Its cooldown bar starts full and drains smoothly throughout that delay.
- A clutter-free local route from Avici's existing jump point to Sanzu, then from Sanzu's single confluence to Lacedaemon; these passages add no hyperspace-map jump points
- Drifting Wall assault against an immobile foundation with two operational naval lasers, no Guard escort, and an exposed rear reactor that disables the station when destroyed
- Three persistent FOB Ithaca bastion stations: independently reinforcing, fully armed seven-emplacement gun lines with teal Explorarium drone screens, exposed cyan control cores, and an 8,000-unit connected rear bulkhead that physically prevents rear flanking
- Ithaca's bastions gradually repair surviving hulls and modules, or rebuild destroyed stations after 30 campaign days. Repairs pause during Labor V and remain blocked after final failure. The Labor V opening fully restores all three before spawning the perimeter Strikes, and missing fleets that never deployed cannot count as victories.
- Shared Wall/Ithaca Hammer batteries fire ten torpedoes with twenty-second refire (eight with the Autoloader), 10,000 range and a tight 10-degree spread. The Atropos upgrade retains the same launch pattern. Ithaca's intact modules have four fixed Cloudswarm arrays (slots 1, 3, 4 and 6), with the right pair mirroring the left; slots 2 and 5 are removed. Other missile/naval nerfs and earned research upgrades remain unchanged.
- Starving THREAT fleets confined to their authored realspace battlefields, including Ithaca's attackers and the 24-fleet feeding mass in Anatolia: depleted hulls trade 33% hull for 15% armor, gain 5x maneuverability, and release attack swarms on death. Starving Hive Units retain the exact native twelve-weapon fit, geometry, Fragment Volley, fragment reserve/regeneration bonuses and timid support AI, while keeping the shared Starving depletion/death traits. Detached Attack Swarms fight normally while a real allied hull is deployed, then clear once they are the side's only active units so they cannot hold real reinforcements off the field. In ordinary battles, each such hull death may construct Gautama once if he has not already appeared: 10% for a frigate, 20% for a destroyer, 30% for a cruiser, and 50% for a Fabricator. Labor V's perimeter battles and the permanent Ungaikyo encounter suppress this roll; its center battle instead permits repeated Gautama constructions, adding ten percentage points per prior failed eligible death and resetting the pity count after each success. In Lacedaemon, an additional First, Second, or Third Strike materializes 11,000â€“15,000 units from Ithaca every 25â€“35 days and uses Nexerelin's hidden-target station-assault queue to drive directly at one of its three bastions.
- Starving Fabricators construct only Starving variants and spend half the normal amount of their own CR per construction. Gautama keeps Energy Lash and never equips the Fabricator ship system. The separate post-Labor Ungaikyo encounter uses an obsidian Overseer with Cautious AI and presents THREAT construction effects around the fleet reflections it creates.
- Gautama is scaled to 150%, continuously replenishes a screen of up to twenty extremely fragile Attack Swarms, and appears in the unique **Heavenly Strike** fleet. Both carrier escorts and staged reincarnation escorts assemble from Gautama's surrounding fragment cloud through the native THREAT fragment-transfer effect. Their five-second carrier refit keeps the screen renewable, while 25% hull, 150% hull/armor damage taken, and suppressed ship-level death explosions make individual swarms disposable without reviving the old explosion pile-up. Labor V removes Gautama from the Devoured Ring and commits him only after all three Ithaca perimeter invasion fleets are destroyed. That battle destroys Gautama and exposes Ungaikyo as the larger filament organism behind it.
- After Labor IV is reported, Menelaus warns the player about Labor V but leaves it dormant until the red **Accept the final Labor** option is selected. Acceptance creates its Intel entry and opens the Labor with **Scylla Strike**, **Cyclops Strike**, and **Siren Strike** taking up siege positions outside Ithaca's north, east, and south bastions. The instrumental version of **My Gospel is Gunpowder** loops on the campaign map through the perimeter phase and approach to the gate; all three Strike battles instead loop **Abyssal Rhapsody** by Lappy. Each lane has a 60-day campaign clock: if its Strike survives, its bastion is destroyed and that formation attacks its assigned Task Force Spartan fleet. TFS casualties and destroyed formations remain lost for the rest of the Labor. Gautama is prohibited from all three perimeter rosters. His Heavenly Strike spawns after all three perimeter Strike fleets are actually destroyed, even if the Breach Defense Station has been lost. It enters due west and surviving TFS formations defend the breach. Without a live Breach Defense Station, it approaches Ithaca Gate and scans for 30 eligible campaign days; the scan survives saves and pauses during battle, UI ownership or time away from the Gate. A player battle loss leaves time to regroup. Completing the scan fails Labor V, shows its one-time defeat scene and sends the fleet through Ithaca Gate without spawning invasions elsewhere. Old active saves stuck at 3/4 can resume only when all three lane victories are recorded and no existing final-fleet claim remains. Its supporting force is tripled to thirty-three hulls and enters as three staged, mixed waves, each combining one Fabricator, one Hive, and nine assault, line, overseer, and skirmish escorts. When a live canonical Breach Defense Station exists at battle start, the center engagement adds two zero-DP low-tech reserve battlestations, giving the defenders three colossal naval lasers mounted directly over the intact middle foundations; all three use a material-selective oxidized-aqua recolor across their parent and modules and inherit Ithaca's recovered component upgrades. The nearby north, east, and south campaign ring sections are explicitly excluded, so no extra Wall module enters the Gautama fight. Only that final battle switches to the vocal version, with state-aware music keepers repairing transition-time audio requests. After Gautama dies, eligible Starving Threat losses can reconstruct him repeatedly: the normal 10/20/30/50% hull-size chance gains ten percentage points for every prior failed roll, caps at certainty, and resets on success. Defeating the Heavenly Strike ends the invasion controller but leaves Labor V open as **Return to Menelaus** at FOB Ithaca. Finishing his debrief completes the quest and, after its interaction closes, opens the authored branching Sinni epilogue as a separate one-time 480Ã—300 illustrated scene using `graphics/illustrations/chief_navigator_sinni_ending_v4.png`.
- The `ForceFinalLabor` console command is a test shortcut that exposes Labor V without deleting or falsely completing earlier Labor content, restores its three bastions and full TFS opening rosters, resets only the four-wave encounter, and immediately materializes the three opening Third Strikes.
- Each of the seven derelict research stations drops one unique Ithaca defense componentâ€”and no AI cores: Colossal Traverse Macroservos, Naval Cycling Regulator, Caged-Arc Projector, Interception Command Matrix, Siege Munitions Compiler, Fortress Autoloader Core, or Abyssal Focusing Lens. Components remain inert mission cargo until transferred to Menelaus at FOB Ithaca. Once collected, they cannot be sold, stored, or jettisoned, and are preserved through fleet loss; installation through his dialogue consumes the item and permanently activates only its matching upgrade. Labor II requires delivery and installation of any four distinct components. Menelaus's contact menu tracks all seven installed, recovered, and missing parts and names each available station's system and planetary orbit. The Avici station and its location are revealed after recovery of the six original components; upgrades beyond the required four remain optional. The missile batteries carry Hammer torpedoes by default, while the compiler converts them to guided Atropos torpedoes. If Isa has ever joined the officer roster, her permanent naval package adds one quarter-strength, non-propagating refraction beam on enemy-shield contact, with no extra shield damage. While she is in the current officer roster, Isa also appears in Ithaca's comm directory with one placeholder topic. The `MaxUpgradeWallModules` console command enables all seven research upgrades for combat without revealing the Avici station, removing research stations or advancing Labor II.
- Completing the final Labor releases FOB Ithaca's gate for normal scanning. After scanning it, a **Travel to FOB Ithaca.** option appears at other scanned gates when Janus travel is available; it uses the normal fuel cost and gate-transit behavior. Completion also reveals that Gautama was only a local coalescence of Ungaikyo, a nanometer-scale black filament web spanning light-years through Anatolia. Ungaikyo gathers in Bouvo Olympus around the derelict Guardian as a unique obsidian Overseer with only five initial escorts: one Hive, Overseer, Line, Assault, and Skirmish unit, with no escort Fabricators. The wreck cannot be recovered until Ungaikyo is permanently defeated. At battle start it summons military ships from the player's campaign roster up to a separate 240-DP cap; if those military selections total less than 200 DP, civilian slots are replaced by same-size stock THREAT units until the summon reaches 200 DP or exhausts the roster. These combat-only reflections cost zero DP and do not reduce the escort's deployment allowance. Destroyed reflections are reconstructed one at a time with the THREAT construction animation, remain unrecoverable, and collapse with Ungaikyo. A third-party ship failure quarantines only that source. Gautama reconstruction is suppressed, and Ungaikyo's defeat permanently retires the encounter and unlocks the Guardian's normal recovery interaction. Completion also grows ordinary authored Starving Threat fleets to a stable First, Second, or Third Strike roster; Ungaikyo is exempt. Only completion of Heavenly Strike's 30-day Ithaca Gate scan commits the final failure scene and withdrawal.
- Budai is an enlarged, blue-shifted Shrouded Maw that acts as a persistent vengeance hunter inside Avici. His controller receives the player's exact live position without using campaign sensors while both fleets are there. He has 1.4x vanilla Maw hull (30% less than his previous hull), half armor, widened overdriven Pseudoparticle Jets, Convulsive Lunge, and oversized Hungering Rifts with 1.5x missile durability. He uses native Shrouded Maw combat AI, including ordinary backing-off and retreat decisions and both forward and backward lunges. He has no passive HP regeneration. Strictly below 50% HP his music switches irreversibly from Heart of Corruption to The Savor of Tomorrow, even if his hull later rises above half. At or below 50% hull he gives a harsh screech and makes four lunges in random directions and over random distances, each honoring Budai's twelve-second cooldown and native activation readiness. Heavy native smoke pours out throughout that phase; after the fourth lunge, the smoke eases back to normal while his distortion radius grows from 1,000 to 4,000 over five combat seconds. His Hungering Rift fire rate doubles after the fourth lunge. No leap clears or shortens its live remaining cooldown, including after the fourth. After the player defeats Budai, he disgorges a consumed Onslaught Mk.I in a one-time salvage scene. The wreck is cut apart rather than recovered, yielding two mountable clones of the vanilla Heavy Adjudicator with Isa's help, or one without her. They keep the stock weapon's art, projectile, sound, firing behavior, ammo, and combat statistics; only the built-in-only restriction is removed, and their 500,000-credit base value makes them the most expensive ballistic weapons in the game. Isa helps with the extraction once her recruitment has been recorded, even if she later leaves the officer roster. Her portrait appears during the assessment and extraction when Hall of Triumph is enabled. Budai is permanently defeated and never respawns. He has a normal vanilla Transcendent Manifestation escort with all other Maws omitted. The escort is assigned once and never replenished after losses. Existing undefeated Hunter-form Budai fleets receive the Maw restoration and escort once when idle.
- The Devoured Ring uses a custom eaten-away gateway sprite but is never scannable or part of the Janus network. Inspecting it instead recovers navigation information pointing from the Orion Knot toward the Domain heartland
- Persistent, plainly detectable Task Force Spartan fleet in the Odyssey Expanse: one XIV Onslaught and two XIV Dominators, continuously restored outside battle, followed after 60 seconds by a leading Eagle XIV and two flanking Lashers entering through the combat map's bottom border
- Menelaus and FOB Ithaca's three Spartan guard fleets belong to a hidden Task Force Spartan faction with fixed cooperative standing toward the player and fixed hostile standing toward both Starving Threat factions
- Shelved Time Omega prototype retained in code and assets but no longer spawned; existing owned prototype fleets are retired safely
- One Damocles mortar and one Metal Storm VLS integrated into the naval-gun wall line
- Local PowerShell build script using Starsector's bundled JDK and API jars
- Design notes preserving the prior concept discussion

## Installation

Download `Chief-Navigator-0.6.7.1.zip` from
[the 0.6.7.1 hotfix release](https://github.com/c4tntnitro-netizen/Chief-Navigator/releases/tag/v0.6.7.1-hotfix)
and extract its `Chief Navigator` folder into `Starsector/mods`.
The mod folder must contain `mod_info.json` directly. When updating, replace
the previous mod folder with the new one rather than merging its files.
Install GraphicsLib 1.10.2 or newer and Combat Chatter 1.15.0 or newer, then
enable Chief Navigator and those dependencies in the Starsector launcher.
The included `jars/ChiefNavigator.jar` is already compiled for Starsector 0.98.5a-RC10 (Java 17).

Chief Navigator can be enabled in an existing campaign. On its first load, the
mod installs Waypoint Troy and the Orion Knot once, then saves a permanent
initialization marker. Campaigns with existing Chief Navigator state are adopted
without rebuilding their systems or resetting progression. This does not repair
previously modded saves with missing world content.

Distress Call remains usable in all six Orion Knot systems. Eligible calls have
a 60% chance of no answer, a 25% chance of attracting an ordinary hostile
Starving THREAT swarm, a 4% chance of a Second Strike, a 1% chance of a Third
Strike, and a 10% chance of Task Force Spartan rescuers bringing fuel and
supplies. Ordinary response delays and nearby repeat-call limits remain;
outside the Knot, vanilla distress-call behavior applies.

New ambient Starving THREAT fleets throughout Chief Navigator can also be
Second Strikes (4%) or Third Strikes (1%). This includes regional patrols,
feeding masses, gate incursions and the recurring Ithaca deployment. Existing
fleets retain their rosters; authored bosses and final-battle formations keep
their set compositions.

Map expansion compatibility: Troy uses the same relative position in resized
maps. Its Intel prefers the saved hyperspace entrance outside Troy and retains
the existing objective if that entrance is missing or invalid. Orion's placement
helpers use the saved Alpha Odyssey position. Generation retains the guarded
game-load path; saved terrain and existing worlds are not moved during loading.

For an older campaign in which the expedition was accepted but **none** of its
worlds were ever installed, use Console Commands' `InitializeNavigatorWorlds`.
It permits one explicit installation before departure and preserves quest flags.
It refuses any surviving expedition system/entity, recorded Troy arrival,
committed departure or Labor progress, or a previous recovery attempt. It does
not reconstruct partial worlds.
For diagnostics, the saved IDs are `chief_navigator_treadmill` (Waypoint Troy)
and `chief_navigator_odyssey_expanse` (Odyssey Expanse); these work as exact
arguments to Console Commands' `goto` when the systems exist.

## Minimal quest test

Meet Sinni at any market bar and accept her proposal. She immediately joins as
an officer and invites you to her office on Eventide. Complete the tea briefing
there to reveal Waypoint Troy, then enter hyperspace and travel normally to its
location at approximately `(+59,000, -45,000)` on the vanilla map, scaled with
the Sector dimensions on resized maps. Dock at the Troy Expedition Anchorage, store ships and cargo as
needed, and reduce the active fleet to the configured limit (50 deployment points by default). With LunaLib enabled, choose **Chief Navigator â†’ Campaign â†’ Troy fleet deployment point limit** to change it; the current value applies to route opening and both directions of travel.
Choose **Authorize Sinni to open the route**, then fly to the newly opened
**Troy Terminus** and cross it. The manifest is checked again at the wormhole.
It leads directly to the generated Odyssey Expanse nebula inside a reserved
six-system Odyssey Sector hole far southeast of the ordinary Sector in remote Abyssal hyperspace. The drifting wall and Task Force Spartan
are separate encounters in the entry nebula. Avici is a nearby black-hole
system. Before Labor V, Gautama exists only in the **Heavenly Strike** fleet at
the Devoured Ring, surrounded by hollow planets and a renewable mass of
Starving Threat. After Labor V, Ungaikyo's one-time encounter moves to Last
Light and coils around the locked Guardian wreck until the player defeats it permanently.
Budai's Convulsive Lunge uses the regular Maw's full 5.5-second activation cycle
(2-second charge-up, 3-second active phase, 0.5-second wind-down), not the former
shortened 2.1-second cycle. Each leap is followed by a twelve-second cooldown, with no scripted resets.

Budai's bubble reduces eligible outside-origin damage by 30%. Heavy smoke is
limited to his half-hull lunge phase and the five-second transition back to normal
emission as his bubble expands. The bubble has no red tint. Its impulse shader and
movement penalties clear when Budai dies or leaves combat, even if his hullmod no
longer receives callbacks.

Sanzu's nebular haze halves every fleet's sensor range throughout the system,
including sheltered planetary wakes and space beyond the visible river.

Budai's encounter has no comm link, transponder demands, or human-faction
reputation disclaimer. Its native battle preview identifies Budai rather than
a generated officer; normal ambush, battle, retreat, and salvage choices remain.
This presentation applies only to the owned, undefeated Budai encounter.

Budai first spawns on the next campaign update after Sinni's Avici arrival vignette is completed,
25,000 units from the system center, with the same vanilla Transcendent escort before and after Labor V.
There is no campaign-day spawn timer; the shorter initial approach replaces the former 100,000-unit distance.
Avici has no Starving Threat patrol spawns or gate incursions; existing owned
local Starving fleets retire once clear of combat, transit, and interactions.
Budai hunts only inside Avici and returns
to his Kshaya-area lair when the player leaves; he never follows through jump
points. Lacedaemon holds FOB Ithaca, and Bouvo Olympus
contains the Guardian prize and Ungaikyo's final patrol inside a warm-white nebula
chamber threaded with distant black filaments. Its background leaves the real
white dwarf visible without painting a second sun or a central filament swarm.
The background applies to both new and existing campaigns on load.
A sparse shell of painted black filaments now wraps the real white dwarf,
with irregular strands, small knots and frayed branches rather than wire hoops.
Front strands cross its face while the far side is hidden behind the star;
the effect follows the live star through camera movement and zoom.

## Build

Gautama's three versions share the bounds, four engines, and nine main gun
positions from the user-authored `graphics/ships/odyssey_bosses/gautama.ship`.
Gun-compatible slot sizes and firing arcs retain the existing thirteen-weapon
loadout; the four additional fragment hardpoints remain separate.
All four engines use vanilla THREAT style for white flares, without changing
the editor export's engine geometry.
All three versions have 40,000 base hull. Reincarnation keeps its 35-second
construction sequence, with effective armor building linearly from 0% to 100%.

For hands-on instructions for positioning, scaling, rotating, replacing, and
rebuilding the complete FOB Ithaca campaign sprite, see the
[FOB Ithaca campaign-sprite placement guide](docs/FOB_ITHACA_PLACEMENT.md).

Chief Navigator requires GraphicsLib `1.10.2` or newer for the naval shell's
impact distortion. The local build expects GraphicsLib to be installed in the
adjacent `mods/GraphicsLib` folder.

From PowerShell in this directory:

```powershell
.\build.ps1
```

The development build selects an available `ChiefNavigator.next.jar` or
`ChiefNavigator.next2.jar` and updates `mod_info.json` to use it. To build the
stable jar included in GitHub downloads, close Starsector and run:

```powershell
.\build.ps1 -Release
```

The release build produces `jars/ChiefNavigator.jar`. Both modes validate the
dialogue CSV with the installed game's native loader before compiling.

After committing the release build and metadata, run `python tools/package_release.py`
to create the installable ZIP and SHA-256 checksum in `dist/`. Packaging includes
all runtime data, referenced graphics, registered audio, credits and license notices;
art masters, source recordings, tools and generated build files remain in the repository.

The runtime download also omits the inactive KARMA playlist, eight retired campaign
wall tiles, and two frames from an unused campaign renderer. Their artwork and
recordings remain in the repository. The October 12, 2026 revision of the 0.5.1
download additionally omits three obsolete Ithaca combat textures (73.7 MiB).
Their legacy hull definitions use Starsector's transparent sprite while retaining
their IDs, collision geometry and weapon slots. Current Ithaca encounters use
separate intact-base artwork; an older saved defense-wall hull will lose its
visible body. The compiled release jar is unchanged.

Ungaikyo keeps Fragment Swarm's mechanics but uses vanilla Threat classification
to omit the blotchy player-retrofit overlay from its dark hull sprite.

Ungaikyo's Reflection Swarm retains its automatic opening construction and
resurrections while adding an autonomous backward Extraction Protocol. It
activates under high flux, nearby enemy pressure, or missile/collision danger,
uses the stock five-second extraction with a twelve-second cooldown, and
requires no Overseer. Construction continues throughout the maneuver.

Its battle opens with Lappy's **Lord of Ashes**, then switches once
to **The Savor of Tomorrow** when Ungaikyo falls strictly below
50% hull. Both cues loop; reflection deaths do not trigger the transition.
Ungaikyo uses Cautious combat AI. Generic mirror AI receives Fearless settings
in place, retaining its existing ship/system context; required custom AI,
including fighter AI, keeps its implementation, configuration and personality.
Every new or rebuilt mirror receives a native Search and Destroy order, with no
forced movement or fleet-wide Full Assault.

Each reflection generation tracks its own modules, detached armor plates,
fighters, drones and explicitly related transformations. Cleanup retains those
references and retries failed removals, including after Ungaikyo dies; a source
cannot rebuild until its previous generation is gone. Nonfatal construction or
AI-handoff errors quarantine only the affected source. This is not a sandbox
for arbitrary third-party combat callbacks or entities without public lineage.

For known incompatible ships, add hull IDs to
`chiefNavigatorMirrorExcludedHullIds` in `data/config/settings.json`, or add
the `chief_navigator_no_mirror` tag to a hull or variant. Base-hull exclusions
cover skins and D-hulls; an excluded nested module excludes the whole parent.
Excluded sources consume no summon budget and get no substitute reflection.

## License

Chief Navigator's original code, dialogue, documentation, gameplay additions
and original assets are available under the [MIT License](LICENSE), copyright
2026 c4tntnitro-netizen. Third-party music, Starsector-derived assets and other
third-party material retain their owners' terms and are excluded from that
grant. See [Third-party materials](THIRD_PARTY_NOTICES.md) for the scope and
recorded terms.

## Music credits

Every bundled music file is credited below, including inactive and source
versions. Paths in this table are relative to `sounds/music/`.

| Music and artist credit | Bundled files | Use and source |
| --- | --- | --- |
| **Rising Up â€” Prod. Ryini Beats** | `chief_navigator_alpha_odyssey_exploration.ogg`; `source/chief_navigator_alpha_odyssey_exploration_no_leadin.ogg` | Alpha Odyssey exploration. [Recording](https://www.youtube.com/watch?v=ZqttIDUBYlg). |
| **Heart of Corruption â€” Music by Lappy** | `chief_navigator_budai_battle.ogg` | Budai opening and ordinary Gautama battles. [Recording](https://www.youtube.com/watch?v=gBaNsd3Ycc8). |
| **Watcher of the Cycle -Scene02- (NoVox) â€” Music by zippy** | `chief_navigator_sanzu_exploration.ogg`; `chief_navigator_sanzu_exploration.mp3` | Sanzu exploration; official June 2026 members-only source download. [Recording](https://www.youtube.com/watch?v=R-4y_0oisEo). |
| **KARMA â€” Music by zippy** | `KARMA_1Loop.ogg`, `KARMA_Loop_A.ogg`, `KARMA_Loop_B.ogg`; corresponding `.mp3` files | Inactive former Avici playlist. Artist credit comes from the supplied file metadata. |
| **My Gospel is Gunpowder (instrumental) â€” Lappy and Autodidactic Studios, featuring The Epoch House Choir** | `chief_navigator_final_labor_mission.ogg` | Labor V campaign phase. [Instrumental recording](https://www.youtube.com/watch?v=skkZwYFoa-0). |
| **My Gospel is Gunpowder â€” Lappy and Autodidactic Studios, featuring Christina R and The Epoch House Choir** | `chief_navigator_final_labor_fight.ogg` | Labor V center battle. [Vocal recording and license](https://www.newgrounds.com/audio/listen/1497762). |
| **Abyssal Rhapsody â€” Music by Lappy** | `chief_navigator_final_labor_perimeter.ogg` | Scylla, Siren and Cyclops Strike battles. [Recording](https://www.youtube.com/watch?v=gW2_9Vz_aFI). |
| **Lord of Ashes â€” Music by Lappy** | `chief_navigator_ungaikyo_opening.ogg` | Ungaikyo opening. [Selected recording](https://www.youtube.com/watch?v=4nrI88fmc-I). |
| **The Savor of Tomorrow â€” Music by Lappy** | `chief_navigator_ungaikyo_enraged.ogg` | Budai and Ungaikyo below-half-hull cue. [Recording](https://www.youtube.com/watch?v=vLWEkvpPBDY). |
| **Glistening Ripples â€” Music by PeriTune (Sei Mutsuki)** | `chief_navigator_sinni_ending.ogg`; `source/Peritune_Glistening_Ripples.zip` | Labor V ending after five seconds of silence; Lacedaemon ambience only after the final debrief. [Track and official download](https://peritune.com/blog/2026/03/21/glistening-ripples/); [selected recording](https://www.youtube.com/watch?v=DUWzOMtUoIE). |
| **Vanilla Shrouded Dweller encounter cue â€” Starsector / Fractal Softworks and its music creators** | No bundled copy; native `music_dweller_encounter_hostile` cue | Avici exploration. Supplied by the installed [Starsector game](https://fractalsoftworks.com/). |

The music recordings are excluded from the MIT license. Keep these artist
credits, source links and their applicable terms. See
[Third-party materials](THIRD_PARTY_NOTICES.md#music) and
[Audio sources](sounds/chief_navigator/AUDIO_SOURCES.md) for source and license
records.

Alpha Odyssey's exploration theme is **Rising Up**, produced by **Ryini
Beats**. It is used under the artist's stated terms permitting free
noncommercial use with credit.

- [Rising Up â€” Ryini Beats](https://www.youtube.com/watch?v=ZqttIDUBYlg)

Budai's opening battle theme is **Heart of Corruption** by **Lappy**, also used
for Gautama in ordinary battles. Labor V's authored soundtrack takes precedence.

- [Heart of Corruption â€” Lappy](https://www.youtube.com/watch?v=gBaNsd3Ycc8)

Avici's exploration theme uses Starsector's vanilla **Shrouded Dweller
encounter music**. It loops in the system and resumes after combat; Budai's
battle themes remain unchanged. The former KARMA tracks by **zippy** are
retained as inactive source assets.

Sanzu's exploration theme is **Watcher of the Cycle -Scene02- (NoVox)** by
**zippy**. The official short-form track loops while the player remains in
Sanzu and resumes after combat.

All runtime music is stored as Ogg Vorbis, the streaming format supported by
Starsector. The original supplied MP3 files are retained only as source media.

- [Watcher of the Cycle -Scene02- â€” zippy](https://www.youtube.com/watch?v=R-4y_0oisEo)

Labor V's campaign phase and center breach use **My Gospel is Gunpowder** and
its instrumental version by Lappy
and Autodidactic Studios, featuring The Epoch House Choir and, on the vocal
version, Christina R. The vocal release is listed
under [CC BY-NC-ND 3.0](https://creativecommons.org/licenses/by-nc-nd/3.0/).
Both source recordings were converted to Ogg Vorbis without altering their compositions; the instrumental source is credited separately.

- [Instrumental source](https://www.youtube.com/watch?v=skkZwYFoa-0)
- [Vocal source and license record](https://www.newgrounds.com/audio/listen/1497762)

**Scylla Strike**, **Siren Strike**, and **Cyclops Strike** loop Lappy's
**Abyssal Rhapsody** during combat. Ungaikyo's opening theme is Lappy's
**Lord of Ashes**. These full recordings are converted to Ogg Vorbis without
altering their compositions; Chief Navigator does not claim ownership or a
blanket redistribution license.

- [Abyssal Rhapsody â€” Lappy](https://www.youtube.com/watch?v=gW2_9Vz_aFI)
- [Lord of Ashes â€” Lappy](https://www.youtube.com/watch?v=4nrI88fmc-I)

Budai and Ungaikyo's second battle cue is **The Savor of Tomorrow** by **Lappy**. Chief
Navigator does not claim ownership of the composition or recording.

- [The Savor of Tomorrow â€” Lappy](https://www.youtube.com/watch?v=vLWEkvpPBDY)

The Labor V ending scene cuts all music immediately when its illustration
opens. After five real-time seconds of silence, it plays **Glistening Ripples**
by **PeriTune (Sei Mutsuki)**. It loops during
the scene without restarting on dialogue choices, then returns to campaign
music on closing. Closing before five seconds cancels the cue. Lacedaemon only adds this recording to its ambient playlist after the final Menelaus debrief is complete. The unchanged
Ogg comes from the artist's official download, under PeriTune's March 2026
terms permitting noncommercial game bundling; it is not a standalone music
redistribution or a claim of ownership.

- [Glistening Ripples â€” PeriTune](https://peritune.com/blog/2026/03/21/glistening-ripples/)
- [Selected YouTube recording](https://www.youtube.com/watch?v=DUWzOMtUoIE)
- [PeriTune usage and bundling terms](https://peritune.com/about/)

## Nebula painting credit

Sinni's nebula vignette uses [Spitzer and Hubble Create Colorful Masterpiece](https://science.nasa.gov/asset/hubble/spitzer-and-hubble-create-colorful-masterpiece/).
Image: NASA/JPL-Caltech; NASA/ESA, T. Megeath (University of Toledo), M. Robberto (STScI).
The complete, unaltered NASA JPEG appears at the painting reveal with its credit
directly below it. The final screensaver choice is remembered in campaign memory;
both closing choices retain the nebula discovery and its −10% sensor-profile reward.

## Astronomical image credits

Sinni's stellar navigation encounters use these illustrations. As with the nebula
painting, each picture appears whole with its credit directly below it:

- **Black hole:** [Black Hole with Accretion Disk Visualization](https://svs.gsfc.nasa.gov/14619) (2024).
  Credit: NASA/JPL-Caltech/R. Hurt (IPAC). Usage: [NASA Image and Media Usage Guidelines](https://www.nasa.gov/nasa-brand-center/images-and-media/).
- **Neutron star:** [Artist's impression of merging neutron stars](https://www.eso.org/public/images/eso1733a/) (2017).
  Credit: ESO/L. Calçada/M. Kornmesser. License: [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/).
- **White dwarf:** [Polluted White Dwarf (Artist's Concept)](https://photojournal.jpl.nasa.gov/catalog/PIA22084), PIA22084.
  Credit: NASA/JPL-Caltech.
- **Main-sequence star:** [Artist's impression of a planet orbiting a Sun-like star in Messier 67 (ESO eso1402a)](http://www.eso.org/public/images/eso1402a/).
  Credit: ESO/L. Calçada. License: [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/).
- **Giant or massive star:** [Artist's impression of the red supergiant star Antares (ESO eso1726b)](https://www.eso.org/public/images/eso1726b/).
  Credit: ESO/M. Kornmesser. License: [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/). Blue giants and blue supergiants show a copy recolored blue.
- **Trinary star system:** [Artist's impression of the triple-star system TIC 470710327](https://science.nasa.gov/science-research/astrophysics/puzzling-triple-star-system-found-by-citizen-scientists-working-on-planet-hunters-tess/).
  Credit: Nora Eisner, NASA / Planet Hunters TESS.
