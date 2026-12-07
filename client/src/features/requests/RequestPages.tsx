import { useState } from 'react';
import { skipToken, useQueryClient } from '@tanstack/react-query';
import {
  Button,
  Card,
  Checkbox,
  FormField,
  Message,
  ProgressBar,
  Tag,
  Textarea,
  buttonAttributes,
} from '@tumaet/ui-react';
import { Link, useNavigate, useParams } from 'react-router';
import { errorCode } from '../../api/fetcher';
import { useGetAccessPeriods, useGetConduct } from '../../api/generated/api/conduct-hooks';
import {
  useListOwnMemberships,
  useRequestExtension,
} from '../../api/generated/api/memberships-hooks';
import { useGetProject } from '../../api/generated/api/projects-hooks';
import {
  getOwnRequestQueryKey,
  listOwnRequestsQueryKey,
  useGetOwnRequest,
  useListOwnRequests,
  useRequestAccess,
  useWithdrawRequest,
} from '../../api/generated/api/requests-hooks';
import {
  listWaitingGrantsQueryKey,
  useAcceptGrant,
  useListWaitingGrants,
} from '../../api/generated/api/grants-hooks';
import { getMeQueryKey } from '../../api/generated/api/me-hooks';
import { listOwnMembershipsQueryKey } from '../../api/generated/api/memberships-hooks';
import type { DirectGrant } from '../../api/generated/models/direct-grant';
import { ModalDialog } from '../../layout/Overlays';
import { PeriodPicker, complete, longDate } from './PeriodPicker';
import type { PeriodChoice } from './PeriodPicker';
import type { OwnMembership } from '../../api/generated/models/own-membership';
import type { OwnRequest } from '../../api/generated/models/own-request';
import { Icon } from '../../icons/Icon';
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
  needsSetup,
} from '../common';

/** An optional note for the reviewers (spec 013 US3, REQ-8). */
function Justification({ value, onChange }: { value: string; onChange: (value: string) => void }) {
  return (
    <FormField
      label="Justification"
      hint="Optional. Tell the maintainers why you need access, for example your course or thesis. At most 1,000 characters."
    >
      {(field) => (
        <Textarea
          {...field}
          rows={3}
          maxLength={1000}
          value={value}
          onChange={(event) => {
            onChange(event.currentTarget.value);
          }}
        />
      )}
    </FormField>
  );
}

function justified(text: string) {
  return text.trim() ? { justification: text.trim() } : {};
}

function RequestForm({ id }: { id: string }) {
  const [accepted, setAccepted] = useState('');
  const [period, setPeriod] = useState<PeriodChoice>();
  const [justification, setJustification] = useState('');
  const conduct = useGetConduct();
  const periods = useGetAccessPeriods();
  const project = useGetProject({ id });
  const cache = useQueryClient();
  const navigate = useNavigate();
  const submit = useRequestAccess({
    onSuccess: async (request) => {
      cache.setQueryData(getOwnRequestQueryKey({ id: request.id }), request);
      await cache.invalidateQueries({ queryKey: listOwnRequestsQueryKey() });
      await navigate(`/requests/${request.id}`);
    },
    onError: (error) => {
      if (errorCode(error) === 'conduct_changed') {
        setAccepted('');
        void conduct.refetch();
      }
    },
  });
  const text = conduct.data?.conduct;
  const duration = periods.data?.maxDuration;
  const ready = accepted === text?.sha256 && complete(period);
  return (
    <Page title={project.data ? `Request access to ${project.data.name}` : 'Request access'} narrow>
      <div className="stack">
        <BackLink to="/projects">Projects</BackLink>
        <ErrorMessage error={project.error ?? conduct.error ?? periods.error ?? submit.error} />
        {(project.isPending || conduct.isPending || periods.isPending) && <Loading />}
        {text && duration && periods.data && project.data && (
          <Card>
            <form
              className="stack"
              onSubmit={(event) => {
                event.preventDefault();
                if (accepted === text.sha256 && complete(period))
                  submit.mutate({
                    id,
                    body: { conductSha256: accepted, ...period, ...justified(justification) },
                  });
              }}
            >
              <div className="split">
                <h2>Agree to the code of conduct</h2>
                <a className="external" href={text.sourceUrl} target="_blank" rel="noreferrer">
                  Read the original code of conduct <Icon name="external-link" />
                </a>
              </div>
              <div className="conduct-content" dangerouslySetInnerHTML={{ __html: text.html }} />
              <PeriodPicker
                presets={periods.data.presets}
                maxDuration={duration}
                value={period}
                onChange={setPeriod}
              />
              <Justification value={justification} onChange={setJustification} />
              <label className="choice">
                <Checkbox
                  checked={accepted === text.sha256}
                  onChange={(event) => {
                    setAccepted(event.currentTarget.checked ? text.sha256 : '');
                  }}
                />
                I have read and agree to follow the code of conduct.
              </label>
              <div className="actions">
                <Button
                  type="submit"
                  disabled={!ready || submit.isPending || !project.data.openForRequests.open}
                >
                  Send request
                </Button>
                <CancelLink to="/projects" />
              </div>
            </form>
          </Card>
        )}
        {project.data && !project.data.openForRequests.open && (
          <p>This project is closed for requests.</p>
        )}
      </div>
    </Page>
  );
}

