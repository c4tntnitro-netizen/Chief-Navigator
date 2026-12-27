// Authoring mirror for Muratani Avi's introduction (user-written; revised December 16, 2026).
// Runtime prose and choices live in data/campaign/rules.csv (chiefNavigatorAvi*).
// Fires on the first FOB Ithaca station Leave after Voss's Ithaca conference.
// Completion ($global.chief_navigator_avi_shuttle_scene_done_v1) commits on the final Leave.
// Small fixes to the supplied text: "Raesvalg" -> "Raesvelg" (vanilla spelling; user approved December 6, 2026);
// '"Great-grandmother's notes." Sinni replies.' and '"I trust my captain." Sinni continues.' take a comma.
// Runtime adds a final "Leave." option after avi_departure.

-> shuttle

=== shuttle ===
You're making your way back to the shuttle when your Spartan escort comes to an abrupt halt. One of the men interposes himself between you and the shuttle while his companion goes forward to examine something about the door.

A closed fist goes up.

Hold position.

There follows a brief exchange in the peculiar gestural language of professional soldiery. One Spartan brings his rifle to bear upon the entrance while the other draws a sidearm and operates the door mechanism.

The shuttle doors fly open and both men disappear inside. Your own bodyguards close ranks around you and Sinni.

For a moment, nothing happens.

Then something drops from overhead, suspended on a length of string. Little servos whir away as a rather improbable worm-like creature writhes about in its colorful fabric skin. The creature has been furnished with a pair of spectacles and, for whatever reason, a miniature academic cap of the sort you've seen at the Galatia Academy.

* [A toy...?] -> toy

=== toy ===
There is a chorus of protests from your bodyguards as Sinni extricates herself from their protective formation and makes for the offending article. She frees the creature from its string and cradles it in her arms. A faint smile crosses her face.

“It's Hebby Sensei.”

She looks about the hangar.

“Avi? Are you here?”

“Hey.”

Your bodyguards wheel about, weapons raised.

The source of the voice is perched upon a stack of storage crates. A woman, evidently, though the better part of her person is concealed beneath several layers of military-specification gear. There are traces of lipstick about the mouth and a considerable quantity of silver hair escaping the confines of her half-helm.

It's a shade of silver you've become rather accustomed to seeing aboard your ship.

In place of a visor, the helm presents a curious piece of heraldry: a single white eye upon a field of navy blue. The iris is occupied by the dark glass of a servocam.

The woman dismounts from the crates with a great clatter of military hardware and opens her arms.

“Sinni!”

Your usually dignified chief navigator submits to an embrace and the thorough disarrangement of her hair. The newcomer is a good half-head taller than Sinni, even discounting the bulk of the armor.

The eye turns to you. Beneath it, a broad grin.

“So you're the one who stole away our princess.”

* [“Avi, I presume.”] -> presume
* [“Nice prank.”] -> joke
* [Turn to your bodyguards and make a cutting motion at your neck.] -> aladeen

=== presume ===
“You presume right.” She clasps her hands and gives a short canton salute. “Commodore Muratani Avi, of Task Force Peregrinus. 8th Salvaging Corps of the Raesvelg Fleet.”

You make a gesture and your bodyguards lower their weapons. The two Spartiates in the shuttle doorway remain stock-still, their expressions stony.

“Sinni's my cousin, by the by.”

* [“How did you know Sinni was here?”] -> voss
* [“You stalking our nav?”] -> voss

=== joke ===
“You like it? I'm honored.” She clasps her hands and gives a short canton salute. “Commodore Muratani Avi, of Task Force Peregrinus. 8th Salvaging Corps of the Raesvelg Fleet.”

You make a gesture and your bodyguards lower their weapons. The two Spartiates in the shuttle doorway remain stock-still, their expressions stony.

“Sinni's my cousin, by the by.”

* [“How did you know Sinni was here?”] -> voss
* [“You stalking our nav?”] -> voss

=== aladeen ===
She raises her hands in mock surrender.

“How scary. Where ever did you find this one, Sinni?”

“You started it.” Sinni gives you and your men a reproachful look. “Captain, this is my cousin. Commodore Muratani Avi.”

The woman called Avi clasps her hands and gives a short canton salute. “Of Task Force Peregrinus. 8th Salvaging Corps of the Raesvelg Fleet.”

You make another gesture and your bodyguards lower their weapons. The two Spartiates in the shuttle doorway remain stock-still, their expressions stony.

* [“How did you know Sinni was here?”] -> voss
* [“You stalking our nav?”] -> voss

=== voss ===
Avi lets out a short laugh.

“HEGINT told us there was a fleet preparing to follow us into the Abyss. Tachies, we thought. Or the League.” Commodore Avi gives a slow, casual shrug. “We figured they'd be Abyss chow by the end of the cycle.”

“But when I found the traces you left in the Orion Knot, Captain, imagine my shock. To think someone not only survived that Abyss, but actually stole a march on us.”

The great eye in her helmet swivels towards Sinni. There is a faint click of optics.

“And when I got to pondering who in all the Sector could've beaten me here...”

Avi's grin widens. She drapes an arm over Sinni's shoulders.

“My mind kept settling on you, dear cousin.”

Sinni busies herself with straightening Hebby Sensei's little academic hat.

“The admiral was furious, you know. Kept raging at me that some 'nobody' beat us here and turned the base against us.”

