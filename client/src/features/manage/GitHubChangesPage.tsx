import { useId } from 'react';
import { Button, Tag } from '@tumaet/ui-react';
import { useSearchParams } from 'react-router';
import { useListGitHubChanges } from '../../api/generated/api/platform-hooks';
import type { ListGitHubChangesParams } from '../../api/generated/api/platform-api';
import type { GitHubChange } from '../../api/generated/models/git-hub-change';
import { Blank, ErrorMessage, Loading, Page, RequireAccount, TableScroll, label } from '../common';

const pageSize = 50;

type Filter = NonNullable<ListGitHubChangesParams['filter']>;

const filters: [Filter, string][] = [
  ['ATTENTION', 'Failed or retrying'],
  ['FAILED', 'Failed'],
  ['RETRYING', 'Retrying or waiting'],
  ['QUEUED', 'Queued'],
  ['DONE', 'Done'],
  ['ALL', 'All changes'],
];

const timeFormat = new Intl.DateTimeFormat('en-GB', {
  dateStyle: 'medium',
  timeStyle: 'short',
  timeZone: 'Europe/Berlin',
});

function time(value: string) {
  return timeFormat.format(new Date(value));
}

function State({ change }: { change: GitHubChange }) {
  switch (change.state) {
    case 'FAILED':
      return (
        <Tag severity="danger">
          Failed{change.failure ? `: ${label(change.failure).toLowerCase()}` : ''}
        </Tag>
      );
    case 'RETRYING':
      return <Tag severity="warn">Retrying</Tag>;
    case 'QUEUED':
      return <Tag severity="info">Queued</Tag>;
    default:
      return <Tag severity="success">{change.outcome ? label(change.outcome) : 'Done'}</Tag>;
  }
}

/** Where on GitHub the change applies: the organization, then the team or repository. */
function Target({ change }: { change: GitHubChange }) {
  const parts = [change.organizationLogin, change.teamSlug ?? change.repository].filter(Boolean);
  return (
    <>
      {change.projectName ?? (change.projectId ? 'Deleted project' : '—')}
      {parts.length > 0 && (
        <>
          <br />
          <span className="muted small">{parts.join(' / ')}</span>
        </>
      )}
    </>
  );
}

function Details({ change }: { change: GitHubChange }) {
  const lines = [
    change.nextAttemptAt &&
      change.state === 'RETRYING' &&
      `Next attempt ${time(change.nextAttemptAt)}`,
    change.finishedAt && change.state === 'FAILED' && `Failed ${time(change.finishedAt)}`,
    change.finishedAt && change.state === 'DONE' && `Done ${time(change.finishedAt)}`,
    change.lastRequeuedAt && `Queued again ${time(change.lastRequeuedAt)}`,
    change.lastReportedAt && change.state === 'FAILED' && `Mailed ${time(change.lastReportedAt)}`,
  ].filter((line): line is string => typeof line === 'string');
  return (
    <>
      {change.lastError && <p className="change-error">{change.lastError}</p>}
      {lines.map((line) => (
        <span key={line} className="muted small">
          {line}
          <br />
        </span>
      ))}
      {!change.lastError && lines.length === 0 && '—'}
    </>
  );
}

function Changes() {
  const filterId = useId();
  const [search, setSearch] = useSearchParams();
  const requested = search.get('filter');
  const filter = filters.find(([value]) => value === requested)?.[0] ?? 'ATTENTION';
  const page = Math.max(0, Number(search.get('page') ?? 0) || 0);
  const changes = useListGitHubChanges({ filter, page, size: pageSize });
  const data = changes.data;
  const update = (next: { filter?: Filter; page?: number }) => {
    const params = new URLSearchParams(search);
    if (next.filter !== undefined) {
      if (next.filter === 'ATTENTION') params.delete('filter');
      else params.set('filter', next.filter);
      params.delete('page');
    }
    if (next.page !== undefined) {
      if (next.page === 0) params.delete('page');
      else params.set('page', String(next.page));
    }
    setSearch(params);
  };
  return (
    <Page
      title="GitHub changes"
      description="The changes Lanyard makes on GitHub, with their attempts and GitHub's last error. A failing change is retried after 1, 2, 4, 8, 16 and 32 minutes, and every failed change is queued again daily at 02:00."
    >
      <div className="stack">
        {data && (
          <p className="actions" role="status">
            <Tag severity={data.failed > 0 ? 'danger' : 'secondary'}>{data.failed} failed</Tag>
            <Tag severity={data.retrying > 0 ? 'warn' : 'secondary'}>
              {data.retrying} retrying or waiting
            </Tag>
            <Tag severity="secondary">{data.queued} queued</Tag>
          </p>
        )}
        <div className="member-filters">
          <div className="stack">
            <label htmlFor={filterId}>Show</label>
            <select
              id={filterId}
              className="native-select"
              value={filter}
              onChange={(event) => {
                const value = filters.find(([option]) => option === event.currentTarget.value);
                if (value) update({ filter: value[0] });
              }}
            >
              {filters.map(([value, text]) => (
                <option key={value} value={value}>
                  {text}
                </option>
              ))}
            </select>
          </div>
        </div>
        <ErrorMessage error={changes.error} />
        {changes.isPending && <Loading />}
        {data?.items.length === 0 &&
          (filter === 'ATTENTION' ? (
            <Blank
              title="No failed or retrying changes"
              description="Every change reached GitHub or is still queued."
            />
          ) : (
            <Blank title="No changes" />
          ))}
        {data && data.items.length > 0 && (
          <TableScroll label="GitHub changes">
            <table className="data-table">
              <caption className="visually-hidden">
                {data.total} GitHub {data.total === 1 ? 'change' : 'changes'}
              </caption>
              <thead>
                <tr>
                  <th scope="col">Change</th>
                  <th scope="col">Where</th>
                  <th scope="col">Person</th>
                  <th scope="col">State</th>
                  <th scope="col">Failed attempts</th>
                  <th scope="col">Details</th>
                </tr>
              </thead>
              <tbody>
                {data.items.map((change) => (
                  <tr key={change.id}>
                    <td>
                      {label(change.type)}
                      <br />
                      <span className="muted small">#{change.position}</span>
                    </td>
                    <td>
                      <Target change={change} />
                    </td>
                    <td>{change.githubLogin ? `@${change.githubLogin}` : '—'}</td>
                    <td>
                      <State change={change} />
                    </td>
                    <td>
                      {change.state === 'RETRYING'
                        ? `${String(change.attempts)} of ${String(data.maxAttempts)}`
                        : change.attempts || '—'}
                    </td>
                    <td>
                      <Details change={change} />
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
                update({ page: page - 1 });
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
                update({ page: page + 1 });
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

/** The GitHub change log for platform admins: failed and retrying changes with GitHub's error (REQ-6). */
export function GitHubChangesPage() {
  return <RequireAccount admin>{() => <Changes />}</RequireAccount>;
}
