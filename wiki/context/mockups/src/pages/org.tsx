import { useMemo, useState } from 'react';
import { Card, Message, SelectButton, SortableColumnHeader, Table, Tag, buttonAttributes, type TableSortEvent } from '@tumaet/ui-react';
import type { PageMeta } from '../pages';
import { Icon } from '../icons';
import { daysBetween, TODAY } from '../components/dates';
import { ORG, ORG_ADMINS, OWNERS_READ, PROJECTS, type OrgProject } from '../components/org-data';
import { OrgEnds, OrgPerson, SOON_DAYS } from '../components/org-ui';

export const meta: PageMeta = {
  title: 'Projects in ls1intum',
  role: 'orgadmin',
  current: 'manage',
  side: 'org',
  sideActive: 'org',
  description: 'Projects, maintainers and organization admins (the owners on GitHub) of the ls1intum organization.',
};

const VIEWS = [{ value: 'cards', label: 'Cards' }, { value: 'table', label: 'Table' }];
const soon = (end: Date) => daysBetween(TODAY, end) <= SOON_DAYS;
const names = (p: OrgProject) => p.maintainers.map((m) => m.name).join(', ');

function Waiting({ n }: { n: number }) {
  return n ? (
    <Tag severity="info" size="sm" className="org-tag"><Icon name="hourglass" size="sm" /> {n} waiting</Tag>
  ) : (
    <span className="small muted">None waiting</span>
  );
}

function ProjectCard({ p }: { p: OrgProject }) {
  return (
    <Card
      className="org-card"
      header={<a href="project-settings.html">{p.name}</a>}
      subheader={<span className="org-card__state"><Icon name="circle-check" size="sm" /> Active, requests {p.requestsOpen ? 'open' : 'closed'}</span>}
      footer={
        <div className="org-card__foot">
          <Waiting n={p.waiting} />
          <a href="project-settings.html" {...buttonAttributes({ severity: 'secondary', size: 'small' })}>Open project</a>
        </div>
      }
    >
      <p className="small muted">{p.description}</p>
      <ul className="org-card__meta" aria-label={`Counts for ${p.name}`}>
        <li><Icon name="git-branch" size="sm" /> {p.repos.length} repositories</li>
        <li><Icon name="users" size="sm" /> {p.students} developers{p.invited ? `, ${p.invited} invited` : ''}</li>
      </ul>
      <p className="small"><span className="muted">Maintainers: </span>{names(p)}</p>
    </Card>
  );
}

