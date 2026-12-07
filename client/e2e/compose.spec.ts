import { createHmac } from 'node:crypto';
import { expect, test } from '@playwright/test';
import type { APIRequestContext, BrowserContext, Page } from '@playwright/test';

const stubUrl = 'http://localhost:8082';
const githubStudent = 200;
const githubMaintainer = 301;

async function signIn(page: Page, user: string) {
  await page.goto('/login?returnTo=%2Fsetup');
  await page.locator('#username').fill(user);
  await page.locator('#password').fill('lanyard-test');
  await page.locator('#kc-login').click();
  await expect(page.getByRole('heading', { name: 'Set up your account' })).toBeVisible();
}

async function finishSetup(page: Page) {
  if (await page.getByRole('heading', { name: 'Your account is ready' }).isVisible()) return;
  const link = page.getByRole('button', { name: 'Link GitHub account' });
  if (await link.isVisible()) {
    await page.getByRole('checkbox', { name: /link is permanent/ }).check();
    await link.click();
  }
  await expect(page.getByRole('heading', { name: 'Check your GitHub picture' })).toBeVisible();
  await page.getByRole('checkbox', { name: /picture shows my face/i }).check();
  await page.getByRole('button', { name: 'Confirm picture' }).click();
  await expect(page.getByRole('heading', { name: 'Your account is ready' })).toBeVisible();
}

async function csrf(context: BrowserContext) {
  const cookies = await context.cookies();
  const token = cookies.find((cookie) => cookie.name === '__Host-lanyard_csrf')?.value;
  if (!token) throw new Error('Lanyard did not set the CSRF token.');
  return { 'X-CSRF-TOKEN': token };
}

async function stub(
  request: APIRequestContext,
  method: string,
  path: string,
  response: { status: number; jsonBody?: unknown },
  options: Record<string, unknown> = {},
) {
  const result = await request.post(`${stubUrl}/__admin/mappings`, {
    data: {
      priority: 1,
      request: { method, urlPath: path, ...(options.request as object) },
      response: { ...response, headers: { 'Content-Type': 'application/json' } },
      ...(options.scenario as object | undefined),
    },
  });
  await expect(result).toBeOK();
}

