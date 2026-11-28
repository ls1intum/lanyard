import { useState, type ReactNode } from 'react';
import { Button, Checkbox, Message, Select, Tab, TabList, TabPanel, TabPanels, Table, Tabs, Tag, ToggleSwitch, useConfirm } from '@tumaet/ui-react';
import type { PageMeta } from '../pages';
import { Icon } from '../icons';
import { fmt, plural } from '../components/dates';
import {
  CHECK_RESOURCES, CLEANUP, CLEANUP_MODE, EXEMPTIONS, FINDINGS, KIND_LABEL, LAST_RUN, ORG,
  type CheckResource, type CleanupPerson, type Exemption, type Finding, type FindingKind,
} from '../components/org-data';
import { OrgConfirmScope, OrgEnds, OrgPerson, OrgStatus } from '../components/org-ui';
import { OrgExemptionDialog } from '../components/org-exemption-dialog';

export const meta: PageMeta = {
  title: 'Access checks for ls1intum',
  role: 'orgadmin',
  current: 'manage',
  side: 'org',
  sideActive: 'enforcement',
  description: 'Checks that GitHub access in ls1intum matches Lanyard: dry run, findings, exemptions and manual cleanup.',
};

const RUNS = [
  { at: '21 October 2026, 03:00', mode: 'Enforcing', found: 8, removed: 4 },
  { at: '20 October 2026, 03:00', mode: 'Enforcing', found: 0, removed: 0 },
  { at: '19 October 2026, 03:00', mode: 'Enforcing', found: 1, removed: 1 },
];

function ActionTag({ f, dry }: { f: Finding; dry: boolean }) {
  switch (f.action) {
    case 'removed':
      return <Tag severity="success" size="sm" className="org-tag"><Icon name="circle-check" size="sm" /> Removed</Tag>;
    case 'proposed':
      return dry
        ? <Tag severity="info" size="sm" className="org-tag"><Icon name="info-circle" size="sm" /> Would be removed (dry run)</Tag>
        : <Tag severity="warn" size="sm" className="org-tag"><Icon name="clock" size="sm" /> Will be removed at the next check</Tag>;
    case 'report':
      return <Tag severity="info" size="sm" className="org-tag"><Icon name="info-circle" size="sm" /> Only reported</Tag>;
    case 'exempt':
      return <Tag severity="secondary" size="sm" className="org-tag"><Icon name="shield-lock" size="sm" /> Exempt</Tag>;
    default:
      return <Tag severity="secondary" size="sm" className="org-tag"><Icon name="lock" size="sm" /> Check is off</Tag>;
  }
}

function Facts({ rows }: { rows: Array<[string, ReactNode]> }) {
  return (
    <dl className="enf-facts">
      {rows.map(([k, v]) => (
        <div key={k}><dt className="small muted">{k}</dt><dd>{v}</dd></div>
      ))}
    </dl>
  );
}

