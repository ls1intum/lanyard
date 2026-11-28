import { useState } from 'react';
import { Button, ConfirmDialog, ConfirmProvider, Dialog, FormField, Message, Tab, TabList, TabPanel, TabPanels, Table, Tabs, Textarea, buttonAttributes, useConfirm } from '@tumaet/ui-react';
import type { PageMeta } from '../pages';
import { Icon } from '../icons';
import { ENDED, MEMBERSHIPS, projectById, type Membership } from '../components/access-data';
import { TODAY, daysBetween, endsIn, fmt, plural, remainingPercent } from '../components/dates';
import { PassAccounts, PassCard, StatusTag, type Status } from '../components/pass';
import { EMPTY_PERIOD, PeriodPicker, periodEnd, periodError, type PeriodState } from '../components/period-picker';
import { RulesCheck } from '../components/conduct';

export const meta: PageMeta = {
  title: 'Your access',
  role: 'student',
  current: 'home',
  description: 'Your access passes for AET projects, extensions and the status of your requests.',
};

interface RequestRow {
  id: string; project: string; org: string; kind: 'New request' | 'Extension'; status: Status; statusLabel?: string;
  sent: string; period: string; href?: string; hrefLabel?: string; memberId?: string;
}

const INITIAL: RequestRow[] = [
  { id: 'atlas', project: 'Atlas', org: 'ls1intum', kind: 'New request', status: 'review', sent: '19 October 2026', period: '6 months', href: 'request-status.html', hrefLabel: 'View status' },
  { id: 'lanyard-ext', project: 'Lanyard', org: 'aet-web', kind: 'Extension', status: 'review', statusLabel: 'Open, access ended', sent: '12 October 2026', period: '6 months more', memberId: 'lanyard' },
  { id: 'hephaestus', project: 'Hephaestus', org: 'aet-web', kind: 'New request', status: 'rejected', sent: '12 October 2026', period: '6 months', href: 'request-rejected.html', hrefLabel: 'View reason' },
  { id: 'hyperion', project: 'Hyperion', org: 'ls1intum', kind: 'New request', status: 'approved', sent: '12 October 2026', period: 'Until 21 April 2027' },
  { id: 'helios', project: 'Helios', org: 'aet-web', kind: 'New request', status: 'approved', sent: '20 September 2026', period: '4 months' },
  { id: 'iris', project: 'Iris', org: 'ls1intum', kind: 'New request', status: 'approved', sent: '2 May 2026', period: 'Until 2 November 2026' },
];
const isOpen = (r: RequestRow) => r.status === 'review';

export default function Home() {
  return (
    <ConfirmProvider>
      <HomeContent />
      <ConfirmDialog />
    </ConfirmProvider>
  );
}

