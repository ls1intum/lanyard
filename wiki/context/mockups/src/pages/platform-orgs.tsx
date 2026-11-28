import { useMemo, useState } from 'react';
import { Button, buttonAttributes, Menu, MenuItem, Message, SearchField, Select, SortableColumnHeader, Table, type TableSortEvent } from '@tumaet/ui-react';
import type { PageMeta } from '../pages';
import { Icon } from '../icons';
import { ORGS, type PlatformOrg } from '../components/platform-data';
import { AppStateTag, EnforcementTag, OrgStatusTag } from '../components/platform-parts';

export const meta: PageMeta = {
  title: 'Organizations', role: 'platform', current: 'manage', side: 'platform', sideActive: 'orgs',
  description: 'All GitHub organizations managed with Lanyard, with status and GitHub App installation.',
};

const STATUS_OPTIONS = [
  { label: 'All statuses', value: 'all' }, { label: 'Active', value: 'active' }, { label: 'Inactive', value: 'inactive' }, { label: 'Dry run', value: 'dry-run' },
];

export default function PlatformOrgs() {
  const [query, setQuery] = useState('');
  const [status, setStatus] = useState<unknown>('all');
  const [sort, setSort] = useState<TableSortEvent>({ field: 'login', order: 1 });
  const [notice, setNotice] = useState<string | null>(null);

  const rows = useMemo(() => {
    const q = query.trim().toLowerCase();
    const list = ORGS.filter((o) => (!q || o.login.includes(q)) && (status === 'all' || (status === 'dry-run' ? o.enforcement === 'dry-run' : o.status === status)));
    const key = (o: PlatformOrg) => (sort.field === 'login' ? o.login : sort.field === 'status' ? o.status : sort.field === 'projects' ? o.projects : o.members);
    return [...list].sort((a, b) => (key(a) < key(b) ? -1 : key(a) > key(b) ? 1 : 0) * sort.order);
  }, [query, status, sort]);

  const active = ORGS.filter((o) => o.status === 'active').length;
  const inactive = ORGS.length - active;

  return (
    <div className="container page">
      <div className="page-head page-head--row">
        <div>
          <h1>Organizations</h1>
          <p>GitHub organizations managed with Lanyard. An organization becomes active when the GitHub App is installed on all its repositories and Lanyard has checked it.</p>
        </div>
        <a href="add-org.html" {...buttonAttributes()}><Icon name="plus" /> Add organization</a>
      </div>

      {inactive > 0 && (
        <Message severity="warn" icon={<Icon name="alert-triangle" />} className="platform-statusline">
          {inactive === 1 ? '1 organization is inactive' : `${inactive} organizations are inactive`} because the GitHub App is not installed yet. Nobody can request access in an inactive organization.
          {' '}<a href="add-org.html?step=2">Open the installation steps for aet-research</a>.
        </Message>
      )}
      {notice && <Message severity="warn" icon={<Icon name="alert-triangle" />} dismissible onDismiss={() => setNotice(null)} className="platform-statusline">{notice}</Message>}

      <div className="platform-toolbar">
        <SearchField aria-label="Find an organization" placeholder="Find an organization" value={query} onChange={setQuery} />
        <Select className="platform-toolbar__select" aria-label="Filter by status" optionLabel="label" optionValue="value" options={STATUS_OPTIONS} value={status} onChange={setStatus} />
        <span className="muted small" role="status">{ORGS.length} organizations, {active} active, {inactive} inactive. Showing {rows.length}.</span>
      </div>

      <div className="platform-tablewrap">
        <Table sortField={sort.field} sortOrder={sort.order} onSortChange={setSort} rowHover>
          <caption className="sr-only">Organizations managed with Lanyard</caption>
          <thead>
            <tr>
              <SortableColumnHeader field="login">Organization</SortableColumnHeader>
              <SortableColumnHeader field="status">Status</SortableColumnHeader>
              <th scope="col">GitHub App</th>
              <th scope="col">Owners</th>
              <SortableColumnHeader field="projects">Projects</SortableColumnHeader>
              <SortableColumnHeader field="members">Members</SortableColumnHeader>
              <th scope="col"><span className="sr-only">Actions</span></th>
            </tr>
          </thead>
          <tbody>
            {rows.map((o) => (
              <tr key={o.login}>
                <th scope="row">
                  <div className="platformorgs-name">
                    {o.status === 'active' ? <a href="org.html">{o.login}</a> : <span>{o.login}</span>}
                    <span className="small muted">github.com/{o.login}</span>
                  </div>
                </th>
                <td>
                  <div className="platformorgs-tags">
                    <OrgStatusTag org={o} />
                    <EnforcementTag org={o} />
                  </div>
                </td>
                <td>
                  <div className="platformorgs-name">
                    <AppStateTag org={o} />
                    <span className="small muted">Checked {o.checked}</span>
                  </div>
                </td>
                <td>{o.owners.length === 0 ? <span className="muted">Read after setup</span> : <a href="org-admins.html" aria-label={`${o.owners.length} owners of ${o.login}`}>{o.owners.length}</a>}</td>
                <td>{o.projects}</td>
                <td>{o.members}</td>
                <td>
                  <div className="platform-actions">
                    {o.status === 'inactive' && <a href="add-org.html?step=2" {...buttonAttributes({ severity: 'secondary', size: 'small' })}>Finish setup</a>}
                    <Menu
                      placement="bottom-end"
                      trigger={<Button variant="text" severity="secondary" rounded icon={<Icon name="dots-vertical" />} aria-label={`Actions for ${o.login}`} />}
                    >
                      {o.status === 'active' && <MenuItem href="org.html" icon={<Icon name="folders" />}>Open projects</MenuItem>}
                      {o.status === 'active' && <MenuItem href="project-new.html" icon={<Icon name="plus" />}>New project</MenuItem>}
                      <MenuItem href="org-admins.html" icon={<Icon name="user-check" />}>Organization admins (owners)</MenuItem>
                      <MenuItem
                        icon={<Icon name="refresh" />}
                        onClick={() => setNotice(o.status === 'active'
                          ? `Checked ${o.login} just now: the GitHub App is installed on all repositories with all permissions, and the owners are read again.`
                          : `Checked ${o.login} just now: Lanyard cannot find an installation of the GitHub App. The organization stays inactive.`)}
                      >
                        Verify installation again
                      </MenuItem>
                      <MenuItem href="add-org.html?step=2" icon={<Icon name="file-text" />}>Installation steps for the owner</MenuItem>
                    </Menu>
                  </div>
                </td>
              </tr>
            ))}
            {rows.length === 0 && <tr><td colSpan={7} className="muted">No organization matches.</td></tr>}
          </tbody>
        </Table>
      </div>
      <p className="small muted platformorgs-foot">Dry run means Lanyard reports access that bypasses the app but removes nothing. Every new organization starts in dry run until an organization admin switches enforcement on. See also the <a href="audit.html">audit log</a>.</p>
    </div>
  );
}
