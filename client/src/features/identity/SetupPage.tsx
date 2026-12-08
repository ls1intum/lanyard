import { useState } from 'react';
import { useQueryClient } from '@tanstack/react-query';
import { Button, Card, Checkbox, Message, buttonAttributes } from '@tumaet/ui-react';
import { Link, useSearchParams } from 'react-router';
import {
  useConfirmPicture,
  useStartGitHubLink,
  getMeQueryKey,
} from '../../api/generated/api/me-hooks';
import type { Me } from '../../api/generated/models/me';
import { ErrorMessage, Page, RequireAccount } from '../common';

const outcomes: Record<string, string> = {
  cancelled: 'GitHub authorization was cancelled.',
  account_taken: 'This GitHub account is already linked to another TUM account.',
  already_linked: 'You already have a linked GitHub account.',
  state_mismatch: 'The link request expired or did not match your session. Start again.',
  error: 'GitHub could not verify the account. Try again.',
  linked: 'Your GitHub account is linked.',
};

function Setup({ me }: { me: Me }) {
  const [params] = useSearchParams();
  const [agreed, setAgreed] = useState(false);
  const [picture, setPicture] = useState(false);
  const cache = useQueryClient();
  const link = useStartGitHubLink({
    onSuccess: (data) => {
      window.location.assign(data.authorizationUrl);
    },
  });
  const confirm = useConfirmPicture({
    onSuccess: (data) => cache.setQueryData(getMeQueryKey(), data),
  });
  const outcome = params.get('github');
  const message = outcome ? outcomes[outcome] : undefined;

  return (
    <Page
      title="Set up your account"
      description={`Signed in as ${me.name ?? me.tumId} (TUM ID ${me.tumId}).`}
      narrow
    >
      {message && (
        <Message severity={outcome === 'linked' ? 'success' : 'warn'} role="status">
          {message}
        </Message>
      )}
      <ol className="setup-steps" aria-label="Setup steps">
        <li aria-current={!me.github ? 'step' : undefined} data-done={Boolean(me.github)}>
          <span className="step-marker" aria-hidden="true">
            {me.github ? '✓' : '1'}
          </span>
          Link GitHub {me.github && <span className="visually-hidden">(done)</span>}
        </li>
        <li
          aria-current={me.github && !me.pictureConfirmedAt ? 'step' : undefined}
          data-done={Boolean(me.pictureConfirmedAt)}
        >
          <span className="step-marker" aria-hidden="true">
            {me.pictureConfirmedAt ? '✓' : '2'}
          </span>
          Check your picture{' '}
          {me.pictureConfirmedAt && <span className="visually-hidden">(done)</span>}
        </li>
      </ol>
      <Card>
        {!me.github ? (
          <div className="stack">
            <h2>Link your GitHub account</h2>
            <p>Lanyard will use this account for project invitations.</p>
            <Message severity="warn">
              Choose the account you use for your work. The link is permanent.
            </Message>
            <label className="choice">
              <Checkbox
                checked={agreed}
                onChange={(event) => {
                  setAgreed(event.currentTarget.checked);
                }}
              />{' '}
              I understand that this link is permanent.
            </label>
            <div className="actions">
              <Button
                disabled={!agreed || link.isPending}
                onClick={() => {
                  link.mutate();
                }}
              >
                Link GitHub account
              </Button>
            </div>
            <ErrorMessage error={link.error} />
          </div>
        ) : (
          <div className="stack">
            <h2>{me.pictureConfirmedAt ? 'Your account is ready' : 'Check your GitHub picture'}</h2>
            <div className="profile">
              <img
                src={me.github.avatarUrl}
                alt={`GitHub profile picture for @${me.github.login}`}
                width="64"
                height="64"
              />
              <strong>@{me.github.login}</strong>
            </div>
            {me.pictureConfirmedAt ? (
              <div className="actions">
                {me.openSteps.includes('ACCEPT_GRANT') ? (
                  <Link {...buttonAttributes()} to="/access">
                    Accept the access waiting for you
                  </Link>
                ) : (
                  <Link {...buttonAttributes()} to="/projects">
                    Browse projects
                  </Link>
                )}
              </div>
            ) : (
              <>
                <p>
                  Maintainers review your GitHub picture when you request access. If you need to
                  update it, change it in{' '}
                  <a href="https://github.com/settings/profile">GitHub profile settings</a>.
                </p>
                <label className="choice">
                  <Checkbox
                    checked={picture}
                    onChange={(event) => {
                      setPicture(event.currentTarget.checked);
                    }}
                  />{' '}
                  My GitHub picture shows my face.
                </label>
                <div className="actions">
                  <Button
                    disabled={!picture || confirm.isPending}
                    onClick={() => {
                      confirm.mutate();
                    }}
                  >
                    Confirm picture
                  </Button>
                </div>
                <ErrorMessage error={confirm.error} />
              </>
            )}
          </div>
        )}
      </Card>
    </Page>
  );
}

export default function SetupPage() {
  return <RequireAccount>{(me) => <Setup me={me} />}</RequireAccount>;
}
