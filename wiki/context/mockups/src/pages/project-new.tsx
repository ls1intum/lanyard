import { useState, type ReactNode } from 'react';
import { Button, Checkbox, Chip, DatePicker, FormField, Input, Message, MultiSelect, Panel, RadioButton, RadioGroup, Table, Tag, Textarea, ToggleSwitch, buttonAttributes, useConfirm } from '@tumaet/ui-react';
import type { PageMeta } from '../pages';
import { Icon } from '../icons';
import { addDays, addMonths, daysBetween, day, fmt, MAX_END, plural, TODAY } from '../components/dates';
import { EXISTING_TEAMS, ORG, PROJECTS, REPOS } from '../components/org-data';
import { OrgConfirmScope } from '../components/org-ui';

export const meta: PageMeta = {
  title: 'New project in ls1intum',
  role: 'platform',
  current: 'manage',
  side: 'platform',
  sideActive: 'orgs',
  description: 'A platform admin creates a project: repositories, GitHub teams, first maintainer and resources.',
};

const KNOWN: Record<string, string> = Object.fromEntries([
  ...PROJECTS.flatMap((p) => p.maintainers.map((m) => [m.tum, m.name] as const)),
  ['ge98def', 'Sophie Krause'],
]);
const LEGACY_END = day(2027, 1, 31);
const repoOptions = REPOS.map((r) => ({ value: r.name, label: r.name }));
const slugOf = (s: string) => s.trim().toLowerCase().replace(/[^a-z0-9]+/g, '-').replace(/^-|-$/g, '');

