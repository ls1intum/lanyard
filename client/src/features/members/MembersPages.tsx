import { useId, useState } from 'react';
import type { ReactNode } from 'react';
import { useQueryClient } from '@tanstack/react-query';
import type { UseQueryResult } from '@tanstack/react-query';
import { Button, Input, Tag } from '@tumaet/ui-react';
import { Link, useParams, useSearchParams } from 'react-router';
import {
  useListAllMemberships,
  useListOrganizationMemberships,
  useListProjectMemberships,
} from '../../api/generated/api/memberships-hooks';
import type { ListAllMembershipsParams } from '../../api/generated/api/memberships-api';
import {
  listOrganizationAdminsQueryKey,
  useGetOrganization,
  useListOrganizationAdmins,
  useRefreshOrganizationAdmins,
  useListOrganizationProjects,
  useListOrganizations,
} from '../../api/generated/api/organizations-hooks';
import { useGetProject, useListProjects } from '../../api/generated/api/projects-hooks';
import type { OrganizationSummary } from '../../api/generated/models/organization-summary';
import type { ProjectSummary } from '../../api/generated/models/project-summary';
import type { MemberPage } from '../../api/generated/models/member-page';
import type { MemberRow } from '../../api/generated/models/member-row';
import type { Me } from '../../api/generated/models/me';
import {
  BackLink,
  Blank,
  ErrorMessage,
  Loading,
  Page,
  RequireAccount,
  TableScroll,
  date,
  label,
} from '../common';
import { ProjectNav, withProject } from '../manage/ProjectPages';
import type { ProjectRoles } from '../manage/ProjectPages';
import { GrantAccessButton, MemberRowActions, WaitingDirectGrants } from './MemberActions';

const pageSize = 50;

type Scope = 'project' | 'organization' | 'all';

/** The organizations and projects a list can be narrowed to (spec 009 FR-005, FR-008). */
interface Choices {
  organizations?: readonly OrganizationSummary[] | undefined;
  projects?: readonly ProjectSummary[] | undefined;
}

/** The filters live in the page address, so a filtered list can be shared as a link (spec 009 US4). */
function useFilters(): [
  ListAllMembershipsParams,
  (next: Record<string, string | undefined>) => void,
] {
  const [search, setSearch] = useSearchParams();
  const status = search.getAll('status') as ('PROVISIONING' | 'ACTIVE' | 'ENDED')[];
  const filters: ListAllMembershipsParams = {
    q: search.get('q') ?? undefined,
    role: (search.get('role') as ListAllMembershipsParams['role']) ?? undefined,
    status: status.length ? status : undefined,
    organization: search.get('organization') ?? undefined,
    project: search.get('project') ?? undefined,
    endsBefore: search.get('endsBefore') ?? undefined,
    sort: (search.get('sort') as ListAllMembershipsParams['sort']) ?? undefined,
    page: Number(search.get('page') ?? 0),
    size: pageSize,
  };
  function update(next: Record<string, string | undefined>) {
    const params = new URLSearchParams(search);
    Object.entries(next).forEach(([key, value]) => {
      if (value) params.set(key, value);
      else params.delete(key);
    });
    if (!('page' in next)) params.delete('page');
    setSearch(params, { replace: true });
  }
  return [filters, update];
}

const states: Record<MemberRow['resourceState'], string> = {
  QUEUED: 'Queued',
  INVITATION_SENT: 'Invitation sent',
  IN_TEAM: 'Active',
  PROBLEM: 'Problem',
  REMOVED: 'Removed',
};

