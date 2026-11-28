/** Shared constants and sample people for every mockup. The mockup date is fixed so the screens are repeatable. */
export const VERSION = '0.1.0';
export const SHA = 'a1b2c3d';
export const ISSUES = 'https://github.com/ls1intum/ui-ux-guidelines/issues'; // placeholder target for "report a bug"
export const TODAY = '21 October 2026';
export const TODAY_ISO = '2026-10-21';

export type Role = 'guest' | 'student' | 'maintainer' | 'orgadmin' | 'platform';

export interface Person { name: string; initials: string; label: string; tumId: string }
export const PEOPLE: Record<Exclude<Role, 'guest'>, Person> = {
  student: { name: 'Mia Hartmann', initials: 'MH', label: 'Developer', tumId: 'ga47xyz' },
  maintainer: { name: 'Jonas Weber', initials: 'JW', label: 'Project maintainer of Hyperion', tumId: 'go12abc' },
  orgadmin: { name: 'Sophie Krause', initials: 'SK', label: 'Organization admin of ls1intum (owner on GitHub)', tumId: 'ge98def' },
  platform: { name: 'Lena Fischer', initials: 'LF', label: 'Platform admin', tumId: 'ga11qrs' },
};
/** Where "Manage" leads for each role. */
export const MANAGE_HREF: Partial<Record<Role, string>> = { maintainer: 'review.html', orgadmin: 'org.html', platform: 'platform-orgs.html' };
