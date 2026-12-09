import { useState } from 'react';
import { skipToken, useQueryClient } from '@tanstack/react-query';
import { Button, Card, Checkbox, FormField, Input, Tag, ToggleSwitch } from '@tumaet/ui-react';
import { ModalDialog } from '../../layout/Overlays';
import { Link, NavLink, useNavigate, useParams } from 'react-router';
import {
  listMaintainersQueryKey,
  useAppointMaintainer,
  useListMaintainerCandidates,
  useListMaintainers,
  useRemoveMaintainer,
  useRenewMaintainer,
} from '../../api/generated/api/maintainers-hooks';
import {
  listOrganizationProjectsQueryKey,
  listOrganizationsQueryKey,
  useListOrganizationRepositories,
} from '../../api/generated/api/organizations-hooks';
import {
  getProjectQueryKey,
  getProjectResourcesQueryKey,
  listProjectsQueryKey,
  useGetProject,
  useGetProjectResources,
  useReplaceProjectRepositories,
  useDeleteProject,
  useSetAcceptsRequests,
} from '../../api/generated/api/projects-hooks';
import { useSetResourceReconcile } from '../../api/generated/api/enforcement-hooks';
import type { GitHubResourceView } from '../../api/generated/models/git-hub-resource-view';
import type { Maintainer } from '../../api/generated/models/maintainer';
import type { MaintainerCandidateNotAppointableEnum } from '../../api/generated/models/maintainer-candidate';
import type { Me } from '../../api/generated/models/me';
import type { ProjectDetails } from '../../api/generated/models/project-details';
import type { ProjectDeletion } from '../../api/generated/models/project-deletion';
import type { RepositoryChangePreview } from '../../api/generated/models/repository-change-preview';
import { Blank, ErrorMessage, Loading, Page, RequireAccount, label } from '../common';
import { RepositoryPicker } from './OrganizationPages';
import { TumIdField, useSettled } from './TumIdField';

function projectRole(me: Me, id: string) {
  return me.roles.maintainerOf.some((item) => item.projectId === id && item.status === 'ACTIVE');
}

/** What the caller may do in a project; org admins act as maintainers of every project in their org (spec 007). */
export interface ProjectRoles {
  /** Decides requests and switches them on or off: an active maintainer or an org admin. */
  decides: boolean;
  /** Appoints, renews and removes maintainers: an org admin or a platform admin. */
  appoints: boolean;
  orgAdmin: boolean;
}

function ProjectNav({ id }: { id: string }) {
  const path = `/manage/projects/${id}`;
  return (
    <nav aria-label="Project management" className="page-nav">
      <NavLink to={`${path}/review`}>Review requests</NavLink>
      <NavLink to={`${path}/members`}>Members</NavLink>
      <NavLink to={`${path}/maintainers`}>Maintainers</NavLink>
      <NavLink to={`${path}/settings`}>Project settings</NavLink>
    </nav>
  );
}

const reasons = {
  INSTALLATION_NOT_VERIFIED: 'The GitHub App installation needs verification.',
  BEING_SET_UP: 'GitHub teams or repository roles are still being set up.',
  NO_MAINTAINER: 'The project has no active maintainer and no org admin.',
  REQUESTS_SWITCHED_OFF: 'A maintainer paused requests.',
};

