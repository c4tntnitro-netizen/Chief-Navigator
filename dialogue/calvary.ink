=== calvary_discovery ===

Your chief navigator is occupied with a rather elaborate superposition of stellar charts, alternately adding and removing what you recognize as the accumulated observations of your expedition into the Orion Knot Superior.

"I've had my suspicions for some time now. With the extent of our survey of the Superior Sector..."

Sinni makes one last adjustment to the chart.

"Yes. I'm certain of it now."

She looks up at you.

"There's an uncharted system here, Captain. A rather substantial one."

-> calvary_questions

=== calvary_questions ===

* ["Could it have been hidden?"] -> calvary_hidden
* ["Could a new one have formed?"] -> calvary_new
* {calvary_new && calvary_hidden} ["Then what are we looking at?"] -> calvary_unknown

=== calvary_new ===

"Our data dates back to the Collapse."

Sinni gives you a look.

"Captain, the formation of a stellar system is a process which ordinarily occupies several million cycles."

-> calvary_questions

=== calvary_hidden ===

"Here?"

Sinni draws back the chart to encompass a considerably larger volume of space.

"Captain, we're on the doorstep of the Domain heartland. These are some of the most thoroughly surveyed reaches of human space."

"Think of the number of ships that must have passed through here. The civilian traffic alone..."

She shakes her head.

"No. Someone would have noticed."

-> calvary_questions

=== calvary_unknown ===

For once, your chief navigator appears to be at something of a loss.

"I don't know."

Sinni returns her attention to the chart.

"I've gone over the figures six times now."

* ["Can you get us there?"] -> calvary_course

=== calvary_course ===

"Yes."

There is a brief pause.

"Let's go, Captain."

[Quest unlocked: CALVARY]

-> END

=== calvary_ish ===



"leave"



* [Cut the comm link.] -> END

=== calvary_cryosleeper ===

Your boarding parties report the interior of the cryosleeper to be in pristine condition. The air is clean, every surface spotless. Even the ventilation shafts and service passages are as bright and new as the day they came off the nanoforge. Everything is in perfect working order. Down to the last wire.

Where the hell, then, is everyone?

Three souls.

You have your boarding parties verify this figure. There are precisely three occupied cryopods aboard a vessel furnished with accommodations for the better part of a million souls. Through the helmet feed of one of your marines you make out the sleeping faces of two girls and a boy behind the little inspection windows of three adjoining cryopods.

Children, all of them.

Someone has taken the trouble to tuck a little stuffed animal in with each.

* [Initiate the revival procedure.] -> calvary_wake
* [Leave them be.] -> END

=== calvary_wake ===

The better part of an hour passes before the first of the children opens his eyes. There follows a great deal of yawning, some crying and, at the insistence of the medical officer accompanying your boarding party, a rather substantial breakfast assembled from the random contents of your marines' ration packs.

The children munch away at the tough little bars of compressed syn-protein without complaint, though you notice the youngest of the three is having some difficulty doing much more than sucking on hers. Your medical officer obligingly cuts the offending article into little pieces and returns the sweet-smelling morsels to the girl.

Inquiries as to their names, the whereabouts of their parents and how they came to be aboard the cryosleeper are met with a succession of increasingly distressed shrugs and the beginnings of tears.

They don't remember.

You watch through the helmet feed as the little boy takes Yvan's hand. Together they follow the rest of your boarding party back to the shuttle.

"Are we there yet?"

Yes.

They are home.

-> END
