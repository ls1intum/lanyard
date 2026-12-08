import { useState } from 'react';
import { skipToken, useQueryClient } from '@tanstack/react-query';
import { Button, FormField, Input, Textarea } from '@tumaet/ui-react';
import { useGetAccessPeriods } from '../../api/generated/api/conduct-hooks';
import {
  grantsQueryKey,
  useCancelGrant,
  useExtendMembership,
  useGrantDirectly,
  useListDirectGrants,
  useListGrantCandidates,
  useRevokeMembership,
} from '../../api/generated/api/grants-hooks';
import { membershipsQueryKey } from '../../api/generated/api/memberships-hooks';
import type { Candidate } from '../../api/generated/models/candidate';
import type { MemberRow } from '../../api/generated/models/member-row';
import { ModalDialog } from '../../layout/Overlays';
import {
  PeriodPicker,
  addDays,
  addPeriod,
  berlinDayOf,
  complete,
  today,
} from '../requests/PeriodPicker';
import type { PeriodChoice } from '../requests/PeriodPicker';
import { Blank, ErrorMessage, Loading, date } from '../common';

function useRefresh() {
  const cache = useQueryClient();
  return async () => {
    await Promise.all([
      cache.invalidateQueries({ queryKey: membershipsQueryKey }),
      cache.invalidateQueries({ queryKey: grantsQueryKey }),
    ]);
  };
}

function who(row: { name?: string | undefined; tumId?: string | undefined }) {
  return row.name ?? row.tumId ?? 'this person';
}

/** Revoking developer access before its end (spec 013 US1, OVW-3). */
function RevokeDialog({
  row,
  onClose,
  onDone,
}: {
  row: MemberRow;
  onClose: () => void;
  onDone: (message: string) => void;
}) {
  const [comment, setComment] = useState('');
  const refresh = useRefresh();
  const revoke = useRevokeMembership({
    onSuccess: async () => {
      await refresh();
      onDone(`Access of ${who(row)} revoked. Lanyard queued the GitHub removal.`);
      onClose();
    },
  });
  return (
    <ModalDialog header={`Revoke the access of ${who(row)}?`} onClose={onClose}>
      <form
        className="stack"
        onSubmit={(event) => {
          event.preventDefault();
          revoke.mutate({
            id: row.membershipId,
            body: comment.trim() ? { comment: comment.trim() } : {},
          });
        }}
      >
        <p>
          The membership in {row.projectName} ends now and Lanyard removes the GitHub access. The
          person gets a mail; it does not name you.
        </p>
        <FormField label="Comment" hint="Optional. The person sees it in the mail.">
          {(field) => (
            <Textarea
              {...field}
              rows={3}
              maxLength={500}
              value={comment}
              onChange={(event) => {
                setComment(event.currentTarget.value);
              }}
            />
          )}
        </FormField>
        <ErrorMessage error={revoke.error} />
        <div className="actions">
          <Button type="submit" severity="danger" disabled={revoke.isPending}>
            Revoke access
          </Button>
          <Button variant="outlined" onClick={onClose}>
            Cancel
          </Button>
        </div>
      </form>
    </ModalDialog>
  );
}

