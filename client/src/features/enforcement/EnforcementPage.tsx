import { useState } from 'react';
import { useQueryClient } from '@tanstack/react-query';
import { Button, Card, FormField, Input, Tag, Textarea } from '@tumaet/ui-react';
import {
  getEnforcementQueryKey,
  listLegacyExemptionsQueryKey,
  listReconciliationRunsQueryKey,
  useAddLegacyExemption,
  useChangeEnforcement,
  useEndLegacyExemption,
  useGetEnforcement,
  useListFindings,
  useListLegacyExemptions,
  useListReconciliationRuns,
  useStartReconciliationRun,
} from '../../api/generated/api/enforcement-hooks';
import { useGetAccessPeriods } from '../../api/generated/api/conduct-hooks';
import { useGetOrganization } from '../../api/generated/api/organizations-hooks';
import type { Finding } from '../../api/generated/models/finding';
import type { ModeChange } from '../../api/generated/models/mode-change';
import type { Run } from '../../api/generated/models/run';
import { ModalDialog } from '../../layout/Overlays';
import { BackLink, Blank, ErrorMessage, Loading, Page, TableScroll, date, label } from '../common';
import { RequireOrganization } from '../members/MembersPages';
import { addDays, addPeriod, range, today } from '../requests/PeriodPicker';
import { Cleanup } from './Cleanup';

const actions: Record<Finding['action'], string> = {
  REMOVED: 'Removed',
  ADDED: 'Corrected',
  REPORTED: 'Reported',
  EXEMPTED: 'Exempted',
  FAILED: 'Failed',
};

function planned(finding: Finding, dryRun: boolean) {
  if (finding.plannedAction === 'NONE') return 'Report only';
  return `${dryRun ? 'Would ' : ''}${label(finding.plannedAction).toLowerCase()}`;
}

/** Deleting teams and removing collaborators, which also deletes their private forks, come first (US1.3). */
function priority(finding: Finding) {
  if (finding.plannedAction === 'DELETE_TEAM') return 0;
  if (
    finding.plannedAction === 'REMOVE_COLLABORATOR' ||
    finding.plannedAction === 'REMOVE_OUTSIDE_COLLABORATOR'
  )
    return 1;
  return finding.plannedAction === 'NONE' ? 3 : 2;
}

