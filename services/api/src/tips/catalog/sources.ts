export interface TipSource {
  title: string;
  url: string;
}

interface LocalizedSource {
  de: TipSource;
  en: TipSource;
}

/** Page or study that exists in English only. German readers are told before they tap. */
const english = (title: string, url: string): LocalizedSource => ({
  de: { title: `${title} (englisch)`, url },
  en: { title, url },
});

/**
 * Public pages and studies behind the facts in the tips. The links are fixed
 * and never carry account or health data. `docs/TIP_QUALITY.md` lists which
 * statement each of them supports and how it was read.
 */
export const TIP_SOURCES = {
  // Health information
  periodPain: {
    de: {
      title: 'gesundheitsinformation.de: Regelschmerzen',
      url: 'https://www.gesundheitsinformation.de/regelschmerzen.html',
    },
    en: {
      title: 'informedhealth.org: Period pain',
      url: 'https://www.informedhealth.org/period-pain.html',
    },
  },
  heavyPeriods: {
    de: {
      title: 'gesundheitsinformation.de: Starke Periode',
      url: 'https://www.gesundheitsinformation.de/starke-periode.html',
    },
    en: {
      title: 'informedhealth.org: Heavy periods',
      url: 'https://www.informedhealth.org/heavy-periods.html',
    },
  },
  cycle: {
    de: {
      title: 'gesundheitsinformation.de: Wie funktioniert der weibliche Zyklus?',
      url: 'https://www.gesundheitsinformation.de/wie-funktioniert-der-weibliche-zyklus.html',
    },
    en: {
      title: 'informedhealth.org: How does the menstrual cycle work?',
      url: 'https://www.informedhealth.org/in-brief-copy_2449.html',
    },
  },
  pms: {
    de: {
      title: 'gesundheitsinformation.de: Prämenstruelles Syndrom',
      url: 'https://www.gesundheitsinformation.de/praemenstruelles-syndrom-pms.html',
    },
    en: {
      title: 'informedhealth.org: Premenstrual syndrome',
      url: 'https://www.informedhealth.org/premenstrual-syndrome.html',
    },
  },
  endometriosisPartner: {
    de: {
      title: 'gesundheitsinformation.de: Meine Partnerin hat Endometriose',
      url: 'https://www.gesundheitsinformation.de/meine-partnerin-hat-endometriose-was-bedeutet-das-fuer-mich.html',
    },
    en: {
      title: 'informedhealth.org: My partner has endometriosis',
      url: 'https://www.informedhealth.org/my-partner-has-endometriosis-what-does-that-mean-for-me.html',
    },
  },
  backPain: {
    de: {
      title: 'gesundheitsinformation.de: Rücken- und Kreuzschmerzen',
      url: 'https://www.gesundheitsinformation.de/ruecken-und-kreuzschmerzen.html',
    },
    en: {
      title: 'informedhealth.org: Low back pain',
      url: 'https://www.informedhealth.org/low-back-pain.html',
    },
  },
  periodPainSelfCare: english('NHS: Period pain', 'https://www.nhs.uk/symptoms/period-pain/'),
  cycleDays: english(
    'NHS: Fertility in the menstrual cycle',
    'https://www.nhs.uk/conditions/periods/fertility-in-the-menstrual-cycle/',
  ),
  pmsSelfCare: english('NHS: PMS', 'https://www.nhs.uk/conditions/pre-menstrual-syndrome/'),
  headache: english('NHS: Headaches', 'https://www.nhs.uk/symptoms/headaches/'),
  nausea: english('NHS: Feeling sick', 'https://www.nhs.uk/symptoms/feeling-sick-nausea/'),
  ovulationPain: english('NHS: Ovulation pain', 'https://www.nhs.uk/symptoms/ovulation-pain/'),
  ovulationTiming: {
    de: {
      title: 'familienplanung.de: Der Eisprung und die fruchtbaren Tage',
      url: 'https://www.familienplanung.de/verhuetung/verhuetungsthemen/natuerliche-verhuetung-der-eisprung-und-die-fruchtbaren-tage/',
    },
    en: {
      title: 'NHS: Missed or late periods',
      url: 'https://www.nhs.uk/symptoms/missed-or-late-periods/',
    },
  },
  fertileDays: {
    de: {
      title: 'familienplanung.de: Der Eisprung und die fruchtbaren Tage',
      url: 'https://www.familienplanung.de/verhuetung/verhuetungsthemen/natuerliche-verhuetung-der-eisprung-und-die-fruchtbaren-tage/',
    },
    en: {
      title: 'Wilcox et al. 2000, BMJ',
      url: 'https://pubmed.ncbi.nlm.nih.gov/11082086/',
    },
  },
  iron: {
    de: {
      title: 'gesundheit.gv.at: Eisen',
      url: 'https://www.gesundheit.gv.at/leben/ernaehrung/vitamine-mineralstoffe/spurenelemente/eisen.html',
    },
    en: {
      title: 'NHS: Iron',
      url: 'https://www.nhs.uk/conditions/vitamins-and-minerals/iron/',
    },
  },

  // Everyday life
  bloodStains: {
    de: {
      title: 'Verbraucherzentrale Hamburg: Wie geht der Fleck raus?',
      url: 'https://www.vzhh.de/themen/umwelt-nachhaltigkeit/wasch-reinigungsmittel/wie-geht-der-fleck-raus',
    },
    en: {
      title: 'Iowa State University Extension: Laundry stain removal',
      url: 'https://blogs.extension.iastate.edu/answerline/?p=1944',
    },
  },
  toiletWaste: {
    de: {
      title: 'Verbraucherzentrale: Was nicht in die Toilette gehört',
      url: 'https://www.verbraucherzentrale.de/wissen/umwelt-haushalt/abfall/abfaelle-nicht-in-toilette-und-waschbecken-entsorgen-25920',
    },
    en: {
      title: 'Consumer Council for Water: Look after your loo',
      url: 'https://www.ccw.org.uk/news/look-after-your-loo-on-world-toilet-day/',
    },
  },
  hotWaterBottle: {
    de: {
      title: 'aponet.de: Fehler bei der Wärmflasche',
      url: 'https://www.aponet.de/artikel/waermflasche-diese-5-fehler-koennen-zu-schweren-verbrennungen-fuehren-34267',
    },
    en: {
      title: 'Children’s Burns Trust: Hot water bottles',
      url: 'https://cbtrust.org.uk/get-informed/causes-of-burns-and-preventions/hot-water-bottles/',
    },
  },

  // Studies on the cycle
  cycleLength: english('Bull et al. 2019, npj Digital Medicine', 'https://pubmed.ncbi.nlm.nih.gov/31482137/'),
  fertileWindow: english('Wilcox et al. 2000, BMJ', 'https://pubmed.ncbi.nlm.nih.gov/11082086/'),
  bodyTemperature: english('Baker et al. 2020, Temperature', 'https://pmc.ncbi.nlm.nih.gov/articles/PMC7575238/'),
  exercise: english('Armour et al. 2019, Cochrane', 'https://pubmed.ncbi.nlm.nih.gov/31538328/'),
  heat: english('Akin et al. 2001, Obstetrics & Gynecology', 'https://pubmed.ncbi.nlm.nih.gov/11239634/'),
  bowel: english('Bernstein et al. 2014, BMC Women’s Health', 'https://pmc.ncbi.nlm.nih.gov/articles/PMC3901893/'),
  sickLeave: english('Schoep et al. 2019, BMJ Open', 'https://pmc.ncbi.nlm.nih.gov/articles/PMC6597634/'),
  migraine: english('MacGregor & Hackshaw 2004, Neurology', 'https://doi.org/10.1212/01.WNL.0000133134.68143.2E'),
  mood: english('Romans et al. 2012, Gender Medicine', 'https://pubmed.ncbi.nlm.nih.gov/23036262/'),
  thinking: english('Jang et al. 2025, PLOS ONE', 'https://pmc.ncbi.nlm.nih.gov/articles/PMC11913300/'),
  pmsTherapy: english('Ussher & Perz 2017, PLOS ONE', 'https://pmc.ncbi.nlm.nih.gov/articles/PMC5395168/'),

  // Studies on couples and everyday kindness
  handHolding: english('Goldstein et al. 2018, PNAS', 'https://pmc.ncbi.nlm.nih.gov/articles/PMC5856497/'),
  followUpQuestions: english('Huang et al. 2017, Journal of Personality and Social Psychology', 'https://dash.harvard.edu/handle/1/35647952'),
  mentalLoad: english('Daminger 2019, American Sociological Review', 'https://doi.org/10.1177/0003122419859007'),
  fittingSupport: english('Maisel & Gable 2009, Psychological Science', 'https://doi.org/10.1111/j.1467-9280.2009.02388.x'),
  apologies: english('Lewicki et al. 2016, Negotiation and Conflict Management Research', 'https://doi.org/10.1111/ncmr.12073'),
  dishes: english('Carlson et al. 2018, Socius', 'https://doi.org/10.1177/2378023118765867'),
  unnoticedSupport: english('Bolger et al. 2000, Journal of Personality and Social Psychology', 'https://pubmed.ncbi.nlm.nih.gov/11138764/'),
  hugs: english('Murphy et al. 2018, PLOS ONE', 'https://pmc.ncbi.nlm.nih.gov/articles/PMC6169869/'),
  phones: english('Dwyer et al. 2018, Journal of Experimental Social Psychology', 'https://doi.org/10.1016/j.jesp.2017.10.007'),
  sleepAndConflict: english('Gordon & Chen 2014, Social Psychological and Personality Science', 'https://doi.org/10.1177/1948550613488952'),
  gratitude: english('Algoe et al. 2010, Personal Relationships', 'https://doi.org/10.1111/j.1475-6811.2010.01273.x'),
  compliments: english('Zhao & Epley 2021, Journal of Personality and Social Psychology', 'https://doi.org/10.1037/pspa0000277'),
  goodNews: english('Gable et al. 2006, Journal of Personality and Social Psychology', 'https://pubmed.ncbi.nlm.nih.gov/17059309/'),
  kindness: english('Kumar & Epley 2023, Journal of Experimental Psychology: General', 'https://pubmed.ncbi.nlm.nih.gov/35980709/'),
  newActivities: english('Aron et al. 2000, Journal of Personality and Social Psychology', 'https://pubmed.ncbi.nlm.nih.gov/10707334/'),
} as const satisfies Record<string, LocalizedSource>;

export type TipSourceKey = keyof typeof TIP_SOURCES;
