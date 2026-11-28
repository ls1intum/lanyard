import { useState, type ReactNode } from 'react';
import { ConfirmDialog, ConfirmProvider, DatePicker, FormField, Message, Tag } from '@tumaet/ui-react';
import { Icon } from '../icons';
import { fmtDate, TODAY, type MemberStatus } from './maint-data';

/** Initials in a round badge. Lanyard stores no pictures, so the mockups show initials where a GitHub picture would be. */
export function MaintAvatar({ initials, size = 'md' }: { initials: string; size?: 'md' | 'xl' }) {
  return <span className={`maint-avatar maint-avatar--${size}`} aria-hidden="true">{initials}</span>;
}
export const initialsOf = (name: string) => name.split(' ').map((p) => p[0]).join('');

/** Name, TUM ID and optional note of a person, with a badge. */
export function MaintPerson({ name, tum, extra }: { name: string; tum: string; extra?: ReactNode }) {
  return (
    <div className="maint-person">
      <MaintAvatar initials={initialsOf(name)} />
      <div>
        <div className="maint-person__name">{name}</div>
        <div className="small muted">TUM ID {tum}{extra}</div>
      </div>
    </div>
  );
}

const STATUS: Record<MemberStatus, { sev: 'success' | 'warn' | 'info' | 'secondary'; icon: string; text: string }> = {
  active: { sev: 'success', icon: 'circle-check', text: 'Active' },
  soon: { sev: 'warn', icon: 'alert-triangle', text: 'Ends soon' },
  invited: { sev: 'info', icon: 'mail', text: 'Invitation sent' },
  awaiting: { sev: 'info', icon: 'hourglass', text: 'Waiting for acceptance' },
  ended: { sev: 'secondary', icon: 'circle-x', text: 'Ended' },
};
export const STATUS_TEXT = (s: MemberStatus) => STATUS[s].text;
/** A status tag: always an icon and text, never colour alone. */
export function StatusTag({ status, text }: { status: MemberStatus; text?: string }) {
  const s = STATUS[status];
  return <Tag severity={s.sev} className="maint-tag"><Icon name={s.icon} size="sm" />{text ?? s.text}</Tag>;
}

/** Context for useConfirm and the dialog it opens. Wrap each maintainer page body in it. */
export function MaintRoot({ children }: { children: ReactNode }) {
  return (
    <ConfirmProvider>
      {children}
      <ConfirmDialog />
    </ConfirmProvider>
  );
}

/** Visible, announced confirmation after an action (the library has no toast). */
export function useNotice(): [ReactNode, (text: string) => void] {
  const [text, setText] = useState<string | null>(null);
  const node = text ? (
    <Message severity="success" icon={<Icon name="circle-check" />} dismissible onDismiss={() => setText(null)} className="maint-notice">{text}</Message>
  ) : null;
  return [node, setText];
}

/** What is wrong with an end date, or null when it is fine. Nobody can approve a date after `max` (REQ-2, MEM-3). */
export function endDateProblem(value: Date | null, max: Date, min: Date = TODAY, maxText = '12 months from today'): string | null {
  if (!value) return 'Choose an end date.';
  if (value <= min) return `The end date must be after ${fmtDate(min)}.`;
  if (value > max) return `The end date can be at most ${fmtDate(max)}, ${maxText}.`;
  return null;
}

/** End date field with the 12 month rule (REQ-2, MEM-3, PRJ-5). Nobody can choose a date after `max`. */
export function MaintEndDate({ id, label, value, onChange, max, maxText, hint, min = TODAY, touched = true }: {
  id: string; label: string; value: Date | null; onChange: (v: Date | null) => void; max: Date; maxText?: string;
  hint?: ReactNode; min?: Date; touched?: boolean;
}) {
  const problem = endDateProblem(value, max, min, maxText);
  return (
    <div className="maint-enddate">
      <FormField label={label} controlId={id} required hint={hint ?? `Latest possible end date: ${fmtDate(max)}`} invalid={touched && !!problem} error={problem}>
        <DatePicker id={id} dateOnly value={value} onChange={onChange} min={new Date(min.getFullYear(), min.getMonth(), min.getDate() + 1)} max={max} startAt={value ?? undefined} aria-invalid={touched && !!problem ? true : undefined} />
      </FormField>
    </div>
  );
}
