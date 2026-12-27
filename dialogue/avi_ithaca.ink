// ========================================
// TALK TO AVI — FOB ITHACA
// ========================================

=== talk_to_avi ===

The communal accommodations afforded the senior officers of the Hegemony Expeditionary Fleet consist of a number of tables and chairs bolted to the deck, a self-service drinks dispenser and a rather elderly holoprojector.

At one of the tables, her back to you, Commodore Muratani Avi is busily engaged with a dataslate. Several of her staff officers are keeping her company.

One of the women notices your approach and, with a nudge of the elbow, draws the commodore's attention to your presence.

Avi leans back in her chair to regard you upside down.

{ boolean AviRecruitable |
    A smile lights up her face.
    // Highlight green.
|
    A small sigh escapes her.
    // Highlight red.
}

{shuffle:
- "Hey. We'd like bentos, please."
- "Again? Captain. People are going to talk."
- "Can you say hello to my cousin for me?"
- "Hey, Captain. Settle something for us, will you?"

  Avi turns her dataslate around. You catch the glimpse of a familiar blue spark zip back into a nearby console.

  "Actually, never mind. He's right. Damn it."
}

// Exclude "Again?" greeting on the first visit.

-> avi_menu


=== avi_menu ===

+ ["What did you think of Voss?"] -> avi_voss
+ ["What's next for you?"] -> avi_next
+ ["Would you consider joining Sinni and me?"] -> avi_recruit
+ [Leave.] -> END



// ========================================
// AVI — VOSS AND HORUSWING
// ========================================

=== avi_voss ===

{ boolean VossAlive |
    "The Admiral?"
    // Highlight green.
|
    "Oh? Now that he's croaked?"
    // Highlight red.
}

Avi puts aside her dataslate and rights herself in her seat. A few of the women at the table exchange looks.

"Well. How much time do you have?"

* ["Plenty."] -> avi_horuswing
* [Sit down and pour a drink.] -> avi_drink


=== avi_drink ===

You avail yourself of a seat at the table and produce a flask from your coat. With some care, you unscrew the little metal cap and fill it to the brim.

"Thanks."

Avi reaches over, relieves you of the flask and takes a long, appreciative swig. Grinning, she passes it along to one of her officers, who has been following the proceedings with mounting hilarity.

Sighing, you down your shot. The one you poured.

-> avi_horuswing


=== avi_horuswing ===

"Ever heard of HorusWing, Captain? Little mercenary outfit operating out of the Valhalla system, a quarter of a century ago now."

* ["Can't say I have."] -> avi_horuswing_2
* ["You were a mercenary?"] -> avi_horuswing_2


=== avi_horuswing_2 ===

"Sinni and I have rather more in common than you think."

Avi smiles across the table at her fellow prisoners.

"I was seventeen. Fresh out of school, a head full of stars and a hell of an opinion of my own abilities."

"Much to the distress of my family, I took up with a company of independent military contractors."

One of the women snickers at this designation.

"Bunch of stupid, terrible people."

Avi gives the offending officer a kick under the table.

"They're lucky they're hot."

* ["What happened?"] -> avi_horuswing_3


=== avi_horuswing_3 ===

"We took a contract. Paid very well. In retrospect, that should've been our first clue."

Avi reaches across the table to borrow a stylus from one of her officers. On the back of her hand she draws a little bird with its wings outstretched.

"We found ourselves on the wrong side of a Hegemony system defense patrol. Captain Oren Voss commanding."

"He killed us."

The stylus makes several little additions to the plumage of the bird.

"Well, most of us."

Avi indicates the women about the table with the end of the stylus.

"Apparently we'd made quite a showing of ourselves. Couldn't tell you. Shit, all I remember of that fight was trying to stay on my feet long enough to get to an escape pod."

"Had to fight people for a place in it."

She turns her hand this way and that, examining her handiwork.

"It was bad."

"Anyways, Voss came down to the brig one morning and offered us jobs."

* ["Just like that?"] -> avi_horuswing_5
* ["And if you refused?"] -> avi_horuswing_5


=== avi_horuswing_5 ===

"Well, there was the alternative of a trial before a military tribunal on charges of piracy."

Avi returns the stylus to its owner.

"Made for a remarkably easy decision to pursue careers in the Hegemony Navy."

There is a little laughter about the table.

"Those of us who survived HorusWing formed the core of what would eventually become Task Force Peregrinus."

She holds up the back of her hand for your inspection.

You recognize the little bird.

* ["You served under Voss all that time?"] -> avi_raesvelg


=== avi_raesvelg ===

"Ever hear of the Relief of Raesvelg?"