/** A new end date and a reason, without a request or a new acceptance (spec 014 US4). */
function ExtendDialog({
  row,
  onClose,
  onDone,
}: {
  row: MemberRow;
  onClose: () => void;
  onDone: (message: string) => void;
}) {
  const [endDate, setEndDate] = useState('');
  const [reason, setReason] = useState('');
  const periods = useGetAccessPeriods();
  const refresh = useRefresh();
  // After the current last day, and within the longest period from today (REQ-9, DD-36).
  const earliest = addDays(row.endsAt ? berlinDayOf(row.endsAt) : today(), 1);
  const latest = periods.data ? addPeriod(today(), periods.data.maxDuration) : undefined;
  const extend = useExtendMembership({
    onSuccess: async () => {
      await refresh();
      onDone(`Access of ${who(row)} extended.`);
      onClose();
    },
  });
  return (
    <ModalDialog header={`Extend the access of ${who(row)}`} onClose={onClose}>
      <form
        className="stack"
        onSubmit={(event) => {
          event.preventDefault();
          if (endDate && reason.trim())
            extend.mutate({ id: row.membershipId, body: { endDate, reason: reason.trim() } });
        }}
      >
        {row.endsAt && <p>The access currently ends on {date(row.endsAt, true)}.</p>}
        <FormField label="New last day" required>
          {(field) => (
            <Input
              {...field}
              type="date"
              required
              min={earliest}
              max={latest}
              value={endDate}
              onChange={(event) => {
                setEndDate(event.currentTarget.value);
              }}
            />
          )}
        </FormField>
        <FormField label="Reason" hint="Stored in the audit log." required>
          {(field) => (
            <Textarea
              {...field}
              required
              rows={3}
              maxLength={500}
              value={reason}
              onChange={(event) => {
                setReason(event.currentTarget.value);
              }}
            />
          )}
        </FormField>
        <ErrorMessage error={extend.error} />
        <div className="actions">
          <Button type="submit" disabled={!endDate || !reason.trim() || extend.isPending}>
            Extend access
          </Button>
          <Button variant="outlined" onClick={onClose}>
            Cancel
          </Button>
        </div>
      </form>
    </ModalDialog>
  );
}

/** The actions of one member row; `extend` only in the project view of maintainers and org admins. */
export function MemberRowActions({
  row,
  extend,
  onDone,
}: {
  row: MemberRow;
  extend: boolean;
  onDone: (message: string) => void;
}) {
  const [open, setOpen] = useState<'revoke' | 'extend'>();
  if (row.role !== 'DEVELOPER' || row.status === 'ENDED') return null;
  const close = () => {
    setOpen(undefined);
  };
  return (
    <div className="actions">
      {extend && row.status === 'ACTIVE' && (
        <Button
          variant="text"
          onClick={() => {
            setOpen('extend');
          }}
        >
          Extend
        </Button>
      )}
      <Button
        variant="text"
        severity="danger"
        onClick={() => {
          setOpen('revoke');
        }}
      >
        Revoke
      </Button>
      {open === 'revoke' && <RevokeDialog row={row} onClose={close} onDone={onDone} />}
      {open === 'extend' && <ExtendDialog row={row} onClose={close} onDone={onDone} />}
    </div>
  );
}

