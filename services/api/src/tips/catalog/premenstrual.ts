import { CyclePhase, TipCategory } from '@prisma/client';
import type { BuiltInTip } from './tip.js';

const beforePeriod = {
  category: TipCategory.PREMENSTRUAL_ESTIMATE,
  phase: CyclePhase.PREMENSTRUAL_ESTIMATE,
} as const;

/** For the days before the estimated start of the next period. */
export const PREMENSTRUAL_TIPS: readonly BuiltInTip[] = [
  {
    ...beforePeriod,
    number: 36,
    offers: ['household'],
    de: {
      title: 'Nachsehen, was noch da ist',
      body: 'Der nächste Beginn ist geschätzt und kann ein paar Tage früher liegen. Eine leere Packung am Sonntagabend ist dann besonders ärgerlich.',
      action: 'Schau heute ins Bad und setz auf die Einkaufsliste, was knapp wird. Danach genügt ein Satz: „Ich habe nachgekauft.“',
    },
    en: {
      title: 'Check what’s left',
      body: 'The next start date is an estimate and may come a few days early. Sunday evening is a bad time to find an empty pack.',
      action: 'Take a look in the bathroom today and put whatever is running low on the shopping list. Then one sentence will do: “I restocked.”',
    },
  },
  {
    ...beforePeriod,
    number: 37,
    de: {
      title: 'Pläne, die sich am selben Tag absagen lassen',
      body: 'Der geschätzte Beginn umfasst mehrere Tage, und wie der erste davon wird, weiß vorher niemand. Teure Konzertkarten passen da schlecht, ein Tisch mit kostenloser Stornierung passt gut.',
      action: 'Schlag für diese Woche etwas vor, das ohne Kosten ausfallen kann, und sag das gleich dazu: „Bis zum Nachmittag können wir absagen.“',
    },
    en: {
      title: 'Plans you can cancel the same day',
      body: 'The estimated start covers several days, and nobody knows in advance how the first one will feel. That’s a bad match for expensive concert tickets and a good one for a table with free cancellation.',
      action: 'Suggest something for this week that can be called off at no cost, and say so right away: “We can cancel until the afternoon.”',
    },
  },
  {
    ...beforePeriod,
    number: 38,
    offers: ['conversation'],
    source: 'pms',
    de: {
      title: 'PMS sitzt auch im Körper',
      body: 'Zu PMS können spannende Brüste, Kopf- und Rückenschmerzen, Wassereinlagerungen und schlechter Schlaf gehören. Von außen ist davon nichts zu sehen.',
      action: 'Wenn du nachfragst, frag nach dem Körper. „Tut dir etwas weh?“ kommt anders an als „Was ist denn los mit dir?“.',
    },
    en: {
      title: 'PMS is in the body too',
      body: 'PMS can include tender breasts, headaches, back pain, water retention and bad sleep. None of that shows from the outside.',
      action: 'If you ask, ask about the body. “Does anything hurt?” lands differently than “What’s wrong with you?”',
    },
  },
  {
    ...beforePeriod,
    number: 39,
    source: 'pms',
    de: {
      title: 'Wenn jeden Monat Tage ausfallen',
      body: 'Bei etwa 3 bis 8 Prozent der Frauen beeinträchtigen Beschwerden vor der Periode, besonders seelische Beschwerden, den Alltag stark. Das kann PMDS sein und lässt sich behandeln. Ein Tagebuch über zwei bis drei Zyklen kann bei der ärztlichen Abklärung helfen.',
      action: 'Wenn das nach euch klingt, biete etwas Bestimmtes an: den Termin auszumachen oder mitzukommen.',
    },
    en: {
      title: 'When days are lost every month',
      body: 'For around 3 to 8 percent of women, symptoms before a period, especially emotional symptoms, seriously disrupt daily life. This may be PMDD, which can be treated. A diary over two or three cycles can help a clinician assess it.',
      action: 'If that sounds familiar, offer something specific: making the appointment or coming along.',
    },
  },
  {
    ...beforePeriod,
    number: 69,
    source: 'pms',
    de: {
      title: '„Vor der Periode“ kann zwei Wochen heißen',
      body: 'PMS beginnt ein paar Tage bis zwei Wochen vor der Blutung und ist spätestens mit ihrem Ende vorbei.',
      action: 'Wenn etwas Anstrengendes ansteht, frag, wann es gut passt. Nicht aus dem Zyklus auf die Belastbarkeit schließen.',
    },
    en: {
      title: '“Before the period” can mean two weeks',
      body: 'PMS starts a few days to two weeks before bleeding begins, and it’s over by the end of the period at the latest.',
      action: 'If something demanding is coming up, ask when it would suit them. Do not assume what they can manage from their cycle.',
    },
  },
  {
    ...beforePeriod,
    number: 70,
    offers: ['household'],
    source: 'pmsSelfCare',
    de: {
      title: 'Die Nächte davor',
      body: 'Schlecht zu schlafen gehört zu den häufigen Beschwerden in den Tagen vor der Periode.',
      action: 'Übernimm morgen alles, was vor acht Uhr erledigt sein muss, und sag es heute Abend schon. Dann lässt sich der Wecker später stellen.',
    },
    en: {
      title: 'The nights before',
      body: 'Trouble sleeping is one of the common complaints in the days before a period.',
      action: 'Take over everything that has to be done before eight tomorrow, and say so tonight. Then the alarm can be set later.',
    },
  },
  {
    ...beforePeriod,
    number: 71,
    source: 'pmsSelfCare',
    de: {
      title: 'Letzten Monat schlimm, diesen Monat nichts',
      body: 'Beschwerden vor der Periode können von Monat zu Monat verschieden ausfallen. Im Kalender steht nur, wann die Blutung wahrscheinlich beginnt.',
      action: 'Behandle heute wie jeden anderen Tag, bis du etwas anderes hörst. Auf Verdacht geschont zu werden nervt.',
    },
    en: {
      title: 'Bad last month, nothing this month',
      body: 'Symptoms before a period can differ from month to month. The calendar only shows when bleeding will probably start.',
      action: 'Treat today like any other day until you hear otherwise. Being handled with care just in case gets annoying.',
    },
  },
  {
    ...beforePeriod,
    number: 81,
    offers: ['conversation'],
    source: 'pms',
    de: {
      title: 'Eine Frage, die du dir sparen kannst',
      body: '„Kriegst du deine Tage?“ Manche erzählen gar nicht erst von PMS, weil sonst jeder Ärger darauf geschoben und nicht mehr ernst genommen wird.',
      action: 'Wenn dir der Satz auf der Zunge liegt, frag lieber: „Was ist passiert?“ Und hör dir die Antwort bis zum Ende an.',
    },
    en: {
      title: 'A question you can skip',
      body: '“Are you about to get your period?” Some people never mention PMS in the first place, because then every annoyance gets blamed on it and isn’t taken seriously.',
      action: 'If it’s on the tip of your tongue, ask “What happened?” instead. And listen to the whole answer.',
    },
  },
  {
    ...beforePeriod,
    number: 82,
    offers: ['conversation'],
    source: 'pmsTherapy',
    de: {
      title: 'Eine Frage für die Woche danach',
      body: 'Eine kleine Studie verglich Einzel- und Paartherapie bei prämenstruellen Beschwerden. Von 83 Teilnehmerinnen beendeten 63 die Nachbefragung. Beide Therapieformen zeigten Verbesserungen gegenüber der Warteliste; die Paartherapie zeigte bessere aktive Bewältigung. Das ist kein Versprechen für den Einzelfall.',
      action: 'Wenn ein Gespräch gewünscht ist: „Was hätte dir geholfen?“ Lasst die Person entscheiden, ob sie darüber reden möchte.',
    },
    en: {
      title: 'A question for the week after',
      body: 'A small study compared individual and couples therapy for premenstrual complaints. Of 83 participants, 63 completed follow-up. Both therapy groups improved compared with the wait list; the couples group reported better active coping. That does not predict an individual outcome.',
      action: 'If a conversation is wanted: “What would have helped?” Let the other person decide whether to talk.',
    },
  },
  {
    ...beforePeriod,
    number: 83,
    offers: ['snacks'],
    source: 'pmsSelfCare',
    de: {
      title: 'Kleine Portionen, dafür öfter',
      body: 'Bei PMS kann es angenehmer sein, alle zwei bis drei Stunden eine kleine Portion zu essen als dreimal am Tag eine große.',
      action: 'Frag, ob etwas zu essen angenehm wäre. Biete zum Beispiel Obst oder belegte Brote an, ohne einen Essensrhythmus vorzugeben.',
    },
    en: {
      title: 'Small portions, more often',
      body: 'With PMS, a small portion every two to three hours can feel better than three big meals a day.',
      action: 'Ask whether something to eat would be welcome. Offer fruit or sandwiches without prescribing an eating schedule.',
    },
  },
  {
    ...beforePeriod,
    number: 84,
    offers: ['conversation'],
    source: 'mood',
    de: {
      title: 'Nur 15 Prozent der Studien',
      body: 'Eine Auswertung von 47 Studien prüfte, ob schlechte Stimmung nur in den Tagen vor der Periode auftritt. Dafür fanden sich in 15 Prozent der Studien Belege.',
      action: 'Wenn die Stimmung heute schlecht ist, frag nach dem Grund und lass den Kalender aus dem Spiel.',
    },
    en: {
      title: 'Only 15 percent of the studies',
      body: 'Researchers reviewed 47 studies on mood across the cycle. Only 15 percent found low mood that was limited to the days before the period.',
      action: 'If the mood is bad today, ask for the reason and leave the calendar out of it.',
    },
  },
  {
    ...beforePeriod,
    number: 85,
    de: {
      title: 'Ein Päckchen für unterwegs',
      body: 'Der geschätzte Beginn ist ein Zeitraum von mehreren Tagen. Irgendwann fängt es in der Bahn oder im Kino an.',
      action: 'Leg zwei Binden, Taschentücher und einen kleinen Beutel in deinen Rucksack oder ins Handschuhfach und lass sie dort. Erwähne einmal, dass sie da sind.',
    },
    en: {
      title: 'A small kit for on the go',
      body: 'The estimated start is a range of several days. Sooner or later it begins on a train or at the movies.',
      action: 'Put two pads, tissues and a small bag in your backpack or the glove compartment and leave them there. Mention once that you have them.',
    },
  },
];
