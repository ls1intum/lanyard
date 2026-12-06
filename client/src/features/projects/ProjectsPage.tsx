import { useState } from 'react';
import { Card, FormField, Input, Tag, buttonAttributes } from '@tumaet/ui-react';
import { Link } from 'react-router';
import { useGetMe } from '../../api/generated/api/me-hooks';
import { useListOwnMemberships } from '../../api/generated/api/memberships-hooks';
import { useListProjects } from '../../api/generated/api/projects-hooks';
import { useListOwnRequests } from '../../api/generated/api/requests-hooks';
import { Blank, ErrorMessage, Loading, Page, signInPath } from '../common';

export default function ProjectsPage() {
  const [search, setSearch] = useState('');
  const me = useGetMe();
  const projects = useListProjects();
  const memberships = useListOwnMemberships({ enabled: Boolean(me.data) });
  const requests = useListOwnRequests({ enabled: Boolean(me.data) });
  const term = search.trim().toLowerCase();
  const visible = projects.data?.filter((project) =>
    [project.name, project.organizationLogin, project.description].some((text) =>
      text.toLowerCase().includes(term),
    ),
  );

  return (
    <Page
      title="Projects"
      description="Find the AET project you work on. Each card shows whether you have access or a request in review."
    >
      <div className="filter-bar">
        <FormField label="Search projects">
          {(field) => (
            <Input
              {...field}
              type="search"
              placeholder="Project, organization or description"
              value={search}
              onChange={(event) => {
                setSearch(event.currentTarget.value);
              }}
            />
          )}
        </FormField>
      </div>
      <ErrorMessage error={projects.error ?? memberships.error ?? requests.error} />
      {projects.isPending && <Loading />}
      {visible?.length === 0 && (
        <Blank title={term ? 'No projects match your search' : 'No projects are listed yet'} />
      )}
      <ul className="card-grid">
        {visible?.map((project) => {
          const membership = memberships.data?.find(
            (item) => item.projectId === project.id && item.status !== 'ENDED',
          );
          const request = requests.data?.find(
            (item) => item.projectId === project.id && item.status === 'PENDING',
          );
          const path = `/projects/${project.id}/request`;
          return (
            <li key={project.id}>
              <Card className="project-card">
                <div className="project-body">
                  <div className="card-title">
                    <h2>{project.name}</h2>
                    <span className="muted">{project.organizationLogin}</span>
                  </div>
                  <p>{project.description}</p>
                  {!!project.maintainerNames.length && (
                    <p className="muted small">
                      {project.maintainerNames.length === 1 ? 'Maintainer' : 'Maintainers'}:{' '}
                      {project.maintainerNames.join(', ')}
                    </p>
                  )}
                </div>
                <div className="project-footer">
                  {membership ? (
                    <Tag severity={membership.status === 'ACTIVE' ? 'success' : 'info'}>
                      {membership.status === 'ACTIVE' ? 'You have access' : 'Access in progress'}
                    </Tag>
                  ) : request ? (
                    <Tag severity="info">Request in review</Tag>
                  ) : (
                    <Tag severity={project.openForRequests.open ? 'success' : 'secondary'}>
                      {project.openForRequests.open ? 'Open for requests' : 'Closed for requests'}
                    </Tag>
                  )}
                  <div className="actions">
                    {membership ? (
                      <Link {...buttonAttributes({ variant: 'outlined' })} to="/access">
                        View your access
                      </Link>
                    ) : request ? (
                      <Link
                        {...buttonAttributes({ variant: 'outlined' })}
                        to={`/requests/${request.id}`}
                      >
                        View request
                      </Link>
                    ) : project.openForRequests.open ? (
                      me.data ? (
                        <Link
                          {...buttonAttributes()}
                          to={me.data.openSteps.length ? '/setup' : path}
                        >
                          {me.data.openSteps.length ? 'Set up account' : 'Request access'}
                        </Link>
                      ) : (
                        <a {...buttonAttributes()} href={signInPath(path)}>
                          Sign in to request
                        </a>
                      )
                    ) : null}
                    {me.data?.roles.platformAdmin && (
                      <Link
                        {...buttonAttributes({ variant: 'text', severity: 'secondary' })}
                        to={`/manage/projects/${project.id}/settings`}
                      >
                        Manage project
                      </Link>
                    )}
                  </div>
                </div>
              </Card>
            </li>
          );
        })}
      </ul>
    </Page>
  );
}
