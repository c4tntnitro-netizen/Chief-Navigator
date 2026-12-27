// ============================================================
// SINNI - STELLAR SYSTEM VIGNETTES
// ============================================================
//
// Runtime should own:
// - whether Sinni is currently in the fleet
// - one-time completion state for each exploration category
// - tracking which available categories have been encountered
// - suppressing vignettes for already-completed categories
// - listing nearby systems for unfinished categories in the sightseeing Intel
// - omitting a category if no eligible system of that kind exists anywhere
//   in the generated Sector
// - retiring legacy final-request waypoints without consuming progress
// - triggering sinni_all_types_complete once all available categories are done
//   and one full campaign day has passed since the final scene's closing choice
// - persisting that delay across save/load without restarting it
// The former one-category-left request is retired and kept below as an archive.
//
// TRACKED CATEGORIES:
//
// 1. Nebula
// 2. Black Hole
// 3. Neutron Star
// 4. White Dwarf
// 5. Main-Sequence Star
//      - red dwarf
//      - orange star
//      - yellow star
// 6. Giant or Massive Star
//      - orange giant
//      - red giant
//      - blue giant
//      - blue supergiant
//      - red supergiant
// 7. Trinary Star System
//
// Sinni may record exact stellar classifications in her personal chart.
// Brown dwarf is no longer tracked. Giant and massive stars share one
// category and, since November 30, 2026, one scene (sinni_giant_star).
//
// SINNI VOICE:
//
// Sinni is an expert interstellar navigator.
//
// She understands what she is looking at before the player does.
// Her explanations should be concise and practical, with emphasis on what
// astronomical phenomena mean to someone actually moving through space.
//
// Maritime language is natural to her:
// chart, bearing, wake, tide, current, weather, sea room, horizon,
// sounding, dead reckoning, landfall.
//
// Do not make every sentence nautical.
// She is a mariner, not someone deliberately speaking in metaphors.
//
// Sinni's normal exploration detours are negligible and made under her
// ordinary navigational discretion.
//
// ============================================================

VAR player_title = "Captain"
VAR player_name = "Starsector"
VAR player_gender = "male"

// Runtime-only secret response gate. This becomes true after the player
// recovers the Devoured Ring's information about a path toward the Domain
// heartland; the sightseeing quest never advertises this condition.
VAR devoured_ring_path_known = false
VAR avi_expedition_sent = false

VAR system_name = "Unknown"

// Exact stellar subtype supplied by runtime.
// Expected values:
// red_dwarf
// orange_star
// yellow_star
// orange_giant
// red_giant
// blue_giant
// blue_supergiant
// red_supergiant
VAR system_subtype = "yellow_star"

// Giant or massive star scene: star color from the subtype, and whether
// Sinni sent the messenger for hot water.
VAR color = "red"
VAR sinni_tea_requested = false

// Trinary scene: snack choices taken (three unlocks "You're full").
VAR trinary_snacks = 0

// Archived values for the retired final request.
VAR missing_type = "Massive Star"
VAR missing_system = "Unknown"
VAR missing_distance = "12.4"

-> sinni_system_menu


// ============================================================
// PREVIEW MENU
// ============================================================

=== sinni_system_menu ===

SINNI - SYSTEM VIGNETTES

* [Nebula.] -> sinni_nebula
* [Black Hole.] -> sinni_black_hole
* [Neutron Star.] -> sinni_neutron_star
* [White Dwarf.] -> sinni_white_dwarf
* [Main-Sequence Star.] -> sinni_main_sequence
* [Giant or Massive Star.] -> sinni_giant_star
* [Trinary Star System.] -> sinni_trinary
* [Completion.] -> sinni_all_types_complete
* [End preview.] -> END


// ============================================================
// NEBULA
// ============================================================

=== sinni_nebula ===

The bridge is dark.

Your Ops has taken up this new policy of dimming the lights on a 12-hour cycle. "Keeps our circadian rhythms steady," he claimed after reading it once in some book. "The human mind needs periodic rest," he claims. On restless nights like this one, all you've noticed is that it's become harder to navigate your own damn ship. You dink your head against an overhang that you swear wasn't there before.

Groaning, you find a seat. There's just a skeleton crew here at the moment. Among them, Sinni.
* ["Nav. Howdy."] -> sinni_nebula_greeting
* ["Wasn't Enya supposed to be on shift?"] -> sinni_nebula_enya
* ["Boo."] -> sinni_nebula_boo

=== sinni_nebula_greeting ===

Sinni looks up from her console.

"Captain."

-> sinni_nebula_drawing

=== sinni_nebula_enya ===

"We exchanged watches," Sinni explains. "She had personal matters."

* ["Don't let her slack off."] -> sinni_nebula_enya_2
* ["Don't let her push you around."] -> sinni_nebula_enya_2

=== sinni_nebula_enya_2 ===

Sinni nods once, her face colored by the blue glow of her console.

"I won't."

-> sinni_nebula_drawing

=== sinni_nebula_boo ===

Sinni doesn't turn around.

"Captain."

-> sinni_nebula_drawing

=== sinni_nebula_drawing ===

Now that you're closer, you can see Sinni fiddling with something in her lap. It's a TriPad. She has a stylus in hand and every now and then, she traces a line over the screen, adding another curve to the touchpad.

* ["What are you doing?"] -> sinni_nebula_2

=== sinni_nebula_2 ===

"This."

Sinni enlarges a section of her display. A nebula fills the screen, its wispy contours traced in thin white lines. She makes an adjustment, and the image resolves into a tangled web of edges and filaments.

"Mapping density gradients," she explains.

* ["Aren't nebulae practically vacuum?"] -> sinni_nebula_3

=== sinni_nebula_3 ===

"Correct."

Sinni traces another line across the screen.

"The densities are far too low to present any navigational hazard. Even the thickest regions are nearly empty."

She draws another curve.

* ["Then what's the point?"] -> sinni_nebula_4

=== sinni_nebula_4 ===

"Look here."

Sinni turns the TriPad toward you and enlarges two overlapping filaments.

"They appear to be connected."

She rotates the image. The two filaments separate, revealing an enormous gulf between them.

"Half a light-year apart."

You look at the gap. On the display, it's barely the width of your finger.

"The whole complex extends across several light-years. Larger than the entire Samsarra system."

Sinni slowly rotates the reconstruction. What had appeared to be a single tangled cloud begins separating into great sheets and folds, some extending far behind the others.

"The dust absorbs starlight and emits the energy again in the far-infrared. We can reconstruct its structure from those emissions."

She brings up a second image alongside the first. The clouds are almost identical, but not quite. A few of the nearer filaments have shifted against the more distant ones.

* ["It's moving."] -> sinni_nebula_5

* ["What's different between these two?"] -> sinni_nebula_6

=== sinni_nebula_5 ===

"Half-right. We are."

Sinni points toward one of the nearer clouds.

-> sinni_nebula_6

=== sinni_nebula_6 ===

"Parallax. The fleet has changed its position relative to the nebula."

She advances the two images, one over the other. The nearer structures drift across those behind them, revealing folds and gaps that were previously invisible.

"We cross in hours what these clouds take millennia to change. "

She returns to her drawing. For a while, you watch her work. A line here, another there. She seems quite absorbed in it.

* ["So what are you making?"] -> sinni_nebula_7

* ["You still haven't told me what this is for."] -> sinni_nebula_7

=== sinni_nebula_7 ===

Sinni pauses.

Then she looks down at the TriPad.

"Mm."

She makes a final stroke with her stylus. "Here."

She places the TriPad on the console and transfers the image to the main display. The web of white lines expands across the bridge, hundreds of thin contours suspended against a black background.

Sinni selects another layer.

Then another.

The first hints of color appear along the filaments. Deep crimson spreads across one of the nearer clouds, fading into violet and indigo along its edges. Beyond it, an immense sheet of dust emerges in brilliant gold, its folds catching the light of stars hidden somewhere behind it.

More colors bloom across the display. Blues, reds, and greens, each tracing a different part of the reconstructed cloud. The tangled lines resolve into vast, luminous structures, billowing across the screen like some impossible ocean frozen in motion.

The whole bridge is bathed in color. Everyone in the skeleton crew turns to look at the majesty.

Sinni sits back.

// ============================================================
// UI IMAGE: SINNI'S NEBULA PAINTING
// ============================================================
// Display artwork here, before the player dialogue choices.
//
// Image: "Spitzer and Hubble Create Colorful Masterpiece"
// Source:
// https://science.nasa.gov/asset/hubble/spitzer-and-hubble-create-colorful-masterpiece/
//
// IMPLEMENTATION NOTE:
// Show the image in the Starsector dialogue UI.
// Display a visible, unobtrusive credit directly below the image:
//
// "Image: NASA/JPL-Caltech; NASA/ESA,
// T. Megeath (University of Toledo), M. Robberto (STScI)"
//
// Also retain the full attribution in the mod's asset credits.
// Do not display these implementation comments as dialogue.
// ============================================================

* ["You were drawing?"] -> sinni_nebula_art
* ["That's beautiful."] -> sinni_nebula_beautiful
* ["So not work at all."] -> sinni_nebula_navigation

=== sinni_nebula_art ===

"Yes."

