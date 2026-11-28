import type { ReactNode } from 'react';
import { Card, Chip, ProgressBar, Tag, type TagSeverity } from '@tumaet/ui-react';
import { Icon } from '../icons';
import { GITHUB } from './access-data';

export type Status = 'active' | 'expiring' | 'ended' | 'review' | 'rejected' | 'withdrawn' | 'extension' | 'approved';
const STATUS: Record<Status, { sev: TagSeverity; icon: string; text: string }> = {
  active: { sev: 'success', icon: 'circle-check', text: 'Active' },
  expiring: { sev: 'warn', icon: 'alert-triangle', text: 'Ends soon' },
  ended: { sev: 'secondary', icon: 'clock', text: 'Ended' },
  review: { sev: 'info', icon: 'hourglass', text: 'In review' },
  rejected: { sev: 'danger', icon: 'circle-x', text: 'Rejected' },
  withdrawn: { sev: 'secondary', icon: 'x', text: 'Withdrawn' },
  extension: { sev: 'info', icon: 'refresh', text: 'Extension open' },
  approved: { sev: 'success', icon: 'check', text: 'Approved' },
};

/** Status with an icon and a word, never colour alone. */
export function StatusTag({ status, label }: { status: Status; label?: string }) {
  const s = STATUS[status];
  return (
    <Tag severity={s.sev} className="status-tag">
      <Icon name={s.icon} size="sm" /> {label ?? s.text}
    </Tag>
  );
}

/** The linked accounts and the resource a pass gives access to. */
export function PassAccounts({ team }: { team: string; org?: string }) {
  return (
    <>
      <Chip><Icon name="brand-github" size="sm" /> GitHub {GITHUB}</Chip>
      <Chip><Icon name="users" size="sm" /> Team {team}</Chip>
    </>
  );
}

export interface PassProps {
  project: string;
  org: string;
  status: ReactNode;
  variant?: 'active' | 'expiring' | 'ended';
  validLabel: string;
  validValue: string;
  /** Remaining share of the period and the text read out for it. */
  progress?: { value: number; label: string };
  /** Short line under the date. */
  note?: ReactNode;
  /** Messages about the pass (reminder, open extension). */
  notices?: ReactNode;
  accounts?: ReactNode;
  actions?: ReactNode;
}

/** One access pass: a project, how long it is valid, what is linked, what you can do. */
export function PassCard({ project, org, status, variant = 'active', validLabel, validValue, progress, note, notices, accounts, actions }: PassProps) {
  return (
    <Card className="pass" data-variant={variant}>
      <article className="pass__inner" aria-label={`Access pass ${project}`}>
        <div className="pass__who">
          <span className="pass__mark" aria-hidden="true">{project[0]}</span>
          <div className="grow">
            <h3 className="pass__project">{project}</h3>
            <div className="pass__org">{org}</div>
          </div>
          {status}
        </div>
        <div className="pass__valid">
          <span className="pass__label">{validLabel}</span>
          <span className="pass__date">{validValue}</span>
          {progress && (
            <ProgressBar
              size="small"
              value={progress.value}
              showValue={false}
              severity={variant === 'expiring' ? 'warn' : 'primary'}
              aria-label={progress.label}
            />
          )}
          {note && <span className="small muted">{note}</span>}
        </div>
        {notices}
        {accounts && <div className="pass__accounts">{accounts}</div>}
        {actions && <div className="pass__actions">{actions}</div>}
      </article>
    </Card>
  );
}
