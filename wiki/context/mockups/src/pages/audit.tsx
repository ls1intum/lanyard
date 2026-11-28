import type { PageMeta } from '../pages';
import { OrgAuditPage } from '../components/org-audit';

export const meta: PageMeta = {
  title: 'Audit log of ls1intum',
  role: 'orgadmin',
  current: 'manage',
  side: 'org',
  sideActive: 'audit',
  description: 'Audit log of the ls1intum organization with filters and old and new values of configuration changes.',
};

export default function AuditPage() {
  return <OrgAuditPage scope="org" />;
}