function NewProject() {
  const confirm = useConfirm();
  const [name, setName] = useState('Apollon');
  const [desc, setDesc] = useState('UML modelling editor for teaching, used in Artemis.');
  const [repos, setRepos] = useState<string[]>(['ls1intum/Apollon', 'ls1intum/apollon-server', 'ls1intum/iris-docs']);
  const [seen, setSeen] = useState(false);
  const [takeover, setTakeover] = useState<string | null>(null);
  const [tum, setTum] = useState('ga22jkl');
  const [end, setEnd] = useState<Date | null>(day(2027, 4, 21));
  const [open, setOpen] = useState(false);
  const [tried, setTried] = useState(false);
  const [created, setCreated] = useState(false);

  const slug = slugOf(name);
  const studentTeam = `${slug || 'project'}-developers`;
  const maintTeam = `${slug || 'project'}-maintainers`;
  const existing = EXISTING_TEAMS[studentTeam];
  const picked = REPOS.filter((r) => repos.includes(r.name));
  const shared = picked.filter((r) => r.mappedIn);
  const others = picked.filter((r) => r.other);
  const affected = others.reduce((n, r) => n + (r.other?.people ?? 0), 0);

  const errors = {
    name: name.trim() ? '' : 'Enter a project name.',
    repos: repos.length ? '' : 'Choose at least one repository.',
    seen: affected > 0 && !seen ? `Confirm that you have seen who loses access.` : '',
    takeover: existing && !takeover ? 'Choose what happens to the existing team.' : '',
    tum: /^[a-z]{2}\d{2}[a-z]{3}$/.test(tum.trim()) ? '' : 'Enter a TUM ID like ga22jkl.',
    end: !end ? 'Choose an end date.' : daysBetween(TODAY, end) < 1 ? 'The end date must be in the future.' : end > MAX_END ? `The end date can be at most ${fmt(MAX_END)}.` : '',
  };
  const errorList = Object.values(errors).filter(Boolean);
  const maintainerName = KNOWN[tum.trim().toLowerCase()];

  const submit = async () => {
    setTried(true);
    if (errorList.length) return;
    const ok = await confirm({
      header: `Create the project ${name.trim()}?`,
      message: (
        <>
          Lanyard does this on GitHub now: {existing ? (takeover === 'take' ? `takes over the team ${studentTeam}` : `creates a new developers team next to the legacy team ${studentTeam}`) : `creates the team ${studentTeam}`} and creates {maintTeam}, then gives the teams Write and Maintain on {plural(repos.length, 'repository', 'repositories')}.
          {affected > 0 && <> {plural(affected, 'person', 'people')} with other access to these repositories are affected: the access checks remove that access.</>}
          {' '}{maintainerName ?? tum} becomes maintainer until {end ? fmt(end) : ''}.
        </>
      ),
      acceptLabel: 'Create project',
      rejectLabel: 'Go back',
      icon: <Icon name="folders" />,
    });
    if (ok) {
      setCreated(true);
      window.scrollTo?.({ top: 0 });
    }
  };

  const show = (msg: string) => tried && !!msg;
  const diff: Array<[string, string, string]> = existing
    ? [
        ['Members', `${existing.members.length} people`, takeover === 'legacy' ? 'The old team keeps its members. A new team starts empty.' : 'Nobody until they request access. The people who are not approved are removed from the team.'],
        ['Role on the repositories', `${existing.role} on ${existing.repos} repositories`, 'Write on all mapped repositories'],
        ['Visibility', existing.visibility, 'Closed (every organization member sees the members anyway)'],
      ]
    : [];

  if (created) {
    return (
      <div className="container container--narrow page">
        <div className="page-head">
          <h1>Project {name.trim()} created</h1>
          <p>Requests are switched {open ? 'on' : 'off'}. You can change this in the project settings.</p>
        </div>
        <div role="status">
          <Message severity="success" role="none" icon={<Icon name="circle-check" />}>
            {name.trim()} is set up in {ORG}: the teams {studentTeam} and {maintTeam} have access to {plural(repos.length, 'repository', 'repositories')}. {maintainerName ?? tum} is maintainer until {end ? fmt(end) : ''}. The audit log has the entry.
          </Message>
        </div>
        <div className="cluster pn-done">
          <a href="project-settings.html" {...buttonAttributes()}>Open project settings</a>
          <a href="platform-orgs.html" {...buttonAttributes({ variant: 'outlined', severity: 'secondary' })}>Back to organizations</a>
        </div>
      </div>
    );
  }

  return (
    <div className="container container--narrow page">
      <nav aria-label="Breadcrumb">
        <ol className="breadcrumb"><li><a href="platform-orgs.html">Organizations</a></li><li>{ORG}</li><li aria-current="page">New project</li></ol>
      </nav>
      <div className="page-head">
        <h1>New project</h1>
        <p>A project belongs to {ORG}, maps to one or more of its repositories and has two GitHub teams: developers and maintainers. Platform admins create and set up projects; the organization admins of {ORG} then appoint maintainers.</p>
      </div>

      {tried && errorList.length > 0 && (
        <Message severity="error" icon={<Icon name="alert-triangle" />} className="pn-errors">
          <strong>{plural(errorList.length, 'thing needs', 'things need')} your attention:</strong>
          <ul>{errorList.map((e) => <li key={e}>{e}</li>)}</ul>
        </Message>
      )}

      <form className="stack-lg" noValidate onSubmit={(e) => { e.preventDefault(); void submit(); }}>
        <section className="pn-card" aria-labelledby="pn-project">
          <h2 id="pn-project">1. Project</h2>
          <div className="pn-fields">
            <FormField label="Name" required invalid={show(errors.name)} error={errors.name} hint="Developers see the name in the list of projects.">
              <Input value={name} onChange={(e) => setName(e.target.value)} required />
            </FormField>
            <FormField label="Short description" hint="What do developers work on in this project? Everyone sees this, also before signing in.">
              <Textarea rows={3} value={desc} onChange={(e) => setDesc(e.target.value)} />
            </FormField>
          </div>
        </section>

        <section className="pn-card" aria-labelledby="pn-repos">
          <h2 id="pn-repos">2. Repositories</h2>
          <p className="section__hint">The developers team gets Write and the maintainers team gets Maintain on every repository you choose. You can change the mapping later.</p>
          <FormField label="Repositories of ls1intum" controlId="pn-repos-select" required invalid={show(errors.repos)} error={errors.repos}>
            <MultiSelect
              id="pn-repos-select"
              options={repoOptions}
              optionLabel="label"
              optionValue="value"
              value={repos}
              onChange={(v) => setRepos(v as string[])}
              placeholder="Choose repositories"
              maxSelectedLabels={2}
              aria-invalid={show(errors.repos)}
              renderOption={(o) => {
                const r = REPOS.find((x) => x.name === (o as { value: string }).value);
                return <span>{r?.name}{r?.mappedIn ? <span className="small muted"> (mapped in {r.mappedIn.project})</span> : null}</span>;
              }}
            />
          </FormField>
          {repos.length > 0 && (
            <ul className="pn-chips" aria-label="Chosen repositories">
              {repos.map((r) => (
                <li key={r}><Chip removable removeLabel={`Remove ${r}`} onRemove={() => setRepos(repos.filter((x) => x !== r))}>{r}</Chip></li>
              ))}
            </ul>
          )}
          {shared.map((r) => (
            <Message key={r.name} severity="warn" icon={<Icon name="alert-triangle" />} className="org-msg">
              <strong>{r.name} is already mapped in {r.mappedIn!.project}.</strong> The {plural(r.mappedIn!.students, 'student')} of {r.mappedIn!.project} keep their access, and the students of this project get access to it as well. Remove it from the list if that is not what you want.
            </Message>
          ))}
          {affected > 0 && (
            <Message severity="warn" icon={<Icon name="alert-triangle" />} className="org-msg">
              <strong>{plural(affected, 'person', 'people')} would lose access.</strong> They can reach these repositories in a way that does not come through the two project teams:
              <ul className="pn-list">
                {others.map((r) => <li key={r.name}>{r.other!.what} on <code>{r.name}</code></li>)}
              </ul>
              Once the repositories are mapped, the <a href="enforcement.html">access checks</a> remove this access. Exempt legacy teams and people are skipped. The checks of {ORG} are running, so this happens at the next check.
              <div className="pn-confirm">
                <Checkbox id="pn-seen" checked={seen} onChange={setSeen} invalid={show(errors.seen)} />
                <label htmlFor="pn-seen">I have seen who is affected.</label>
              </div>
            </Message>
          )}
        </section>

        <section className="pn-card" aria-labelledby="pn-teams">
          <h2 id="pn-teams">3. GitHub teams</h2>
          <p className="section__hint">Lanyard creates the two teams. If a team with the name already exists, Lanyard links it and takes over its members, after you have seen the difference.</p>
          <ul className="pn-teams">
            <li><Icon name="users" /> <code>{ORG}/{studentTeam}</code> {existing ? <Tag severity="warn" size="sm" className="org-tag"><Icon name="alert-triangle" size="sm" /> Exists on GitHub</Tag> : <Tag severity="info" size="sm" className="org-tag"><Icon name="plus" size="sm" /> Will be created</Tag>}</li>
            <li><Icon name="users" /> <code>{ORG}/{maintTeam}</code> <Tag severity="info" size="sm" className="org-tag"><Icon name="plus" size="sm" /> Will be created</Tag></li>
          </ul>

          {existing && (
            <div className="pn-takeover" role="group" aria-labelledby="pn-takeover-h">
              <h3 id="pn-takeover-h">Review the existing team {studentTeam}</h3>
              <div className="org-tablewrap">
                <Table className="org-table" aria-label={`Differences for ${studentTeam}`}>
                  <thead><tr><th scope="col">What</th><th scope="col">On GitHub now</th><th scope="col">After the takeover</th></tr></thead>
                  <tbody>
                    {diff.map(([k, a, b]) => (
                      <tr key={k}><th scope="row">{k}</th><td data-label="On GitHub now">{a}</td><td data-label="After the takeover">{b}</td></tr>
                    ))}
                  </tbody>
                </Table>
              </div>
              <Panel header={`The ${existing.members.length} members today`} toggleable defaultCollapsed>
                <ul className="pn-chips" aria-label="Current members">
                  {existing.members.map((m) => <li key={m}><Chip>{m}</Chip></li>)}
                </ul>
              </Panel>
              <div>
                <p id="pn-takeover-q"><strong>What should happen to this team?</strong> <span aria-hidden="true">*</span></p>
                <RadioGroup aria-labelledby="pn-takeover-q" aria-required="true" value={takeover} onChange={(v) => setTakeover(String(v))} className="pn-radios">
                  <div className="pn-radio">
                    <RadioButton id="pn-take" value="take" />
                    <label htmlFor="pn-take"><strong>Take over the team</strong><span className="small muted pn-radio__text">I have seen the differences. Lanyard manages the members from now on. People who have no approved membership are removed.</span></label>
                  </div>
                  <div className="pn-radio">
                    <RadioButton id="pn-legacy" value="legacy" />
                    <label htmlFor="pn-legacy"><strong>Keep it as a legacy team until {fmt(LEGACY_END)}</strong><span className="small muted pn-radio__text">The old team is exempt from the access checks until then (<a href="enforcement.html">legacy exemption</a>). Lanyard creates a new developers team with the name {studentTeam}-2.</span></label>
                  </div>
                </RadioGroup>
                {show(errors.takeover) && <p className="pn-error" role="alert"><Icon name="alert-triangle" size="sm" /> {errors.takeover}</p>}
              </div>
            </div>
          )}
        </section>

        <section className="pn-card" aria-labelledby="pn-maint">
          <h2 id="pn-maint">4. First maintainer</h2>
          <p className="section__hint">Every project needs a maintainer. The appointment has an end date of at most 12 months. The organization admins of {ORG}, its owners on GitHub, are maintainers of every project anyway and can appoint more people later.</p>
          <div className="pn-fields pn-fields--row">
            <FormField label="TUM ID" required invalid={show(errors.tum)} error={errors.tum} hint={maintainerName ? `${maintainerName}. The person can be appointed before their first sign-in.` : 'The person can be appointed before their first sign-in.'}>
              <Input value={tum} onChange={(e) => setTum(e.target.value)} autoComplete="off" required />
            </FormField>
            <FormField label="Appointment ends on" controlId="pn-end" required invalid={show(errors.end)} error={errors.end} hint={`At most ${fmt(MAX_END)}`}>
              <DatePicker id="pn-end" dateOnly value={end} onChange={setEnd} min={addDays(TODAY, 1)} max={MAX_END} aria-invalid={show(errors.end)} aria-required />
            </FormField>
          </div>
          <div className="cluster pn-presets" role="group" aria-label="Quick choices for the end date">
            {[1, 6, 12].map((m) => <Button key={m} size="small" variant="outlined" severity="secondary" onClick={() => setEnd(addMonths(TODAY, m))}>{m === 1 ? '1 month' : `${m} months`}</Button>)}
          </div>
        </section>

        <section className="pn-card" aria-labelledby="pn-res">
          <h2 id="pn-res">5. Resources</h2>
          <p className="section__hint">A project has resources. A person who is approved is added to all of them, and removed again when the access ends. The first release has one kind, the GitHub team.</p>
          <div className="org-tablewrap">
            <Table className="org-table" aria-label="Resources of the new project">
              <thead><tr><th scope="col">Kind</th><th scope="col">Name</th><th scope="col">Role on the repositories</th><th scope="col">Status</th></tr></thead>
              <tbody>
                <tr>
                  <th scope="row">GitHub team</th>
                  <td data-label="Name"><code>{ORG}/{studentTeam}</code></td>
                  <td data-label="Role on the repositories">Write</td>
                  <td data-label="Status">{existing ? (takeover === 'take' ? 'Taken over' : takeover === 'legacy' ? 'New team, old one is legacy' : 'Exists, you decide above') : 'Will be created'}</td>
                </tr>
                <tr>
                  <th scope="row">GitHub team</th>
                  <td data-label="Name"><code>{ORG}/{maintTeam}</code></td>
                  <td data-label="Role on the repositories">Maintain</td>
                  <td data-label="Status">Will be created</td>
                </tr>
              </tbody>
            </Table>
          </div>
          <p className="org-note"><Icon name="info-circle" size="sm" /> Other kinds, such as Slack channels and Keycloak groups, can be added later.</p>
        </section>

        <section className="pn-card" aria-labelledby="pn-req">
          <h2 id="pn-req">6. Requests</h2>
          <div className="pn-switch">
            <ToggleSwitch id="pn-open" checked={open} onChange={setOpen} aria-describedby="pn-open-hint" />
            <label htmlFor="pn-open"><strong>Open for requests</strong></label>
          </div>
          <p id="pn-open-hint" className="small muted">People can only request access when the teams are set up, the project has a maintainer and this is on. You can switch it on later.</p>
        </section>

        <div className="cluster cluster--end">
          <a href="platform-orgs.html" {...buttonAttributes({ variant: 'text', severity: 'secondary' })}>Cancel</a>
          <Button type="submit" icon={<Icon name="plus" />}>Create project</Button>
        </div>
      </form>
    </div>
  );
}

export default function NewProjectPage(): ReactNode {
  return <OrgConfirmScope><NewProject /></OrgConfirmScope>;
}
