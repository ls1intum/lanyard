import { Button, Card, EmptyState, Tag, buttonAttributes } from '@tumaet/ui-react';
import type { PageMeta } from '../pages';
import { Icon } from '../icons';

export const meta: PageMeta = { title: 'Welcome', role: 'student', current: 'home', description: 'First sign-in: what is left to do before you can request access.' };

const TASKS = [
  { done: true, title: 'Sign in with your TUM account', text: 'Mia Hartmann, TUM ID ga47xyz' },
  { done: false, title: 'Link your GitHub account', text: 'Lanyard needs it to invite you to project teams. The link is permanent.' },
  { done: false, title: 'Check your GitHub picture', text: 'Maintainers see it when they review your request. You set it on GitHub.' },
  { done: false, title: 'Request your first project', text: 'You accept the code of conduct when you send the request.' },
];

export default function HomeNew() {
  return (
    <div className="container container--narrow page">
      <div className="page-head">
        <h1>Welcome, Mia</h1>
        <p>You are signed in. Two quick steps, then you can request access to your first project.</p>
      </div>

      <Card header={<h2>Your setup</h2>} subheader="1 of 4 steps done">
        <ol className="homenew__tasks" role="list">
          {TASKS.map((t) => (
            <li key={t.title} className={t.done ? 'is-done' : undefined}>
              <span className="homenew__mark" aria-hidden="true"><Icon name={t.done ? 'circle-check' : 'circle'} size="lg" /></span>
              <div className="grow">
                <strong>{t.title}</strong>
                <div className="small muted">{t.text}</div>
              </div>
              <Tag severity={t.done ? 'success' : 'secondary'} size="sm">{t.done ? 'Done' : 'To do'}</Tag>
            </li>
          ))}
        </ol>
        <div className="cluster homenew__actions">
          <a {...buttonAttributes()} href="setup.html"><Icon name="brand-github" />Link GitHub account</a>
          <a {...buttonAttributes({ variant: 'text', severity: 'secondary' })} href="projects-signed-in.html">Browse projects first</a>
        </div>
      </Card>

      <section className="section" aria-labelledby="mine">
        <h2 id="mine">Your access</h2>
        <EmptyState
          icon={<Icon name="id-badge-2" size="lg" />}
          title="You have no access yet"
          headingLevel={3}
          description="When a maintainer approves a request, your access pass appears here with its end date."
          actions={<Button severity="secondary" variant="outlined" disabled>Request access (finish setup first)</Button>}
        />
      </section>
    </div>
  );
}
