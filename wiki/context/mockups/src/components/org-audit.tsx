/** The audit log (MEM-5, OVW-5): used by the org admin (audit.html) and the platform admin (audit-platform.html). */
import { useMemo, useState } from 'react';
import { Button, DatePicker, FormField, Menu, MenuItem, Paginator, SearchField, Select, SortableColumnHeader, Table, Tag, type TableSortEvent } from '@tumaet/ui-react';
import { Icon } from '../icons';
import { fmt, plural } from './dates';
import {
  AUDIT, AUDIT_ORGS, AUDIT_PLATFORM_EXTRA, AUDIT_PROJECTS, AUDIT_TYPE_LABEL, ORG, RETENTION_MONTHS,
  type AuditEntry, type AuditType,
} from './org-data';
import { fmtAt, OrgConfirmScope, OrgStatus, parseAt } from './org-ui';

export type AuditScope = 'org' | 'platform';

const TYPE_OPTIONS = [{ value: 'all', label: 'All events' }, ...(Object.keys(AUDIT_TYPE_LABEL) as AuditType[]).map((t) => ({ value: t, label: AUDIT_TYPE_LABEL[t] }))];
const ACTOR_OPTIONS = [{ value: 'all', label: 'People and Lanyard' }, { value: 'people', label: 'People only' }, { value: 'system', label: 'Lanyard only (automatic)' }];
const day0 = (iso: string) => iso.slice(0, 10);
const iso = (d: Date) => `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`;

function Changes({ e }: { e: AuditEntry }) {
  if (e.changes) {
    return (
      <div className="audit-changes">
        {e.changes.map((c) => (
          <dl key={c.field} className="audit-change">
            <dt className="small muted">{c.field}</dt>
            <dd><span className="audit-change__label">Old</span> {c.from}</dd>
            <dd><span className="audit-change__label">New</span> {c.to}</dd>
          </dl>
        ))}
      </div>
    );
  }
  return <span>{e.detail ?? <span className="muted">No further details</span>}</span>;
}

