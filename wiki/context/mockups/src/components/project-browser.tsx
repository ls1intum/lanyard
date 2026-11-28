import { useState } from 'react';
import { EmptyState, FormField, Message, SearchField, Select } from '@tumaet/ui-react';
import { Icon } from '../icons';
import { MIA_STATUS, PROJECTS, ProjectCard } from './project-card';

const ALL = 'All organizations';
const ORGS = [ALL, ...Array.from(new Set(PROJECTS.map((p) => p.org)))];

/** Search, organization filter and the card grid, shared by projects.html and projects-signed-in.html. */
export function ProjectBrowser({ signedIn }: { signedIn: boolean }) {
  const [query, setQuery] = useState('');
  const [org, setOrg] = useState<string>(ALL);
  const q = query.trim().toLowerCase();
  const shown = PROJECTS.filter(
    (p) => (org === ALL || p.org === org) && (!q || [p.name, p.org, p.description, ...p.maintainers].some((s) => s.toLowerCase().includes(q))),
  );
  return (
    <>
      {!signedIn && (
        <Message severity="info" icon={<Icon name="info-circle" />} role="note" className="projects__note">
          You can look at every project without signing in. To request access, sign in with your TUM account.
        </Message>
      )}
      <form className="projects__toolbar" role="search" aria-label="Filter projects" onSubmit={(e) => e.preventDefault()}>
        <FormField label="Search" className="projects__search">
          <SearchField value={query} onChange={setQuery} placeholder="Project, organization or maintainer" />
        </FormField>
        <FormField label="Organization" className="projects__org">
          <Select aria-label="Organization" options={ORGS} value={org} onChange={(v) => setOrg(String(v))} />
        </FormField>
      </form>
      <p className="small muted projects__count" role="status">
        {shown.length === PROJECTS.length ? `${shown.length} projects in ${ORGS.length - 1} organizations` : `${shown.length} of ${PROJECTS.length} projects`}
      </p>
      <h2 className="sr-only">Projects</h2>
      {shown.length ? (
        <ul className="projects__grid" role="list">
          {shown.map((p) => (
            <li key={p.name}><ProjectCard project={p} signedIn={signedIn} my={signedIn ? MIA_STATUS[p.name] : undefined} /></li>
          ))}
        </ul>
      ) : (
        <EmptyState icon={<Icon name="search" size="lg" />} title="No project matches" description="Try another name or choose all organizations." variant="plain" />
      )}
    </>
  );
}
