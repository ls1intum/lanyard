import { useState } from 'react';
import { useQueryClient } from '@tanstack/react-query';
import { Button, Card, FormField, Input, Tag, ToggleSwitch } from '@tumaet/ui-react';
import { ModalDialog } from '../../layout/Overlays';
import { Link, NavLink, useParams } from 'react-router';
import {
  listMaintainersQueryKey,
  useAppointMaintainer,
  useListMaintainers,
  useRemoveMaintainer,
  useRenewMaintainer,
} from '../../api/generated/api/maintainers-hooks';
import { useListOrganizationRepositories } from '../../api/generated/api/organizations-hooks';
import {
  getProjectQueryKey,
  getProjectResourcesQueryKey,
  listProjectsQueryKey,
  useGetProject,
  useGetProjectResources,
  useReplaceProjectRepositories,
  useSetAcceptsRequests,
} from '../../api/generated/api/projects-hooks';
import type { GitHubResourceView } from '../../api/generated/models/git-hub-resource-view';
import type { Maintainer } from '../../api/generated/models/maintainer';
import type { Me } from '../../api/generated/models/me';
import type { RepositoryChangePreview } from '../../api/generated/models/repository-change-preview';
import { Blank, ErrorMessage, Loading, Page, RequireAccount, label } from '../common';
import { RepositoryPicker } from './OrganizationPages';

function projectRole(me: Me, id: string) {
  return me.roles.maintainerOf.some((item) => item.projectId === id && item.status === 'ACTIVE');
}

function ProjectNav({ id }: { id: string }) {
  const path = `/manage/projects/${id}`;
  return (
    <nav aria-label="Project management" className="page-nav">
      <NavLink to={`${path}/review`}>Review requests</NavLink>
      <NavLink to={`${path}/maintainers`}>Maintainers</NavLink>
      <NavLink to={`${path}/settings`}>Project settings</NavLink>
    </nav>
  );
}

const reasons = {
  INSTALLATION_NOT_VERIFIED: 'The GitHub App installation needs verification.',
  BEING_SET_UP: 'GitHub teams or repository roles are still being set up.',
  NO_MAINTAINER: 'The project has no active maintainer.',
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

/** Polls while GitHub setup runs and stops once it is ready. */
function untilReady(query: { state: { data?: { setupState: string } | undefined } }) {
  return query.state.data?.setupState === 'READY' ? false : 10_000;
}

function ProjectSettings({ id, me }: { id: string; me: Me }) {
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
  return (
    <Page title={project.data ? `${project.data.name} settings` : 'Project settings'}>
      <div className="stack">
        <ProjectNav id={id} />
        <ErrorMessage error={project.error ?? resources.error ?? update.error} />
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
              {projectRole(me, id) ? (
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
      </div>
    </Page>
  );
}

function withProject(me: Me, id: string | undefined, render: (id: string) => React.ReactNode) {
  if (!id) return <Page title="Project not found" />;
  if (!me.roles.platformAdmin && !projectRole(me, id))
    return (
      <Page title="Project management access required">
        <Link to="/projects">Browse projects</Link>
      </Page>
    );
  return render(id);
}

export function ProjectSettingsPage() {
  const { id } = useParams();
  return (
    <RequireAccount>
      {(me) =>
        withProject(me, id, (project) => <ProjectSettings key={project} id={project} me={me} />)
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
  onChange,
}: {
  item: Maintainer;
  id: string;
  me: Me;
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
        {me.roles.platformAdmin && (
          <div className="actions">
            {me.id !== item.userId && (
              <Button
                variant="outlined"
                onClick={() => {
                  setEnd(item.endsAt);
                  setAction('renew');
                }}
              >
                Renew
              </Button>
            )}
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

function Maintainers({ id, me }: { id: string; me: Me }) {
  const [tumId, setTumId] = useState('');
  const [end, setEnd] = useState('');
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
        {me.roles.platformAdmin && (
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
                <FormField label="TUM ID" required>
                  {(field) => (
                    <Input
                      {...field}
                      required
                      value={tumId}
                      onChange={(event) => {
                        setTumId(event.currentTarget.value);
                      }}
                    />
                  )}
                </FormField>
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
        {maintainers.data?.length === 0 && <Blank title="No maintainer appointments" />}
        <ul className="card-grid">
          {maintainers.data?.map((item) => (
            <li key={item.userId}>
              <MaintainerItem item={item} id={id} me={me} onChange={refresh} />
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
      {(me) => withProject(me, id, (project) => <Maintainers id={project} me={me} />)}
    </RequireAccount>
  );
}

export { ProjectNav, projectRole, withProject };
