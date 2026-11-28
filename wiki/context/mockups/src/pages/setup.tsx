import { useEffect, useRef, useState } from 'react';
import { Button, Card, Checkbox, Message, Tag, buttonAttributes } from '@tumaet/ui-react';
import type { PageMeta } from '../pages';
import { Icon } from '../icons';

export const meta: PageMeta = { title: 'Set up your account', role: 'student', current: 'home', description: 'Link your GitHub account and check your GitHub picture.' };

const STEPS = ['Link GitHub', 'Check your picture', 'Done'];

export default function Setup() {
  const [step, setStep] = useState(0);
  const [linked, setLinked] = useState(false);
  const [permanent, setPermanent] = useState(false);
  const [face, setFace] = useState(false);
  const heading = useRef<HTMLHeadingElement>(null);
  const moved = useRef(false);
  useEffect(() => {
    if (moved.current) heading.current?.focus();
  }, [step]);
  const go = (n: number) => { moved.current = true; setStep(n); };

  return (
    <div className="container container--narrow page">
      <div className="page-head">
        <h1>Set up your account</h1>
        <p>You are signed in as Mia Hartmann (TUM ID ga47xyz). This takes a minute.</p>
      </div>

      <ol className="setup__steps" aria-label="Setup steps">
        {STEPS.map((s, i) => (
          <li key={s} className="setup__step" aria-current={i === step ? 'step' : undefined} data-state={i < step ? 'done' : i === step ? 'current' : 'todo'}>
            <span className="setup__num" aria-hidden="true">{i < step ? <Icon name="check" /> : i + 1}</span>
            <span>{s}<span className="sr-only">{i < step ? ', done' : i === step ? ', current step' : ', not started'}</span></span>
          </li>
        ))}
      </ol>

      {step === 0 && (
        <Card className="setup__panel">
          <div className="stack">
            <h2 ref={heading} tabIndex={-1}>Link your GitHub account</h2>
            <p>Lanyard invites this account to your project teams. You sign in with GitHub once. Lanyard reads your GitHub user name and ID, nothing else.</p>
            <Message severity="warn" icon={<Icon name="alert-triangle" />} role="note">
              <strong>Choose the account you use for your work.</strong> One TUM account has one GitHub account, and the other way round. The link is permanent: neither you nor an admin can change it later. Only deleting your whole user removes it.
            </Message>
            {linked ? (
              <Message severity="success" icon={<Icon name="circle-check" />}>GitHub account <strong>@mia-hartmann</strong> is linked to your TUM account.</Message>
            ) : (
              <>
                <label className="setup__check">
                  <Checkbox checked={permanent} onChange={setPermanent} />
                  <span>I understand that I cannot change the GitHub account later.</span>
                </label>
                {!permanent && <p className="small muted setup__hint"><Icon name="info-circle" size="sm" />Tick the box to continue.</p>}
              </>
            )}
            <div className="cluster cluster--between">
              <a {...buttonAttributes({ variant: 'text', severity: 'secondary' })} href="home-new.html">Back to start</a>
              {linked ? (
                <Button onClick={() => go(1)}>Continue<Icon name="arrow-right" /></Button>
              ) : (
                <Button icon={<Icon name="brand-github" />} disabled={!permanent} onClick={() => setLinked(true)}>Continue with GitHub</Button>
              )}
            </div>
          </div>
        </Card>
      )}

      {step === 1 && (
        <Card className="setup__panel">
          <div className="stack">
            <h2 ref={heading} tabIndex={-1}>Check your GitHub picture</h2>
            <p>Maintainers look at your GitHub picture before they approve a request. Lanyard stores no picture of its own, so this is what they see.</p>
            <div className="setup__picture">
              <span className="setup__avatar" aria-hidden="true">MH</span>
              <div className="grow">
                <strong>@mia-hartmann</strong>
                <div className="small muted">Picture loaded from GitHub just now</div>
              </div>
              <a {...buttonAttributes({ variant: 'outlined', severity: 'secondary' })} href="https://github.com/settings/profile">Change it on GitHub<Icon name="external-link" size="sm" /></a>
            </div>
            <label className="setup__check">
              <Checkbox checked={face} onChange={setFace} />
              <span><strong>My GitHub picture shows my face.</strong><br /><span className="muted">A clear, recent photo of you. Maintainers reject requests with logos, drawings or group photos.</span></span>
            </label>
            {!face && <p className="small muted setup__hint"><Icon name="info-circle" size="sm" />Confirm your picture to continue.</p>}
            <div className="cluster cluster--between">
              <Button variant="outlined" severity="secondary" onClick={() => go(0)}>Back</Button>
              <Button disabled={!face} onClick={() => go(2)}>Continue<Icon name="arrow-right" /></Button>
            </div>
          </div>
        </Card>
      )}

      {step === 2 && (
        <Card className="setup__panel">
          <div className="stack">
            <h2 ref={heading} tabIndex={-1}>You are ready to request access</h2>
            <Message severity="success" icon={<Icon name="circle-check" />}>Your TUM account and your GitHub account <strong>@mia-hartmann</strong> are linked, and you confirmed your GitHub picture.</Message>
            <ul className="setup__done">
              <li><Tag severity="success" size="sm">Done</Tag>TUM account ga47xyz</li>
              <li><Tag severity="success" size="sm">Done</Tag>GitHub account @mia-hartmann (permanent)</li>
              <li><Tag severity="success" size="sm">Done</Tag>GitHub picture confirmed</li>
            </ul>
            <p>Pick the project you work on and how long you need access. A maintainer reviews your request.</p>
            <div className="cluster cluster--between">
              <Button variant="outlined" severity="secondary" onClick={() => go(1)}>Back</Button>
              <a {...buttonAttributes()} href="projects-signed-in.html">Browse projects<Icon name="arrow-right" /></a>
            </div>
          </div>
        </Card>
      )}
    </div>
  );
}
