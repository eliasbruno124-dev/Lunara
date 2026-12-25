import { CyclePhase, TipCategory } from '@prisma/client';
import type { BuiltInTip } from './tip.js';

/** From the end of the period until the estimated ovulation. */
const FIRST_HALF_TIPS: readonly BuiltInTip[] = [
  {
    number: 51,
    category: TipCategory.GENERAL,
    phase: CyclePhase.FOLLICULAR_ESTIMATE,
    source: 'cycleLength',
    de: {
      title: 'Warum ein Zyklus mal länger dauert',
      body: 'Die Unterschiede liegen meist in der ersten Hälfte, vor dem Eisprung. In einer Auswertung von 612.613 Zyklen dauerte sie bei den meisten zwischen 10 und 30 Tagen. Die zweite Hälfte schwankt weniger.',
      action: 'Verschiebt sich die Vorhersage, hat Lunara neue Daten verarbeitet. Plane für Wichtiges vor und nach dem Zeitraum zwei Tage Luft ein.',
    },
    en: {
      title: 'Why a cycle sometimes takes longer',
      body: 'Most of the difference lies in the first half, before ovulation. In an analysis of 612,613 cycles it usually lasted between 10 and 30 days. The second half varies less.',
      action: 'When the forecast moves, Lunara has taken in new data. For anything important, leave two spare days before and after the range.',
    },
  },
  {
    number: 53,
    category: TipCategory.GENERAL,
    phase: CyclePhase.FOLLICULAR_ESTIMATE,
    source: 'cycleLength',
    de: {
      title: '28 Tage sind die Ausnahme',
      body: 'Von 612.613 ausgewerteten Zyklen waren 13 Prozent genau 28 Tage lang. Im Durchschnitt waren es gut 29, und auch bei derselben Person schwankt die Länge um einige Tage.',
      action: 'Lies Lunaras Zeitraum als Ganzes. Beginnt die Periode am letzten Tag, ist sie genauso pünktlich wie am ersten.',
    },
    en: {
      title: '28 days is the exception',
      body: 'Of 612,613 cycles analyzed, 13 percent were exactly 28 days long. The average was a little over 29, and the length varies by a few days even for the same person.',
      action: 'Read Lunara’s range as a whole. A period that starts on its last day is just as punctual as one that starts on the first.',
    },
  },
  {
    number: 86,
    category: TipCategory.COMMUNICATION,
    phase: CyclePhase.FOLLICULAR_ESTIMATE,
    offers: ['conversation'],
    de: {
      title: 'Kurz nachbesprechen',
      body: 'Ein paar Tage nach der Periode ist ein guter Zeitpunkt dafür. Die Erinnerung ist noch frisch, und der Druck ist raus.',
      action: '„Was hat dir letzte Woche geholfen, und was kann ich mir sparen?“ Schreib dir die Antwort auf, sonst fragst du nächsten Monat wieder.',
    },
    en: {
      title: 'A quick debrief',
      body: 'A few days after the period is a good time for it. The memory is still fresh and the pressure is off.',
      action: '“What helped last week, and what can I skip?” Write down the answer, or you’ll be asking again next month.',
    },
  },
  {
    number: 87,
    category: TipCategory.GENERAL,
    phase: CyclePhase.FOLLICULAR_ESTIMATE,
    source: 'ovulationTiming',
    de: {
      title: 'Wenn sich der Eisprung verschiebt',
      body: 'Ein Infekt, eine durchwachte Nacht oder großer Stress können den Eisprung um ein paar Tage verschieben. Die nächste Periode kommt dann ebenfalls später.',
      action: 'Waren die letzten Wochen anstrengend, rechne mit einer Vorhersage, die danebenliegt. „Müsste die nicht längst da sein?“ hilft dann niemandem.',
    },
    en: {
      title: 'When the period takes its time',
      body: 'Stress, sudden weight loss or too much exercise can make a period come late. An estimate from past cycles knows nothing about that.',
      action: 'If the last few weeks were rough, expect the forecast to be off. “Shouldn’t it have started by now?” helps nobody then.',
    },
  },
];

