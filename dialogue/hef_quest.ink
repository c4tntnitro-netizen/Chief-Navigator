// Authoring and proofreading mirror for the Hegemony Expeditionary Fleet
// and its diplomacy route through Baikal Daud at Chicomoztoc.
// Runtime prose and options: data/campaign/rules.csv (chiefNavigatorHefQuest*, chiefNavigatorHefFixer*)
// State: HegemonyExpeditionQuest / ChiefNavigatorHefQuestCMD
//   active           quest started, not done
//   domain_authority Menelaus's final debrief is complete
//   access_bought    $global.chief_navigator_hef_daud_access_bought
//   haggled          $global.chief_navigator_hef_fixer_haggled

VAR domain_authority = false
VAR access_bought = false
VAR haggled = false
VAR can_afford = true

VAR objective = "RELAY"
VAR war_active = false
VAR hef_defeated = false
VAR player_has_country_home = false
VAR diplomacy_enabled = false
VAR palatine_destroyed = false
VAR interception_beaten = false

=== kleon ===
* {objective == "REPORT_PALATINE"} [Report the destruction of Palatine.] -> hef_palatine_debrief
* {objective != "REPORT_PALATINE"} ["What do you want to be done about the Hegemony Expeditionary Fleet?"] -> kleon_answer

=== kleon_answer ===
"Put them down."
-> END

// At Ithaca the active commander gives this report. If Kleon died, use the former
// lieutenant's name, rank and pronouns throughout. Both final replies trigger the takeover.
=== hef_palatine_debrief ===

By any reasonable measure, the destruction of Battlestation Palatine constitutes a tremendous military victory.

You might have expected a somewhat warmer reception at FOB Ithaca.

The usual courtesies are extended to you and your officers. Your men, newly disembarked and in a particularly celebratory mood, have had rather less success finding company among the station personnel.

You find Commodore Aias Kleon and a number of his staff officers in the operations center, poring over a holographic chart of the Odyssey Expanse.

"Captain!"

The Spartan reaches through several light-years of intervening space to clasp your forearm.

"It's done?"

* ["It's done."] -> hef_palatine_debrief_2
* ["I didn't much care for any of that."] -> hef_palatine_debrief_2

=== hef_palatine_debrief_2 ===

"A damned shame."

Kleon releases your arm and, with a gesture, dismisses his staff. There is a succession of salutes as the officers file out of the operations center. To a man, their expressions are grim.

The commodore folds his arms across his chest.

"Thank you for doing what needed to be done."

* ["They were out of control."] -> hef_palatine_out_of_control
* ["Good riddance."] -> hef_palatine_out_of_control
* ["You should have done your own dirty work."] -> hef_palatine_dirty_work

=== hef_palatine_out_of_control ===

Kleon looks towards the door through which his officers have departed.

"This is a hard place, Captain. We would've done worse, if not for the Strategos."

-> hef_palatine_debrief_voss

=== hef_palatine_dirty_work ===

Kleon meets your eyes.

"We should have. They were our comrades."

-> hef_palatine_debrief_voss

=== hef_palatine_debrief_voss ===

"And the admiral?"

* ["He and Muratani got away in the fighting."] -> hef_palatine_debrief_voss_2
* ["I was hoping you could tell me."] -> hef_palatine_debrief_voss_2

=== hef_palatine_debrief_voss_2 ===

"I see."

Kleon returns his attention to the chart. With a few deft motions of his fingers he calls up the familiar disposition of Hegemony shipping about Cambra, as it was shortly before your arrival.

"We've been keeping an eye on the various detachments of the Expeditionary Fleet. It was our expectation that, deprived of their logistical support at Cambra, the surviving officers would make for Troy and surrender."

"We made arrangements for their reception there."

The commodore advances the chronometer.

"What do you make of this?"

* [Examine the chart.] -> hef_palatine_debrief_chart

=== hef_palatine_debrief_chart ===

A little procession of Hegemony vessels departs the vicinity of Cambra. Elsewhere in the Expanse a salvage flotilla abandons its assigned area of operations. A patrol doubles back upon its course. Several supply convoys make quite extraordinary departures from their published itineraries.

At length even the little picket of frigates stationed about Waypoint Troy abandons its post.

There is a most curious unanimity of purpose to the movements of the ostensibly leaderless Expeditionary Fleet.

* ["Someone's recalling them."] -> hef_palatine_debrief_recall

=== hef_palatine_debrief_recall ===

"Every last one of them."

Kleon advances the chronometer to the present.

"We intercepted a transmission from the admiral some hours ago. General orders to the officers and men of the Fifth Expeditionary Fleet."

He enlarges a section of the chart.

"Here is the designated rendezvous."

* [Have a look.] -> hef_palatine_debrief_wall

