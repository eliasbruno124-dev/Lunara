import { TipCategory } from '@prisma/client';
import type { BuiltInTip } from './tip.js';

const TALKING_TIPS: readonly BuiltInTip[] = [
  {
    number: 2,
    category: TipCategory.COMMUNICATION,
    offers: ['conversation'],
    source: 'followUpQuestions',
    de: {
      title: 'Zwei Nachfragen, bevor du von dir erzählst',
      body: 'Wer nachfragt, wirkt sympathischer. In Chats mit über 600 Teilnehmenden und beim Speeddating machten vor allem die Fragen den Unterschied, die an die letzte Antwort anknüpften.',
      action: 'Wenn dir heute vom Tag erzählt wird, stell zwei Nachfragen, bevor du mit deinem anfängst. „Und was hat sie dann gesagt?“ genügt.',
    },
    en: {
      title: 'Two questions before your own story',
      body: 'Asking makes people like you more. In chats with over 600 participants and at speed dating, it was mainly follow-up questions about the last answer that made the difference.',
      action: 'When you hear about their day, ask two follow-ups before you start on yours. “And what did she say then?” is enough.',
    },
  },
  {
    number: 5,
    category: TipCategory.COMMUNICATION,
    de: {
      title: 'Ein Nein ohne Nachverhandlung',
      body: 'Wenn auf jedes Nein ein „Warum?“ folgt, sagt man irgendwann Ja, ohne es zu meinen.',
      action: 'Bei der nächsten Absage: „Alles klar, dann ein andermal.“ Und danach kein Seufzen.',
    },
    en: {
      title: 'A no without a negotiation',
      body: 'If every no is followed by “Why?”, sooner or later people say yes without meaning it.',
      action: 'The next time you’re turned down: “All right, another time.” And no sighing afterwards.',
    },
  },
  {
    number: 26,
    category: TipCategory.EMOTIONAL_SUPPORT,
    offers: ['conversation'],
    source: 'fittingSupport',
    de: {
      title: 'Zuhören, mitdenken oder abnehmen',
      body: 'Unterstützung tut vor allem dann gut, wenn sie zum Bedarf passt, zeigte eine Studie mit 67 Paaren. Ein Ratschlag nützt wenig, wenn jemand nur erzählen wollte.',
      action: '„Soll ich zuhören, mitdenken oder dir etwas abnehmen?“ Halte dich danach an die Antwort.',
    },
    en: {
      title: 'Listen, think along or take over',
      body: 'Support helps most when it fits what the other person needs, as a study of 67 couples showed. Advice is little use to someone who only wanted to talk.',
      action: '“Should I listen, think along, or take something off your hands?” Then stick to the answer.',
    },
  },
  {
    number: 27,
    category: TipCategory.EMOTIONAL_SUPPORT,
    source: 'apologies',
    de: {
      title: 'Entschuldigen ohne Umwege',
      body: 'Eine Untersuchung mit 755 Personen verglich die Bestandteile einer Entschuldigung. Am meisten zählte, die Verantwortung zu übernehmen, danach das Angebot, den Schaden zu beheben. Um Verzeihung zu bitten brachte am wenigsten.',
      action: '„Ich habe die Abholung vergessen. Das war mein Fehler, ich fahre jetzt los.“ Kein „aber“, keine Vorgeschichte.',
    },
    en: {
      title: 'Apologize without detours',
      body: 'A study with 755 people compared the parts of an apology. Taking responsibility counted most, then the offer to repair the damage. Asking for forgiveness counted least.',
      action: '“I forgot the pickup. That was my mistake, I’m leaving now.” No “but”, no backstory.',
    },
  },
  {
    number: 29,
    category: TipCategory.EMOTIONAL_SUPPORT,
    offers: ['conversation'],
    de: {
      title: 'Merk dir einen fremden Termin',
      body: 'Vor einer Prüfung oder einem wichtigen Gespräch wünschen alle viel Glück. Am Abend danach fragt oft niemand mehr.',
      action: 'Stell dir für den nächsten solchen Termin eine Erinnerung und frag abends: „Wie lief das Gespräch mit deiner Chefin?“',
    },
    en: {
      title: 'Remember an appointment that isn’t yours',
      body: 'Before an exam or a big meeting, everyone wishes you luck. That evening, often nobody asks how it went.',
      action: 'Set a reminder for the next one and ask in the evening: “How did the talk with your boss go?”',
    },
  },
  {
    number: 30,
    category: TipCategory.EMOTIONAL_SUPPORT,
    offers: ['conversation'],
    de: {
      title: 'Sätze, die mit „Wenigstens“ anfangen',
      body: '„Wenigstens ist nichts Schlimmes passiert“ soll trösten und klingt trotzdem wie: Stell dich nicht so an.',
      action: 'Bleib mit dem ersten Satz beim Ärger: „So ein Mist.“ Nach dem Guten daran könnt ihr morgen suchen.',
    },
    en: {
      title: 'Sentences that start with “At least”',
      body: '“At least nothing worse happened” is meant to comfort and still sounds like: don’t make a fuss.',
      action: 'Let your first sentence stay with the problem: “That’s really annoying.” You can look for the bright side tomorrow.',
    },
  },
  {
    number: 46,
    category: TipCategory.COMMUNICATION,
    offers: ['household'],
    de: {
      title: '„Sag Bescheid, wenn du was brauchst“',
      body: 'Das ist nett gemeint, gibt die Arbeit aber zurück: Jemand muss sich überlegen, was du tun könntest, und dich dann darum bitten.',
      action: 'Biete etwas Bestimmtes mit Uhrzeit an: „Ich fahre um fünf einkaufen. Was soll ich mitbringen?“',
    },
    en: {
      title: '“Let me know if you need anything”',
      body: 'It’s meant kindly but hands the work back. Someone has to think of something you could do and then ask you for it.',
      action: 'Offer something specific with a time: “I’m going shopping at five. What should I bring?”',
    },
  },
  {
    number: 111,
    category: TipCategory.EMOTIONAL_SUPPORT,
    source: 'gratitude',
    de: {
      title: 'Danke, und wofür genau',
      body: 'Über 65 Paare führten Tagebuch. War eine Seite dankbar, fühlten sich am nächsten Tag beide in der Beziehung wohler.',
      action: 'Bedank dich heute für etwas Bestimmtes: „Danke, dass du das mit der Versicherung geklärt hast. Ich hätte es vor mir hergeschoben.“',
    },
    en: {
      title: 'Thank you, and what for',
      body: 'More than 65 couples kept a diary. When one of them felt grateful, both were happier in the relationship the next day.',
      action: 'Say thank you for one specific thing today: “Thanks for sorting out the insurance. I would have kept putting it off.”',
    },
  },
  {
    number: 112,
    category: TipCategory.EMOTIONAL_SUPPORT,
    source: 'compliments',
    de: {
      title: 'Das Kompliment, das du nie ausgesprochen hast',
      body: 'In einem Versuch machten sich Menschen Komplimente, die sich im Schnitt seit zehn Jahren kannten. Die Freude war größer als vorher geschätzt, und peinlich war es seltener.',
      action: 'Sag heute eins, das du schon lange denkst und bisher für selbstverständlich gehalten hast.',
    },
    en: {
      title: 'The compliment you never said out loud',
      body: 'In one experiment, people who had known each other for ten years on average exchanged compliments. They caused more joy than expected and were less awkward.',
      action: 'Say one today that you’ve been thinking for a long time and always took for granted.',
    },
  },
  {
    number: 113,
    category: TipCategory.EMOTIONAL_SUPPORT,
    offers: ['conversation'],
    source: 'goodNews',
    de: {
      title: '„Schön für dich“ ist zu wenig',
      body: '79 Paare wurden gefilmt, während sie einander gute Nachrichten erzählten. Wo sich jemand sichtbar mitfreute, war die Beziehung acht Wochen später zufriedener. Trost bei schlechten Nachrichten sagte das weniger gut voraus.',
      action: 'Bei der nächsten guten Nachricht legst du das Handy weg und fragst nach den Einzelheiten.',
    },
    en: {
      title: '“Good for you” isn’t enough',
      body: '79 couples were filmed while telling each other good news. Where the reaction was visibly enthusiastic, the relationship was happier eight weeks later. Comfort over bad news was a weaker predictor.',
      action: 'The next time there’s good news, put your phone down and ask for the details.',
    },
  },
  {
    number: 118,
    category: TipCategory.COMMUNICATION,
    de: {
      title: 'Wenn du selbst nicht kannst',
      body: 'Auch du hast Tage, an denen nichts mehr geht. Wenn du es früh sagst, lässt sich das einplanen.',
      action: 'Sag, was heute ausfällt und was stattdessen geht: „Kochen schaffe ich nicht mehr, aber ich bestelle uns etwas.“',
    },
    en: {
      title: 'When you’re the one who can’t',
      body: 'You have days with nothing left in the tank too. If you say it early, the two of you can plan around it.',
      action: 'Say what won’t happen today and what will: “I can’t manage cooking, but I’ll order something for us.”',
    },
  },
];

