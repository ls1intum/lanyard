/** Sample data of the org admin pages (org, project-new, enforcement, audit, org-settings). Today is 21 October 2026. */
import { day } from './dates';

export const ORG = 'ls1intum';
export const ME = { name: 'Sophie Krause', tum: 'ge98def' };

export interface OrgProject {
  id: string;
  name: string;
  description: string;
  repos: string[];
  students: number;
  invited: number;
  waiting: number;
  requestsOpen: boolean;
  maintainers: Array<{ name: string; tum: string; end: Date }>;
}

export const PROJECTS: OrgProject[] = [
  {
    id: 'hyperion', name: 'Hyperion', description: 'AI-supported creation of programming exercises for Artemis.',
    repos: ['Hyperion', 'hyperion-server', 'hyperion-client', 'hyperion-docs'], students: 4, invited: 1, waiting: 4, requestsOpen: true,
    maintainers: [{ name: 'Jonas Weber', tum: 'go12abc', end: day(2027, 7, 14) }, { name: 'Mara Klein', tum: 'ge45ghi', end: day(2026, 11, 20) }],
  },
  {
    id: 'iris', name: 'Iris', description: 'The virtual tutor in Artemis.',
    repos: ['Iris', 'Pyris', 'iris-client', 'iris-docs', 'iris-eval', 'iris-prompts'], students: 12, invited: 0, waiting: 2, requestsOpen: true,
    maintainers: [{ name: 'Tim Albrecht', tum: 'go45hij', end: day(2027, 5, 31) }],
  },
  {
    id: 'atlas', name: 'Atlas', description: 'Competency-based learning paths.',
    repos: ['Atlas', 'atlas-server', 'atlas-docs'], students: 7, invited: 0, waiting: 1, requestsOpen: true,
    maintainers: [{ name: 'Nora Vogel', tum: 'ga35klm', end: day(2027, 3, 15) }, { name: 'Paul Schmitt', tum: 'ga22jkl', end: day(2027, 6, 30) }],
  },
];

/** The owners of the GitHub org ls1intum, read from GitHub: the org admins (ORG-4). No end date; owners change on GitHub. */
export const ORG_ADMINS = [
  { name: 'Sophie Krause', tum: 'ge98def', gh: 'sophie-krause' },
  { name: 'Paul Schmitt', tum: 'ga22jkl', gh: 'pschmitt' },
];
/** When Lanyard last read the owners from GitHub. */
export const OWNERS_READ = '21 October 2026, 03:00';

/** Repositories of the org that a new project can map (project-new). */
export interface OrgRepo {
  name: string;
  mappedIn?: { project: string; students: number };
  /** People with access that does not come through a project team: PRJ-6 removes it once the repo is mapped. */
  other?: { people: number; what: string };
}
export const REPOS: OrgRepo[] = [
  { name: 'ls1intum/Apollon', other: { people: 2, what: '2 direct collaborators' } },
  { name: 'ls1intum/apollon-server', other: { people: 5, what: '5 members of the team apollon-legacy' } },
  { name: 'ls1intum/apollon-docs' },
  { name: 'ls1intum/apollon-android' },
  { name: 'ls1intum/iris-docs', mappedIn: { project: 'Iris', students: 12 } },
  { name: 'ls1intum/hyperion-docs', mappedIn: { project: 'Hyperion', students: 4 } },
];

/** A team that already exists on GitHub (PRJ-3). */
export interface ExistingTeam { members: string[]; visibility: string; role: string; repos: number }
export const EXISTING_TEAMS: Record<string, ExistingTeam> = {
  'apollon-developers': {
    members: ['@lukas-m', '@sarah-k', '@tom-b', '@hannah-w', '@david-r', '@julia-s', '@max-p'],
    visibility: 'Secret', role: 'Read', repos: 3,
  },
};