function EditRepositories({
  id,
  organizationId,
  resource,
  saved,
  onSavedChange,
}: {
  id: string;
  organizationId: string;
  resource: GitHubResourceView;
  saved: boolean;
  onSavedChange: (saved: boolean) => void;
}) {
  // The admin's edits stay put across refetches. Without edits, the selection follows the server.
  const [draft, setDraft] = useState<number[]>();
  const selection = draft ?? resource.repositories.map((repo) => repo.githubRepoId);
  const [preview, setPreview] = useState<RepositoryChangePreview>();
  const repos = useListOrganizationRepositories({ id: organizationId });
  const cache = useQueryClient();
  const change = useReplaceProjectRepositories({
    onSuccess: async (result) => {
      setPreview(result.applied ? undefined : result);
      onSavedChange(result.applied);
      if (result.applied) {
        setDraft(undefined);
        await Promise.all([
          cache.invalidateQueries({ queryKey: getProjectResourcesQueryKey({ id }) }),
          cache.invalidateQueries({ queryKey: getProjectQueryKey({ id }) }),
          cache.invalidateQueries({ queryKey: listProjectsQueryKey() }),
        ]);
      }
    },
  });
  const submit = (isPreview: boolean) => {
    change.mutate({ id, preview: isPreview, body: { repositoryIds: selection } });
  };
  return (
    <Card>
      <div className="stack">
        <h2>Repository mapping</h2>
        <ErrorMessage error={repos.error ?? change.error} />
        {repos.isPending && <Loading />}
        {repos.data && (
          <RepositoryPicker
            repositories={repos.data}
            selected={selection}
            onChange={(next) => {
              setDraft(next);
              setPreview(undefined);
              onSavedChange(false);
            }}
          />
        )}
        {preview && (
          <div role="status" className="stack">
            <p>Added: {preview.added.join(', ') || 'None'}</p>
            <p>Removed: {preview.removed.join(', ') || 'None'}</p>
            <p>People who may lose repository access: {preview.peopleLosingAccess}</p>
          </div>
        )}
        {saved && <p role="status">Repository changes queued.</p>}
        <div className="actions">
          <Button
            variant="outlined"
            disabled={!selection.length || change.isPending || !repos.data}
            onClick={() => {
              submit(true);
            }}
          >
            Preview changes
          </Button>
          {preview && (
            <Button
              disabled={change.isPending}
              onClick={() => {
                submit(false);
              }}
            >
              Apply changes
            </Button>
          )}
        </div>
      </div>
    </Card>
  );
}

/** Platform admins delete a project after a preview of who loses access (PRJ-9). */
function DeleteProject({ project }: { project: ProjectDetails }) {
  const [preview, setPreview] = useState<ProjectDeletion>();
  const [deleteTeams, setDeleteTeams] = useState(false);
  const navigate = useNavigate();
  const cache = useQueryClient();
  const remove = useDeleteProject({
    onSuccess: async (result) => {
      if (!result.applied) {
        setPreview(result);
        return;
      }
      await navigate(`/manage/platform/orgs/${project.organizationId}`);
      cache.removeQueries({ queryKey: getProjectQueryKey({ id: project.id }) });
      cache.removeQueries({ queryKey: getProjectResourcesQueryKey({ id: project.id }) });
      await Promise.all([
        cache.invalidateQueries({ queryKey: listProjectsQueryKey() }),
        cache.invalidateQueries({
          queryKey: listOrganizationProjectsQueryKey({ id: project.organizationId }),
        }),
        cache.invalidateQueries({ queryKey: listOrganizationsQueryKey() }),
      ]);
    },
  });
  const close = () => {
    setPreview(undefined);
    setDeleteTeams(false);
    remove.reset();
  };
  return (
    <Card>
      <div className="stack">
        <h2>Delete project</h2>
        <p className="muted">
          Deleting ends every membership in the project, cancels open requests and removes the
          people from its GitHub teams. It cannot be undone.
        </p>
        <div className="actions">
          <Button
            severity="danger"
            variant="outlined"
            disabled={remove.isPending}
            onClick={() => {
              // The preview names the teams, so it always asks with deleteTeams.
              remove.mutate({ id: project.id, preview: true, deleteTeams: true });
            }}
          >
            Delete project
          </Button>
        </div>
        {!preview && <ErrorMessage error={remove.error} />}
        {preview && (
          <ModalDialog header={`Delete ${project.name}?`} onClose={close}>
            <div className="stack">
              <p>
                {preview.peopleLosingAccess === 1
                  ? '1 person loses access.'
                  : `${String(preview.peopleLosingAccess)} people lose access.`}{' '}
                {preview.openRequests === 1
                  ? '1 open request is cancelled.'
                  : `${String(preview.openRequests)} open requests are cancelled.`}
              </p>
              {preview.teamsToDelete.length > 0 && (
                <label className="choice">
                  <Checkbox
                    checked={deleteTeams}
                    onChange={(event) => {
                      setDeleteTeams(event.currentTarget.checked);
                    }}
                  />{' '}
                  Also delete the GitHub teams {preview.teamsToDelete.join(' and ')}
                </label>
              )}
              <ErrorMessage error={remove.error} />
              <div className="actions">
                <Button
                  severity="danger"
                  disabled={remove.isPending}
                  onClick={() => {
                    remove.mutate({ id: project.id, deleteTeams });
                  }}
                >
                  Delete project
                </Button>
                <Button variant="outlined" onClick={close}>
                  Cancel
                </Button>
              </div>
            </div>
          </ModalDialog>
        )}
      </div>
    </Card>
  );
}

/** Polls while GitHub setup runs and stops once it is ready. */
function untilReady(query: { state: { data?: { setupState: string } | undefined } }) {
  return query.state.data?.setupState === 'READY' ? false : 10_000;
}

