import { useState } from 'react';
import { useQueryClient } from '@tanstack/react-query';
import { Button, Card, Checkbox, Tag } from '@tumaet/ui-react';
import {
  getCleanupListQueryKey,
  getEnforcementQueryKey,
  useChangeCleanupMode,
  useGetCleanupList,
  useRemoveFromOrganization,
} from '../../api/generated/api/enforcement-hooks';
import type { CleanupModeChange } from '../../api/generated/models/cleanup-mode-change';
import { ModalDialog } from '../../layout/Overlays';
import { Blank, ErrorMessage, Loading, TableScroll, date } from '../common';

type Mode = 'AUTOMATIC' | 'MANUAL';

function ModeChoice({ id, mode }: { id: string; mode: Mode }) {
  const [preview, setPreview] = useState<CleanupModeChange>();
  const cache = useQueryClient();
  const change = useChangeCleanupMode({
    onSuccess: async (result) => {
      if (!result.applied) {
        setPreview(result);
        return;
      }
      setPreview(undefined);
      await Promise.all([
        cache.invalidateQueries({ queryKey: getEnforcementQueryKey({ id }) }),
        cache.invalidateQueries({ queryKey: getCleanupListQueryKey({ id }) }),
      ]);
    },
  });
  const next: Mode = mode === 'AUTOMATIC' ? 'MANUAL' : 'AUTOMATIC';
  return (
    <div className="stack">
      <ErrorMessage error={change.error} />
      <div className="actions">
        <Button
          variant="outlined"
          disabled={change.isPending}
          onClick={() => {
            change.mutate({ id, body: { mode: next, preview: next === 'AUTOMATIC' } });
          }}
        >
          {next === 'AUTOMATIC' ? 'Switch to automatic cleanup' : 'Switch to manual cleanup'}
        </Button>
      </div>
      {preview && (
        <ModalDialog
          header="Switch to automatic cleanup?"
          onClose={() => {
            setPreview(undefined);
          }}
        >
          <div className="stack">
            <p>
              From now on, Lanyard takes people out of the organization when their last membership
              ends. Enforcing checks also remove the {preview.peopleToRemove}{' '}
              {preview.peopleToRemove === 1 ? 'person' : 'people'} on the cleanup list whom Lanyard
              managed before. Others on the list stay until an org admin removes them.
            </p>
            <div className="actions">
              <Button
                severity="danger"
                disabled={change.isPending}
                onClick={() => {
                  change.mutate({ id, body: { mode: 'AUTOMATIC', preview: false } });
                }}
              >
                Switch to automatic cleanup
              </Button>
              <Button
                variant="outlined"
                onClick={() => {
                  setPreview(undefined);
                }}
              >
                Cancel
              </Button>
            </div>
          </div>
        </ModalDialog>
      )}
    </div>
  );
}

/**
 * How people leave the organization once their last membership ends, and the people without a membership
 * (spec 011, ORG-8). Org admins switch the mode and remove people; platform admins read.
 */
export function Cleanup({ id, mode, orgAdmin }: { id: string; mode: Mode; orgAdmin: boolean }) {
  const [chosen, setChosen] = useState<number[]>([]);
  const [notice, setNotice] = useState('');
  const list = useGetCleanupList({ id });
  const cache = useQueryClient();
  const remove = useRemoveFromOrganization({
    onSuccess: async (result) => {
      setChosen([]);
      setNotice(
        `Lanyard queued the removal of ${String(result.githubIds.length)} ${
          result.githubIds.length === 1 ? 'person' : 'people'
        } from the organization.`,
      );
      await cache.invalidateQueries({ queryKey: getCleanupListQueryKey({ id }) });
    },
  });
  const people = list.data?.people ?? [];
  return (
    <Card>
      <div className="stack">
        <div className="split">
          <h2>Organization cleanup</h2>
          <Tag severity={mode === 'AUTOMATIC' ? 'info' : 'secondary'}>
            {mode === 'AUTOMATIC' ? 'Automatic' : 'Manual'}
          </Tag>
        </div>
        <p>
          {mode === 'AUTOMATIC'
            ? 'People leave the organization when their last membership ends.'
            : 'People stay in the organization when their last membership ends, until an org admin removes them below. Offboarding always removes them.'}
        </p>
        {orgAdmin && <ModeChoice id={id} mode={mode} />}
        <h3>People without a membership</h3>
        <ErrorMessage error={list.error ?? remove.error} />
        {list.isPending && <Loading />}
        {list.data && !list.data.runAt && (
          <Blank title="No check has run yet" description="Start a dry run to fill this list." />
        )}
        {list.data?.runAt && <p className="muted">From the check of {date(list.data.runAt)}.</p>}
        {list.data?.runAt && people.length === 0 && (
          <Blank title="Everyone in the organization has a membership or is an owner" />
        )}
        {notice && <p role="status">{notice}</p>}
        {people.length > 0 && (
          <form
            className="stack"
            onSubmit={(event) => {
              event.preventDefault();
              if (chosen.length) remove.mutate({ id, body: { githubIds: chosen } });
            }}
          >
            <TableScroll label="People without a membership">
              <table className="data-table">
                <caption className="visually-hidden">People without a membership</caption>
                <thead>
                  <tr>
                    {orgAdmin && (
                      <th scope="col">
                        <span className="visually-hidden">Select</span>
                      </th>
                    )}
                    <th scope="col">GitHub</th>
                    <th scope="col">Lanyard</th>
                    <th scope="col">Last check</th>
                  </tr>
                </thead>
                <tbody>
                  {people.map((person) => (
                    <tr key={person.githubId}>
                      {orgAdmin && (
                        <td>
                          <Checkbox
                            aria-label={`Select @${person.login}`}
                            checked={chosen.includes(person.githubId)}
                            onChange={(event) => {
                              const checked = event.currentTarget.checked;
                              setChosen((current) =>
                                checked
                                  ? [...current, person.githubId]
                                  : current.filter((value) => value !== person.githubId),
                              );
                            }}
                          />
                        </td>
                      )}
                      <td>@{person.login}</td>
                      <td>{person.managedBefore ? 'Managed before' : 'Never managed'}</td>
                      <td>{person.action === 'REMOVED' ? 'Removed' : 'Reported'}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </TableScroll>
            {orgAdmin && (
              <div className="actions">
                <Button
                  type="submit"
                  severity="danger"
                  disabled={chosen.length === 0 || remove.isPending}
                >
                  Remove from organization
                </Button>
              </div>
            )}
          </form>
        )}
      </div>
    </Card>
  );
}
