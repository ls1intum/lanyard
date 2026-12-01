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
      title="Projects you can request access to"
      description="Find the AET project you work on."
    >
      <div className="filter-bar">
        <FormField label="Search projects">
          <Input
            type="search"
            value={search}
            onChange={(event) => {
              setSearch(event.currentTarget.value);
            }}
          />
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
                <div className="stack project-body">
                  <div className="split">
                    <div>
                      <h2>{project.name}</h2>
                      <span className="muted">{project.organizationLogin}</span>
                    </div>
                    <Tag severity={project.openForRequests.open ? 'success' : 'secondary'}>
                      {project.openForRequests.open ? 'Open' : 'Closed'}
                    </Tag>
                  </div>
                  <p>{project.description}</p>
                  {!!project.maintainerNames.length && (
                    <p className="muted">Maintained by {project.maintainerNames.join(', ')}</p>
                  )}
                  <div className="actions project-actions">
                    {membership ? (
                      <Link {...buttonAttributes({ variant: 'outlined' })} to="/access">
                        {membership.status === 'ACTIVE' ? 'Member' : 'Access in progress'}
                      </Link>
                    ) : request ? (
                      <Link
                        {...buttonAttributes({ variant: 'outlined' })}
                        to={`/requests/${request.id}`}
                      >
                        Requested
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
                      <Link to={`/manage/projects/${project.id}/settings`}>Manage project</Link>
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
