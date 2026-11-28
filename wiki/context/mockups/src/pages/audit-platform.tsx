import type { PageMeta } from '../pages';
import { OrgAuditPage } from '../components/org-audit';

export const meta: PageMeta = {
  title: 'Audit log',
  role: 'platform',
  current: 'manage',
  side: 'platform',
  sideActive: 'audit',
  description: 'Audit log of all organizations for platform admins.',
};

export default function AuditPlatformPage() {
  return <OrgAuditPage scope="platform" />;
}