* [“You might want to reconsider the 'nobody' part.”] -> defend_sinni
* [“Jealous?”] -> jealous

=== jealous ===
Avi gives a short laugh. The painted eye dips towards you. You get the impression you've just been winked at.

“You're entertaining.”

Avi turns her attention back to Sinni. “How'd you do it? Beating me here.”

“Great-grandmother's notes,” Sinni replies.

“Ah, Grandma Helen's. The Expeditionary Fleet could've used those notes.”

Avi is still smiling, but there's an edge to her voice.

“And we could have used you.”

* [“Your failures aren't Sinni's problem.”] -> failures
* [“...Jealous?”] -> jealous_2
* [“Rough crossing?”] -> crossing

=== defend_sinni ===
“Dear Sinni's always preferred staying out of the limelight.” Avi shrugs. “After graduation, she dropped off the face of the sector.”

“And here you are, at the far end of the universe.” You swear you can see the servocam in Avi's helmet glint. “How'd you do it? Beating me here.”

“Great-grandmother's notes,” Sinni replies.

“Ah. The Expeditionary Fleet could've used those notes.”

Avi is still smiling, but there's an edge to her voice.

“And you. Think of how many ships and good men we might've spared.”

* [“Your failures aren't Sinni's problem.”] -> failures
* [“Rough crossing?”] -> crossing

=== jealous_2 ===
“Of course I am, Captain.”

Avi tilts her head, a slight frown crossing her face.

“She's a marvelous navigator. It's a tremendous loss to the Domain that she's out playing mercenary.”

* [“Your failures aren't Sinni's problem.”] -> failures
* [“Rough crossing?”] -> crossing

=== crossing ===
“Like you wouldn't believe.”
-> abyss

=== failures ===
“Aren't they? I'm responsible for my men.”
-> abyss

=== abyss ===
“We lost a lot of lives out there.”

Avi takes Hebby Sensei from Sinni's hands and turns him over.

“We'd send out survey flotillas and get half of them back on a good run. Sometimes we'd find nothing but wreckage and the crew, spaced and naked. Heads split like melons. All their implants torn out of their chests.”

The commodore unzips the worm's back. A little stuffing and several lengths of brightly colored wire protrude from the opening.

“Other times I'd look at the fleet telemetry and see one of our ships hadn't checked in for a day or so. We'd send a team aboard and find an empty ship. Just black, smoky outlines.”

She extracts Hebby Sensei's battery and fits a fresh one in its place. The little creature flinches in her hands at the intrusion.

“But Sinni sailed right through. Of course she did.”

Avi is quiet for a moment before turning her attention back to you.

“A word of advice, Captain. Admiral Voss-- no, the Hegemony's sunk a great deal into this expedition. We're not to go home empty-handed.”

* [“Is that a threat?”] -> avi_threat
* [“I think you need to be more clear.”] -> avi_warning

=== avi_threat ===
“Hardly. If it were up to my boss, we wouldn't be having this conversation at all.” The servocam in her helmet adjusts. “He'd have me put my particular talents to use.”

Avi glances at Sinni.

“And I'd rather it didn't come to that.”

* [“I'll keep that in mind.”] -> avi_warning
* [“Save your advice for someone who needs it.”] -> avi_dismiss
* [“You're a navigator. What're you gonna do, navigate me to death?”] -> avi_glint
* [“You talk a big fight for a map-reader.”] -> avi_glint_2

=== avi_warning ===
Avi reaches over and your bodyguards bristle. She pats you on the shoulder.

“Stay out of the Expeditionary Fleet's way. That's all I can do for you.”

* [“Understood.”] -> avi_departure
* [“No promises.”] -> avi_dismiss
* [“You're a navigator. What're you gonna do, navigate me to death?”] -> avi_glint
* [“You talk a big fight for a map-reader.”] -> avi_glint_2

=== avi_dismiss ===
“Well. Consider the courtesy extended.”
-> avi_departure

=== avi_glint ===
// Sets $global.chief_navigator_avi_said_navigate_to_death: Sinni recalls the line after the first transverse jump ambush.
Avi considers the proposition with apparent relish.

“Something like that.”
-> avi_departure

=== avi_glint_2 ===
// Sets $global.chief_navigator_avi_said_map_reader: Sinni recalls the line after the first transverse jump ambush.
A giggle escapes the Commodore at this.

“Map-reader, huh?” She seems rather taken with the appellation.

“I'll remember those words, Captain.”
-> avi_departure

=== avi_departure ===
Avi works the little switch and Hebby Sensei is restored to mechanical life. She deposits the wriggling creature into the arms of her cousin.

“This is a scary place, dear cousin. You should tread more carefully.”

The commodore makes to leave.

“Avi.” Sinni speaks up, her steady gaze lingering on her cousin.

The commodore turns and there is a little whir of optics as the white eye comes to bear upon Sinni once more.

“I trust my captain,” Sinni continues. “I have no fear.”

For a few moments the dark glass of the iris is directed at your chief navigator. The apparatus affords little insight into the disposition of the woman behind it. Whatever Avi makes of this declaration, she keeps to herself. You are both gifted a rather abbreviated Eventide canton salute before the commodore takes her leave.

Hebby Sensei wriggles away in blissful ignorance of the affairs of the Hegemony.

+ [Leave.] -> END