function HomeContent() {
  const confirm = useConfirm();
  const [requests, setRequests] = useState<RequestRow[]>(INITIAL);
  const [notice, setNotice] = useState<string | null>(null);
  const [extending, setExtending] = useState<Membership | null>(null);

  const openFor = (memberId: string) => requests.find((r) => r.memberId === memberId && isOpen(r));
  const setStatus = (id: string, status: Status) => setRequests((rs) => rs.map((r) => (r.id === id ? { ...r, status } : r)));

  const withdraw = async (r: RequestRow) => {
    const ok = await confirm({
      header: `Withdraw your ${r.kind === 'Extension' ? 'extension request' : 'request'} for ${r.project}?`,
      message: r.kind === 'Extension'
        ? `The maintainers of ${r.project} will not see it any more. You can send a new extension request at any time.`
        : `The maintainers of ${r.project} will not see your request any more. You can send a new one at any time.`,
      acceptLabel: 'Withdraw request',
      rejectLabel: 'Keep request',
      acceptSeverity: 'danger',
      icon: <Icon name="alert-triangle" />,
    });
    if (!ok) return;
    setStatus(r.id, 'withdrawn');
    setNotice(`Your ${r.kind === 'Extension' ? 'extension request' : 'request'} for ${r.project} is withdrawn.`);
  };

  const sendExtension = (m: Membership, end: Date) => {
    const p = projectById(m.project)!;
    setRequests((rs) => [{ id: `${m.id}-ext`, project: p.name, org: p.org, kind: 'Extension', status: 'review', sent: fmt(TODAY), period: `Until ${fmt(end)}`, memberId: m.id }, ...rs]);
    setNotice(`Extension request for ${p.name} sent. A maintainer will decide on it.`);
    setExtending(null);
  };

  const pass = (m: Membership) => {
    const p = projectById(m.project)!;
    const left = daysBetween(TODAY, m.end);
    const expiring = left <= 30;
    const ext = openFor(m.id);
    const reminder = m.id === 'iris';
    return (
      <PassCard
        key={m.id}
        project={p.name}
        org={p.org}
        variant={expiring ? 'expiring' : 'active'}
        status={<StatusTag status={expiring ? 'expiring' : 'active'} label={expiring ? `Ends in ${plural(left, 'day')}` : undefined} />}
        validLabel="Valid until"
        validValue={fmt(m.end)}
        progress={{ value: remainingPercent(m.start, m.end), label: `${plural(left, 'day')} of ${plural(daysBetween(m.start, m.end), 'day')} left` }}
        note={`${plural(left, 'day')} left`}
        notices={
          <>
            {reminder && (
              <Message severity="warn" icon={<Icon name="bell" />}>
                We sent you a reminder by email on 19 October 2026. When the date passes, you lose access to the repositories of {p.name}.
              </Message>
            )}
            {ext && (
              <Message severity="info" icon={<Icon name="hourglass" />}>
                Extension request sent on {ext.sent}. If it is not approved before {fmt(m.end)}, your access still ends that day and the request stays open.
              </Message>
            )}
          </>
        }
        accounts={<PassAccounts team={m.team} org={p.org} />}
        actions={
          ext ? (
            <Button severity="secondary" variant="outlined" icon={<Icon name="x" />} onClick={() => withdraw(ext)}>Withdraw extension request</Button>
          ) : (
            <Button severity={expiring ? 'primary' : 'secondary'} variant={expiring ? 'solid' : 'outlined'} icon={<Icon name="refresh" />} onClick={() => setExtending(m)}>Request extension</Button>
          )
        }
      />
    );
  };

  const ended = openFor(ENDED.id);
  const open = requests.filter(isOpen);
  const closed = requests.filter((r) => !isOpen(r));

  const rows = (list: RequestRow[]) =>
    list.length === 0 ? (
      <p className="muted home__empty">No requests here.</p>
    ) : (
      <Table className="table--stack" size="normal">
        <caption className="sr-only">Your requests</caption>
        <thead>
          <tr><th scope="col">Project</th><th scope="col">Type</th><th scope="col">Status</th><th scope="col">Sent</th><th scope="col">Period</th><th scope="col"><span className="sr-only">Actions</span></th></tr>
        </thead>
        <tbody>
          {list.map((r) => (
            <tr key={r.id}>
              <th scope="row">{r.project}<div className="small muted">{r.org}</div></th>
              <td data-label="Type">{r.kind}</td>
              <td data-label="Status"><StatusTag status={r.status} label={r.statusLabel} /></td>
              <td data-label="Sent">{r.sent}</td>
              <td data-label="Period">{r.period}</td>
              <td data-label="">
                <div className="cluster">
                  {r.href && <a href={r.href} {...buttonAttributes({ variant: 'text', size: 'small' })}>{r.hrefLabel}<span className="sr-only"> for {r.project}</span></a>}
                  {isOpen(r) && <Button size="small" variant="text" severity="danger" onClick={() => withdraw(r)}>Withdraw<span className="sr-only"> request for {r.project}</span></Button>}
                </div>
              </td>
            </tr>
          ))}
        </tbody>
      </Table>
    );

  return (
    <div className="container page">
      <div className="page-head page-head--row">
        <div>
          <h1>Your access</h1>
          <p>One pass for each project you can work in. Each pass shows when your access ends.</p>
        </div>
        <a href="projects-signed-in.html" {...buttonAttributes()}><Icon name="plus" /> Request access to a project</a>
      </div>

      {notice && (
        <div className="home__notice">
          <Message severity="success" icon={<Icon name="circle-check" />} dismissible onDismiss={() => setNotice(null)}>{notice}</Message>
        </div>
      )}

      <section aria-labelledby="active-h">
        <h2 id="active-h">Active passes</h2>
        <div className="pass-grid">{MEMBERSHIPS.map(pass)}</div>
      </section>

      <section className="section" aria-labelledby="ended-h">
        <h2 id="ended-h">Ended access</h2>
        <p className="section__hint">Access that has run out. Your account has no access to these repositories any more.</p>
        <div className="pass-grid">
          <PassCard
            project="Lanyard"
            org="aet-web"
            variant="ended"
            status={<StatusTag status="ended" />}
            validLabel="Access ended on"
            validValue={fmt(ENDED.end)}
            note={endsIn(ENDED.end)}
            notices={
              ended ? (
                <Message severity="info" icon={<Icon name="hourglass" />}>
                  Your extension request from {ended.sent} is still open. If a maintainer of Lanyard approves it, you get access again as a new membership, with a new start date.
                </Message>
              ) : (
                <Message severity="secondary" icon={<Icon name="info-circle" />}>Your extension request is withdrawn. Request access again if you still need it.</Message>
              )
            }
            accounts={<PassAccounts team={ENDED.team} org="aet-web" />}
            actions={
              ended ? (
                <Button severity="secondary" variant="outlined" icon={<Icon name="x" />} onClick={() => withdraw(ended)}>Withdraw extension request</Button>
              ) : (
                <a href="request.html?project=lanyard" {...buttonAttributes({ severity: 'secondary', variant: 'outlined' })}><Icon name="plus" /> Request access again</a>
              )
            }
          />
        </div>
      </section>

      <section className="section" aria-labelledby="req-h">
        <h2 id="req-h">Requests</h2>
        <Tabs defaultValue="open">
          <TabList aria-label="Requests">
            <Tab value="open">Open ({open.length})</Tab>
            <Tab value="closed">Closed ({closed.length})</Tab>
          </TabList>
          <TabPanels>
            <TabPanel value="open">{rows(open)}</TabPanel>
            <TabPanel value="closed">{rows(closed)}</TabPanel>
          </TabPanels>
        </Tabs>
      </section>

      {extending && <ExtensionDialog m={extending} onClose={() => setExtending(null)} onSend={sendExtension} />}
    </div>
  );
}

