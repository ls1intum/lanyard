import { useState } from 'react';
import { skipToken, useQueryClient } from '@tanstack/react-query';
import {
  Button,
  Card,
  Checkbox,
  FormField,
  Input,
  Message,
  Tag,
  Textarea,
  buttonAttributes,
} from '@tumaet/ui-react';
import { Link, useNavigate, useParams } from 'react-router';
import {
  listOrganizationProjectsQueryKey,
  listOrganizationsQueryKey,
  useDeleteOrganization,
  useGetOrganization,
  useLinkOrganization,
  useListOrganizationProjects,
  useListOrganizationRepositories,
  useListOrganizations,
  useVerifyInstallation,
  getOrganizationQueryKey,
} from '../../api/generated/api/organizations-hooks';
import { useCreateProject, listProjectsQueryKey } from '../../api/generated/api/projects-hooks';
import { useSendTestMail } from '../../api/generated/api/platform-hooks';
import type { CreateProject } from '../../api/generated/models/create-project';
import { OrganizationOwners } from '../organizations/OrgAdminPages';
import { ModalDialog } from '../../layout/Overlays';
import type { OrgRepository } from '../../api/generated/models/org-repository';
import type { OrganizationDeletion } from '../../api/generated/models/organization-deletion';
import type { OrganizationDetails } from '../../api/generated/models/organization-details';
import type { ProjectSetupPreview } from '../../api/generated/models/project-setup-preview';
import {
  BackLink,
  Blank,
  CancelLink,
  ErrorMessage,
  Loading,
  Page,
  RequireAccount,
  date,
  label,
} from '../common';

/** Sends a test mail to the signed-in platform admin, to check the mail relay. */
function TestMailCard() {
  const send = useSendTestMail();
  return (
    <Card>
      <div className="stack">
        <h2>Mail delivery</h2>
        <p className="muted">
          Lanyard mails failure reports and admin alerts through the configured relay. Send a test
          mail to your own address to check it.
        </p>
        <ErrorMessage error={send.error} />
        {send.data && (
          <p role="status">
            Test mail sent to {send.data.sentTo}. If it does not arrive, check the spam folder and
            the relay's logs.
          </p>
        )}
        <div className="actions">
          <Button
            variant="outlined"
            disabled={send.isPending}
            onClick={() => {
              send.mutate();
            }}
          >
            Send test mail
          </Button>
        </div>
      </div>
    </Card>
  );
}

function Organizations() {
  const organizations = useListOrganizations();
  return (
    <Page
      title="Organizations"
      description="Link GitHub organizations and check their GitHub App installations."
    >
      <div className="stack">
        <div className="actions">
          <Link to="/manage/platform/orgs/new" {...buttonAttributes()}>
            Add organization
          </Link>
        </div>
        <ErrorMessage error={organizations.error} />
        {organizations.isPending && <Loading />}
        {organizations.data?.length === 0 && <Blank title="No organizations linked" />}
        <ul className="card-grid">
          {organizations.data?.map((org) => (
            <li key={org.id}>
              <Card>
                <div className="stack">
                  <div className="split">
                    <h2 className="card-title">
                      <Link to={`/manage/platform/orgs/${org.id}`}>{org.login}</Link>
                    </h2>
                    <Tag severity={org.state === 'READY' ? 'success' : 'warn'}>
                      {label(org.state)}
                    </Tag>
                  </div>
                  <p className="muted">
                    {org.projectCount} {org.projectCount === 1 ? 'project' : 'projects'}
                  </p>
                </div>
              </Card>
            </li>
          ))}
        </ul>
        <TestMailCard />
      </div>
    </Page>
  );
}

export function OrganizationsPage() {
  return <RequireAccount admin>{() => <Organizations />}</RequireAccount>;
}

