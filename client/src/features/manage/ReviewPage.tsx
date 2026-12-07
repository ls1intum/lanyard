import { useState } from 'react';
import { useQueryClient } from '@tanstack/react-query';
import { Button, Card, Checkbox, FormField, Input, Message, Textarea, Tag } from '@tumaet/ui-react';
import { ModalDialog } from '../../layout/Overlays';
import { useParams } from 'react-router';
import { useGetProject } from '../../api/generated/api/projects-hooks';
import {
  listProjectRequestsQueryKey,
  useApproveRequest,
  useListProjectRequests,
  useRejectRequest,
} from '../../api/generated/api/requests-hooks';
import type { ReviewItem } from '../../api/generated/models/review-item';
import { Blank, ErrorMessage, Loading, Page, RequireAccount, date, label } from '../common';
import { addDays, today } from '../requests/PeriodPicker';
import { ProjectNav, withProject } from './ProjectPages';

type Status = ReviewItem['status'];

/** The requester's other memberships, current and ended, for the decision (spec 015 US4, OVW-4). */
function OtherMemberships({ memberships }: { memberships: ReviewItem['otherMemberships'] }) {
  if (memberships.length === 0) return <p className="muted">No other memberships in Lanyard.</p>;
  return (
    <details>
      <summary>
        {memberships.length} other {memberships.length === 1 ? 'membership' : 'memberships'}
      </summary>
      <ul className="resource-list">
        {memberships.map((member, index) => (
          <li key={`${member.projectId}-${String(index)}`}>
            {member.projectName}
            {member.sameProject ? ' (this project)' : ''} · {label(member.role)}
            <span className="muted">
              {member.organizationLogin} ·{' '}
              {member.status === 'ENDED'
                ? `ended ${member.endedAt ? date(member.endedAt) : ''}${
                    member.endReason ? ` · ${label(member.endReason)}` : ''
                  }`
                : member.endsAt
                  ? `${label(member.status)} until ${date(member.endsAt, true)}`
                  : label(member.status)}
            </span>
          </li>
        ))}
      </ul>
    </details>
  );
}

function ReviewCard({
  request,
  canDecide,
  onDecision,
}: {
  request: ReviewItem;
  canDecide: boolean;
  onDecision: (message: string) => void;
}) {
  const [confirmed, setConfirmed] = useState(false);
  const [rejecting, setRejecting] = useState(false);
  const [comment, setComment] = useState('');
  const [endDate, setEndDate] = useState('');
  const approve = useApproveRequest({
    onSuccess: () => {
      onDecision('Request approved. Lanyard queued GitHub access.');
    },
  });
  const reject = useRejectRequest({
    onSuccess: () => {
      setRejecting(false);
      setComment('');
      onDecision('Request rejected. The requester can read your comment.');
    },
  });
  const person = request.requester;
  return (
    <Card>
      <div className="stack">
        <div className="split">
          <div className="profile">
            <img
              src={person.avatarUrl}
              alt={`GitHub profile picture for @${person.githubLogin}`}
              width="64"
              height="64"
            />
            <div>
              <h2>{person.name ?? person.tumId}</h2>
              <p>TUM ID {person.tumId}</p>
            </div>
          </div>
          <div className="actions">
            {request.kind === 'RENEW' && <Tag severity="info">Extension</Tag>}
            <Tag severity={request.status === 'PENDING' ? 'warn' : 'secondary'}>
              {label(request.status)}
            </Tag>
          </div>
        </div>
        <p>
          <a href={person.profileUrl}>@{person.githubLogin}</a> · GitHub ID {person.githubId}
        </p>
        <p>
          Requested {date(request.requestedAt)} for {request.period}.
        </p>
        {request.currentEndsAt && (
          <p>Current access ends on {date(request.currentEndsAt, true)}.</p>
        )}
        <p>Accepted the code of conduct on {date(request.conductAcceptedAt)}.</p>
        {person.offboardedAt && (
          <Message severity="warn">
            A platform admin offboarded this person on {date(person.offboardedAt)}. Check that they
            are back before you approve.
          </Message>
        )}
        {request.justification && (
          <div>
            <strong>Justification</strong>
            <p className="preserve-lines">{request.justification}</p>
          </div>
        )}
        <OtherMemberships memberships={request.otherMemberships} />
        {request.rejectionComment && <p className="preserve-lines">{request.rejectionComment}</p>}
        {canDecide && request.status === 'PENDING' && (
          <>
            <label className="choice">
              <Checkbox
                checked={confirmed}
                onChange={(event) => {
                  setConfirmed(event.currentTarget.checked);
                }}
              />{' '}
              I confirm this GitHub picture shows the requester’s face.
            </label>
            <FormField
              label="Approve with another end date"
              hint={`Optional. At most until ${date(`${request.latestEndDate}T12:00:00Z`)}.`}
            >
              {(field) => (
                <Input
                  {...field}
                  type="date"
                  min={addDays(today(), 1)}
                  max={request.latestEndDate}
                  value={endDate}
                  onChange={(event) => {
                    setEndDate(event.currentTarget.value);
                  }}
                />
              )}
            </FormField>
            <ErrorMessage error={approve.error} />
            <div className="actions">
              <Button
                disabled={!confirmed || approve.isPending}
                onClick={() => {
                  approve.mutate({
                    id: request.id,
                    body: endDate
                      ? { pictureConfirmed: true, endDate }
                      : { pictureConfirmed: true },
                  });
                }}
              >
                Approve
              </Button>
              <Button
                variant="outlined"
                severity="danger"
                onClick={() => {
                  setRejecting(true);
                  reject.reset();
                }}
              >
                Reject
              </Button>
            </div>
          </>
        )}
        {rejecting && (
          <ModalDialog
            header={`Reject the request from ${person.name ?? person.tumId}?`}
            onClose={() => {
              setRejecting(false);
            }}
          >
            <form
              className="stack"
              onSubmit={(event) => {
                event.preventDefault();
                if (comment.trim())
                  reject.mutate({ id: request.id, body: { comment: comment.trim() } });
              }}
            >
              <FormField label="Comment" hint="The requester will see this comment." required>
                {(field) => (
                  <Textarea
                    {...field}
                    required
                    rows={4}
                    maxLength={500}
                    value={comment}
                    onChange={(event) => {
                      setComment(event.currentTarget.value);
                    }}
                  />
                )}
              </FormField>
              <ErrorMessage error={reject.error} />
              <div className="actions">
                <Button
                  type="submit"
                  severity="danger"
                  disabled={!comment.trim() || reject.isPending}
                >
                  Reject request
                </Button>
                <Button
                  variant="outlined"
                  onClick={() => {
                    setRejecting(false);
                  }}
                >
                  Cancel
                </Button>
              </div>
            </form>
          </ModalDialog>
        )}
      </div>
    </Card>
  );
}