const HOUSEHOLD_TIPS: readonly BuiltInTip[] = [
  {
    number: 4,
    category: TipCategory.PRACTICAL_HELP,
    offers: ['household'],
    source: 'mentalLoad',
    de: {
      title: 'Eine Aufgabe samt Drandenken',
      body: 'Einkaufen beginnt damit, zu merken, was fehlt. In Interviews mit 35 Paaren blieb dieser unsichtbare Teil der Arbeit meist an einer Person hängen.',
      action: 'Nimm dir ein Gebiet, etwa Arzttermine oder Geschenke, und behalte es ganz: daran denken, planen, erledigen. Niemand soll dich erinnern müssen.',
    },
    en: {
      title: 'One job, thinking included',
      body: 'Shopping starts with noticing what’s missing. In interviews with 35 couples, this invisible part of the work mostly stayed with one person.',
      action: 'Take one area, such as gifts or doctor’s appointments, and own all of it: remembering, planning, doing. Nobody should have to remind you.',
    },
  },
  {
    number: 6,
    category: TipCategory.PRACTICAL_HELP,
    offers: ['household'],
    source: 'dishes',
    de: {
      title: 'Bis zum letzten Topf',
      body: 'Eine US-Studie verglich, wie sich Paare die Hausarbeit teilen. Am stärksten wirkte der Abwasch: Frauen, die ihn mit ihrem Partner teilten, waren am zufriedensten. Blieb er an ihnen hängen, gab es öfter Streit.',
      action: 'Mach die Küche heute ganz fertig, auch die Pfanne, die „noch einweichen muss“, und die Krümel unter dem Toaster.',
    },
    en: {
      title: 'Down to the last pan',
      body: 'A US study compared how couples share housework. Dishes mattered most: women who shared them with their partner were the most satisfied. Where the dishes were left to them, there was more conflict.',
      action: 'Finish the kitchen completely tonight, including the pan that “needs to soak” and the crumbs under the toaster.',
    },
  },
  {
    number: 9,
    category: TipCategory.PRACTICAL_HELP,
    offers: ['household'],
    de: {
      title: 'Wäsche ist im Schrank fertig',
      body: 'Die Maschine anzustellen dauert zwei Minuten. Aufhängen, falten und einräumen dauert eine halbe Stunde, und genau das bleibt liegen.',
      action: 'Nimm den Korb, der gerade herumsteht, und bring ihn bis in den Schrank. Einzelne Socken dürfen warten.',
    },
    en: {
      title: 'Laundry is done when it’s put away',
      body: 'Starting the machine takes two minutes. Hanging, folding and putting away takes half an hour, and that’s the part that gets left.',
      action: 'Take the basket that’s standing around right now and get it all the way into the closet. Single socks can wait.',
    },
  },
  {
    number: 28,
    category: TipCategory.PRACTICAL_HELP,
    de: {
      title: 'Versprochen heißt eingetragen',
      body: '„Mache ich morgen“ ist schnell gesagt. Vergisst du es, muss dich jemand erinnern und hat die Aufgabe damit wieder selbst.',
      action: 'Trag deine nächste Zusage sofort mit Uhrzeit in den Kalender ein, am besten noch während ihr redet.',
    },
    en: {
      title: 'If you promise it, write it down',
      body: '“I’ll do it tomorrow” is quickly said. If you forget, someone has to remind you, and then the job is theirs again.',
      action: 'Put your next promise in the calendar with a time right away, ideally while you’re still talking.',
    },
  },
  {
    number: 45,
    category: TipCategory.PRACTICAL_HELP,
    offers: ['household'],
    de: {
      title: 'Der Griff, der seit Monaten wackelt',
      body: 'In fast jeder Wohnung klemmt, tropft oder wackelt seit Monaten etwas. Oft braucht es zehn Minuten und einen Schraubendreher.',
      action: 'Repariere heute eine Sache davon und räum das Werkzeug wieder weg.',
    },
    en: {
      title: 'The handle that’s been loose for months',
      body: 'Almost every home has something that has been stuck, dripping or wobbling for months. Often it takes ten minutes and a screwdriver.',
      action: 'Fix one of those things today and put the tools away again.',
    },
  },
  {
    number: 108,
    category: TipCategory.PRACTICAL_HELP,
    offers: ['household'],
    de: {
      title: 'Der Anruf, den niemand machen will',
      body: 'Hausverwaltung oder Versicherung: Manche Anrufe schiebt man zu zweit wochenlang vor sich her.',
      action: 'Ruf heute an und melde nur das Ergebnis: „Ist erledigt, sie kommen am Dienstag.“',
    },
    en: {
      title: 'The call nobody wants to make',
      body: 'The landlord or the insurance company: some calls get put off by both of you for weeks.',
      action: 'Make it today and only report the result: “It’s done, they’re coming on Tuesday.”',
    },
  },
  {
    number: 109,
    category: TipCategory.PRACTICAL_HELP,
    offers: ['household'],
    source: 'unnoticedSupport',
    de: {
      title: 'Helfen, ohne es zu erwähnen',
      body: 'In einer Tagebuchstudie mit Paaren half die Unterstützung am meisten, die der anderen Person gar nicht auffiel. Sichtbare Hilfe kann sich anfühlen, als käme man allein nicht klar.',
      action: 'Tank das Auto voll oder häng das leere Handy ans Ladegerät. Erzähl nichts davon.',
    },
    en: {
      title: 'Help without mentioning it',
      body: 'In a diary study of couples, the support that helped most was the kind the other person didn’t notice. Visible help can feel like a sign of not coping.',
      action: 'Fill up the car, or plug in the phone that’s out of battery. Don’t bring it up.',
    },
  },
  {
    number: 119,
    category: TipCategory.PRACTICAL_HELP,
    offers: ['household'],
    de: {
      title: 'Zehn Minuten am Sonntag',
      body: 'Wer holt ab, wer kocht, wer ist an welchem Abend weg: Wird das erst am Tag selbst geklärt, gibt es Stress.',
      action: 'Legt am Sonntag beide Kalender nebeneinander. Nimm dir zwei Aufgaben, bevor verteilt wird.',
    },
    en: {
      title: 'Ten minutes on Sunday',
      body: 'Who does the pickup, who cooks, who’s out on which evening: if that only gets settled on the day itself, it’s stressful.',
      action: 'Put both calendars side by side on Sunday. Pick two jobs before anything gets divided up.',
    },
  },
];

