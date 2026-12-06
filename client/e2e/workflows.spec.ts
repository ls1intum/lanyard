import AxeBuilder from '@axe-core/playwright';
import { expect, test } from '@playwright/test';
import type { Page, Route } from '@playwright/test';

const projectId = '11111111-1111-4111-8111-111111111111';
const orgId = '22222222-2222-4222-8222-222222222222';
const requestId = '33333333-3333-4333-8333-333333333333';
const timestamp = '2026-11-28T12:00:00Z';
const sha256 = 'a'.repeat(64);
const github = {
  id: '19',
  login: 'student',
  avatarUrl: 'https://avatars.githubusercontent.com/u/19',
  linkedAt: timestamp,
};
const manager = {
  projectId,
  projectName: 'Hyperion',
  startsAt: timestamp,
  endsAt: '2027-05-01T22:00:00Z',
  status: 'ACTIVE',
};
const project = {
  id: projectId,
  name: 'Hyperion',
  description: 'AI-supported creation of exercises',
  organizationId: orgId,
  organizationLogin: 'sandbox',
  maintainerNames: ['Maintainer Tester'],
  openForRequests: { open: true },
  acceptsRequests: true,
  setupState: 'READY',
};
const organization = {
  id: orgId,
  state: 'READY',
  login: 'sandbox',
  projectCount: 1,
  githubOrgId: 1000,
  installation: {
    installUrl: 'https://github.com/apps/lanyard-test/installations/new',
    lastCheckAt: timestamp,
    tutorial: ['Sign in as a GitHub organization owner.', 'Select all repositories.'],
  },
};
const own = {
  id: requestId,
  projectId,
  projectName: 'Hyperion',
  requestedAt: timestamp,
  period: '12 months from the day you join the team on GitHub',
};
const reviewer = {
  userId: 'student',
  githubId: '19',
  githubLogin: 'student',
  name: 'Student Tester',
  tumId: 'student',
  avatarUrl: github.avatarUrl,
  profileUrl: 'https://github.com/student',
};

type Role = 'guest' | 'student' | 'maintainer' | 'admin' | 'setup';