You have. The engagement figures prominently in the official histories of the Hegemony Navy, as does the name of its victorious commanding officer.

"The admiral made quite a name for himself there."

One of the women at the table gives Avi a pointed look.

Avi grins.

"We helped."

* ["And what did you think of him?"] -> avi_voss_opinion


=== avi_voss_opinion ===

"...I hated the man."

There is no particular reaction to this pronouncement from the other occupants of the table.

"He was cruel, vindictive, intolerant of criticism and possessed of the most extraordinary capacity for remembering personal slights."

Avi considers the matter a little further.

"Great fighting admiral, though."

"I learned everything I know from him."

* ["You were awfully loyal to a man you hated."] -> avi_voss_loyalty
* ["You know what he did to his own men, don't you?"] -> avi_voss_atrocities


=== avi_voss_loyalty ===

"Of course I was."

Avi gives you a rather curious look.

"Captain, do you have any idea what it's like to be a rating aboard one of your ships?"

"Your life isn't your own. You entrust it to the judgment, the ambitions, every fucking whim of someone you may never even meet."

"It's insane. Honestly, I make fun of those Luddites, but the lot of us ought to be declared cultists. Or institutionalized."

She taps a fingernail against the tabletop.

"All for someone like you."

"The admiral demanded a great deal of us. Stars know he got it. But he delivered, Captain. Time and time again, he delivered."

There are a few nods of assent about the table.

"Nearly a quarter of a century with that man."

Avi shakes her head.

"Funny to think he had to beat everyone in the Sector and come all the way out here to meet his match."

* ["You know what he did to his own men, don't you?"] -> avi_voss_atrocities
* [Continue.] -> avi_voss_end


=== avi_voss_atrocities ===

"Captain, who do you suppose drew up the salvage assignments?"

* ["You?"] -> avi_voss_atrocities_2


=== avi_voss_atrocities_2 ===

"Mm-hmm."

"The admiral would furnish me with a list of names. It was my responsibility to find suitable employment for the officers in question."

Avi rubs at a little smudge of ink on the back of her hand.

"I was, after all, considerably better acquainted with the local navigational hazards than he was."

* ["Voss meant to send those men to their deaths."] -> avi_voss_deaths
* [Say nothing.] -> avi_voss_end


=== avi_voss_deaths ===

"Yes."

* ["You helped him."] -> avi_voss_deaths_2


=== avi_voss_deaths_2 ===

"What're you, a priest?"

Avi looks away. There is an unfamiliar edge to her voice.

"What do you want me to say? That I was just following orders? That I enjoyed sending my comrades out to be ground up by those machines, those ghosts, or worst of all..."

She looks you in the eye.

"You?"

"How many of my friends have you spaced, Captain? How many of them begged for their lives? How many went to their deaths with their heads held high?"

"How many called for their mommas or their kids or Ludd or Daud's fucking ballsack to come save them?"

"And you killed them all the same."

Avi stops.

The women about the table are looking at her.

"I..."

She clears her throat.

"I'm sorry. I take that back."

Avi lays her dataslate flat against the table.

"I have no excuse."

-> avi_voss_end


=== avi_voss_end ===

For a while the commodore occupies herself with the rather difficult business of removing the little bird from the back of her hand.

-> avi_menu



// ========================================
// AVI — WHAT'S NEXT?
// ========================================

=== avi_next ===

"Ha... You mean assuming I don't get court-martialed and spend the rest of my days in some prison on Nachiketa?"

Muratani leans back in her chair, threading her fingers through her considerable mane of silver hair.

There is something familiar about the line of her jaw, the set of her mouth, the little crease between her brows. At this particular angle, she is the very image of Helen Argyros.

It's rather like looking at a ghost.

"I don't know. Honestly."

"Voss is done for. Once upon a time we were HorusWing, then we were Task Force Peregrinus..."

Avi chews at her lower lip.

"I suppose we get to start all over again."

* ["You've done this before."] -> avi_next_2
* ["Ever consider going back to mercenary work?"] -> avi_next_merc
// Display expedition requirements.
// Check available crew, supplies, fuel and ships.
* ["We're in a whole new Sector. Anything can happen."] -> avi_expedition
* [Leave the matter be.] -> avi_menu


=== avi_next_2 ===

"Mm. I have, haven't I?"

Avi looks about the table.

"Better accommodations this time around."

"Food's worse," volunteers one of her officers.

"Food's worse," the former commodore concedes.

* ["Ever consider going back to mercenary work?"] -> avi_next_merc
* ["We're in a whole new Sector. Anything can happen."] -> avi_expedition
* [Leave the matter be.] -> avi_menu