const REST_TIPS: readonly BuiltInTip[] = [
  {
    number: 11,
    category: TipCategory.COMFORT,
    offers: ['warmth'],
    source: 'hotWaterBottle',
    de: {
      title: 'Eine Wärmflasche richtig füllen',
      body: '60 bis 70 Grad sind heiß genug. Fülle sie höchstens zu zwei Dritteln, drück die Luft heraus und wickle sie in ein Tuch. Nach zwei bis drei Jahren gehört sie ersetzt, weil das Material altert.',
      action: 'Schau nach, wie alt eure ist. Oft ist eine kleine Blume eingeprägt: In der Mitte steht das Jahr, die Blätter sind die Monate.',
    },
    en: {
      title: 'How to fill a hot water bottle',
      body: 'Never with boiling water: let the kettle cool for five minutes first. Fill it no more than two thirds, squeeze out the air and wrap it in a cloth. After two years it should be replaced, because the rubber deteriorates.',
      action: 'Check how old yours is. Many have a small flower symbol molded into them: the center shows the year, the segments are the months.',
    },
  },
  {
    number: 14,
    category: TipCategory.SPACE,
    offers: ['space'],
    de: {
      title: 'Kopfhörer, auch für kurze Videos',
      body: 'Wer neben dir sitzt, hört jedes Video und jede Sprachnachricht mit und kann nichts davon abstellen.',
      action: 'Nimm heute Abend Kopfhörer. Dann muss niemand erst um Ruhe bitten.',
    },
    en: {
      title: 'Headphones, even for short videos',
      body: 'Whoever sits next to you hears every video and voice message and can’t turn any of it off.',
      action: 'Use headphones tonight. Then nobody has to ask for quiet.',
    },
  },
  {
    number: 16,
    category: TipCategory.SPACE,
    offers: ['space'],
    de: {
      title: 'Zwei Stunden allein in der Wohnung',
      body: 'Wer Ruhe braucht, geht oft selbst aus dem Haus. Die Wohnung einmal für sich zu haben ist aber etwas anderes.',
      action: 'Geh du für zwei Stunden raus und sag vorher, wann du wiederkommst. Wer sonst noch Aufmerksamkeit braucht, kommt mit.',
    },
    en: {
      title: 'Two hours alone at home',
      body: 'Whoever needs quiet is often the one who leaves. Having the place to yourself for once is something else.',
      action: 'You go out for two hours and say beforehand when you’ll be back. Take anyone else who needs attention with you.',
    },
  },
  {
    number: 17,
    category: TipCategory.SPACE,
    offers: ['space'],
    de: {
      title: 'Eine Nachricht, die keine Antwort braucht',
      body: '„Alles gut?“ klingt harmlos, verlangt aber eine Antwort. An vollen Tagen ist das noch ein Punkt auf der Liste.',
      action: 'Schreib heute: „Ich denk an dich. Musst nicht antworten.“ Und frag später nicht nach, ob es angekommen ist.',
    },
    en: {
      title: 'A message that needs no reply',
      body: '“Everything okay?” sounds harmless, but it asks for an answer. On a busy day that’s one more thing on the list.',
      action: 'Write this today: “Thinking of you. No need to reply.” And don’t ask later whether it arrived.',
    },
  },
  {
    number: 18,
    category: TipCategory.SPACE,
    offers: ['conversation'],
    source: 'phones',
    de: {
      title: 'Handys bleiben beim Essen im Flur',
      body: 'In einem Versuch mit über 300 Menschen im Restaurant hatten die weniger Freude am Essen, deren Handy auf dem Tisch lag. Sie langweilten sich auch eher.',
      action: 'Leg deins heute vor dem Essen in den Flur, ohne es anzukündigen. Vielleicht liegt beim Nachtisch ein zweites daneben.',
    },
    en: {
      title: 'Phones stay in the hallway at dinner',
      body: 'In an experiment with over 300 people at a restaurant, those who had their phone on the table enjoyed the meal less. They were also more likely to get bored.',
      action: 'Leave yours in the hallway before dinner tonight, without announcing it. Maybe there’ll be a second one next to it by dessert.',
    },
  },
  {
    number: 20,
    category: TipCategory.SPACE,
    offers: ['space'],
    de: {
      title: 'Ein Zeichen für „jetzt nicht“',
      body: 'Eine geschlossene Tür oder Kopfhörer deutet jeder anders, und schon die Nachfrage ist eine Störung.',
      action: 'Macht ein Zeichen aus, das für euch beide gilt: „Kopfhörer auf heißt, nur im Notfall ansprechen.“',
    },
    en: {
      title: 'A sign for “not now”',
      body: 'Everyone reads a closed door or headphones differently, and even asking is an interruption.',
      action: 'Agree on a sign that counts for both of you: “Headphones on means only interrupt if it’s urgent.”',
    },
  },
  {
    number: 48,
    category: TipCategory.COMFORT,
    offers: ['cuddling'],
    source: 'hugs',
    de: {
      title: 'Eine Umarmung nach dem Streit',
      body: '404 Erwachsene wurden zwei Wochen lang jeden Abend befragt. An Tagen mit Streit ging es denen weniger schlecht, die auch umarmt worden waren. Ob die Umarmung der Grund war, lässt die Studie offen.',
      action: '„Magst du eine Umarmung?“ Geklärt sein muss dafür noch nichts.',
    },
    en: {
      title: 'A hug after an argument',
      body: '404 adults were interviewed every evening for two weeks. On days with conflict, those who had also been hugged felt less bad. Whether the hug was the reason is something the study leaves open.',
      action: '“Would you like a hug?” Nothing has to be settled first.',
    },
  },
  {
    number: 110,
    category: TipCategory.COMFORT,
    de: {
      title: 'Drei Dinge für schlechte Tage',
      body: 'Auf „Was brauchst du?“ fällt einem an schlechten Tagen oft nichts ein. An guten Tagen ist die Antwort leicht.',
      action: 'Frag heute nebenbei nach drei Dingen, die immer helfen, zum Beispiel ein Essen, eine Serie und eine Playlist. Speichere sie im Handy.',
    },
    en: {
      title: 'Three things for bad days',
      body: 'On a bad day, people often can’t think of an answer to “What do you need?” On a good day it’s easy.',
      action: 'Ask in passing today for three things that always help, such as a dish, a show and a playlist. Save them on your phone.',
    },
  },
  {
    number: 114,
    category: TipCategory.SPACE,
    offers: ['space'],
    de: {
      title: 'Eine Nacht getrennt schlafen',
      body: 'Wer schlecht schläft und sich oft umdreht, will meist niemanden wecken und liegt dann still da.',
      action: 'Biete an, heute auf dem Sofa zu schlafen: „Damit du das Bett für dich hast.“ Zum Frühstück bist du wieder da.',
    },
    en: {
      title: 'One night in separate beds',
      body: 'Someone who sleeps badly and keeps turning over usually doesn’t want to wake anyone, and ends up lying still.',
      action: 'Offer to sleep on the couch tonight: “So you have the bed to yourself.” You’ll be back for breakfast.',
    },
  },
  {
    number: 120,
    category: TipCategory.SPACE,
    offers: ['space'],
    de: {
      title: 'Du sagst ab',
      body: 'Eine Einladung abzusagen kostet Überwindung, vor allem wenn man den Grund nicht nennen möchte.',
      action: 'Wenn es heute nicht passt, übernimm den Anruf und nimm es auf dich: „Ich schaffe es heute nicht.“ Den Grund braucht niemand zu wissen.',
    },
    en: {
      title: 'You do the canceling',
      body: 'Turning down an invitation takes some effort, especially if you’d rather not give the reason.',
      action: 'If today doesn’t work out, make the call and take it on yourself: “I can’t make it today.” Nobody needs to know the reason.',
    },
  },
];

