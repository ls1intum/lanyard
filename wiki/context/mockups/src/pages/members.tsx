import { useEffect, useMemo, useState } from 'react';
import { Button, FormField, Input, Menu, MenuItem, Message, SearchField, Select, SortableColumnHeader, Tab, TabList, TabPanel, TabPanels, Table, Tabs, Tag, Textarea, ToggleSwitch, useConfirm } from '@tumaet/ui-react';
import type { PageMeta } from '../pages';
import { Icon } from '../icons';
import { MaintDateDialog } from '../components/maint-dialog';
import { MaintPerson, MaintRoot, StatusTag, useNotice } from '../components/maint-ui';
import {
  APPOINTMENTS, APPOINT_SOON_DAYS, KNOWN_USERS, MEMBERS, ME, ORG, ORG_ADMIN, PROJECT, TODAY, addMonths, daysBetween, fmtDate, maxFrom, memberStatus, plural,
  type Appointment, type Member, type MemberStatus,
} from '../components/maint-data';

type KnownUser = (typeof KNOWN_USERS)[number];

export const meta: PageMeta = {
  title: 'Members of Hyperion', role: 'maintainer', current: 'manage', side: 'project', sideActive: 'members',
  description: 'Members and maintainers of the Hyperion project: search, extend, revoke and grant access. Organization admins also appoint maintainers here.',
};

const FILTERS = [
  { value: 'all', label: 'All statuses' },
  { value: 'active', label: 'Active' },
  { value: 'soon', label: 'Ends soon (within 14 days)' },
  { value: 'invited', label: 'Invitation sent' },
  { value: 'awaiting', label: 'Waiting for acceptance' },
  { value: 'ended', label: 'Ended' },
];
const FAR = new Date(2100, 0, 1);
const MAX = maxFrom(TODAY);
const TUM_ID = /^[a-z]{2}\d{2}[a-z]{3}$/;