function AddOrganization() {
  const [login, setLogin] = useState('');
  const navigate = useNavigate();
  const cache = useQueryClient();
  const link = useLinkOrganization({
    onSuccess: async (org) => {
      cache.setQueryData(getOrganizationQueryKey({ id: org.id }), org);
      await cache.invalidateQueries({ queryKey: listOrganizationsQueryKey() });
      await navigate(`/manage/platform/orgs/${org.id}`);
    },
  });
  return (
    <Page
      title="Add organization"
      description="An owner of the organization will install the Lanyard GitHub App."
      narrow
    >
      <Card>
        <form
          className="stack"
          onSubmit={(event) => {
            event.preventDefault();
            link.mutate({ body: { login: login.trim() } });
          }}
        >
          <FormField
            label="GitHub organization name"
            hint="Enter the name as it appears in the GitHub address."
            required
          >
            {(field) => (
              <Input
                {...field}
                value={login}
                onChange={(event) => {
                  setLogin(event.currentTarget.value);
                }}
                required
                maxLength={39}
              />
            )}
          </FormField>
          <ErrorMessage error={link.error} />
          <div className="actions">
            <Button type="submit" disabled={!login.trim() || link.isPending}>
              Link organization
            </Button>
            <CancelLink to="/manage/platform/orgs" />
          </div>
        </form>
      </Card>
    </Page>
  );
}

export function AddOrganizationPage() {
  return <RequireAccount admin>{() => <AddOrganization />}</RequireAccount>;
}

const installationProblems = {
  NOT_INSTALLED: 'GitHub does not report an installation.',
  WRONG_ACCOUNT: 'GitHub reports an installation for a different account.',
  SUSPENDED: 'The GitHub App installation is suspended.',
  NOT_ALL_REPOSITORIES: 'The GitHub App must have access to all repositories.',
  MISSING_PERMISSIONS: 'The GitHub App installation is missing required permissions.',
};

function InstallationCard({ org }: { org: OrganizationDetails }) {
  const cache = useQueryClient();
  const check = useVerifyInstallation({
    onSuccess: async (verified) => {
      cache.setQueryData(getOrganizationQueryKey({ id: org.id }), verified);
      await cache.invalidateQueries({ queryKey: listOrganizationsQueryKey() });
    },
  });
  const installation = org.installation;
  if (!installation) return null;
  return (
    <Card>
      <div className="stack">
        <div className="split">
          <h2>GitHub App installation</h2>
          <Tag severity={org.state === 'READY' ? 'success' : 'warn'}>{label(org.state)}</Tag>
        </div>
        {installation.problem && (
          <Message severity="warn">{installationProblems[installation.problem]}</Message>
        )}
        {installation.lastCheckAt && (
          <p className="muted">Verification last changed {date(installation.lastCheckAt)}.</p>
        )}
        <details className="disclosure" open={org.state !== 'READY'}>
          <summary>Instructions for a GitHub organization owner</summary>
          <ol className="numbered">
            {installation.tutorial.map((step) => (
              <li key={step}>{step}</li>
            ))}
          </ol>
        </details>
        <FormField label="Installation link for the owner">
          {(field) => <Input {...field} readOnly value={installation.installUrl} />}
        </FormField>
        <div className="actions">
          <a {...buttonAttributes({ variant: 'outlined' })} href={installation.installUrl}>
            Open installation link
          </a>
          <Button
            disabled={check.isPending}
            onClick={() => {
              check.mutate({ id: org.id });
            }}
          >
            Check installation
          </Button>
        </div>
        <ErrorMessage error={check.error} />
      </div>
    </Card>
  );
}

