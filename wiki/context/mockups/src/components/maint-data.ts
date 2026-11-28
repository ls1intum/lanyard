/** Sample data and date helpers shared by the maintainer pages (review, members, project settings). Today is 21 October 2026. */
export const TODAY = new Date(2026, 9, 21);
const MONTHS = ['January', 'February', 'March', 'April', 'May', 'June', 'July', 'August', 'September', 'October', 'November', 'December'];

export const d = (y: number, m: number, day: number) => new Date(y, m - 1, day);
export const fmtDate = (x: Date) => `${x.getDate()} ${MONTHS[x.getMonth()]} ${x.getFullYear()}`;
export const addMonths = (x: Date, n: number) => {
  const r = new Date(x.getFullYear(), x.getMonth() + n, 1);
  r.setDate(Math.min(x.getDate(), new Date(r.getFullYear(), r.getMonth() + 1, 0).getDate()));
  return r;
};
export const daysBetween = (from: Date, to: Date) => Math.round((to.getTime() - from.getTime()) / 86400000);
/** Latest end date anyone can approve for a request made on that day (REQ-2, MEM-3: 12 months). Nobody can approve a later date. */
export const maxFrom = (day: Date) => addMonths(day, 12);
export const plural = (n: number, one: string, many: string) => `${n} ${n === 1 ? one : many}`;

export const PROJECT = 'Hyperion';
export const ORG = 'ls1intum';
/** The signed-in maintainer. */
export const ME = 'go12abc';

export interface Member {
  id: string;
  name: string;
  tum: string;
  gh: string;
  /**
   * invited: GitHub invitation sent, no end yet. awaiting: granted directly (REQ-9), the access starts after the person
   * accepts the code of conduct at the next sign-in (COC-1). Otherwise the end date decides between active, ending soon and ended.
   */
  kind: 'member' | 'invited' | 'awaiting';
  end?: Date;
  note?: string;
}
export const MEMBERS: Member[] = [
  { id: 'mia', name: 'Mia Hartmann', tum: 'ga47xyz', gh: 'mia-hartmann', kind: 'member', end: d(2027, 4, 21) },
  { id: 'tobias', name: 'Tobias Bauer', tum: 'ge33kmn', gh: 'tobiasb', kind: 'member', end: d(2026, 11, 2), note: 'Extension request waiting in Requests' },
  { id: 'lea', name: 'Lea Schneider', tum: 'go56pqr', gh: 'lea-schneider', kind: 'member', end: d(2027, 1, 14) },
  { id: 'noah', name: 'Noah Keller', tum: 'ga90vwx', gh: 'noahk', kind: 'invited' },
  { id: 'emma', name: 'Emma Wolf', tum: 'ge17yza', gh: 'emma-wolf', kind: 'member', end: d(2027, 3, 30) },
  { id: 'lukas', name: 'Lukas Brandt', tum: 'go29efg', gh: 'lukas-brandt', kind: 'awaiting', end: d(2027, 4, 19), note: 'Starts when Lukas accepts the code of conduct' },
  { id: 'anika', name: 'Anika Roth', tum: 'ge71bcd', gh: 'anika-roth', kind: 'member', end: d(2026, 10, 12), note: 'Extension request still open in Requests' },
];

export type MemberStatus = 'active' | 'soon' | 'invited' | 'awaiting' | 'ended';
export const SOON_DAYS = 14;
export function memberStatus(m: Member): MemberStatus {
  if (m.kind === 'awaiting') return 'awaiting';
  if (m.kind === 'invited' || !m.end) return 'invited';
  const left = daysBetween(TODAY, m.end);
  if (left < 0) return 'ended';
  return left <= SOON_DAYS ? 'soon' : 'active';
}

