import { useState } from 'react';
import { useQueryClient } from '@tanstack/react-query';
import { Button, Card, Checkbox } from '@tumaet/ui-react';
import {
  getEmailSettingsQueryKey,
  useGetEmailSettings,
  useSetEmailSettings,
} from '../../api/generated/api/me-hooks';
import { useGetAccessPeriods } from '../../api/generated/api/conduct-hooks';
import type { Me } from '../../api/generated/models/me';
import { range } from '../requests/PeriodPicker';
import { ErrorMessage, Loading, Page, RequireAccount } from '../common';

interface Kind {
  key: string;
  title: string;
  description: string;
  /** Shown only to maintainers, org admins and platform admins; everyone sees the rest. */
  managers?: boolean;
}

const kinds: Kind[] = [
  {
    key: 'REQUEST_DECIDED',
    title: 'Decisions about your access',
    description:
      'A request or extension is approved or rejected, or your access is granted, extended or revoked.',
  },
  {
    key: 'ACCESS_ENDING',
    title: 'Your access ends soon',
    description: 'Before a membership ends.',
  },
  {
    key: 'INVITATION_PENDING',
    title: 'Unaccepted GitHub invitations',
    description: 'One reminder when you have not accepted a GitHub invitation after three days.',
  },
  {
    key: 'NEW_REQUEST',
    title: 'New requests',
    description:
      'Someone requests access or more time in a project you decide for, or a grant you made lapsed.',
    managers: true,
  },
  {
    key: 'EXPIRING_MEMBERS_DIGEST',
    title: 'Weekly digest',
    description: 'On Mondays, the memberships of your projects that end within two weeks.',
    managers: true,
  },
  {
    key: 'APPOINTMENT_ENDING',
    title: 'Maintainer appointments end soon',
    description:
      'Before your own appointment ends, and for org and platform admins before any in their scope ends.',
    managers: true,
  },
  {
    key: 'NO_MAINTAINER',
    title: 'Projects without a maintainer',
    description: 'A project in your organization has no active maintainer any more.',
    managers: true,
  },
];

/** "14 days and 3 days before a membership ends.", from the configured reminder offsets (spec 016). */
function reminders(offsets: readonly string[] | undefined) {
  if (!offsets?.length) return 'Before a membership ends.';
  const parts = offsets.map(range);
  const list =
    parts.length === 1 ? parts[0] : `${parts.slice(0, -1).join(', ')} and ${String(parts.at(-1))}`;
  return `${String(list)} before a membership ends.`;
}

function visible(kind: Kind, me: Me) {
  if (!kind.managers) return true;
  return (
    me.roles.platformAdmin ||
    me.roles.orgAdminOf.length > 0 ||
    me.roles.maintainerOf.some((role) => role.status === 'ACTIVE')
  );
}

function Settings({ me, saved }: { me: Me; saved: Readonly<Record<string, boolean>> }) {
  const [draft, setDraft] = useState<Record<string, boolean>>({ ...saved });
  const [notice, setNotice] = useState('');
  const cache = useQueryClient();
  const save = useSetEmailSettings({
    onSuccess: (result) => {
      cache.setQueryData(getEmailSettingsQueryKey(), result);
      setNotice('Your email settings are saved.');
    },
  });
  const periods = useGetAccessPeriods();
  const shown = kinds.filter((kind) => visible(kind, me));
  return (
    <Card>
      <form
        className="stack"
        onSubmit={(event) => {
          event.preventDefault();
          const body: Record<string, boolean> = {};
          shown.forEach((kind) => {
            body[kind.key] = draft[kind.key] ?? true;
          });
          save.mutate({ body });
        }}
      >
        <fieldset className="stack">
          <legend>Send me an email when</legend>
          {shown.map((kind) => (
            <label key={kind.key} className="choice">
              <Checkbox
                checked={draft[kind.key] ?? true}
                onChange={(event) => {
                  const checked = event.currentTarget.checked;
                  setNotice('');
                  setDraft((current) => ({ ...current, [kind.key]: checked }));
                }}
              />
              <span>
                <strong>{kind.title}</strong>
                <br />
                <span className="muted small">
                  {kind.key === 'ACCESS_ENDING'
                    ? reminders(periods.data?.reminderOffsets)
                    : kind.description}
                </span>
              </span>
            </label>
          ))}
        </fieldset>
        <p className="muted">
          Mails about errors that need your action are always sent. Mails go to{' '}
          {me.email ?? 'the address of your TUM account'}.
        </p>
        <ErrorMessage error={save.error} />
        {notice && <p role="status">{notice}</p>}
        <div className="actions">
          <Button type="submit" disabled={save.isPending}>
            Save email settings
          </Button>
        </div>
      </form>
    </Card>
  );
}

function EmailSettings({ me }: { me: Me }) {
  const settings = useGetEmailSettings();
  return (
    <Page title="Email settings" description="Choose which mails Lanyard sends you." narrow>
      <div className="stack">
        <ErrorMessage error={settings.error} />
        {settings.isPending && <Loading />}
        {settings.data && <Settings me={me} saved={settings.data} />}
      </div>
    </Page>
  );
}

/** The person's mail choices (spec 016 US4, REQ-10). */
export function EmailSettingsPage() {
  return <RequireAccount>{(me) => <EmailSettings me={me} />}</RequireAccount>;
}
