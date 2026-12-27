=== talk_to_voss ===

Former Rear Admiral Oren Voss has been afforded the luxury of a private cell.

It is by no means an unpleasant room. There is a writing desk, a dresser, a spotless little washbasin, even a privacy screen about the head. The bed, you note with some envy, is of sufficient length to accommodate a man of the admiral's stature.

In several particulars the accommodations afforded FOB Ithaca's prisoner exceed those of your own quarters aboard your flagship.

The occupant of the cell is another matter entirely.

Voss appears to have aged a decade since your last encounter. The lines about his mouth and eyes have deepened considerably and, divested of his uniform, the man seems somehow smaller. He is dressed in a plain synthread pullover and a pair of ill-fitting sweatpants.

Perched upon the bridge of his nose is a pair of reading spectacles. So the admiral is one of those who eschew cybernetic augmentation.

Oren Voss looks up from his dataslate, takes in the sight of you and returns to his reading.

"Leave."

It is strange to hear that familiar voice so utterly devoid of life.

-> voss_menu


=== voss_menu ===

* ["I came to talk."] -> voss_talk
* [Leave.] -> END


=== voss_talk ===

"We have nothing to discuss."

Voss adjusts his spectacles.

"You won."

-> voss_menu_2


=== voss_menu_2 ===

* ["How about coming to work for me?"] -> voss_recruit
* ["You're a monster, you know."] -> voss_monster
* ["How could you do what you did to your own men?"] -> voss_monster
* [Leave.] -> END


=== voss_monster ===

"You're young."

Voss wets the tip of his finger and turns a page on his dataslate, a habit presumably acquired in the course of a lifetime of reading actual books.

"You'll go far, Captain."

He seems to have lost his place in the text.

"And the farther you go, the more difficult the decisions you'll be called upon to make."

"One day you'll understand."

* ["Enjoy hell, asshole."] -> END
* [Leave.] -> END


=== voss_recruit ===

Voss looks up from his reading.

For a moment you have the impression that the admiral hasn't quite heard you.

"Me?"

* ["You're a good fighting admiral, Voss. I could use one."] -> voss_recruit_2
* ["Your officer skills are insane. What even is 'Star of Poseidon'?"] -> voss_recruit_3
* ["Why not? It's what you did with Muratani."] -> voss_recruit_avi


=== voss_recruit_avi ===

"Muratani."

There is the faintest suggestion of a smile about the old man's lips.

"No, Captain. Unlike Avi, I'm done."

* [Leave him to his reading.] -> END


=== voss_recruit_3 ===

"Excuse me?"

* ["The Star of Poseidon. What does it do?"] -> voss_recruit_4


=== voss_recruit_4 ===

"It's a medal, Captain. The highest decoration of the Domain Navy."

Voss adjusts his spectacles.

"I was awarded one for the defeat of Tri-Tachyon at Raesvelg."

* ["Cool. You're a good fighting admiral. I could use one."] -> voss_recruit_2
* [Leave him to his reading.] -> END


=== voss_recruit_2 ===

"No, Captain."

Voss removes his spectacles and sets about cleaning them with the hem of his pullover.

"I was Admiral of the Fifth Expeditionary Fleet."

He holds the spectacles up to the light.

"I'd like that to have been my last command."

* [Leave him to his reading.] -> END
