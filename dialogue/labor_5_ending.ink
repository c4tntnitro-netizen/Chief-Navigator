VAR all_ships_returned = false
VAR station_lost = false


=== labor_5_aftermath ===

The aftermath of the battle passes in a blur.

Damage reports. Casualty lists. Ships limping home beneath the guns of FOB Ithaca. Spartan crews transfer their wounded and dead from crippled vessels to the station's receiving bays, while repair drones swarm over damaged hulls, sealing breaches and cutting away ruined plating. The loading docks operate without pause, recovery shuttles arriving with casualties and departing with salvage teams, their escorts threading through the traffic outside.

Somewhere in the thick of it, your fleet returns to Ithaca.

You remember stepping off the shuttle.

You remember someone trying to give you a report.

After that, not much. By the time you reach the quarters Menelaus prepared for you, several days of near-continuous fighting have reduced walking to a matter of stubbornness.

You make it as far as the bed.

+ [Continue.] -> labor_5_waking


=== labor_5_waking ===

When you wake, you have no idea how long you have been asleep. It is dark and quiet.

Something soft has been draped over you.

You can't be sure in the darkness, but it feels like a blanket of some sort. It has the texture of silken threads, far finer than anything issued aboard your fleet. The fabric slips through your fingers like water, and you feel embroidery along the edges.

It smells faintly of osmanthus.

You fumble in the dark and turn the lights on.

It's a blanket.

Beside the wall-bed sits a small insulated flask.

You open it.

Tea. Still hot.

+ [Continue.] -> labor_5_sinni_optical


=== labor_5_sinni_optical ===

{all_ships_returned:
Later, after food and a shower, you find the chance to walk through Ithaca. The blanket is light enough that you can drape it over your shoulders.

The last of the thirteen-gun salutes is coming over the station's public address system as you enter one of the old embarkation concourses.

A few dozen coffins stand in orderly rows beneath the names of their ships. Each coffin is draped in the flag of the Domain of Man, its Star Emblem of Humanity displayed above a navy-blue sash bearing the insignia of Task Force Spartan.

The thirteenth report echoes through the concourse.

You stand there for a while, waiting for the guns to start up again.

Eventually, you make your way toward the observation galleries.
- else:
Later, after food and a shower, you find the chance to walk through Ithaca. The blanket is light enough that you can drape it over your shoulders.

Somewhere in the distance, a ceremonial gun battery fires a thirteen-gun salute. The reports are carried through the station's public address system, each separated by a measured interval.

You have been hearing them for hours.

Passing through one of the old embarkation concourses, you find the passage occupied by {station_lost:thousands|hundreds} of coffins, arranged in orderly rows beneath the names of their ships{station_lost: and the section numbers of the Breach Defense Station}. Each coffin is draped in the flag of the Domain of Man, its Star Emblem of Humanity displayed above a navy-blue sash bearing the insignia of Task Force Spartan. A few are accompanied by personal effects recovered from the wrecks. Others have only a name, a rank, and a service number.

Most bear the same additional notation.

REMAINS NOT RECOVERED

Most of the coffins are empty.

The salutes continue behind you as you leave the concourse and make your way toward the observation galleries.
}

+ [Continue.] -> labor_5_sinni_3


=== labor_5_sinni_3 ===

You find Sinni near one of Ithaca's observation galleries. She is alone at the optical. Beyond the armored glass, the macrocomplex stretches away beneath the stars. The eastern breach is still there. It will be there for years, but it no longer looks like a mortal wound. Thousands of repair drones move across its edges, welding temporary spans over the gaps. Tug craft haul wreckage away from the fighting. Farther out, Spartan ships hold formation beneath the surviving defense batteries.

Forward Operating Base Ithaca lives.

Sinni watches it all in silence.

Her attire is casual. There are deep bags under her eyes. And for once, there is no tea in her hands.

* ["Sleep at all?"] -> labor_5_sinni_sleep
* ["Thanks for the tea."] -> labor_5_sinni_tea
* [Stand beside her.] -> labor_5_sinni_silent


=== labor_5_sinni_sleep ===

"Some."

She glances toward you.

"You?"

