import type { RouteObject } from 'react-router';
import { AppShell, RouteError } from './layout/AppShell';
import { Loading } from './features/common';

export const appRoutes: RouteObject[] = [
  {
    // Outside the app shell: this page must make no API calls before the session cookies are sent again.
    path: 'github/callback',
    HydrateFallback: Loading,
    lazy: async () => ({
      Component: (await import('./features/identity/GitHubCallbackPage')).default,
    }),
  },
  {
    Component: AppShell,
    ErrorBoundary: RouteError,
    HydrateFallback: Loading,
    children: [
      {
        index: true,
        lazy: async () => ({ Component: (await import('./features/landing/LandingPage')).default }),
      },
      {
        path: 'projects',
        lazy: async () => ({
          Component: (await import('./features/projects/ProjectsPage')).default,
        }),
      },
      {
        path: 'setup',
        lazy: async () => ({ Component: (await import('./features/identity/SetupPage')).default }),
      },
      {
        path: 'access',
        lazy: async () => ({
          Component: (await import('./features/requests/RequestPages')).AccessPage,
        }),
      },
      {
        path: 'projects/:id/request',
        lazy: async () => ({
          Component: (await import('./features/requests/RequestPages')).RequestPage,
        }),
      },
      {
        path: 'requests/:id',
        lazy: async () => ({
          Component: (await import('./features/requests/RequestPages')).RequestStatusPage,
        }),
      },
      {
        path: 'grants/:id',
        lazy: async () => ({
          Component: (await import('./features/requests/RequestPages')).GrantPage,
        }),
      },
      {
        path: 'settings/email',
        lazy: async () => ({
          Component: (await import('./features/identity/EmailSettingsPage')).EmailSettingsPage,
        }),
      },
      {
        path: 'manage/people',
        lazy: async () => ({
          Component: (await import('./features/manage/PeoplePage')).PeoplePage,
        }),
      },
      {
        path: 'manage/audit',
        lazy: async () => ({
          Component: (await import('./features/manage/AuditPage')).AuditPage,
        }),
      },
      {
        path: 'manage/github-changes',
        lazy: async () => ({
          Component: (await import('./features/manage/GitHubChangesPage')).GitHubChangesPage,
        }),
      },
      {
        path: 'manage',
        lazy: async () => ({
          Component: (await import('./features/manage/OrganizationPages')).OrganizationsPage,
        }),
      },
      {
        path: 'manage/platform/orgs',
        lazy: async () => ({
          Component: (await import('./features/manage/OrganizationPages')).OrganizationsPage,
        }),
      },
      {
        path: 'manage/platform/orgs/new',
        lazy: async () => ({
          Component: (await import('./features/manage/OrganizationPages')).AddOrganizationPage,
        }),
      },
      {
        path: 'manage/platform/orgs/:id',
        lazy: async () => ({
          Component: (await import('./features/manage/OrganizationPages')).OrganizationPage,
        }),
      },
      {
        path: 'manage/platform/orgs/:id/projects/new',
        lazy: async () => ({
          Component: (await import('./features/manage/OrganizationPages')).NewProjectPage,
        }),
      },
      {
        path: 'manage/projects/:id/settings',
        lazy: async () => ({
          Component: (await import('./features/manage/ProjectPages')).ProjectSettingsPage,
        }),
      },
      {
        path: 'manage/projects/:id/maintainers',
        lazy: async () => ({
          Component: (await import('./features/manage/ProjectPages')).MaintainersPage,
        }),
      },
      {
        path: 'manage/projects/:id/members',
        lazy: async () => ({
          Component: (await import('./features/members/MembersPages')).ProjectMembersPage,
        }),
      },
      {
        path: 'manage/orgs',
        lazy: async () => ({
          Component: (await import('./features/organizations/OrgAdminPages')).YourOrganizationsPage,
        }),
      },
      {
        path: 'manage/orgs/:id/members',
        lazy: async () => ({
          Component: (await import('./features/members/MembersPages')).OrganizationMembersPage,
        }),
      },
      {
        path: 'manage/orgs/:id/enforcement',
        lazy: async () => ({
          Component: (await import('./features/enforcement/EnforcementPage')).EnforcementPage,
        }),
      },
      {
        path: 'manage/members',
        lazy: async () => ({
          Component: (await import('./features/members/MembersPages')).AllMembersPage,
        }),
      },
      {
        path: 'manage/projects/:id/review',
        lazy: async () => ({
          Component: (await import('./features/manage/ReviewPage')).ReviewPage,
        }),
      },
      {
        path: 'installed',
        lazy: async () => ({
          Component: (await import('./features/landing/LandingPage')).InstalledPage,
        }),
      },
      {
        path: 'about',
        lazy: async () => ({
          Component: (await import('./features/landing/LandingPage')).AboutPage,
        }),
      },
      {
        path: 'legal-notice',
        lazy: async () => ({
          Component: (await import('./features/legal/LegalPages')).LegalNoticePage,
        }),
      },
      {
        path: 'privacy',
        lazy: async () => ({
          Component: (await import('./features/legal/LegalPages')).PrivacyPolicyPage,
        }),
      },
      {
        path: '*',
        lazy: async () => ({
          Component: (await import('./features/landing/LandingPage')).NotFoundPage,
        }),
      },
    ],
  },
];
