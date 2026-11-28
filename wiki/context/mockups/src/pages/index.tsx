import { Panel, ProgressBar, Tag, buttonAttributes } from '@tumaet/ui-react';
import type { PageMeta } from '../pages';
import { Icon } from '../icons';
import { PROJECTS, ProjectCard } from '../components/project-card';

export const meta: PageMeta = {
  title: 'Time-limited access to AET projects',
  role: 'guest',
  description: 'Request time-limited access to AET GitHub projects with your TUM account.',
};

const STEPS = [
  { icon: 'login-2', title: 'Sign in with TUM', text: 'Use the account you already have. There is no new password.' },
  { icon: 'brand-github', title: 'Link GitHub', text: 'Link your GitHub account and check that your GitHub picture shows your face.' },
  { icon: 'calendar-event', title: 'Choose project and time', text: 'Pick a project and how long you need access, up to 12 months.' },
  { icon: 'file-text', title: 'Accept the rules', text: 'Read the AET code of conduct and the AET guidelines, then send your request.' },
  { icon: 'user-check', title: 'A maintainer approves', text: 'You get a GitHub invitation. Access ends on your end date unless you extend it.' },
];

const FAQ = [
  ['Who can request access?', 'Anyone with a TUM account. A maintainer of the project decides on every request. One approval is enough.'],
  ['What happens when my access ends?', 'Lanyard removes you from the project team on GitHub on the end date. Nobody has unlimited access. You can ask for an extension before the end, and a maintainer approves it.'],
  ['Why do maintainers see my GitHub picture?', 'They use it to check that a request comes from the person they know. Lanyard stores no pictures. It shows the one you have on GitHub. You control it by changing it there.'],
  ['Can I link a different GitHub account later?', 'No. Your TUM account stays linked to the GitHub account you choose first, so choose the one you use for your work. Only the deletion of your whole user removes the link.'],
  ['Does Lanyard see my TUM password?', 'No. You sign in at TUM. Lanyard only receives your name, TUM ID and email address.'],
  ['What happens to my data?', 'Request details are deleted one year after your last access ends. If you do not sign in for two years and have no access, Lanyard deletes your account and its GitHub link.'],
];

export default function Index() {
  return (
    <>
      <div className="index-hero">
        <div className="container index-hero__grid">
          <div className="index-hero__text">
            <h1>Get time-limited access to AET's GitHub projects</h1>
            <p className="index-hero__lead">Sign in with your TUM account, link GitHub and request the project you work on. A maintainer approves, and your access ends automatically on the date you choose.</p>
            <div className="cluster">
              <a {...buttonAttributes({ size: 'large' })} href="home-new.html"><Icon name="login-2" />Sign in with TUM account</a>
              <a {...buttonAttributes({ size: 'large', variant: 'outlined', severity: 'secondary' })} href="projects.html">Browse projects</a>
            </div>
            <p className="small muted">You sign in at TUM. Lanyard never sees your password.</p>
          </div>
          <figure className="index-pass" aria-label="Example of an access pass">
            <div className="index-pass__strap" aria-hidden="true"><span className="index-pass__slot" /></div>
            <div className="index-pass__who">
              <span className="index-pass__avatar" aria-hidden="true">MH</span>
              <div className="grow">
                <div className="index-pass__project">Hyperion</div>
                <div className="small muted">ls1intum</div>
              </div>
              <Tag severity="success"><Icon name="circle-check" size="sm" />Active</Tag>
            </div>
            <div className="index-pass__valid">
              <span className="small muted">Valid until</span>
              <span className="index-pass__date">21 April 2027</span>
              <ProgressBar value={96} showValue={false} size="small" severity="success" aria-label="Time left: about six months" />
              <span className="small muted">About six months left</span>
            </div>
            <div className="cluster index-pass__tags">
              <Tag severity="secondary"><Icon name="brand-github" size="sm" />@mia-hartmann</Tag>
              <Tag severity="secondary">Developer</Tag>
            </div>
            <figcaption className="small muted">Sample pass of Mia Hartmann</figcaption>
          </figure>
        </div>
      </div>

      <div className="container">
        <section className="section" aria-labelledby="how">
          <h2 id="how">How you get access</h2>
          <ol className="index-steps" role="list">
            {STEPS.map((s) => (
              <li key={s.title} className="index-step">
                <span className="index-step__icon" aria-hidden="true"><Icon name={s.icon} size="lg" /></span>
                <h3>{s.title}</h3>
                <p className="muted">{s.text}</p>
              </li>
            ))}
          </ol>
        </section>

        <section className="section" aria-labelledby="proj">
          <div className="cluster cluster--between">
            <h2 id="proj">Projects you can request</h2>
            <a {...buttonAttributes({ variant: 'text', severity: 'secondary' })} href="projects.html">See all projects<Icon name="arrow-right" /></a>
          </div>
          <ul className="projects__grid" role="list">
            {PROJECTS.slice(0, 3).map((p) => <li key={p.name}><ProjectCard project={p} /></li>)}
          </ul>
        </section>

        <section className="section index-faq" aria-labelledby="faq">
          <h2 id="faq">Frequently asked questions</h2>
          <div className="stack">
            {FAQ.map(([q, a]) => (
              <Panel key={q} header={q} toggleable defaultCollapsed><p>{a}</p></Panel>
            ))}
          </div>
        </section>
      </div>
    </>
  );
}