/** A maintainer appointment of the project, or an org admin of its org (an owner on GitHub, without an end date). */
export interface Appointment {
  id: string;
  name: string;
  tum: string;
  role: 'maintainer' | 'orgadmin';
  /** Only maintainers have an end date. Org admins are owners of the GitHub org and change on GitHub (ORG-4). */
  end?: Date;
  /** Appointed by TUM ID before the first sign in. */
  pending?: boolean;
}
export const APPOINTMENTS: Appointment[] = [
  { id: 'jonas', name: 'Jonas Weber', tum: 'go12abc', role: 'maintainer', end: d(2027, 7, 14) },
  { id: 'mara', name: 'Mara Klein', tum: 'ge45ghi', role: 'maintainer', end: d(2026, 11, 20) },
  { id: 'sophie', name: 'Sophie Krause', tum: 'ge98def', role: 'orgadmin' },
  { id: 'paul', name: 'Paul Schmitt', tum: 'ga22jkl', role: 'orgadmin' },
];
export const APPOINT_SOON_DAYS = 30;

/** Users Lanyard knows who had access before, in any project, and can be granted access directly (REQ-9). Lukas Brandt already has a grant (MEMBERS). */
export const KNOWN_USERS = [
  { value: 'ge71bcd', name: 'Anika Roth', gh: 'anika-roth', label: 'Anika Roth (ge71bcd, @anika-roth), had access to Hyperion until 12 October 2026' },
  { value: 'ge58hij', name: 'Sofia Neumann', gh: 'sofia-neumann', label: 'Sofia Neumann (ge58hij, @sofia-neumann), had access to Helios until 30 June 2026' },
];

export interface RequestItem {
  id: string;
  name: string;
  initials: string;
  tum: string;
  gh: string;
  slack?: boolean;
  kind: 'new' | 'extension' | 'late';
  sent: Date;
  /** Text for the requested period. */
  period: string;
  /** End date the request would give if approved on 21 October 2026. */
  end: Date;
  currentEnd?: Date;
  justification: string;
  /** Memberships of this person in other projects (OVW-4): project, status and dates only. */
  others: { project: string; status: string; dates: string }[];
  /** The person was offboarded earlier and signed in again (D5): the request carries the date as a flag. */
  offboarded?: Date;
}
export const REQUESTS: RequestItem[] = [
  {
    id: 'jan', name: 'Jan Hoffmann', initials: 'JH', tum: 'ge62rst', gh: 'jan-hoffmann', slack: true, kind: 'new', sent: d(2026, 10, 20),
    period: 'Until 31 March 2027 (custom end date, about 5 months)', end: d(2027, 3, 31),
    justification: 'I write my master thesis on generating programming exercises with Hyperion and need to push to the exercise generator repositories until the end of March.',
    others: [{ project: 'Artemis', status: 'Ended', dates: '3 March 2026 to 30 June 2026' }],
  },
  {
    id: 'samuel', name: 'Samuel Richter', initials: 'SR', tum: 'ge45hij', gh: 'samuel-richter', kind: 'new', sent: d(2026, 10, 20),
    period: '4 months', end: d(2027, 2, 21), offboarded: d(2026, 3, 3),
    justification: 'I am back as a student assistant this winter term and test the generated exercises for the programming course.',
    others: [{ project: 'Iris', status: 'Ended', dates: '1 October 2025 to 3 March 2026' }],
  },
  {
    id: 'tobias', name: 'Tobias Bauer', initials: 'TB', tum: 'ge33kmn', gh: 'tobiasb', kind: 'extension', sent: d(2026, 10, 19),
    period: '6 more months, until 2 May 2027', end: d(2027, 5, 2), currentEnd: d(2026, 11, 2),
    justification: 'My thesis defence is in April. I still have to merge the evaluation pipeline and fix review comments.',
    others: [],
  },
  {
    id: 'anika', name: 'Anika Roth', initials: 'AR', tum: 'ge71bcd', gh: 'anika-roth', slack: true, kind: 'late', sent: d(2026, 10, 9),
    period: '3 months', end: d(2027, 1, 21), currentEnd: d(2026, 10, 12),
    justification: 'I asked for an extension before my access ended, because the semester project continues until January.',
    others: [{ project: 'Helios', status: 'Active', dates: 'until 15 January 2027' }],
  },
];

/** The signed-in org admin, for the mockup switch on the members page. */
export const ORG_ADMIN = { name: 'Sophie Krause', tum: 'ge98def' };
