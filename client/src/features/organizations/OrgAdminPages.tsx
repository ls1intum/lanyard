import { useQueryClient } from '@tanstack/react-query';
import { Button, Card, Tag, buttonAttributes } from '@tumaet/ui-react';
import { Link } from 'react-router';
import {
  listOrganizationAdminsQueryKey,
  useListOrganizationAdmins,
  useListOrganizationProjects,
  useRefreshOrganizationAdmins,
} from '../../api/generated/api/organizations-hooks';
import type { OrganizationRef } from '../../api/generated/models/organization-ref';
import { Blank, ErrorMessage, Loading, Page, RequireAccount, date } from '../common';

function OrganizationCard({ org }: { org: OrganizationRef }) {
  const projects = useListOrganizationProjects({ id: org.id });
  return (
    <Card>
      <div className="stack">
        <div className="split">
          <h2 className="card-title">{org.login}</h2>
          <div className="actions">
            <Link
              {...buttonAttributes({ variant: 'outlined' })}
              to={`/manage/orgs/${org.id}/members`}
            >
              Members
            </Link>
            <Link
              {...buttonAttributes({ variant: 'outlined' })}
              to={`/manage/orgs/${org.id}/enforcement`}
            >
              Access checks
            </Link>
          </div>
        </div>
        <ErrorMessage error={projects.error} />
        {projects.isPending && <Loading />}
        {projects.data?.length === 0 && <Blank title="No projects in this organization" />}
        <ul className="resource-list">
          {projects.data?.map((project) => (
            <li key={project.id}>
              <Link to={`/manage/projects/${project.id}/review`}>{project.name}</Link>
              <span className="muted">
                {project.maintainerNames.length
                  ? `Maintainers: ${project.maintainerNames.join(', ')}`
                  : 'No maintainer'}
              </span>
            </li>
          ))}
        </ul>
      </div>
    </Card>
  );
}

/** "Your organizations" for org admins: the projects of each org and their maintainers (spec 007 FR-015). */
export function YourOrganizationsPage() {
  return (
    <RequireAccount>
      {(me) => (
        <Page
          title="Your organizations"
          description="You own these GitHub organizations, so you decide requests and appoint maintainers in all their projects."
        >
          {me.roles.orgAdminOf.length === 0 && (
            <Blank
              title="You are not an owner of a linked organization"
              description="Owners of a linked GitHub organization appear here after they link their GitHub account."
            />
          )}
          <ul className="review-list">
            {me.roles.orgAdminOf.map((org) => (
              <li key={org.id}>
                <OrganizationCard org={org} />
              </li>
            ))}
          </ul>
        </Page>
      )}
    </RequireAccount>
  );
}

/** The owners of an org on the platform admin's org page, with "Read owners now" (spec 007 US4). */
export function OrganizationOwners({ id }: { id: string }) {
  const owners = useListOrganizationAdmins({ id });
  const cache = useQueryClient();
  const refresh = useRefreshOrganizationAdmins({
    onSuccess: (value) => {
      cache.setQueryData(listOrganizationAdminsQueryKey({ id }), value);
    },
  });
  return (
    <Card>
      <div className="stack">
        <div className="split">
          <h2>Org admins</h2>
          {owners.data && (
            <Tag severity={owners.data.current ? 'success' : 'warn'}>
              {owners.data.current ? 'Up to date' : 'Not read for 24 hours'}
            </Tag>
          )}
        </div>
        <p className="muted">
          The owners of the GitHub organization. Lanyard reads them from GitHub and never changes
          them.
          {owners.data?.readAt && ` Last read ${date(owners.data.readAt)}.`}
        </p>
        <ErrorMessage error={owners.error ?? refresh.error} />
        {owners.isPending && <Loading />}
        {owners.data?.owners.length === 0 && <Blank title="No owners read yet" />}
        <ul className="resource-list">
          {owners.data?.owners.map((owner) => (
            <li key={owner.githubId}>
              <span className="profile">
                <img src={owner.avatarUrl} alt="" width="24" height="24" loading="lazy" />@
                {owner.login}
              </span>
              <span className="muted">
                {owner.tumId
                  ? `${owner.name ?? owner.tumId} · TUM ID ${owner.tumId}`
                  : 'Not in Lanyard'}
              </span>
            </li>
          ))}
        </ul>
        <div className="actions">
          <Button
            variant="outlined"
            disabled={refresh.isPending}
            onClick={() => {
              refresh.mutate({ id });
            }}
          >
            Read owners now
          </Button>
          <Link {...buttonAttributes({ variant: 'text' })} to={`/manage/orgs/${id}/members`}>
            Members
          </Link>
          <Link {...buttonAttributes({ variant: 'text' })} to={`/manage/orgs/${id}/enforcement`}>
            Access checks
          </Link>
        </div>
      </div>
    </Card>
  );
}
