import { useId } from 'react';
import { DatePicker, FormField, RadioButton, RadioGroup } from '@tumaet/ui-react';
import { Icon } from '../icons';
import { MAX_END, PRESET_MONTHS, TODAY, addDays, addMonths, fmt, monthsLabel } from './dates';

/** The access period a user picks: a preset ("1", "4", ...) or "custom" with a date. */
export interface PeriodState { choice: string | null; custom: Date | null }
export const EMPTY_PERIOD: PeriodState = { choice: null, custom: null };
export type PeriodMode = 'new' | 'extension';

const HINTS: Record<number, string> = { 1: 'A short task', 4: 'One lecture period', 6: 'One semester', 9: 'A thesis or two terms', 12: 'The longest possible' };

/** Earliest and latest end date a user may choose. An extension must end after the current end (MEM-3). */
export function periodBounds(mode: PeriodMode, currentEnd?: Date) {
  const min = mode === 'extension' && currentEnd ? addDays(currentEnd, 1) : addDays(TODAY, 1);
  return { min, max: MAX_END };
}

/** The base a preset is counted from: today for a new request, the current end date for an extension. */
const base = (mode: PeriodMode, currentEnd?: Date) => (mode === 'extension' && currentEnd ? currentEnd : TODAY);

export interface PresetOption { value: string; months: number; end: Date; disabled: boolean }
export function presetOptions(mode: PeriodMode, currentEnd?: Date): PresetOption[] {
  return PRESET_MONTHS.map((months) => {
    const end = addMonths(base(mode, currentEnd), months);
    return { value: String(months), months, end, disabled: end > MAX_END };
  });
}

/** The end date the choice leads to, or null while it is incomplete. */
export function periodEnd(state: PeriodState, mode: PeriodMode, currentEnd?: Date): Date | null {
  if (state.choice === 'custom') return state.custom;
  const preset = presetOptions(mode, currentEnd).find((o) => o.value === state.choice);
  return preset && !preset.disabled ? preset.end : null;
}

/** Message for an invalid or missing choice, or null when the period is valid. */
export function periodError(state: PeriodState, mode: PeriodMode, currentEnd?: Date): { field: 'choice' | 'custom'; text: string } | null {
  if (!state.choice) return { field: 'choice', text: 'Choose how long you need access.' };
  if (state.choice !== 'custom') return null;
  const { min, max } = periodBounds(mode, currentEnd);
  if (!state.custom) return { field: 'custom', text: 'Enter an end date, for example 15.07.2027.' };
  if (state.custom < min) {
    return { field: 'custom', text: mode === 'extension' && currentEnd ? `The new end date must be after your current end date, ${fmt(currentEnd)}.` : `The end date must be after today, ${fmt(TODAY)}.` };
  }
  if (state.custom > max) return { field: 'custom', text: `The latest end date is ${fmt(max)}, 12 months from today. Choose an earlier day.` };
  return null;
}

interface Props {
  mode: PeriodMode;
  value: PeriodState;
  onChange: (next: PeriodState) => void;
  /** Show errors (after the user tried to continue or edited the date). */
  showErrors?: boolean;
  /** Current end date of the membership, for an extension. */
  currentEnd?: Date;
  legend?: string;
}

export function PeriodPicker({ mode, value, onChange, showErrors, currentEnd, legend = 'How long do you need access?' }: Props) {
  const uid = useId();
  const legendId = `${uid}-legend`;
  const errId = `${uid}-err`;
  const presets = presetOptions(mode, currentEnd);
  const err = showErrors ? periodError(value, mode, currentEnd) : null;
  const { min, max } = periodBounds(mode, currentEnd);
  const end = periodEnd(value, mode, currentEnd);
  const card = (v: string, title: string, hint: string, extra?: string, disabled = false) => (
    <label key={v} className="period-card" data-checked={value.choice === v || undefined} data-disabled={disabled || undefined}>
      <RadioButton value={v} disabled={disabled} />
      <span className="period-card__body">
        <span className="period-card__title">{title}</span>
        <span className="period-card__hint">{hint}</span>
        {extra && <span className="period-card__hint period-card__hint--soft">{extra}</span>}
      </span>
    </label>
  );
  return (
    <div className="period">
      <div className="period__legend" id={legendId}>{legend}</div>
      <RadioGroup
        className="period__cards"
        aria-labelledby={legendId}
        aria-describedby={err?.field === 'choice' ? errId : undefined}
        value={value.choice}
        onChange={(v) => onChange({ ...value, choice: String(v) })}
      >
        {presets.map((p) =>
          card(
            p.value,
            mode === 'extension' ? `${monthsLabel(p.months)} more` : monthsLabel(p.months),
            `Ends ${fmt(p.end)}`,
            p.disabled ? `Past the limit of ${fmt(MAX_END)}` : HINTS[p.months],
            p.disabled,
          ),
        )}
        {card('custom', 'Pick an end date', `Any day up to ${fmt(MAX_END)}`, 'For a deadline or the end of a term')}
      </RadioGroup>
      {err?.field === 'choice' && (
        <p className="period__error" id={errId}><Icon name="alert-triangle" size="sm" /> {err.text}</p>
      )}
      {value.choice === 'custom' && (
        <FormField
          className="period__date"
          controlId={`${uid}-date`}
          label="Access until"
          required
          hint={`Choose a day from ${fmt(min)} to ${fmt(max)}. Type it as DD.MM.YYYY or use the calendar.`}
          invalid={err?.field === 'custom'}
          error={err?.field === 'custom' ? err.text : undefined}
        >
          <DatePicker id={`${uid}-date`} aria-invalid={err?.field === 'custom'} dateOnly min={min} max={max} startAt={min} value={value.custom} onChange={(d) => onChange({ ...value, custom: d })} />
        </FormField>
      )}
      <p className="period__note small muted" aria-live="polite">
        {value.choice === 'custom'
          ? end && !err
            ? `Your access ends on ${fmt(end)}, even if you accept the GitHub invitation later.`
            : 'A custom date is fixed: access ends that day.'
          : end
            ? mode === 'extension'
              ? `Your access would end on ${fmt(end)}. It cannot go past ${fmt(MAX_END)}, 12 months from today.`
              : `The period counts from the day you join the project team on GitHub. If that is today, your access ends on ${fmt(end)}; a later day moves the date by the same number of days.`
            : mode === 'extension'
              ? `An extension cannot end after ${fmt(MAX_END)}, 12 months from today.`
              : `You can choose up to ${fmt(MAX_END)}, 12 months from today. Nobody can approve a later date.`}
      </p>
    </div>
  );
}