function ProjectSettings({ id, me, roles }: { id: string; me: Me; roles: ProjectRoles }) {
  const project = useGetProject({ id }, { refetchInterval: untilReady });
  const resources = useGetProjectResources({ id }, { refetchInterval: untilReady });
  const [repositoriesSaved, setRepositoriesSaved] = useState(false);
  const cache = useQueryClient();
  const update = useSetAcceptsRequests({
    onSuccess: async (value) => {
      cache.setQueryData(getProjectQueryKey({ id }), value);
      await cache.invalidateQueries({ queryKey: listProjectsQueryKey() });
    },
  });
  const reconcile = useSetResourceReconcile({
    onSuccess: async () => {
      await cache.invalidateQueries({ queryKey: getProjectResourcesQueryKey({ id }) });
    },
  });
  return (
    <Page title={project.data ? `${project.data.name} settings` : 'Project settings'}>
      <div className="stack">
        <ProjectNav id={id} />
        <ErrorMessage error={project.error ?? resources.error ?? update.error ?? reconcile.error} />
        {(project.isPending || resources.isPending) && <Loading />}
        {project.data && (
          <Card>
            <div className="stack">
              <div className="split">
                <h2>Access requests</h2>
                <Tag severity={project.data.openForRequests.open ? 'success' : 'warn'}>
                  {project.data.openForRequests.open ? 'Open' : 'Closed'}
                </Tag>
              </div>
              {roles.decides ? (
                <label className="choice">
                  <ToggleSwitch
                    checked={project.data.acceptsRequests}
                    onChange={(event) => {
                      update.mutate({ id, body: { acceptsRequests: event.currentTarget.checked } });
                    }}
                    disabled={update.isPending}
                  />
                  Accept access requests
                </label>
              ) : (
                <p>
                  {project.data.acceptsRequests ? 'Requests are enabled.' : 'Requests are paused.'}
                </p>
              )}
              {project.data.openForRequests.notOpenBecause?.map((reason) => (
                <p key={reason}>{reasons[reason]}</p>
              ))}
            </div>
          </Card>
        )}
        {resources.data && (
          <Card>
            <div className="stack">
              <div className="split">
                <h2>GitHub setup</h2>
                <Tag severity={resources.data.setupState === 'READY' ? 'success' : 'warn'}>
                  {label(resources.data.setupState)}
                </Tag>
              </div>
              <h3>Teams</h3>
              <ul className="resource-list">
                {resources.data.teams.map((team) => (
                  <li key={team.role}>
                    {team.githubTeamId ? <a href={team.url}>{team.name}</a> : team.name}
                    <span className="muted">{label(team.role)}</span>
                  </li>
                ))}
              </ul>
              <h3>Repositories</h3>
              <ul className="resource-list">
                {resources.data.repositories.map((repo) => (
                  <li key={repo.githubRepoId}>
                    {repo.fullName}
                    <Tag severity={repo.rolesSet ? 'success' : 'warn'}>
                      {repo.rolesSet ? 'Roles set' : 'Roles pending'}
                    </Tag>
                  </li>
                ))}
              </ul>
              <h3>Access checks</h3>
              {roles.orgAdmin ? (
                <label className="choice">
                  <ToggleSwitch
                    checked={resources.data.reconcile}
                    onChange={(event) => {
                      reconcile.mutate({ id, body: { enabled: event.currentTarget.checked } });
                    }}
                    disabled={reconcile.isPending}
                  />
                  Correct this project’s teams in access checks
                </label>
              ) : (
                <p>
                  {resources.data.reconcile
                    ? 'Access checks correct this project’s teams.'
                    : 'Access checks leave this project’s teams as they are.'}
                </p>
              )}
            </div>
          </Card>
        )}
        {project.data && resources.data && me.roles.platformAdmin && (
          <EditRepositories
            id={id}
            organizationId={project.data.organizationId}
            resource={resources.data}
            saved={repositoriesSaved}
            onSavedChange={setRepositoriesSaved}
          />
        )}
        {project.data && me.roles.platformAdmin && <DeleteProject project={project.data} />}
      </div>
    </Page>
  );
}

