import { useEffect, useId, useState } from 'react';
import { Button, buttonAttributes, Card, Checkbox, FormField, Input, Message, Select, Table, Tag } from '@tumaet/ui-react';
import type { PageMeta } from '../pages';
import { Icon } from '../icons';
import { PlatformPerson } from '../components/platform-parts';

export const meta: PageMeta = {
  title: 'Add an organization', role: 'platform', current: 'manage', side: 'platform', sideActive: 'orgs',
  description: 'Link an existing GitHub organization. The owner installs the GitHub App; Lanyard verifies it.',
};

const APP_LINK = 'https://github.com/apps/lanyard-aet/installations/new';
const STEPS = ['Organization', 'Install the GitHub App', 'Organization admins'];
/** The owners Lanyard reads from GitHub after the verification: they are the org admins (ORG-4). Sample data. */
const READ_OWNERS = [
  { gh: 'sophie-krause', name: 'Sophie Krause', tum: 'ge98def' },
  { gh: 'georg-hoffmann', name: 'Georg Hoffmann', tum: 'ge55tuv' },
];

type Outcome = 'none' | 'ok' | 'not-installed' | 'selected' | 'permissions' | 'wrong-org';
const OUTCOMES = [
  { label: 'Installed correctly', value: 'ok' },
  { label: 'Not installed yet', value: 'not-installed' },
  { label: 'Only some repositories selected', value: 'selected' },
  { label: 'A permission is missing', value: 'permissions' },
  { label: 'Installed in another organization', value: 'wrong-org' },
];

type CheckState = 'todo' | 'ok' | 'fail';
/** The four checks of the installation verification (GITHUB_APP.md section 5, ORG-3). */
function checksFor(outcome: Outcome, login: string): Array<{ text: string; state: CheckState; fix?: string }> {
  const none = outcome === 'none';
  const missing = outcome === 'not-installed';
  const st = (pass: boolean, blockedBy: boolean): CheckState => (none ? 'todo' : blockedBy ? 'todo' : pass ? 'ok' : 'fail');
  const installed = !missing && outcome !== 'wrong-org';
  const list: Array<{ text: string; state: CheckState; fix?: string }> = [
    {
      text: `The GitHub App is installed in ${login} (an organization, not a personal account)`,
      state: none ? 'todo' : installed ? 'ok' : 'fail',
      fix: missing ? `Lanyard cannot find an installation for ${login}. Ask the owner to follow the steps above.` : outcome === 'wrong-org' ? `The installation belongs to a different account. The owner must choose ${login} when GitHub asks where to install.` : undefined,
    },
    { text: 'The installation is not suspended', state: st(true, !installed) },
    {
      text: 'It is installed on all repositories',
      state: st(outcome !== 'selected', !installed),
      fix: outcome === 'selected' ? 'Only some repositories are selected. The owner opens the app settings in GitHub, selects "All repositories" and saves.' : undefined,
    },
    {
      text: 'It has every permission Lanyard needs',
      state: st(outcome !== 'permissions', !installed),
      fix: outcome === 'permissions' ? 'Missing: Repository permission "Administration". The owner opens the app settings in GitHub and accepts the new permissions.' : undefined,
    },
  ];
  return list;
}

function CheckList({ outcome, login }: { outcome: Outcome; login: string }) {
  return (
    <ul className="addorg-checks" aria-label="Verification checks">
      {checksFor(outcome, login).map((c) => (
        <li key={c.text} data-state={c.state}>
          <Icon name={c.state === 'ok' ? 'circle-check' : c.state === 'fail' ? 'circle-x' : 'circle'} />
          <span>
            {c.text}
            <span className="sr-only">{c.state === 'ok' ? ': passed' : c.state === 'fail' ? ': failed' : ': not checked yet'}</span>
            {c.fix && <span className="addorg-checks__fix">{c.fix}</span>}
          </span>
        </li>
      ))}
    </ul>
  );
}

