import { useId } from 'react';
import { Button, Input, buttonAttributes } from '@tumaet/ui-react';
import { useSearchParams } from 'react-router';
import { useListAuditEvents } from '../../api/generated/api/audit-hooks';
import type { ListAuditEventsParams } from '../../api/generated/api/audit-api';
import type { AuditEntryView } from '../../api/generated/models/audit-entry-view';
import { Blank, ErrorMessage, Loading, Page, RequireAccount, TableScroll, label } from '../common';

const pageSize = 50;

const timeFormat = new Intl.DateTimeFormat('en-GB', {
  dateStyle: 'medium',
  timeStyle: 'short',
  timeZone: 'Europe/Berlin',
});

const berlinHour = new Intl.DateTimeFormat('en-GB', {
  timeZone: 'Europe/Berlin',
  hour: '2-digit',
  hourCycle: 'h23',
});

/** The start of a day in Europe/Berlin as an instant; with `next`, the start of the following day. */
export function dayStart(day: string, next = false) {
  const midnight = new Date(`${day}T00:00:00Z`);
  if (next) midnight.setUTCDate(midnight.getUTCDate() + 1);
  // Berlin is one or two hours ahead of UTC; its hour at UTC midnight is that offset.
  const offset = Number(berlinHour.format(midnight));
  return new Date(midnight.getTime() - offset * 60 * 60 * 1000).toISOString();
}

function useFilters(): [
  ListAuditEventsParams,
  URLSearchParams,
  (next: Record<string, string | undefined>) => void,
] {
  const [search, setSearch] = useSearchParams();
  const from = search.get('from');
  const to = search.get('to');
  const filters: ListAuditEventsParams = {
    q: search.get('q') ?? undefined,
    action: search.get('action') ?? undefined,
    project: search.get('project') ?? undefined,
    organization: search.get('organization') ?? undefined,
    affectedUser: search.get('affectedUser') ?? undefined,
    actor: search.get('actor') ?? undefined,
    from: from ? dayStart(from) : undefined,
    to: to ? dayStart(to, true) : undefined,
    sort: search.get('sort') === 'oldest' ? 'oldest' : undefined,
    page: Number(search.get('page') ?? 0),
    size: pageSize,
  };
  function update(next: Record<string, string | undefined>) {
    const params = new URLSearchParams(search);
    Object.entries(next).forEach(([key, value]) => {
      if (value) params.set(key, value);
      else params.delete(key);
    });
    if (!('page' in next)) params.delete('page');
    setSearch(params, { replace: true });
  }
  return [filters, search, update];
}

function exportUrl(filters: ListAuditEventsParams, format: 'csv' | 'json') {
  const params = new URLSearchParams();
  Object.entries(filters).forEach(([key, value]) => {
    if (value !== undefined && key !== 'page' && key !== 'size') params.set(key, String(value));
  });
  params.set('format', format);
  return `/api/audit-events?${params.toString()}`;
}

function person(name: string | undefined, tumId: string | undefined) {
  if (!name && !tumId) return undefined;
  return name ? `${name}${tumId ? ` (${tumId})` : ''}` : tumId;
}

function Change({ entry }: { entry: AuditEntryView }) {
  const parts = [
    entry.oldValue || entry.newValue
      ? `${entry.oldValue ?? '—'} → ${entry.newValue ?? '—'}`
      : undefined,
    entry.details,
  ].filter(Boolean);
  return parts.length ? <span className="preserve-lines">{parts.join('\n')}</span> : <>—</>;
}

/**
 * The audit log (spec 015 US1–US3, OVW-5): maintainers see their projects, org admins their organizations and
 * platform admins everything. The server applies the scope.
 */