/** Only shown when the fertile window itself is shared. */
const FERTILE_WINDOW_TIPS: readonly BuiltInTip[] = [
  {
    number: 57,
    category: TipCategory.GENERAL,
    phase: CyclePhase.OVULATION_ESTIMATE,
    source: 'fertileWindow',
    de: {
      title: 'Was das Fenster nicht weiß',
      body: 'In einer Studie mit 221 Frauen mit Kinderwunsch lag das fruchtbare Fenster nur bei rund 30 Prozent vollständig zwischen Tag 10 und 17. Lunara schätzt es aus früheren Zyklen und bestätigt keinen Eisprung.',
      action: 'Wenn es für euch auf den Tag ankommt, reicht eine Kalenderschätzung nicht aus. Lasst euch in einer Praxis oder Beratungsstelle erklären, was genauer geht.',
    },
    en: {
      title: 'What the window doesn’t know',
      body: 'In a study of 221 women planning pregnancy, the fertile window lay entirely between days 10 and 17 for only about 30 percent. Lunara estimates it from past cycles and does not confirm ovulation.',
      action: 'If the exact day matters to you, a calendar estimate is not enough. A doctor or counseling service can explain more precise methods.',
    },
  },
  {
    number: 58,
    category: TipCategory.COMMUNICATION,
    phase: CyclePhase.OVULATION_ESTIMATE,
    source: 'fertileDays',
    de: {
      title: 'Sechs fruchtbare Tage',
      body: 'Eine Eizelle ist etwa 24 Stunden lang befruchtbar, Spermien überleben bis zu fünf Tage. Zusammen sind das sechs Tage pro Zyklus, deren genaue Lage vorher niemand kennt. Lunara ist keine Verhütungsmethode.',
      action: 'Frag, ob du bei Verhütung oder Familienplanung etwas übernehmen kannst: den Termin, die Kosten oder das Drandenken. Das bleibt sonst leicht an einer Person hängen.',
    },
    en: {
      title: 'Six fertile days',
      body: 'Pregnancy is possible on six days per cycle: the five before ovulation and the day itself. Nobody knows in advance exactly when they fall. Lunara is not a contraceptive method.',
      action: 'Ask whether you can take on part of contraception or family planning: the appointment, the cost or the remembering. Otherwise it easily stays with one person.',
    },
  },
  {
    number: 91,
    category: TipCategory.COMFORT,
    phase: CyclePhase.OVULATION_ESTIMATE,
    offers: ['warmth'],
    source: 'ovulationPain',
    de: {
      title: 'Ziehen auf einer Seite',
      body: 'Rund um den Eisprung kann eine Seite des Unterbauchs kurz ziehen oder stechen. Es gibt auch andere Ursachen für solche Schmerzen. Die Kalenderschätzung allein sagt nicht, welche es ist.',
      action: 'Biete bei leichten, bekannten Beschwerden ein warmes Bad an. Bei starken oder wiederkehrenden Schmerzen oder wenn eine Schwangerschaft möglich ist, dringend ärztliche Hilfe holen.',
    },
    en: {
      title: 'Pain on one side',
      body: 'Twinges or aches on one side of the lower abdomen can happen around ovulation, but there are other causes too. A calendar estimate cannot tell them apart.',
      action: 'Offer a warm bath for mild, familiar discomfort. Seek urgent medical advice if the pain is severe or recurring, or if pregnancy is possible.',
    },
  },
  {
    number: 92,
    category: TipCategory.COMMUNICATION,
    phase: CyclePhase.OVULATION_ESTIMATE,
    de: {
      title: 'Das Fenster sagt nichts über Lust',
      body: 'Es schätzt, an welchen Tagen eine Schwangerschaft möglich wäre. Ob jemand Nähe möchte, lässt sich daran nicht ablesen.',
      action: 'Lass Sätze weg, die mit „Laut App“ anfangen. Wenn dir nach Nähe ist, sag es so wie an jedem anderen Tag.',
    },
    en: {
      title: 'The window says nothing about desire',
      body: 'It estimates the days on which a pregnancy would be possible. It can’t tell whether anyone wants to be close.',
      action: 'Skip any sentence that starts with “According to the app”. If you feel like being close, say it the way you would on any other day.',
    },
  },
];