function Shot({ caption }: { caption: string }) {
  return <figure className="addorg-shot" aria-label={`Screenshot placeholder: ${caption}`}><Icon name="camera" /><figcaption>Screenshot: {caption}</figcaption></figure>;
}

export default function AddOrg() {
  const [step, setStep] = useState(1);
  const [login, setLogin] = useState('aet-research');
  const [display, setDisplay] = useState('AET research');
  const [tried, setTried] = useState(false);
  const [outcome, setOutcome] = useState<Outcome>('none');
  const [demo, setDemo] = useState<unknown>('ok');
  const [copied, setCopied] = useState(false);
  const [done, setDone] = useState(false);
  const [confirmed, setConfirmed] = useState(false);
  const linkId = useId();

  useEffect(() => {
    const s = Number(new URLSearchParams(location.search).get('step'));
    if (s >= 1 && s <= 3) setStep(s);
  }, []);

  const loginValid = /^[a-zA-Z0-9](?:[a-zA-Z0-9-]{0,37}[a-zA-Z0-9])?$/.test(login.trim());
  const verified = outcome === 'ok';
  const org = login.trim() || 'the organization';

  const go = (n: number) => { setStep(n); window.scrollTo({ top: 0 }); };

  if (done) {
    return (
      <div className="container container--narrow page">
        <div className="page-head"><h1>{org} is active</h1></div>
        <Message severity="success" icon={<Icon name="circle-check" />}>
          {org} is linked and active. It starts in dry run: Lanyard reports access that bypasses the app but removes nothing until an organization admin switches enforcement on.
        </Message>
        <div className="cluster addorg-actions"><a href="platform-orgs.html" {...buttonAttributes()}>Back to organizations</a><a href="project-new.html" {...buttonAttributes({ variant: 'outlined', severity: 'secondary' })}>Create the first project</a></div>
      </div>
    );
  }

  return (
    <div className="container container--narrow page">
      <nav aria-label="Breadcrumb" className="platform-breadcrumb">
        <ol className="breadcrumb"><li><a href="platform-orgs.html">Organizations</a></li><li aria-current="page">Add organization</li></ol>
      </nav>
      <div className="page-head">
        <h1>Add an organization</h1>
        <p>Link an existing GitHub organization in three steps. The organization stays inactive until Lanyard has verified the installation of the GitHub App.</p>
      </div>

      <ol className="addorg-steps" aria-label="Steps">
        {STEPS.map((s, i) => (
          <li key={s} aria-current={step === i + 1 ? 'step' : undefined} data-done={step > i + 1 || undefined}>
            <span className="addorg-steps__num" aria-hidden="true">{step > i + 1 ? <Icon name="check" size="sm" /> : i + 1}</span>
            <span>{s}<span className="sr-only">{step > i + 1 ? ' (done)' : step === i + 1 ? ' (current step)' : ''}</span></span>
          </li>
        ))}
      </ol>

      {step === 1 && (
        <Card>
          <form className="stack" onSubmit={(e) => { e.preventDefault(); setTried(true); if (loginValid) go(2); }} noValidate>
            <h2>Which GitHub organization?</h2>
            <FormField label="GitHub organization name" required invalid={tried && !loginValid} error="Enter the name of the organization as it appears in its GitHub address, for example aet-research." hint={<>The name in the address: github.com/<strong>{org}</strong>. The organization must already exist on GitHub.</>}>
              <Input value={login} onChange={(e) => setLogin(e.target.value)} autoComplete="off" spellCheck={false} />
            </FormField>
            <FormField label="Display name" hint="Shown to students next to the projects. You can change it later.">
              <Input value={display} onChange={(e) => setDisplay(e.target.value)} />
            </FormField>
            <Message severity="info" icon={<Icon name="info-circle" />}>The entry is created as <strong>inactive</strong>. Nobody can request access in it until the installation is verified.</Message>
            <div className="cluster cluster--between">
              <a href="platform-orgs.html" {...buttonAttributes({ variant: 'text', severity: 'secondary' })}>Cancel</a>
              <Button type="submit">Create entry and continue</Button>
            </div>
          </form>
        </Card>
      )}

      {step === 2 && (
        <div className="stack-lg">
          <Card>
            <div className="stack">
              <h2>Send the installation link to the owner</h2>
              <p>Only an owner of <strong>{org}</strong> on GitHub can install the GitHub App. Send the owner this link and the instructions below, then verify.</p>
              <FormField label="Installation link for the owner" controlId={linkId}>
                <div className="addorg-link">
                  <Input id={linkId} readOnly value={APP_LINK} />
                  <Button variant="outlined" severity="secondary" icon={<Icon name="copy" />} onClick={() => setCopied(true)}>Copy link</Button>
                  <a href={`mailto:?subject=Install%20the%20Lanyard%20GitHub%20App%20in%20${org}&body=${encodeURIComponent(APP_LINK)}`} {...buttonAttributes({ variant: 'outlined', severity: 'secondary' })}><Icon name="mail" /> Send by email</a>
                </div>
              </FormField>
              {copied && <Message severity="success" icon={<Icon name="circle-check" />}>Link copied.</Message>}
            </div>
          </Card>

          <section aria-labelledby="owner-steps" className="addorg-owner">
            <div className="addorg-owner__head">
              <p className="addorg-owner__label"><Icon name="brand-github" size="sm" /> For the GitHub organization owner</p>
              <h2 id="owner-steps">Install the Lanyard GitHub App in {org}</h2>
              <p>Lanyard is the app of the AET group at TUM that gives students time-limited access to AET projects. It needs to be installed once. It takes about five minutes.</p>
            </div>
            <ol className="addorg-tutorial">
              <li>
                <h3>Open the link and sign in</h3>
                <p>Open the installation link while you are signed in to GitHub as an <strong>owner</strong> of {org}. If you are not an owner, GitHub offers to send a request to the owners instead. An owner then approves it by email.</p>
                <Shot caption="GitHub asks where to install the app" />
              </li>
              <li>
                <h3>Choose {org}</h3>
                <p>Select the organization {org}, not your personal account.</p>
              </li>
              <li>
                <h3>Select all repositories</h3>
                <p>Under "Repository access" choose <strong>All repositories</strong>. Lanyard changes access only on repositories that an organization admin maps to a project, but it has to see all of them to find access that bypasses the app.</p>
                <Shot caption="Repository access with All repositories selected" />
              </li>
              <li>
                <h3>Check the permissions and select Install</h3>
                <p>GitHub lists what the app may do. The app cannot read or change code, issues, pull requests or workflows.</p>
                <div className="platform-tablewrap addorg-perms" role="region" aria-label="Permissions of the GitHub App" tabIndex={0}>
                  <Table size="small">
                    <caption className="sr-only">Permissions of the Lanyard GitHub App</caption>
                    <thead><tr><th scope="col">Permission</th><th scope="col">Access</th><th scope="col">What Lanyard uses it for</th></tr></thead>
                    <tbody>
                      <tr><th scope="row">Organization: Members</th><td>Read and write</td><td>Invite people, manage the project teams, remove people when access ends</td></tr>
                      <tr><th scope="row">Repository: Administration</th><td>Read and write</td><td>Give the project teams their role on a repository, and remove access that bypasses the app</td></tr>
                      <tr><th scope="row">Repository: Metadata</th><td>Read</td><td>List repositories. GitHub requires this for every app</td></tr>
                    </tbody>
                  </Table>
                </div>
                <Shot caption="The permissions GitHub shows before you install" />
              </li>
              <li>
                <h3>Wait for the confirmation</h3>
                <p>After the installation GitHub sends you to a Lanyard page that says "Installation received". You do not need a Lanyard account. You can close the page.</p>
              </li>
            </ol>
            <div className="addorg-owner__checks">
              <h3>Settings in {org} that you should check</h3>
              <p className="muted small">Lanyard cannot change these. It reports them to the organization admins.</p>
              <ul className="platform-list">
                <li>Set the <strong>base permission</strong> for organization members to <strong>No permission</strong> (Settings, Member privileges).</li>
                <li>Do not allow members or repository admins to <strong>invite outside collaborators</strong>.</li>
                <li>Keep the number of organization owners small, and at least two. Owners always have full access, and Lanyard makes them the organization admins.</li>
              </ul>
            </div>
          </section>

          <Card>
            <div className="stack">
              <h2>Verify the installation</h2>
              <p>Lanyard asks GitHub and checks four things. Verification also runs on its own when GitHub reports the installation, so you can close this page and come back.</p>
              <CheckList outcome={outcome} login={org} />
              {outcome === 'none' && <Message severity="warn" icon={<Icon name="hourglass" />}>Not verified yet. {org} stays inactive.</Message>}
              {outcome === 'ok' && <Message severity="success" icon={<Icon name="circle-check" />}>The installation is verified. {org} can become active.</Message>}
              {outcome !== 'none' && outcome !== 'ok' && <Message severity="error" icon={<Icon name="circle-x" />}>The installation is not complete. {org} stays inactive. Fix the failed check, then verify again.</Message>}
              <div className="addorg-verify">
                <Button icon={<Icon name="refresh" />} onClick={() => setOutcome(demo as Outcome)}>Verify installation</Button>
                <FormField label="Result to show (mockup only)" className="addorg-demo" hint="In the real app Lanyard shows what GitHub reports.">
                  <Select aria-label="Result to show (mockup only)" options={OUTCOMES} optionLabel="label" optionValue="value" value={demo} onChange={setDemo} />
                </FormField>
              </div>
            </div>
          </Card>

          <div className="cluster cluster--between">
            <Button variant="outlined" severity="secondary" onClick={() => go(1)}>Back</Button>
            <div className="cluster">
              <a href="platform-orgs.html" {...buttonAttributes({ variant: 'text', severity: 'secondary' })}>Save and finish later</a>
              <Button disabled={!verified} aria-describedby="verify-hint" onClick={() => go(3)}>Continue</Button>
            </div>
          </div>
          {!verified && <p id="verify-hint" className="small muted addorg-hint"><Icon name="lock" size="sm" /> Continue is available after the installation is verified.</p>}
        </div>
      )}

      {step === 3 && (
        <div className="stack-lg">
          <Message severity="success" icon={<Icon name="circle-check" />}>The GitHub App is installed in {org} and verified. The organization is ready to become active.</Message>
          <Card>
            <div className="stack">
              <h2>The organization admins of {org}</h2>
              <p className="muted">Lanyard read the owners of {org} from GitHub. The owners are the organization admins: maintainers of every project in the organization, and they appoint its maintainers. They have no end date. To change them, change the owners on GitHub; Lanyard reads them again every night.</p>
              <ul className="addorg-admins" aria-label={`Owners of ${org} read from GitHub`}>
                {READ_OWNERS.map((a) => (
                  <li key={a.gh}>
                    <PlatformPerson name={a.name} sub={`@${a.gh}, TUM ID ${a.tum}`} />
                    <Tag severity="success"><Icon name="circle-check" size="sm" /> Owner on GitHub</Tag>
                  </li>
                ))}
              </ul>
              <p className="small muted">An owner without a Lanyard account is listed too, and becomes an organization admin in Lanyard after signing in and linking that GitHub account. Projects are created next, by a platform admin.</p>
            </div>
          </Card>
          <div className="addorg-confirm">
            <Checkbox id="confirm-org" checked={confirmed} onChange={setConfirmed} />
            <label htmlFor="confirm-org">I understand that the organization starts in dry run: Lanyard reports access that bypasses the app and removes nothing until its admins switch enforcement on.</label>
          </div>
          <div className="cluster cluster--between">
            <Button variant="outlined" severity="secondary" onClick={() => go(2)}>Back</Button>
            <Button disabled={!confirmed} onClick={() => setDone(true)}>Activate organization</Button>
          </div>
        </div>
      )}
    </div>
  );
}
