// Authoring mirror for the scene after Task Force Peregrinus's first transverse jump-in
// (user-written, December 17, 2026). Runtime prose and choices live in data/campaign/rules.csv
// (chiefNavigatorPeregriniDebut*); PeregriniDebutScene opens it once the fleet is out of battle.
// "transfering" -> "transferring". The message line depends on the jab the player gave Avi at the
// shuttle; without either, the scene ends after Sinni's advice with Continue.

VAR said_navigate_to_death = false
VAR said_map_reader = false

=== debut ===

Even after the battle fades behind you, it is still chaos on the bridge. People are shouting. Your bodyguards are on edge. Even Sinni seems to be agitated. She keeps flicking back and forth between sensor after sensor feed.

* ["Holy shit. What the hell was that?"] -> possible
* ["Did the enemy just jump into the middle of our fight?!"] -> possible
* ["Sinni. Answers."] -> possible

=== possible ===

"It... shouldn't be possible." Sinni mutters to herself. "Kadyaratov transferring is inherently unstable. The margin of error would be just as like to put them on the other side of a planet..."

"But Captain." Your navigator holds a hand up to her lip, deep in thought. "If it's Avi, I believe she can do it."

* ["Shit."] -> advice
* ["So what do we do? The enemy can jump us at any time."] -> advice

=== advice ===

"Transverse jumping still requires a gravity well. Avoid them for now unless you are prepared for unexpected reinforcements. In addition..." Sinni puts her hand to her head. "There should be faint signatures from their ambush craft. Please keep an eye out for anything that could help us. I may be able to give you better information."

{ not said_navigate_to_death and not said_map_reader:
    * [Continue.] -> END
}

"And also, Captain..." Sinni listens for comms. "There is a message played for you."

{ said_navigate_to_death:
    "Navigate to death."
- else:
    "Death by Map Reader."
}

* ["Commodore Muratani, huh."] -> END
* [Groan.] -> END