function Audit() {
  const [filters, search, update] = useFilters();
  const ids = { q: useId(), action: useId(), from: useId(), to: useId(), sort: useId() };
  const events = useListAuditEvents(filters);
  const page = filters.page ?? 0;
  const data = events.data;
  return (
    <Page
      title="Audit log"
      description="Who changed what, for the projects and organizations you manage."
      action={
        <div className="actions">
          <a
            {...buttonAttributes({ variant: 'outlined' })}
            href={exportUrl(filters, 'csv')}
            download
          >
            Export CSV
          </a>
          <a
            {...buttonAttributes({ variant: 'outlined' })}
            href={exportUrl(filters, 'json')}
            download
          >
            Export JSON
          </a>
        </div>
      }
    >
      <div className="stack">
        <form
          className="member-filters"
          role="search"
          onSubmit={(event) => {
            event.preventDefault();
            const form = new FormData(event.currentTarget);
            const text = (key: string) => {
              const value = form.get(key);
              return typeof value === 'string' && value.trim() ? value.trim() : undefined;
            };
            update({ q: text('q'), action: text('action') });
          }}
        >
          <div className="stack">
            <label htmlFor={ids.q}>Search</label>
            <Input
              id={ids.q}
              name="q"
              type="search"
              placeholder="Action, subject or details"
              defaultValue={search.get('q') ?? ''}
            />
          </div>
          <div className="stack">
            <label htmlFor={ids.action}>Action</label>
            <Input
              id={ids.action}
              name="action"
              placeholder="For example MEMBERSHIP_REVOKED"
              defaultValue={search.get('action') ?? ''}
            />
          </div>
          <div className="stack">
            <label htmlFor={ids.from}>From</label>
            <Input
              id={ids.from}
              type="date"
              value={search.get('from') ?? ''}
              onChange={(event) => {
                update({ from: event.currentTarget.value || undefined });
              }}
            />
          </div>
          <div className="stack">
            <label htmlFor={ids.to}>To</label>
            <Input
              id={ids.to}
              type="date"
              value={search.get('to') ?? ''}
              onChange={(event) => {
                update({ to: event.currentTarget.value || undefined });
              }}
            />
          </div>
          <div className="stack">
            <label htmlFor={ids.sort}>Order</label>
            <select
              id={ids.sort}
              className="native-select"
              value={filters.sort ?? 'newest'}
              onChange={(event) => {
                update({
                  sort: event.currentTarget.value === 'oldest' ? 'oldest' : undefined,
                });
              }}
            >
              <option value="newest">Newest first</option>
              <option value="oldest">Oldest first</option>
            </select>
          </div>
          <Button type="submit" variant="outlined">
            Search
          </Button>
        </form>
        <ErrorMessage error={events.error} />
        {events.isPending && <Loading />}
        {data?.total === 0 && <Blank title="No events match these filters" />}
        {data && data.total > 0 && (
          <TableScroll label="Audit events">
            <table className="data-table">
              <caption className="visually-hidden">
                {data.total} {data.total === 1 ? 'event' : 'events'}
              </caption>
              <thead>
                <tr>
                  <th scope="col">Time</th>
                  <th scope="col">Action</th>
                  <th scope="col">By</th>
                  <th scope="col">Person</th>
                  <th scope="col">Where</th>
                  <th scope="col">Change</th>
                </tr>
              </thead>
              <tbody>
                {data.items.map((entry) => (
                  <tr key={entry.id}>
                    <td>{timeFormat.format(new Date(entry.occurredAt))}</td>
                    <td>{label(entry.action)}</td>
                    <td>
                      {person(entry.actorName, entry.actorTumId) ??
                        (entry.actorType === 'USER' ? 'Someone' : label(entry.actorType))}
                    </td>
                    <td>{person(entry.affectedUserName, entry.affectedUserTumId) ?? '—'}</td>
                    <td>
                      {entry.projectName ?? entry.organizationLogin ?? '—'}
                      {entry.projectName && entry.organizationLogin && (
                        <span className="muted small"> · {entry.organizationLogin}</span>
                      )}
                    </td>
                    <td>
                      <Change entry={entry} />
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </TableScroll>
        )}
        {data && data.total > pageSize && (
          <div className="actions">
            <Button
              variant="outlined"
              disabled={page === 0}
              onClick={() => {
                update({ page: String(page - 1) });
              }}
            >
              Previous page
            </Button>
            <span>
              Page {page + 1} of {Math.ceil(data.total / pageSize)}
            </span>
            <Button
              variant="outlined"
              disabled={(page + 1) * pageSize >= data.total}
              onClick={() => {
                update({ page: String(page + 1) });
              }}
            >
              Next page
            </Button>
          </div>
        )}
      </div>
    </Page>
  );
}

export function AuditPage() {
  return <RequireAccount>{() => <Audit />}</RequireAccount>;
}
