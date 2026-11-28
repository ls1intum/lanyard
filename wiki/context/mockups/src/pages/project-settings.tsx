import { useState } from 'react';
import { Button, Card, Checkbox, Dialog, FormField, Input, Message, Table, Tag, ToggleSwitch, useConfirm } from '@tumaet/ui-react';
import type { PageMeta } from '../pages';
import { Icon } from '../icons';
import { MaintRoot, useNotice } from '../components/maint-ui';
import { MEMBERS, ORG, PROJECT, REQUESTS, TODAY, fmtDate, memberStatus, plural } from '../components/maint-data';

export const meta: PageMeta = {
  title: 'Settings of Hyperion', role: 'maintainer', current: 'manage', side: 'project', sideActive: 'settings',
  description: 'Resources, access requests, visibility and archiving of the Hyperion project. Platform admins set up, archive and delete projects.',
};

const REPOS = ['hyperion-server', 'hyperion-client', 'hyperion-docs', 'hyperion-benchmarks'];
const students = MEMBERS.filter((m) => ['active', 'soon'].includes(memberStatus(m)));
const invited = MEMBERS.filter((m) => m.kind === 'invited');
const AFFECTED = students.length + invited.length;
const LATEST = students.reduce((a, m) => (m.end! > a ? m.end! : a), TODAY);
/** Open requests and extension requests that archiving cancels (PRJ-9). */
const OPEN_NEW = REQUESTS.filter((r) => r.kind === 'new').length;
const OPEN_EXT = REQUESTS.length - OPEN_NEW;
const OPEN_TEXT = `${plural(OPEN_NEW, 'open request', 'open requests')} and ${plural(OPEN_EXT, 'extension request', 'extension requests')}`;

const SEES: Array<[string, string, string]> = [
  ['Everyone, also before signing in', 'The project name, its description and the names of its maintainers.', 'Who is a member.'],
  ['Developers', 'Their own requests and memberships in this project, with the end date.', 'Other developers, and who approved their access.'],
  ['Maintainers of Hyperion', 'Requests with the GitHub and Slack picture, all members, the audit log of this project, and the status and dates of other projects of a student who applied here.', 'Audit details of other projects.'],
  ['Organization admins of ls1intum', 'Everything a maintainer sees, in every project of the organization, and the audit log of the organization. They are the owners of the GitHub organization, maintainers of all its projects, and appoint the maintainers.', ''],
  ['Platform admins', 'All projects and the whole audit log. They set up, archive and delete projects and appoint maintainers. They cannot approve requests or grant access unless they are also maintainers.', ''],
];

function DeleteDialog({ onClose, onDelete }: { onClose: () => void; onDelete: (teams: boolean) => void }) {
  const [name, setName] = useState('');
  const [teams, setTeams] = useState(false);
  return (
    <Dialog open size="small" header="Delete Hyperion?" onOpenChange={(o) => !o && onClose()}
      footer={<><Button severity="secondary" onClick={onClose}>Cancel</Button><Button severity="danger" icon={<Icon name="trash" />} disabled={name !== PROJECT} onClick={() => onDelete(teams)}>Delete project</Button></>}>
      <div className="maint-dialog-body">
        <Message severity="error" icon={<Icon name="alert-triangle" />}>
          <strong>{plural(AFFECTED, 'person loses', 'people lose')} access at once:</strong> {plural(students.length, 'member', 'members')} with access and {plural(invited.length, 'open invitation', 'open invitations')}. You cannot undo this. Open requests are closed.
        </Message>
        <label className="settings-check"><Checkbox checked={teams} onChange={setTeams} /><span>Also delete the GitHub teams <code>hyperion-developers</code> and <code>hyperion-maintainers</code></span></label>
        <FormField label={`Type ${PROJECT} to confirm`} controlId="delete-name" hint="The button stays off until the name matches.">
          <Input id="delete-name" value={name} onChange={(e) => setName(e.target.value)} autoComplete="off" />
        </FormField>
      </div>
    </Dialog>
  );
}

