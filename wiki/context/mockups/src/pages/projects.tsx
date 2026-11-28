import type { PageMeta } from '../pages';
import { ProjectBrowser } from '../components/project-browser';

export const meta: PageMeta = { title: 'Projects', role: 'guest', current: 'projects', description: 'All AET GitHub projects you can request access to.' };

export default function Projects() {
  return (
    <div className="container page">
      <div className="page-head">
        <h1>Projects you can request access to</h1>
        <p>Each project belongs to an organization on GitHub. Find the one you work on.</p>
      </div>
      <ProjectBrowser signedIn={false} />
    </div>
  );
}