const pageSize = 20;

function Review({ id, user, active }: { id: string; user: string; active: boolean }) {
  const [status, setStatus] = useState<Status>('PENDING');
  const [page, setPage] = useState(0);
  const [notice, setNotice] = useState('');
  const project = useGetProject({ id });
  const requests = useListProjectRequests({ id, status, page, size: pageSize });
  const cache = useQueryClient();
  function changed(message: string) {
    setNotice(message);
    // The decided request leaves this filter. Step back when it was the last one on a later page.
    if (page > 0 && requests.data?.items.length === 1) setPage(page - 1);
    // A partial key matches every status and page of this project, including the Manage menu count.
    void cache.invalidateQueries({ queryKey: listProjectRequestsQueryKey({ id }) });
  }
  function show(next: { status?: Status; page: number }) {
    if (next.status) setStatus(next.status);
    setPage(next.page);
    setNotice('');
  }
  return (
    <Page title={project.data ? `Review requests for ${project.data.name}` : 'Review requests'}>
      <div className="stack">
        <ProjectNav id={id} />
        {!active && (
          <p>Active project maintainers and org admins can approve or reject requests.</p>
        )}
        <div className="actions" role="group" aria-label="Filter requests">
          {(['PENDING', 'APPROVED', 'REJECTED', 'WITHDRAWN'] as const).map((value) => (
            <Button
              key={value}
              aria-pressed={status === value}
              variant={status === value ? 'solid' : 'outlined'}
              onClick={() => {
                show({ status: value, page: 0 });
              }}
            >
              {label(value)}
            </Button>
          ))}
        </div>
        {notice && <p role="status">{notice}</p>}
        <ErrorMessage error={project.error ?? requests.error} />
        {requests.isPending && <Loading />}
        {requests.data?.items.length === 0 && (
          <Blank title={`No ${status.toLowerCase()} requests`} />
        )}
        <ul className="review-list">
          {requests.data?.items.map((request) => (
            <li key={request.id}>
              <ReviewCard
                request={request}
                canDecide={active && user !== request.requester.userId}
                onDecision={changed}
              />
            </li>
          ))}
        </ul>
        {requests.data && (page > 0 || requests.data.total > pageSize) && (
          <div className="actions">
            <Button
              variant="outlined"
              disabled={page === 0}
              onClick={() => {
                show({ page: page - 1 });
              }}
            >
              Previous page
            </Button>
            <span>Page {page + 1}</span>
            <Button
              variant="outlined"
              disabled={(page + 1) * pageSize >= requests.data.total}
              onClick={() => {
                show({ page: page + 1 });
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

export function ReviewPage() {
  const { id } = useParams();
  return (
    <RequireAccount>
      {(me) =>
        withProject(me, id, (project, roles) => (
          <Review id={project} user={me.id} active={roles.decides} />
        ))
      }
    </RequireAccount>
  );
}