function AuditLog({ scope }: { scope: AuditScope }) {
  const platform = scope === 'platform';
  const all = useMemo(() => (platform ? [...AUDIT, ...AUDIT_PLATFORM_EXTRA] : AUDIT), [platform]);
  const [query, setQuery] = useState('');
  const [type, setType] = useState<string>('all');
  const [org, setOrg] = useState<string>('all');
  const [project, setProject] = useState<string>('all');
  const [actor, setActor] = useState<string>('all');
  const [from, setFrom] = useState<Date | null>(null);
  const [to, setTo] = useState<Date | null>(null);
  const [sort, setSort] = useState<TableSortEvent>({ field: 'at', order: -1 });
  const [page, setPage] = useState(0);
  const [size, setSize] = useState(10);
  const [status, setStatus] = useState('');

  const rows = useMemo(() => {
    const q = query.trim().toLowerCase();
    const list = all.filter((e) => {
      if (type !== 'all' && e.type !== type) return false;
      if (org !== 'all' && e.org !== org) return false;
      if (project !== 'all' && e.project !== project) return false;
      if (actor === 'people' && e.system) return false;
      if (actor === 'system' && !e.system) return false;
      if (from && day0(e.at) < iso(from)) return false;
      if (to && day0(e.at) > iso(to)) return false;
      if (!q) return true;
      const hay = [e.actor, e.action, e.project, e.subject, e.detail, e.org, ...(e.changes ?? []).flatMap((c) => [c.field, c.from, c.to])].join(' ').toLowerCase();
      return hay.includes(q);
    });
    const key = (e: AuditEntry) => (sort.field === 'actor' ? e.actor : sort.field === 'action' ? e.action : e.at);
    return list.sort((a, b) => (key(a) < key(b) ? -1 : key(a) > key(b) ? 1 : 0) * sort.order);
  }, [all, query, type, org, project, actor, from, to, sort]);

  const filtered = query || type !== 'all' || org !== 'all' || project !== 'all' || actor !== 'all' || from || to;
  const reset = () => { setQuery(''); setType('all'); setOrg('all'); setProject('all'); setActor('all'); setFrom(null); setTo(null); setPage(0); };
  const oldest = all.reduce((m, e) => (e.at < m ? e.at : m), all[0]!.at);
  const lastPage = Math.max(0, Math.ceil(rows.length / size) - 1);
  const current = Math.min(page, lastPage);
  const visible = rows.slice(current * size, current * size + size);
  const f = <T,>(set: (v: T) => void) => (v: T) => { set(v); setPage(0); };

  return (
    <div className="container page">
      <div className="page-head page-head--row">
        <div>
          <h1>Audit log{platform ? '' : ` of ${ORG}`}</h1>
          <p>{platform ? 'Who did what, in all organizations.' : 'Who did what in this organization.'} Every request, decision, removal, check result and configuration change is listed with time and person. For configuration changes the old and the new value are shown.</p>
        </div>
        <Menu
          placement="bottom-end"
          trigger={<Button severity="secondary" icon={<Icon name="upload" />}>Export</Button>}
        >
          <MenuItem icon={<Icon name="file-text" />} onClick={() => setStatus(`Placeholder: a CSV file with the ${plural(rows.length, 'entry', 'entries')} of the current filter would download now.`)}>Export as CSV</MenuItem>
          <MenuItem icon={<Icon name="file-text" />} onClick={() => setStatus(`Placeholder: a JSON file with the ${plural(rows.length, 'entry', 'entries')} of the current filter would download now.`)}>Export as JSON</MenuItem>
        </Menu>
      </div>

      <OrgStatus onDismiss={() => setStatus('')}>{status}</OrgStatus>

      <p className="audit-retention">
        <Icon name="clock" size="sm" />
        <span>
          <strong>Retention: {RETENTION_MONTHS} months.</strong> A daily job deletes older entries. The oldest entry now is from {fmt(parseAt(oldest))}.
          The time is set in the server configuration{platform ? '' : ' by the platform admins'}.
        </span>
      </p>

      <section aria-labelledby="audit-filters" className="audit-filters">
        <h2 id="audit-filters" className="sr-only">Filters</h2>
        <FormField label="Search" className="audit-search">
          <SearchField placeholder="Person, project, GitHub login or value" value={query} onChange={f(setQuery)} />
        </FormField>
        <FormField label="Event" controlId="audit-type">
          <Select id="audit-type" options={TYPE_OPTIONS} optionLabel="label" optionValue="value" value={type} onChange={(v) => f(setType)((v as string) ?? 'all')} />
        </FormField>
        {platform && (
          <FormField label="Organization" controlId="audit-org">
            <Select id="audit-org" options={[{ value: 'all', label: 'All organizations' }, ...AUDIT_ORGS.map((o) => ({ value: o, label: o }))]} optionLabel="label" optionValue="value" value={org} onChange={(v) => f(setOrg)((v as string) ?? 'all')} />
          </FormField>
        )}
        <FormField label="Project" controlId="audit-project">
          <Select id="audit-project" options={[{ value: 'all', label: 'All projects' }, ...AUDIT_PROJECTS.map((p) => ({ value: p, label: p }))]} optionLabel="label" optionValue="value" value={project} onChange={(v) => f(setProject)((v as string) ?? 'all')} />
        </FormField>
        <FormField label="Done by" controlId="audit-actor">
          <Select id="audit-actor" options={ACTOR_OPTIONS} optionLabel="label" optionValue="value" value={actor} onChange={(v) => f(setActor)((v as string) ?? 'all')} />
        </FormField>
        <FormField label="From" controlId="audit-from">
          <DatePicker id="audit-from" dateOnly value={from} onChange={f(setFrom)} max={to ?? undefined} />
        </FormField>
        <FormField label="To" controlId="audit-to">
          <DatePicker id="audit-to" dateOnly value={to} onChange={f(setTo)} min={from ?? undefined} />
        </FormField>
      </section>

      <div className="audit-count" role="status" aria-live="polite">
        <span>{plural(rows.length, 'entry', 'entries')}{filtered ? ' match the filters' : ''}</span>
        {filtered ? <Button variant="text" size="small" onClick={reset}>Reset filters</Button> : null}
      </div>

      <div className="org-tablewrap">
        <Table className="org-table audit-table" sortField={sort.field} sortOrder={sort.order} defaultSortOrder={-1} onSortChange={(s) => { setSort(s); setPage(0); }} aria-label="Audit log">
          <thead>
            <tr>
              <SortableColumnHeader field="at">When</SortableColumnHeader>
              <SortableColumnHeader field="actor">Done by</SortableColumnHeader>
              <SortableColumnHeader field="action">What</SortableColumnHeader>
              <th scope="col">About</th>
              <th scope="col">Details, old and new values</th>
            </tr>
          </thead>
          <tbody>
            {visible.map((e) => (
              <tr key={e.id}>
                <th scope="row" className="nowrap">{fmtAt(e.at)}</th>
                <td data-label="Done by">
                  {e.actor}
                  {e.system && <> <Tag size="sm" className="org-tag"><Icon name="robot" size="sm" /> Automatic</Tag></>}
                </td>
                <td data-label="What">
                  {e.action}
                  <div className="small muted">{AUDIT_TYPE_LABEL[e.type]}</div>
                </td>
                <td data-label="About">
                  {[e.subject, e.project].filter(Boolean).join(', ') || <span className="muted">{e.org}</span>}
                  {platform && <div className="small muted">{e.org}</div>}
                </td>
                <td data-label="Details"><Changes e={e} /></td>
              </tr>
            ))}
            {visible.length === 0 && <tr><td colSpan={5}>No entries match the filters.</td></tr>}
          </tbody>
        </Table>
      </div>
      <Paginator
        totalRecords={rows.length}
        page={current}
        pageSize={size}
        pageSizeOptions={[10, 20, 50]}
        onPageChange={setPage}
        onPageSizeChange={(s) => { setSize(s); setPage(0); }}
        aria-label="Audit log pages"
      />
    </div>
  );
}

/** Content of the audit page. `scope="platform"` shows all organizations and adds the organization filter. */
export function OrgAuditPage({ scope = 'org' }: { scope?: AuditScope }) {
  return <OrgConfirmScope><AuditLog scope={scope} /></OrgConfirmScope>;
}