function fixtures(role: Role) {
  let requested = false;
  let current = 'PENDING';
  return async (route: Route) => {
    const url = new URL(route.request().url());
    const path = url.pathname;
    const method = route.request().method();
    const send = (json: unknown, status = 200) => route.fulfill({ json, status });
    if (path === '/api/me' && role === 'guest') return send({ code: 'not_signed_in' }, 401);
    if (path === '/api/me')
      return send({
        id: role,
        tumId: role,
        name: `${role} Tester`,
        github,
        pictureConfirmedAt: role === 'setup' ? undefined : timestamp,
        openSteps: role === 'setup' ? ['CONFIRM_PICTURE'] : [],
        roles: {
          platformAdmin: role === 'admin',
          maintainerOf: role === 'maintainer' ? [manager] : [],
          orgAdminOf: [],
        },
      });
    if (path === '/api/projects') return send([project]);
    if (path === `/api/projects/${projectId}`) return send(project);
    if (path === '/api/organizations') return send([organization]);
    if (path === `/api/organizations/${orgId}`) return send(organization);
    if (path === `/api/organizations/${orgId}/projects` && method === 'GET') return send([project]);
    if (path === `/api/organizations/${orgId}/repositories`)
      return send([{ githubRepoId: 41, fullName: 'sandbox/demo', mappedIn: [] }]);
    if (path === `/api/projects/${projectId}/maintainers`)
      return send([
        {
          userId: 'maintainer',
          tumId: 'maintainer',
          name: 'Maintainer Tester',
          status: 'ACTIVE',
          endsAt: '2027-05-01',
        },
      ]);
    if (path === `/api/projects/${projectId}/resources`)
      return send({
        setupState: 'READY',
        teams: [],
        repositories: [{ githubRepoId: 41, fullName: 'sandbox/demo', rolesSet: true }],
      });
    if (path === '/api/conduct')
      return send({
        conduct: {
          html: '<p>Treat others with respect.</p>',
          sha256,
          fetchedAt: timestamp,
          sourceUrl: 'https://aet.cit.tum.de',
        },
        guidelines: null,
      });
    if (path === '/api/access-periods')
      return send({ presets: [], maxDuration: 'P12M', countsFrom: 'JOINING_THE_TEAM' });
    if (path === '/api/me/memberships')
      return send(
        role === 'student'
          ? [
              {
                id: 'member',
                projectId,
                projectName: 'Hyperion',
                role: 'DEVELOPER',
                status: 'PROVISIONING',
                github: {
                  orgLogin: 'sandbox',
                  state: 'INVITATION_SENT',
                  teamSlug: 'hyperion-developers',
                  invitationUrl: 'https://github.com/orgs/sandbox/invitation',
                },
              },
            ]
          : [],
      );
    if (path === '/api/me/requests') return send(requested ? [{ ...own, status: current }] : []);
    if (path === `/api/requests/${requestId}`) return send({ ...own, status: current });
    if (path === `/api/projects/${projectId}/requests` && method === 'POST') {
      expect(route.request().postDataJSON()).toEqual({ conductSha256: sha256 });
      requested = true;
      return send({ ...own, status: current }, 201);
    }
    if (path === `/api/projects/${projectId}/requests`) {
      const items =
        (url.searchParams.get('status') ?? 'PENDING') === current
          ? [
              {
                ...own,
                status: current,
                requester: reviewer,
                conductAcceptedAt: timestamp,
              },
            ]
          : [];
      return send({ items, total: items.length });
    }
    if (path === `/api/requests/${requestId}/approve`) {
      expect(route.request().postDataJSON()).toEqual({ pictureConfirmed: true });
      current = 'APPROVED';
      return send({ ...own, status: current, requester: reviewer, conductAcceptedAt: timestamp });
    }
    if (path === `/api/requests/${requestId}/reject`) {
      expect(route.request().postDataJSON()).toEqual({
        comment: 'Please use a clear profile picture.',
      });
      current = 'REJECTED';
      return send({ ...own, status: current, requester: reviewer, conductAcceptedAt: timestamp });
    }
    return send({ code: 'not_found' }, 404);
  };
}

async function accessible(page: Page) {
  const result = await new AxeBuilder({ page })
    .withTags(['wcag2a', 'wcag2aa', 'wcag21a', 'wcag21aa'])
    .analyze();
  expect(
    result.violations.map(({ id, nodes }) => ({ id, targets: nodes.map((node) => node.target) })),
  ).toEqual([]);
  expect(await page.locator('h1').count()).toBe(1);
  expect(await page.evaluate(() => document.documentElement.scrollWidth)).toBeLessThanOrEqual(
    page.viewportSize()?.width ?? 1280,
  );
}

const profiles = [
  { name: 'light', theme: 'light', width: 1200 },
  { name: 'dark', theme: 'dark', width: 1200 },
  { name: 'phone', theme: 'light', width: 390 },
] as const;