/** Granting access to a returning person without a request (spec 014 US1, REQ-9). */
function GrantDialog({
  id,
  onClose,
  onDone,
}: {
  id: string;
  onClose: () => void;
  onDone: (message: string) => void;
}) {
  const [query, setQuery] = useState('');
  const [person, setPerson] = useState<Candidate>();
  const [period, setPeriod] = useState<PeriodChoice>();
  const [reason, setReason] = useState('');
  const periods = useGetAccessPeriods();
  const term = query.trim();
  const candidates = useListGrantCandidates(term.length >= 2 ? { id, q: term } : skipToken);
  const refresh = useRefresh();
  const grant = useGrantDirectly({
    onSuccess: async () => {
      await refresh();
      onDone(
        `Access granted to ${person ? who(person) : 'the person'}. It starts once they accept the code of conduct.`,
      );
      onClose();
    },
  });
  return (
    <ModalDialog header="Grant access" onClose={onClose}>
      <form
        className="stack"
        onSubmit={(event) => {
          event.preventDefault();
          if (person && complete(period) && reason.trim())
            grant.mutate({
              id,
              body: { userId: person.userId, ...period, reason: reason.trim() },
            });
        }}
      >
        <p>
          For people who held a membership before. The access starts after they accept the code of
          conduct at their next sign-in.
        </p>
        {person ? (
          <div className="split">
            <span className="profile">
              {person.avatarUrl && <img src={person.avatarUrl} alt="" width="32" height="32" />}
              <strong>{who(person)}</strong>
              <span className="muted">
                {person.tumId} · @{person.githubLogin}
              </span>
            </span>
            <Button
              variant="text"
              onClick={() => {
                setPerson(undefined);
              }}
            >
              Choose someone else
            </Button>
          </div>
        ) : (
          <>
            <FormField label="Person" hint="Search by TUM ID, name or GitHub login.">
              {(field) => (
                <Input
                  {...field}
                  type="search"
                  value={query}
                  onChange={(event) => {
                    setQuery(event.currentTarget.value);
                  }}
                />
              )}
            </FormField>
            <ErrorMessage error={candidates.error} />
            {candidates.data?.length === 0 && (
              <p role="status" className="muted">
                Nobody found who can be granted access directly.
              </p>
            )}
            {candidates.data && candidates.data.length > 0 && (
              <ul className="resource-list" aria-label="Matching people">
                {candidates.data.map((candidate) => (
                  <li key={candidate.userId}>
                    <span>
                      {who(candidate)}
                      <span className="muted">
                        {candidate.tumId} · @{candidate.githubLogin}
                      </span>
                    </span>
                    <Button
                      variant="outlined"
                      onClick={() => {
                        setPerson(candidate);
                      }}
                    >
                      Choose
                    </Button>
                  </li>
                ))}
              </ul>
            )}
          </>
        )}
        {periods.data && (
          <PeriodPicker
            presets={periods.data.presets}
            maxDuration={periods.data.maxDuration}
            value={period}
            onChange={setPeriod}
          />
        )}
        <FormField
          label="Reason"
          hint="The person sees it; it is also stored in the audit log."
          required
        >
          {(field) => (
            <Textarea
              {...field}
              required
              rows={3}
              maxLength={500}
              value={reason}
              onChange={(event) => {
                setReason(event.currentTarget.value);
              }}
            />
          )}
        </FormField>
        <ErrorMessage error={periods.error ?? grant.error} />
        <div className="actions">
          <Button
            type="submit"
            disabled={!person || !complete(period) || !reason.trim() || grant.isPending}
          >
            Grant access
          </Button>
          <Button variant="outlined" onClick={onClose}>
            Cancel
          </Button>
        </div>
      </form>
    </ModalDialog>
  );
}

export function GrantAccessButton({
  id,
  onDone,
}: {
  id: string;
  onDone: (message: string) => void;
}) {
  const [open, setOpen] = useState(false);
  return (
    <>
      <Button
        onClick={() => {
          setOpen(true);
        }}
      >
        Grant access
      </Button>
      {open && (
        <GrantDialog
          id={id}
          onDone={onDone}
          onClose={() => {
            setOpen(false);
          }}
        />
      )}
    </>
  );
}

/** Direct grants of the project that wait for acceptance (spec 014 US3). */
export function WaitingDirectGrants({
  id,
  canCancel,
  onDone,
}: {
  id: string;
  canCancel: boolean;
  onDone: (message: string) => void;
}) {
  const grants = useListDirectGrants({ id });
  const refresh = useRefresh();
  const cancel = useCancelGrant({
    onSuccess: async () => {
      await refresh();
      onDone('Grant cancelled.');
    },
  });
  if (grants.isPending) return <Loading />;
  return (
    <section className="stack" aria-labelledby="waiting-grants-heading">
      <h2 id="waiting-grants-heading">Waiting for acceptance</h2>
      <ErrorMessage error={grants.error ?? cancel.error} />
      {grants.data?.length === 0 && <Blank title="No grants wait for acceptance" />}
      {grants.data && grants.data.length > 0 && (
        <ul className="resource-list">
          {grants.data.map((grant) => (
            <li key={grant.id}>
              <span>
                {who(grant)}
                <span className="muted">
                  {grant.period} · granted {date(grant.grantedAt)} · lapses{' '}
                  {date(grant.expiresAt, true)}
                </span>
              </span>
              {canCancel && (
                <Button
                  variant="text"
                  severity="danger"
                  disabled={cancel.isPending}
                  onClick={() => {
                    cancel.mutate({ id: grant.id });
                  }}
                >
                  Cancel grant
                </Button>
              )}
            </li>
          ))}
        </ul>
      )}
    </section>
  );
}