test('uses Keycloak and GitHub to request, approve, join, and expire project access', async ({
  browser,
  baseURL,
  request,
}) => {
  test.setTimeout(100_000);
  if (!baseURL) throw new Error('LANYARD_E2E_BASE_URL is required.');
  await expect(await request.post(`${stubUrl}/__admin/mappings/reset`)).toBeOK();
  const admin = await browser.newContext({ baseURL });
  const maintainer = await browser.newContext({ baseURL });
  const student = await browser.newContext({ baseURL });
  const timestamp = Date.now();
  const suffix = timestamp.toString(36);
  const name = `Access demo ${suffix}`;
  const developers = `access-${suffix}-developers`;
  const maintainers = `access-${suffix}-maintainers`;
  const teams = [
    { slug: developers, id: timestamp * 2, scenario: `developers-${suffix}` },
    { slug: maintainers, id: timestamp * 2 + 1, scenario: `maintainers-${suffix}` },
  ];
  for (const team of teams) {
    await stub(
      request,
      'POST',
      '/orgs/sandbox/teams',
      { status: 201, jsonBody: { id: team.id, slug: team.slug } },
      {
        request: {
          bodyPatterns: [{ matchesJsonPath: { expression: '$.name', equalTo: team.slug } }],
        },
        scenario: {
          scenarioName: team.scenario,
          requiredScenarioState: 'Started',
          newScenarioState: 'Created',
        },
      },
    );
    await stub(
      request,
      'GET',
      `/orgs/sandbox/teams/${team.slug}`,
      { status: 200, jsonBody: { id: team.id, slug: team.slug } },
      {
        scenario: { scenarioName: team.scenario, requiredScenarioState: 'Created' },
      },
    );
  }
  await stub(
    request,
    'POST',
    '/login/oauth/access_token',
    { status: 200, jsonBody: { access_token: 'maintainer-user-token' } },
    {
      request: { bodyPatterns: [{ contains: 'code=maintainer' }] },
    },
  );
  await stub(
    request,
    'GET',
    '/user',
    { status: 200, jsonBody: { id: githubMaintainer, login: 'sandbox-maintainer' } },
    {
      request: { headers: { Authorization: { equalTo: 'Bearer maintainer-user-token' } } },
    },
  );
  await stub(request, 'GET', `/user/${String(githubMaintainer)}`, {
    status: 200,
    jsonBody: { id: githubMaintainer, login: 'sandbox-maintainer' },
  });
  await stub(request, 'GET', `/user/${String(githubStudent)}`, {
    status: 200,
    jsonBody: { id: githubStudent, login: 'sandbox-student' },
  });
  await stub(request, 'GET', '/orgs/sandbox/memberships/sandbox-maintainer', {
    status: 200,
    jsonBody: { state: 'active', role: 'member' },
  });
  await stub(request, 'PUT', `/orgs/sandbox/teams/${maintainers}/memberships/sandbox-maintainer`, {
    status: 200,
    jsonBody: { state: 'active' },
  });
  await stub(request, 'GET', '/orgs/sandbox/invitations', { status: 200, jsonBody: [] });
  await stub(request, 'GET', '/orgs/sandbox/failed_invitations', { status: 200, jsonBody: [] });
  await stub(request, 'POST', '/orgs/sandbox/invitations', { status: 201, jsonBody: { id: 8111 } });
  await stub(request, 'DELETE', `/orgs/sandbox/teams/${developers}/memberships/sandbox-student`, {
    status: 204,
  });
  await stub(request, 'DELETE', '/orgs/sandbox/members/sandbox-student', { status: 204 });

  try {
    const adminPage = await admin.newPage();
    await signIn(adminPage, 'admin');
    const headers = await csrf(admin);
    const signedIn = await admin.request.get('/api/me');
    await expect(signedIn).toBeOK();
    expect(
      ((await signedIn.json()) as { roles: { platformAdmin: boolean } }).roles.platformAdmin,
    ).toBe(true);
    const existing = await admin.request.get('/api/organizations');
    const organizations = (await existing.json()) as { id: string; login: string }[];
    let org = organizations.find((item) => item.login === 'sandbox')?.id;
    if (!org) {
      const createdOrg = await admin.request.post('/api/organizations', {
        headers,
        data: { login: 'sandbox' },
      });
      await expect(createdOrg).toBeOK();
      org = ((await createdOrg.json()) as { id: string }).id;
    }
    await expect(
      await admin.request.post(`/api/organizations/${org}/verification`, { headers }),
    ).toBeOK();
    const createdProject = await admin.request.post(`/api/organizations/${org}/projects`, {
      headers,
      data: {
        name,
        description: 'Local end-to-end project',
        repositoryIds: [41],
        developersTeamName: developers,
        maintainersTeamName: maintainers,
      },
    });
    await expect(createdProject).toBeOK();
    const project = ((await createdProject.json()) as { id: string }).id;
    const nextMonth = new Date(Date.now() + 30 * 86_400_000).toISOString().slice(0, 10);
    await expect(
      await admin.request.post(`/api/projects/${project}/maintainers`, {
        headers,
        data: {
          tumId: 'maintainer',
          endsAt: nextMonth,
        },
      }),
    ).toBeOK();

    const maintainerPage = await maintainer.newPage();
    await maintainerPage.route(
      (url) => url.origin === stubUrl && url.pathname === '/login/oauth/authorize',
      async (route) => {
        const url = new URL(route.request().url());
        const callback = new URL(
          url.searchParams.get('redirect_uri') ?? 'http://localhost:3000/github/callback',
        );
        callback.searchParams.set('code', 'maintainer');
        callback.searchParams.set('state', url.searchParams.get('state') ?? '');
        await route.fulfill({ status: 302, headers: { Location: callback.href } });
      },
    );
    await signIn(maintainerPage, 'maintainer');
    await finishSetup(maintainerPage);
    await expect
      .poll(
        async () => {
          const response = await admin.request.get(`/api/projects/${project}`);
          return ((await response.json()) as { openForRequests: { open: boolean } }).openForRequests
            .open;
        },
        { timeout: 25_000 },
      )
      .toBe(true);

    const studentPage = await student.newPage();
    await signIn(studentPage, 'student');
    await finishSetup(studentPage);
    await studentPage.goto(`/projects/${project}/request`);
    await expect(studentPage.getByText('Treat everyone with respect.')).toBeVisible();
    await studentPage.getByRole('radio', { name: /4 months/ }).check();
    await studentPage.getByRole('textbox', { name: /Justification/ }).fill('Exercise development');
    await studentPage.getByRole('checkbox', { name: /read and agree/i }).check();
    await studentPage.getByRole('button', { name: 'Send request' }).click();
    await expect(studentPage.getByRole('heading', { name: 'Request status' })).toBeVisible();

    await maintainerPage.goto(`/manage/projects/${project}/review`);
    await maintainerPage.getByRole('checkbox', { name: /shows the requester’s face/ }).check();
    await maintainerPage.getByRole('button', { name: 'Approve', exact: true }).click();
    await expect(maintainerPage.getByText(/Request approved/)).toBeVisible();
    await expect
      .poll(
        async () => {
          const response = await student.request.get('/api/me/memberships');
          const data = (await response.json()) as {
            projectId: string;
            github: { state: string };
          }[];
          return data.find((item) => item.projectId === project)?.github.state;
        },
        { timeout: 20_000 },
      )
      .toBe('INVITATION_SENT');
    await studentPage.goto('/access');
    await expect(studentPage.getByRole('link', { name: 'Open GitHub invitation' })).toBeVisible();

    await stub(request, 'GET', `/orgs/sandbox/teams/${developers}/memberships/sandbox-student`, {
      status: 200,
      jsonBody: { state: 'active' },
    });
    await stub(request, 'GET', '/orgs/sandbox/memberships/sandbox-student', {
      status: 200,
      jsonBody: { state: 'active', role: 'member' },
    });
    const body = JSON.stringify({
      action: 'member_added',
      installation: { id: 5000 },
      organization: { id: 1000, login: 'sandbox' },
    });
    const signature = createHmac('sha256', 'local-browser-webhook-secret')
      .update(body)
      .digest('hex');
    await expect(
      await request.post('/webhooks/github', {
        data: body,
        headers: {
          'X-Hub-Signature-256': `sha256=${signature}`,
          'X-GitHub-Event': 'organization',
          'X-GitHub-Delivery': `join-${suffix}`,
        },
      }),
    ).toBeOK();
    const ownMemberships = async () => {
      const response = await student.request.get('/api/me/memberships');
      const memberships = (await response.json()) as {
        projectId: string;
        status: string;
        endsAt?: string;
        github: { state: string };
      }[];
      return memberships.find((member) => member.projectId === project);
    };
    await expect
      .poll(async () => (await ownMemberships())?.status, { timeout: 20_000 })
      .toBe('ACTIVE');
    const end = (await ownMemberships())?.endsAt;
    if (!end) throw new Error('The membership has no end date.');
    await expect(
      await request.post('/test/clock', {
        data: { set: new Date(Date.parse(end) + 1).toISOString() },
      }),
    ).toBeOK();
    try {
      await expect
        .poll(
          async () => {
            const response = await request.post(`${stubUrl}/__admin/requests/count`, {
              data: {
                method: 'DELETE',
                urlPath: `/orgs/sandbox/teams/${developers}/memberships/sandbox-student`,
              },
            });
            return ((await response.json()) as { count: number }).count;
          },
          { timeout: 25_000 },
        )
        .toBeGreaterThan(0);
    } finally {
      await request.post('/test/clock', { data: { set: new Date().toISOString() } });
    }
    await expect.poll(async () => (await ownMemberships())?.status).toBe('ENDED');
    const logout = await student.request.delete('/api/session', { headers: await csrf(student) });
    await expect(logout).toBeOK();
    expect(await logout.json()).toEqual({ endSessionUrl: '/' });
    expect((await student.request.get('/api/me')).status()).toBe(401);
    await studentPage.goto('/login');
    await expect(studentPage.locator('#username')).toBeVisible();
  } finally {
    await Promise.all([admin.close(), maintainer.close(), student.close()]);
  }
});