/** From the estimated ovulation until the next period. */
const SECOND_HALF_TIPS: readonly BuiltInTip[] = [
  {
    number: 55,
    category: TipCategory.GENERAL,
    phase: CyclePhase.LUTEAL_ESTIMATE,
    source: 'cycleLength',
    de: {
      title: 'Die zweite Hälfte ist berechenbarer',
      body: 'Zwischen Eisprung und nächster Periode liegen im Schnitt gut zwölf Tage, bei den meisten zwischen 7 und 17.',
      action: 'Geh deinen Kalender für die nächsten zwei Wochen durch und such die Aufgaben, die du ganz übernehmen oder jetzt schon erledigen kannst.',
    },
    en: {
      title: 'The second half is more predictable',
      body: 'On average there are a little over twelve days between ovulation and the next period, usually between 7 and 17.',
      action: 'Go through your calendar for the next two weeks and look for things you could take on completely or get done now.',
    },
  },
  {
    number: 88,
    category: TipCategory.COMFORT,
    phase: CyclePhase.LUTEAL_ESTIMATE,
    source: 'bodyTemperature',
    de: {
      title: 'Ein halbes Grad wärmer',
      body: 'Nach dem Eisprung liegt die Körpertemperatur 0,3 bis 0,7 Grad höher als davor. Die gewohnte Decke kann dann zu warm sein.',
      action: 'Leg eine dünne Decke ans Fußende und lass nachts das Fenster einen Spalt offen. Wem kalt wird, der nimmt die dicke.',
    },
    en: {
      title: 'Half a degree warmer',
      body: 'After ovulation, body temperature is 0.3 to 0.7 °C (about 0.5 to 1.3 °F) higher than before. The usual blanket can be too warm then.',
      action: 'Put a thin blanket at the foot of the bed and leave the window open a crack at night. Whoever gets cold takes the thick one.',
    },
  },
  {
    number: 89,
    category: TipCategory.PRACTICAL_HELP,
    phase: CyclePhase.LUTEAL_ESTIMATE,
    de: {
      title: 'Ins Handgepäck damit',
      body: 'Auf einer Reise in den nächsten zwei Wochen kann die Periode beginnen. Im aufgegebenen Koffer nützen Binden und Tampons dann wenig.',
      action: 'Pack genug für einen Tag ins Handgepäck, am besten in deines. Sie wiegen fast nichts.',
    },
    en: {
      title: 'Into the carry-on',
      body: 'On a trip in the next two weeks, the period may start. Pads and tampons in the checked suitcase are no help then.',
      action: 'Pack enough for one day in the carry-on, ideally yours. They weigh next to nothing.',
    },
  },
  {
    number: 90,
    category: TipCategory.FOOD_AND_DRINK,
    phase: CyclePhase.LUTEAL_ESTIMATE,
    offers: ['household'],
    de: {
      title: 'Für in zwei Wochen kochen',
      body: 'In ein bis zwei Wochen beginnt voraussichtlich die nächste Periode. Ein fertiges Essen im Gefrierfach spart dann einen Abend am Herd.',
      action: 'Koch heute die doppelte Menge von etwas, das sich einfrieren lässt, und schreib Inhalt und Datum auf die Dose.',
    },
    en: {
      title: 'Cook for two weeks from now',
      body: 'The next period will probably start in a week or two. A finished meal in the freezer saves an evening at the stove then.',
      action: 'Cook a double batch of something that freezes well today, and write the contents and date on the container.',
    },
  },
];

export const CYCLE_TIPS: readonly BuiltInTip[] = [
  ...FIRST_HALF_TIPS,
  ...FERTILE_WINDOW_TIPS,
  ...SECOND_HALF_TIPS,
];