function Body() {
  const confirm = useConfirm();
  const [notice, say] = useNotice();
  const [open, setOpen] = useState(true);
  const [admin, setAdmin] = useState(false);
  const [deleting, setDeleting] = useState(false);
  const [archived, setArchived] = useState(false);

  const archive = async () => {
    const ok = await confirm({
      header: 'Archive Hyperion?',
      message: <>Nobody can request access any more. The {OPEN_TEXT} are cancelled, and the people who sent them get an email with the reason. The {plural(students.length, 'member', 'members')} keep access until their end dates, the last on {fmtDate(LATEST)}. {plural(invited.length, 'open invitation stays', 'open invitations stay')} valid. You can read the project later, nothing is deleted.</>,
      acceptLabel: 'Archive project', rejectLabel: 'Cancel', acceptSeverity: 'danger', icon: <Icon name="alert-triangle" size="lg" />,
    });
    if (ok) { setArchived(true); setOpen(false); say(`Hyperion is archived. No new requests are possible. The ${OPEN_TEXT} were cancelled and the people were told why.`); }
  };

  const reasons = admin ? null : 'Only platform admins can archive or delete a project. Ask a platform admin.';
  return (
    <div className="container page">
      <div className="page-head">
        <h1>Settings of Hyperion</h1>
        <p>Part of {ORG}, with {plural(REPOS.length, 'repository', 'repositories')}. AI-supported creation of programming exercises for Artemis.</p>
      </div>
      {notice}
      {archived && <Message severity="info" icon={<Icon name="info-circle" />}>This project is archived. Open requests and extension requests were cancelled. Current members keep access until their end dates.</Message>}

      <div className="stack-lg">
        <section aria-labelledby="set-requests">
          <h2 id="set-requests">Access requests</h2>
          <Card>
            <div className="settings-switch">
              <ToggleSwitch id="req-switch" checked={open} onChange={setOpen} disabled={archived} aria-describedby="req-switch-hint" />
              <div>
                <label htmlFor="req-switch"><strong>People can request developer access to Hyperion</strong></label>
                <p className="small muted" id="req-switch-hint">{open ? 'On. The project appears as open for requests in the project list.' : 'Off. Nobody can send a new request. Members keep access and open requests stay open.'}</p>
              </div>
              <Tag severity={open ? 'success' : 'secondary'} className="maint-tag"><Icon name={open ? 'circle-check' : 'circle-x'} size="sm" />{open ? 'Open for requests' : 'Closed for requests'}</Tag>
            </div>
            <h3 className="settings-h3">Requests need all of this</h3>
            <ul className="settings-checks">
              {['The project and the organization are active', 'Both GitHub teams are set up', 'The project has at least one maintainer or organization admin (now 4)', 'Requests are switched on'].map((t, i) => {
                const ok = i < 3 || open;
                return <li key={t}><Icon name={ok ? 'circle-check' : 'circle-x'} />{t}<span className="sr-only">{ok ? ': done' : ': not done'}</span></li>;
              })}
            </ul>
          </Card>
        </section>

        <section aria-labelledby="set-resources">
          <h2 id="set-resources">Resources</h2>
          <p className="section__hint">A resource is something Lanyard gives developers for the time of their membership. Approval adds a developer to every resource; the end of the membership removes them again.</p>
          <div className="maint-tablewrap settings-card">
            <Table className="maint-table" aria-label="Resources of Hyperion">
              <thead><tr><th scope="col">Kind</th><th scope="col">Resource</th><th scope="col">What it gives</th><th scope="col">Status</th></tr></thead>
              <tbody>
                <tr>
                  <td data-label="Kind"><span className="maint-link"><Icon name="brand-github" />GitHub team</span></td>
                  <th scope="row"><code>hyperion-developers</code><div className="small muted">{plural(students.length, 'member', 'members')}</div></th>
                  <td data-label="What it gives"><strong>Write</strong> on the {REPOS.length} repositories of the project. Developers only.</td>
                  <td data-label="Status"><Tag severity="success" className="maint-tag"><Icon name="circle-check" size="sm" />Linked</Tag></td>
                </tr>
                <tr>
                  <td data-label="Kind"><span className="maint-link"><Icon name="brand-github" />GitHub team</span></td>
                  <th scope="row"><code>hyperion-maintainers</code><div className="small muted">2 people</div></th>
                  <td data-label="What it gives"><strong>Maintain</strong> on the {REPOS.length} repositories of the project. Maintainers only; organization admins are owners and need no team.</td>
                  <td data-label="Status"><Tag severity="success" className="maint-tag"><Icon name="circle-check" size="sm" />Linked</Tag></td>
                </tr>
                <tr>
                  <td data-label="Kind"><span className="maint-link"><Icon name="brand-slack" />Slack channel</span></td>
                  <th scope="row"><code>#hyperion-dev</code><div className="small muted">Not available yet</div></th>
                  <td data-label="What it gives">Developers are added to the channel on approval and removed when the access ends.</td>
                  <td data-label="Status"><Tag severity="secondary" className="maint-tag"><Icon name="clock" size="sm" />Later feature</Tag></td>
                </tr>
              </tbody>
            </Table>
          </div>
          <p className="maint-hint settings-fixed"><Icon name="lock" size="sm" />The repository roles are the same in every project: developers get Write, maintainers get Maintain. Nobody can change them here, and nobody gets access to the repositories in any other way.</p>
          <h3 className="settings-h3">Repositories of this project</h3>
          <ul className="settings-repos" aria-label="Repositories of Hyperion">
            {REPOS.map((r) => <li key={r}><Tag severity="secondary" className="maint-tag"><Icon name="git-branch" size="sm" /><code>{ORG}/{r}</code></Tag></li>)}
          </ul>
          <p className="maint-hint"><Icon name="info-circle" size="sm" />Platform admins map repositories to the project. They see how many people a change affects before it takes access away.</p>
        </section>

        <section aria-labelledby="set-visible">
          <h2 id="set-visible">Who can see what</h2>
          <div className="maint-tablewrap settings-card">
            <Table className="maint-table" aria-label="Who can see what in Hyperion">
              <thead><tr><th scope="col">Who</th><th scope="col">Sees</th><th scope="col">Does not see</th></tr></thead>
              <tbody>
                {SEES.map(([who, sees, not]) => (
                  <tr key={who}><th scope="row">{who}</th><td data-label="Sees">{sees}</td><td data-label="Does not see">{not || 'Nothing is hidden from this role.'}</td></tr>
                ))}
              </tbody>
            </Table>
          </div>
        </section>

        <section aria-labelledby="set-danger">
          <h2 id="set-danger">Archive or delete the project</h2>
          <Card>
            {!admin && (
              <Message severity="secondary" icon={<Icon name="lock" />}>{reasons}</Message>
            )}
            <div className="settings-danger">
              <div>
                <h3>Archive project</h3>
                <p className="small muted">No new requests. Open requests and extension requests are cancelled and the people are told. The {AFFECTED} people with access or an invitation keep it until it ends. Nothing is deleted.</p>
                <Button severity="danger" variant="outlined" icon={<Icon name="folders" />} disabled={!admin || archived} onClick={archive}>Archive project</Button>
              </div>
              <div>
                <h3>Delete project</h3>
                <p className="small muted">All access ends at once for {plural(AFFECTED, 'person', 'people')}. You can delete the GitHub teams too.</p>
                <Button severity="danger" icon={<Icon name="trash" />} disabled={!admin} onClick={() => setDeleting(true)}>Delete project</Button>
              </div>
            </div>
            <div className="settings-preview">
              <ToggleSwitch id="preview-admin" checked={admin} onChange={setAdmin} />
              <label htmlFor="preview-admin" className="small">Mockup only: show this page as a platform admin, to see both dialogs</label>
            </div>
          </Card>
        </section>
      </div>
      {deleting && <DeleteDialog onClose={() => setDeleting(false)} onDelete={(t) => { setDeleting(false); say(`Hyperion is deleted. ${plural(AFFECTED, 'person lost', 'people lost')} access${t ? ' and the GitHub teams were deleted' : ''}.`); }} />}
    </div>
  );
}

export default function ProjectSettings() {
  return <MaintRoot><Body /></MaintRoot>;
}