Sinni looks at the image.

* [Continue.] -> sinni_nebula_end
* ["You know you're on the clock right?"] -> sinni_nebula_emergency_burn

=== sinni_nebula_beautiful ===

Sinni turns toward you.

A small smile appears on her face.

* [Continue.] -> sinni_nebula_end
* ["You know you're on the clock right?"] -> sinni_nebula_emergency_burn

=== sinni_nebula_navigation ===

"No."

She studies the image for another moment.

"Not everything has to be."

* [Continue.] -> sinni_nebula_end
* ["You know you're on the clock right?"] -> sinni_nebula_emergency_burn

=== sinni_nebula_emergency_burn ===

"Captain." Sinni rises and bows. "I just remembered. I have personal matters."

Your nav flees.
-> sinni_nebula_end_2

=== sinni_nebula_end ===

"Captain." Sinni rises and bows. "Enya should be here soon."
-> sinni_nebula_end_2

=== sinni_nebula_end_2 ===

You look again at the nebula. The colors are still slowly shifting as Sinni makes minute corrections to her work.

Somewhere in the immense darkness outside, the real clouds continue their almost imperceptible motion.
[skill gained: nebula plotting: -10% sensor profile.]

* [Leave.] -> sinni_system_menu
* [Set Sinni's drawing as your screensaver.] -> sinni_system_menu

// BLACK HOLE

=== sinni_black_hole ===

You awaken to a faint scraping noise.

For a while, you lie still and listen in the darkness of your quarters. There are any number of things aboard a starship that might scrape, rattle, or otherwise disturb your sleep, and most of them are someone else's problem. It's why you became a fleet captain after all. You decide that this one can wait until later.

The noise comes again.

You half open your eyes. On the narrow shelf above your bunk sits a metal cup, one of several small possessions that have survived your travels across the Sector. You can faintly see the edge of the cup peeking out from under the shelf. As you watch, it begins to slide, almost imperceptibly, toward the edge of the shelf.

Over the next several minutes, it makes its slow progress across the shelf, occasionally stopping as some minute change in the ship's movement arrests its travel. You follow it with your eyes, increasingly aware that something ought to be done about the situation. Unfortunately, the rest of your body has yet to agree.

Eventually, the cup reaches the edge.

+ [Close your eyes. Let it happen.] -> sinni_black_hole_cup_acceptance
+ [Raise your hand. Stop it.] -> sinni_black_hole_cup_defiance

=== sinni_black_hole_cup_acceptance ===

It falls.

The cup strikes you squarely on the nose, then drifts away in the ship's low gravity.

* [Get up and find out what the hell is going on.] -> sinni_black_hole_bridge

=== sinni_black_hole_cup_defiance ===

It falls past your hand.

The cup strikes you squarely on the nose, then drifts away in the ship's low gravity.

* [Get up and find out what the hell is going on.] -> sinni_black_hole_bridge

=== sinni_black_hole_bridge ===
// Runtime illustration: chief_navigator_sinni_black_hole, credit below it: Black Hole with Accretion Disk Visualization (2024) / Image: NASA/JPL-Caltech/R. Hurt (IPAC)

You return to the bridge to find most of the navigation overlays missing.

Collision warnings remain active, the tactical plot is untouched, and the navigation computer continues counting down to your destination. Only the forward observation feed has been cleared.

At its center hangs the black hole.

Its shadow is almost circular, but not quite. One side is subtly flattened, the opposite edge drawn farther out, giving the darkness a lopsided shape that becomes more apparent the longer you stare at it.

A band of incandescent matter cuts across its face.

That same band seems to climb impossibly upward behind the black hole, folding over the darkness into a brilliant arc before plunging down the other side. Beneath it, thinner rings of light crowd against the shadow.

Sinni stands at the navigation console, watching it. You note the path is slightly deviated from when you went to rest.

* ["Nav. Thought we weren't passing so close to the black hole."] -> sinni_black_hole_overlays
* ["Nav. I have a problem so you have a problem."] -> sinni_black_hole_overlays
* ["Nav. Have you seen my mug?"] -> sinni_black_hole_mug

=== sinni_black_hole_overlays ===

"Captain." Sinni turns in her seat. "You have a mark on your face."

+ ["Your fault."] -> sinni_black_hole_gravity
+ ["I was thinking you could explain that."] -> sinni_black_hole_gravity
+ ["Never mind. Why are we so close to that thing?"] -> sinni_black_hole_gravity

=== sinni_black_hole_mug ===

"Captain." Sinni turns in her seat. "You took it with you after your shift."
+ ["I know. It mauled my face."] -> sinni_black_hole_gravity
+ ["It's not where I left it."] -> sinni_black_hole_gravity
+ ["Never mind. Why are we so close to that thing?"] -> sinni_black_hole_gravity

=== sinni_black_hole_gravity ===

Sinni glances at your face, then at the navigation display.

"I made a course correction. The inertial compensators took a moment to adjust."

She checks the readout.

"Less than a hundredth of standard gravity. Nothing dangerous."

She looks at your nose again.

"Sorry."

You look past her toward the forward observation feed. The usual range markers, course annotations, and sensor readouts are conspicuously absent.

* ["And what happened to the overlays?"] -> sinni_black_hole_overlays_question

=== sinni_black_hole_overlays_question ===

"Turned them off."

* ["I gathered that."] -> sinni_black_hole_why
* ["Isn't that dangerous?"] -> sinni_black_hole_danger
* ["Genius. No warnings means no enemies."] -> sinni_black_hole_object_permanence

=== sinni_black_hole_why ===

"They were in the way."

She points toward the observation feed. Your trajectory carries the fleet safely past the black hole before bending outward again. The course passes almost perfectly beneath the distorted ring.

"We are fine."

* ["You plan this?"] -> sinni_black_hole_route

=== sinni_black_hole_danger ===

"No."

Sinni taps one of the secondary displays.

The navigation computer is still running. Collision warnings remain active, the tactical plot is untouched, and your projected trajectory remains exactly where it was.

She points toward the observation feed. Your trajectory carries the fleet safely past the black hole before bending outward again.

The course passes almost perfectly beneath the distorted ring.

* ["Did you plan this?"] -> sinni_black_hole_route

=== sinni_black_hole_object_permanence ===
Sinni looks at you.

"They can still see us."

* ["Damn."] -> sinni_black_hole_object_permanence_2

=== sinni_black_hole_object_permanence_2 ===
She points toward the observation feed. Your trajectory carries the fleet safely past the black hole before bending outward again. The course passes almost perfectly beneath the distorted ring.

* ["Did you plan this?"] -> sinni_black_hole_route

=== sinni_black_hole_route ===

"Yes."

You wait.

"Adds one minute, forty-one seconds."

* ["So you planned this for the view."] -> sinni_black_hole_view

=== sinni_black_hole_view ===

"Yes."

You look toward the black disk.

The longer you stare at it, the less the image seems to make sense.

For a while, neither of you says anything.

* ["Keep us safe, Sinni."] -> sinni_black_hole_response

=== sinni_black_hole_response ===

"Acknowledged."

Sinni makes a minute correction to the fleet's bearing. But she doesn't take her eyes off the sight before her.

You turn to leave.

+[skill gained: black hole mastery: -50% damage from black holes.]

* [Continue.] -> END

// NEUTRON STAR

// NEUTRON STAR

=== sinni_neutron_star ===
// Runtime: Sinni's portrait on this page; the picture appears on the next page (sinni_neutron_star_brace).
Thirty seconds. # font:small_insignia # style:archive_warning

Twenty-nine. # font:small_insignia # style:archive_warning

Twenty-eight. # font:small_insignia # style:archive_warning

"Come starboard to zero-eight-five! Down ten!"

"Starboard zero-eight-five, down ten, aye!"

Your flagship rolls and pitches beneath you as the fleet's drive bubble strains through another course correction. Behind the navigation pit, relay officers repeat Sinni's commands across the fleet, their voices competing with the alarm.

Red warnings flash across every display. A timer above the navigation plot counts down toward zero.

Ahead, the neutron star turns.

* ["Sinni! Are we going to make it?!"] -> sinni_neutron_star_make_it
* ["Status, Nav!"] -> sinni_neutron_star_status
* [Hold on to something.] -> sinni_neutron_star_brace

=== sinni_neutron_star_status ===

"Margins suboptimal!" Sinni calls out. "H-hold course!"

Her eyes remain fixed on her console. The warning lights stain her silver hair blood-red.

-> sinni_neutron_star_brace

=== sinni_neutron_star_make_it ===

"Yes, Captain!"

Sinni's eyes remain fixed on her console. The warning lights stain her silver hair blood-red.

-> sinni_neutron_star_brace

=== sinni_neutron_star_brace ===
// Runtime illustration: chief_navigator_sinni_neutron_star, credit below it: Artist's impression of merging neutron stars (2017) / Image: ESO/L. Calçada/M. Kornmesser, CC BY 4.0
// Runtime page break before "The pulsar beam catches the fleet."
Ten. # font:small_insignia # style:archive_warning

Nine. # font:small_insignia # style:archive_warning

Eight. # font:small_insignia # style:archive_warning

"Next beam incoming!" Sinni yells. "Brace!"

"Brace!" the ship's PA echoes.

Everyone is already strapped in. Hands still tighten around restraints and console edges. Half the bridge's observation displays sear white.

The pulsar beam catches the fleet.

Your drive field takes the worst of it, spreading the radiation across the bubble, but the impact still shudders through the flagship. An electrical panel spits sparks. Somewhere aft, something heavy comes loose with a distant metallic crash.

Then the light passes.

For a moment, everyone is quiet. There is only the sound of blaring alarms. Your observation displays resolve from a mosaic of pixels as the optical feeds recover.

Sinni is already looking at the timer.

"Thirty-one seconds." # font:small_insignia # style:archive_warning

* ["Until?"] -> sinni_neutron_star_again
* ["Again?"] -> sinni_neutron_star_again

=== sinni_neutron_star_again ===

"Again."

* ["Stand by for the next maneuver!"] -> sinni_neutron_star_again_2

=== sinni_neutron_star_again_2 ===

"Aye!" comes the reply from across the bridge.

You prepare yourself again.

Thirty seconds. # font:small_insignia # style:archive_warning

Twenty-nine. # font:small_insignia # style:archive_warning

Twenty-eight. # font:small_insignia # style:archive_warning

+[skill gained: pulsar timing: -5% fleet supply upkeep.]

* [Continue.] -> END

=== sinni_white_dwarf ===
// Runtime illustration: chief_navigator_sinni_white_dwarf, credit below it: Polluted White Dwarf (Artist's Concept) / Image: NASA/JPL-Caltech

Your duties on the bridge are finished for the day. With the fleet's next course plotted, you leave the watch in the hands of your Officer of the Deck and head for your quarters. It's a rather long trek, and thoughts of your warm room and soft bunk loom large in your mind as you round the corner.

You find Sinni in one of the observation alcoves along the way. She's off duty as well, leaning against the bulkhead with a TriPad in her hands.

The window opticals are centered on the system's primary.

A white dwarf.

Small enough that even magnified, it looks less like a sun than a glinting gemstone punched through the dark.

"Captain." Sinni raises a hand in greeting.

* ["Nav. What're you reading?"] -> sinni_white_dwarf_quote

=== sinni_white_dwarf_quote ===
// Runtime: Sinni's own portrait returns here (ChiefNavigatorPeopleCMD show sinni).

Sinni looks down at her TriPad and reads aloud.

"It was the whiteness of the whale that above all things appalled me. But how can I hope to explain myself here; and yet, in some dim, random way, explain myself I must, else all these chapters might be naught."

* ["Another old story?"] -> sinni_white_dwarf_moby

=== sinni_white_dwarf_moby ===

"Moby-Dick. An Old Earth novel."

Sinni turns her TriPad toward you, showing an animation of an enormous white creature rising from the ocean. A man stands aboard a watercraft, a harpoon in his hands. The creature's pale shell is crisscrossed with scars. Its monstrous bulk towers over the little vessel beneath it. One enormous white claw looms over the vessel, ready to crush it.

It looks like a Volturnian lobster.

"It's about a watercraft captain who pursues a white whale that ate his leg. He soldiers on to the bitter end, losing his seacraft and nearly his entire crew in the attempt."

* ["Sounds like a lousy captain."] -> sinni_white_dwarf_hostile
* ["I like him."] -> sinni_white_dwarf_cooperative

=== sinni_white_dwarf_hostile ===

There comes another one of Sinni's half-smiles.

She cocks her head.

"From one peer to another?"

* ["A captain who puts his crew at risk for a personal vendetta has no business commanding a ship."] -> sinni_white_dwarf_authority
* ["A captain's first duty is to bring their crew home alive."] -> sinni_white_dwarf_crew
* ["What captain sacrifices so much with nothing to show for it?"] -> sinni_white_dwarf_results

=== sinni_white_dwarf_authority ===

"Ahab's first mate would agree with you," Sinni says. "He tried to talk his captain out of it. Tried to remind him of his duty to the watership and her crew."

She glances down at her TriPad.

"It didn't work."

* ["Keep me in check, Sinni."] -> sinni_white_dwarf_sun

=== sinni_white_dwarf_crew ===

"Even at the expense of the mission?"

Sinni regards you thoughtfully.

"Danger is everywhere, Captain."

* ["I'll do all I can, Sinni."] -> sinni_white_dwarf_sun

=== sinni_white_dwarf_sun ===

"Actually, Captain."

What little there is of Sinni's smile disappears. "Can you stop pathing us directly to a jump point while a system's star occludes it? I understand that it's 'inconvenient' to return from your quarters midway through the journey to set a second vector, but flying through a star's corona damages our drive bubble, batters the hull, and compromises combat readiness."

"Additionally," Sinni narrows her eyes. "The crew blames me."

* ["I-I'm sorry."] -> sinni_white_dwarf_apology
* [Look away.] -> sinni_white_dwarf_away
* [Wait. Where did you plot that last vector?] -> sinni_white_dwarf_vector

=== sinni_white_dwarf_results ===

Sinni raises an eyebrow.

"So if he'd killed the whale, would that have made him a 'good' captain?"

* ["Good ordnance is one that lands."] -> sinni_white_dwarf_land

=== sinni_white_dwarf_land ===

"I see." What little there is of Sinni's smile disappears. "So when you path us to a jump point while the system's star occludes it, you mean to fly us directly into it? I understand that it's 'inconvenient' to return from your quarters midway through the journey to set a second vector, but flying through a star's corona damages our drive bubble, batters the hull, and compromises combat readiness."

"Additionally," Sinni narrows her eyes. "The crew blames me."

* ["I... was testing you all."] -> sinni_white_dwarf_excuse
* [Look away.] -> sinni_white_dwarf_away
* [Wait. Where did you plot that last vector?] -> sinni_white_dwarf_vector

=== sinni_white_dwarf_apology ===

"Thank you, Captain." Her voice is unusually curt.

Sinni returns her attention to her TriPad.

-> sinni_white_dwarf_return

=== sinni_white_dwarf_excuse ===

"I see."

Sinni does not look convinced.

-> sinni_white_dwarf_return

=== sinni_white_dwarf_away ===

Sinni lets the silence linger, then looks back down at her TriPad.

-> sinni_white_dwarf_return

=== sinni_white_dwarf_vector ===

You suddenly feel a strong desire to return to the bridge.

Sinni watches you for a moment, then returns to her reading.

-> sinni_white_dwarf_return

=== sinni_white_dwarf_cooperative ===

There comes another one of Sinni's half-smiles.

"Even knowing how it ends?"

* ["Captains lead the way."] -> sinni_white_dwarf_lead
* ["Giving up isn't my style."] -> sinni_white_dwarf_resolve
* ["You can't turn tail at the first sign of danger."] -> sinni_white_dwarf_courage
* ["If something ate my leg, I'd want revenge too."] -> sinni_white_dwarf_revenge

=== sinni_white_dwarf_lead ===

"Oh. So you mean to lead us into a sun, Captain?"

* ["What?"] -> sinni_white_dwarf_cooperative_sun

=== sinni_white_dwarf_resolve ===

"An admirable quality."

Sinni considers this for a moment.

"Though sometimes, Captain, knowing when to change course is just as important."

* ["What?"] -> sinni_white_dwarf_cooperative_sun

=== sinni_white_dwarf_courage ===

"Of course."

Sinni tilts her head.

"But that's not true for 'unnecessary' danger."

* ["What?"] -> sinni_white_dwarf_cooperative_sun

=== sinni_white_dwarf_revenge ===

Sinni looks at you curiously.

"Have any of the local stars offended you, Captain?"

* ["What?"] -> sinni_white_dwarf_cooperative_sun

=== sinni_white_dwarf_cooperative_sun ===

What little there is of Sinni's smile disappears.

"Can you please stop pathing us directly to a jump point while a system's star occludes it? I understand that it's 'inconvenient' to return from your quarters midway through the journey to set a second vector, but flying through a star's corona damages our drive bubble, batters the hull, and compromises combat readiness."

"Additionally," Sinni narrows her eyes. "The crew blames me."

* ["I... was speaking figuratively."] -> sinni_white_dwarf_lead_excuse
* [Look away.] -> sinni_white_dwarf_lead_away
* [Wait. Where did you plot that last vector?] -> sinni_white_dwarf_lead_thought

=== sinni_white_dwarf_lead_excuse ===

"Of course, Captain."

Sinni picks up her TriPad again.

-> sinni_white_dwarf_return

=== sinni_white_dwarf_lead_away ===

Sinni watches you for a moment before returning her attention to her TriPad.

-> sinni_white_dwarf_return

=== sinni_white_dwarf_lead_thought ===

You try to recall the last course you plotted before leaving the bridge.

You aren't entirely certain you like the answer.

-> sinni_white_dwarf_return

=== sinni_white_dwarf_return ===

* ["So why were you reading that story, anyway?"] -> sinni_white_dwarf_reminded

=== sinni_white_dwarf_reminded ===
// Runtime illustration again: chief_navigator_sinni_white_dwarf, same credit lines as the opening page.

Sinni looks out through the observation window.

Beyond the glass, the white dwarf shines in the darkness.

"I was reminded of it."

+[skill gained: remnant economy: -10% fleet supply upkeep.]
* [Continue toward your quarters.] -> END

=== sinni_main_sequence ===
// Runtime illustration: chief_navigator_sinni_main_sequence (ESO/L. Calçada, eso1402a, CC BY 4.0: artist's impression of a Sun-like star).

It's a quiet day aboard the ship.

You flip through your TriPad's messaging systems. The usual menagerie of requisition requests, personnel matters, and petty disputes is notably absent from your inbox.

Sinni's pre-jump analysis indicated that this system was exceptionally stable despite being outside of the Core Worlds. So in the interest of morale, your ship is operating at half-readiness, giving your crew a well-deserved break. Most have holed themselves up in the mess, exchanging idle spacer gossip as they shovel down reheated rations.

So you have time.

+ [Take a walk around the ship.] -> main_walk
+ [Get some food.] -> main_food
+ [Play some Chess960.] -> main_chess

=== main_walk ===
// Portraits: Sinni alone; when Isa is recruited, Sinni and Isa (ChiefNavigatorPeopleCMD show sinni isa).
You pass some of your men as you leave your quarters. They salute or joke with you, depending on their temperament. Two ratings engaged in some animated discussion fall conspicuously silent at your approach.

A pair of engineering technicians {boolean IsaRecruited | and your chief engineer} have taken advantage of the lull in operations to remove a section of the passageway's deck plating. One is reading off figures from a diagnostic instrument while the other makes minute adjustments to the wiring. Saluting, the technicians make room for you to pass. {boolean IsaRecruited | Isa gives you a wink and a slap across the back.}

Beneath the ship's usual bouquet of recycled air, machine lubricant, and human habitation, you detect something distinctly vegetal.

+ [Follow the scent.] -> main_tomatos

=== main_food ===
The usual fare awaits you in the mess. Lurking in several self-warming tins is a familiar sight -- some fluffy yellow syn-protein, some beige-colored grain mush and rehydrated sausages sitting in a pool of their own oil. Behind the counter, a member of the galley staff is negotiating the contents of a foil brick into an industrial reconstitutor with a ladle. The machine emits a loud hiss before depositing another helping of steaming yellow fluff into one of the tins.

You retrieve a tray from the galley. There's something else.

A number of your men have garnished their rations with small halves of some kind of green fruit.

"All out, Captain," the cook informs you when you get to the counter. "Nav dropped off a whole box of whatever those were this morning."

That won't do.

+ [Go looking for your toppings.] -> main_tomatos


=== main_chess ===
A Chess960 round robin is underway in the mess, played on shared holofeed between competing TriPads. The current standings and starting arrangement of pieces for each round have been scrawled in grease pencil, ostensibly to discourage any accusations of preferential treatment.

One of the ratings gets up to leave, collecting both his winnings and a round of derision from his opponents for cutting while he was ahead.  As the man strides off with his bounty of sugary snack rations and millicredit chips, you pick out an unusual currency in his arms.

Some kind of small green fruit.

"Nav brought a whole box of them, told us to help ourselves." Your head bodyguard smiles at you as you approach the table. Yvan has collected a very large amount of fruit from his matches. "Want in? Go get some from her."

+ [Look for your entry fee.] -> main_tomatos

=== main_tomatos ===
// Portraits: Sinni alone (clears Isa from the walk page).
You see green and life.

The observation deck has been repurposed for a somewhat unconventional use. Several plastic cargo containers have been repurposed and hauled out into the sunlight, each hosting a plant supported by a thin length of wire. The specimens are modest in stature but their foliage is dense enough to obscure the individual stems, and nestled among the serrated leaves are clusters of that small green fruit. Fine hairs along the stems are made luminous by the light of the local star. Here and there are little yellow flowers, some of which bear colored tags.

Sinni is seated on an upturned crate, snipping away at the plants with a pair of clippers.

She doesn't look up before greeting you.

"Captain."

* [Hold your hand out.] -> child
* ["Heggie tax."] -> tax

=== child ===
Without looking up, Sinni selects a cluster from the foliage, snips it off at the stem and deposits it in your palm.
* ["What have you got growing here?"] -> gramato_diamond_farms_trademark

=== tax ===
"Aye."

Sinni clips off some of the fruits and holds them out to you.
* ["What have you got growing here?"] -> gramato_diamond_farms_trademark

=== gramato_diamond_farms_trademark ===
"Gramatoes." Sinni parts the foliage to reveal a particularly promising cluster. "They're usually in my storage space under lamps. I wanted to sun them for their health while we were in a main sequence system."

You pop one into your mouth.

+ ["--!"] -> taste
+ ["That's delicious."] -> taste

=== taste ===

The fruit bursts between your teeth with a satisfying pop, releasing a flood of sweet, acidic juice. There is a distinctly savory quality to it beneath the sweetness.

"Have you had them before?"

* ["Rarely. On founding day in our arcology on Chicomoztoc, the canteen put fruit on every tray."] -> chico
* ["Tastes like home. Grew up on Gilead."] -> gilead
* ["Occasionally. On Kazeron, we imported these things."] -> kazeron
* ["Never. Grew up on Sindria. Everything we ate came out of tins."] -> sindria
* ["Yeah. Reminds me of the summer markets on Eochu Bres."] -> eochu
* ["We tried growing on Chalcedon. Ludd knows the earth didn't make it easy."] -> chalcedon
* ["Once on Umbra. Raiders brought back a food freighter."] -> umbra
* ["From Nova Maxios. I was an adult before I saw anything growing."] -> nova
* ["Somewhat. Grew up on a little farming world out in the fringe."] -> planet
* ["No. Came from an indy station."] -> indy

=== chico ===
// UI NOTE: Display the vanilla world/market illustration for Chicomoztoc in the dialog visual panel upon entering this knot. Keep it displayed through any follow-up choices.

Sinni rests her clippers on her knee.

"Pleasant memories, Captain?"

* ["Always. I'd crush the fruit onto my bread and eat it like that."] -> chico_last
* ["Always the first thing I ate."] -> chico_first

=== chico_last ===
"They're good on toast."

Sinni glances down at the cluster in her hand.

"A little salt, too."

-> chico_gift

=== chico_first ===
Sinni glances towards the door, where the sounds of off-duty spacers going about their business are faintly audible.

"No need to hurry here, Captain."

-> chico_gift

=== chico_gift ===
Sinni turns the cluster in her hand. With her thumb she works off the smallest, undeveloped fruit and drops it into the planter. The rest she lays across your palm, stem and all.

"I wish you many more pleasant surprises."

* [Continue.] -> homeworld_end

=== gilead ===
// UI NOTE: Display the vanilla world/market illustration for Gilead in the dialog visual panel upon entering this knot. Keep it displayed through any follow-up choices.
"Mm. Then you're qualified to judge them."

Sinni sets her clippers down on her lap. She waits while you finish chewing.

* ["Just as delicious."] -> gilead_1
* ["Nothing beats home."] -> gilead_3


=== gilead_1 ===
Sinni beams. She picks a gramato for herself and eats it then and there.

"Help me source some different cultivars from Gilead on our next stop, Captain."

She retrieves her TriPad and makes a little addition to what appears to be a remarkably extensive list of seeds.

* [Continue.] -> homeworld_end

=== gilead_3 ===
"Of course." Sinni nods. "You'll have to help me find the ones you remember, Captain."

She brings up her list of cultivars on her TriPad.

"Even a description would help."

* [Continue.] -> homeworld_end


=== kazeron ===
// UI NOTE: Display the vanilla world/market illustration for Kazeron in the dialog visual panel upon entering this knot. Keep it displayed through any follow-up choices.
"These are local."

Sinni taps the side of the planter with her clippers. A smile.

"Competitive with Kazeron's imports, I hope."

* ["I'm feeling tariff-y today." (hold out your hand)] -> kazeron_1
* ["Open a farm there. You'd bankrupt the navarchs."] -> kazeron_2


=== kazeron_1 ===
Sinni looks at your outstretched hand, then surveys the rather diminished yield of her little agricultural enterprise.

"These are the last ones, Captain."

Nevertheless, she reaches into the foliage and clips off another cluster, depositing it in your palm.

* [Continue.] -> homeworld_end


=== kazeron_2 ===
"On Kazeron?"

Sinni shakes her head. She appears to have given the proposition at least some consideration.

"The heating expenses alone, Captain."

* [Continue.] -> homeworld_end


=== sindria ===
// UI NOTE: Display the vanilla world/market illustration for Sindria in the dialog visual panel upon entering this knot. Keep it displayed through any follow-up choices.
"No canning here, Captain."

Sinni selects another fruit for you. A little five-pointed arrangement of leaves remains attached to its crown.

"Though perhaps pickling jars in a few weeks." She nods at the gramato. "Mind the stem."

* [Continue.] -> homeworld_end


=== eochu ===
// UI NOTE: Display the vanilla world/market illustration for Eochu Bres in the dialog visual panel upon entering this knot. Keep it displayed through any follow-up choices.
"Mm. We also had markets on Eventide."

Sinni clips off another cluster for you.

"Despite the political tension, I always wanted to visit."

* ["What did you want to see?"] -> eochu_1


=== eochu_1 ===
"The fjords."

Sinni considers this. She selects a gramato from the cluster in her hand.

"And the markets, now."

* [Continue.] -> homeworld_end

=== chalcedon ===
// UI NOTE: Display the vanilla world/market illustration for Chalcedon in the dialog visual panel upon entering this knot. Keep it displayed through any follow-up choices.
"What did you grow?"

Sinni sets her clippers down. You appear to have piqued her interest.

* ["Mostly grain."] -> chalcedon_1
* ["Vegetables, when the earth permitted."] -> chalcedon_2
* ["Fruits for the village."] -> chalcedon_2


=== chalcedon_1 ===
"Haven't tried grains."

Sinni looks over the containers.

"Space constraints."

The sum of her agricultural holdings amounts to several square meters of repurposed cargo space. You can tell from experience that even a successful harvest of grain would probably furnish the galley with enough flour for a single loaf.

* [Continue.] -> homeworld_end


=== chalcedon_2 ===
"Then I'd appreciate your advice, Captain."

Sinni parts the foliage of one of the less successful specimens. Its lower leaves have developed a curious yellow discoloration, quite unlike the healthy green of its neighbors.

"I've adjusted the nutrient composition twice."

The two of you spend some time discussing the peculiarities of growing things in such a small quantity of earth.

* [Continue.] -> homeworld_end


=== umbra ===
// UI NOTE: Display the vanilla world/market illustration for Umbra in the dialog visual panel upon entering this knot. Keep it displayed through any follow-up choices.
You remember the cold coming off the crates as they cracked them open on the dock. Somebody had brought a scale. By the time you got to the front, they were selling the split ones by the handful.

"Was it tasty?" Sinni says.

* ["I had to fight for it. Best meal of my life."] -> umbra_2
* ["Not the best. But on Umbra, it was a feast."] -> umbra_2
* ["I'd rather not talk about it."] -> umbra_2

=== umbra_2 ===
She works a wayward shoot free of its wire and lays it across the back of her hand. You wait while she clips it.

"Make sure you eat well here, Captain."
* [Continue.] -> homeworld_end

=== nova ===
// UI NOTE: Display the vanilla world/market illustration for Nova Maxios in the dialog visual panel upon entering this knot. Keep it displayed through any follow-up choices.
Sinni rests her clippers on her knee.

"What was it?"

* ["Sanitation dropped a septic bin between landing pads. There was the tiniest leaf growing in the muck."] -> nova_2

=== nova_2 ===

Sinni brushes a little soil away from the edge of the planter. A seedling has come up against the plastic.

"Even a little land gives."

* [Continue.] -> homeworld_end


=== planet ===
// UI NOTE: Display a representative illustration of a generic rural farming planet, if available. Do not associate this background with a named market.
"Help me then."

Sinni gestures with her clippers towards the plant at the end of the row. It scarcely reaches the rim of its container. A little red tag hangs from its wire.

"First one to ripen. I marked it for seed."

She gets up from the crate so you can have a look. Beneath the leaves, one gramato has gone pale around the stem.

* ["Save it. Back home, a week early could make the harvest."] -> planet_early
* ["Wait for the next cluster. Sometimes a plant puts everything it's got into the first one."] -> planet_wait

=== planet_early ===
Sinni takes out her TriPad and brings up a list of dates.

"Nine days ahead of the others."

She tucks the fruit back under the leaf.

"I'll give it a bin of its own next time."

* [Continue.] -> homeworld_end

=== planet_wait ===
Sinni bends down until she's at eye level with the planter. A second cluster is just visible behind the first, each fruit about the size of a pinhead.

"Two weeks, maybe."

She slides the red tag up the wire until it hangs level with the new cluster.

* [Continue.] -> homeworld_end

=== indy ===
// UI NOTE: Display a representative illustration of a generic independent station, if available. Do not associate this background with a named market.
Sinni regards you for a moment before turning back to her plants.

She searches amongst the foliage for a particularly good cluster, clips it from the vine and hands it to you.

"Come by whenever you like, Captain."

She indicates the containers with her clippers.

"There'll be more in a few weeks."

* [Continue.] -> homeworld_end

=== homeworld_end ===
// Runtime illustration: chief_navigator_sinni_main_sequence (ESO/L. Calçada, eso1402a, CC BY 4.0: artist's impression of a Sun-like star).
The Sol-like star outside the optical burns bright. The observation deck affords the peculiar experience of sunlight without a sky. Green leaves cast intricate shadows upon the deck plating, disturbed from time to time by the ministrations of your chief navigator.

You leave your nav to her little patch of greenery.

// Highlighted (SetTextHighlights):
[income gained: Gramato Sales, +500 credits per month.]

* [Continue.] -> sinni_system_menu

// GIANT OR MASSIVE STAR
// Supplied November 30, 2026. One scene for every giant and massive star.
// Runtime entries: sinni_giant_star (orange/red giant) and sinni_massive_star
// (blue giant, blue supergiant, red supergiant) both open this scene.
// {color} follows the subtype: orange giant = orange, blue giant and blue
// supergiant = blue, otherwise red.
// The supplied draft repeated "Sinni closes the recording..." and "The bridge
// has by now recovered..." around the messenger line; runtime keeps one copy.
// Runtime: "All hands to battle stations!" completes the scene and spawns a
// hostile pirate formation (Cerberus, Hound, pristine Kite (S)) 2,400 units
// behind the fleet, once per campaign. Destroying it leaves one pristine
// Kite (S) wreck with guaranteed recovery (SinniGiantAmbush.java).

=== sinni_giant_star ===

{
    - system_subtype == "orange_giant":
        ~ color = "orange"
    - system_subtype == "blue_giant" or system_subtype == "blue_supergiant":
        ~ color = "blue"
    - else:
        ~ color = "red"
}

The entire bridge is {color} and black when you get there. The volume of the giant, supermassive star completely dominates the opticals, occupying every pixel of every screen with the same omnipresent hue. Every face, every surface has melted into the same color and every valley, every shadow has been cast into the same impenetrable black. Soft footfalls punctuate the quiet of the bridge as you make your way between the consoles. Right before you trip over a deckhand's outstretched foot, invisible in the shadows beneath his console.

"Sorry, Captain."

From somewhere in the black beneath the adjacent console comes the sound of someone hurriedly retracting their legs.

You fumble your way into your captain's chair.

At the navigation console in front of you is a familiar sight. Sinni, her white hair dyed {color}, sits motionless at her station. Thin pulses of light traverse her displays, accompanied by the soft chirping of her instruments. Her headphones are on and her eyes are closed in deep concentration. Ever since she came aboard, you've taken considerable comfort in the sight of her at station. How many times now has she sensed an enemy before your sensors did, or guided your fleet under treacherous stars? Under her watch, precious little escapes--

Her head nods forward.

* ["You're kidding."] -> sinni_giant_arise
* ["Sinni. Sinni!"] -> sinni_giant_arise
* [Pick up the nearest object and throw it.] -> sinni_giant_assault

=== sinni_giant_assault ===

You pick up your navigation pad and fling it. It carves a leisurely arc in the ship's low sim-gravity before lightly tapping the back of your nav's head.

Sinni's headphones slip forward.

-> sinni_giant_arise

=== sinni_giant_arise ===

Sinni straightens in her seat.

"Captain."

She consults the navigation display.

"Still on course."

* ["You were asleep?"] -> sinni_giant_asleep
* ["Is everyone on this bridge asleep?"] -> sinni_giant_everyone
* ["Am I the only one awake?"] -> sinni_giant_comfortable

=== sinni_giant_asleep ===

"Apologies."

Sinni adjusts her headphones.

-> sinni_giant_explanation

=== sinni_giant_everyone ===

"Apologies."

Sinni looks around the bridge.

Several of your men have become conspicuously attentive to their instruments.

"Not anymore."

-> sinni_giant_explanation

=== sinni_giant_comfortable ===

She straightens her uniform and sniffs.

"Apologies, Captain."

-> sinni_giant_explanation

=== sinni_giant_explanation ===

* ["Those damn opticals are hypnotic. Turn them off."] -> sinni_giant_optics_off
* ["Enough of the mood lighting."] -> sinni_giant_optics_off

=== sinni_giant_optics_off ===

"Aye."

The primary disappears from the opticals. For a moment, the bridge is plunged into near darkness before the overhead lighting comes on. A number of your men blink rather painfully.

Sinni regards the now vacant opticals.

"May I keep one?"

* ["One."] -> sinni_giant_optics_one
* ["No."] -> sinni_giant_optics_none
* ["One if you stay awake this time."] -> sinni_giant_optics_one_with_tea

=== sinni_giant_optics_one ===

"Thank you, Captain."

The giant returns to the optical nearest her station, bathing one side of her face in {color}.

-> sinni_giant_discussion

=== sinni_giant_optics_none ===

"Aye."

She regards the blank optical for a moment longer before returning to her instruments.

-> sinni_giant_discussion

=== sinni_giant_optics_one_with_tea ===

~ sinni_tea_requested = true

"Wilco."

The giant returns to the optical nearest her station.

Sinni reaches beneath her console and produces her tea flask. She gives it a shake. Empty. She looks over her shoulder.

"Messenger." A young rating comes to attention. "Please fetch hot water from the galley."

-> sinni_giant_discussion

=== sinni_giant_discussion ===

* ["Why were the opticals on?"] -> sinni_giant_optics_why
* ["More sightseeing?"] -> sinni_giant_sightseeing

=== sinni_giant_optics_why ===

"I wanted to see something, Captain."

-> sinni_giant_convection

=== sinni_giant_sightseeing ===

"A little."

-> sinni_giant_convection

=== sinni_giant_convection ===

// UI IMAGE: ANTARES - RED SUPERGIANT
// Asset source: eso1726b.jpg
// Image credit: ESO/M. Kornmesser (CC BY 4.0)
// Source: https://www.eso.org/public/images/eso1726b/
// License: https://creativecommons.org/licenses/by/4.0/
// Runtime illustration (rule group sinni_giant_image): chief_navigator_sinni_red_supergiant,
// or chief_navigator_sinni_blue_supergiant (recolored copy) when {color} is blue.

Sinni calls up an image of the primary on her display and begins to reduce its magnification. For some time there is no appreciable change. Presently, a fine crescent of black appears at its edge, widens, and admits a few rather unremarkable stars into view.

Only now, with something of the surrounding heavens restored to the image, does the enormity of the thing become apparent. There are stars whose surfaces the eye can comfortably traverse from one limb to the other. Here, even at this considerable distance, one has to look about as one might look about a landscape. There are lighter and darker provinces of this great expanse of {color}, and in places long, ill-defined boundaries where one gives way to another.

// Runtime page break.

Sinni brings up a second image alongside the first. To your eye they are more or less identical, though the latter bears a timestamp some thirty hours more recent than the former. With her finger she traces the outline of an irregular patch of darker {color} on the first image. Its counterpart on the second is considerably diminished, having been encroached upon by a brighter region to its south.

// Runtime page break.

She sets the images in motion. The surface of the primary boils in accelerated time. Great rafts of incandescent material larger than Chicomoztoc well up from the interior, spread out, and disappear beneath one another. On the surface the temperature is surely unimaginable, the violence inconceivable. It is a silent hell of such extraordinary proportions that its disturbances, seen from here, assume an almost pastoral tranquility. One might as well be watching the passage of clouds over the countryside.

* ["It's moving."] -> sinni_giant_moving

=== sinni_giant_moving ===
// Runtime: Sinni's portrait returns here (ChiefNavigatorPeopleCMD show sinni).

"Convection. Hot material rises from beneath the photosphere, cools, and sinks again."

Sinni restores the feed to its natural speed. The surface of the star becomes, for all practical purposes, immobile.

"I've been following this particular cell since we entered the system. I had hoped to see it disappear before we departed."

* ["Don't put the entire bridge to sleep next time."] -> sinni_giant_end

=== sinni_giant_end ===

"Aye, Captain."

Sinni closes the recording and restores her navigational plot.

The bridge has by now recovered much of its usual industry.

{ sinni_tea_requested:
    The messenger returns from the galley with a kettle and is waylaid at several stations on his way to Sinni's.
}

Your nav settles back into her chair and closes her eyes again.

A few moments pass.

// Runtime page break.

"Captain."

Her eyes open.

"Small enemy formation inbound."

Even as she speaks, your sensors chirp a warning.

* ["All hands to battle stations!"] -> sinni_system_menu

// TRINARY SYSTEM
// Supplied November 30, 2026.
// "You're full" replaces the last snack choice only when the player took
// every earlier snack choice (three of three).

=== sinni_trinary ===

You see Enya's notification on your TriPad before you see her. Something to do with an appendix to the Domain Navigational Handbook, the authority of which she evidently feels has been called into question. There follows a considerable body of text that extends well beyond the confines of the notification box.

This is the sixth informal complaint you've received from Enya this month. Groaning, you round the corner to see what it is this time.

// Runtime page break.

You find your former navigator standing over your current one, a dataslate in one hand and the other planted firmly on the edge of the plotting table. Sinni sits with one leg folded beneath her, attending to a cup of tea. A similar cup has been provided for Enya, along with a little plate of translucent white confections of some Eventide provenance. Neither appears to have been touched.

Between the two women hangs a miniature firmament. Three suns describe their respective circuits about one another, attended by a considerable apparatus of dotted lines, figures, and handwritten annotations. The greater part of the annotations are in one color and in a rather hurried scrawl. Here and there are little corrections in another, considerably neater hand.

// Runtime page break.

"Followed procedure. Done this maneuver a thousand times."

Sinni takes a sip.

"Yes."

"Current ephemerides. Domain-standard propagation. Twelve percent reserve on drive-field tolerance."

"Yes."

The old navigator's jaw tightens.

"Then what the hell is wrong with it? 'Chief'?"

* ["I'd also like to know."] -> sinni_trinary_problem
* ["You're talking to your ranking officer. Treat her like it."] -> sinni_trinary_getting_along
* [Let Sinni answer.] -> sinni_trinary_problem

=== sinni_trinary_getting_along ===

Enya draws herself up.

"Apologies... Chief."

Sinni inclines her head.

"Accepted."

* ["Now, what's wrong with the route?"] -> sinni_trinary_problem

=== sinni_trinary_problem ===

Sinni sets down her cup and reaches into the firmament. With two fingers she enlarges a little cluster of figures in Enya's hand, beside which she has written a set of her own.

"Here, Lieutenant Commander."

"We've been over that."

"Yes."

"That's the solution given by the Domain propagator."

Sinni nods.

"I disagree with the propagator."

* ["On what grounds?"] -> sinni_trinary_custom
* ["Something wrong with the software?"] -> sinni_trinary_custom
* [Help yourself to one of the confections.] -> sinni_trinary_snack

=== sinni_trinary_snack ===

~ trinary_snacks += 1

It is pleasantly chewy, with a rather delicate floral sweetness.

Sinni moves the plate a little closer to you.

-> sinni_trinary_custom

=== sinni_trinary_custom ===

Sinni brings up a second model of the system alongside the first. The three suns resume their respective circuits in duplicate.

"Whose propagator is that?" Enya asks.

"Mine."

Enya looks up from the table.

"Yours?"

"Yes. I wrote it."

* ["Something wrong with the Domain one?"] -> sinni_trinary_why
* ["You wrote your own navigational software?"] -> sinni_trinary_why

=== sinni_trinary_why ===

Sinni enlarges one of the suns until it occupies most of the plotting table. Its surface is divided into a great number of little cells, each furnished with an arrow indicating the direction of flow.

Enya bends over the table.

"Einstein-Infeld-Hoffmann?"

"Yes."

"Relativity is already accounted for in Domain Standard."

"In their orbital mechanics, Lieutenant Commander. Not in their internal dynamics."

// Runtime page break.

Sinni peels away a section of the primary's surface. Beneath it are several concentric layers of cells, each considerably finer than the last.

"Navier-Stokes-Garcia."

Enya gives her an incredulous look.

"You're solving for the interiors of all three stars?"

"Approximately."

* ["The fluid model?"] -> sinni_trinary_garcia
* ["What's Navier-Stokes...?"] -> sinni_trinary_fluid
* [Eat more snacks.]
    ~ trinary_snacks += 1
    -> sinni_trinary_garcia

=== sinni_trinary_fluid ===

"Captain." Sinni picks out another snack. "It is a fluid approximation model. Written about four hundred cycles ago."

-> sinni_trinary_garcia_2

=== sinni_trinary_garcia ===

Sinni nods.

-> sinni_trinary_garcia_2

=== sinni_trinary_garcia_2 ===

"Garcia applies the relativistic correction after each fluid step."

Enya folds her arms.

"Of course. The difference is negligible."

"Ordinarily."

Sinni opens her version beside the standard model.

"I incorporated the correction into the fluid step itself."

She advances both models.

"Here, the difference does not remain negligible."

* ["So you took relativity into account earlier."] -> sinni_trinary_relativity
* ["I'm lost."] -> sinni_trinary_relativity
* [Eat more snacks.]
    ~ trinary_snacks += 1
    -> sinni_trinary_relativity

=== sinni_trinary_relativity ===

// Inject three-body star image here.
// Image: Artist's impression of the triple-star system TIC 470710327.
// Credit: Nora Eisner.
// Source: NASA / Planet Hunters TESS.
// https://science.nasa.gov/science-research/astrophysics/puzzling-triple-star-system-found-by-citizen-scientists-working-on-planet-hunters-tess/
// Runtime illustration: chief_navigator_sinni_trinary.

Sinni overlays the gravitational fields of the three stars. Three immensely deep wells appear, moving about one another. She restores the projected course of your fleet and advances the simulation to your arrival at the jump point.

Two little fleet markers come to rest at considerably different addresses in the heavens.

* ["That's a pretty big difference."] -> sinni_trinary_difference

=== sinni_trinary_difference ===

"Yes. The Domain solution puts us here."

Sinni traces the distance between the two markers with her finger.

"I expect us to arrive here."

Enya draws the projection towards herself and takes several measurements, occasionally soliciting a figure from Sinni.

"Four hundred hours clear of the stellar turbulence," she mutters.

The redness has gone from the old woman's face.

* ["When did you write this?"] -> sinni_trinary_bad

=== sinni_trinary_bad ===

"For my thesis in Celestial Physics at Eventide University, Captain."

She helps herself to another confection.

Your former navigator stares at the model for a long while before taking up her stylus and striking out her own annotations, consulting the little figures in Sinni's model as she makes her amendments.

* ["That's it?"] -> sinni_trinary_old_nav

=== sinni_trinary_old_nav ===

"Hmph." Enya strikes out another part of her notes. "I know my betters when I see them."

"I am not your better, Lieutenant Commander." Sinni gestures towards the amended course. "Just the route."

"Hmph."

Sinni rises from her seat and, bringing her hands together within her wide sleeves, affords Enya a deep bow.

"I look forward to continuing to learn from you, Lieutenant Commander."

Enya looks no less grouchy for the courtesy.

* ["You could learn a thing or two as well, Enya."] -> sinni_trinary_replaced
* ["Good work. Both of you."] -> sinni_trinary_both
* {trinary_snacks < 3} [Help yourself to another snack.] -> sinni_trinary_end
* {trinary_snacks >= 3} [You're full. Help yourself to another snack.] -> sinni_trinary_end

=== sinni_trinary_replaced ===

"Captain, I liked you better before this new Chief Nav got here."

Sinni takes another sip.

-> sinni_trinary_end

=== sinni_trinary_both ===

Enya shrugs, and Sinni inclines her head.

-> sinni_trinary_end

=== sinni_trinary_end ===

The amended course propagates across the fleet to a succession of acknowledgement pings. Enya gathers her dataslate, casting one last look at Sinni's equations.

"Send me the source, Chief."

"Of course, Lieutenant Commander."

Enya snatches up the plate of confections and stomps out of the room. Sinni watches her go, exchanges a look with you, and reaches across the table for Enya's untouched tea.

+[skill gained: three-body propagation: -10% survey cost.]

* [Continue.] -> sinni_system_menu

// COMPLETION

=== sinni_all_types_complete ===

Everyone has their favorite spot on the ship. On starships where hundreds, even thousands of people are crammed into a volume that could barely fit a tenth of them comfortably, space is at a premium. So the crew get both creative and territorial. Deckhands plant themselves in 'their spot' in the mess hall. Officers while away the hours in their marked spots in the ship's gymnasium. Even you, the Captain, barely have enough space to stretch your legs in your private quarters. In the less frequented recesses of the ship, choice little patches of deck change hands through an entirely unofficial system of inheritance. A retiring petty officer might bequeath his favorite alcove to a junior rating, who would defend his newfound estate with considerable zeal. Sailing through these unknown seas, your 'space' is your home, your sanctuary and your treasure.

Which is why you know where to find Sinni. This is her spot.

You find her sitting in a dusty alcove on the observation deck, attending to something on her dataslate. The shipboard property market places remarkably little value on this particular piece of real estate. It's a circuitous walk from the mess hall, farther still from the crew quarters, and the less said of the trips to the nearest head, the better.

The opticals overhead do afford a remarkable view, however.

Sinni has made herself quite at home here. Her shoes are neatly arranged against the bulkhead, her flask within arm's reach. Above her dataslate hangs a familiar chart, considerably more elaborate than when you first saw it.

Nebula.

Black hole.

Neutron star.

Brown dwarf.

White dwarf.

Main-sequence star.

Giant star.

Trinary system.

Beside each entry is a system name, a date, and a little link to her personal logs. Some have accumulated a considerable body of supplementary material: sketches, photographs, observations of a decidedly unprofessional nature.

Sinni fills in the last entry and lays her stylus across her lap. For once, she seems content to leave a chart alone.

* ["That's all of them."] -> sinni_all_types_all
* ["You finally finished it."] -> sinni_all_types_finished
* [Say nothing.] -> sinni_all_types_silent

=== sinni_all_types_all ===

"Yes."

Her eyes wander back up the list.

* ["Happy?"] -> sinni_all_types_happy

=== sinni_all_types_finished ===

"Mm."

She runs a finger down the entries.

"Every kind I wanted."

* ["Happy?"] -> sinni_all_types_happy

=== sinni_all_types_silent ===

For a while the two of you regard the little chart in silence.

"Done."

There is unmistakable satisfaction in her voice.

* ["Happy?"] -> sinni_all_types_happy

=== sinni_all_types_happy ===

"Very."

The answer comes with a promptness ordinarily reserved for matters of navigation.

She turns her head towards you. For a woman ordinarily untroubled by silence, she seems to be having some difficulty with this one.

* ["You're welcome."] -> sinni_all_types_thanks
* ["You can just say thank you, Sinni."] -> sinni_all_types_thanks
* ["Worth the detour?"] -> sinni_all_types_worth

=== sinni_all_types_thanks ===

Sinni puts aside her slate and gets to her feet. Bringing her hands together within her sleeves, she affords you a deeper bow than is customary even for her.

"{player_title}... my deepest gratitude."

When she raises her head, she meets your eyes.

"For all of them. It has been my honor to be in your service."

Her gaze returns to the little collection of places and dates.

* ["Then what's next?"] -> sinni_all_types_end

=== sinni_all_types_worth ===

"Yes."

-> sinni_all_types_thanks

=== sinni_all_types_end ===

"Next..."

Sinni considers the question for a while. Her attention wanders from the chart to the stars beyond the observation ports.

"I'd like to explore more."

"Every system is different. Every star. Even two of the same kind aren't the same place."

She looks out upon the firmament.

"And then... beyond the Sector. New worlds."

* ["I want to see that too."] -> sinni_explore
// December 6, 2026: also needs Avi sent off on her expedition (avi_capture.ink).
{devoured_ring_path_known and avi_expedition_sent:
* ["Beyond even the Orion Knot. We'll see the entire universe."] -> sinni_explore_2
}
* ["There's the Orion Knot. We'll figure out its secrets."] -> sinni_fob_ithaca
* ["First, we have work to do in the Persean Sector."] -> sinni_stay

=== sinni_explore ===

The corners of Sinni's mouth lift a little, and for once the expression persists.

"Then I hope to remain your navigator for a long time."

She looks out through the observation ports.

"There are still many systems in the Sector I have never seen. And after those..."

She leaves the thought unfinished.

-> sinni_all_types_close

=== sinni_explore_2 ===

You don't quite catch the expression on Sinni's face before a blur of brown and silver comes lurching towards you. Her wide sleeves envelop your head. For a moment there is little else to your world but the smell of osmanthus.

"Captain... thank you."

When she pulls away, you catch a glimpse of a broad smile. By the time she has arranged her hands within her sleeves, her usual composure has more or less returned.

But there is an unmistakable glint in her eyes.

-> sinni_all_types_close

=== sinni_fob_ithaca ===

"The Orion Knot."

Sinni moves her personal chart aside and opens a considerably older one beside it. Hundreds of navigational fixes describe a broken passage through the deep hyperspace beyond the Persean Sector.

You have seen this chart before.

Helen Argyros's route.

"She sailed it the other way."

Sinni follows the old navigational fixes with two fingers until she arrives at the farthest extremity of the chart.

FOB ITHACA.

* ["And we'd be following her route home."] -> sinni_fob_ithaca_2

=== sinni_fob_ithaca_2 ===

"In her footsteps. Backwards through time."

Sinni regards the old chart with a little smile.

"I like that."

She enlarges the first surviving navigational fix along the route: the Orion Knot. You recognize in her expression the rather abrupt transition from recreation to matters of professional interest.

"I've already begun plotting a course."

-> sinni_all_types_close

=== sinni_stay ===

"Of course."

There is no disappointment in her voice. She returns her attention to the completed chart, evidently content with how far you've come already.

"We have time."

-> sinni_all_types_close

=== sinni_all_types_close ===

You chat a little while longer before taking your leave. Sinni closes her charts.

As you round the corner, you catch a glimpse of her opening her personal chart again.

[Quest completed: ONE MORE HORIZON]

[Reward gained: +2 base Burn level. Hyperspace burn limit raised to 30.]

* [Continue.] -> sinni_system_menu

// ARCHIVE: omitted historical knots; no active scene routes here.

=== sinni_nebula_navigate ===

"The sea. This."

She indicates a series of faint lines.

"Velocity. Gravity. Time."

Another bank of dust rolls across the enhanced opticals, swallowing several distant stars.

"We stride forward by the last light in our path."

+[skill gained: nebula plotting: -10% sensor profile.]

* [Continue.] -> sinni_system_menu

=== sinni_black_hole_far_side ===

"Behind it."

She traces the arc with one finger.

"Gravity bends the light around the hole before it reaches us."

Her finger moves toward the thin bands crowded against the shadow.

"Those are the disk too."

* ["Again?"] -> sinni_black_hole_again

=== sinni_black_hole_again ===

"Again."

Sinni enlarges the innermost rings.

"Some photons go most of the way around before escaping. Some go around more than once."

The bands compress toward the shadow until they are almost too thin to distinguish.

"Every orbit gives us another image."

* ["So we're seeing several sides of the disk at once."] -> sinni_black_hole_several

=== sinni_black_hole_several ===

"Yes."

Sinni looks toward the observation feed.

"Space doesn't care which direction you think something should be."

* ["And the black part?"] -> sinni_black_hole_shadow

=== sinni_black_hole_shadow ===

"Not the hole."

Sinni points toward the darkness in the center.

"The event horizon is smaller. That's the shadow."

She draws a smaller circle within it.

"Light can pass much closer than this and still escape. Closer than that, it can orbit the hole."

Her finger moves inward.

"Closer still..."

She lets her hand fall.

"It doesn't come back."

* ["Why isn't the shadow round?"] -> sinni_black_hole_spin
* ["Why is one side of the disk brighter?"] -> sinni_black_hole_beaming

=== sinni_black_hole_spin ===

"Spin."

Sinni enlarges the image.

"This one is rotating quickly."

She traces the flattened side of the shadow.

"Spacetime gets dragged around with it. Light moving with the rotation can orbit closer. Light fighting against it has to stay farther out."

* ["So the hole drags space with it."] -> sinni_black_hole_spin_2

=== sinni_black_hole_spin_2 ===

"Yes."

Sinni seems pleased.

"The sea has a current."

* ["And the bright side?"] -> sinni_black_hole_beaming

=== sinni_black_hole_beaming ===

Sinni points toward the brighter edge of the accretion disk.

"That side is coming toward us."

Then toward the dimmer side.

"That side is moving away."

* ["That makes this much of a difference?"] -> sinni_black_hole_beaming_2

=== sinni_black_hole_beaming_2 ===

"At this speed."

She brings up an estimate of the disk's orbital velocity.

A substantial fraction of light speed.

"Relativistic beaming. The approaching side gets brighter. The receding side gets dimmer."

She dismisses the figures.

"The whole thing is moving much faster than it looks."

* ["So this is what a black hole actually looks like."] -> sinni_black_hole_actual

=== sinni_brown_dwarf ===

The primary of {system_name} is barely visible through the bridge glass.

On the navigation display, Sinni has surrounded it with enough sensor annotations to obscure half the system.

Infrared emissions.

Magnetic-field estimates.

Mass calculations.

Orbital perturbations.

* ["Having trouble finding the star?"] -> sinni_brown_dwarf_find

=== sinni_brown_dwarf_find ===

"I found it."

She points through the observation window.

"That's it."

* ["Hardly looks like a star."] -> sinni_brown_dwarf_star

=== sinni_brown_dwarf_star ===

"It isn't."

A pause.

"Mostly."

* ["Failed star?"] -> sinni_brown_dwarf_failed

=== sinni_brown_dwarf_failed ===

"No."

The correction comes immediately.

"Too light to sustain ordinary hydrogen fusion."

Sinni enlarges the dim primary.

"Too massive to really be a planet. Some burn deuterium for a while."

She removes the infrared enhancement.

The object nearly vanishes.

* ["Then what do you call it?"] -> sinni_brown_dwarf_call

=== sinni_brown_dwarf_call ===

"A poor light."

Sinni studies the almost invisible object.

"There could be a lot of these between the stars. You wouldn't see most of them from far away."

* ["You like things that are hard to find."] -> sinni_brown_dwarf_hard

=== sinni_brown_dwarf_hard ===

"Yes."

That answer required no consideration at all.

She looks back toward the dim primary.

"Poor lights matter most on dark water."

+[skill gained: poor-light navigation: -1% fuel use.]

* [Continue.] -> sinni_system_menu

=== sinni_last_request ===

The navigation briefing ends.

Officers collect their slates and filter out of the command center.

Sinni remains.

You review the last of the supply projections.

She is still there.

You look up.

* ["Something else?"] -> sinni_last_request_2

=== sinni_last_request_2 ===

"Yes."

She does not immediately continue.

That alone is unusual.

Finally, Sinni steps forward and places her slate on the table.

A map of the Persean Sector appears.

Across it are marks for every kind of stellar system Sinni could find in the generated Sector.

All but one have been checked.

One has not.

{missing_type}.

* ["You've been keeping a list."] -> sinni_last_request_list

=== sinni_last_request_list ===

"Yes."

* ["Since when?"] -> sinni_last_request_since

=== sinni_last_request_since ===

"Since I joined you."

She expands the map.

Names and dates appear beside the completed marks.

One example of each kind that actually exists within the charted Sector.

* ["Your own chart."] -> sinni_last_request_chart

=== sinni_last_request_chart ===

"Yes."

She looks over the completed entries.

"Almost."

* ["We're missing one."] -> sinni_last_request_missing

=== sinni_last_request_missing ===

"Yes."

The map shifts.

Far from your present position, another system begins blinking.

{missing_system}.

"The closest {missing_type} I could find."

You inspect the proposed route.

It is nowhere near anything useful.

* ["That's {missing_distance} light-years away."] -> sinni_last_request_distance

=== sinni_last_request_distance ===

"Yes."

* ["Anything else there?"] -> sinni_last_request_anything

=== sinni_last_request_anything ===

"I don't know."

* ["Survey prospects?"] -> sinni_last_request_survey
* ["Salvage?"] -> sinni_last_request_salvage
* ["Bounties?"] -> sinni_last_request_bounties
* ["Anything we actually need?"] -> sinni_last_request_need

=== sinni_last_request_survey ===

"Probably."

* ["Anything else?"] -> sinni_last_request_anything_2

=== sinni_last_request_salvage ===

"Maybe."

* ["Anything else?"] -> sinni_last_request_anything_2

=== sinni_last_request_bounties ===

"No."

* ["Anything else?"] -> sinni_last_request_anything_2

=== sinni_last_request_need ===

"No."

-> sinni_last_request_why_setup

=== sinni_last_request_anything_2 ===

Sinni waits.

* ["Anything we actually need?"] -> sinni_last_request_need

=== sinni_last_request_why_setup ===

Sinni makes no attempt to improve the case.

The marker continues blinking in an otherwise empty reach of the chart.

* ["Then why are you showing me?"] -> sinni_last_request_why

=== sinni_last_request_why ===

Sinni looks down.

Her finger traces the route from the fleet to {missing_system}.

For once, there is no useful current to ride.

No convenient port along the way.

No gravity assist that makes the journey clever.

No hyperspace weather that turns it into the sensible route.

When she speaks, her voice is quiet.

"I want to see it."

There it is.

No argument about survey data.

No professional justification.

Just a request.

* ["You want to finish the chart."] -> sinni_last_request_finish
* ["There's exploration merit in an unsurveyed system."] -> sinni_last_request_merit
* ["How badly?"] -> sinni_last_request_badly

=== sinni_last_request_finish ===

"Yes."

Sinni looks over the marked categories.

"One mark left."

* ["And you want to make landfall."] -> sinni_last_request_landfall

=== sinni_last_request_landfall ===

"Yes."

A pause.

"Just once."

-> sinni_last_request_decision

=== sinni_last_request_merit ===

"There is."

* ["So we have a perfectly respectable operational justification."] -> sinni_last_request_merit_2

=== sinni_last_request_merit_2 ===

Sinni looks at you.

"That's not why I'm asking."

* ["I know. It's why I can justify saying yes."] -> sinni_last_request_merit_3

=== sinni_last_request_merit_3 ===

She considers this.

"That's your logbook."

A pause.

"Not mine."

-> sinni_last_request_decision

=== sinni_last_request_badly ===

Sinni looks back toward the lonely marker.

For several seconds, she says nothing.

Then:

"Enough to ask."

-> sinni_last_request_decision

=== sinni_last_request_decision ===

The chart waits between you.

One distant system.

A long stretch of open sea.

* ["Plot the course."] -> sinni_last_request_accept
* ["Not now."] -> sinni_last_request_later

=== sinni_last_request_accept ===

For the first time since opening the map, Sinni looks directly at you.

"Really?"

* ["You asked."] -> sinni_last_request_accept_2
* ["We're explorers. Sometimes that's enough."] -> sinni_last_request_accept_3
* ["One mark left."] -> sinni_last_request_accept_4

=== sinni_last_request_accept_2 ===

"Yes."

She takes back the slate.

The hesitation disappears.

A route begins drawing itself across the Sector.

-> sinni_last_request_started

=== sinni_last_request_accept_3 ===

Sinni considers that.

"Sometimes."

She takes back the slate.

"Good."

The first leg of the route appears.

-> sinni_last_request_started

=== sinni_last_request_accept_4 ===

Sinni looks at you for another moment.

Then at the chart.

"One."

She takes back the slate.

-> sinni_last_request_started

=== sinni_last_request_started ===

The course stretches across the Sector map.

It is long.

It is unnecessary.

Sinni studies it.

Then she nudges the first leg sideways.

A hyperspace current clips the new trajectory.

Projected fuel expenditure drops by less than one percent.

Of course.

She checks the route one final time.

"Fair winds."

[Objective updated: ONE MORE HORIZON]

[Travel to {missing_system} and visit its {missing_type}.]

* [Continue.] -> sinni_system_menu

=== sinni_last_request_later ===

"All right."

Sinni closes the map.

There is no complaint in her voice.

No argument.

No attempt to make the journey sound more important than it is.

She picks up her slate.

* ["Sinni."] -> sinni_last_request_later_2

=== sinni_last_request_later_2 ===

She stops.

* ["Keep the coordinates."] -> sinni_last_request_later_3

=== sinni_last_request_later_3 ===

"I will."

Of course she will.

* [Continue.] -> sinni_system_menu