function Findings({ run }: { run: Run }) {
  const findings = useListFindings({ id: run.id });
  const groups = (['REMOVED', 'ADDED', 'FAILED', 'REPORTED', 'EXEMPTED'] as const)
    .map((action) => ({
      action,
      items: (findings.data?.filter((finding) => finding.action === action) ?? []).toSorted(
        (left, right) => priority(left) - priority(right),
      ),
    }))
    .filter((group) => group.items.length > 0);
  return (
    <div className="stack">
      <ErrorMessage error={findings.error} />
      {findings.isPending && <Loading />}
      {findings.data?.length === 0 && <Blank title="Nothing found" />}
      {groups.length > 0 && (
        <p className="muted">
          Team deletions and collaborator removals come first. Removing a collaborator also deletes
          their private fork of that repository.
        </p>
      )}
      {groups.map((group) => (
        <section key={group.action} className="stack">
          <h3>
            {actions[group.action]} ({group.items.length})
          </h3>
          <TableScroll label={`${actions[group.action]} findings`}>
            <table className="data-table">
              <thead>
                <tr>
                  <th scope="col">Finding</th>
                  <th scope="col">Team or person</th>
                  <th scope="col">Repository</th>
                  <th scope="col">Access found</th>
                  <th scope="col">Action</th>
                </tr>
              </thead>
              <tbody>
                {group.items.map((finding) => (
                  <tr key={finding.id}>
                    <td>{label(finding.kind)}</td>
                    <td>{finding.subjectName ?? '—'}</td>
                    <td>{finding.repository ?? 'Whole organization'}</td>
                    <td>{finding.found ?? '—'}</td>
                    <td>{planned(finding, run.dryRun)}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </TableScroll>
        </section>
      ))}
    </div>
  );
}

function ModeSwitch({ id, mode }: { id: string; mode: 'DRY_RUN' | 'ENFORCING' }) {
  const [preview, setPreview] = useState<ModeChange>();
  const cache = useQueryClient();
  const change = useChangeEnforcement({
    onSuccess: async (result) => {
      if (result.applied) {
        setPreview(undefined);
        await cache.invalidateQueries({ queryKey: getEnforcementQueryKey({ id }) });
      } else setPreview(result);
    },
  });
  if (mode === 'ENFORCING') {
    return (
      <div className="stack">
        <ErrorMessage error={change.error} />
        <Button
          variant="outlined"
          disabled={change.isPending}
          onClick={() => {
            change.mutate({ id, body: { mode: 'DRY_RUN', preview: false } });
          }}
        >
          Switch back to dry run
        </Button>
      </div>
    );
  }
  return (
    <div className="stack">
      <ErrorMessage error={change.error} />
      <Button
        disabled={change.isPending}
        onClick={() => {
          change.mutate({ id, body: { mode: 'ENFORCING', preview: true } });
        }}
      >
        Switch enforcement on
      </Button>
      {preview && (
        <ModalDialog
          header="Switch enforcement on?"
          onClose={() => {
            setPreview(undefined);
          }}
        >
          <div className="stack">
            <p>
              From now on, every check deletes and removes what the dry run of{' '}
              {preview.dryRunAt ? date(preview.dryRunAt) : 'today'} lists:
            </p>
            <ul>
              <li>{preview.teamsToDelete} teams deleted, with their child teams</li>
              <li>{preview.peopleToRemove} people removed from repositories or teams</li>
              <li>{preview.invitationsToCancel} invitations cancelled</li>
              <li>{preview.accessToRemove} team accesses removed</li>
            </ul>
            <p>Removing a collaborator also deletes their private fork of that repository.</p>
            <div className="actions">
              <Button
                severity="danger"
                disabled={change.isPending}
                onClick={() => {
                  change.mutate({ id, body: { mode: 'ENFORCING', preview: false } });
                }}
              >
                Switch enforcement on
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

function ExemptionDialog({ id, onClose }: { id: string; onClose: () => void }) {
  const [subjectType, setSubjectType] = useState<'TEAM' | 'USER'>('TEAM');
  const [githubId, setGithubId] = useState('');
  const [name, setName] = useState('');
  const [endsOn, setEndsOn] = useState('');
  const [reason, setReason] = useState('');
  const periods = useGetAccessPeriods();
  const cache = useQueryClient();
  const add = useAddLegacyExemption({
    onSuccess: async () => {
      await cache.invalidateQueries({ queryKey: listLegacyExemptionsQueryKey({ id }) });
      onClose();
    },
  });
  return (
    <ModalDialog header="Add a legacy exemption" onClose={onClose}>
      <form
        className="stack"
        onSubmit={(event) => {
          event.preventDefault();
          add.mutate({
            id,
            body: {
              subjectType,
              githubId: Number(githubId),
              name: name.trim(),
              endsOn,
              reason: reason.trim(),
            },
          });
        }}
      >
        <FormField label="Exempt a" required>
          {(field) => (
            <select
              {...field}
              className="native-select"
              value={subjectType}
              onChange={(event) => {
                setSubjectType(event.currentTarget.value as 'TEAM' | 'USER');
              }}
            >
              <option value="TEAM">Team</option>
              <option value="USER">Person</option>
            </select>
          )}
        </FormField>
        <FormField label={subjectType === 'TEAM' ? 'Team slug' : 'GitHub login'} required>
          {(field) => (
            <Input
              {...field}
              required
              value={name}
              onChange={(event) => {
                setName(event.currentTarget.value);
              }}
            />
          )}
        </FormField>
        <FormField
          label={subjectType === 'TEAM' ? 'GitHub team ID' : 'GitHub user ID'}
          hint="The numeric ID; it stays the same when the name changes."
          required
        >
          {(field) => (
            <Input
              {...field}
              required
              inputMode="numeric"
              pattern="[0-9]+"
              value={githubId}
              onChange={(event) => {
                setGithubId(event.currentTarget.value);
              }}
            />
          )}
        </FormField>
        <FormField
          label="Last day of the exemption"
          hint={`At most ${periods.data ? range(periods.data.maxDuration) : 'the longest access period'} ahead.`}
          required
        >
          {(field) => (
            <Input
              {...field}
              required
              type="date"
              min={addDays(today(), 1)}
              max={periods.data ? addPeriod(today(), periods.data.maxDuration) : undefined}
              value={endsOn}
              onChange={(event) => {
                setEndsOn(event.currentTarget.value);
              }}
            />
          )}
        </FormField>
        <FormField label="Reason" required>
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
        <ErrorMessage error={add.error} />
        <div className="actions">
          <Button
            type="submit"
            disabled={
              !/^[0-9]+$/.test(githubId) ||
              !name.trim() ||
              !endsOn ||
              !reason.trim() ||
              add.isPending
            }
          >
            Add exemption
          </Button>
          <Button variant="outlined" onClick={onClose}>
            Cancel
          </Button>
        </div>
      </form>
    </ModalDialog>
  );
}

function Exemptions({ id, orgAdmin }: { id: string; orgAdmin: boolean }) {
  const [adding, setAdding] = useState(false);
  const exemptions = useListLegacyExemptions({ id });
  const cache = useQueryClient();
  const end = useEndLegacyExemption({
    onSuccess: async () => {
      await cache.invalidateQueries({ queryKey: listLegacyExemptionsQueryKey({ id }) });
    },
  });
  const active = exemptions.data?.filter((item) => item.active) ?? [];
  return (
    <Card>
      <div className="stack">
        <div className="split">
          <h2>Legacy exemptions</h2>
          {orgAdmin && (
            <Button
              variant="outlined"
              onClick={() => {
                setAdding(true);
              }}
            >
              Add exemption
            </Button>
          )}
        </div>
        <p className="muted">
          An exempted team keeps its members and repository roles; an exempted person keeps their
          direct repository access. Neither keeps anyone in the organization.
        </p>
        <ErrorMessage error={exemptions.error ?? end.error} />
        {exemptions.isPending && <Loading />}
        {exemptions.data && active.length === 0 && <Blank title="No active exemptions" />}
        <ul className="resource-list">
          {active.map((item) => (
            <li key={item.id}>
              <span>
                {label(item.subjectType)} {item.name}
                <span className="muted small"> · {item.reason}</span>
              </span>
              <span className="actions">
                <Tag severity={item.endingSoon ? 'warn' : 'secondary'}>
                  Until {date(item.endsAt, true)}
                </Tag>
                {orgAdmin && (
                  <Button
                    variant="text"
                    severity="danger"
                    disabled={end.isPending}
                    onClick={() => {
                      end.mutate({ id: item.id });
                    }}
                  >
                    End now
                  </Button>
                )}
              </span>
            </li>
          ))}
        </ul>
        {adding && (
          <ExemptionDialog
            id={id}
            onClose={() => {
              setAdding(false);
            }}
          />
        )}
      </div>
    </Card>
  );
}

function Enforcement({ id, platformAdmin }: { id: string; platformAdmin: boolean }) {
  const [selected, setSelected] = useState<string>();
  const org = useGetOrganization({ id });
  const state = useGetEnforcement({ id });
  const runs = useListReconciliationRuns(
    { id },
    {
      refetchInterval: (query) =>
        query.state.data?.some((run) => run.status === 'RUNNING') ? 3_000 : false,
    },
  );
  const cache = useQueryClient();
  const start = useStartReconciliationRun({
    onSuccess: async (run) => {
      setSelected(run.id);
      await cache.invalidateQueries({ queryKey: listReconciliationRunsQueryKey({ id }) });
    },
  });
  const orgAdmin = state.data?.orgAdmin ?? false;
  const run = runs.data?.find((item) => item.id === selected) ?? runs.data?.[0];
  return (
    <Page
      title={org.data ? `Access checks in ${org.data.login}` : 'Access checks'}
      description="Lanyard compares the organization on GitHub with its projects every night and after changes on GitHub."
    >
      <div className="stack">
        <BackLink to={platformAdmin ? `/manage/platform/orgs/${id}` : '/manage/orgs'}>
          {platformAdmin ? 'Organization' : 'Your organizations'}
        </BackLink>
        <ErrorMessage error={org.error ?? state.error ?? runs.error ?? start.error} />
        {state.data && (
          <Card>
            <div className="stack">
              <div className="split">
                <h2>Mode</h2>
                <Tag severity={state.data.mode === 'ENFORCING' ? 'danger' : 'info'}>
                  {state.data.mode === 'ENFORCING' ? 'Enforcing' : 'Dry run'}
                </Tag>
              </div>
              <p>
                {state.data.mode === 'ENFORCING'
                  ? 'Checks delete unknown teams and remove every access that no project grants. Owners are never changed.'
                  : 'Checks only list what they would delete or remove. Nothing changes on GitHub.'}
              </p>
              <div className="actions">
                <Button
                  variant="outlined"
                  disabled={start.isPending}
                  onClick={() => {
                    start.mutate({ id, body: { dryRun: true } });
                  }}
                >
                  Start dry run
                </Button>
                {orgAdmin && state.data.mode === 'ENFORCING' && (
                  <Button
                    severity="danger"
                    disabled={start.isPending}
                    onClick={() => {
                      start.mutate({ id, body: { dryRun: false } });
                    }}
                  >
                    Run now
                  </Button>
                )}
              </div>
              {orgAdmin && <ModeSwitch id={id} mode={state.data.mode} />}
            </div>
          </Card>
        )}
        {state.data && <Cleanup id={id} mode={state.data.cleanupMode} orgAdmin={orgAdmin} />}
        <Exemptions id={id} orgAdmin={orgAdmin} />
        <h2>Checks</h2>
        {runs.isPending && <Loading />}
        {runs.data?.length === 0 && <Blank title="No check has run yet" />}
        {runs.data && runs.data.length > 0 && (
          <div className="actions" role="group" aria-label="Choose a check">
            {runs.data.slice(0, 5).map((item) => (
              <Button
                key={item.id}
                variant={item.id === run?.id ? 'solid' : 'outlined'}
                aria-pressed={item.id === run?.id}
                onClick={() => {
                  setSelected(item.id);
                }}
              >
                {date(item.startedAt)} · {item.dryRun ? 'Dry run' : 'Enforcing'} ·{' '}
                {label(item.status)}
              </Button>
            ))}
          </div>
        )}
        {run?.status === 'RUNNING' && <Loading />}
        {run?.status === 'FAILED' && (
          <p role="alert">The check failed and changed nothing: {run.error}</p>
        )}
        {run?.status === 'COMPLETED' && <Findings run={run} />}
      </div>
    </Page>
  );
}

/** The `enforcement` screen: org admins act, platform admins read and start dry runs (spec 010 FR-017). */
export function EnforcementPage() {
  return (
    <RequireOrganization>
      {(id, me) => <Enforcement id={id} platformAdmin={me.roles.platformAdmin} />}
    </RequireOrganization>
  );
}