export function RequestPage() {
  const { id } = useParams();
  return (
    <RequireAccount>
      {(me) =>
        needsSetup(me) ? (
          <Page title="Set up your account first" narrow>
            <Link {...buttonAttributes()} to="/setup">
              Continue to setup
            </Link>
          </Page>
        ) : id ? (
          <RequestForm id={id} />
        ) : (
          <Page title="Project not found" />
        )
      }
    </RequireAccount>
  );
}

function RequestCard({ request }: { request: OwnRequest }) {
  const cache = useQueryClient();
  const withdraw = useWithdrawRequest({
    onSuccess: async (updated) => {
      cache.setQueryData(getOwnRequestQueryKey({ id: updated.id }), updated);
      await cache.invalidateQueries({ queryKey: listOwnRequestsQueryKey() });
    },
  });
  return (
    <Card>
      <div className="stack">
        <div className="split">
          <h2 className="card-title">
            <Link to={`/requests/${request.id}`}>{request.projectName}</Link>
          </h2>
          <Tag
            severity={
              request.status === 'REJECTED'
                ? 'danger'
                : request.status === 'APPROVED'
                  ? 'success'
                  : 'warn'
            }
          >
            {request.status === 'PENDING' ? 'In review' : label(request.status)}
          </Tag>
        </div>
        <p className="muted">
          {request.kind === 'RENEW' ? 'Extension requested' : 'Requested'}{' '}
          {date(request.requestedAt)} · {request.period}
        </p>
        {request.justification && (
          <div>
            <strong>Your justification</strong>
            <p className="preserve-lines">{request.justification}</p>
          </div>
        )}
        {request.status === 'PENDING' && (
          <div className="actions">
            <ErrorMessage error={withdraw.error} />
            <Button
              variant="outlined"
              severity="secondary"
              disabled={withdraw.isPending}
              onClick={() => {
                withdraw.mutate({ id: request.id });
              }}
            >
              Withdraw request
            </Button>
          </div>
        )}
        {request.rejectionComment && (
          <div>
            <strong>Comment from a maintainer</strong>
            <p className="preserve-lines">{request.rejectionComment}</p>
          </div>
        )}
      </div>
    </Card>
  );
}

function StatusView({ id }: { id: string | undefined }) {
  const request = useGetOwnRequest(id ? { id } : skipToken);
  return (
    <Page title="Request status" narrow>
      <div className="stack">
        <BackLink to="/access">Back to your access</BackLink>
        <ErrorMessage error={request.error} />
        {request.isPending && <Loading />}
        {request.data && (
          <>
            <RequestCard request={request.data} />
            {request.data.status === 'PENDING' && (
              <Message severity="info">A project maintainer will review your request.</Message>
            )}
            {request.data.status === 'APPROVED' && (
              <Message severity="success">
                Check <Link to="/access">your access</Link> for the GitHub invitation or team
                membership.
              </Message>
            )}
            {['REJECTED', 'WITHDRAWN', 'CANCELLED'].includes(request.data.status) && (
              <Link to={`/projects/${request.data.projectId}/request`}>Request access again</Link>
            )}
          </>
        )}
      </div>
    </Page>
  );
}

