/** Sample data of the platform pages (organizations, their owners, users). Today is 21 October 2026 (see ./dates). */
import { day, MAX_END } from './dates';

/** An appointment counts as "ends soon" when it ends within this many days (renewal prompt, MEM-4). */
export const ENDING_SOON_DAYS = 30;
/** Latest end date of a maintainer appointment: the configured maximum, 12 months (PRJ-5). */
export const MAX_APPOINTMENT_END = MAX_END;

/**
 * An owner of the GitHub org. The owners are the org admins (ORG-4): Lanyard reads them from GitHub and matches them to
 * users by their linked GitHub account. They have no end date; owners change on GitHub, not in Lanyard.
 */
export interface Owner { gh: string; name?: string; tum?: string }

export interface PlatformOrg {
  login: string;
  /** inactive until the installation is verified (ORG-3). */
  status: 'active' | 'inactive';
  /** Every new org starts in dry run (PRJ-6); inactive orgs check nothing. */
  enforcement: 'enforcing' | 'dry-run' | 'none';
  app: 'ok' | 'not-installed';
  projects: number;
  members: number;
  checked: string;
  /** Read from GitHub at the last check; empty until the installation is verified. */
  owners: Owner[];
}

export const ORGS: PlatformOrg[] = [
  {
    login: 'ls1intum', status: 'active', enforcement: 'enforcing', app: 'ok', projects: 3, members: 183, checked: '21 October 2026, 03:00',
    owners: [
      { gh: 'sophie-krause', tum: 'ge98def', name: 'Sophie Krause' },
      { gh: 'pschmitt', tum: 'ga22jkl', name: 'Paul Schmitt' },
    ],
  },
  {
    login: 'aet-web', status: 'active', enforcement: 'dry-run', app: 'ok', projects: 3, members: 57, checked: '21 October 2026, 03:00',
    owners: [
      { gh: 'sophie-krause', tum: 'ge98def', name: 'Sophie Krause' },
      { gh: 'anna-lehmann', tum: 'ga60hij', name: 'Anna Lehmann' },
      { gh: 'aet-web-ops' },
    ],
  },
  { login: 'aet-research', status: 'inactive', enforcement: 'none', app: 'not-installed', projects: 0, members: 0, checked: '21 October 2026, 09:12', owners: [] },
];

export interface PlatformUser {
  id: string;
  name: string;
  tum: string;
  gh: string;
  /** Active memberships, with the project names. */
  active: string[];
  /** Pending requests, with the project names. */
  pending: string[];
  /** Roles held in Lanyard. */
  roles: string[];
  lastSignIn: Date;
  /** Orgs the person is a member of on GitHub only through memberships. */
  orgs: string[];
  /** Idle account purge (DD-28). */
  purge?: { on: Date; blockedUntil?: Date };
  self?: boolean;
}

export const USERS: PlatformUser[] = [
  { id: 'mia', name: 'Mia Hartmann', tum: 'ga47xyz', gh: 'mia-hartmann', active: ['Hyperion', 'Iris', 'Helios'], pending: ['Atlas'], roles: [], lastSignIn: day(2026, 10, 21), orgs: ['ls1intum', 'aet-web'] },
  { id: 'tobias', name: 'Tobias Bauer', tum: 'ge33kmn', gh: 'tobiasb', active: ['Hyperion'], pending: [], roles: [], lastSignIn: day(2026, 10, 19), orgs: ['ls1intum'] },
  { id: 'lea', name: 'Lea Schneider', tum: 'go56pqr', gh: 'lea-schneider', active: ['Hyperion'], pending: [], roles: [], lastSignIn: day(2026, 10, 16), orgs: ['ls1intum'] },
  { id: 'noah', name: 'Noah Keller', tum: 'ga90vwx', gh: 'noahk', active: [], pending: ['Hyperion (invitation sent)'], roles: [], lastSignIn: day(2026, 10, 20), orgs: [] },
  { id: 'emma', name: 'Emma Wolf', tum: 'ge17yza', gh: 'emma-wolf', active: ['Hyperion'], pending: [], roles: [], lastSignIn: day(2026, 10, 8), orgs: ['ls1intum'] },
  { id: 'jonas', name: 'Jonas Weber', tum: 'go12abc', gh: 'jonas-weber', active: [], pending: [], roles: ['Maintainer of Hyperion'], lastSignIn: day(2026, 10, 21), orgs: ['ls1intum'] },
  { id: 'sophie', name: 'Sophie Krause', tum: 'ge98def', gh: 'sophie-krause', active: [], pending: [], roles: ['Org admin of ls1intum and aet-web (owner on GitHub)'], lastSignIn: day(2026, 10, 20), orgs: ['ls1intum', 'aet-web'] },
  { id: 'lena', name: 'Lena Fischer', tum: 'ga11qrs', gh: 'lena-fischer', active: [], pending: [], roles: ['Platform admin'], lastSignIn: day(2026, 10, 21), orgs: [], self: true },
  { id: 'robert', name: 'Robert Maier', tum: 'ge12rma', gh: 'rmaier', active: [], pending: [], roles: [], lastSignIn: day(2024, 11, 12), orgs: [], purge: { on: day(2026, 11, 12) } },
  { id: 'clara', name: 'Clara Neumann', tum: 'go38cnm', gh: 'clara-neumann', active: [], pending: [], roles: [], lastSignIn: day(2024, 12, 3), orgs: [], purge: { on: day(2026, 12, 3) } },
  { id: 'david', name: 'David Lang', tum: 'ga83dlg', gh: 'dlang', active: [], pending: [], roles: [], lastSignIn: day(2024, 9, 20), orgs: [], purge: { on: day(2026, 9, 20), blockedUntil: day(2027, 2, 2) } },
];
