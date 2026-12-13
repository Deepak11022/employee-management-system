const STRICT_DATE_PATTERN = /^(\d{4})-(\d{2})-(\d{2})$/;
const DAYS_IN_MONTH = [31, 28, 31, 30, 31, 30, 31, 31, 30, 31, 30, 31];

export const MIN_SUPPORTED_DATE = '0001-01-01';
export const MAX_SUPPORTED_DATE = '9999-12-31';
export const STRICT_DATE_MESSAGE = 'Enter a valid calendar date in YYYY-MM-DD format; year must be 0001–9999.';

function isLeapYear(year: number): boolean {
  return year % 4 === 0 && (year % 100 !== 0 || year % 400 === 0);
}

/** Validate a strict, real calendar date without Date.parse() or timezone conversion. */
export function isValidStrictDate(value: unknown): value is string {
  if (typeof value !== 'string') return false;
  const match = STRICT_DATE_PATTERN.exec(value);
  if (!match) return false;

  const year = Number(match[1]);
  const month = Number(match[2]);
  const day = Number(match[3]);
  if (year < 1 || year > 9999 || month < 1 || month > 12 || day < 1) return false;

  const daysInMonth = month === 2 && isLeapYear(year) ? 29 : DAYS_IN_MONTH[month - 1];
  return day <= daysInMonth;
}

export function sanitizeStrictDate(value: string | null | undefined): string {
  return value && isValidStrictDate(value) ? value : '';
}

/** Return today's calendar date in local time, formatted as strict YYYY-MM-DD. */
export function todayLocalDateString(now: Date = new Date()): string {
  const year = String(now.getFullYear()).padStart(4, '0');
  const month = String(now.getMonth() + 1).padStart(2, '0');
  const day = String(now.getDate()).padStart(2, '0');
  return `${year}-${month}-${day}`;
}