export default function OrgPage() {
  const [view, setView] = useState<unknown>('cards');
  const [sort, setSort] = useState<TableSortEvent>({ field: 'name', order: 1 });
  const rows = useMemo(() => {
    const key = (p: OrgProject) => (sort.field === 'students' ? p.students : sort.field === 'waiting' ? p.waiting : sort.field === 'repos' ? p.repos.length : p.name);
    return [...PROJECTS].sort((a, b) => (key(a) < key(b) ? -1 : key(a) > key(b) ? 1 : 0) * sort.order);
  }, [sort]);
  const ending = PROJECTS.flatMap((p) => p.maintainers.filter((m) => soon(m.end)).map((m) => ({ ...m, project: p.name })));

  return (
    <div className="container page">
      <div className="page-head page-head--row">
        <div>
          <h1>Projects in {ORG}</h1>
          <p>The projects of the organization and who maintains them. You appoint the maintainers; platform admins create projects and map their repositories.</p>
        </div>
      </div>

      <section aria-labelledby="org-projects">
        <div className="org-section-head">
          <h2 id="org-projects">Projects</h2>
          <SelectButton options={VIEWS} optionLabel="label" optionValue="value" value={view} onChange={(v) => v && setView(v)} allowEmpty={false} aria-label="Show projects as" />
        </div>
        {view === 'cards' ? (
          <ul className="org-card-grid" aria-label="Projects">
            {PROJECTS.map((p) => <li key={p.id}><ProjectCard p={p} /></li>)}
          </ul>
        ) : (
          <div className="org-tablewrap">
            <Table className="org-table" sortField={sort.field} sortOrder={sort.order} onSortChange={setSort} aria-label="Projects of ls1intum">
              <thead>
                <tr>
                  <SortableColumnHeader field="name">Project</SortableColumnHeader>
                  <SortableColumnHeader field="repos">Repositories</SortableColumnHeader>
                  <SortableColumnHeader field="students">Developers</SortableColumnHeader>
                  <SortableColumnHeader field="waiting">Requests</SortableColumnHeader>
                  <th scope="col">Maintainers</th>
                  <th scope="col">Status</th>
                </tr>
              </thead>
              <tbody>
                {rows.map((p) => (
                  <tr key={p.id}>
                    <th scope="row"><a href="project-settings.html">{p.name}</a></th>
                    <td data-label="Repositories">{p.repos.length}</td>
                    <td data-label="Developers">{p.students}{p.invited ? <span className="small muted">, {p.invited} invited</span> : null}</td>
                    <td data-label="Requests"><Waiting n={p.waiting} /></td>
                    <td data-label="Maintainers">{names(p)}</td>
                    <td data-label="Status"><Tag severity="success" size="sm" className="org-tag"><Icon name="circle-check" size="sm" /> Active</Tag></td>
                  </tr>
                ))}
              </tbody>
            </Table>
          </div>
        )}
        <p className="org-note"><Icon name="info-circle" size="sm" /> A new project, its repositories and its GitHub teams are set up by a platform admin. Ask a platform admin if {ORG} needs another project.</p>
      </section>

      <section className="section" aria-labelledby="org-maint">
        <div className="org-section-head">
          <h2 id="org-maint">Maintainers</h2>
          <a href="members.html?as=orgadmin&tab=maintainers" {...buttonAttributes({ size: 'small' })}><Icon name="plus" /> Appoint maintainer</a>
        </div>
        <p className="section__hint">Every project needs at least one maintainer. You and the platform admins appoint, renew and remove them; maintainers cannot appoint maintainers. Each appointment has an end date, at most 12 months ahead.</p>
        {ending.map((m) => (
          <Message key={m.tum + m.project} severity="warn" icon={<Icon name="alert-triangle" />} className="org-msg">
            The appointment of {m.name} in {m.project} ends in {daysBetween(TODAY, m.end)} days. <a href="members.html?as=orgadmin&tab=maintainers">Renew it</a>.
          </Message>
        ))}
        <div className="org-tablewrap">
          <Table className="org-table" aria-label="Maintainers per project">
            <thead>
              <tr><th scope="col">Person</th><th scope="col">Project</th><th scope="col">Appointment ends</th><th scope="col"><span className="sr-only">Actions</span></th></tr>
            </thead>
            <tbody>
              {PROJECTS.flatMap((p) => p.maintainers.map((m) => (
                <tr key={p.id + m.tum}>
                  <th scope="row"><OrgPerson name={m.name} tum={m.tum} /></th>
                  <td data-label="Project"><a href="project-settings.html">{p.name}</a></td>
                  <td data-label="Appointment ends"><OrgEnds end={m.end} /></td>
                  <td data-label=""><a href="members.html?as=orgadmin&tab=maintainers" aria-label={`Renew or remove ${m.name} in ${p.name}`}>Renew or remove</a></td>
                </tr>
              )))}
            </tbody>
          </Table>
        </div>
        <p className="org-note"><Icon name="info-circle" size="sm" /> As an owner of {ORG} on GitHub you are an organization admin and a maintainer of every project. You are in no project team: an owner already has access to every repository.</p>
      </section>

      <section className="section" aria-labelledby="org-admins">
        <h2 id="org-admins">Organization admins</h2>
        <p className="section__hint">The organization admins are the owners of {ORG} on GitHub. Lanyard reads them from GitHub, last on {OWNERS_READ}. They are maintainers of every project in the organization and appoint its maintainers. They have no end date.</p>
        <div className="org-tablewrap">
          <Table className="org-table" aria-label="Organization admins of ls1intum">
            <thead>
              <tr><th scope="col">Person</th><th scope="col">GitHub account</th><th scope="col">Role on GitHub</th></tr>
            </thead>
            <tbody>
              {ORG_ADMINS.map((a) => (
                <tr key={a.tum}>
                  <th scope="row"><OrgPerson name={a.name} tum={a.tum} /></th>
                  <td data-label="GitHub account">@{a.gh}</td>
                  <td data-label="Role on GitHub">Owner</td>
                </tr>
              ))}
            </tbody>
          </Table>
        </div>
        <p className="org-note"><Icon name="lock" size="sm" /> Lanyard never changes owners. To add or remove an organization admin, change the owners of {ORG} on GitHub; Lanyard picks it up at the next check.</p>
      </section>
    </div>
  );
}