export function RequestStatusPage() {
  const { id } = useParams();
  return <RequireAccount>{() => <StatusView id={id} />}</RequireAccount>;
}

const githubStates: Record<OwnMembership['github']['state'], string> = {
  IN_TEAM: 'In the GitHub team',
  INVITATION_SENT: 'Waiting for you to accept on GitHub',
  QUEUED: 'GitHub change queued',
  REMOVED: 'Access removed',
  FAILED: 'GitHub could not complete the change',
};

const day = 24 * 60 * 60 * 1000;

function remaining(member: OwnMembership) {
  if (!member.startsAt || !member.endsAt || member.status !== 'ACTIVE') return undefined;
  const start = new Date(member.startsAt).getTime();
  const end = new Date(member.endsAt).getTime();
  const now = Date.now();
  const days = Math.max(0, Math.ceil((end - now) / day));
  const percent = end > start ? Math.min(100, Math.max(0, ((end - now) / (end - start)) * 100)) : 0;
  return { days, percent };
}

/** The last day of access, YYYY-MM-DD in Europe/Berlin, for an exclusive end instant. */
function lastDay(endsAt: string) {
  return new Intl.DateTimeFormat('en-CA', { timeZone: 'Europe/Berlin' }).format(
    new Date(new Date(endsAt).getTime() - 1),
  );
}

/** "Request more time" on an active developer membership (spec 008 US3). */
function ExtensionDialog({ member, onClose }: { member: OwnMembership; onClose: () => void }) {
  const [accepted, setAccepted] = useState('');
  const [period, setPeriod] = useState<PeriodChoice>();
  const [justification, setJustification] = useState('');
  const conduct = useGetConduct();
  const periods = useGetAccessPeriods();
  const cache = useQueryClient();
  const submit = useRequestExtension({
    onSuccess: async () => {
      await cache.invalidateQueries({ queryKey: listOwnRequestsQueryKey() });
      onClose();
    },
    onError: (error) => {
      if (errorCode(error) === 'conduct_changed') {
        setAccepted('');
        void conduct.refetch();
      }
    },
  });
  const text = conduct.data?.conduct;
  return (
    <ModalDialog header={`Request more time in ${member.projectName}`} onClose={onClose}>
      <form
        className="stack"
        onSubmit={(event) => {
          event.preventDefault();
          if (accepted === text?.sha256 && complete(period))
            submit.mutate({
              id: member.id,
              body: { conductSha256: accepted, ...period, ...justified(justification) },
            });
        }}
      >
        <ErrorMessage error={conduct.error ?? periods.error ?? submit.error} />
        {(conduct.isPending || periods.isPending) && <Loading />}
        {periods.data && member.endsAt && (
          <PeriodPicker
            presets={periods.data.presets}
            maxDuration={periods.data.maxDuration}
            value={period}
            onChange={setPeriod}
            from={lastDay(member.endsAt)}
          />
        )}
        <Justification value={justification} onChange={setJustification} />
        {text && (
          <label className="choice">
            <Checkbox
              checked={accepted === text.sha256}
              onChange={(event) => {
                setAccepted(event.currentTarget.checked ? text.sha256 : '');
              }}
            />
            <span>
              I have read the{' '}
              <a href={text.sourceUrl} target="_blank" rel="noreferrer">
                code of conduct
              </a>{' '}
              again and agree to follow it.
            </span>
          </label>
        )}
        <div className="actions">
          <Button
            type="submit"
            disabled={accepted !== text?.sha256 || !complete(period) || submit.isPending}
          >
            Send extension request
          </Button>
          <Button variant="outlined" onClick={onClose}>
            Cancel
          </Button>
        </div>
      </form>
    </ModalDialog>
  );
}

