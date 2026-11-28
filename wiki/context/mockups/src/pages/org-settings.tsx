import { useState, type ReactNode } from 'react';
import { Button, Chip, Message, RadioButton, RadioGroup, Table, Tag, useConfirm } from '@tumaet/ui-react';
import type { PageMeta } from '../pages';
import { Icon } from '../icons';
import { MAX_MONTHS, monthsLabel, MAX_END, fmt, PRESET_MONTHS } from '../components/dates';
import { CLEANUP, CLEANUP_MODE, ORG } from '../components/org-data';
import { OrgConfirmScope, OrgStatus } from '../components/org-ui';

export const meta: PageMeta = {
  title: 'Settings for ls1intum',
  role: 'orgadmin',
  current: 'manage',
  side: 'org',
  sideActive: 'settings',
  description: 'Cleanup mode and GitHub App installation of ls1intum, and the access periods and guidelines set by the platform.',
};

const PERMISSIONS: Array<[string, string, string]> = [
  ['Organization: Members', 'Read and write', 'Invite people, manage the project teams and their members'],
  ['Repository: Administration', 'Read and write', 'Give a team a role on a repository, find and remove other access'],
  ['Repository: Metadata', 'Read', 'List repositories and who has access'],
];

function Check({ ok, children }: { ok: boolean; children: ReactNode }) {
  return (
    <li className="os-check">
      <Icon name={ok ? 'circle-check' : 'alert-triangle'} />
      <span>{children}</span>
    </li>
  );
}

