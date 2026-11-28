import { Card, Tag } from '@tumaet/ui-react';
import type { PageMeta } from '../pages';
import { Icon } from '../icons';
import { ISSUES, SHA, VERSION } from '../data';

export const meta: PageMeta = { title: 'About', role: 'guest', description: 'What Lanyard does, who builds it, and the imprint and privacy statement.' };

const FEATURES = [
  { icon: 'folders', title: 'Every project in one place', text: 'See all AET organizations and projects, and who maintains them, before you sign in.' },
  { icon: 'id-badge-2', title: 'One verified identity', text: 'Each TUM account is linked to one GitHub account. The link is permanent.' },
  { icon: 'calendar-event', title: 'Access with an end date', text: 'You choose how long you need access. Nobody has unlimited access.' },
  { icon: 'user-check', title: 'A maintainer decides', text: 'A maintainer of the project reviews each request and your GitHub picture.' },
  { icon: 'refresh', title: 'Extensions on request', text: 'Ask for more time before access ends. A maintainer approves every extension.' },
  { icon: 'shield-check', title: 'Only the app grants access', text: 'Lanyard manages the GitHub teams and removes access it did not grant.' },
];

export default function About() {
  return (
    <div className="container container--narrow page about">
      <div className="page-head">
        <h1>About Lanyard</h1>
        <p>Lanyard gives students time-limited access to AET projects on GitHub and keeps one verified link between your TUM account and your GitHub account.</p>
      </div>

      <section aria-labelledby="features">
        <h2 id="features">Features</h2>
        <ul className="about__features" role="list">
          {FEATURES.map((f) => (
            <li key={f.title}>
              <Card className="about__feature" header={<h3>{f.title}</h3>}>
                <span className="about__feature-icon" aria-hidden="true"><Icon name={f.icon} size="lg" /></span>
                <p className="muted">{f.text}</p>
              </Card>
            </li>
          ))}
        </ul>
        <p className="muted about__later">Coming later: Slack accounts and channels, and Keycloak groups for VM access.</p>
      </section>

      <section className="section" aria-labelledby="contributors">
        <h2 id="contributors">Contributors</h2>
        <p className="muted">Lanyard is built by the Applied Education Technologies (AET) team at the Technical University of Munich. It is open source.</p>
        <ul className="about__people" role="list">
          <li><span className="about__avatar" aria-hidden="true">SK</span><div><strong>Sophie Krause</strong><div className="small muted">Maintainer of Lanyard</div></div></li>
          <li><span className="about__avatar" aria-hidden="true">LF</span><div><strong>Lena Fischer</strong><div className="small muted">Platform administration</div></div></li>
          <li><span className="about__avatar" aria-hidden="true">AE</span><div><strong>AET team</strong><div className="small muted">Design and development</div></div></li>
        </ul>
      </section>

      <section className="section" aria-labelledby="version">
        <h2 id="version">Version</h2>
        <dl className="facts">
          <dt>Version</dt><dd>{VERSION}</dd>
          <dt>Commit</dt><dd><code>{SHA}</code></dd>
          <dt>Source code</dt><dd><a href={'https://github.com/ls1intum/lanyard'}>GitHub repository <Icon name="external-link" size="sm" /></a></dd>
          <dt>Problems</dt><dd><a href={ISSUES}>Report a bug <Icon name="external-link" size="sm" /></a></dd>
        </dl>
      </section>

      <section className="section" id="legal" aria-labelledby="legal-h">
        <h2 id="legal-h">Imprint and privacy</h2>
        <p className="muted"><Tag severity="info">Placeholder</Tag> The final texts come from the TUM chair that runs Lanyard.</p>
        <div className="stack">
          <Card id="imprint" header={<h3>Imprint</h3>}>
            <p>Technical University of Munich, Chair for Applied Education Technologies (AET), Boltzmannstrasse 3, 85748 Garching. Contact: aet@example.tum.de.</p>
          </Card>
          <Card id="privacy" header={<h3>Privacy</h3>}>
            <div className="stack">
              <p>Lanyard stores your name, TUM ID, email address and the GitHub account you link, to give you time-limited access to projects and to show maintainers who is asking.</p>
              <ul className="about__list">
                <li>Lanyard stores no pictures. Maintainers see the picture you have on GitHub.</li>
                <li>Request details are deleted one year after your last access ends.</li>
                <li>The audit log is kept for one year.</li>
                <li>If you do not sign in for two years and have no access, Lanyard deletes your account and the GitHub link.</li>
                <li>You can ask the platform admins to delete your data at any time.</li>
              </ul>
            </div>
          </Card>
        </div>
      </section>
    </div>
  );
}
