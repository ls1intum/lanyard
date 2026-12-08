import { useId, useState } from 'react';
import { skipToken, useQueryClient } from '@tanstack/react-query';
import { Button, Input, Tag } from '@tumaet/ui-react';
import {
  useOffboardUser,
  useSearchUsers,
  useUnlinkUserGitHub,
  usersQueryKey,
} from '../../api/generated/api/users-hooks';
import { membershipsQueryKey } from '../../api/generated/api/memberships-hooks';
import type { Offboarding } from '../../api/generated/models/offboarding';
import type { Person } from '../../api/generated/models/person';
import { ModalDialog } from '../../layout/Overlays';
import {
  Blank,
  ErrorMessage,
  Loading,
  Page,
  RequireAccount,
  TableScroll,
  date,
  label,
} from '../common';

/** Shows what offboarding ends before it happens, then applies it (spec 012 US1, ACC-7). */
function OffboardDialog({
  person,
  preview,
  onClose,
  onDone,
}: {
  person: Person;
  preview: Offboarding;
  onClose: () => void;
  onDone: (message: string) => void;
}) {
  const cache = useQueryClient();
  const offboard = useOffboardUser({
    onSuccess: async () => {
      await Promise.all([
        cache.invalidateQueries({ queryKey: usersQueryKey }),
        cache.invalidateQueries({ queryKey: membershipsQueryKey }),
      ]);
      onDone(
        `${person.name ?? person.tumId} is offboarded. Lanyard queued the removal from GitHub.`,
      );
      onClose();
    },
  });
  const name = person.name ?? person.tumId;
  return (
    <ModalDialog header={`Offboard ${name}?`} onClose={onClose}>
      <div className="stack">
        <ErrorMessage error={offboard.error} />
        <p>
          Lanyard ends every membership of {name} now, cancels open requests and grants, and removes
          them from every GitHub organization it manages, also where org admins clean up by hand.
        </p>
        {preview.memberships.length > 0 ? (
          <ul>
            {preview.memberships.map((member) => (
              <li key={member.membershipId}>
                {member.projectName} · {label(member.role)}
              </li>
            ))}
          </ul>
        ) : (
          <p>{name} has no open memberships.</p>
        )}
        {preview.grantsCancelled > 0 && (
          <p>
            {preview.grantsCancelled} open{' '}
            {preview.grantsCancelled === 1 ? 'request or grant' : 'requests or grants'} will be
            cancelled.
          </p>
        )}
        <p>If {name} signs in again later, they can request access as usual.</p>
        <div className="actions">
          <Button
            severity="danger"
            disabled={offboard.isPending}
            onClick={() => {
              offboard.mutate({ id: person.userId, preview: false });
            }}
          >
            Offboard
          </Button>
          <Button variant="outlined" onClick={onClose}>
            Cancel
          </Button>
        </div>
      </div>
    </ModalDialog>
  );
}

/** Removes a wrongly linked GitHub account once the person has no open access (spec 018). */
function UnlinkDialog({
  person,
  onClose,
  onDone,
}: {
  person: Person;
  onClose: () => void;
  onDone: (message: string) => void;
}) {
  const cache = useQueryClient();
  const name = person.name ?? person.tumId;
  const unlink = useUnlinkUserGitHub({
    onSuccess: async () => {
      await cache.invalidateQueries({ queryKey: usersQueryKey });
      onDone(
        `@${person.githubLogin ?? ''} is unlinked from ${name}. They link a GitHub account at their next sign-in.`,
      );
      onClose();
    },
  });
  return (
    <ModalDialog header={`Unlink @${person.githubLogin ?? ''} from ${name}?`} onClose={onClose}>
      <div className="stack">
        <ErrorMessage error={unlink.error} />
        <p>
          Use this when the wrong GitHub account was linked. {name} links a GitHub account and
          confirms its picture again at the next sign-in. Nothing changes on GitHub.
        </p>
        <p>
          Lanyard only unlinks a person without open memberships, requests or grants. Offboard them
          first if they have any.
        </p>
        <div className="actions">
          <Button
            severity="danger"
            disabled={unlink.isPending}
            onClick={() => {
              unlink.mutate({ id: person.userId });
            }}
          >
            Unlink GitHub
          </Button>
          <Button variant="outlined" onClick={onClose}>
            Cancel
          </Button>
        </div>
      </div>
    </ModalDialog>
  );
}