function MembershipCard({
  member,
  extension,
}: {
  member: OwnMembership;
  extension: OwnRequest | undefined;
}) {
  const [extending, setExtending] = useState(false);
  const left = remaining(member);
  const daysLeft = left && left.days <= 14 ? left.days : undefined;
  const endingSoon = daysLeft !== undefined;
  return (
    <Card className={endingSoon ? 'pass pass-warn' : 'pass'}>
      <div className="stack">
        <div className="split pass-head">
          <span className="pass-avatar" aria-hidden="true">
            {member.projectName.charAt(0).toUpperCase()}
          </span>
          <div className="card-title">
            <h3>{member.projectName}</h3>
            <span className="muted">
              {member.github.orgLogin} · {label(member.role)}
            </span>
          </div>
          <Tag
            severity={endingSoon ? 'warn' : member.status === 'ACTIVE' ? 'success' : 'secondary'}
          >
            {daysLeft !== undefined
              ? `Ends in ${String(daysLeft)} ${daysLeft === 1 ? 'day' : 'days'}`
              : label(member.status)}
          </Tag>
        </div>
        {member.endsAt && (
          <div className="pass-validity">
            <span className="muted small">
              {member.status === 'ENDED' ? 'Access ended on' : 'Valid until'}
            </span>
            <strong className="pass-date">{date(member.endsAt, true)}</strong>
            {left && (
              <>
                <ProgressBar
                  value={left.percent}
                  showValue={false}
                  aria-label="Access time remaining"
                />
                <span className="muted small">
                  {left.days} {left.days === 1 ? 'day' : 'days'} left
                </span>
              </>
            )}
          </div>
        )}
        <ul className="pass-facts">
          <li>
            <Icon name="brand-github" />
            {githubStates[member.github.state]}
            {member.endReason ? ` · ${label(member.endReason)}` : ''}
          </li>
          {member.startsAt && (
            <li>
              <Icon name="calendar-event" />
              Joined {date(member.startsAt)}
            </li>
          )}
        </ul>
        {member.github.invitationUrl && (
          <a {...buttonAttributes()} href={member.github.invitationUrl}>
            Open GitHub invitation <Icon name="external-link" />
          </a>
        )}
        {extension?.requestedEndDate && (
          <p role="status">Extension until {longDate(extension.requestedEndDate)} is in review.</p>
        )}
        {!extension && member.status === 'ACTIVE' && member.role === 'DEVELOPER' && (
          <Button
            variant="outlined"
            onClick={() => {
              setExtending(true);
            }}
          >
            Request more time
          </Button>
        )}
        {extending && (
          <ExtensionDialog
            member={member}
            onClose={() => {
              setExtending(false);
            }}
          />
        )}
      </div>
    </Card>
  );
}

/** Access granted directly by a maintainer, waiting for the person's acceptance (spec 014 US2). */
function WaitingGrants() {
  const grants = useListWaitingGrants();
  if (!grants.data?.length) return null;
  return (
    <section className="stack" aria-labelledby="waiting-heading">
      <h2 id="waiting-heading">Access waiting for you</h2>
      <ul className="card-grid">
        {grants.data.map((grant) => (
          <li key={grant.id}>
            <Card>
              <div className="stack">
                <h3 className="card-title">{grant.projectName}</h3>
                <p className="muted">
                  {grant.period} · accept by {date(grant.expiresAt, true)}
                </p>
                <Link {...buttonAttributes()} to={`/grants/${grant.id}`}>
                  Review and accept
                </Link>
              </div>
            </Card>
          </li>
        ))}
      </ul>
    </section>
  );
}

function AccessView({ setupOpen }: { setupOpen: boolean }) {
  const requests = useListOwnRequests();
  const memberships = useListOwnMemberships({ refetchInterval: 30_000 });
  return (
    <Page
      title="Your access"
      description="One pass for each project you can work in, and the requests you sent."
      action={
        setupOpen ? (
          <Link {...buttonAttributes()} to="/setup">
            Finish account setup
          </Link>
        ) : (
          <Link {...buttonAttributes()} to="/projects">
            Request access to a project
          </Link>
        )
      }
    >
      <div className="stack">
        <ErrorMessage error={memberships.error ?? requests.error} />
        {(memberships.isPending || requests.isPending) && <Loading />}
        <WaitingGrants />
        <section className="stack" aria-labelledby="memberships-heading">
          <h2 id="memberships-heading">Memberships</h2>
          {memberships.data?.length === 0 && (
            <Blank
              title="You have no memberships yet"
              description="A pass appears here once a maintainer approves your request."
            />
          )}
          <ul className="card-grid">
            {memberships.data?.map((member) => (
              <li key={member.id}>
                <MembershipCard
                  member={member}
                  extension={requests.data?.find(
                    (request) =>
                      request.kind === 'RENEW' &&
                      request.status === 'PENDING' &&
                      request.membershipId === member.id,
                  )}
                />
              </li>
            ))}
          </ul>
        </section>
        <section className="stack" aria-labelledby="requests-heading">
          <h2 id="requests-heading">Requests</h2>
          {requests.data?.length === 0 && <Blank title="You have not sent any requests" />}
          <ul className="card-grid">
            {requests.data?.map((request) => (
              <li key={request.id}>
                <RequestCard request={request} />
              </li>
            ))}
          </ul>
        </section>
      </div>
    </Page>
  );
}