function MembersPanel({ members, setMembers, say }: { members: Member[]; setMembers: (m: Member[]) => void; say: (t: string) => void }) {
  const confirm = useConfirm();
  const [query, setQuery] = useState('');
  const [filter, setFilter] = useState('all');
  const [sort, setSort] = useState<{ field: string; order: number }>({ field: 'name', order: 1 });
  const [extend, setExtend] = useState<Member | null>(null);
  const [grant, setGrant] = useState(false);

  const rows = useMemo(() => {
    const q = query.trim().toLowerCase();
    const list = members.filter((m) => (filter === 'all' || memberStatus(m) === filter) && (!q || [m.name, m.tum, m.gh].some((t) => t.toLowerCase().includes(q))));
    return list.sort((a, b) => sort.order * (sort.field === 'end' ? (a.end ?? FAR).getTime() - (b.end ?? FAR).getTime() : a.name.localeCompare(b.name)));
  }, [members, query, filter, sort]);

  const revoke = async (m: Member) => {
    const first = m.name.split(' ')[0];
    const invited = m.kind === 'invited';
    const awaiting = m.kind === 'awaiting';
    const ok = await confirm({
      header: invited ? `Cancel the invitation of ${m.name}?` : awaiting ? `Cancel the access you granted to ${m.name}?` : `Revoke the access of ${m.name} now?`,
      message: invited
        ? `${first} has not accepted the GitHub invitation yet. The invitation is withdrawn and ${first} can send a new request.`
        : awaiting
          ? `${first} has not accepted the code of conduct yet and has no access. The grant is withdrawn and ${first} gets no invitation. The audit log records that you cancelled it.`
          : `${first} loses access to the Hyperion repositories on GitHub right away and leaves the developers team. You cannot undo this. ${first} can send a new request. The audit log records that you revoked it.`,
      acceptLabel: invited ? 'Cancel invitation' : awaiting ? 'Cancel grant' : 'Revoke access',
      rejectLabel: awaiting ? 'Keep grant' : 'Keep access',
      acceptSeverity: 'danger',
      icon: <Icon name="alert-triangle" size="lg" />,
    });
    if (ok) {
      setMembers(members.filter((x) => x.id !== m.id));
      say(invited ? `Invitation of ${m.name} cancelled.` : awaiting ? `The grant for ${m.name} is cancelled.` : `Access of ${m.name} revoked. ${first} was removed from the Hyperion developers team.`);
    }
  };

  return (
    <div className="stack">
      <div className="members-toolbar">
        <SearchField className="members-search" aria-label="Search members" placeholder="Search by name, TUM ID or GitHub account" value={query} onChange={setQuery} />
        <div className="members-filter">
          <label className="sr-only" id="members-filter-l">Filter by status</label>
          <Select aria-labelledby="members-filter-l" options={FILTERS} optionLabel="label" optionValue="value" value={filter} onChange={(v) => setFilter(String(v ?? 'all'))} />
        </div>
        <Button icon={<Icon name="user-check" />} onClick={() => setGrant(true)}>Grant access</Button>
      </div>
      <p className="small muted" role="status">{plural(rows.length, 'person', 'people')} shown.</p>
      <div className="maint-tablewrap members-card">
        <Table className="maint-table" rowHover aria-label="Members of Hyperion" sortField={sort.field} sortOrder={sort.order} onSortChange={(e) => setSort({ field: e.field, order: e.order })}>
          <thead>
            <tr>
              <SortableColumnHeader field="name">Member</SortableColumnHeader>
              <th scope="col">GitHub</th>
              <th scope="col">Status</th>
              <SortableColumnHeader field="end">Valid until</SortableColumnHeader>
              <th scope="col" className="maint-actions"><span className="sr-only">Actions</span></th>
            </tr>
          </thead>
          <tbody>
            {rows.map((m) => {
              const st = memberStatus(m);
              const left = m.end ? daysBetween(TODAY, m.end) : 0;
              return (
                <tr key={m.id}>
                  <th scope="row"><MaintPerson name={m.name} tum={m.tum} /></th>
                  <td data-label="GitHub"><a className="maint-link" href="#">@{m.gh} <Icon name="external-link" size="sm" /></a></td>
                  <td data-label="Status">
                    <div className="members-status">
                      <StatusTag status={st} text={st === 'soon' ? `Ends in ${plural(left, 'day', 'days')}` : undefined} />
                      {m.note && <div className="small muted members-note">{m.note}</div>}
                    </div>
                  </td>
                  <td data-label="Valid until" className="nowrap">{m.end ? fmtDate(m.end) : 'Starts when accepted'}</td>
                  <td data-label="" className="maint-actions">
                    <Menu placement="bottom-end" trigger={<Button severity="secondary" variant="text" rounded icon={<Icon name="dots-vertical" />} aria-label={`Actions for ${m.name}`} />}>
                      {st === 'ended' ? (
                        <MenuItem href="review.html" icon={<Icon name="list-check" />}>Review extension request</MenuItem>
                      ) : (
                        <>
                          <MenuItem icon={<Icon name="calendar-event" />} disabled={st === 'invited' || st === 'awaiting'} onClick={() => setExtend(m)}>Extend access</MenuItem>
                          <MenuItem icon={<Icon name="trash" />} onClick={() => revoke(m)}>{st === 'invited' ? 'Cancel invitation' : st === 'awaiting' ? 'Cancel grant' : 'Revoke access'}</MenuItem>
                        </>
                      )}
                    </Menu>
                  </td>
                </tr>
              );
            })}
            {rows.length === 0 && <tr><td colSpan={5} data-label="">No member matches. Change the search or the status.</td></tr>}
          </tbody>
        </Table>
      </div>

      {extend && (
        <MaintDateDialog
          idPrefix="extend" header={`Extend the access of ${extend.name}`} confirmLabel="Extend access" max={MAX}
          intro={<>The access now ends on <strong>{fmtDate(extend.end!)}</strong>. Choose the new end date. It can be at most {fmtDate(MAX)}, 12 months from today.</>}
          initial={addMonths(extend.end!, 3) <= MAX ? addMonths(extend.end!, 3) : MAX}
          onClose={() => setExtend(null)}
          onConfirm={(end) => {
            setMembers(members.map((x) => (x.id === extend.id ? { ...x, end, note: undefined } : x)));
            say(`Access of ${extend.name} now ends on ${fmtDate(end)}.`);
            setExtend(null);
          }}
        />
      )}
      {grant && (
        <GrantDialog
          onClose={() => setGrant(false)}
          onGrant={(u, end) => {
            const first = u.name.split(' ')[0];
            const row: Member = { id: `grant-${u.value}`, name: u.name, tum: u.value, gh: u.gh, kind: 'awaiting', end, note: `Starts when ${first} accepts the code of conduct` };
            setMembers([...members.filter((x) => x.tum !== u.value), row]);
            say(`Access granted to ${u.name} until ${fmtDate(end)}. It waits for acceptance and starts when ${first} accepts the code of conduct at the next sign-in. The audit log shows that you granted it.`);
            setGrant(false);
          }}
        />
      )}
    </div>
  );
}