export type FindingKind = 'collaborator' | 'team' | 'base' | 'invitation' | 'outside' | 'owner' | 'drift';
export const KIND_LABEL: Record<FindingKind, string> = {
  collaborator: 'Direct collaborator',
  team: 'Other team',
  base: 'Org base permission',
  invitation: 'Unmanaged invitation',
  outside: 'Outside collaborator',
  owner: 'Org owner',
  drift: 'Team drift',
};
export interface Finding {
  id: string;
  kind: FindingKind;
  repo: string;
  project: string;
  who: string;
  /** removed: done by the last run. proposed: found since, goes with the next run (or only reported in dry run). report: Lanyard cannot change it. exempt: legacy exemption. off: the check is off for that team, so the team and its members are ignored (other access on the same repositories is still checked). */
  action: 'removed' | 'proposed' | 'report' | 'exempt' | 'off';
  detail?: string;
}
export const FINDINGS: Finding[] = [
  { id: 'f1', kind: 'collaborator', repo: 'ls1intum/hyperion-server', project: 'Hyperion', who: '@old-contractor', action: 'removed', detail: 'Write access, added directly' },
  { id: 'f2', kind: 'team', repo: 'ls1intum/iris-docs', project: 'Iris', who: 'Team docs-reviewers', action: 'removed', detail: '9 members, Read access' },
  { id: 'f3', kind: 'invitation', repo: 'ls1intum/hyperion-client', project: 'Hyperion', who: '@guest-reviewer', action: 'removed', detail: 'Pending invitation to the repository' },
  { id: 'f4', kind: 'outside', repo: 'ls1intum/iris-client', project: 'Iris', who: '@external-dev', action: 'proposed', detail: 'Outside collaborator, Write access. Found at 09:20 through a GitHub notice.' },
  { id: 'f5', kind: 'drift', repo: 'ls1intum/atlas-developers', project: 'Atlas', who: '@ex-student-2025', action: 'removed', detail: 'In the team without a membership' },
  { id: 'f6', kind: 'base', repo: 'All mapped repositories', project: 'All projects', who: 'All 214 org members', action: 'report', detail: 'The base permission is Read. Only an org owner can set it to No permission.' },
  { id: 'f7', kind: 'owner', repo: 'All repositories', project: 'All projects', who: '@sophie-krause, @pschmitt', action: 'report', detail: 'The 2 owners are the organization admins. Owners always have full access on GitHub; Lanyard reports them and never changes them.' },
  { id: 'f8', kind: 'team', repo: 'ls1intum/Iris', project: 'Iris', who: 'Team legacy-dev', action: 'exempt', detail: 'Legacy exemption until 31 January 2027' },
  { id: 'f9', kind: 'drift', repo: 'ls1intum/atlas-ci-bots', project: 'Atlas', who: '@atlas-ci-bot', action: 'off', detail: 'In the team without a membership. Ignored: the check is off for this team and its members.' },
];

export interface CheckResource {
  id: string;
  project: string;
  kind: string;
  team: string;
  role: string;
  repos: number;
  on: boolean;
}
export const CHECK_RESOURCES: CheckResource[] = [
  { id: 'r1', project: 'Hyperion', kind: 'GitHub team', team: 'ls1intum/hyperion-developers', role: 'Write', repos: 4, on: true },
  { id: 'r2', project: 'Hyperion', kind: 'GitHub team', team: 'ls1intum/hyperion-maintainers', role: 'Maintain', repos: 4, on: true },
  { id: 'r3', project: 'Iris', kind: 'GitHub team', team: 'ls1intum/iris-developers', role: 'Write', repos: 6, on: true },
  { id: 'r4', project: 'Iris', kind: 'GitHub team', team: 'ls1intum/iris-maintainers', role: 'Maintain', repos: 6, on: true },
  { id: 'r5', project: 'Atlas', kind: 'GitHub team', team: 'ls1intum/atlas-developers', role: 'Write', repos: 3, on: true },
  { id: 'r6', project: 'Atlas', kind: 'GitHub team', team: 'ls1intum/atlas-maintainers', role: 'Maintain', repos: 3, on: true },
  { id: 'r7', project: 'Atlas', kind: 'GitHub team', team: 'ls1intum/atlas-ci-bots', role: 'Write', repos: 3, on: false },
];

export interface Exemption { id: string; subject: string; type: 'Team' | 'Person'; scope: string; end: Date; by: string; added: Date; reason: string }
export const EXEMPTIONS: Exemption[] = [
  { id: 'e1', subject: 'legacy-dev', type: 'Team', scope: 'ls1intum/Iris', end: day(2027, 1, 31), by: 'Sophie Krause', added: day(2026, 10, 2), reason: 'Developers from before Lanyard, they request access step by step' },
  { id: 'e2', subject: 'old-iris-devs', type: 'Team', scope: 'ls1intum/iris-client', end: day(2026, 11, 9), by: 'Sophie Krause', added: day(2026, 10, 2), reason: 'Finishing a release' },
  { id: 'e3', subject: '@thesis-student-2024', type: 'Person', scope: 'ls1intum/atlas-docs', end: day(2026, 12, 15), by: 'Sophie Krause', added: day(2026, 10, 5), reason: 'Thesis hand-in in December' },
];

