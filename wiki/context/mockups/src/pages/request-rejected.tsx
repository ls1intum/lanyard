import { useState } from 'react';
import { Button, Card, FormField, Message, Textarea, buttonAttributes } from '@tumaet/ui-react';
import type { PageMeta } from '../pages';
import { Icon } from '../icons';
import { REJECTION_COMMENT, projectById } from '../components/access-data';
import { RulesCheck } from '../components/conduct';
import { fmt, TODAY } from '../components/dates';
import { StatusTag } from '../components/pass';
import { EMPTY_PERIOD, PeriodPicker, periodError, type PeriodState } from '../components/period-picker';
import { Timeline, type TimelineItem } from '../components/timeline';

export const meta: PageMeta = {
  title: 'Your request for Hephaestus',
  role: 'student',
  current: 'home',
  description: 'The maintainers rejected your request for Hephaestus. See their comment and send it again.',
};

export default function RequestRejected() {
  const p = projectById('hephaestus')!;
  const [period, setPeriod] = useState<PeriodState>({ choice: '6', custom: null });
  const [why, setWhy] = useState('Mobile app for my master thesis on gamified code review.');
  const [rules, setRules] = useState(false);
  const [tried, setTried] = useState(false);
  const [resent, setResent] = useState(false);

  const err = periodError(period, 'new') ?? (period.choice === null ? { field: 'choice' as const, text: 'Choose how long you need access.' } : null);
  const send = () => {
    setTried(true);
    if (err || !rules) return;
    setResent(true);
  };

  const items: TimelineItem[] = [
    { state: 'done', title: 'Request sent', text: '12 October 2026, 14:03' },
    { state: 'stopped', icon: 'circle-x', title: 'A maintainer rejected your request', text: '13 October 2026' },
    ...(resent ? [{ state: 'current' as const, title: 'You sent your request again', text: `${fmt(TODAY)}. The maintainers of ${p.name} review it.` }] : []),
  ];

  return (
    <div className="container container--narrow page">
      <ol className="breadcrumb" aria-label="Breadcrumb">
        <li><a href="home.html">Your access</a></li>
        <li aria-current="page">Request for {p.name}</li>
      </ol>
      <div className="page-head page-head--row">
        <div>
          <h1>Your request for {p.name}</h1>
          <p>Sent on 12 October 2026 to the maintainers of {p.name} in {p.org}.</p>
        </div>
        {resent ? <StatusTag status="review" /> : <StatusTag status="rejected" />}
      </div>

      <div className="stack-lg">
        {resent && (
          <Message severity="success" icon={<Icon name="circle-check" />}>Your request is sent again. We show here when the maintainers decide.</Message>
        )}
        <Card header="Why it was rejected">
          <div className="reason">
            <span className="reason__label">Comment of the maintainer</span>
            <p className="reason__comment">{REJECTION_COMMENT}</p>
          </div>
          <p className="small muted request-after-reason">Every rejection comes with a comment. You do not see who decided.</p>
          <div className="cluster">
            <a href="https://github.com/settings/profile" target="_blank" rel="noreferrer" {...buttonAttributes({ severity: 'secondary', variant: 'outlined' })}>Change picture on GitHub <Icon name="external-link" size="sm" /></a>
          </div>
        </Card>

        <Card header="Progress">
          <Timeline items={items} label="Progress of your request" />
        </Card>

        {!resent && (
          <Card header="Send your request again" subheader="Your earlier answers are filled in. Change what you need.">
            <div className="request-panel">
              {tried && (err || !rules) && <Message severity="error" icon={<Icon name="alert-triangle" />}>Fix the marked fields to send your request.</Message>}
              <PeriodPicker mode="new" value={period} onChange={setPeriod} showErrors={tried || period.custom !== null} />
              <FormField label="Why do you need access? (optional)" hint="Up to 500 characters.">
                <Textarea rows={3} maxLength={500} value={why} onChange={(e) => setWhy(e.target.value)} />
              </FormField>
              <RulesCheck org={p.org} checked={rules} onChange={setRules} invalid={tried && !rules} />
              <div className="cluster">
                <Button icon={<Icon name="send" />} onClick={send}>Send request again</Button>
                <a href="home.html" {...buttonAttributes({ variant: 'text' })}>Back to your access</a>
              </div>
            </div>
          </Card>
        )}
        {resent && <div className="cluster"><a href="home.html" {...buttonAttributes()}>Back to your access</a></div>}
      </div>
    </div>
  );
}