/** Direct grant to a known user without a request (REQ-9). */
function GrantDialog({ onClose, onGrant }: { onClose: () => void; onGrant: (user: KnownUser, end: Date) => void }) {
  const [who, setWho] = useState<string | null>(null);
  const [reason, setReason] = useState('');
  return (
    <MaintDateDialog
      idPrefix="grant" header="Grant access without a request" label="Access ends on" confirmLabel="Grant access" max={MAX}
      initial={addMonths(TODAY, 6)} extraValid={!!who && !!reason.trim()} onClose={onClose}
      intro={
        <>
          <p>Choose a person Lanyard knows and who had access before, in any project. They do not need to send a request.</p>
          <p>The person accepts the AET code of conduct and the AET guidelines at their next sign-in. Until then the member list shows <strong>Waiting for acceptance</strong>. The access and the GitHub invitation start only after that.</p>
        </>
      }
      extra={(tried) => (
        <>
          <FormField label="Person" controlId="grant-who" required invalid={tried && !who} error="Choose a person." hint="Only people who had access before can be granted access directly.">
            <Select id="grant-who" filter filterPlaceholder="Search by name or TUM ID" filterAriaLabel="Search known people" options={KNOWN_USERS} optionLabel="label" optionValue="value" value={who} onChange={(v) => setWho(v as string | null)} placeholder="Choose a person" />
          </FormField>
          <FormField label="Reason" controlId="grant-reason" required invalid={tried && !reason.trim()} error="Write a short reason for the audit log." hint="The audit log keeps your reason.">
            <Textarea id="grant-reason" rows={2} value={reason} onChange={(e) => setReason(e.target.value)} />
          </FormField>
        </>
      )}
      onConfirm={(end) => onGrant(KNOWN_USERS.find((u) => u.value === who)!, end)}
    />
  );
}

/**
 * Maintainers of the project and the org admins of its org. Only org admins and platform admins appoint, renew and remove
 * maintainers (PRJ-5); a maintainer sees the list read only. Org admins are the owners on GitHub and have no end date (ORG-4).
 */