function Filters({
  scope,
  filters,
  update,
  choices,
}: {
  scope: Scope;
  filters: ListAllMembershipsParams;
  update: (next: Record<string, string | undefined>) => void;
  choices?: Choices | undefined;
}) {
  const ids = {
    q: useId(),
    org: useId(),
    project: useId(),
    role: useId(),
    status: useId(),
    ends: useId(),
    sort: useId(),
  };
  const projects = (choices?.projects ?? []).filter(
    (project) => !filters.organization || project.organizationId === filters.organization,
  );
  return (
    <form
      className="member-filters"
      role="search"
      onSubmit={(event) => {
        event.preventDefault();
        const value = new FormData(event.currentTarget).get('q');
        update({ q: typeof value === 'string' && value.trim() ? value.trim() : undefined });
      }}
    >
      <div className="stack">
        <label htmlFor={ids.q}>Search</label>
        <Input
          id={ids.q}
          name="q"
          type="search"
          placeholder="TUM ID, GitHub login or name"
          defaultValue={filters.q ?? ''}
        />
      </div>
      {choices?.organizations && (
        <div className="stack">
          <label htmlFor={ids.org}>Organization</label>
          <select
            id={ids.org}
            className="native-select"
            value={filters.organization ?? ''}
            onChange={(event) => {
              update({ organization: event.currentTarget.value || undefined, project: undefined });
            }}
          >
            <option value="">All organizations</option>
            {choices.organizations.map((org) => (
              <option key={org.id} value={org.id}>
                {org.login}
              </option>
            ))}
          </select>
        </div>
      )}
      {choices?.projects && (
        <div className="stack">
          <label htmlFor={ids.project}>Project</label>
          <select
            id={ids.project}
            className="native-select"
            value={filters.project ?? ''}
            onChange={(event) => {
              update({ project: event.currentTarget.value || undefined });
            }}
          >
            <option value="">All projects</option>
            {projects.map((project) => (
              <option key={project.id} value={project.id}>
                {scope === 'all' && !filters.organization
                  ? `${project.name} · ${project.organizationLogin}`
                  : project.name}
              </option>
            ))}
          </select>
        </div>
      )}
      <div className="stack">
        <label htmlFor={ids.role}>Role</label>
        <select
          id={ids.role}
          className="native-select"
          value={filters.role ?? ''}
          onChange={(event) => {
            update({ role: event.currentTarget.value || undefined });
          }}
        >
          <option value="">All roles</option>
          <option value="DEVELOPER">Developer</option>
          <option value="MAINTAINER">Maintainer</option>
        </select>
      </div>
      <div className="stack">
        <label htmlFor={ids.status}>State</label>
        <select
          id={ids.status}
          className="native-select"
          value={filters.status?.join(',') ?? ''}
          onChange={(event) => {
            update({ status: event.currentTarget.value || undefined });
          }}
        >
          <option value="">Invited or active</option>
          <option value="ACTIVE">Active</option>
          <option value="PROVISIONING">Invited</option>
          <option value="ENDED">Ended</option>
        </select>
      </div>
      <div className="stack">
        <label htmlFor={ids.ends}>Ends on or before</label>
        <Input
          id={ids.ends}
          type="date"
          value={filters.endsBefore ?? ''}
          onChange={(event) => {
            update({ endsBefore: event.currentTarget.value || undefined });
          }}
        />
      </div>
      <div className="stack">
        <label htmlFor={ids.sort}>Sort by</label>
        <select
          id={ids.sort}
          className="native-select"
          value={filters.sort ?? 'endsAt'}
          onChange={(event) => {
            update({
              sort: event.currentTarget.value === 'endsAt' ? undefined : event.currentTarget.value,
            });
          }}
        >
          <option value="endsAt">End date</option>
          <option value="name">Name</option>
          {scope !== 'project' && <option value="project">Project</option>}
        </select>
      </div>
      <Button type="submit" variant="outlined">
        Search
      </Button>
    </form>
  );
}

/**
 * The shared member table of the three views (spec 009 FR-008). Revocation (spec 013) and direct extension (spec
 * 014) show only to callers who may use them.
 */
