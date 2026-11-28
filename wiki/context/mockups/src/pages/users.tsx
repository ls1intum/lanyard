import { useMemo, useState } from 'react';
import { Button, ConfirmDialog, ConfirmProvider, Menu, MenuItem, Message, SearchField, SortableColumnHeader, Tab, TabList, TabPanel, TabPanels, Table, Tabs, Tag, useConfirm, type TableSortEvent } from '@tumaet/ui-react';
import type { PageMeta } from '../pages';
import { Icon } from '../icons';
import { daysBetween, fmt, plural, TODAY } from '../components/dates';
import { USERS, type PlatformUser } from '../components/platform-data';
import { PlatformPerson } from '../components/platform-parts';

export const meta: PageMeta = {
  title: 'Users', role: 'platform', current: 'manage', side: 'platform', sideActive: 'users',
  description: 'Find a user, offboard or delete them. Idle accounts are purged after two years.',
};

const list = (items: string[]) => items.join(', ');

function PurgeCell({ u }: { u: PlatformUser }) {
  if (!u.purge) return <span className="muted">Not due</span>;
  if (u.purge.blockedUntil) return <Tag severity="warn"><Icon name="hourglass" size="sm" /> Waiting</Tag>;
  return <Tag severity="danger"><Icon name="trash" size="sm" /> Purge in {plural(daysBetween(TODAY, u.purge.on), 'day')}</Tag>;
}