const FOOD_TIPS: readonly BuiltInTip[] = [
  {
    number: 22,
    category: TipCategory.FOOD_AND_DRINK,
    offers: ['household'],
    de: {
      title: 'Zwei Vorschläge statt „Was wollen wir essen?“',
      body: 'Mit der offenen Frage gibst du das Planen ab: was im Kühlschrank ist, was schnell geht und was du selbst magst.',
      action: '„Nudeln mit Pesto oder Ofenkartoffeln?“ Dann kochst du, was genannt wird, und räumst hinterher auf.',
    },
    en: {
      title: 'Two suggestions instead of “What should we eat?”',
      body: 'The open question hands over the planning: what’s in the fridge, what’s quick, and what you like yourself.',
      action: '“Pasta with pesto or roast potatoes?” Then cook whatever gets picked and clean up afterwards.',
    },
  },
  {
    number: 25,
    category: TipCategory.FOOD_AND_DRINK,
    offers: ['household'],
    de: {
      title: 'Bestellen zählt auch',
      body: 'Leichter wird der Abend damit aber nur, wenn du auch aussuchst, bezahlst und hinterher die Kartons wegbringst.',
      action: 'Nimm den Laden, den ihr beide mögt, bestell das Übliche und sag nur noch, wann es da ist.',
    },
    en: {
      title: 'Ordering in counts too',
      body: 'It only makes the evening easier, though, if you also choose, pay and take the boxes out afterwards.',
      action: 'Pick the place you both like, order the usual, and just say when it’ll arrive.',
    },
  },
  {
    number: 50,
    category: TipCategory.FOOD_AND_DRINK,
    offers: ['snacks'],
    de: {
      title: 'Eine Reserve vom Lieblingssnack',
      body: 'Er ist immer dann leer, wenn er gebraucht wird.',
      action: 'Kauf beim nächsten Mal zwei Packungen, leg eine außer Sichtweite und sorg dafür, dass dort immer eine liegt.',
    },
    en: {
      title: 'A reserve of the favorite snack',
      body: 'It always runs out on the day it’s needed.',
      action: 'Buy two packs next time, keep one out of sight, and make sure there’s always one there.',
    },
  },
  {
    number: 115,
    category: TipCategory.FOOD_AND_DRINK,
    offers: ['household'],
    de: {
      title: 'Das Essen von früher',
      body: 'Bei fast jedem gibt es ein Gericht aus der Kindheit, das an schlechten Tagen immer geht.',
      action: 'Frag nach dem Rezept, notfalls bei den Eltern, und koch es einmal zur Probe, bevor es gebraucht wird.',
    },
    en: {
      title: 'The dish from childhood',
      body: 'Almost everyone has one dish from their childhood that always works on a bad day.',
      action: 'Ask for the recipe, from the parents if need be, and cook it once as a trial before it’s needed.',
    },
  },
  {
    number: 116,
    category: TipCategory.FOOD_AND_DRINK,
    de: {
      title: 'Abendessen an die andere Adresse',
      body: 'Auch wenn ihr heute nicht am selben Ort seid, kannst du etwas gegen den leeren Kühlschrank tun.',
      action: '„Bist du um sieben zu Hause? Dann klingelt es mit Suppe.“ Bestell und bezahl online.',
    },
    en: {
      title: 'Dinner to the other address',
      body: 'Even if you’re not in the same place today, you can do something about an empty fridge.',
      action: '“Will you be home at seven? Someone will ring with soup.” Order and pay online.',
    },
  },
];