/** Platform admins remove an org from Lanyard; nothing changes on GitHub (spec 017). */
function DeleteOrganization({ org }: { org: OrganizationDetails }) {
  const [preview, setPreview] = useState<OrganizationDeletion>();
  const navigate = useNavigate();
  const cache = useQueryClient();
  const remove = useDeleteOrganization({
    onSuccess: async (result) => {
      if (!result.applied) {
        setPreview(result);
        return;
      }
      await navigate('/manage/platform/orgs');
      cache.removeQueries({ queryKey: getOrganizationQueryKey({ id: org.id }) });
      cache.removeQueries({ queryKey: listOrganizationProjectsQueryKey({ id: org.id }) });
      await Promise.all([
        cache.invalidateQueries({ queryKey: listOrganizationsQueryKey() }),
        cache.invalidateQueries({ queryKey: listProjectsQueryKey() }),
      ]);
    },
  });
  const close = () => {
    setPreview(undefined);
    remove.reset();
  };
  return (
    <Card>
      <div className="stack">
        <h2>Remove organization</h2>
        <p className="muted">
          Removing deletes the organization and its projects from Lanyard. Nothing changes on
          GitHub: people keep their access, and teams and repository roles stay.
        </p>
        <div className="actions">
          <Button
            severity="danger"
            variant="outlined"
            disabled={remove.isPending}
            onClick={() => {
              remove.mutate({ id: org.id, preview: true });
            }}
          >
            Remove organization
          </Button>
        </div>
        {!preview && <ErrorMessage error={remove.error} />}
        {preview && (
          <ModalDialog header={`Remove ${org.login} from Lanyard?`} onClose={close}>
            <div className="stack">
              <p>
                {preview.projects === 1 ? '1 project' : `${String(preview.projects)} projects`} and
                the records of{' '}
                {preview.peopleWithAccess === 1
                  ? '1 person'
                  : `${String(preview.peopleWithAccess)} people`}{' '}
                with access are deleted from Lanyard. Their access on GitHub stays, and Lanyard no
                longer ends it. Pending GitHub changes for the organization are cancelled.
              </p>
              <ErrorMessage error={remove.error} />
              <div className="actions">
                <Button
                  severity="danger"
                  disabled={remove.isPending}
                  onClick={() => {
                    remove.mutate({ id: org.id });
                  }}
                >
                  Remove organization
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

function Organization({ id }: { id: string }) {
  const org = useGetOrganization({ id });
  const projects = useListOrganizationProjects({ id });
  return (
    <Page title={org.data?.login ?? 'Organization'}>
      <div className="stack">
        <BackLink to="/manage/platform/orgs">Organizations</BackLink>
        <ErrorMessage error={org.error ?? projects.error} />
        {(org.isPending || projects.isPending) && <Loading />}
        {org.data && <InstallationCard org={org.data} />}
        {org.data?.state === 'READY' && <OrganizationOwners id={id} />}
        <div className="split">
          <h2>Projects</h2>
          {org.data?.state === 'READY' && (
            <Link to={`/manage/platform/orgs/${id}/projects/new`} {...buttonAttributes()}>
              New project
            </Link>
          )}
        </div>
        {projects.data?.length === 0 && <Blank title="No projects in this organization" />}
        <ul className="card-grid">
          {projects.data?.map((project) => (
            <li key={project.id}>
              <Card>
                <div className="stack">
                  <h3 className="card-title">
                    <Link to={`/manage/projects/${project.id}/settings`}>{project.name}</Link>
                  </h3>
                  <p className="muted">{project.description}</p>
                </div>
              </Card>
            </li>
          ))}
        </ul>
        {org.data && <DeleteOrganization org={org.data} />}
      </div>
    </Page>
  );
}

export function OrganizationPage() {
  const { id } = useParams();
  return <RequireAccount admin>{() => id && <Organization id={id} />}</RequireAccount>;
}

export function RepositoryPicker({
  repositories,
  selected,
  onChange,
}: {
  repositories: readonly OrgRepository[];
  selected: readonly number[];
  onChange: (selection: number[]) => void;
}) {
  return (
    <fieldset className="repo-picker">
      <legend>Repositories</legend>
      {repositories.length === 0 && <p>No repositories are available.</p>}
      {repositories.map((repo) => (
        <label className="choice" key={repo.githubRepoId}>
          <Checkbox
            checked={selected.includes(repo.githubRepoId)}
            onChange={(event) => {
              onChange(
                event.currentTarget.checked
                  ? [...selected, repo.githubRepoId]
                  : selected.filter((id) => id !== repo.githubRepoId),
              );
            }}
          />
          <span>
            {repo.fullName}
            {repo.mappedIn.length > 0 && (
              <small className="muted"> · Mapped in {repo.mappedIn.join(', ')}</small>
            )}
          </span>
        </label>
      ))}
    </fieldset>
  );
}

function NewProject({ id }: { id: string }) {
  const [name, setName] = useState('');
  const [description, setDescription] = useState('');
  const [developers, setDevelopers] = useState('');
  const [maintainers, setMaintainers] = useState('');
  const [repositories, setRepositories] = useState<number[]>([]);
  const [open, setOpen] = useState(true);
  const [reviewed, setReviewed] = useState<{ body: CreateProject; result: ProjectSetupPreview }>();
  const org = useGetOrganization({ id });
  const repos = useListOrganizationRepositories(org.data?.state === 'READY' ? { id } : skipToken);
  const navigate = useNavigate();
  const cache = useQueryClient();
  const preview = useCreateProject({
    onSuccess: (result, args) => {
      if ('refusals' in result) setReviewed({ body: args.body, result });
    },
  });
  const create = useCreateProject({
    onSuccess: async (result) => {
      if ('id' in result) {
        await Promise.all([
          cache.invalidateQueries({ queryKey: listProjectsQueryKey() }),
          cache.invalidateQueries({ queryKey: listOrganizationProjectsQueryKey({ id }) }),
          cache.invalidateQueries({ queryKey: listOrganizationsQueryKey() }),
          cache.invalidateQueries({ queryKey: getOrganizationQueryKey({ id }) }),
        ]);
        await navigate(`/manage/projects/${result.id}/settings`);
      }
    },
  });
  const body: CreateProject = {
    name: name.trim(),
    description: description.trim(),
    repositoryIds: repositories,
    acceptsRequests: open,
    ...(developers.trim() && { developersTeamName: developers.trim() }),
    ...(maintainers.trim() && { maintainersTeamName: maintainers.trim() }),
  };
  const current =
    reviewed?.body && JSON.stringify(reviewed.body) === JSON.stringify(body)
      ? reviewed.result
      : undefined;
  return (
    <Page
      title="New project"
      description={org.data?.login ? `GitHub organization ${org.data.login}` : undefined}
      narrow
    >
      <div className="stack">
        <BackLink to={`/manage/platform/orgs/${id}`}>Back to organization</BackLink>
        <ErrorMessage error={org.error ?? repos.error ?? preview.error ?? create.error} />
        {org.isPending && <Loading />}
        {org.data && org.data.state !== 'READY' && (
          <Message severity="warn">Check the installation before creating a project.</Message>
        )}
        {org.data?.state === 'READY' && (
          <Card>
            <form
              className="stack"
              onSubmit={(event) => {
                event.preventDefault();
                preview.mutate({ id, preview: true, body });
              }}
            >
              <FormField label="Project name" required>
                {(field) => (
                  <Input
                    {...field}
                    value={name}
                    onChange={(event) => {
                      setName(event.currentTarget.value);
                    }}
                    maxLength={100}
                    required
                  />
                )}
              </FormField>
              <FormField label="Description" required>
                {(field) => (
                  <Textarea
                    {...field}
                    value={description}
                    onChange={(event) => {
                      setDescription(event.currentTarget.value);
                    }}
                    maxLength={2000}
                    rows={4}
                    required
                  />
                )}
              </FormField>
              {repos.isPending ? (
                <Loading compact />
              ) : (
                <RepositoryPicker
                  repositories={repos.data ?? []}
                  selected={repositories}
                  onChange={setRepositories}
                />
              )}
              <FormField
                label="Developers team name"
                hint="Leave blank to use the project slug followed by -developers."
              >
                {(field) => (
                  <Input
                    {...field}
                    value={developers}
                    onChange={(event) => {
                      setDevelopers(event.currentTarget.value);
                    }}
                    maxLength={100}
                  />
                )}
              </FormField>
              <FormField
                label="Maintainers team name"
                hint="Leave blank to use the project slug followed by -maintainers."
              >
                {(field) => (
                  <Input
                    {...field}
                    value={maintainers}
                    onChange={(event) => {
                      setMaintainers(event.currentTarget.value);
                    }}
                    maxLength={100}
                  />
                )}
              </FormField>
              <label className="choice">
                <Checkbox
                  checked={open}
                  onChange={(event) => {
                    setOpen(event.currentTarget.checked);
                  }}
                />{' '}
                Accept requests when setup is complete
              </label>
              <div className="actions">
                <Button
                  type="submit"
                  disabled={
                    !repositories.length || !body.name || !body.description || preview.isPending
                  }
                >
                  Preview setup
                </Button>
              </div>
            </form>
          </Card>
        )}
        {current && (
          <Card>
            <div className="stack">
              <h2>Setup preview</h2>
              <ul className="numbered">
                {current.teams.map((team) => (
                  <li key={team.role}>
                    {team.name} · {team.repositoryRole} repository access
                  </li>
                ))}
              </ul>
              {current.warnings.map((warning) => (
                <Message severity="warn" key={warning}>
                  {warning}
                </Message>
              ))}
              {current.refusals.map((refusal) => (
                <Message severity="error" key={refusal}>
                  {refusal}
                </Message>
              ))}
              <div className="actions">
                <Button
                  disabled={Boolean(current.refusals.length) || create.isPending}
                  onClick={() => {
                    create.mutate({ id, body });
                  }}
                >
                  Create project
                </Button>
              </div>
            </div>
          </Card>
        )}
      </div>
    </Page>
  );
}

export function NewProjectPage() {
  const { id } = useParams();
  return <RequireAccount admin>{() => id && <NewProject id={id} />}</RequireAccount>;
}