=== avi_next_merc ===

"At my age?"

Avi laughs.

"Captain, the last time I was gainfully employed in the private sector I had to have my mother sign off on my contract."

There follows a lively discussion as to whether the signature in question was, in fact, that of Avi's mother.

"I suppose there's a certain appeal to it. Being able to pick and choose one's employers."

* ["Let me make you the same offer Voss did. Join us."] -> avi_recruit_voss
* ["Come with us. Sinni would like it."] -> avi_recruit_sinni
* [Leave the matter be.] -> avi_menu



// ========================================
// AVI — RECRUITMENT
// ========================================

=== avi_recruit ===

"Employment?"

Avi raises an eyebrow.

"Captain, I'm getting suspicious about these little visits of yours."

One of her officers leans over to whisper something in her ear.

"Shh."

* ["I'd like you to come work for me."] -> avi_recruit_offer
* ["Let me make you the same offer Voss did."] -> avi_recruit_voss
* ["Come with us. Sinni would like it."] -> avi_recruit_sinni
* ["Actually, I had something else in mind."] -> avi_expedition
* ["Never mind."] -> avi_menu


=== avi_recruit_voss ===

"That so?"

The chatter about the table dies away. Several pairs of eyes are suddenly fixed upon you.

Avi sets down her dataslate.

"Captain. I thought we were getting along so well."

* ["I meant the employment part."] -> avi_recruit_voss_2
* ["Well?"] -> avi_recruit_voss_3


=== avi_recruit_voss_2 ===

The former commodore affords you a thin smile.

"An important distinction."

-> avi_recruit_offer


=== avi_recruit_voss_3 ===

"Think I'll take my chances with the tribunal this time."

Avi retrieves her dataslate.

"Goodbye, Captain."

-> END


=== avi_recruit_sinni ===

"Would she now?"

Avi rests her chin in the palm of her hand.

"Did she tell you that?"

* ["No."] -> avi_recruit_sinni_2
* ["No. But I imagine she would."] -> avi_recruit_sinni_2


=== avi_recruit_sinni_2 ===

"Mm. I used to do quite a bit of imagining on her behalf."

She gives you a little smile.

"Ask her."

-> avi_recruit_offer


=== avi_recruit_offer ===

{ boolean AviRecruitable |
    -> avi_recruit_offer_2
|
    -> avi_recruit_decline
}


=== avi_recruit_decline ===

"That's a very generous offer, Captain."

Avi examines her fingernails.

"You killed a lot of my friends. A hell of a lot of my men."

"And yes, I'd have done the same to you. Stars know I tried."

She looks up at you.

"But going to work for the bastard who wiped out my fleet?"

Avi shakes her head.

"Once was enough."

* ["I understand."] -> avi_menu
* ["Fine. Do what you want for all I care."] -> avi_menu


=== avi_recruit_offer_2 ===

"You beat us, Captain. The whole damn Expeditionary Fleet. You, my little cousin and that dinky fleet of yours."

Avi lets out a long sigh, a curiously satisfied smile playing about her lips.

"I'll admit it. I'm intrigued."

"So. What's the job?"

* ["Command a ship for me. Follow my lead."] -> avi_recruit_offer_3


=== avi_recruit_offer_3 ===

"Sure."

You had anticipated considerably more difficulty in securing the services of one of the Hegemony's most accomplished naval officers.

"One condition."

Ah.

"You take the rest of HorusWing."

Avi sweeps an arm about the table, the occupants of which have been following the proceedings with considerable interest.

"And the boys, of course. They've got them in the brig next door."

* ["Done."] -> avi_recruit_accept
* ["It's actually them I wanted."] -> avi_recruit_joke


=== avi_recruit_joke ===

"Ha. Ha ha."

* ["You can come too."] -> avi_recruit_joke_2


=== avi_recruit_joke_2 ===

Avi rolls her eyes. One of her officers gives her a consolatory pat on the shoulder, to a chorus of laughter from the others.

-> avi_recruit_accept


=== avi_recruit_accept ===

"Well, ladies?"

The officers of the erstwhile mercenary company put their heads together. Following a remarkably brief consultation, one of them slides a dataslate across the table to Avi.

"We've got a few stipulations."

Avi makes a handful of entries upon the slate. Your TriPad announces the receipt of a document some forty-seven pages in length.

Evidently the possibility of your extending an offer of employment to the survivors of HorusWing has been the subject of some prior discussion.

* [Review the terms.] -> avi_recruit_terms


=== avi_recruit_terms ===

The standard articles of employment of the independent fighting man, with certain amendments. The officers of HorusWing have a rather healthy opinion of the market value of their services.

