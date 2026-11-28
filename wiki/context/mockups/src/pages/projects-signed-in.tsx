import type { PageMeta } from '../pages';
import { ProjectBrowser } from '../components/project-browser';

export const meta: PageMeta = { title: 'Projects', role: 'student', current: 'projects', description: 'All AET GitHub projects, with your access and requests.' };

export default function ProjectsSignedIn() {
  return (
    <div className="container page">
      <div className="page-head">
        <h1>Projects</h1>
        <p>Each project belongs to an organization on GitHub. Your access and requests are shown on each card.</p>
      </div>
      <ProjectBrowser signedIn />
    </div>
  );
}
