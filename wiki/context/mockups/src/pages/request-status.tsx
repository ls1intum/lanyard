import { useState } from 'react';
import { Button, Card, ConfirmDialog, ConfirmProvider, Message, buttonAttributes, useConfirm } from '@tumaet/ui-react';
import type { PageMeta } from '../pages';
import { Icon } from '../icons';
import { GITHUB, projectById } from '../components/access-data';
import { StatusTag } from '../components/pass';
import { Timeline, type TimelineItem } from '../components/timeline';

export const meta: PageMeta = {
  title: 'Your request for Atlas',
  role: 'student',
  current: 'home',
  description: 'Status of your access request for Atlas.',
};

export default function RequestStatus() {
  return (
    <ConfirmProvider>
      <Content />
      <ConfirmDialog />
    </ConfirmProvider>
  );
}

function Content() {
  const confirm = useConfirm();
  const p = projectById('atlas')!;
  const [withdrawn, setWithdrawn] = useState(false);

  const withdraw = async () => {
    const ok = await confirm({
      header: `Withdraw your request for ${p.name}?`,
      message: `The maintainers of ${p.name} will not see your request any more. You can send a new request at any time.`,
      acceptLabel: 'Withdraw request',
      rejectLabel: 'Keep request',
      acceptSeverity: 'danger',
      icon: <Icon name="alert-triangle" />,
    });
    if (ok) setWithdrawn(true);
  };

  const items: TimelineItem[] = withdrawn
    ? [
        { state: 'done', title: 'Request sent', text: '19 October 2026, 09:12. You accepted the AET code of conduct and the AET guidelines at the same time.' },
        { state: 'stopped', title: 'You withdrew your request', text: '21 October 2026. The maintainers do not see it any more.' },
      ]
    : [
        { state: 'done', title: 'Request sent', text: '19 October 2026, 09:12. You accepted the AET code of conduct and the AET guidelines at the same time.' },
        { state: 'current', title: 'A maintainer reviews your request', text: `${p.maintainers.join(' and ')} can decide. One approval is enough. They see your GitHub picture. This page shows when something changes.` },
        { state: 'todo', icon: 'mail', title: 'You accept the GitHub invitation', text: `GitHub sends it after approval, for the organization ${p.org}.` },
        { state: 'todo', icon: 'circle-check', title: 'Your access starts', text: 'It lasts 6 months from the day you join the project team on GitHub and then ends on its own.' },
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
          <p>Sent on 19 October 2026 to the maintainers of {p.name} in {p.org}.</p>
        </div>
        {withdrawn ? <StatusTag status="withdrawn" /> : <StatusTag status="review" />}
      </div>

      <div className="stack-lg">
        {withdrawn && (
          <Message severity="success" icon={<Icon name="circle-check" />}>Your request for {p.name} is withdrawn.</Message>
        )}
        <Card header="Progress">
          <Timeline items={items} label="Progress of your request" />
        </Card>
        <Card header="Your request">
          <dl className="facts">
            <dt>Project</dt><dd>{p.name} ({p.org})</dd>
            <dt>GitHub account</dt><dd>{GITHUB}</dd>
            <dt>Access period</dt><dd>6 months</dd>
            <dt>Your reason</dt><dd>Course project on competency-based learning paths in the winter term.</dd>
          </dl>
        </Card>
        <div className="cluster">
          {withdrawn ? (
            <a href="request.html?project=atlas" {...buttonAttributes()}><Icon name="plus" /> Send a new request</a>
          ) : (
            <Button severity="danger" variant="outlined" icon={<Icon name="x" />} onClick={withdraw}>Withdraw request</Button>
          )}
          <a href="home.html" {...buttonAttributes({ variant: 'text' })}>Back to your access</a>
        </div>
      </div>
    </div>
  );
}
