# Partner tips: standards and sources

Lunara ships 99 tips in German and English. For 1.7.0 all of them were written
again: 48 kept their number and changed their text, 51 are new, and 23 were
retired because they said nothing a reader could use. The texts live in
`services/api/src/tips/catalog/`. How a tip is chosen and what it may know is
described in [PARTNER_TIPS.md](PARTNER_TIPS.md).

## What makes a tip worth showing

A tip has two parts. The first states a fact with a source, or an observation
most people will recognize from their own kitchen. The second names one thing
that can be done today, often with the sentence to say. “Be supportive” fails
this test. “I’m going to the store at five. What should I bring?” passes it.

Before a tip goes in, it has to survive these questions:

- Would someone who has lived with their partner for years learn something, or
  at least be reminded of something they keep putting off?
- Can it be done without asking the tracking person for more work?
- Is it still fine if the other person says no?
- Does it hold for any couple, whoever tracks and whoever reads?
- Is every figure backed by a source that was actually opened?

The German and English versions are written separately and may use different
examples. Where authorities give different figures, use only a clearly identified
reference population or leave the numbers out.

`tip-catalog.spec.ts` catches slips: filler words, appeals without content,
figures without a source, medication names, sentences that explain behavior with
hormones, missing safety notes for heat. It cannot tell whether a tip is good.
That takes a reader.

## What the tips leave out

They do not diagnose anything, recommend no medication and promise no effect.
They say when seeing a doctor makes sense, as general information and never as a
comment on somebody’s entries. They call predictions estimates. They never
explain a mood with the cycle. Lunara does not confirm ovulation and is not a
method of contraception, and the tips on the fertile window say so.

The texts are fixed. There is no text generation while the app runs, and no
health data leaves the server for the sake of a tip. No medical expert panel has
reviewed the catalog.

## Personal wishes come first

Under **Settings → What really helps me** the tracking person can write their
own wishes. These are shown before anything from the catalog, word for word and
without a source. A wish or a liked kind of help is an offer for discussion. It
is not consent to touch, spending or changed plans at any given moment.

## Sources

62 tips rest on a page or a study, which the app links below the text.
The other 37 are observations from everyday life and contain no
figures. The links are fixed, open only after a tap and never contain anything
about the people using the app.

Reviewed in December 2026. The health pages were read in full. Of the studies,
those linked to PubMed Central were read in full text. The others were read as
abstracts or as summaries by the journal, a university or a professional
society: Akin through American Family Physician, MacGregor through the American
Academy of Neurology, Romans through the Canadian Institutes of Health Research,
Carlson through the Council on Contemporary Families, Gable through the APA,
Gordon through the Society for Personality and Social Psychology. Anyone who
finds a statement that goes further than its source is welcome to correct it.

The December 25 independent review checked each sourced entry against the
available official page or study abstract, corrected overstatements, and
classified everyday entries separately. A study abstract is not a
clinical guideline. No medical professional has reviewed the entire catalog.

### Health and household

