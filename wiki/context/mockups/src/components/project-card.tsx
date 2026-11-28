import { Card, Tag, buttonAttributes } from '@tumaet/ui-react';
import { Icon } from '../icons';

/** Canonical sample projects (see AGENTS.md). Styles for .project-card live in src/pages/projects.css. */
export interface Project { name: string; org: string; description: string; repos: number; maintainers: string[] }
export const PROJECTS: Project[] = [
  { name: 'Hyperion', org: 'ls1intum', description: 'AI-supported creation of programming exercises for Artemis.', repos: 4, maintainers: ['Jonas Weber', 'Mara Klein'] },
  { name: 'Iris', org: 'ls1intum', description: 'The virtual tutor in Artemis: chat help for students and exercises.', repos: 6, maintainers: ['Tim Albrecht'] },
  { name: 'Atlas', org: 'ls1intum', description: 'Competency-based learning paths for Artemis.', repos: 3, maintainers: ['Nora Vogel', 'Paul Schmitt'] },
  { name: 'Helios', org: 'aet-web', description: 'Release and deployment dashboard for AET apps.', repos: 5, maintainers: ['Anna Lehmann'] },
  { name: 'Hephaestus', org: 'aet-web', description: 'Gamified code review and team activity for software projects.', repos: 4, maintainers: ['Felix Braun'] },
  { name: 'Lanyard', org: 'aet-web', description: 'This app: access to AET projects, tied to TUM accounts.', repos: 2, maintainers: ['Sophie Krause'] },
];

/** The signed-in student's relation to a project. */
export type MyStatus = 'none' | 'active' | 'ending' | 'pending';
/** Mia Hartmann (sample data, today is 21 October 2026). */
export const MIA_STATUS: Record<string, { status: MyStatus; text?: string }> = {
  Hyperion: { status: 'active', text: 'until 21 April 2027' },
  Iris: { status: 'ending', text: 'ends in 12 days, on 2 November 2026' },
  Helios: { status: 'active' },
  Atlas: { status: 'pending', text: 'sent 19 October 2026' },
};

export function ProjectCard({ project, signedIn = false, my }: { project: Project; signedIn?: boolean; my?: { status: MyStatus; text?: string } }) {
  const { name, org, description, repos, maintainers } = project;
  const status = my?.status ?? 'none';
  let badge;
  let action;
  if (!signedIn) {
    badge = <Tag severity="info"><Icon name="circle-check" size="sm" />Open for requests</Tag>;
    action = <a {...buttonAttributes({ variant: 'outlined', severity: 'secondary' })} href="home-new.html" aria-label={`Sign in to request access to ${name}`}>Sign in to request</a>;
  } else if (status === 'active') {
    badge = <Tag severity="success"><Icon name="circle-check" size="sm" />You have access</Tag>;
    action = <a {...buttonAttributes({ variant: 'outlined', severity: 'secondary' })} href="home.html" aria-label={`View your access to ${name}`}>View your access</a>;
  } else if (status === 'ending') {
    badge = <Tag severity="warn"><Icon name="alert-triangle" size="sm" />Ends soon</Tag>;
    action = <a {...buttonAttributes({ variant: 'outlined', severity: 'secondary' })} href="home.html" aria-label={`Request extension for ${name}`}>Request extension</a>;
  } else if (status === 'pending') {
    badge = <Tag severity="info"><Icon name="hourglass" size="sm" />Request in review</Tag>;
    action = <a {...buttonAttributes({ variant: 'outlined', severity: 'secondary' })} href="request-status.html" aria-label={`View request for ${name}`}>View request</a>;
  } else {
    badge = <Tag severity="info"><Icon name="circle-check" size="sm" />Open for requests</Tag>;
    action = <a {...buttonAttributes()} href="request.html" aria-label={`Request access to ${name}`}>Request access</a>;
  }
  return (
    <Card
      className="project-card"
      header={<h3 className="project-card__name">{name}</h3>}
      subheader={<span className="project-card__org"><Icon name="building-community" size="sm" />{org}</span>}
      footer={
        <div className="project-card__foot">
          <div className="project-card__state">
            {badge}
            {signedIn && my?.text && <span className="small muted">{my.text}</span>}
          </div>
          {action}
        </div>
      }
    >
      <p className="project-card__desc">{description}</p>
      <ul className="project-card__meta">
        <li><Icon name="git-branch" size="sm" />{repos} repositories</li>
        <li><Icon name="users" size="sm" /><span>Maintainer{maintainers.length > 1 ? 's' : ''}: {maintainers.join(', ')}</span></li>
      </ul>
    </Card>
  );
}