function People({ me }: { me: string }) {
  const searchId = useId();
  const [query, setQuery] = useState('');
  const [chosen, setChosen] = useState<{ person: Person; preview: Offboarding }>();
  const [unlinking, setUnlinking] = useState<Person>();
  const [notice, setNotice] = useState('');
  const preview = useOffboardUser();
  const people = useSearchUsers(query.length >= 2 ? { q: query } : skipToken);
  return (
    <Page
      title="People"
      description="Find a person and offboard them when they leave, or unlink a wrongly linked GitHub account. Offboarding ends all their access at once."
    >
      <div className="stack">
        <form
          className="member-filters"
          role="search"
          onSubmit={(event) => {
            event.preventDefault();
            const value = new FormData(event.currentTarget).get('q');
            setQuery(typeof value === 'string' ? value.trim() : '');
            setNotice('');
          }}
        >
          <div className="stack">
            <label htmlFor={searchId}>Search</label>
            <Input
              id={searchId}
              name="q"
              type="search"
              placeholder="TUM ID, name or GitHub login"
            />
          </div>
          <Button type="submit" variant="outlined">
            Search
          </Button>
        </form>
        {notice && <p role="status">{notice}</p>}
        <ErrorMessage error={people.error ?? preview.error} />
        {query.length >= 2 && people.isPending && <Loading />}
        {query.length < 2 && <Blank title="Enter at least two characters" />}
        {people.data?.length === 0 && <Blank title="Nobody matches this search" />}
        {people.data && people.data.length > 0 && (
          <TableScroll label="People">
            <table className="data-table">
              <caption className="visually-hidden">People</caption>
              <thead>
                <tr>
                  <th scope="col">Person</th>
                  <th scope="col">GitHub</th>
                  <th scope="col">Last sign-in</th>
                  <th scope="col">Open memberships</th>
                  <th scope="col">
                    <span className="visually-hidden">Actions</span>
                  </th>
                </tr>
              </thead>
              <tbody>
                {people.data.map((person) => (
                  <tr key={person.userId}>
                    <td>
                      <strong>{person.name ?? person.tumId}</strong>
                      <br />
                      <span className="muted small">
                        {person.tumId}
                        {person.email ? ` · ${person.email}` : ''}
                      </span>
                    </td>
                    <td>{person.githubLogin ? `@${person.githubLogin}` : '—'}</td>
                    <td>{person.lastSignInAt ? date(person.lastSignInAt) : 'Never'}</td>
                    <td>
                      {person.offboarded ? (
                        <Tag severity="secondary">
                          Offboarded{person.offboardedAt ? ` ${date(person.offboardedAt)}` : ''}
                        </Tag>
                      ) : (
                        person.openMemberships
                      )}
                    </td>
                    <td>
                      {person.userId !== me && person.githubLogin && (
                        <Button
                          variant="text"
                          severity="danger"
                          onClick={() => {
                            setUnlinking(person);
                          }}
                        >
                          Unlink GitHub
                        </Button>
                      )}
                      {person.userId !== me && !person.offboarded && (
                        <Button
                          variant="text"
                          severity="danger"
                          disabled={preview.isPending}
                          onClick={() => {
                            preview.mutate(
                              { id: person.userId, preview: true },
                              {
                                onSuccess: (result) => {
                                  setChosen({ person, preview: result });
                                },
                              },
                            );
                          }}
                        >
                          Offboard
                        </Button>
                      )}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </TableScroll>
        )}
        {unlinking && (
          <UnlinkDialog
            key={unlinking.userId}
            person={unlinking}
            onDone={setNotice}
            onClose={() => {
              setUnlinking(undefined);
            }}
          />
        )}
        {chosen && (
          <OffboardDialog
            key={chosen.person.userId}
            person={chosen.person}
            preview={chosen.preview}
            onDone={setNotice}
            onClose={() => {
              setChosen(undefined);
            }}
          />
        )}
      </div>
    </Page>
  );
}

/** The `people` screen for platform admins (spec 012). */
export function PeoplePage() {
  return <RequireAccount admin>{(me) => <People me={me.id} />}</RequireAccount>;
}