function MembersTable({
  scope,
  query,
  filters,
  update,
  actions,
  choices,
}: {
  scope: Scope;
  query: UseQueryResult<MemberPage>;
  filters: ListAllMembershipsParams;
  update: (next: Record<string, string | undefined>) => void;
  actions?: ((row: MemberRow) => ReactNode) | undefined;
  choices?: Choices | undefined;
}) {
  const page = filters.page ?? 0;
  const data = query.data;
  return (
    <div className="stack">
      <Filters scope={scope} filters={filters} update={update} choices={choices} />
      <ErrorMessage error={query.error} />
      {query.isPending && <Loading />}
      {data?.total === 0 && <Blank title="No members match these filters" />}
      {data && data.total > 0 && (
        <TableScroll label="Memberships">
          <table className="data-table">
            <caption className="visually-hidden">
              {data.total} {data.total === 1 ? 'membership' : 'memberships'}
            </caption>
            <thead>
              <tr>
                <th scope="col">Person</th>
                <th scope="col">GitHub</th>
                {scope !== 'project' && <th scope="col">Project</th>}
                <th scope="col">Role</th>
                <th scope="col">State</th>
                <th scope="col">Started</th>
                <th scope="col">Ends</th>
                {actions && (
                  <th scope="col">
                    <span className="visually-hidden">Actions</span>
                  </th>
                )}
              </tr>
            </thead>
            <tbody>
              {data.items.map((row) => (
                <tr key={row.membershipId}>
                  <td>
                    <strong>{row.name ?? row.tumId}</strong>
                    <br />
                    <span className="muted small">{row.tumId}</span>
                  </td>
                  <td>
                    {row.githubLogin ? (
                      <span className="profile">
                        {row.avatarUrl && (
                          <img src={row.avatarUrl} alt="" width="24" height="24" loading="lazy" />
                        )}
                        @{row.githubLogin}
                      </span>
                    ) : (
                      <span className="muted">GitHub not linked</span>
                    )}
                  </td>
                  {scope !== 'project' && (
                    <td>
                      {row.projectName}
                      {scope === 'all' && (
                        <span className="muted small"> · {row.organizationLogin}</span>
                      )}
                    </td>
                  )}
                  <td>{label(row.role)}</td>
                  <td>
                    <Tag
                      severity={
                        row.resourceState === 'PROBLEM'
                          ? 'danger'
                          : row.resourceState === 'IN_TEAM'
                            ? 'success'
                            : 'secondary'
                      }
                    >
                      {row.status === 'ENDED'
                        ? `Ended${row.endReason ? ` · ${label(row.endReason)}` : ''}`
                        : states[row.resourceState]}
                      {row.problem ? ` · ${label(row.problem)}` : ''}
                    </Tag>
                    {row.extensionPending && <span className="muted small"> Extension open</span>}
                  </td>
                  <td>{row.startsAt ? date(row.startsAt) : '—'}</td>
                  <td>
                    {row.endedAt ? date(row.endedAt) : row.endsAt ? date(row.endsAt, true) : '—'}
                  </td>
                  {actions && <td>{actions(row)}</td>}
                </tr>
              ))}
            </tbody>
          </table>
        </TableScroll>
      )}
      {data && data.total > pageSize && (
        <div className="actions">
          <Button
            variant="outlined"
            disabled={page === 0}
            onClick={() => {
              update({ page: String(page - 1) });
            }}
          >
            Previous page
          </Button>
          <span>
            Page {page + 1} of {Math.ceil(data.total / pageSize)}
          </span>
          <Button
            variant="outlined"
            disabled={(page + 1) * pageSize >= data.total}
            onClick={() => {
              update({ page: String(page + 1) });
            }}
          >
            Next page
          </Button>
        </div>
      )}
    </div>
  );
}

function ProjectMembers({ id, roles, me }: { id: string; roles: ProjectRoles; me: Me }) {
  const [filters, update] = useFilters();
  const [notice, setNotice] = useState('');
  const revokes = roles.decides || me.roles.platformAdmin;
  const project = useGetProject({ id });
  const query = useListProjectMemberships({
    id,
    q: filters.q,
    role: filters.role,
    status: filters.status,
    endsBefore: filters.endsBefore,
    sort: filters.sort,
    page: filters.page,
    size: filters.size,
  });
  return (
    <Page
      title={project.data ? `${project.data.name} members` : 'Members'}
      action={roles.decides ? <GrantAccessButton id={id} onDone={setNotice} /> : undefined}
    >
      <div className="stack">
        <ProjectNav id={id} />
        {notice && <p role="status">{notice}</p>}
        <MembersTable
          scope="project"
          query={query}
          filters={filters}
          update={update}
          actions={
            revokes
              ? (row) => <MemberRowActions row={row} extend={roles.decides} onDone={setNotice} />
              : undefined
          }
        />
        <WaitingDirectGrants id={id} canCancel={roles.decides} onDone={setNotice} />
      </div>
    </Page>
  );
}

export function ProjectMembersPage() {
  const { id } = useParams();
  return (
    <RequireAccount>
      {(me) =>
        withProject(me, id, (project, roles) => (
          <ProjectMembers id={project} roles={roles} me={me} />
        ))
      }
    </RequireAccount>
  );
}

