/** Small shared pieces of the org admin pages. */
import type { ReactNode } from 'react';
import { ConfirmDialog, ConfirmProvider, Message, Tag } from '@tumaet/ui-react';
import { Icon } from '../icons';
import { daysBetween, endsIn, fmt, TODAY } from './dates';

/** Appointments and exemptions that end within this many days get a warning (MEM-4). */
export const SOON_DAYS = 30;

/** Provides the confirmation dialogs (library `useConfirm`) to the page below it. */
export function OrgConfirmScope({ children }: { children: ReactNode }) {
  return (
    <ConfirmProvider>
      {children}
      <ConfirmDialog />
    </ConfirmProvider>
  );
}

/** An end date with the days left; a warning tag when it ends soon. Text and icon, never colour alone. */
export function OrgEnds({ end, soonDays = SOON_DAYS }: { end: Date; soonDays?: number }) {
  const left = daysBetween(TODAY, end);
  return (
    <span className="org-ends">
      <span className="nowrap">{fmt(end)}</span>
      {left < 0 ? (
        <Tag severity="danger" size="sm"><Icon name="circle-x" size="sm" /> Ended</Tag>
      ) : left <= soonDays ? (
        <Tag severity="warn" size="sm"><Icon name="clock" size="sm" /> Ends in {left} {left === 1 ? 'day' : 'days'}</Tag>
      ) : (
        <span className="small muted">{endsIn(end)}</span>
      )}
    </span>
  );
}

export function OrgPerson({ name, tum, note }: { name: string; tum?: string; note?: string }) {
  return (
    <span className="org-person">
      <span className="org-person__name">{name}</span>
      {(tum || note) && <span className="small muted">{[tum, note].filter(Boolean).join(', ')}</span>}
    </span>
  );
}

/** Live region for the result of an action. The region is always in the page so that screen readers announce the text. */
export function OrgStatus({ children, onDismiss }: { children?: ReactNode; onDismiss?: () => void }) {
  return (
    <div role="status" aria-live="polite" className="org-status">
      {children ? (
        <Message severity="success" role="none" icon={<Icon name="circle-check" />} dismissible={!!onDismiss} onDismiss={onDismiss}>
          {children}
        </Message>
      ) : null}
    </div>
  );
}

/** Date of `2026-10-21T09:12`. */
export function parseAt(iso: string): Date {
  const [y, m, d] = iso.slice(0, 10).split('-').map(Number) as [number, number, number];
  return new Date(y, m - 1, d);
}

/** `21 October 2026, 09:12` from `2026-10-21T09:12`. */
export function fmtAt(iso: string): string {
  return `${fmt(parseAt(iso))}, ${iso.slice(11, 16)}`;
}