function UsersInner() {
  const confirm = useConfirm();
  const [users, setUsers] = useState<PlatformUser[]>(USERS);
  const [query, setQuery] = useState('');
  const [sort, setSort] = useState<TableSortEvent>({ field: 'name', order: 1 });
  const [status, setStatus] = useState('');

  const rows = useMemo(() => {
    const q = query.trim().toLowerCase();
    const l = users.filter((u) => !q || [u.name, u.tum, u.gh].some((x) => x.toLowerCase().includes(q)));
    const key = (u: PlatformUser): string | number => (sort.field === 'name' ? u.name : sort.field === 'seen' ? u.lastSignIn.getTime() : u.active.length);
    return [...l].sort((a, b) => (key(a) < key(b) ? -1 : key(a) > key(b) ? 1 : 0) * sort.order);
  }, [users, query, sort]);

  const effects = (u: PlatformUser) => {
    const n = u.active.length + u.pending.length;
    return { n, text: n === 0 ? 'has no active or pending memberships' : `${plural(u.active.length, 'active membership')} (${list(u.active) || 'none'}) and ${plural(u.pending.length, 'pending request')}${u.pending.length ? ` (${list(u.pending)})` : ''}` };
  };

  const offboard = async (u: PlatformUser) => {
    const { n } = effects(u);
    const ok = await confirm({
      header: `Offboard ${u.name}?`, acceptLabel: 'Offboard now', rejectLabel: 'Cancel', acceptSeverity: 'danger', icon: <Icon name="alert-triangle" />,
      message: (
        <span className="users-confirm">
          <strong>{plural(n, 'membership')} will end now.</strong>
          <span>{u.name} ({u.tum}) has {effects(u).text}.</span>
          <ul>
            <li>All memberships end today. Open requests are withdrawn.</li>
            <li>{u.name} is removed from the GitHub teams of these projects{u.orgs.length ? ` and from the GitHub organizations ${list(u.orgs)}` : ''}.</li>
            <li>The account, the GitHub link and the audit log stay. {u.name} can request access again.</li>
          </ul>
        </span>
      ),
    });
    if (ok) {
      setUsers((cur) => cur.map((x) => (x.id === u.id ? { ...x, active: [], pending: [], orgs: [] } : x)));
      setStatus(`${u.name} was offboarded. ${plural(n, 'membership')} ended.`);
    }
  };

  const del = async (u: PlatformUser) => {
    const { n } = effects(u);
    const ok = await confirm({
      header: `Delete ${u.name}?`, acceptLabel: 'Delete user', rejectLabel: 'Cancel', acceptSeverity: 'danger', icon: <Icon name="trash" />,
      message: (
        <span className="users-confirm">
          <strong>This cannot be undone.{n > 0 ? ` ${plural(n, 'membership')} will end now.` : ''}</strong>
          <span>{u.name} ({u.tum}, GitHub @{u.gh}) {effects(u).text}.</span>
          <ul>
            <li>All access ends now, as when offboarding{u.orgs.length ? `, including the GitHub organizations ${list(u.orgs)}` : ''}.</li>
            <li>The user record, the link between the TUM account and the GitHub account, and the request details are deleted. The audit log keeps its entries until its retention ends.</li>
            <li>If {u.name} signs in again, they start as a new user and can link a GitHub account again, also a different one.</li>
          </ul>
        </span>
      ),
    });
    if (ok) {
      setUsers((cur) => cur.filter((x) => x.id !== u.id));
      setStatus(`${u.name} was deleted. ${n > 0 ? `${plural(n, 'membership')} ended.` : 'Nothing was active.'}`);
    }
  };

  const table = (data: PlatformUser[], idle: boolean) => (
    <div className="platform-tablewrap">
      <Table sortField={sort.field} sortOrder={sort.order} onSortChange={setSort} rowHover>
        <caption className="sr-only">{idle ? 'Idle accounts' : 'Users'}</caption>
        <thead>
          <tr>
            <SortableColumnHeader field="name">User</SortableColumnHeader>
            <th scope="col">GitHub</th>
            <SortableColumnHeader field="active">Memberships</SortableColumnHeader>
            <th scope="col">Roles</th>
            <SortableColumnHeader field="seen">Last sign-in</SortableColumnHeader>
            {idle && <th scope="col">Purge</th>}
            <th scope="col"><span className="sr-only">Actions</span></th>
          </tr>
        </thead>
        <tbody>
          {data.map((u) => (
            <tr key={u.id}>
              <th scope="row"><PlatformPerson name={u.name} sub={u.tum} /></th>
              <td>@{u.gh}</td>
              <td>
                {u.active.length + u.pending.length === 0 ? <span className="muted">None</span> : (
                  <>
                    {u.active.length > 0 && <div>{u.active.length} active: {list(u.active)}</div>}
                    {u.pending.length > 0 && <div className="small muted">{plural(u.pending.length, 'request')} pending: {list(u.pending)}</div>}
                  </>
                )}
              </td>
              <td>{u.roles.length ? u.roles.map((r) => <Tag key={r} severity="info">{r}</Tag>) : <span className="muted">{u.active.length || u.pending.length ? 'Developer' : 'No role'}</span>}</td>
              <td className="nowrap">{fmt(u.lastSignIn)}</td>
              {idle && (
                <td>
                  <PurgeCell u={u} />
                  <div className="small muted users-purge">{u.purge?.blockedUntil ? `Request details are kept until ${fmt(u.purge.blockedUntil)}` : u.purge ? `Deleted on ${fmt(u.purge.on)}` : ''}</div>
                </td>
              )}
              <td>
                <div className="platform-actions">
                  <Menu placement="bottom-end" trigger={<Button variant="text" severity="secondary" rounded icon={<Icon name="dots-vertical" />} aria-label={`Actions for ${u.name}`} />}>
                    <MenuItem icon={<Icon name="shield-lock" />} disabled={u.self} onClick={() => offboard(u)}>Offboard{u.self ? ' (not yourself)' : '…'}</MenuItem>
                    <MenuItem icon={<Icon name="trash" />} disabled={u.self} onClick={() => del(u)}>Delete user{u.self ? ' (not yourself)' : '…'}</MenuItem>
                  </Menu>
                </div>
              </td>
            </tr>
          ))}
          {data.length === 0 && <tr><td colSpan={idle ? 7 : 6} className="muted">No user matches.</td></tr>}
        </tbody>
      </Table>
    </div>
  );

  const idleRows = rows.filter((u) => u.purge);

  return (
    <div className="container page">
      <div className="page-head">
        <h1>Users</h1>
        <p>Find a person, end all their access at once, or delete their record. Linking a GitHub account is permanent, so deleting the user is the only way to remove or switch the link.</p>
      </div>
      <div className="stack">
        <div role="status" aria-live="polite">{status && <Message severity="success" icon={<Icon name="circle-check" />} dismissible onDismiss={() => setStatus('')}>{status}</Message>}</div>
        <div className="platform-toolbar">
          <SearchField aria-label="Find a user by name, TUM ID or GitHub login" placeholder="Name, TUM ID or GitHub login" value={query} onChange={setQuery} />
          <span className="muted small" role="status">{rows.length} of {users.length} users</span>
        </div>
        <Tabs defaultValue="all">
          <TabList aria-label="User lists">
            <Tab value="all">All users ({rows.length})</Tab>
            <Tab value="idle">Idle accounts ({idleRows.length})</Tab>
          </TabList>
          <TabPanels>
            <TabPanel value="all"><div className="users-panel">{table(rows, false)}</div></TabPanel>
            <TabPanel value="idle">
              <div className="users-panel">
                <Message severity="info" icon={<Icon name="info-circle" />}>
                  An account with no sign-in for <strong>2 years</strong> is deleted automatically by a daily job, together with the GitHub link. It happens only when no membership is pending or active and the request details are gone (they are deleted one year after the last membership ends). You do not need to act.
                </Message>
                {table(idleRows, true)}
              </div>
            </TabPanel>
          </TabPanels>
        </Tabs>
      </div>
      <ConfirmDialog />
    </div>
  );
}

export default function Users() {
  return <ConfirmProvider><UsersInner /></ConfirmProvider>;
}