=== hef_palatine_debrief_wall ===

At the center of a rapidly growing congregation of little red lights is a familiar piece of Domain military infrastructure.

The Drifting Wall.

* ["Oh, shit."] -> hef_palatine_debrief_wall_2
* ["Surely he doesn't intend to take the Wall?"] -> hef_palatine_debrief_wall_2

=== hef_palatine_debrief_wall_2 ===

"He's taken it."

Kleon furnishes you with a series of long-range opticals of the installation. There is a great deal of wreckage in the immediate vicinity of the Wall. Here a severed drive assembly, there the gutted carcass of a cruiser, the orange and black of the Hegemony Navy still quite distinguishable upon the surviving portions of her armor.

"Telemetry's estimated 23% casualties to get past the wall's Naval Lasers and power cycle the flux megareactor."

* ["And once aboard?"] -> hef_palatine_debrief_credentials

=== hef_palatine_debrief_credentials ===

"He presented his own Domain credentials."

The commodore calls up a document bearing a truly impressive collection of seals, signatures and countersignatures.

"Rear Admiral Oren Voss. Fourteenth Battlegroup, Domain Navy."

Kleon dismisses the document.

"He's since had the local command intelligence reprogrammed. Our own credentials are no longer being honored."

* ["So we've traded one battlestation for another."] -> hef_palatine_debrief_end
* ["What else?"] -> hef_palatine_debrief_end

=== hef_palatine_debrief_end ===

"He's been broadcasting a challenge to you on every open military frequency in the Expanse."

Kleon switches off the receiver.

"I leave the particulars of your reply to you, Captain."

~ objective = "MUSTER"
[Objective updated: Defeat Admiral Oren Voss at the Drifting Wall.]

"One more thing."

Kleon's already stoic look turns stonier. "Long Range Telemetry's detected an unknown signature. Dreadnought-sized. Be careful, Captain."

-> END

=== menelaus ===
{hef_defeated: -> menelaus_country_home}
* {war_active} ["What do you think about fighting the HEF?"] -> hef_menelaus_opinion
* {war_active && diplomacy_enabled} ["Task Force Spartan wants the Expeditionary Fleet destroyed."] -> menelaus_answer

=== hef_menelaus_opinion ===
"Unfortunate." Menelaus lowers his helm a bit. "I only ask that you end things swiftly."
-> END

// Victory at the Drifting Wall. The rogue ship briefing is a separate topic.
=== menelaus_country_home ===

* {player_has_country_home} ["I recovered the Country Home."] -> country_home
* ["Voss had this ridiculous ship with him."] -> country_home

=== country_home ===

The great Corinthian helm inclines towards the floor.

Was that shame?

"I apologize, Captain. It seems I have burdened you."

* ["What the hell is that thing?"] -> country_home_what
* ["Is that Threat technology she's using?"] -> country_home_threat
* ["She's wearing Domain colors. Is this your doing?"] -> country_home_domain

=== country_home_what ===

"Automated swarm battlecarrier. The first of the Country Home class."

The Strategos pauses.

"A mistake. A desperate gambit."

* ["Your mistake?"] -> country_home_domain

=== country_home_threat ===

"Yes. Quite a considerable quantity of it, in fact."

-> country_home_domain

=== country_home_domain ===

"I drew up the specifications for her myself. Construction commenced at the naval yards at Pagasae some twenty cycles ago."

Menelaus calls up a plan of the great orbital shipbuilding complex at Pagasae. You note with some interest that a substantial portion of the installation, including the entirety of the enormous central gantry, was constructed expressly for the purpose of laying down a single hull.

"The facilities here at Ithaca were insufficient."

* [Continue.] -> country_home_schematic

=== country_home_schematic ===

A schematic of the vessel in question arrives on your TriPad. At the direction of the Strategos, those portions of the ship incorporating machinery of Threat manufacture are picked out in red.

You had expected the magazines, perhaps some portion of the flight decks. The color spreads through the bewildering intricacies of the ship's internal arrangements, deep into the armored recesses of the hull.

There is a great deal of red.

* ["Menelaus. What were you building?"] -> country_home_purpose

=== country_home_purpose ===

"An answer to the Starving Threat."

"By then I had come into possession of a number of substantially intact Threat fabricators. My engineers had also enjoyed some success in subverting the means by which the enemy exercised control over its subsidiary machines."

"The command swarm was the fruit of their labors. A means of turning the Threat against itself."

* [Continue.] -> country_home_manifold

=== country_home_manifold ===

Menelaus enlarges a section of the schematic. Amid the familiar profusion of conduits, structural members and armored bulkheads characteristic of Domain naval architecture, you recognize the peculiar geometry of a Threat fabrication manifold.

"Country Home was to combine the two. With her at the head of my remaining forces, I intended to prosecute an offensive into Anatolia itself."