/** The org admins above the table: they have no membership for that role (spec 009 edge cases, MEM-1). */
/** The org admins, with "Read owners now" for the org's own org admins too (spec 007 OD-703). */
function OrgAdminsBlock({ id }: { id: string }) {
  const admins = useListOrganizationAdmins({ id });
  const cache = useQueryClient();
  const refresh = useRefreshOrganizationAdmins({
    onSuccess: (value) => {
      cache.setQueryData(listOrganizationAdminsQueryKey({ id }), value);
    },
  });
  return (
    <section className="stack" aria-labelledby="org-admins-heading">
      <div className="split">
        <h2 id="org-admins-heading">Org admins</h2>
        <Button
          variant="outlined"
          disabled={refresh.isPending}
          onClick={() => {
            refresh.mutate({ id });
          }}
        >
          Read owners now
        </Button>
      </div>
      {admins.data?.readAt && (
        <p className="muted small">Last read from GitHub {date(admins.data.readAt)}.</p>
      )}
      <ErrorMessage error={admins.error ?? refresh.error} />
      <ul className="resource-list">
        {admins.data?.owners.map((owner) => (
          <li key={owner.githubId}>
            {owner.name ?? `@${owner.login}`}
            <span className="muted">
              {owner.tumId
                ? `TUM ID ${owner.tumId} · @${owner.login}`
                : `@${owner.login} · Not in Lanyard`}
            </span>
          </li>
        ))}
      </ul>
    </section>
  );
}

function canViewOrganization(me: Me, id: string) {
  return me.roles.platformAdmin || me.roles.orgAdminOf.some((org) => org.id === id);
}

function OrganizationMembers({ id, me }: { id: string; me: Me }) {
  const [filters, update] = useFilters();
  const [notice, setNotice] = useState('');
  const org = useGetOrganization({ id });
  const projects = useListOrganizationProjects({ id });
  const query = useListOrganizationMemberships({
    id,
    q: filters.q,
    role: filters.role,
    status: filters.status,
    project: filters.project,
    endsBefore: filters.endsBefore,
    sort: filters.sort,
    page: filters.page,
    size: filters.size,
  });
  return (
    <Page title={org.data ? `${org.data.login} members` : 'Members'}>
      <div className="stack">
        <BackLink to={me.roles.platformAdmin ? `/manage/platform/orgs/${id}` : '/manage/orgs'}>
          {me.roles.platformAdmin ? 'Organization' : 'Your organizations'}
        </BackLink>
        <OrgAdminsBlock id={id} />
        <h2>Memberships</h2>
        {notice && <p role="status">{notice}</p>}
        <MembersTable
          scope="organization"
          query={query}
          filters={filters}
          update={update}
          choices={{ projects: projects.data }}
          actions={(row) => <MemberRowActions row={row} extend={false} onDone={setNotice} />}
        />
      </div>
    </Page>
  );
}

function RequireOrganization({ children }: { children: (id: string, me: Me) => ReactNode }) {
  const { id } = useParams();
  return (
    <RequireAccount>
      {(me) =>
        id && canViewOrganization(me, id) ? (
          children(id, me)
        ) : (
          <Page title="Organization access required">
            <Link to="/projects">Browse projects</Link>
          </Page>
        )
      }
    </RequireAccount>
  );
}

export function OrganizationMembersPage() {
  return (
    <RequireOrganization>{(id, me) => <OrganizationMembers id={id} me={me} />}</RequireOrganization>
  );
}

function AllMembers() {
  const [filters, update] = useFilters();
  const [notice, setNotice] = useState('');
  const organizations = useListOrganizations();
  const projects = useListProjects();
  const query = useListAllMemberships(filters);
  return (
    <Page title="All members" description="Memberships across all linked organizations.">
      <div className="stack">
        {notice && <p role="status">{notice}</p>}
        <MembersTable
          scope="all"
          query={query}
          filters={filters}
          update={update}
          choices={{ organizations: organizations.data, projects: projects.data }}
          actions={(row) => <MemberRowActions row={row} extend={false} onDone={setNotice} />}
        />
      </div>
    </Page>
  );
}

export function AllMembersPage() {
  return <RequireAccount admin>{() => <AllMembers />}</RequireAccount>;
}

export { RequireOrganization, canViewOrganization };
