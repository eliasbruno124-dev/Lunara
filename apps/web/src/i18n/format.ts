import { daysBetween, parseIsoDate } from '../date';
import type { Language } from '../types';

const LOCALES: Record<Language, string> = { de: 'de-DE', en: 'en-GB' };
/** Within half a year nobody wonders which year is meant. */
const OBVIOUS_YEAR_DAYS = 183;

interface DateStyle {
  /** Only used to decide whether the year has to be said. */
  today: string;
  short?: boolean;
}

function parts(date: string, language: Language, short: boolean) {
  const value = parseIsoDate(date);
  const month = new Intl.DateTimeFormat(LOCALES[language], { month: short ? 'short' : 'long', day: 'numeric', timeZone: 'UTC' })
    .formatToParts(value)
    .find((part) => part.type === 'month')!.value;
  return {
    day: `${value.getUTCDate()}${language === 'de' ? '.' : ''}`,
    month,
    year: String(value.getUTCFullYear()),
  };
}

function yearIsObvious(date: string, today: string): boolean {
  return Math.abs(daysBetween(date, today)) <= OBVIOUS_YEAR_DAYS;
}

/** "7. Dezember", with the year once it is no longer obvious. */
export function formatDay(date: string, language: Language, { today, short = false }: DateStyle): string {
  const { day, month, year } = parts(date, language, short);
  return `${day} ${month}${yearIsObvious(date, today) ? '' : ` ${year}`}`;
}

/** "4. bis 9. Januar". The month is only repeated when it changes. */
export function formatRange(from: string, to: string, language: Language, style: DateStyle): string {
  if (from === to) return formatDay(from, language, style);
  const start = parts(from, language, style.short ?? false);
  const word = language === 'de' ? 'bis' : 'to';
  const end = formatDay(to, language, style);
  if (from.slice(0, 7) === to.slice(0, 7)) return `${start.day} ${word} ${end}`;
  const startYear = from.slice(0, 4) === to.slice(0, 4) || yearIsObvious(from, style.today) ? '' : ` ${start.year}`;
  return `${start.day} ${start.month}${startYear} ${word} ${end}`;
}

/** "Dienstag, 22. Dezember" */
export function formatWeekday(date: string, language: Language, { year = false } = {}): string {
  return new Intl.DateTimeFormat(LOCALES[language], {
    weekday: 'long', day: 'numeric', month: 'long', timeZone: 'UTC', ...(year ? { year: 'numeric' } : {}),
  }).format(parseIsoDate(date));
}

export function formatMonth(month: string, language: Language): string {
  return new Intl.DateTimeFormat(LOCALES[language], { month: 'long', year: 'numeric', timeZone: 'UTC' })
    .format(parseIsoDate(`${month}-01`));
}

export function weekdayNames(language: Language): Array<{ short: string; long: string }> {
  const name = (width: 'short' | 'long', day: number) =>
    new Intl.DateTimeFormat(LOCALES[language], { weekday: width, timeZone: 'UTC' })
      .format(new Date(Date.UTC(2026, 0, 5 + day)));
  return Array.from({ length: 7 }, (_, day) => ({ short: name('short', day).slice(0, 2), long: name('long', day) }));
}

/** "19:42" today, "21. Dezember, 19:42" on any other day. In the reader's own time zone. */
export function formatMoment(instant: string, language: Language, now = new Date()): string {
  const value = new Date(instant);
  const time = new Intl.DateTimeFormat(LOCALES[language], { hour: '2-digit', minute: '2-digit' }).format(value);
  if (value.toDateString() === now.toDateString()) return time;
  const day = new Intl.DateTimeFormat(LOCALES[language], { day: 'numeric', month: 'long' }).format(value);
  return `${day}, ${time}`;
}

/** Half days appear when an even number of cycles has no single middle value. */
export function formatNumber(value: number, language: Language): string {
  return new Intl.NumberFormat(LOCALES[language], { maximumFractionDigits: 1 }).format(value);
}