"For the first time in nearly two centuries, I entertained some hope of a decisive victory."

* ["What happened?"] -> country_home_failure

=== country_home_failure ===

"You came."

-> END

// Menelaus's diplomatic option is suspended with the Aztlan route (CN-059).
=== menelaus_answer ===
{
    - not palatine_destroyed:
        -> menelaus_early
    - not interception_beaten:
        -> menelaus_approach
    - domain_authority or access_bought:
        -> menelaus_authority
    - else:
        -> menelaus_noauthority
}

=== menelaus_early ===
“The admiral still answers to Baikal Daud. Once Palatine falls, we can ask the High Hegemon to recall the expedition.”

Menelaus marks Chicomoztoc, in Aztlan, on your chart.
-> END

=== menelaus_approach ===
“Voss has committed his reserves. Go to Aztlan. Peregrinus will try to intercept you there. Once you have dealt with them, we can reach Daud at Chicomoztoc.”
-> END

=== menelaus_authority ===
“You have your audience. Call Baikal Daud at Chicomoztoc and ask him to order the expedition to stand down.”
-> END

=== menelaus_noauthority ===
“Finish the Labors and I can give you Domain Authority. Daud's staff will put you straight through.”

Menelaus pauses.

“Or you can buy time on his calendar. Ask at the bar on Chicomoztoc.”
-> END

// Chicomoztoc and Daud require the fall of Palatine and victory over the Aztlan interception.

=== chicomoztoc_contact ===
// Every Chicomoztoc comm contact except Daud, while the quest is active and
// the player has neither Domain Authority nor bought access.
* [“I need to speak with Baikal Daud.”] -> chicomoztoc_brushoff

=== chicomoztoc_brushoff ===
A practiced, polite smile.

“Daud's calendar is full, Captain. Submit a request through the proper channels.”
-> END

=== fixer ===
// Bar event at Chicomoztoc while the quest is active and the player has no access.
// Bar listing: "Talk to the well-dressed fixer"
// Bar blurb: "A well-dressed fixer is working the room, trading favors with off-duty Hegemony staffers."
{
    - haggled:
        -> fixer_haggled_return
    - else:
        -> fixer_offer
}

=== fixer_offer ===
The fixer already knows what you want.

“Daud, is it? I can put you on his call list. 500,000 credits.”
* {can_afford} [Pay 500,000 credits] -> fixer_paid
// Negotiate is a vanilla story-point option (1 SP).
* [Negotiate] -> fixer_haggle
* [Go back to the bar] -> END

=== fixer_haggled_return ===
The fixer raises a glass.

“Back for that meeting? 350,000, as agreed.”
* {can_afford} [Pay 350,000 credits] -> fixer_paid
* [Go back to the bar] -> END

=== fixer_haggle ===
~ haggled = true
You drop a few names of your own. The fixer laughs and comes down.

“350,000, and only because I like you.”
* {can_afford} [Pay 350,000 credits] -> fixer_paid
* [Go back to the bar] -> END

=== fixer_paid ===
~ access_bought = true
The fixer pockets the transfer.

“Call Daud's office. Your name is on the list.”
* [Go back to the bar] -> END

=== daud ===
// Daud's greeting replaces vanilla's cadet greeting after the interception and access checks.
{
    - domain_authority:
        Your Domain Authority codes clear the cadet's queue. Baikal Daud takes the call himself.
    - else:
        The fixer's name gets you past the cadet. Baikal Daud takes the call himself.
}
* [“Order Admiral Voss's expedition to stand down.”] -> daud_stand_down
* [Cut the comm link.] -> END

=== daud_stand_down ===
// ChiefNavigatorHefQuestCMD standDown orders the fleet to Ithaca at its current standing.
// TODO CN-069 Replace the brief report with the martial arrest scene.
Daud reads the Expeditionary Fleet's file.

“Admiral Voss has forgotten whom he serves. He will stand down.”

Admiral Voss surrenders. Daud orders the fleet to FOB Ithaca, where Voss, Commodore Muratani, Task Force Peregrinus and many of the expedition's senior officers are placed under martial arrest.
* [Cut the comm link.] -> END

// Relay extraction and decryption are in sinni_hef_comms.ink.

=== country_home_menelaus ===
// chiefNavigatorCountryHomeMenelaus, after Country Home leaves the fleet.
The helm's light sinks until only the eyes are left.

“Country Home. I designed her at Pagasae, from what we learned taking the Threat apart. She was to be my decisive weapon against Tetsu Kannon, the nexus their swarms gather to. Voss found her in her cradle and flew her as a warship.”

“She has left the fleet. She answers the swarm now.”

“Neutralize her, Captain. I am listening for her across the Knot. When I have her position, so will you.”
-> END