export function AccessPage() {
  return <RequireAccount>{(me) => <AccessView setupOpen={needsSetup(me)} />}</RequireAccount>;
}

function GrantAcceptance({ grant, ready }: { grant: DirectGrant; ready: boolean }) {
  const [accepted, setAccepted] = useState('');
  const conduct = useGetConduct();
  const cache = useQueryClient();
  const navigate = useNavigate();
  const accept = useAcceptGrant({
    onSuccess: async () => {
      await Promise.all([
        cache.invalidateQueries({ queryKey: listWaitingGrantsQueryKey() }),
        cache.invalidateQueries({ queryKey: listOwnMembershipsQueryKey() }),
        cache.invalidateQueries({ queryKey: getMeQueryKey() }),
      ]);
      await navigate('/access');
    },
    onError: (error) => {
      if (errorCode(error) === 'conduct_changed') {
        setAccepted('');
        void conduct.refetch();
      }
    },
  });
  const text = conduct.data?.conduct;
  return (
    <Card>
      <form
        className="stack"
        onSubmit={(event) => {
          event.preventDefault();
          if (text?.sha256 === accepted && accepted)
            accept.mutate({ id: grant.id, body: { conductSha256: accepted } });
        }}
      >
        <p>
          A maintainer of {grant.projectName} granted you access for {grant.period}. Lanyard sends
          the GitHub invitation after you accept the code of conduct.
        </p>
        {grant.reason && (
          <div>
            <strong>Reason</strong>
            <p className="preserve-lines">{grant.reason}</p>
          </div>
        )}
        <p className="muted">Accept by {date(grant.expiresAt, true)}, or the grant lapses.</p>
        <ErrorMessage error={conduct.error ?? accept.error} />
        {conduct.isPending && <Loading />}
        {text && (
          <>
            <div className="split">
              <h2>Agree to the code of conduct</h2>
              <a className="external" href={text.sourceUrl} target="_blank" rel="noreferrer">
                Read the original code of conduct <Icon name="external-link" />
              </a>
            </div>
            <div className="conduct-content" dangerouslySetInnerHTML={{ __html: text.html }} />
            <label className="choice">
              <Checkbox
                checked={accepted === text.sha256}
                onChange={(event) => {
                  setAccepted(event.currentTarget.checked ? text.sha256 : '');
                }}
              />
              I have read and agree to follow the code of conduct.
            </label>
          </>
        )}
        {!ready && (
          <Message severity="info">
            Finish your <Link to="/setup">account setup</Link> before you accept.
          </Message>
        )}
        <div className="actions">
          <Button
            type="submit"
            disabled={!ready || !accepted || text?.sha256 !== accepted || accept.isPending}
          >
            Accept access
          </Button>
          <CancelLink to="/access" />
        </div>
      </form>
    </Card>
  );
}

function GrantView({ id, ready }: { id: string | undefined; ready: boolean }) {
  const grants = useListWaitingGrants();
  const grant = grants.data?.find((item) => item.id === id);
  return (
    <Page title={grant ? `Access to ${grant.projectName}` : 'Granted access'} narrow>
      <div className="stack">
        <BackLink to="/access">Back to your access</BackLink>
        <ErrorMessage error={grants.error} />
        {grants.isPending && <Loading />}
        {grants.data && !grant && (
          <Blank
            title="This grant is no longer waiting"
            description="You accepted it already, or it lapsed or was cancelled."
          />
        )}
        {grant && <GrantAcceptance grant={grant} ready={ready} />}
      </div>
    </Page>
  );
}

/** Accepting access a maintainer granted directly (spec 014 US2, COC-1). */
export function GrantPage() {
  const { id } = useParams();
  return <RequireAccount>{(me) => <GrantView id={id} ready={!needsSetup(me)} />}</RequireAccount>;
}