const TOGETHER_TIPS: readonly BuiltInTip[] = [
  {
    number: 41,
    category: TipCategory.GENERAL,
    source: 'newActivities',
    de: {
      title: 'Etwas, das ihr beide noch nie gemacht habt',
      body: 'Paare, die in Versuchen zusammen etwas Neues und Aufregendes machten, bewerteten ihre Beziehung danach besser als Paare mit einer alltäglichen Aufgabe.',
      action: 'Such etwas aus, bei dem ihr beide Anfänger seid, zum Beispiel Bouldern oder ein Gericht, dessen Namen ihr nicht aussprechen könnt.',
    },
    en: {
      title: 'Something neither of you has ever done',
      body: 'In experiments, couples who did something new and exciting together rated their relationship higher afterwards than couples with an everyday task.',
      action: 'Pick something where you’re both beginners, like bouldering or a dish whose name you can’t pronounce.',
    },
  },
  {
    number: 117,
    category: TipCategory.GENERAL,
    source: 'kindness',
    de: {
      title: 'Eine Kleinigkeit, die dir zu klein vorkommt',
      body: 'In einem Versuch verschenkten Leute an einem kalten Tag heiße Schokolade und schätzten, wie sehr sich die Beschenkten freuen. Sie schätzten zu niedrig.',
      action: 'Mach heute etwas, bei dem du denkst, das lohnt sich nicht: das Auto freikratzen oder den Tee schon hinstellen.',
    },
    en: {
      title: 'A small thing that seems too small',
      body: 'In one experiment, people gave away hot chocolate on a cold day and guessed how happy it would make the others. They guessed too low.',
      action: 'Do something today that hardly seems worth it, like scraping the ice off the car or having the tea ready.',
    },
  },
  {
    number: 121,
    category: TipCategory.GENERAL,
    source: 'thinking',
    de: {
      title: 'Das Denken bleibt gleich',
      body: 'Eine Auswertung von 102 Studien mit 3.943 Menschen suchte nach Veränderungen von Gedächtnis, Aufmerksamkeit und anderen Fähigkeiten im Lauf des Zyklus. Belastbare Unterschiede fand sie keine.',
      action: 'Beim nächsten Spruch über Hormone am Familientisch hast du eine Zahl.',
    },
    en: {
      title: 'Thinking stays the same',
      body: 'A review of 102 studies with 3,943 people looked for changes in memory, attention and other abilities over the cycle. It found no robust differences.',
      action: 'The next time someone jokes about hormones at the family table, you have a number.',
    },
  },
  {
    number: 122,
    category: TipCategory.GENERAL,
    de: {
      title: 'Was du hier siehst, bleibt bei dir',
      body: 'Die Gesundheitsdaten in Lunara wurden mit dir geteilt und mit niemandem sonst. Auch eine gut gemeinte Andeutung am Telefon verrät schon etwas davon.',
      action: 'Frag einmal, was Familie und Freunde wissen dürfen, und halte dich daran.',
    },
    en: {
      title: 'What you see here stays with you',
      body: 'The health data in Lunara was shared with you and with nobody else. Even a well-meant hint on the phone gives something away.',
      action: 'Ask once what family and friends may know, and stick to it.',
    },
  },
];

/** Need no health data and stay available on private days. */
export const EVERYDAY_TIPS: readonly BuiltInTip[] = [
  ...TALKING_TIPS,
  ...HOUSEHOLD_TIPS,
  ...REST_TIPS,
  ...FOOD_TIPS,
  ...TOGETHER_TIPS,
];
