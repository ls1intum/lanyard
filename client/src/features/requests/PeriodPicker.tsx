import { useId } from 'react';
import { Input } from '@tumaet/ui-react';

/** A preset such as P4M, or a custom last day (YYYY-MM-DD), as the request and extension endpoints take them. */
export type PeriodChoice = { duration: string } | { endDate: string };

function durationOf(value: PeriodChoice | undefined) {
  return value && 'duration' in value ? value.duration : undefined;
}

function endDateOf(value: PeriodChoice | undefined) {
  return value && 'endDate' in value ? value.endDate : undefined;
}

const iso = /^P(?:(\d+)Y)?(?:(\d+)M)?(?:(\d+)D)?$/;

export function months(period: string) {
  const match = iso.exec(period);
  return match ? 12 * Number(match[1] ?? 0) + Number(match[2] ?? 0) : 0;
}

export function days(period: string) {
  return Number(iso.exec(period)?.[3] ?? 0);
}

/** "4 months", "1 month and 5 days". */
export function range(period: string) {
  const count = months(period);
  const rest = days(period);
  if (!iso.test(period)) return period;
  return [
    count ? `${String(count)} month${count === 1 ? '' : 's'}` : '',
    rest ? `${String(rest)} day${rest === 1 ? '' : 's'}` : '',
  ]
    .filter(Boolean)
    .join(' and ');
}

const berlinDay = new Intl.DateTimeFormat('en-CA', { timeZone: 'Europe/Berlin' });

/** Today in Europe/Berlin as YYYY-MM-DD; Lanyard counts days there. */
export function today() {
  return berlinDay.format(new Date());
}

/** The Europe/Berlin day of an instant as YYYY-MM-DD. */
export function berlinDayOf(instant: string) {
  return berlinDay.format(new Date(instant));
}

/** Adds a period to a YYYY-MM-DD day, with month ends clamped like java.time. */
export function addPeriod(day: string, period: string) {
  const [year, month, date] = day.split('-').map(Number) as [number, number, number];
  const total = month - 1 + months(period);
  const targetYear = year + Math.floor(total / 12);
  const targetMonth = total % 12;
  const last = new Date(Date.UTC(targetYear, targetMonth + 1, 0)).getUTCDate();
  const result = new Date(Date.UTC(targetYear, targetMonth, Math.min(date, last)));
  result.setUTCDate(result.getUTCDate() + days(period));
  return result.toISOString().slice(0, 10);
}

export function addDays(day: string, count: number) {
  const result = new Date(`${day}T00:00:00Z`);
  result.setUTCDate(result.getUTCDate() + count);
  return result.toISOString().slice(0, 10);
}

const longDay = new Intl.DateTimeFormat('en-GB', { dateStyle: 'long', timeZone: 'UTC' });

export function longDate(day: string) {
  return longDay.format(new Date(`${day}T00:00:00Z`));
}

/**
 * Presets or a custom end date (spec 008 FR-013). For an extension, {@code from} is the current last day: presets
 * are added to it and only those that fit within the cap are offered.
 */
export function PeriodPicker({
  presets,
  maxDuration,
  value,
  onChange,
  from,
}: {
  presets: readonly string[];
  maxDuration: string;
  value: PeriodChoice | undefined;
  onChange: (value: PeriodChoice) => void;
  from?: string | undefined;
}) {
  const name = useId();
  const dateId = useId();
  const start = today();
  const latest = addPeriod(start, maxDuration);
  const earliest = from ? addDays(from, 1) : addDays(start, 1);
  const offered = from ? presets.filter((preset) => addPeriod(from, preset) <= latest) : presets;
  const endDate = endDateOf(value);
  const custom = endDate !== undefined;
  return (
    <fieldset className="period-picker stack">
      <legend>How long do you need access?</legend>
      {offered.map((preset) => (
        <label className="choice" key={preset}>
          <input
            type="radio"
            name={name}
            checked={durationOf(value) === preset}
            onChange={() => {
              onChange({ duration: preset });
            }}
          />
          {from ? `${range(preset)} more` : range(preset)}
        </label>
      ))}
      <label className="choice">
        <input
          type="radio"
          name={name}
          checked={custom}
          onChange={() => {
            onChange({ endDate: endDate ?? '' });
          }}
        />
        Until a date I choose
      </label>
      {custom && (
        <div className="stack">
          <label htmlFor={dateId}>Last day of access</label>
          <Input
            id={dateId}
            type="date"
            min={earliest}
            max={latest}
            required
            value={endDate}
            onChange={(event) => {
              onChange({ endDate: event.currentTarget.value });
            }}
          />
        </div>
      )}
      <p role="status">{explain(value, from)}</p>
    </fieldset>
  );
}

function explain(value: PeriodChoice | undefined, from: string | undefined) {
  if (!value) return 'Choose a period.';
  if ('duration' in value) {
    return from
      ? `Your access would end on ${longDate(addPeriod(from, value.duration))}.`
      : `${range(value.duration)} from the day you accept the GitHub invitation.`;
  }
  return value.endDate ? `Until ${longDate(value.endDate)}.` : 'Choose the last day.';
}

export function complete(value: PeriodChoice | undefined): value is PeriodChoice {
  return value !== undefined && ('duration' in value || Boolean(value.endDate));
}