for (const profile of profiles) {
  test.describe(profile.name, () => {
    test.beforeEach(async ({ page }) => {
      await page.emulateMedia({ colorScheme: profile.theme });
      await page.setViewportSize({ width: profile.width, height: 850 });
    });

    test(`guest navigation and accessibility in ${profile.name}`, async ({ page }) => {
      await page.route((url) => url.pathname.startsWith('/api/'), fixtures('guest'));
      await page.goto('/');
      await expect(page.getByRole('heading', { level: 1 })).toContainText(
        'Get time-limited access',
      );
      await accessible(page);
      await page.getByRole('link', { name: 'Browse projects', exact: true }).click();
      await expect(page.getByRole('heading', { name: 'Hyperion' })).toBeVisible();
      await accessible(page);
      await page.getByRole('searchbox').fill('nothing');
      await expect(page.getByText('No projects match your search')).toBeVisible();
      const footer = page.getByRole('navigation', { name: 'Footer' });
      for (const name of ['Legal notice', 'Privacy policy']) {
        await footer.getByRole('link', { name }).click();
        await expect(page.getByRole('heading', { level: 1 })).toHaveText(name);
        await accessible(page);
      }
    });

    test('student accepts conduct, submits a request and can open the GitHub invitation', async ({
      page,
    }) => {
      await page.route((url) => url.pathname.startsWith('/api/'), fixtures('student'));
      await page.goto(`/projects/${projectId}/request`);
      await expect(page.getByRole('heading', { name: 'Request access to Hyperion' })).toBeVisible();
      await accessible(page);
      const send = page.getByRole('button', { name: 'Send request' });
      await expect(send).toBeDisabled();
      await page.getByRole('checkbox', { name: /read and agree/i }).check();
      await send.click();
      await expect(page.getByText('A project maintainer will review your request.')).toBeVisible();
      await accessible(page);
      await page.getByRole('link', { name: 'Back to your access' }).click();
      await expect(page.getByRole('link', { name: 'Open GitHub invitation' })).toHaveAttribute(
        'href',
        'https://github.com/orgs/sandbox/invitation',
      );
      await accessible(page);
    });

    test('maintainer must confirm the picture before approval', async ({ page }) => {
      await page.route((url) => url.pathname.startsWith('/api/'), fixtures('maintainer'));
      await page.goto(`/manage/projects/${projectId}/review`);
      const approve = page.getByRole('button', { name: 'Approve', exact: true });
      await expect(approve).toBeDisabled();
      await accessible(page);
      await page.getByRole('checkbox', { name: /shows the requester’s face/ }).check();
      await approve.click();
      await expect(page.getByText('Request approved. Lanyard queued GitHub access.')).toBeVisible();
    });

    test('rejection dialog requires a comment', async ({ page }) => {
      await page.route((url) => url.pathname.startsWith('/api/'), fixtures('maintainer'));
      await page.goto(`/manage/projects/${projectId}/review`);
      await page.getByRole('button', { name: 'Reject', exact: true }).click();
      const dialog = page.getByRole('dialog');
      await expect(dialog).toBeVisible();
      await accessible(page);
      await expect(dialog.getByRole('button', { name: 'Reject request' })).toBeDisabled();
      await dialog
        .getByRole('textbox', { name: 'Comment' })
        .fill('Please use a clear profile picture.');
      await dialog.getByRole('button', { name: 'Reject request' }).click();
      await expect(
        page.getByText('Request rejected. The requester can read your comment.'),
      ).toBeVisible();
    });

    test('platform administration and account setup screens pass axe', async ({ page }) => {
      await page.route((url) => url.pathname.startsWith('/api/'), fixtures('admin'));
      const screens = [
        ['/manage/platform/orgs', 'Organizations'],
        ['/manage/platform/orgs/new', 'Add organization'],
        [`/manage/platform/orgs/${orgId}`, 'sandbox'],
        [`/manage/platform/orgs/${orgId}/projects/new`, 'New project'],
        [`/manage/projects/${projectId}/settings`, 'Hyperion settings'],
        [`/manage/projects/${projectId}/maintainers`, 'Hyperion maintainers'],
        ['/installed', 'Installation received'],
      ];
      for (const [path, title] of screens) {
        await page.goto(path ?? '/');
        await expect(page.getByRole('heading', { level: 1 })).toHaveText(title ?? '');
        await accessible(page);
      }
      await page.unrouteAll();
      await page.route((url) => url.pathname.startsWith('/api/'), fixtures('setup'));
      await page.goto('/setup');
      await expect(page.getByRole('heading', { name: 'Check your GitHub picture' })).toBeVisible();
      await accessible(page);
    });
  });
}
