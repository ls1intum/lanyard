import { useState } from 'react';
import { Card, EmptyState, SearchField, Tag } from '@tumaet/ui-react';
import type { PageMeta } from '../pages';
import { Icon } from '../icons';

export const meta: PageMeta = { title: 'Lanyard mockups', role: 'guest', description: 'Index of every mockup page, grouped by role.' };

interface Entry { file: string; title: string; what: string; reqs: string[] }
const GROUPS: Array<{ role: string; hint: string; pages: Entry[] }> = [
  {
    role: 'Everyone, also before signing in', hint: 'No login wall: organizations and projects are public.',
    pages: [
      { file: 'index', title: 'Landing page', what: 'Value in one sentence, how it works, project preview and FAQ.', reqs: ['ACC-1', 'ORG-1', 'PRJ-1'] },
      { file: 'projects', title: 'Projects', what: 'All projects as cards with their maintainers, browsable as a guest.', reqs: ['ORG-1', 'PRJ-1'] },
      { file: 'about', title: 'About', what: 'What Lanyard is, version and commit, imprint and privacy.', reqs: [] },
    ],
  },
  {
    role: 'Developer', hint: 'Mia Hartmann, a student',
    pages: [
      { file: 'home-new', title: 'First sign-in', what: 'Setup checklist and an empty state for a new account.', reqs: ['ACC-1', 'ACC-2', 'ACC-4'] },
      { file: 'setup', title: 'Account setup', what: 'Link GitHub, confirm the GitHub picture, accept the code of conduct.', reqs: ['ACC-2', 'ACC-3', 'ACC-4', 'ACC-5', 'COC-1'] },
      { file: 'settings', title: 'Account settings', what: 'Linked accounts and email settings per person, with the extra emails of a maintainer (weekly list of access that ends soon).', reqs: ['ACC-3', 'ACC-5', 'ACC-8', 'MEM-4', 'REQ-6', 'REQ-10'] },
      { file: 'home', title: 'Your access', what: 'One pass per project with end date, extension and withdraw.', reqs: ['MEM-1', 'MEM-2', 'MEM-3', 'MEM-4', 'REQ-5', 'REQ-8'] },
      { file: 'projects-signed-in', title: 'Projects, signed in', what: 'The same cards with your status on each project.', reqs: ['REQ-1', 'REQ-5'] },
      { file: 'request', title: 'Request access', what: 'Duration presets counted from joining the team, or a custom end date, justification, AET code of conduct and AET guidelines, review.', reqs: ['COC-1', 'COC-2', 'COC-3', 'COC-4', 'REQ-1', 'REQ-2', 'REQ-7'] },
      { file: 'request-status', title: 'Request status', what: 'Timeline of a request in review, with withdraw.', reqs: ['MEM-3', 'REQ-3', 'REQ-5', 'REQ-8'] },
      { file: 'request-rejected', title: 'Request rejected', what: 'The maintainer\'s comment, and how to send a new request.', reqs: ['REQ-3', 'REQ-5'] },
    ],
  },
  {
    role: 'Project maintainer', hint: 'Jonas Weber, Hyperion',
    pages: [
      { file: 'review', title: 'Requests', what: 'Queue and detail: GitHub picture, other memberships, a flag for a person offboarded earlier, end date up to 12 months from the request day, approve, or reject with a required comment.', reqs: ['ACC-4', 'ACC-7', 'MEM-3', 'OVW-4', 'REQ-2', 'REQ-3', 'REQ-4', 'REQ-7', 'REQ-9'] },
      { file: 'members', title: 'Members', what: 'Search, filter, extend, revoke before the end date, grant directly (waiting for acceptance of the code of conduct). Maintainers see the maintainers read-only; a switch shows the view of an organization admin, who appoints them.', reqs: ['COC-1', 'MEM-1', 'OVW-1', 'OVW-2', 'OVW-3', 'PRJ-5', 'REQ-9'] },
      { file: 'project-settings', title: 'Project settings', what: 'Repositories, resources, requests on or off; archive (cancels open requests) and delete for platform admins.', reqs: ['PRJ-2', 'PRJ-3', 'PRJ-4', 'PRJ-5', 'PRJ-9', 'PRJ-10', 'REQ-1'] },
    ],
  },
  {
    role: 'Organization admin', hint: 'Sophie Krause, ls1intum',
    pages: [
      { file: 'org', title: 'Projects of the organization', what: 'Project cards, the maintainers she appoints and the organization admins, read from the GitHub owners.', reqs: ['ORG-1', 'ORG-4', 'PRJ-1', 'PRJ-5', 'PRJ-9'] },
      { file: 'enforcement', title: 'Access checks', what: 'Findings, dry run switch, per-resource switch (ignores only that team and its members) and legacy exemptions.', reqs: ['LEG-1', 'ORG-8', 'PRJ-6', 'PRJ-8'] },
      { file: 'audit', title: 'Audit log', what: 'Who changed what, with old and new values and the retention time.', reqs: ['MEM-5', 'OVW-5'] },
      { file: 'org-settings', title: 'Organization settings', what: 'Cleanup mode, GitHub App status, and the access periods and guidelines, read-only because the platform sets them.', reqs: ['ORG-3', 'ORG-4', 'ORG-5', 'ORG-8', 'REQ-2'] },
    ],
  },
  {
    role: 'Platform admin', hint: 'Lena Fischer',
    pages: [
      { file: 'platform-orgs', title: 'Organizations', what: 'Status, GitHub App installation and counts of every organization.', reqs: ['ORG-1', 'ORG-2', 'ORG-3'] },
      { file: 'add-org', title: 'Add organization', what: 'Step-by-step tutorial for the GitHub owner, verification of the installation, and the owners read from GitHub.', reqs: ['ORG-2', 'ORG-3', 'ORG-4', 'ORG-6'] },
      { file: 'project-new', title: 'New project', what: 'Name, repositories, teams and first maintainer.', reqs: ['PRJ-1', 'PRJ-2', 'PRJ-3', 'PRJ-5', 'PRJ-10'] },
      { file: 'platform-admins', title: 'Platform admins', what: 'The Keycloak role, who holds it, and what the role can and cannot do.', reqs: ['ORG-7'] },
      { file: 'org-admins', title: 'Organization admins', what: 'The owners of each organization, read from GitHub, matched to Lanyard users. Read only.', reqs: ['ORG-4'] },
      { file: 'users', title: 'Users', what: 'Find, offboard and delete a user, and the purge of idle accounts.', reqs: ['ACC-3', 'ACC-7', 'ACC-8', 'OVW-1'] },
    ],
  },
  {
    role: 'This page', hint: '',
    pages: [{ file: 'overview', title: 'Lanyard mockups', what: 'The index you are reading.', reqs: [] }],
  },
];

