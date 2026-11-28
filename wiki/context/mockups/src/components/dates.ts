/** Date logic for access periods. "Today" in the mockups is 21 October 2026 (see AGENTS.md). All dates are local calendar days. */
export const TODAY = new Date(2026, 9, 21);
/** Presets in months (REQ-2, configurable, default 1, 4, 6, 9, 12). */
export const PRESET_MONTHS = [1, 4, 6, 9, 12] as const;
/** Configured maximum, counted from the day of the request (REQ-2, MEM-3). */
export const MAX_MONTHS = 12;

const MONTHS = ['January', 'February', 'March', 'April', 'May', 'June', 'July', 'August', 'September', 'October', 'November', 'December'];

export const day = (y: number, m: number, d: number) => new Date(y, m - 1, d);

/** Adds months and clamps the day (31 August + 6 months = 28 February). */
export function addMonths(date: Date, months: number): Date {
  const target = new Date(date.getFullYear(), date.getMonth() + months, 1);
  const last = new Date(target.getFullYear(), target.getMonth() + 1, 0).getDate();
  return new Date(target.getFullYear(), target.getMonth(), Math.min(date.getDate(), last));
}
export const addDays = (date: Date, days: number) => new Date(date.getFullYear(), date.getMonth(), date.getDate() + days);

/** Latest end date a user can choose today: 21 October 2027. */
export const MAX_END = addMonths(TODAY, MAX_MONTHS);

/** `21 April 2027` */
export const fmt = (d: Date) => `${d.getDate()} ${MONTHS[d.getMonth()]} ${d.getFullYear()}`;

/** Whole days from a to b (negative when b is earlier). */
export function daysBetween(a: Date, b: Date): number {
  return Math.round((Date.UTC(b.getFullYear(), b.getMonth(), b.getDate()) - Date.UTC(a.getFullYear(), a.getMonth(), a.getDate())) / 86400000);
}
export const sameDay = (a: Date, b: Date) => daysBetween(a, b) === 0;
export const plural = (n: number, one: string, many = `${one}s`) => `${n} ${n === 1 ? one : many}`;
export const monthsLabel = (n: number) => plural(n, 'month');

/** "ends in 12 days", "ended 6 days ago" */
export function endsIn(end: Date, today = TODAY): string {
  const n = daysBetween(today, end);
  if (n === 0) return 'ends today';
  if (n > 0) return `ends in ${plural(n, 'day')}`;
  return `ended ${plural(-n, 'day')} ago`;
}

/** Remaining share of a membership between start and end, in percent (0 to 100). */
export function remainingPercent(start: Date, end: Date, today = TODAY): number {
  const total = daysBetween(start, end);
  return total <= 0 ? 0 : Math.max(0, Math.min(100, Math.round((daysBetween(today, end) / total) * 100)));
}
