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
      body: 'In einer Auswertung von 612.613 Zyklen mit geschätztem Eisprung aus einer kommerziellen Fruchtbarkeits-App variierte vor allem die erste Zyklushälfte. Die zweite Hälfte war weniger variabel.',
      action: 'Lunaras Vorhersage ist eine Schätzung, kein fester Termin.',
    },
    en: {
      title: 'Why a cycle sometimes takes longer',
      body: 'In an analysis of 612,613 cycles with estimated ovulation from a commercial fertility app, most variation was in the first part of the cycle. The second part varied less.',
      action: 'Lunara’s forecast is an estimate, not a fixed date.',
    },
  },
  {
    number: 53,
    category: TipCategory.GENERAL,
    phase: CyclePhase.FOLLICULAR_ESTIMATE,
    source: 'cycleLength',
    de: {
      title: 'Ein Zyklus muss keine 28 Tage haben',
      body: 'In einer Auswertung von 612.613 Zyklen mit geschätztem Eisprung aus einer kommerziellen Fruchtbarkeits-App war der Durchschnitt 29,3 Tage. Die Zykluslänge schwankte auch bei derselben Person.',
      action: 'Lunaras Zeitraum ist eine Schätzung, keine Frist.',
    },
    en: {
      title: 'A cycle need not be 28 days',
      body: 'In an analysis of 612,613 cycles with estimated ovulation from a commercial fertility app, the mean was 29.3 days. Cycle length varied within individuals too.',
      action: 'Lunara’s range is an estimate, not a deadline.',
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
      title: 'Wenn die Periode später kommt',
      body: 'Stress, wenig Schlaf oder Krankheit können eine Periode verschieben. Auch eine Schwangerschaft ist eine mögliche Ursache. Der Kalender kann die Ursache nicht feststellen.',
      action: 'Bei einer unerwartet ausbleibenden Periode kann ein Schwangerschaftstest sinnvoll sein, falls eine Schwangerschaft möglich ist. Bleibt die Blutung aus, kann eine Praxis beraten.',
    },
    en: {
      title: 'When the period takes its time',
      body: 'Stress, sudden weight loss or too much exercise can make a period late. Pregnancy is also a possible cause. A calendar estimate cannot identify the cause.',
      action: 'If pregnancy is possible, an unexpectedly missed period may warrant a pregnancy test. If periods remain absent or become irregular, seek medical advice.',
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
      body: 'Rund um den Eisprung liegt ein fruchtbarer Zeitraum von mehreren Tagen. Wann er eintritt, lässt sich im Voraus nicht sicher aus einem Kalender bestimmen. Lunara ist keine Verhütungsmethode.',
      action: 'Frag, ob du bei Verhütung oder Familienplanung etwas übernehmen kannst: den Termin, die Kosten oder das Drandenken. Das bleibt sonst leicht an einer Person hängen.',
    },
    en: {
      title: 'Six fertile days',
      body: 'The fertile window is usually about six days around ovulation. Its dates cannot be reliably determined in advance from a calendar. Lunara is not a contraceptive method.',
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
      title: 'Die zweite Zyklushälfte schwankt weniger',
      body: 'In einer Auswertung von Zyklen einer kommerziellen Fruchtbarkeits-App lagen im Schnitt gut zwölf Tage zwischen geschätztem Eisprung und nächster Periode. Auch das ist individuell verschieden.',
      action: 'Geh deinen Kalender für die nächsten zwei Wochen durch und such die Aufgaben, die du ganz übernehmen oder jetzt schon erledigen kannst.',
    },
    en: {
      title: 'The second part of the cycle varies less',
      body: 'In an analysis of cycles from a commercial fertility app, the average from estimated ovulation to the next period was just over twelve days. That interval varies between individuals too.',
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
      body: 'Nach einem Eisprung kann die Körperkerntemperatur gegenüber der Zeit davor etwas erhöht sein. Gemessen wurde das vor allem im Ruhezustand. Ob eine Decke angenehm ist, entscheidet die Person selbst.',
      action: 'Frag, ob eine dünnere oder dickere Decke gewünscht ist. Lass die Raumtemperatur gemeinsam entscheiden.',
    },
    en: {
      title: 'Half a degree warmer',
      body: 'After ovulation, core body temperature can be slightly higher than before, particularly when measured at rest. Whether a blanket feels comfortable is personal.',
      action: 'Ask whether a lighter or heavier blanket would be welcome. Agree on the room temperature together.',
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
