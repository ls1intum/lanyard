import { Card, ProgressBar, Tag, buttonAttributes, Message } from '@tumaet/ui-react';
import { Link, useSearchParams } from 'react-router';
import { useGetMe } from '../../api/generated/api/me-hooks';
import { Icon } from '../../icons/Icon';
import { Page } from '../common';

export default function LandingPage() {
  const [query] = useSearchParams();
  const me = useGetMe();
  return (
    <>
      <section className="hero">
        <div className="container hero-grid">
          <div className="hero-copy">
            <h1>Get time-limited access to AET’s GitHub projects</h1>
            <p>
              Sign in with your TUM account, link GitHub, and request access to the project you work
              on. A maintainer reviews your request.
            </p>
            {query.get('signin') === 'error' && (
              <Message severity="error" role="alert">
                {query.get('code') === 'identity_mismatch'
                  ? 'Lanyard could not match your TUM account. Contact a platform admin.'
                  : 'Sign-in failed. Try again.'}
              </Message>
            )}
            <div className="actions">
              {me.data ? (
                <Link to="/access" {...buttonAttributes({ size: 'large' })}>
                  Go to your access <Icon name="arrow-right" />
                </Link>
              ) : (
                <a href="/login" {...buttonAttributes({ size: 'large' })}>
                  <Icon name="login-2" /> Sign in with TUM
                </a>
              )}
              <Link
                to="/projects"
                {...buttonAttributes({ size: 'large', variant: 'outlined', severity: 'secondary' })}
              >
                Browse projects
              </Link>
            </div>
          </div>
          <figure className="example-pass">
            <Card>
              <div className="stack">
                <div className="split">
                  <div>
                    <strong>Hyperion</strong>
                    <div className="muted">ls1intum</div>
                  </div>
                  <Tag severity="success">Active</Tag>
                </div>
                <div>
                  Valid until <strong>21 April 2027</strong>
                </div>
                <ProgressBar value={75} showValue={false} aria-label="Access time remaining" />
                <figcaption className="muted">Example project access pass</figcaption>
              </div>
            </Card>
          </figure>
        </div>
      </section>
      <section className="container page" aria-labelledby="access-steps">
        <h2 id="access-steps">How you get access</h2>
        <ol className="step-grid">
          {[
            ['login-2', 'Sign in with TUM', 'Use your existing TUM account.'],
            ['brand-github', 'Link GitHub', 'Connect the account you use for your work.'],
            ['clipboard-check', 'Request access', 'Choose a project and read the code of conduct.'],
            ['user-check', 'Accept your invitation', 'GitHub sends an invitation after approval.'],
          ].map(([icon, title, text]) => (
            <li key={title}>
              <Icon name={icon ?? ''} />
              <h3>{title}</h3>
              <p className="muted">{text}</p>
            </li>
          ))}
        </ol>
      </section>
    </>
  );
}

export function AboutPage() {
  return (
    <Page title="About Lanyard" narrow>
      <div className="stack">
        <p>
          Lanyard manages time-limited access to GitHub projects at AET, Technical University of
          Munich.
        </p>
        <h2 id="privacy">Your data</h2>
        <p>
          Lanyard uses your TUM ID, name, and email from TUM sign-in. It stores your GitHub account
          ID and login. Profile pictures are loaded directly from GitHub. The{' '}
          <Link to="/privacy">privacy policy</Link> has the details.
        </p>
        <h2>Help</h2>
        <a href="https://docs.lanyard.aet.cit.tum.de/user/">User guide</a>
        <a href="https://docs.lanyard.aet.cit.tum.de/maintainer/">Maintainer guide</a>
      </div>
    </Page>
  );
}

export function InstalledPage() {
  return <Page title="Installation received" description="Lanyard is checking it." narrow />;
}

export function NotFoundPage() {
  return (
    <Page title="Page not found" description="The address may be mistyped, or the page has moved.">
      <div className="actions">
        <Link {...buttonAttributes()} to="/projects">
          Browse projects
        </Link>
      </div>
    </Page>
  );
}