function Settings() {
  const confirm = useConfirm();
  const [cleanup, setCleanup] = useState<string>(CLEANUP_MODE);
  const [status, setStatus] = useState('');
  const [verifying, setVerifying] = useState(false);
  const [verified, setVerified] = useState('21 October 2026, 03:00');

  const verify = () => {
    setVerifying(true);
    setTimeout(() => {
      setVerifying(false);
      setVerified('21 October 2026, 10:15');
      setStatus('Installation checked just now. All checks passed except the base permission, which only an org owner can change on GitHub.');
    }, 900);
  };

  const save = async () => {
    if (CLEANUP_MODE === 'manual' && cleanup === 'automatic' && CLEANUP.length > 0) {
      const ok = await confirm({
        header: 'Switch to automatic removal?',
        message: <>{CLEANUP.length} people are on the manual cleanup list now. With automatic removal they are removed from {ORG} at the next check.</>,
        acceptLabel: 'Switch and save',
        rejectLabel: 'Cancel',
        acceptSeverity: 'danger',
        icon: <Icon name="alert-triangle" />,
      });
      if (!ok) return;
    }
    setStatus('Settings saved. The changes are written to the audit log with the old and the new values.');
  };

  return (
    <div className="container container--narrow page">
      <div className="page-head page-head--row">
        <div>
          <h1>Settings for {ORG}</h1>
          <p>What happens when access ends, and the GitHub App. The access periods and the guidelines come from the platform and are shown for reference.</p>
        </div>
        <Button icon={<Icon name="check" />} onClick={() => void save()}>Save changes</Button>
      </div>

      <OrgStatus onDismiss={() => setStatus('')}>{status}</OrgStatus>

      <div className="stack-lg">
        <section className="os-card" aria-labelledby="os-cleanup">
          <h2 id="os-cleanup">When the last project membership ends</h2>
          <p className="section__hint">Choose what happens to a person in the GitHub organization when they have no other pending or active membership in a project of {ORG}.</p>
          <RadioGroup aria-labelledby="os-cleanup" value={cleanup} onChange={(v) => setCleanup(String(v))} className="os-radios">
            <div className="os-radio">
              <RadioButton id="os-auto" value="automatic" />
              <label htmlFor="os-auto"><strong>Remove automatically</strong> <Tag size="sm">Default</Tag><span className="small muted os-radio__text">Lanyard removes the person from the organization. They can request access again at any time.</span></label>
            </div>
            <div className="os-radio">
              <RadioButton id="os-manual" value="manual" />
              <label htmlFor="os-manual"><strong>Keep a list for manual cleanup</strong><span className="small muted os-radio__text">The person stays in the organization and appears on a list in <a href="enforcement.html">Access checks</a>. You remove them yourself.</span></label>
            </div>
          </RadioGroup>
        </section>

        <section className="os-card" aria-labelledby="os-app">
          <div className="org-section-head">
            <h2 id="os-app">GitHub App installation</h2>
            <Tag severity="success" className="org-tag"><Icon name="circle-check" size="sm" /> Active</Tag>
          </div>
          <p className="section__hint">Lanyard acts on GitHub only through its GitHub App with the permissions below. The organization stays active as long as the checks pass. Last checked: {verified}.</p>
          <ul className="os-checks" aria-label="Installation checks">
            <Check ok>The App is installed on the organization {ORG}.</Check>
            <Check ok>The installation is not suspended.</Check>
            <Check ok>The App can see all repositories of the organization.</Check>
            <Check ok>All required permissions are granted.</Check>
            <Check ok={false}>The base permission for organization members is <strong>Read</strong>. It should be <strong>No permission</strong>, otherwise every member can read every repository. Only an org owner can change this on GitHub, Lanyard reports it as a finding in <a href="enforcement.html">Access checks</a>.</Check>
          </ul>
          <div className="org-tablewrap">
            <Table className="org-table" aria-label="Permissions of the GitHub App">
              <thead><tr><th scope="col">Permission</th><th scope="col">Level</th><th scope="col">Used for</th></tr></thead>
              <tbody>
                {PERMISSIONS.map(([p, l, u]) => (
                  <tr key={p}>
                    <th scope="row">{p}</th>
                    <td data-label="Level"><Tag severity="success" size="sm" className="org-tag"><Icon name="check" size="sm" /> {l}</Tag></td>
                    <td data-label="Used for">{u}</td>
                  </tr>
                ))}
              </tbody>
            </Table>
          </div>
          <div className="cluster os-actions">
            <Button severity="secondary" icon={<Icon name="refresh" />} loading={verifying} onClick={verify}>Check the installation again</Button>
            <a href="https://github.com/apps/lanyard-aet/installations/new" className="org-link">Open the installation on GitHub <Icon name="external-link" size="sm" /></a>
          </div>
          <p className="org-note"><Icon name="info-circle" size="sm" /> Only an owner of the GitHub organization, that is an organization admin, installs or changes the App. If the installation is deleted or suspended, the organization turns inactive and access that ends is still removed once the App is back.</p>
        </section>

        <section className="os-card" aria-labelledby="os-presets">
          <div className="org-section-head">
            <h2 id="os-presets">Access periods</h2>
            <Tag severity="secondary" className="org-tag"><Icon name="lock" size="sm" /> Read only</Tag>
          </div>
          <p className="section__hint">Developers choose one of these periods, which counts from the day they join the team, or a custom end date. Nobody can approve access for longer than {MAX_MONTHS} months from the day of the request ({fmt(MAX_END)} if requested today).</p>
          <p id="os-presets-label" className="small"><strong>Presets</strong></p>
          <ul className="os-chips" aria-labelledby="os-presets-label">
            {PRESET_MONTHS.map((m) => <li key={m}><Chip>{monthsLabel(m)}</Chip></li>)}
          </ul>
          <p className="org-note"><Icon name="info-circle" size="sm" /> The platform configuration sets the presets and the maximum, the same for every organization. You cannot change them here.</p>
        </section>

        <section className="os-card" aria-labelledby="os-guidelines">
          <div className="org-section-head">
            <h2 id="os-guidelines">Guidelines</h2>
            <Tag severity="secondary" className="org-tag"><Icon name="lock" size="sm" /> Read only</Tag>
          </div>
          <p className="section__hint">Developers accept the AET guidelines on top of the AET code of conduct, each time they request access or an extension. There is one set of guidelines for all projects of every organization.</p>
          <p className="org-note"><Icon name="info-circle" size="sm" /> <span>The guidelines are a public AET page set in the platform configuration, like the code of conduct. Nobody edits them in Lanyard. Developers read them in step 2 of the <a href="request.html">request</a>.</span></p>
        </section>

        <section className="os-card" aria-labelledby="os-idle">
          <h2 id="os-idle">Idle accounts</h2>
          <Message severity="info" icon={<Icon name="info-circle" />}>
            Nothing to set here. Lanyard deletes a person&apos;s record and their TUM to GitHub link after two years without sign-in, when they have no pending or active membership and their request details are gone. Platform admins see who is due.
          </Message>
        </section>
      </div>

      <div className="cluster cluster--end os-foot">
        <Button icon={<Icon name="check" />} onClick={() => void save()}>Save changes</Button>
      </div>
    </div>
  );
}

export default function OrgSettingsPage() {
  return <OrgConfirmScope><Settings /></OrgConfirmScope>;
}
