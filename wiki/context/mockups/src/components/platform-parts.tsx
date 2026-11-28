import { Tag } from '@tumaet/ui-react';
import { Icon } from '../icons';
import { daysBetween, endsIn, fmt, TODAY } from './dates';
import { ENDING_SOON_DAYS, type PlatformOrg } from './platform-data';

export const initials = (name: string) => name.split(' ').map((p) => p[0]).join('').slice(0, 2);

/** A person with a round monogram, the name and a second line. */
export function PlatformPerson({ name, sub, mark }: { name: string; sub?: string; mark?: string }) {
  return (
    <span className="platform-person">
      <span className="platform-person__mark" aria-hidden="true">{mark ?? initials(name)}</span>
      <span className="platform-person__text">
        <span className="platform-person__name">{name}</span>
        {sub && <span className="platform-person__sub">{sub}</span>}
      </span>
    </span>
  );
}

/** Status of the org entry; always an icon and a word. */
export function OrgStatusTag({ org }: { org: PlatformOrg }) {
  return org.status === 'active'
    ? <Tag severity="success"><Icon name="circle-check" size="sm" /> Active</Tag>
    : <Tag severity="warn"><Icon name="hourglass" size="sm" /> Inactive</Tag>;
}

export function EnforcementTag({ org }: { org: PlatformOrg }) {
  if (org.enforcement === 'enforcing') return <Tag severity="info"><Icon name="shield-check" size="sm" /> Enforcing</Tag>;
  if (org.enforcement === 'dry-run') return <Tag severity="secondary"><Icon name="eye" size="sm" /> Dry run</Tag>;
  return <Tag severity="secondary"><Icon name="lock" size="sm" /> No checks</Tag>;
}

export function AppStateTag({ org }: { org: PlatformOrg }) {
  return org.app === 'ok'
    ? <Tag severity="success"><Icon name="brand-github" size="sm" /> Installed</Tag>
    : <Tag severity="danger"><Icon name="circle-x" size="sm" /> Not installed</Tag>;
}

/** State of an appointment; the time left is spelled out and "ends soon" is highlighted (MEM-4). */
export function EndTag({ end }: { end: Date }) {
  const left = daysBetween(TODAY, end);
  if (left < 0) return <Tag severity="danger"><Icon name="circle-x" size="sm" /> Ended</Tag>;
  if (left <= ENDING_SOON_DAYS) return <Tag severity="warn"><Icon name="clock" size="sm" /> Ends soon, {endsIn(end).replace('ends ', '')}</Tag>;
  return <Tag severity="success"><Icon name="circle-check" size="sm" /> Active</Tag>;
}

export const EndDate = ({ end }: { end: Date }) => <span className="nowrap">{fmt(end)}</span>;
