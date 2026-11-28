import { day } from './dates';

/** Sample data for the access pages. Same people, projects and dates as the other screens (see AGENTS.md). */
export interface ProjectInfo {
  id: string; name: string; org: string; repos: number; maintainers: string[];
  /** What the sample user already has: an active membership or a request in review. */
  state?: 'active' | 'in-review';
}
export const PROJECTS: ProjectInfo[] = [
  { id: 'hyperion', name: 'Hyperion', org: 'ls1intum', repos: 4, maintainers: ['Jonas Weber', 'Mara Klein'], state: 'active' },
  { id: 'iris', name: 'Iris', org: 'ls1intum', repos: 6, maintainers: ['Tim Albrecht'], state: 'active' },
  { id: 'atlas', name: 'Atlas', org: 'ls1intum', repos: 3, maintainers: ['Nora Vogel', 'Paul Schmitt'], state: 'in-review' },
  { id: 'helios', name: 'Helios', org: 'aet-web', repos: 5, maintainers: ['Anna Lehmann'], state: 'active' },
  { id: 'hephaestus', name: 'Hephaestus', org: 'aet-web', repos: 4, maintainers: ['Felix Braun'] },
  { id: 'lanyard', name: 'Lanyard', org: 'aet-web', repos: 2, maintainers: ['Sophie Krause'] },
];
export const projectById = (id: string) => PROJECTS.find((p) => p.id === id);

export const GITHUB = '@mia-hartmann';

/** Mia's memberships. Progress counts from the start to the end date. */
export interface Membership { id: string; project: string; start: Date; end: Date; team: string }
export const MEMBERSHIPS: Membership[] = [
  { id: 'hyperion', project: 'hyperion', start: day(2026, 10, 13), end: day(2027, 4, 21), team: 'hyperion-developers' },
  { id: 'iris', project: 'iris', start: day(2026, 5, 4), end: day(2026, 11, 2), team: 'iris-developers' },
  { id: 'helios', project: 'helios', start: day(2026, 9, 21), end: day(2027, 1, 21), team: 'helios-developers' },
];
/** An access that ended on 15 October 2026 while an extension request stayed open (MEM-3). */
export const ENDED: Membership = { id: 'lanyard', project: 'lanyard', start: day(2026, 4, 15), end: day(2026, 10, 15), team: 'lanyard-developers' };

/** The comment a maintainer wrote when rejecting Mia's request for Hephaestus. A rejection always has one (REQ-3). */
export const REJECTION_COMMENT = 'Your GitHub picture does not show your face. Please use a clear photo of your face as your GitHub picture, then send the request again. Your other details are fine.';