function Enforcement() {
  const confirm = useConfirm();
  const [dry, setDry] = useState(false);
  const [running, setRunning] = useState(false);
  const [status, setStatus] = useState<ReactNode>('');
  const [findings, setFindings] = useState<Finding[]>(FINDINGS);
  const [kind, setKind] = useState<string>('all');
  const [resources, setResources] = useState<CheckResource[]>(CHECK_RESOURCES);
  const [exemptions, setExemptions] = useState<Exemption[]>(EXEMPTIONS);
  const [adding, setAdding] = useState(false);
  const [cleanup, setCleanup] = useState<CleanupPerson[]>(CLEANUP);
  const [picked, setPicked] = useState<string[]>([]);

  const pending = findings.filter((f) => f.action === 'proposed').length;
  const shown = findings.filter((f) => kind === 'all' || f.kind === kind);
  const kinds = [{ value: 'all', label: 'All kinds' }, ...(Object.keys(KIND_LABEL) as FindingKind[]).map((k) => ({ value: k, label: KIND_LABEL[k] }))];

  const switchMode = async (nextDry: boolean) => {
    if (!nextDry) {
      const ok = await confirm({
        header: 'Switch enforcement on?',
        message: (
          <>
            At the next check, on {LAST_RUN.next}, Lanyard removes all access that does not come through a project team. Right now that is {plural(pending, 'finding')}, and each removal is written to the audit log.
            Exempt legacy teams and people are skipped, and so are teams with the check switched off and their members.
          </>
        ),
        acceptLabel: 'Switch enforcement on',
        rejectLabel: 'Keep dry run',
        icon: <Icon name="shield-check" />,
      });
      if (!ok) return;
      setStatus('Enforcement is on. The next check removes unmanaged access.');
    } else {
      setStatus('Dry run is on. The next checks only report and change nothing on GitHub.');
    }
    setDry(nextDry);
  };

  const runNow = () => {
    setRunning(true);
    setStatus('');
    setTimeout(() => {
      setRunning(false);
      if (dry) {
        setStatus(`Dry run finished. ${plural(pending, 'finding')} would be removed. Nothing was changed on GitHub.`);
      } else {
        setFindings((fs) => fs.map((f) => (f.action === 'proposed' ? { ...f, action: 'removed' as const } : f)));
        setStatus(`Check finished. ${plural(pending, 'access', 'accesses')} removed and written to the audit log.`);
      }
    }, 900);
  };

  const toggleResource = async (r: CheckResource, on: boolean) => {
    if (!on) {
      const ok = await confirm({
        header: `Turn the check off for ${r.team}?`,
        message: <>Lanyard then ignores the team {r.team} and its members. Other access on the same repositories is still checked. Use this only for a service account or a bot team. The change is written to the audit log.</>,
        acceptLabel: 'Turn check off',
        rejectLabel: 'Cancel',
        acceptSeverity: 'danger',
        icon: <Icon name="alert-triangle" />,
      });
      if (!ok) return;
    }
    setResources((rs) => rs.map((x) => (x.id === r.id ? { ...x, on } : x)));
    setStatus(`The check for ${r.team} is ${on ? 'on' : 'off'}.`);
  };

  const removeExemption = async (x: Exemption) => {
    const ok = await confirm({
      header: `End the exemption for ${x.subject}?`,
      message: <>{x.subject} loses the exemption now. If it has access that does not come through a project team, Lanyard {dry ? 'reports it' : 'removes it'} at the next check.</>,
      acceptLabel: 'End exemption',
      rejectLabel: 'Keep it',
      acceptSeverity: 'danger',
    });
    if (!ok) return;
    setExemptions((xs) => xs.filter((e) => e.id !== x.id));
    setStatus(`The exemption for ${x.subject} ended.`);
  };

  const removeFromOrg = async (people: CleanupPerson[]) => {
    const ok = await confirm({
      header: `Remove ${plural(people.length, 'person', 'people')} from ${ORG}?`,
      message: <>{people.map((p) => p.name).join(', ')} will be removed from the GitHub organization. They have no project membership any more. They can request access again at any time.</>,
      acceptLabel: 'Remove from organization',
      rejectLabel: 'Cancel',
      acceptSeverity: 'danger',
    });
    if (!ok) return;
    const ids = people.map((p) => p.id);
    setCleanup((c) => c.filter((p) => !ids.includes(p.id)));
    setPicked((s) => s.filter((id) => !ids.includes(id)));
    setStatus(`${plural(people.length, 'person', 'people')} removed from ${ORG}. Written to the audit log.`);
  };

  return (
    <div className="container page">
      <div className="page-head">
        <h1>Access checks for {ORG}</h1>
        <p>Lanyard is the only way to get access to the repositories of a project. Every day it compares GitHub with the approved access and removes everything else. Each removal is logged.</p>
      </div>

      <OrgStatus onDismiss={() => setStatus('')}>{status}</OrgStatus>

      <section aria-labelledby="enf-mode" className="enf-top">
        <div className="enf-card">
          <h2 id="enf-mode">Mode</h2>
          <div className="enf-switch">
            <ToggleSwitch id="enf-dry" checked={dry} onChange={(v) => void switchMode(v)} />
            <label htmlFor="enf-dry"><strong>Dry run</strong></label>
            <Tag severity={dry ? 'info' : 'success'} size="sm" className="org-tag">
              <Icon name={dry ? 'info-circle' : 'shield-check'} size="sm" /> {dry ? 'Only reports' : 'Enforcing'}
            </Tag>
          </div>
          <p className="small muted">{dry ? 'Lanyard reports problems and removes nothing.' : 'Lanyard removes unmanaged access.'} Every new organization starts in dry run until an org admin switches enforcement on. {ORG} switched it on on 5 October 2026.</p>
          <div className="cluster">
            <Button icon={<Icon name="refresh" />} loading={running} onClick={runNow}>{dry ? 'Run dry run now' : 'Run check now'}</Button>
            <span className="small muted">Next automatic check: {LAST_RUN.next}</span>
          </div>
        </div>

        <div className="enf-card">
          <h2 id="enf-last">Last run</h2>
          <Facts
            rows={[
              ['Started', LAST_RUN.when],
              ['Mode', 'Enforcing'],
              ['Findings', String(LAST_RUN.found)],
              ['Removed', String(LAST_RUN.removed)],
              ['Only reported', String(LAST_RUN.reported)],
              ['Exempt or switched off', `${LAST_RUN.exempt} exempt, ${LAST_RUN.skipped} skipped`],
            ]}
          />
          {pending > 0 && <p className="small"><Icon name="clock" size="sm" /> {plural(pending, 'finding')} came in after this run, through a GitHub notice.</p>}
        </div>
      </section>

      <Tabs defaultValue="findings" className="enf-tabs">
        <TabList aria-label="Access check sections">
          <Tab value="findings">Findings ({findings.length})</Tab>
          <Tab value="resources">Resources ({resources.length})</Tab>
          <Tab value="legacy">Legacy exemptions ({exemptions.length})</Tab>
          <Tab value="cleanup">Manual cleanup{CLEANUP_MODE === 'manual' ? ` (${cleanup.length})` : ''}</Tab>
        </TabList>
        <TabPanels>
          <TabPanel value="findings">
            <div className="org-section-head">
              <h2>Latest findings</h2>
              <Select options={kinds} optionLabel="label" optionValue="value" value={kind} onChange={(v) => setKind((v as string) ?? 'all')} aria-label="Filter by kind" />
            </div>
            <p className="section__hint">What Lanyard found on GitHub that does not come through a project team, and what it did or will do about it.</p>
            <div className="org-tablewrap">
              <Table className="org-table" aria-label="Latest findings">
                <thead>
                  <tr><th scope="col">Kind</th><th scope="col">Repository</th><th scope="col">Who or what</th><th scope="col">Action</th></tr>
                </thead>
                <tbody>
                  {shown.map((f) => (
                    <tr key={f.id}>
                      <th scope="row"><OrgPerson name={KIND_LABEL[f.kind]} note={f.project} /></th>
                      <td data-label="Repository"><code>{f.repo}</code></td>
                      <td data-label="Who or what"><OrgPerson name={f.who} note={f.detail} /></td>
                      <td data-label="Action"><ActionTag f={f} dry={dry} /></td>
                    </tr>
                  ))}
                  {shown.length === 0 && <tr><td colSpan={4}>No findings of this kind.</td></tr>}
                </tbody>
              </Table>
            </div>
            <p className="org-note"><Icon name="info-circle" size="sm" /> The organization base permission and organization owners can only be changed on GitHub by an org owner. Lanyard reports them and does not change them.</p>

            <h2 className="enf-sub">Earlier checks</h2>
            <div className="org-tablewrap">
              <Table className="org-table" aria-label="Earlier checks">
                <thead><tr><th scope="col">Started</th><th scope="col">Mode</th><th scope="col">Findings</th><th scope="col">Removed</th></tr></thead>
                <tbody>
                  {RUNS.map((r) => (
                    <tr key={r.at}><th scope="row">{r.at}</th><td data-label="Mode">{r.mode}</td><td data-label="Findings">{r.found}</td><td data-label="Removed">{r.removed}</td></tr>
                  ))}
                </tbody>
              </Table>
            </div>
          </TabPanel>

          <TabPanel value="resources">
            <h2>Check per resource</h2>
            <p className="section__hint">Switch the check off for a single resource, for example a bot team or a service account. Lanyard then ignores only that team and its members. Other access on the same repositories, such as direct collaborators or other teams, is still checked. Use it rarely.</p>
            <div className="org-tablewrap">
              <Table className="org-table" aria-label="Check per resource">
                <thead>
                  <tr><th scope="col">Resource</th><th scope="col">Project</th><th scope="col">Role on repositories</th><th scope="col">Check</th></tr>
                </thead>
                <tbody>
                  {resources.map((r) => (
                    <tr key={r.id}>
                      <th scope="row"><OrgPerson name={r.team} note={r.kind} /></th>
                      <td data-label="Project">{r.project}</td>
                      <td data-label="Role on repositories">{r.role} on {plural(r.repos, 'repository', 'repositories')}</td>
                      <td data-label="Check">
                        <span className="enf-switch">
                          <ToggleSwitch aria-label={`Access check for ${r.team}`} checked={r.on} onChange={(v) => void toggleResource(r, v)} />
                          <span aria-hidden="true">{r.on ? 'On' : 'Off'}</span>
                        </span>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </Table>
            </div>
          </TabPanel>

          <TabPanel value="legacy">
            <div className="org-section-head">
              <h2>Legacy exemptions</h2>
              <Button severity="secondary" icon={<Icon name="plus" />} onClick={() => setAdding(true)}>Add exemption</Button>
            </div>
            <p className="section__hint">Existing members are not imported. Exempt teams and people keep their old access until the end date, so everyone has time to request access in Lanyard. Every exemption ends on its own.</p>
            <div className="org-tablewrap">
              <Table className="org-table" aria-label="Legacy exemptions">
                <thead>
                  <tr><th scope="col">Team or person</th><th scope="col">Applies to</th><th scope="col">Ends</th><th scope="col">Added by</th><th scope="col"><span className="sr-only">Actions</span></th></tr>
                </thead>
                <tbody>
                  {exemptions.map((x) => (
                    <tr key={x.id}>
                      <th scope="row"><OrgPerson name={x.subject} note={`${x.type}. ${x.reason}`} /></th>
                      <td data-label="Applies to"><code>{x.scope}</code></td>
                      <td data-label="Ends"><OrgEnds end={x.end} /></td>
                      <td data-label="Added by"><OrgPerson name={x.by} note={fmt(x.added)} /></td>
                      <td data-label="" className="org-actions">
                        <Button size="small" variant="text" severity="danger" aria-label={`End the exemption for ${x.subject}`} icon={<Icon name="trash" />} onClick={() => void removeExemption(x)}>End</Button>
                      </td>
                    </tr>
                  ))}
                  {exemptions.length === 0 && <tr><td colSpan={5}>No exemptions. All access outside the project teams is handled by the checks.</td></tr>}
                </tbody>
              </Table>
            </div>
          </TabPanel>

          <TabPanel value="cleanup">
            <h2>Manual cleanup</h2>
            {CLEANUP_MODE === 'manual' ? (
              <>
                <p className="section__hint">{ORG} uses manual cleanup. These people are in the GitHub organization but have no project membership any more. Lanyard does not remove them by itself. <a href="org-settings.html">Change the cleanup mode</a>.</p>
                <div className="org-tablewrap">
                  <Table className="org-table" aria-label="People without a project membership">
                    <thead>
                      <tr>
                        <th scope="col"><span className="sr-only">Select</span></th>
                        <th scope="col">Person</th><th scope="col">Last project</th><th scope="col">Membership ended</th><th scope="col"><span className="sr-only">Actions</span></th>
                      </tr>
                    </thead>
                    <tbody>
                      {cleanup.map((p) => (
                        <tr key={p.id}>
                          <td data-label="">
                            <Checkbox aria-label={`Select ${p.name}`} checked={picked.includes(p.id)} onChange={(v) => setPicked((s) => (v ? [...s, p.id] : s.filter((i) => i !== p.id)))} />
                          </td>
                          <th scope="row"><OrgPerson name={p.name} tum={p.tum} note={p.gh} /></th>
                          <td data-label="Last project">{p.project}</td>
                          <td data-label="Membership ended">{fmt(p.ended)}</td>
                          <td data-label="" className="org-actions">
                            <Button size="small" variant="outlined" severity="danger" aria-label={`Remove ${p.name} from the organization`} onClick={() => void removeFromOrg([p])}>Remove</Button>
                          </td>
                        </tr>
                      ))}
                      {cleanup.length === 0 && <tr><td colSpan={5}>Nobody is waiting. Everyone in the organization has a project membership.</td></tr>}
                    </tbody>
                  </Table>
                </div>
                <div className="cluster enf-bulk">
                  <Button severity="danger" disabled={picked.length === 0} onClick={() => void removeFromOrg(cleanup.filter((p) => picked.includes(p.id)))}>Remove selected from organization</Button>
                  <span className="small muted">{picked.length ? `${plural(picked.length, 'person', 'people')} selected` : 'Select people to remove several at once.'}</span>
                </div>
              </>
            ) : (
              <Message severity="info" icon={<Icon name="info-circle" />}>{ORG} removes people automatically when their last project membership ends. There is no list. <a href="org-settings.html">Change the cleanup mode</a>.</Message>
            )}
          </TabPanel>
        </TabPanels>
      </Tabs>

      {adding && (
        <OrgExemptionDialog
          onClose={() => setAdding(false)}
          onAdd={(x) => {
            setExemptions((xs) => [...xs, x]);
            setAdding(false);
            setStatus(`Exemption added for ${x.subject} until ${fmt(x.end)}. Written to the audit log.`);
          }}
        />
      )}
    </div>
  );
}

export default function EnforcementPage() {
  return <OrgConfirmScope><Enforcement /></OrgConfirmScope>;
}