| Source | Origin | Supports | Tips |
|---|---|---|---|
| [gesundheitsinformation.de: Regelschmerzen](https://www.gesundheitsinformation.de/regelschmerzen.html)<br>[informedhealth.org: Period pain](https://www.informedhealth.org/period-pain.html) | IQWiG, version of March 22, 2023 | Prostaglandins make the uterus contract. Nausea, diarrhea and headache can come with it. About 1 in 10 women cannot manage everyday life for one to three days a month. Possible causes such as endometriosis can be treated, and pain that gets worse is a reason to see a doctor. Heat patches and belts can help. | 33, 35, 93 |
| [gesundheitsinformation.de: Starke Periode](https://www.gesundheitsinformation.de/starke-periode.html)<br>[informedhealth.org: Heavy periods](https://www.informedhealth.org/heavy-periods.html) | IQWiG, version of December 4, 2024 | About 60 ml of blood is lost per period. Regularly more than 80 ml counts as heavy. A regular pad or tampon may fill after about four hours on average; flow and product vary. Changing it every one to two hours is a sign of heavy bleeding, which can lead to iron deficiency, shows up in a blood test and can be treated. | 34, 62, 67 |
| [gesundheitsinformation.de: Wie funktioniert der weibliche Zyklus?](https://www.gesundheitsinformation.de/wie-funktioniert-der-weibliche-zyklus.html)<br>[informedhealth.org: How does the menstrual cycle work?](https://www.informedhealth.org/how-does-the-menstrual-cycle-work_2907.html) | IQWiG | A period lasts three to seven days for most people. Duration varies between people and cycles. | 68 |
| [gesundheitsinformation.de: Prämenstruelles Syndrom](https://www.gesundheitsinformation.de/praemenstruelles-syndrom-pms.html)<br>[informedhealth.org: Premenstrual syndrome](https://www.informedhealth.org/premenstrual-syndrome.html) | IQWiG, version of April 6, 2022 | PMS starts a few days to two weeks before the bleeding and ends with it at the latest. It includes physical complaints. Around 3 to 8 percent have symptoms that severely affect daily life, particularly psychological symptoms; a clinician can assess PMDD, with a diary over two to three cycles. Some people do not talk about it because they expect not to be taken seriously. | 38, 39, 69, 81 |
| [gesundheitsinformation.de: Meine Partnerin hat Endometriose](https://www.gesundheitsinformation.de/meine-partnerin-hat-endometriose-was-bedeutet-das-fuer-mich.html)<br>[informedhealth.org: My partner has endometriosis](https://www.informedhealth.org/my-partner-has-endometriosis-what-does-that-mean-for-me.html) | IQWiG | Up to 10 percent of women have endometriosis, often undiagnosed for years. Advice for partners: help more in the household when symptoms are worse, and say what you need yourself. | 79 |
| [gesundheitsinformation.de: Rücken- und Kreuzschmerzen](https://www.gesundheitsinformation.de/ruecken-und-kreuzschmerzen.html)<br>[informedhealth.org: Low back pain](https://www.informedhealth.org/low-back-pain.html) | IQWiG, version of August 20, 2025 | Staying active helps more than resting. Heavy lifting is best avoided during severe acute pain. Heat feels good to some people. | 65, 98 |
| [NHS: Period pain](https://www.nhs.uk/symptoms/period-pain/) | NHS, version of March 18, 2026 | The pain can spread to the back and thighs. A warm bath or shower, massage of the belly and back, gentle exercise and less alcohol may help. | 74, 95, 96 |
| [NHS: Fertility in the menstrual cycle](https://www.nhs.uk/conditions/periods/fertility-in-the-menstrual-cycle/) | NHS | The first day of the period is day 1 of the cycle. | 66 |
| [NHS: PMS](https://www.nhs.uk/conditions/pre-menstrual-syndrome/) | NHS, version of June 18, 2024 | Symptoms can differ from month to month and include trouble sleeping, tender breasts, spots and food cravings. Smaller meals every two to three hours can help. | 70, 71, 83, 101, 102, 103 |
| [NHS: Headaches](https://www.nhs.uk/symptoms/headaches/) | NHS | With a headache, do not skip meals and drink enough; recurrent or worsening headaches warrant assessment. | 97 |
| [NHS: Feeling sick](https://www.nhs.uk/symptoms/feeling-sick-nausea/) | NHS | Fresh air, small meals, regular sips of a cold drink, ginger or peppermint tea may help. Avoid strong smells and greasy food; persistent or recurring nausea warrants assessment. | 63, 100 |
| [NHS: Ovulation pain](https://www.nhs.uk/symptoms/ovulation-pain/) | NHS, version of July 17, 2026 | One-sided discomfort can occur around ovulation, but other causes are possible. Mild familiar symptoms may respond to warmth. Severe or recurring pain, or pain when pregnancy is possible, requires urgent medical advice. | 91 |
| [familienplanung.de: Der Schwangerschaftstest](https://www.familienplanung.de/verhuetung/verhuetungspannen/schwangerschaftstest/)<br>[NHS: Missed or late periods](https://www.nhs.uk/symptoms/missed-or-late-periods/) | Federal Institute of Public Health (BIÖG) in German; NHS, version of June 12, 2026, in English | German: a late or missed period can have several causes, including pregnancy, stress, sleep loss and illness; test and seek medical guidance if uncertainty remains. English: pregnancy, stress, sudden weight loss and excessive exercise are possible causes. | 87 |
| [familienplanung.de: Der Eisprung und die fruchtbaren Tage](https://www.familienplanung.de/verhuetung/verhuetungsthemen/natuerliche-verhuetung-der-eisprung-und-die-fruchtbaren-tage/)<br>[Wilcox et al. 2000, BMJ](https://pubmed.ncbi.nlm.nih.gov/11082086/) | Federal Institute of Public Health (BIÖG) in German; Wilcox et al. in English | A fertile window is around six days; calendar calculations or apps cannot reliably predict its dates and are not a contraceptive method. | 58 |
| [gesundheit.gv.at: Eisen](https://www.gesundheit.gv.at/leben/ernaehrung/vitamine-mineralstoffe/spurenelemente/eisen.html)<br>[NHS: Iron](https://www.nhs.uk/conditions/vitamins-and-minerals/iron/) | Austrian health portal in German; NHS in English | Iron needs vary with age, bleeding and life stage. Heavy bleeding can increase deficiency risk. Both sources list plant foods providing iron; the Austrian page also supports combining them with vitamin C. The tip does not give a single intake target. | 78 |
| [Verbraucherzentrale Hamburg: Wie geht der Fleck raus?](https://www.vzhh.de/themen/umwelt-nachhaltigkeit/wasch-reinigungsmittel/wie-geht-der-fleck-raus)<br>[Iowa State University Extension: Laundry stain removal](https://blogs.extension.iastate.edu/answerline/2024/05/14/dealing-with-sport-stains/) | Consumer advice center Hamburg in German; Iowa State University Extension in English | Protein coagulates in hot water and sets the stain. Treat it with cold water and soap first. | 72 |
| [Verbraucherzentrale: Was nicht in die Toilette gehört](https://www.verbraucherzentrale.de/wissen/umwelt-haushalt/abfall/abfaelle-nicht-in-toilette-und-waschbecken-entsorgen-25920)<br>[Consumer Council for Water: Look after your loo](https://www.ccw.org.uk/news/look-after-your-loo-on-world-toilet-day/) | Consumer advice centers in German; Consumer Council for Water in English | Pads, tampons and wipes block pipes and pumps. | 73 |
| [aponet.de: Fehler bei der Wärmflasche](https://www.aponet.de/artikel/waermflasche-diese-5-fehler-koennen-zu-schweren-verbrennungen-fuehren-34267)<br>[Children’s Burns Trust: Hot water bottles](https://cbtrust.org.uk/get-informed/causes-of-burns-and-preventions/hot-water-bottles/) | aponet.de, the portal of German pharmacists, in German; Children’s Burns Trust in English | German: 60 to 70 °C, at most two thirds full, wrapped in cloth, replaced after two to three years. English: let the kettle cool for five minutes, at most two thirds full, replaced after two years. The date symbol is explained by the Children’s Burns Trust. | 11 |

IQWiG is the German Institute for Quality and Efficiency in Health Care. It
publishes gesundheitsinformation.de and the English edition informedhealth.org.

### Studies about the cycle

| Source | Basis | Supports | Tips |
|---|---|---|---|
| [Bull et al. 2019, npj Digital Medicine](https://pubmed.ncbi.nlm.nih.gov/31482137/) | 612,613 cycles recorded with an app | The commercial fertility app cohort contained 612,613 cycles with estimated ovulation. Mean cycle length was 29.3 days; the follicular phase varied more than the luteal phase, whose mean was 12.4 days. The paper was funded by the app company. | 51, 53, 55 |
| [Wilcox et al. 2000, BMJ](https://pubmed.ncbi.nlm.nih.gov/11082086/) | 221 women planning a pregnancy, 696 cycles | The fertile window has six days. It lay entirely between days 10 and 17 for only about 30 percent of the women. | 57 |
| [Baker et al. 2020, Temperature](https://pmc.ncbi.nlm.nih.gov/articles/PMC7575238/) | Review | Body temperature is 0.3 to 0.7 °C higher after ovulation. | 88 |
| [Armour et al. 2019, Cochrane](https://pubmed.ncbi.nlm.nih.gov/31538328/) | Cochrane review, 12 trials, 854 participants; 10 trials with 754 in the meta-analysis | Regular exercise throughout the month may reduce period pain. The authors rate certainty as low; this does not establish a single walk as treatment. | 77 |
| [Akin et al. 2001, Obstetrics & Gynecology](https://pubmed.ncbi.nlm.nih.gov/11239634/) | Randomized trial, 81 completed | A heated patch reduced pain more than an unheated patch with placebo, as described in the linked abstract. The tip no longer repeats percentages not reported in that abstract. | 60 |
| [Bernstein et al. 2014, BMC Women’s Health](https://pmc.ncbi.nlm.nih.gov/articles/PMC3901893/) | Survey of 156 women | Diarrhea during the period in 28 percent, before it in 24 percent. | 75 |
| [Schoep et al. 2019, BMJ Open](https://pmc.ncbi.nlm.nih.gov/articles/PMC6597634/) | Survey of 32,748 women in the Netherlands | 4,514 had called in sick because of their period. 20.1 percent of them had told their employer or school the reason. | 76 |
| [MacGregor & Hackshaw 2004, Neurology](https://pubmed.ncbi.nlm.nih.gov/15277635/) | Diaries of 155 women | In migraine diaries, attacks were more likely around the start of menstruation. Light and sound sensitivity are common migraine symptoms; see [gesund.bund.de](https://gesund.bund.de/migraene). | 61 |
| [Romans et al. 2012, Gender Medicine](https://pubmed.ncbi.nlm.nih.gov/23036262/) | Review of 47 studies | 15 percent of the studies found low mood that was limited to the premenstrual phase. | 84 |
| [Jang et al. 2025, PLOS ONE](https://pmc.ncbi.nlm.nih.gov/articles/PMC11913300/) | Meta-analysis of 102 articles, 3,943 people | No robust change in cognitive performance over the cycle. | 121 |
| [Ussher & Perz 2017, PLOS ONE](https://pmc.ncbi.nlm.nih.gov/articles/PMC5395168/) | Randomized trial, 83 women with moderate to severe PMS | Of 83 randomized participants, 63 completed post-intervention measures. Both therapy groups improved compared with the wait list; couple therapy reported better active coping. | 82 |
| [Goldstein et al. 2018, PNAS](https://pmc.ncbi.nlm.nih.gov/articles/PMC5856497/) | Experiment with 22 couples | Less experimentally induced arm pain during handholding; not a study of menstrual pain. | 94 |

### Studies about couples and conversations

| Source | Basis | Supports | Tips |
|---|---|---|---|
| [Huang et al. 2017, Journal of Personality and Social Psychology](https://dash.harvard.edu/handle/1/35647952) | Chats with more than 600 participants, speed dating | People who ask more questions are liked more, above all because of follow-up questions. | 2 |
| [Daminger 2019, American Sociological Review](https://doi.org/10.1177/0003122419859007) | Interviews with 35 couples | Women did more of the thinking behind the housework, above all noticing and monitoring. Decisions were shared about equally. | 4 |
| [Maisel & Gable 2009, Psychological Science](https://doi.org/10.1111/j.1467-9280.2009.02388.x) | 67 couples | Support is experienced as helpful when it responds to what the other person needs. | 26 |
| [Lewicki et al. 2016, Negotiation and Conflict Management Research](https://doi.org/10.1111/ncmr.12073) | Two experiments | Apology components differed in their ratings; the revised tip avoids repeating details not confirmed in the accessible abstract. | 27 |
| [Carlson et al. 2018, Socius](https://doi.org/10.1177/2378023118765867) | US parents with low to moderate income, surveys from 1992 and 2006 | Sharing the dishes was associated with greater satisfaction and less conflict among the surveyed women; not causation. | 6 |
| [Bolger et al. 2000, Journal of Personality and Social Psychology](https://pubmed.ncbi.nlm.nih.gov/11138764/) | Diary study with couples | Unnoticed support was associated with adjusting to a specific major stressor; this does not justify unwanted or secret interventions. | 109 |
| [Murphy et al. 2018, PLOS ONE](https://pmc.ncbi.nlm.nih.gov/articles/PMC6169869/) | 404 adults, interviewed on 14 evenings | On days with a conflict, people who had also been hugged felt less bad. The study shows an association. | 48 |
| [Dwyer et al. 2018, Journal of Experimental Social Psychology](https://doi.org/10.1016/j.jesp.2017.10.007) | More than 300 people in a restaurant | With the phone on the table people enjoyed the meal less and were more easily bored. | 18 |
| [Gordon & Chen 2014, Social Psychological and Personality Science](https://doi.org/10.1177/1948550613488952) | Diaries and a laboratory conversation | More conflict after bad nights. Couples settled it most easily when both had slept well. | 105 |
| [Algoe et al. 2010, Personal Relationships](https://doi.org/10.1111/j.1475-6811.2010.01273.x) | Diary study with couples | Gratitude on one day went along with more satisfaction on both sides the next day. | 111 |
| [Zhao & Epley 2021, Journal of Personality and Social Psychology](https://doi.org/10.1037/pspa0000277) | Nine experiments | People underestimate how much a compliment pleases and overestimate how awkward it is. | 112 |
| [Gable et al. 2006, Journal of Personality and Social Psychology](https://pubmed.ncbi.nlm.nih.gov/17059309/) | 79 couples, asked again after eight weeks | An enthusiastic reaction to good news predicted a happier relationship better than the reaction to bad news. | 113 |
| [Kumar & Epley 2023, Journal of Experimental Psychology: General](https://pubmed.ncbi.nlm.nih.gov/35980709/) | Series of experiments | People who gave something away underestimated how much it meant to the other person. | 117 |
| [Aron et al. 2000, Journal of Personality and Social Psychology](https://pubmed.ncbi.nlm.nih.gov/10707334/) | Surveys and experiments with couples | After a new and arousing task couples rated their relationship higher than after a mundane one. | 41 |

Most of these studies are small or come from a single country, and many show
associations. The tips therefore report what was observed and leave the
conclusion to the reader.