One of the amendments catches your eye.

The commanding officer of HorusWing reserves the right to refuse any assignment which, in her professional estimation, would entail the destruction of her command. The exercise of this prerogative is to have no bearing upon the continued employment of her officers and men.

"Forgot to ask for that one last time."

* [Sign the contract.] -> avi_recruited
* [Reconsider.] -> avi_menu


=== avi_recruited ===

You affix your signature to the document.

There is a great scraping of chairs against the deck as Avi and her officers rise to their feet.

Muratani Avi brings her right fist to her open left palm and, with a graceful inclination of her upper body, executes the full Eventide canton salute.

So that's what the rest of it looks like.

"Commodore Muratani..."

She stops.

"No. Just Muratani Avi now. Reporting for duty."

She holds the salute a little longer than is customary.

"Does Sinni know?"

* ["She's about to find out."] -> avi_recruited_end


=== avi_recruited_end ===

"Oh, good."

Avi's grin broadens considerably.

// Recruit Muratani Avi.
// Restore the Silent Raptor to active service.
// Release the surviving personnel of Task Force Peregrinus.
// Unlock Sinni and Avi fleet interactions.

[Officer gained: Muratani Avi]

-> END



// ========================================
// AVI — INDEPENDENT EXPEDITION
// ========================================

=== avi_expedition ===

"You mean... leave?"

Avi goes quiet. She seems to have some difficulty meeting your gaze all of a sudden. Her eyes settle upon a point somewhere beyond the far bulkhead of the brig.

"I... suppose that'd be nice."

The former commodore sighs. "But hey, me and what fleet? I've got no boss, no money and a life sentence to look forward to."

* ["We've found the coronal path to the Orion Sector. We could give you ships. Crew."] -> avi_expedition_2
* ["How about a fleet of your own? We could even give you a head start."] -> avi_expedition_3


=== avi_expedition_3 ===

"Captain. Quit being such a tease." Avi winks. "I'm a sore loser, you know."

"But..."

-> avi_expedition_2


=== avi_expedition_2 ===

"Why would you do that for me?"

She cocks her head. You have grown rather accustomed to conducting your conversations with Muratani Avi through the intermediary of a great white eye painted upon a military helmet.

Her own eyes are considerably less discreet.

There is a little spark of excitement in them.

* ["It's what Sinni would want."] -> avi_expedition_reply_sinni
* ["I respect you too. I want to see who you choose to be."] -> avi_expedition_reply_respect


=== avi_expedition_reply_sinni ===

"Would it?"

Avi smiles a little.

"Funny. Used to be I couldn't go anywhere without that girl following me. I still remember her running down the hall after me, tripping over those huge dresses of hers."

"Now she's sending me away."

-> avi_expedition_4


=== avi_expedition_reply_respect ===

"Oh?"

Avi puts a hand to her breast in a rather unconvincing affectation of maidenly embarrassment.

"Captain, Captain. Be still, my heart."

There is a little laughter about the table.

"And here I thought I'd made quite enough of a spectacle of myself for one lifetime."

* ["You've got another half a lifetime to go."] -> avi_expedition_reply_respect_2
* ["Quit playing coy. You know you want this."] -> avi_expedition_reply_respect_2


=== avi_expedition_reply_respect_2 ===

"That I do."

Avi runs a thumb along the edge of her dataslate.

"That I do."

-> avi_expedition_4


=== avi_expedition_4 ===

One of Avi's officers has been following the conversation with considerable interest.

"Are we talking about the boys, too?"

"And the boys, yes," Avi answers on your behalf.

She turns to you for confirmation.

* ["Anyone who wants to go."] -> avi_expedition_5


=== avi_expedition_5 ===

"Well, then."

The former commodore sits up in her chair.

"What's the job?"

* ["Explore the Orion Sector."] -> avi_expedition_6


=== avi_expedition_6 ===

"Sure. What are we looking for? Habitable worlds? Domain installations? Any particular sort of salvage?"

* ["Whatever takes your fancy."] -> avi_expedition_7


=== avi_expedition_7 ===

"And the salvage rights?"

* ["Yours."] -> avi_expedition_8


=== avi_expedition_8 ===

"Quotas?"

* ["None."] -> avi_expedition_9


=== avi_expedition_9 ===

There is a rather prolonged silence about the table.

"Come on, Captain. What are you getting out of this?"

* ["I'd appreciate a copy of your charts."] -> avi_expedition_10


=== avi_expedition_10 ===

Avi leans back in her chair, interlacing her fingers behind her head.