function ExtensionDialog({ m, onClose, onSend }: { m: Membership; onClose: () => void; onSend: (m: Membership, end: Date) => void }) {
  const p = projectById(m.project)!;
  const [period, setPeriod] = useState<PeriodState>(EMPTY_PERIOD);
  const [rules, setRules] = useState(false);
  const [text, setText] = useState('');
  const [tried, setTried] = useState(false);
  const err = periodError(period, 'extension', m.end);
  const end = periodEnd(period, 'extension', m.end);
  const send = () => {
    setTried(true);
    if (err || !end || !rules) return;
    onSend(m, end);
  };
  return (
    <Dialog
      open
      size="medium"
      header={`Request an extension for ${p.name}`}
      onOpenChange={(o) => !o && onClose()}
      footer={
        <>
          <Button severity="secondary" onClick={onClose}>Cancel</Button>
          <Button onClick={send}>Send extension request</Button>
        </>
      }
    >
      <div className="stack-lg">
        <p className="muted">Your access ends on {fmt(m.end)}. A maintainer of {p.name} decides on the extension. Your access ends on that date even if the request is still open.</p>
        {tried && (err || !rules) && (
          <Message severity="error" icon={<Icon name="alert-triangle" />}>Fix the marked fields to send your request.</Message>
        )}
        <PeriodPicker mode="extension" currentEnd={m.end} value={period} onChange={setPeriod} showErrors={tried || period.custom !== null} legend="How much longer do you need access?" />
        <FormField label="Why do you need more time? (optional)" hint="A short reason helps the maintainers decide.">
          <Textarea rows={3} maxLength={500} value={text} onChange={(e) => setText(e.target.value)} />
        </FormField>
        <RulesCheck org={p.org} checked={rules} onChange={setRules} invalid={tried && !rules} />
      </div>
    </Dialog>
  );
}