* ["Enough."] -> labor_5_sinni_after_sleep
* ["I passed the hell out for about twelve hours."] -> labor_5_sinni_after_sleep


=== labor_5_sinni_after_sleep ===

"Mm."

The corner of her mouth moves.

"You looked dead."

* ["You checked?"] -> labor_5_sinni_shawl
* [Look out at Ithaca.] -> labor_5_sinni_view


=== labor_5_sinni_shawl ===

You hold up one end of the silken blanket.

Sinni looks at it.

"Cold rooms are bad for recovery."

* ["And the tea?"] -> labor_5_sinni_tea
* ["Thank you."] -> labor_5_sinni_thanks


=== labor_5_sinni_tea ===

"Hydration."

You wait.

Sinni continues looking through the optical.

"Also tea."

* ["Thanks."] -> labor_5_sinni_silent


=== labor_5_sinni_thanks ===

"You're welcome."

-> labor_5_sinni_silent


=== labor_5_sinni_silent ===

You take your place beside her.

For a while, neither of you speaks.

-> labor_5_sinni_view


=== labor_5_sinni_view ===

The two of you watch the repair lights move along the broken ring.

"We survived," Sinni says.

A Spartan cruiser passes beneath the optical, one entire flank blackened from battle. Repair drones trail behind it like a cloud of silver insects.

Sinni follows it with her eyes.

* ["You sound surprised."] -> labor_5_sinni_surprised


=== labor_5_sinni_surprised ===

"I was."

Sinni does not pretend otherwise.

"When the fourth Hostswarm entered the breach..."

She stops.

Her fingers tighten against the rail.

{all_ships_returned:
"I thought us done for. I counted them on the way back, you know. Every last ship of Task Force Spartan. You brought them all home."
- else:
"I thought us done for. But clash after clash, even as our ships fell away and the line threatened to break, you kept the rest together. You brought us through the storm."
}

Sinni closes her eyes, then recites:

"{He/She} Speaks and We Move,

Soaring through the Stellar Ash,

Onwards, Victory."

+ ["You're chatty today."] -> labor_5_sinni_poem
+ ["Did you compose that? Just now?"] -> labor_5_sinni_poem


=== labor_5_sinni_poem ===

Sinni puts her sleeves together, bowing her head.

"On a whim, a meager offering of my poetry skills."

* ["I like it. Thank you."] -> labor_5_sinni_end_1
* ["So the great Chief Navigator isn't good at everything. I'm shocked."] -> labor_5_sinni_end_2


=== labor_5_sinni_end_1 ===

"Then would the {player_title} enjoy my second gift as well?"

Sinni reaches into her robes and pulls out a bottle.

+ ["Now you're talking."] -> labor_5_sinni_end_3


=== labor_5_sinni_end_2 ===

Sinni reaches out and lightly nudges you aside.

"Then perhaps the {player_title} would enjoy my second gift instead?"

Sinni reaches into her robes and pulls out a bottle.

+ ["Now you're talking."] -> labor_5_sinni_end_3


=== labor_5_sinni_end_3 ===

Sinni produces two small cups from somewhere within her robes and pours.

She raises hers toward you.

* ["Cheers."] -> labor_5_sinni_end_4
* ["Cheers!"] -> labor_5_sinni_end_4
* [Down the wine.] -> labor_5_sinni_end_4


=== labor_5_sinni_end_4 ===

* [Spit it out.] -> labor_5_sinni_end_5
* [Cough and lean over.] -> labor_5_sinni_end_5
* ["What the hell is that?!"] -> labor_5_sinni_end_5


=== labor_5_sinni_end_5 ===

"Pai Chiu," Sinni says, smiling openly now. She cradles her cup in the crook of her elbow and tips it back, draining it without apparent difficulty.

"Over sixty percent alcohol."

Sinni pours you another finger. You're debating whether to toss it to the side.

Beyond the armored glass, the repair lights continue their slow work along Ithaca's broken ring. Farther out, the {not all_ships_returned:surviving }ships of Task Force Spartan keep watch over the Gate, their running lights scattered among the stars. For a while, you and Sinni stay drinking at the optical, at the bridge between sectors, at the Graveyard of the Domain. In that Sea of Stars.

-> END