"And what's my dear cousin going to be doing in the meantime?"

* ["Exploring with me."] -> avi_expedition_sinni


=== avi_expedition_sinni ===

"Well, shit. We'd best get a move on before she gets to all the interesting bits."

Avi turns to one of her officers.

"Get me the latest survey of the coronal path. If we can shave a few days off the transit--"

* ["Avi."] -> avi_expedition_sinni_2


=== avi_expedition_sinni_2 ===

"Hm?"

* ["You're not racing Sinni."] -> avi_expedition_sinni_3


=== avi_expedition_sinni_3 ===

Avi opens her mouth.

Closes it.

For some time she appears to be giving this last piece of information rather more consideration than she afforded the financial particulars of your proposal.

"Well. What if I get there first?"

* ["Then you get there first."] -> avi_expedition_chart


=== avi_expedition_chart ===

"Here you are, Avi."

A dataslate is slid across the table.

The chart of the Orion Sector is a rather sorry affair. A handful of ancient navigational fixes, a scattering of stellar objects of uncertain disposition and, in the immediate vicinity of the far terminus of the coronal path, the fruits of your own expedition's labors.

Beyond these, a great deal of empty space.

Avi takes up a stylus and begins the business of plotting a course.

* [Have a look.] -> avi_expedition_chart_2


=== avi_expedition_chart_2 ===

You have spent enough time in the company of your chief navigator to recognize something of the calculations being performed upon the little screen. The familiar procession of figures, the little corrections made in the margins of the chart. Even the peculiar habit of holding the stylus between the middle and ring fingers while manipulating the display with the index.

For a moment you could almost be looking over Sinni's shoulder.

Avi pauses over a little congregation of stars some considerable distance off her projected course.

"What's that?"

One of her officers leans over for a look.

There follows a brief discussion concerning a peculiarity in the emission spectrum of one of the stars in question. A second dataslate is produced, then a third.

Apparently nobody knows.

* ["Why don't you go have a look?"] -> avi_expedition_chart_3


=== avi_expedition_chart_3 ===

"That's a hell of a detour, Captain."

* ["Are you in a hurry?"] -> avi_expedition_chart_4

=== avi_expedition_chart_4 ===

Avi looks up at you.

For a moment her expression is quite blank.

Then she laughs.

"No."

The stylus describes a great, extravagant arc across the chart.

"No, I suppose I'm not."

* ["Well? Do we have a deal?"] -> avi_expedition_confirm

=== avi_expedition_confirm ===

It is a curious experience negotiating the outfitting of a naval expedition with a company of prisoners of war.

The officers of the former Task Force Peregrinus have some very definite opinions on the subject of long-range exploration. Over the course of the following hour your TriPad accumulates a substantial body of correspondence concerning the relative merits of civilian and military drive assemblies, the anticipated consumption of fuel and spare parts, and the minimum acceptable complement of trained survey personnel.

Someone has appended a rather ambitious requisition for fresh produce.

You recognize the handwriting.



* [Finance Muratani Avi's expedition.] -> avi_expedition_funded

=== avi_expedition_funded ===

The requisite financial and administrative arrangements occupy the better part of an afternoon.

News of the expedition has evidently reached the adjoining brig. At intervals throughout the proceedings a somewhat harried Spartan arrives at the door in the company of yet another Hegemony officer whose particular expertise has been deemed indispensable to the enterprise.

By the time you take your leave there is scarcely room at the table for the commodore herself.

Something catches your eye on the way out.

* [Take a closer look.] -> avi_expedition_funded_2


=== avi_expedition_funded_2 ===

Someone has appropriated a standard set of Hegemony shipping articles for the use of the new expedition.

The seal of Hegemony Expeditionary Command has been rather carelessly expunged. In its place, someone has sketched a little bird with its wings outstretched.

Beneath it, in a familiar hand.

HORUSWING

"Captain?"

* [Turn around.] -> avi_expedition_funded_3


=== avi_expedition_funded_3 ===

"Do me a favor, will you?"

Avi has extricated herself from the press of bodies about the table.

"Ask Sinni if there's anywhere she'd particularly like me to have a look at."

* ["Tell her yourself. She'll be stopping by."] -> avi_expedition_funded_end


=== avi_expedition_funded_end ===

"Thanks."

By the time the brig door closes behind you, Muratani Avi is once again poring over a chart of the stars.

// Release Avi and the surviving personnel of Task Force Peregrinus.
// Establish HorusWing as an independent exploration fleet.
// Record departure and the ships transferred. Expedition reports are on hold.
// Avi does not join the player's fleet.

[Expedition funded: HorusWing]

-> END