export interface CleanupPerson { id: string; name: string; tum: string; gh: string; ended: Date; project: string }
export const CLEANUP: CleanupPerson[] = [
  { id: 'c1', name: 'Jakob Neumann', tum: 'ge71bcd', gh: '@jneumann', ended: day(2026, 10, 18), project: 'Atlas' },
  { id: 'c2', name: 'Clara Richter', tum: 'go88efg', gh: '@clara-richter', ended: day(2026, 10, 15), project: 'Iris' },
  { id: 'c3', name: 'Simon Fuchs', tum: 'ga64hij', gh: '@sfuchs', ended: day(2026, 10, 12), project: 'Hyperion' },
];

/** The org's choice in the mockup (ORG-8). Automatic removal is the default. */
export const CLEANUP_MODE: 'automatic' | 'manual' = 'manual';

export const LAST_RUN = { when: '21 October 2026, 03:00', next: '22 October 2026, 03:00', found: 8, removed: 4, reported: 2, exempt: 1, skipped: 1 };

/* ---------------- audit log ---------------- */

export type AuditType = 'request' | 'membership' | 'check' | 'config' | 'appointment';
export const AUDIT_TYPE_LABEL: Record<AuditType, string> = {
  request: 'Requests', membership: 'Memberships', check: 'Access checks', config: 'Configuration changes', appointment: 'Appointments',
};
export interface AuditEntry {
  id: string;
  at: string;
  actor: string;
  /** Lanyard itself (daily check, expiry job) or a person. */
  system?: boolean;
  type: AuditType;
  action: string;
  org: string;
  project?: string;
  subject?: string;
  detail?: string;
  /** Old and new values of a configuration change (MEM-5). */
  changes?: Array<{ field: string; from: string; to: string }>;
}

let n = 0;
const e = (at: string, actor: string, type: AuditType, action: string, o: Partial<AuditEntry> = {}): AuditEntry =>
  ({ id: `a${++n}`, at, actor, system: actor === 'Lanyard', type, action, org: ORG, ...o });