function MaintainersPanel({ list, setList, say, canAppoint }: { list: Appointment[]; setList: (a: Appointment[]) => void; say: (t: string) => void; canAppoint: boolean }) {
  const confirm = useConfirm();
  const [renew, setRenew] = useState<Appointment | null>(null);
  const [appoint, setAppoint] = useState(false);
  const [tum, setTum] = useState('');
  const me = canAppoint ? ORG_ADMIN.tum : ME;
  const daysLeft = (a: Appointment) => (a.end ? daysBetween(TODAY, a.end) : Infinity);
  const soon = list.filter((a) => a.role === 'maintainer' && a.tum !== me && daysLeft(a) <= APPOINT_SOON_DAYS);

  const remove = async (a: Appointment) => {
    const ok = await confirm({
      header: `Remove ${a.name} as maintainer?`,
      message: `${a.name.split(' ')[0]} leaves the Hyperion maintainers team on GitHub and can no longer review requests. ${a.name.split(' ')[0]} keeps any developer membership. You can appoint ${a.name.split(' ')[0]} again later.`,
      acceptLabel: 'Remove maintainer', rejectLabel: 'Cancel', acceptSeverity: 'danger', icon: <Icon name="alert-triangle" size="lg" />,
    });
    if (ok) {
      setList(list.filter((x) => x.id !== a.id));
      say(`${a.name} is no longer a maintainer of Hyperion.`);
    }
  };

  return (
    <div className="stack">
      {soon.map((a) => (
        <Message key={a.id} severity="warn" icon={<Icon name="alert-triangle" />}>
          <span className="members-alert">
            <span><strong>{a.name}'s appointment ends in {plural(daysLeft(a), 'day', 'days')}</strong> ({fmtDate(a.end!)}). After that {a.name.split(' ')[0]} is removed from the maintainers team. {canAppoint ? `Renew it to keep ${a.name.split(' ')[0]} as maintainer.` : `An organization admin of ${ORG} or a platform admin can renew it.`}</span>
            {canAppoint && <Button size="small" icon={<Icon name="refresh" />} onClick={() => setRenew(a)}>Renew appointment</Button>}
          </span>
        </Message>
      ))}
      <div className="cluster cluster--between">
        <p className="muted grow">
          {canAppoint
            ? `As organization admin of ${ORG} you appoint, renew and remove the maintainers of ${PROJECT}. Every appointment has an end date, at most 12 months ahead. Nobody renews their own appointment.`
            : `Maintainers review requests and grant access. Every appointment has an end date. The organization admins of ${ORG} and the platform admins appoint, renew and remove maintainers; maintainers cannot. Ask Sophie Krause, organization admin of ${ORG}.`}
        </p>
        {canAppoint && <Button icon={<Icon name="plus" />} onClick={() => setAppoint(true)}>Appoint maintainer</Button>}
      </div>
      <div className="maint-tablewrap members-card">
        <Table className="maint-table" rowHover aria-label="Maintainers and organization admins of Hyperion">
          <thead>
            <tr><th scope="col">Person</th><th scope="col">Role</th><th scope="col">Appointment ends</th><th scope="col" className="maint-actions maint-actions--text">Actions</th></tr>
          </thead>
          <tbody>
            {list.map((a) => {
              const left = daysLeft(a);
              const own = a.tum === me;
              const ending = a.role === 'maintainer' && !own && left <= APPOINT_SOON_DAYS;
              return (
                <tr key={a.id} className={ending ? 'members-row--soon' : undefined}>
                  <th scope="row"><MaintPerson name={a.pending ? a.tum : a.name} tum={a.pending ? 'not signed in yet' : a.tum} extra={own ? ', you' : undefined} /></th>
                  <td data-label="Role">{a.role === 'orgadmin' ? <>Organization admin of {ORG}<div className="small muted">Owner of the GitHub organization, maintainer of every project in it, in no project team</div></> : `Maintainer of ${PROJECT}`}</td>
                  <td data-label="Appointment ends">
                    {a.end ? <span className="nowrap">{fmtDate(a.end)}</span> : <><span className="nowrap">No end date</span><div className="small muted">Owner on GitHub</div></>}
                    {ending && <div><Tag severity="warn" className="maint-tag"><Icon name="alert-triangle" size="sm" />Ends in {plural(left, 'day', 'days')}</Tag></div>}
                  </td>
                  <td data-label="" className="maint-actions maint-actions--text">
                    {a.role === 'orgadmin' ? (
                      <span className="small muted">Owners change on GitHub, not in Lanyard.</span>
                    ) : own ? (
                      <span className="small muted">Your own appointment: an organization admin or a platform admin renews it.</span>
                    ) : !canAppoint ? (
                      <span className="small muted">An organization admin or a platform admin renews or removes this appointment.</span>
                    ) : (
                      <Menu placement="bottom-end" trigger={<Button severity="secondary" variant="text" rounded icon={<Icon name="dots-vertical" />} aria-label={`Actions for ${a.name}`} />}>
                        <MenuItem icon={<Icon name="refresh" />} onClick={() => setRenew(a)}>Renew appointment</MenuItem>
                        <MenuItem icon={<Icon name="trash" />} onClick={() => remove(a)}>Remove as maintainer</MenuItem>
                      </Menu>
                    )}
                  </td>
                </tr>
              );
            })}
          </tbody>
        </Table>
      </div>

      {renew && (
        <MaintDateDialog
          idPrefix="renew" header={`Renew the appointment of ${renew.name}`} confirmLabel="Renew appointment" max={MAX} initial={MAX}
          intro={<>The appointment now ends on <strong>{fmtDate(renew.end!)}</strong>. It can end at most 12 months from today.</>}
          onClose={() => setRenew(null)}
          onConfirm={(end) => { setList(list.map((x) => (x.id === renew.id ? { ...x, end } : x))); say(`${renew.name} is maintainer of Hyperion until ${fmtDate(end)}.`); setRenew(null); }}
        />
      )}
      {appoint && (
        <MaintDateDialog
          idPrefix="appoint" header="Appoint a maintainer" label="Appointment ends on" confirmLabel="Appoint maintainer" max={MAX} initial={MAX}
          extraValid={TUM_ID.test(tum)}
          intro="A maintainer reviews requests, grants access and sees the members and the audit log of Hyperion. You can appoint a person who has not signed in yet."
          extra={(tried) => (
            <FormField label="TUM ID" controlId="appoint-tum" required invalid={tried && !TUM_ID.test(tum)} error="Enter a TUM ID like ge45ghi." hint="Two letters, two digits, three letters.">
              <Input id="appoint-tum" value={tum} onChange={(e) => setTum(e.target.value.trim().toLowerCase())} autoComplete="off" />
            </FormField>
          )}
          onClose={() => { setAppoint(false); setTum(''); }}
          onConfirm={(end) => { setList([...list, { id: tum, name: tum, tum, role: 'maintainer', end, pending: true }]); say(`${tum} is maintainer of Hyperion until ${fmtDate(end)}.`); setAppoint(false); setTum(''); }}
        />
      )}
    </div>
  );
}