export default function Overview() {
  const [query, setQuery] = useState('');
  const q = query.trim().toLowerCase();
  const match = (e: Entry) => !q || [e.title, e.what, e.file, ...e.reqs].some((x) => x.toLowerCase().includes(q));
  const groups = GROUPS.map((g) => ({ ...g, pages: g.pages.filter(match) })).filter((g) => g.pages.length > 0);
  const total = GROUPS.reduce((n, g) => n + g.pages.length, 0);

  return (
    <div className="container page">
      <div className="page-head">
        <h1>Lanyard mockups</h1>
        <p>Clickable screens of Lanyard with sample data. Today in the mockups is 21 October 2026. Use the moon button in the header, or add <code>?theme=dark</code> to an address, for dark mode. Narrow the window to see the phone layout. Requirement IDs refer to REQUIREMENTS.md.</p>
      </div>
      <div className="platform-toolbar">
        <SearchField aria-label="Filter the screens" placeholder="Name or requirement, e.g. REQ-3" value={query} onChange={setQuery} />
        <span className="muted small" role="status">{q ? `${groups.reduce((n, g) => n + g.pages.length, 0)} of ${total} screens` : `${total} screens`}</span>
      </div>
      {groups.length === 0 && <EmptyState title="No screen matches" description="Try a page name or a requirement ID such as ORG-4." icon={<Icon name="search" />} headingLevel={2} />}
      {groups.map((g, gi) => {
        const id = `ov-${gi}`;
        return (
          <section key={g.role} className="section overview-group" aria-labelledby={id}>
            <h2 id={id}>{g.role}</h2>
            {g.hint && <p className="section__hint">{g.hint}</p>}
            <ul className="overview-grid">
              {g.pages.map((e) => (
                <li key={e.file}>
                  <Card className="overview-card">
                    <h3><a href={`${e.file}.html`}>{e.title}</a></h3>
                    <p className="small muted">{e.what}</p>
                    <div className="overview-reqs"><span className="small muted">{e.file}.html</span>{e.reqs.map((r) => <Tag key={r} size="sm">{r}</Tag>)}</div>
                  </Card>
                </li>
              ))}
            </ul>
          </section>
        );
      })}
    </div>
  );
}