function ProjectGate({
  me,
  id,
  render,
}: {
  me: Me;
  id: string;
  render: (id: string, roles: ProjectRoles) => React.ReactNode;
}) {
  const project = useGetProject({ id });
  if (project.isPending)
    return (
      <div className="container page">
        <Loading />
      </div>
    );
  const orgAdmin =
    project.data !== undefined &&
    me.roles.orgAdminOf.some((org) => org.id === project.data.organizationId);
  const decides = orgAdmin || projectRole(me, id);
  if (!me.roles.platformAdmin && !decides)
    return (
      <Page title="Project management access required">
        <Link to="/projects">Browse projects</Link>
      </Page>
    );
  return render(id, { decides, appoints: orgAdmin || me.roles.platformAdmin, orgAdmin });
}

function withProject(
  me: Me,
  id: string | undefined,
  render: (id: string, roles: ProjectRoles) => React.ReactNode,
) {
  if (!id) return <Page title="Project not found" />;
  return <ProjectGate key={id} me={me} id={id} render={render} />;
}

export function ProjectSettingsPage() {
  const { id } = useParams();
  return (
    <RequireAccount>
      {(me) =>
        withProject(me, id, (project, roles) => (
          <ProjectSettings key={project} id={project} me={me} roles={roles} />
        ))
      }
    </RequireAccount>
  );
}

const waitingLabels = {
  SIGN_IN_AND_GITHUB_LINK: 'Waiting for TUM sign-in and GitHub link',
  TEAM_SETUP: 'Waiting for the GitHub team',
  INVITATION_ACCEPTANCE: 'Waiting for GitHub invitation acceptance',
};

function MaintainerItem({
  item,
  id,
  me,
  appoints,
  onChange,
}: {
  item: Maintainer;
  id: string;
  me: Me;
  appoints: boolean;
  onChange: () => void;
}) {
  const [action, setAction] = useState<'renew' | 'remove'>();
  const [end, setEnd] = useState(item.endsAt);
  const renew = useRenewMaintainer({
    onSuccess: () => {
      setAction(undefined);
      onChange();
    },
  });
  const remove = useRemoveMaintainer({
    onSuccess: () => {
      setAction(undefined);
      onChange();
    },
  });
  const name = item.name ?? item.tumId;
  return (
    <Card>
      <div className="stack">
        <div className="split">
          <h3>{name}</h3>
          <Tag severity={item.status === 'ACTIVE' ? 'success' : 'warn'}>{label(item.status)}</Tag>
        </div>
        <p>
          TUM ID {item.tumId}
          {item.githubLogin && ` · @${item.githubLogin}`}
        </p>
        <p>
          Valid until{' '}
          {new Intl.DateTimeFormat('en-GB', { dateStyle: 'long', timeZone: 'UTC' }).format(
            new Date(item.endsAt),
          )}
          .
        </p>
        {item.waitingFor && <p>{waitingLabels[item.waitingFor]}</p>}
        {appoints && me.id !== item.userId && (
          <div className="actions">
            <Button
              variant="outlined"
              onClick={() => {
                setEnd(item.endsAt);
                setAction('renew');
              }}
            >
              Renew
            </Button>
            <Button
              severity="danger"
              variant="outlined"
              onClick={() => {
                setAction('remove');
              }}
            >
              Remove
            </Button>
          </div>
        )}
        {action === 'renew' && (
          <ModalDialog
            header={`Renew ${name}’s appointment`}
            onClose={() => {
              setAction(undefined);
            }}
          >
            <form
              className="stack"
              onSubmit={(event) => {
                event.preventDefault();
                renew.mutate({ id, userId: item.userId, body: { endsAt: end } });
              }}
            >
              <FormField label="New end date" required>
                {(field) => (
                  <Input
                    {...field}
                    type="date"
                    value={end}
                    onChange={(event) => {
                      setEnd(event.currentTarget.value);
                    }}
                    required
                  />
                )}
              </FormField>
              <ErrorMessage error={renew.error} />
              <div className="actions">
                <Button type="submit" disabled={renew.isPending}>
                  Save end date
                </Button>
                <Button
                  variant="outlined"
                  onClick={() => {
                    setAction(undefined);
                  }}
                >
                  Cancel
                </Button>
              </div>
            </form>
          </ModalDialog>
        )}
        {action === 'remove' && (
          <ModalDialog
            header={`Remove ${name} as maintainer?`}
            onClose={() => {
              setAction(undefined);
            }}
          >
            <div className="stack">
              <p>Lanyard will remove this person from the project’s maintainers team.</p>
              <ErrorMessage error={remove.error} />
              <div className="actions">
                <Button
                  severity="danger"
                  disabled={remove.isPending}
                  onClick={() => {
                    remove.mutate({ id, userId: item.userId });
                  }}
                >
                  Remove maintainer
                </Button>
                <Button
                  variant="outlined"
                  onClick={() => {
                    setAction(undefined);
                  }}
                >
                  Cancel
                </Button>
              </div>
            </div>
          </ModalDialog>
        )}
      </div>
    </Card>
  );
}