function Body() {
  const [members, setMembers] = useState(MEMBERS);
  const [appointments, setAppointments] = useState(APPOINTMENTS);
  const [tab, setTab] = useState<string | number>('members');
  const [asAdmin, setAsAdmin] = useState(false);
  const [notice, say] = useNotice();
  useEffect(() => {
    const q = new URLSearchParams(location.search);
    if (q.get('as') === 'orgadmin') setAsAdmin(true);
    if (q.get('tab') === 'maintainers') setTab('maintainers');
  }, []);
  return (
    <div className="container page">
      <div className="page-head">
        <h1>Members of Hyperion</h1>
        <p>Everyone with access to the Hyperion repositories through the developers team, and the people who maintain the project.</p>
      </div>
      {notice}
      <Tabs value={tab} onChange={setTab}>
        <TabList aria-label="Members and maintainers">
          <Tab value="members">Members ({members.length})</Tab>
          <Tab value="maintainers">Maintainers ({appointments.length})</Tab>
        </TabList>
        <TabPanels>
          <TabPanel value="members" className="members-panel"><MembersPanel members={members} setMembers={setMembers} say={say} /></TabPanel>
          <TabPanel value="maintainers" className="members-panel">
            <MaintainersPanel list={appointments} setList={setAppointments} say={say} canAppoint={asAdmin} />
            <div className="settings-preview members-preview">
              <ToggleSwitch id="preview-orgadmin" checked={asAdmin} onChange={setAsAdmin} />
              <label htmlFor="preview-orgadmin" className="small">Mockup only: show this tab as {ORG_ADMIN.name}, organization admin of {ORG}, who can appoint maintainers</label>
            </div>
          </TabPanel>
        </TabPanels>
      </Tabs>
    </div>
  );
}

export default function Members() {
  return <MaintRoot><Body /></MaintRoot>;
}
