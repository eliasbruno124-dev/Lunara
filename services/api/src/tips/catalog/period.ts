import { CyclePhase, TipCategory } from '@prisma/client';
import type { BuiltInTip } from './tip.js';

const duringPeriod = { category: TipCategory.PERIOD_DAYS, phase: CyclePhase.MENSTRUATION } as const;

/** For days with a period, recorded or with its end assumed. */
export const PERIOD_TIPS: readonly BuiltInTip[] = [
  {
    ...duringPeriod,
    number: 31,
    offers: ['household'],
    de: {
      title: 'Die richtige Packung',
      body: 'Binden und Tampons gibt es in so vielen Größen und Stärken, dass die falsche Packung meist ungeöffnet im Schrank bleibt. Ein Foto von der richtigen erspart dir jeden Anruf aus dem Drogeriemarkt.',
      action: 'Fotografiere die Packung im Bad und frag einmal, ob das die bevorzugte Sorte ist. Beim nächsten Einkauf bringst du genau die mit.',
    },
    en: {
      title: 'The right pack',
      body: 'Pads and tampons come in so many sizes and strengths that the wrong pack usually stays unopened in the cupboard. One photo of the right one saves you every call from the store.',
      action: 'Take a photo of the pack in the bathroom and ask once whether it’s the preferred kind. Next time you shop, bring exactly that one.',
    },
  },
  {
    ...duringPeriod,
    number: 33,
    offers: ['space'],
    source: 'periodPain',
    de: {
      title: 'Woher die Krämpfe kommen',
      body: 'Die Gebärmutter ist ein Muskel. Während der Periode zieht sie sich zusammen und stößt die Schleimhaut ab, ausgelöst durch Botenstoffe, die Prostaglandine heißen. Manche haben dazu Übelkeit, Durchfall oder Kopfschmerzen.',
      action: 'Halte den Abend frei von allem, was sich verschieben lässt. Wird es ein guter Tag, habt ihr eben Zeit übrig.',
    },
    en: {
      title: 'Where the cramps come from',
      body: 'The uterus is a muscle. During a period, chemical messengers called prostaglandins make it contract and shed its lining. Some people get nausea, diarrhea or a headache along with it.',
      action: 'Keep the evening free of anything that can wait. If it turns into a good day, you have time left over.',
    },
  },
  {
    ...duringPeriod,
    number: 34,
    source: 'heavyPeriods',
    de: {
      title: 'Alle zwei bis drei Stunden ein Halt',
      body: 'Eine normale Binde oder ein normaler Tampon ist im Schnitt nach etwa vier Stunden voll, an starken Tagen früher. Bei einer langen Fahrt oder Wanderung zählt dann, wie weit die nächste Toilette weg ist.',
      action: 'Plane bei Ausflügen alle zwei bis drei Stunden einen Halt mit Toilette ein und sag ihn einfach an. Dann muss niemand darum bitten.',
    },
    en: {
      title: 'A stop every two to three hours',
      body: 'A regular pad or tampon is full after about four hours on average, sooner on heavy days. On a long drive or a hike, what counts then is how far away the next restroom is.',
      action: 'On trips, plan a stop with a restroom every two to three hours and just announce it. That way nobody has to ask.',
    },
  },
  {
    ...duringPeriod,
    number: 35,
    source: 'periodPain',
    de: {
      title: 'Schmerzen, die ganze Tage kosten',
      body: 'Etwa 1 von 10 Frauen hat jeden Monat ein bis drei Tage lang so starke Regelschmerzen, dass der normale Alltag nicht geht. Dahinter kann eine behandelbare Ursache wie Endometriose stecken. Ein Termin lohnt sich auch, wenn die Schmerzen mit der Zeit zunehmen.',
      action: '„Sollen wir das mal abklären lassen? Ich mache den Termin und komme mit, wenn du willst.“ In einer ruhigen Woche lässt sich das besser besprechen als mitten in den Krämpfen.',
    },
    en: {
      title: 'Pain that costs whole days',
      body: 'About 1 in 10 women have period pain so severe that normal life stops for one to three days every month. There can be a treatable cause such as endometriosis. An appointment is also worth it if the pain gets worse over time.',
      action: '“Should we get this checked? I’ll make the appointment and come along if you want.” That’s easier to talk about in a calm week than in the middle of a cramp.',
    },
  },
  {
    ...duringPeriod,
    number: 66,
    offers: ['reminders'],
    source: 'cycleDays',
    de: {
      title: 'Was „Tag 1“ heißt',
      body: 'Gezählt wird ab dem ersten Blutungstag. Er ist Tag 1 des Zyklus, und in Arztpraxen wird fast immer nach diesem Datum gefragt. In Lunara bleibt es im Kalender stehen, auch für zurückliegende Monate.',
      action: 'Erinnere vor dem nächsten Arzttermin kurz daran: „Schreib dir auf, wann deine letzte Periode angefangen hat. Danach fragen sie bestimmt.“',
    },
    en: {
      title: 'What “day 1” means',
      body: 'Counting starts on the first day of bleeding. That’s day 1 of the cycle, and doctors almost always ask for that date. Lunara keeps it in the calendar, past months included.',
      action: 'Before the next appointment, a quick reminder: “Write down when your last period started. They’re going to ask.”',
    },
  },
  {
    ...duringPeriod,
    number: 67,
    source: 'heavyPeriods',
    de: {
      title: 'Anderthalb Schnapsgläser',
      body: 'So viel Blut geht bei einer Periode im Schnitt verloren, etwa 60 ml. Regelmäßig mehr als 80 ml gelten als zu viel. Ein Zeichen dafür ist, wenn Binde oder Tampon alle ein bis zwei Stunden gewechselt werden müssen. Auf Dauer kann Eisenmangel entstehen, und behandeln lässt es sich auch.',
      action: 'Wenn du mitbekommst, dass es jeden Monat so ist: „Das muss nicht so bleiben, das lässt sich behandeln. Soll ich dir den Artikel schicken?“',
    },
    en: {
      title: 'One and a half shot glasses',
      body: 'That’s roughly how much blood is lost in an average period, about 60 ml. Regularly losing more than 80 ml counts as heavy. One sign is having to change a pad or tampon every hour or two. Over time it can cause iron deficiency, and it can be treated.',
      action: 'If you notice it’s like that every month: “It doesn’t have to stay this way, it can be treated. Want me to send you the article?”',
    },
  },
  {
    ...duringPeriod,
    number: 68,
    source: 'cycle',
    de: {
      title: 'Drei bis sieben Tage',
      body: 'So lange dauert die Periode bei den meisten. Am stärksten ist sie in der Regel an den ersten beiden Tagen, danach lässt sie nach.',
      action: 'Schau, ob diese Woche etwas Anstrengendes ansteht, und schlag einen Termin ein paar Tage später vor. Mit den anderen klärst du das selbst.',
    },
    en: {
      title: 'Three to seven days',
      body: 'That’s how long a period lasts for most people. It’s usually heaviest on the first two days and then eases off.',
      action: 'Check whether something strenuous is planned this week and suggest moving it back a few days. You sort it out with the others.',
    },
  },
  {
    ...duringPeriod,
    number: 72,
    offers: ['household'],
    source: 'bloodStains',
    de: {
      title: 'Blutflecken: erst kaltes Wasser',
      body: 'In heißem Wasser gerinnt das Eiweiß im Blut, und der Fleck setzt sich im Stoff fest. Mit kaltem Wasser und Seife lassen sich frische Flecken vorbehandeln, danach kann alles normal in die Maschine.',
      action: 'Wenn mal etwas daneben geht: Laken kalt einweichen, waschen, Bett neu beziehen. Und mach kein Thema daraus.',
    },
    en: {
      title: 'Blood stains: start with cold water',
      body: 'Hot water sets the protein in blood, and the stain stays. Treat fresh stains with cold water and a little detergent first, then everything can go in the wash as usual.',
      action: 'If something leaks: soak the sheet in cold water, wash it, make the bed. And don’t make a thing of it.',
    },
  },
  {
    ...duringPeriod,
    number: 73,
    offers: ['household'],
    source: 'toiletWaste',
    de: {
      title: 'Ein Eimer mit Deckel neben der Toilette',
      body: 'Binden, Tampons und Feuchttücher gehören nicht ins Klo, sie verstopfen Rohre und Pumpen. Fehlt ein Eimer im Bad, bleibt nur der Weg durch die Wohnung zum Müll.',
      action: 'Stell einen kleinen Eimer mit Deckel hin, leg ein paar Beutel dazu und leere ihn selbst, wenn du den Müll rausbringst.',
    },
    en: {
      title: 'A bin with a lid next to the toilet',
      body: 'Pads, tampons and wipes don’t belong in the toilet, they block pipes and pumps. Without a bin in the bathroom, the only option is a walk through the apartment to the trash.',
      action: 'Put a small bin with a lid there, add a few bags, and empty it yourself when you take out the trash.',
    },
  },
  {
    ...duringPeriod,
    number: 74,
    source: 'periodPainSelfCare',
    de: {
      title: 'Etwas ohne Alkohol kaltstellen',
      body: 'Weniger Alkohol kann bei Regelschmerzen helfen. Beim Abend mit Freunden bleibt als Alternative dann oft nur Leitungswasser.',
      action: 'Besorg fürs nächste Treffen etwas Gutes ohne Alkohol und stell es ohne Kommentar neben das Bier. Was getrunken wird, entscheidet jeder selbst.',
    },
    en: {
      title: 'Chill something without alcohol',
      body: 'Cutting down on alcohol can help with period pain. At an evening with friends, that often leaves nothing but tap water.',
      action: 'Get something good without alcohol for the next get-together and put it next to the beer, no comment. Everyone decides for themselves what to drink.',
    },
  },
  {
    ...duringPeriod,
    number: 75,
    offers: ['space'],
    source: 'bowel',
    de: {
      title: 'Das Bad ist vielleicht länger besetzt',
      body: 'In einer Studie mit 156 Frauen hatten 28 Prozent während der Periode Durchfall und 24 Prozent schon in den Tagen davor.',
      action: 'Klopf nicht, frag nicht nach und sorg dafür, dass genug Klopapier da ist.',
    },
    en: {
      title: 'The bathroom may be busy',
      body: 'In a study of 156 women, 28 percent had diarrhea during their period and 24 percent already in the days before.',
      action: 'Don’t knock, don’t ask, and make sure there’s enough toilet paper.',
    },
  },
  {
    ...duringPeriod,
    number: 76,
    offers: ['household'],
    source: 'sickLeave',
    de: {
      title: 'Nur jede Fünfte nennt den wahren Grund',
      body: 'Für eine niederländische Studie wurden über 32.000 Frauen befragt. Rund 4.500 hatten sich wegen ihrer Periode schon krankgemeldet. Nur 20 Prozent von ihnen sagten auf der Arbeit oder in der Schule, weshalb.',
      action: 'Zu Hause braucht es keine Ausrede. „Bleib liegen, ich mache den Rest“ ist ein guter Anfang.',
    },
    en: {
      title: 'Only one in five gives the real reason',
      body: 'A Dutch study asked more than 32,000 women. About 4,500 had called in sick because of their period at some point. Only 20 percent of them told their employer or school why.',
      action: 'At home nobody needs an excuse. “Stay in bed, I’ll do the rest” is a good start.',
    },
  },
  {
    ...duringPeriod,
    number: 77,
    source: 'exercise',
    de: {
      title: 'Eine Runde nach draußen',
      body: 'Bewegung kann Regelschmerzen lindern. Eine Cochrane-Übersicht fand in zehn Studien mit 754 Frauen einen deutlichen Effekt, stuft das Ergebnis wegen der kleinen Studien aber als unsicher ein.',
      action: '„Ich gehe noch eine halbe Stunde raus. Kommst du mit?“ Bei einem Nein gehst du allein und fragst ein andermal wieder.',
    },
    en: {
      title: 'A walk outside',
      body: 'Exercise can ease period pain. A Cochrane review of ten trials with 754 women found a clear effect, but rates the result as uncertain because the trials were small.',
      action: '“I’m going out for half an hour. Want to come?” If the answer is no, go by yourself and ask again another time.',
    },
  },
  {
    ...duringPeriod,
    number: 78,
    offers: ['household'],
    source: 'iron',
    de: {
      title: 'Linsen mit Paprika',
      body: 'Wer menstruiert, soll 16 mg Eisen am Tag aufnehmen, für Männer sind es 11 mg. Viel davon steckt in Hülsenfrüchten und Vollkorn. Vitamin C im selben Essen verbessert die Aufnahme, Kaffee und schwarzer Tee bremsen sie.',
      action: 'Koch diese Woche einmal mit Linsen oder Kichererbsen und gib Paprika und Zitrone dazu. Den Kaffee gibt es mit etwas Abstand danach.',
    },
    en: {
      title: 'Chickpeas with peppers',
      body: 'The NHS puts the daily iron need at 14.8 mg for women aged 19 to 49 and 8.7 mg for men. Good plant sources are beans, chickpeas and nuts. Vitamin C in the same meal helps the body absorb it.',
      action: 'Cook something with beans or chickpeas this week and add peppers and lemon.',
    },
  },
  {
    ...duringPeriod,
    number: 79,
    source: 'endometriosisPartner',
    de: {
      title: 'Endometriose, erklärt für die andere Seite',
      body: 'Bis zu 10 Prozent der Frauen haben Endometriose, und bis zur Diagnose vergehen oft Jahre. gesundheitsinformation.de hat eine eigene Seite für die, die mit ihnen leben. Sie rät, im Haushalt verlässlich zu helfen und auch die eigenen Bedürfnisse anzusprechen.',
      action: 'Lies sie, wenn das bei euch Thema ist, am besten vor dem nächsten schlechten Tag.',
    },
    en: {
      title: 'Endometriosis, explained for partners',
      body: 'Up to 10 percent of women have endometriosis, and it often takes years to be diagnosed. informedhealth.org has a page for their partners. Its advice: take on more of the housework when symptoms are bad, and say what you need yourself.',
      action: 'If this is a topic for the two of you, read it before the next bad day comes.',
    },
  },
  {
    ...duringPeriod,
    number: 80,
    offers: ['household'],
    de: {
      title: 'Ein Schoner unter dem Laken',
      body: 'Mit Sorge um die Matratze schläft man schlecht. Ein wasserdichter, waschbarer Matratzenschoner nimmt sie weg und ist unter dem Laken nicht zu sehen.',
      action: 'Miss eure Matratze aus, bestell einen und zieh ihn beim nächsten Bettwäschewechsel mit auf.',
    },
    en: {
      title: 'A protector under the sheet',
      body: 'Worrying about the mattress makes for bad sleep. A waterproof, washable protector takes care of that, and nobody can see it under the sheet.',
      action: 'Measure your mattress, order one, and put it on the next time you change the bed.',
    },
  },
];
