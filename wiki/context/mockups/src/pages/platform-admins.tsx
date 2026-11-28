import { Card, Message, Table, Tag } from '@tumaet/ui-react';
import type { PageMeta } from '../pages';
import { Icon } from '../icons';
import { PlatformPerson } from '../components/platform-parts';

export const meta: PageMeta = {
  title: 'Platform admins', role: 'platform', current: 'manage', side: 'platform', sideActive: 'admins',
  description: 'Platform admins hold one Keycloak role. Lanyard stores none. What they can and cannot do.',
};

const HOLDERS = [
  { name: 'Lena Fischer', tum: 'ga11qrs', seen: '21 October 2026, 08:42', you: true },
  { name: 'Georg Hoffmann', tum: 'ge55tuv', seen: '14 October 2026, 16:05', you: false },
];

const CAN = [
  ['Link GitHub organizations and check the installation of the GitHub App', 'ORG-2, ORG-3'],
  ['Create projects, map their repositories, set up their GitHub teams, archive and delete them', 'PRJ-1 to PRJ-3, PRJ-9'],
  ['Appoint, renew and remove project maintainers, each with an end date', 'PRJ-5'],
  ['See everything: all organizations, projects, members and the whole audit log', 'OVW-1, OVW-5'],
  ['Offboard a person (all access ends now) and delete a user', 'ACC-7, ACC-8'],
];
const CANNOT = [
  ['Approve or reject requests, or grant access directly. This needs an appointment as maintainer of the project.', 'ORG-7'],
  ['Make someone an organization admin. Organization admins are the owners of the GitHub organization; owners change on GitHub.', 'ORG-4'],
  ['Unlink or switch a person’s GitHub account. Only deleting the user removes the link.', 'ACC-3'],
  ['Have access without an end date. Every membership, also a maintainer appointment, ends.', 'MEM-1'],
];

export default function PlatformAdmins() {
  return (
    <div className="container page">
      <div className="page-head">
        <h1>Platform admins</h1>
        <p>Platform admins run Lanyard across all organizations. The role is not managed here.</p>
      </div>

      <div className="stack-lg">
        <Message severity="info" icon={<Icon name="info-circle" />}>
          A platform admin is anyone who holds the Keycloak role <code>lanyard-admin</code>. Lanyard stores no platform admins and has no button to add or remove one. To change who is one, ask the administrators of AET Keycloak to assign or remove the role.
        </Message>

        <section aria-labelledby="holders">
          <h2 id="holders">Who holds the role</h2>
          <p className="section__hint">Read from the token of each person&rsquo;s last sign-in. Someone who got the role and has not signed in since is not listed yet. If the role is removed in Keycloak, the person disappears here after the next sign-in.</p>
          <div className="platform-tablewrap" role="region" aria-label="People who hold the role" tabIndex={0}>
            <Table>
              <caption className="sr-only">People who hold the lanyard-admin role</caption>
              <thead><tr><th scope="col">Person</th><th scope="col">Last sign-in</th><th scope="col">Role in the token</th><th scope="col">Can approve requests</th></tr></thead>
              <tbody>
                {HOLDERS.map((h) => (
                  <tr key={h.tum}>
                    <th scope="row"><PlatformPerson name={h.name} sub={h.you ? `${h.tum}, this is you` : h.tum} /></th>
                    <td className="nowrap">{h.seen}</td>
                    <td><Tag severity="info"><Icon name="shield-lock" size="sm" /> lanyard-admin</Tag></td>
                    <td><Tag severity="secondary"><Icon name="circle-x" size="sm" /> No</Tag> <span className="small muted">Not appointed as maintainer</span></td>
                  </tr>
                ))}
              </tbody>
            </Table>
          </div>
        </section>

        <section aria-labelledby="scope">
          <h2 id="scope">What a platform admin can and cannot do</h2>
          <div className="platformadmins-grid">
            <Card header={<span className="platformadmins-head"><Icon name="circle-check" /> Can</span>}>
              <ul className="platform-list platform-list--plain">
                {CAN.map(([t, id]) => <li key={t}>{t} <span className="small muted">({id})</span></li>)}
              </ul>
            </Card>
            <Card header={<span className="platformadmins-head"><Icon name="circle-x" /> Cannot</span>}>
              <ul className="platform-list platform-list--plain">
                {CANNOT.map(([t, id]) => <li key={t}>{t} <span className="small muted">({id})</span></li>)}
              </ul>
            </Card>
          </div>
          <p className="muted small platformadmins-note">A platform admin who is also appointed as maintainer of a project can approve requests for that project, like any maintainer. The audit log shows in which role they acted.</p>
        </section>

        <section aria-labelledby="where">
          <h2 id="where">Where to go</h2>
          <ul className="platform-list">
            <li><a href="platform-orgs.html">Organizations</a>: link organizations and create their projects</li>
            <li><a href="org-admins.html">Organization admins</a>: see the owners of each organization, read from GitHub</li>
            <li><a href="users.html">Users</a>: offboard and delete</li>
            <li><a href="audit.html">Audit log</a>: search everything</li>
          </ul>
        </section>
      </div>
    </div>
  );
}