const notAppointable: Record<MaintainerCandidateNotAppointableEnum, string> = {
  ALREADY_MAINTAINER: 'Already a maintainer',
  YOURSELF: 'You cannot appoint yourself',
};

function Maintainers({ id, me, roles }: { id: string; me: Me; roles: ProjectRoles }) {
  const [tumId, setTumId] = useState('');
  const [end, setEnd] = useState('');
  const term = useSettled(tumId.trim());
  const candidates = useListMaintainerCandidates(
    roles.appoints && term.length >= 2 ? { id, q: term } : skipToken,
  );
  const project = useGetProject({ id });
  const maintainers = useListMaintainers({ id }, { refetchInterval: 15_000 });
  const cache = useQueryClient();
  function refresh() {
    void cache.invalidateQueries({ queryKey: listMaintainersQueryKey({ id }) });
    void cache.invalidateQueries({ queryKey: getProjectQueryKey({ id }) });
  }
  const appoint = useAppointMaintainer({
    onSuccess: () => {
      setTumId('');
      setEnd('');
      refresh();
    },
  });
  return (
    <Page title={project.data ? `${project.data.name} maintainers` : 'Maintainers'}>
      <div className="stack">
        <ProjectNav id={id} />
        <ErrorMessage error={project.error ?? maintainers.error} />
        {maintainers.isPending && <Loading />}
        {roles.appoints && (
          <Card>
            <form
              className="stack"
              onSubmit={(event) => {
                event.preventDefault();
                appoint.mutate({ id, body: { tumId: tumId.trim(), endsAt: end } });
              }}
            >
              <h2>Appoint a maintainer</h2>
              <div className="form-grid">
                <TumIdField
                  label="TUM ID"
                  required
                  value={tumId}
                  onChange={setTumId}
                  nobodyFound={(text) =>
                    `Nobody found for “${text}”. You can still appoint this TUM ID; the person signs in later.`
                  }
                  lookup={{
                    term,
                    people: candidates.data?.people.map((person) => ({
                      ...person,
                      unavailable: person.notAppointable && notAppointable[person.notAppointable],
                    })),
                    directory: candidates.data?.directory,
                    searching: candidates.isFetching,
                    error: candidates.error,
                  }}
                />
                <FormField label="Appointment ends on" required>
                  {(field) => (
                    <Input
                      {...field}
                      required
                      type="date"
                      value={end}
                      onChange={(event) => {
                        setEnd(event.currentTarget.value);
                      }}
                    />
                  )}
                </FormField>
              </div>
              <ErrorMessage error={appoint.error} />
              <div className="actions">
                <Button type="submit" disabled={!tumId.trim() || !end || appoint.isPending}>
                  Appoint maintainer
                </Button>
              </div>
            </form>
          </Card>
        )}
        <h2>Current appointments</h2>
        {maintainers.data?.maintainers.length === 0 && <Blank title="No maintainer appointments" />}
        <ul className="card-grid">
          {maintainers.data?.maintainers.map((item) => (
            <li key={item.userId}>
              <MaintainerItem
                item={item}
                id={id}
                me={me}
                appoints={roles.appoints}
                onChange={refresh}
              />
            </li>
          ))}
        </ul>
        <h2>Org admins</h2>
        <p className="muted">
          The owners of the GitHub organization decide requests and appoint maintainers in every
          project of the organization.
        </p>
        {maintainers.data?.orgAdmins.length === 0 && <Blank title="No org admin is known" />}
        <ul className="resource-list">
          {maintainers.data?.orgAdmins.map((admin) => (
            <li key={admin.githubId}>
              {admin.name ?? `@${admin.login}`}
              <span className="muted">
                {admin.tumId ? `TUM ID ${admin.tumId} · @${admin.login}` : 'Not in Lanyard'}
              </span>
            </li>
          ))}
        </ul>
      </div>
    </Page>
  );
}

export function MaintainersPage() {
  const { id } = useParams();
  return (
    <RequireAccount>
      {(me) =>
        withProject(me, id, (project, roles) => <Maintainers id={project} me={me} roles={roles} />)
      }
    </RequireAccount>
  );
}

export { ProjectNav, projectRole, withProject };