export const AUDIT: AuditEntry[] = [
  e('2026-10-21T09:12', 'Mia Hartmann', 'request', 'Requested access', { project: 'Atlas', subject: 'Mia Hartmann', detail: 'Duration 6 months' }),
  e('2026-10-21T08:55', 'Jonas Weber', 'request', 'Approved a request', { project: 'Hyperion', subject: 'Noah Keller', detail: 'Until 21 April 2027, picture confirmed' }),
  e('2026-10-21T03:00', 'Lanyard', 'check', 'Removed unmanaged access', { project: 'Hyperion', subject: '@old-contractor', detail: 'Direct collaborator on ls1intum/hyperion-server' }),
  e('2026-10-21T03:00', 'Lanyard', 'check', 'Removed unmanaged access', { project: 'Iris', subject: 'Team docs-reviewers', detail: 'Team access to ls1intum/iris-docs' }),
  e('2026-10-21T03:00', 'Lanyard', 'check', 'Cancelled an unmanaged invitation', { project: 'Hyperion', subject: '@guest-reviewer', detail: 'Repository invitation to ls1intum/hyperion-client' }),
  e('2026-10-21T03:00', 'Lanyard', 'check', 'Removed unmanaged access', { project: 'Atlas', subject: '@ex-student-2025', detail: 'Member of atlas-developers without a membership' }),
  e('2026-10-21T03:00', 'Lanyard', 'check', 'Ran the access check', { detail: '8 findings: 4 removed, 2 only reported, 1 exempt, 1 skipped' }),
  e('2026-10-20T16:20', 'Sophie Krause', 'appointment', 'Appointed a maintainer', { project: 'Hyperion', subject: 'Mara Klein', changes: [{ field: 'Maintainers of Hyperion', from: 'Jonas Weber', to: 'Jonas Weber, Mara Klein (until 20 November 2026)' }] }),
  e('2026-10-20T11:34', 'Lanyard', 'membership', 'Ended a membership', { project: 'Atlas', subject: 'Jakob Neumann', detail: 'End date 18 October 2026 passed. Removed from atlas-developers.' }),
  e('2026-10-19T14:44', 'Jonas Weber', 'request', 'Rejected a request', { project: 'Hyperion', subject: 'Jan Pfeiffer', detail: 'Comment: Your GitHub picture does not show your face.' }),
  e('2026-10-19T11:20', 'Jonas Weber', 'membership', 'Granted access directly', { project: 'Hyperion', subject: 'Lukas Brandt', detail: 'Until 19 April 2027. Starts when Lukas Brandt accepts the code of conduct at the next sign-in' }),
  e('2026-10-19T10:05', 'Tim Albrecht', 'membership', 'Granted access directly', { project: 'Iris', subject: 'Amelie Vogt', detail: 'Until 19 January 2027' }),
  e('2026-10-16T15:12', 'Sophie Krause', 'config', 'Added a legacy exemption', { subject: 'Team legacy-dev', changes: [{ field: 'Exemption legacy-dev', from: 'None', to: 'Until 31 January 2027' }] }),
  e('2026-10-15T09:48', 'Sophie Krause', 'config', 'Changed the cleanup mode', { changes: [{ field: 'Cleanup mode', from: 'Automatic removal', to: 'Manual cleanup list' }] }),
  e('2026-10-15T09:40', 'Lanyard', 'membership', 'Ended a membership', { project: 'Iris', subject: 'Clara Richter', detail: 'End date 15 October 2026 passed. Removed from iris-developers.' }),
  e('2026-10-14T17:02', 'Sophie Krause', 'config', 'Switched the check off for a resource', { project: 'Atlas', subject: 'ls1intum/atlas-ci-bots', changes: [{ field: 'Access check for atlas-ci-bots', from: 'On', to: 'Off' }] }),
  e('2026-10-14T16:30', 'Lena Fischer', 'config', 'Changed the repositories of a project', { project: 'Iris', changes: [{ field: 'Repositories of Iris', from: '5 repositories', to: '6 repositories (added ls1intum/iris-eval)' }] }),
  e('2026-10-13T13:10', 'Jonas Weber', 'membership', 'Approved an extension', { project: 'Hyperion', subject: 'Lea Schneider', detail: 'End date moved to 14 January 2027' }),
  e('2026-10-12T12:00', 'Lanyard', 'membership', 'Ended a membership', { project: 'Hyperion', subject: 'Simon Fuchs', detail: 'End date 12 October 2026 passed. Removed from hyperion-developers.' }),
  e('2026-10-07T08:20', 'Emma Wolf', 'request', 'Withdrew a request', { project: 'Iris', subject: 'Emma Wolf' }),
  e('2026-10-05T11:11', 'Sophie Krause', 'config', 'Added a legacy exemption', { subject: '@thesis-student-2024', changes: [{ field: 'Exemption @thesis-student-2024', from: 'None', to: 'Until 15 December 2026' }] }),
  e('2026-10-05T09:00', 'Sophie Krause', 'config', 'Switched enforcement on', { changes: [{ field: 'Access check mode', from: 'Dry run', to: 'Enforcing' }] }),
  e('2026-10-01T10:00', 'Lena Fischer', 'config', 'Created a project', { project: 'Atlas', changes: [{ field: 'Project Atlas', from: 'None', to: '3 repositories, maintainers Nora Vogel and Paul Schmitt' }] }),
  e('2026-09-28T03:00', 'Lanyard', 'check', 'Ran the access check (dry run)', { detail: '11 findings, nothing was changed' }),
  e('2026-09-14T03:00', 'Lanyard', 'check', 'Read the owners of the organization', { subject: 'Paul Schmitt', changes: [{ field: 'Org admins of ls1intum (owners on GitHub)', from: 'Sophie Krause', to: 'Sophie Krause, Paul Schmitt' }] }),
];

/** Extra entries a platform admin sees: other orgs and platform actions. */
export const AUDIT_PLATFORM_EXTRA: AuditEntry[] = [
  e('2026-10-21T09:40', 'Anna Lehmann', 'request', 'Approved a request', { org: 'aet-web', project: 'Helios', subject: 'Leon Maier', detail: 'Until 21 February 2027' }),
  e('2026-10-21T03:00', 'Lanyard', 'check', 'Ran the access check (dry run)', { org: 'aet-web', detail: '2 findings, nothing was changed' }),
  e('2026-10-20T15:30', 'Felix Braun', 'request', 'Rejected a request', { org: 'aet-web', project: 'Hephaestus', subject: 'Eva Lang', detail: 'Reason: the person is not part of the team' }),
  e('2026-09-01T10:20', 'Lena Fischer', 'config', 'Linked an organization', { org: 'aet-web', changes: [{ field: 'Organization aet-web', from: 'Not linked', to: 'Linked, GitHub App installation verified' }] }),
  e('2026-09-01T10:21', 'Lanyard', 'check', 'Read the owners of the organization', { org: 'aet-web', changes: [{ field: 'Org admins of aet-web (owners on GitHub)', from: 'None', to: 'Sophie Krause, Anna Lehmann, @aet-web-ops (no Lanyard account)' }] }),
  e('2026-10-12T09:05', 'Lena Fischer', 'membership', 'Offboarded a person', { org: 'aet-web', subject: 'Max Brandt', detail: 'All access revoked at once' }),
];

export const AUDIT_ORGS = [ORG, 'aet-web'];
export const AUDIT_PROJECTS = ['Hyperion', 'Iris', 'Atlas'];
export const RETENTION_MONTHS = 12;
