import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { cleanup, fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { createMemoryRouter, RouterProvider } from 'react-router';
import { afterEach, beforeAll, describe, expect, it, vi } from 'vitest';
import { configureApi } from '../api/generated/api/client';
import type { Me } from '../api/generated/models/me';
import { appRoutes } from '../routes';

const at = '2026-11-28T12:00:00Z';
const source = 'https://example.test/conduct';
const hash = 'a'.repeat(64);
const project = {
  id: 'project',
  name: 'Hyperion',
  description: 'Create exercises',
  organizationId: 'org',
  organizationLogin: 'sandbox',
  maintainerNames: ['Maintainer Tester'],
  acceptsRequests: true,
  setupState: 'READY',
  openForRequests: { open: true },
};
const github = {
  id: '8',
  login: 'student',
  avatarUrl: 'https://avatars.githubusercontent.com/u/8',
  linkedAt: at,
};
const request = {
  id: 'request',
  projectId: 'project',
  projectName: 'Hyperion',
  kind: 'NEW',
  requestedAt: at,
  period: '12 months from joining',
  latestEndDate: '2027-11-28',
  otherMemberships: [],
};
const org = {
  id: 'org',
  login: 'sandbox',
  state: 'READY',
  projectCount: 1,
  installation: {
    installUrl: 'https://github.com/apps/lanyard/installations/new',
    lastCheckAt: at,
    tutorial: ['Select all repositories.'],
  },
};
const member = {
  userId: 'maintainer',
  tumId: 'maintainer',
  name: 'Maintainer Tester',
  status: 'ACTIVE',
  endsAt: '2027-03-01',
};
const role = {
  projectId: 'project',
  projectName: 'Hyperion',
  status: 'ACTIVE',
  endsAt: '2027-03-01T23:00:00Z',
} as const;
const repo = { githubRepoId: 41, fullName: 'sandbox/code', mappedIn: [] };
const requester = {
  userId: 'student',
  tumId: 'student',
  name: 'Student Tester',
  githubId: '8',
  githubLogin: 'student',
  avatarUrl: github.avatarUrl,
  profileUrl: 'https://github.com/student',
};

type Role = 'guest' | 'student' | 'maintainer' | 'admin';
interface Reply {
  status?: number;
  body: unknown;
}
type Handlers = Record<string, (init?: RequestInit) => Reply>;

function jsonBody(init: RequestInit | undefined): unknown {
  return typeof init?.body === 'string' ? JSON.parse(init.body) : undefined;
}

function mount(path: string, identity: Role, overrides: Handlers = {}, orgAdmin = false) {
  const user: Me | undefined =
    identity === 'guest'
      ? undefined
      : {
          id: identity,
          tumId: identity,
          name: `${identity} tester`,
          github,
          pictureConfirmedAt: at,
          openSteps: [],
          roles: {
            platformAdmin: identity === 'admin',
            maintainerOf: identity === 'maintainer' ? [role] : [],
            orgAdminOf: orgAdmin ? [{ id: 'org', login: 'sandbox' }] : [],
          },
        };
  let status = 'PENDING';
  let requests: unknown[] = [];
  const handlers: Handlers = {
    'GET /api/me': () => (user ? { body: user } : { status: 401, body: { code: 'not_signed_in' } }),
    'GET /api/projects': () => ({ body: [project] }),
    'GET /api/projects/project': () => ({ body: project }),
    'GET /api/me/requests': () => ({ body: requests }),
    'GET /api/requests/request': () => ({ body: { ...request, status } }),
    'GET /api/me/memberships': () => ({ body: [] }),
    'GET /api/me/grants': () => ({ body: [] }),
    'GET /api/projects/project/direct-grants': () => ({ body: [] }),
    'GET /api/organizations/org/cleanup-list': () => ({ body: { mode: 'AUTOMATIC', people: [] } }),
    'GET /api/organizations': () => ({ body: [org] }),
    'GET /api/organizations/org': () => ({ body: org }),
    'GET /api/organizations/org/projects': () => ({ body: [project] }),
    'GET /api/organizations/org/repositories': () => ({ body: [repo] }),
    'POST /api/organizations': () => ({ status: 201, body: org }),
    'POST /api/organizations/org/verification': () => ({ body: org }),
    'GET /api/projects/project/resources': () => ({
      body: {
        setupState: 'READY',
        teams: [
          {
            githubTeamId: 10,
            role: 'DEVELOPER',
            name: 'Hyperion developers',
            url: 'https://github.com/orgs/sandbox/teams/hyperion-developers',
          },
        ],
        repositories: [{ githubRepoId: 41, fullName: repo.fullName, rolesSet: true }],
        reconcile: true,
      },
    }),
    'GET /api/projects/project/maintainers': () => ({
      body: { maintainers: [member], orgAdmins: [] },
    }),
    'POST /api/projects/project/maintainers': () => ({ status: 201, body: member }),
    'PUT /api/projects/project/maintainers/maintainer': () => ({ body: member }),
    'DELETE /api/projects/project/maintainers/maintainer': () => ({ status: 204, body: undefined }),
    'GET /api/conduct': () => ({
      body: {
        conduct: { html: '<p>Be respectful.</p>', sha256: hash, sourceUrl: source, fetchedAt: at },
        guidelines: null,
      },
    }),
    'GET /api/access-periods': () => ({
      body: {
        maxDuration: 'P12M',
        countsFrom: 'JOINING_THE_TEAM',
        presets: ['P4M', 'P12M'],
        reminderOffsets: ['P14D', 'P3D'],
      },
    }),
    'POST /api/projects/project/requests': (init) => {
      expect(jsonBody(init)).toEqual({ conductSha256: hash, duration: 'P4M' });
      requests = [{ ...request, status }];
      return { status: 201, body: requests[0] };
    },
    'GET /api/projects/project/requests': () => ({
      body: {
        items:
          status === 'PENDING' ? [{ ...request, status, requester, conductAcceptedAt: at }] : [],
        total: status === 'PENDING' ? 1 : 0,
      },
    }),
    'POST /api/requests/request/approve': (init) => {
      expect(jsonBody(init)).toEqual({ pictureConfirmed: true });
      status = 'APPROVED';
      return { body: { ...request, status, requester, conductAcceptedAt: at } };
    },
    'POST /api/requests/request/reject': (init) => {
      expect(jsonBody(init)).toEqual({ comment: 'Please update your picture.' });
      status = 'REJECTED';
      return { body: { ...request, status, requester, conductAcceptedAt: at } };
    },
    'PUT /api/projects/project/accepts-requests': (init) => ({
      body: {
        ...project,
        ...(jsonBody(init) as object),
        openForRequests: { open: false, notOpenBecause: ['REQUESTS_SWITCHED_OFF'] },
      },
    }),
    ...overrides,
  };
  const transport = vi.fn<typeof fetch>().mockImplementation((input, init) => {
    const url = typeof input === 'string' ? input : input instanceof URL ? input.href : input.url;
    const full = new URL(url, 'http://localhost');
    const method = init?.method ?? 'GET';
    const handler =
      handlers[`${method} ${full.pathname}${full.search}`] ??
      handlers[`${method} ${full.pathname}`];
    const reply = handler?.(init) ?? { status: 404, body: { code: 'not_found' } };
    return Promise.resolve(
      reply.status === 204
        ? new Response(null, { status: 204 })
        : Response.json(reply.body, { status: reply.status ?? 200 }),
    );
  });
  configureApi({ basePath: '', fetch: transport });
  const cache = new QueryClient({ defaultOptions: { queries: { retry: false, staleTime: 5000 } } });
  const router = createMemoryRouter(appRoutes, { initialEntries: [path] });
  render(
    <QueryClientProvider client={cache}>
      <RouterProvider router={router} />
    </QueryClientProvider>,
  );
  return { cache, router, transport };
}

beforeAll(() => {
  // jsdom lacks the dialog methods. Playwright also tests the real browser dialog.
  if (typeof HTMLDialogElement.prototype.showModal !== 'function') {
    Object.defineProperties(HTMLDialogElement.prototype, {
      showModal: {
        value(this: HTMLDialogElement) {
          this.open = true;
        },
      },
      close: {
        value(this: HTMLDialogElement) {
          this.open = false;
          this.dispatchEvent(new Event('close'));
        },
      },
    });
  }
});

afterEach(cleanup);

describe('project and account navigation', () => {
  it('offers account sign-in, filters the project list, and toggles the theme', async () => {
    mount('/', 'guest');
    await screen.findByRole('heading', { name: /Get time-limited access/ });
    expect(screen.getByRole('link', { name: 'Sign in with TUM' }).getAttribute('href')).toBe(
      '/login',
    );
    fireEvent.click(screen.getByRole('button', { name: /switch to dark mode/i }));
    expect(document.documentElement.dataset.theme).toBe('dark');
    fireEvent.click(screen.getByRole('button', { name: /switch to light mode/i }));
    fireEvent.click(screen.getByRole('link', { name: 'Browse projects' }));
    await screen.findByRole('heading', { name: 'Hyperion' });
    expect(screen.getByRole('link', { name: 'Sign in to request' }).getAttribute('href')).toContain(
      'returnTo',
    );
    fireEvent.change(screen.getByRole('searchbox'), { target: { value: 'missing' } });
    expect(await screen.findByText('No projects match your search')).toBeTruthy();
  });

  it.each([
    ['/about', 'About Lanyard'],
    ['/installed', 'Installation received'],
    ['/legal-notice', 'Legal notice'],
    ['/privacy', 'Privacy policy'],
    ['/unknown', 'Page not found'],
  ])('renders %s', async (path, title) => {
    mount(path, 'guest');
    expect(await screen.findByRole('heading', { name: title })).toBeTruthy();
  });

  it('links the legal notice and privacy policy from the footer without signing in (#25)', async () => {
    mount('/', 'guest');
    const footer = within(await screen.findByRole('navigation', { name: 'Footer' }));
    expect(footer.getByRole('link', { name: 'Legal notice' }).getAttribute('href')).toBe(
      '/legal-notice',
    );
    fireEvent.click(footer.getByRole('link', { name: 'Privacy policy' }));
    expect(await screen.findByRole('heading', { name: 'Privacy policy' })).toBeTruthy();
  });

  it('shows an incomplete setup and callback errors', async () => {
    mount('/setup?github=account_taken', 'student', {
      'GET /api/me': () => ({
        body: {
          id: 'student',
          tumId: 'student',
          openSteps: ['LINK_GITHUB'],
          roles: { platformAdmin: false, maintainerOf: [], orgAdminOf: [] },
        },
      }),
    });
    expect(
      await screen.findByText('This GitHub account is already linked to another TUM account.'),
    ).toBeTruthy();
    const button = screen.getByRole('button', { name: 'Link GitHub account' });
    expect(button.hasAttribute('disabled')).toBe(true);
    fireEvent.click(screen.getByRole('checkbox', { name: /link is permanent/ }));
    expect(button.hasAttribute('disabled')).toBe(false);
  });
});

describe('developer requests', () => {
  it('requires conduct acceptance and moves to request status after submitting', async () => {
    mount('/projects/project/request', 'student');
    const button = await screen.findByRole('button', { name: 'Send request' });
    expect(button.hasAttribute('disabled')).toBe(true);
    fireEvent.click(screen.getByRole('checkbox', { name: /read and agree/i }));
    expect(button.hasAttribute('disabled')).toBe(true);
    fireEvent.click(screen.getByRole('radio', { name: '4 months' }));
    expect(
      screen.getByText('4 months from the day you accept the GitHub invitation.'),
    ).toBeTruthy();
    fireEvent.click(button);
    await screen.findByRole('heading', { name: 'Request status' });
    expect(await screen.findByText('A project maintainer will review your request.')).toBeTruthy();
    fireEvent.click(screen.getByRole('link', { name: 'Back to your access' }));
    expect(await screen.findByText('You have no memberships yet')).toBeTruthy();
  });

  it('shows the membership invitation and a rejection comment to the requester', async () => {
    mount('/access', 'student', {
      'GET /api/me/requests': () => ({
        body: [
          { ...request, status: 'REJECTED', rejectionComment: 'Try again with a visible picture.' },
        ],
      }),
      'GET /api/requests/request': () => ({
        body: {
          ...request,
          status: 'REJECTED',
          rejectionComment: 'Try again with a visible picture.',
        },
      }),
      'GET /api/me/memberships': () => ({
        body: [
          {
            id: 'm',
            projectId: 'project',
            projectName: 'Hyperion',
            role: 'DEVELOPER',
            status: 'PROVISIONING',
            github: {
              state: 'INVITATION_SENT',
              orgLogin: 'sandbox',
              teamSlug: 'developers',
              invitationUrl: 'https://github.com/orgs/sandbox/invitation',
            },
          },
        ],
      }),
    });
    const invite = await screen.findByRole('link', { name: 'Open GitHub invitation' });
    expect(invite.getAttribute('href')).toMatch(/invitation$/);
    expect(await screen.findByText('Try again with a visible picture.')).toBeTruthy();
    fireEvent.click(screen.getByRole('link', { name: 'Hyperion' }));
    expect(await screen.findByRole('link', { name: 'Request access again' })).toBeTruthy();
  });

  it('resets acceptance when the server reports a stale conduct hash', async () => {
    mount('/projects/project/request', 'student', {
      'POST /api/projects/project/requests': () => ({
        status: 409,
        body: { code: 'conduct_changed' },
      }),
    });
    const button = await screen.findByRole('button', { name: 'Send request' });
    fireEvent.click(screen.getByRole('checkbox', { name: /read and agree/i }));
    fireEvent.click(screen.getByRole('radio', { name: '12 months' }));
    fireEvent.click(button);
    expect(await screen.findByText(/code of conduct changed/i)).toBeTruthy();
    expect(button.hasAttribute('disabled')).toBe(true);
  });
});

/** Rows of the GitHub setup repository list that show the repository with its roles set. */
function rowsWithRolesSet(fullName: string) {
  return screen
    .queryAllByRole('listitem')
    .filter((row) => within(row).queryByText(fullName) && within(row).queryByText('Roles set'));
}

describe('project management', () => {
  it('enforces read-only review for platform admins', async () => {
    mount('/manage/projects/project/review', 'admin');
    await screen.findByRole('heading', { name: 'Student Tester' });
    expect(screen.queryByRole('button', { name: 'Approve' })).toBeNull();
    expect(screen.queryByRole('button', { name: 'Reject' })).toBeNull();
  });

  it('approves after confirming the picture', async () => {
    mount('/manage/projects/project/review', 'maintainer');
    const approve = await screen.findByRole('button', { name: 'Approve' });
    expect(approve.hasAttribute('disabled')).toBe(true);
    fireEvent.click(screen.getByRole('checkbox', { name: /shows the requester’s face/i }));
    fireEvent.click(approve);
    expect(await screen.findByText('Request approved. Lanyard queued GitHub access.')).toBeTruthy();
  });

  it('rejects with a comment via the dialog', async () => {
    mount('/manage/projects/project/review', 'maintainer');
    fireEvent.click(await screen.findByRole('button', { name: 'Reject' }));
    const dialog = within(await screen.findByRole('dialog'));
    const reject = dialog.getByRole('button', { name: 'Reject request' });
    expect(reject.hasAttribute('disabled')).toBe(true);
    fireEvent.change(dialog.getByRole('textbox', { name: 'Comment' }), {
      target: { value: 'Please update your picture.' },
    });
    fireEvent.click(reject);
    expect(await screen.findByText(/request rejected/i)).toBeTruthy();
  });

  it('lets a maintainer pause requests', async () => {
    mount('/manage/projects/project/settings', 'maintainer');
    fireEvent.click(await screen.findByRole('switch', { name: 'Accept access requests' }));
    expect(await screen.findByText('A maintainer paused requests.')).toBeTruthy();
  });

  it('links an organization and shows its installation tutorial', async () => {
    const { transport } = mount('/manage/platform/orgs', 'admin');
    fireEvent.click(await screen.findByRole('link', { name: 'Add organization' }));
    fireEvent.change(await screen.findByRole('textbox', { name: /GitHub organization name/ }), {
      target: { value: 'sandbox' },
    });
    fireEvent.click(screen.getByRole('button', { name: 'Link organization' }));
    expect(await screen.findByText('Select all repositories.')).toBeTruthy();
    fireEvent.click(screen.getByRole('button', { name: 'Check installation' }));
    await waitFor(() => {
      expect(
        transport.mock.calls.some(([url]) => url === '/api/organizations/org/verification'),
      ).toBe(true);
    });
  });

  it('previews setup and creates the project from the reviewed values', async () => {
    const { cache, transport } = mount('/manage/platform/orgs/org/projects/new', 'admin', {
      'POST /api/organizations/org/projects?preview=true': () => ({
        body: {
          teams: [
            {
              role: 'DEVELOPER',
              name: 'hyperion-developers',
              slug: 'hyperion-developers',
              repositoryRole: 'push',
            },
          ],
          warnings: [],
          refusals: [],
        },
      }),
      'POST /api/organizations/org/projects': () => ({ status: 201, body: project }),
    });
    fireEvent.change(await screen.findByRole('textbox', { name: 'Project name' }), {
      target: { value: 'Hyperion' },
    });
    fireEvent.change(screen.getByRole('textbox', { name: 'Description' }), {
      target: { value: 'Create exercises' },
    });
    fireEvent.click(await screen.findByRole('checkbox', { name: 'sandbox/code' }));
    fireEvent.click(screen.getByRole('button', { name: 'Preview setup' }));
    const invalidate = vi.spyOn(cache, 'invalidateQueries');
    fireEvent.click(await screen.findByRole('button', { name: 'Create project' }));
    expect(await screen.findByRole('heading', { name: 'Hyperion settings' })).toBeTruthy();
    expect(
      transport.mock.calls.some(([url]) => url === '/api/organizations/org/projects?preview=true'),
    ).toBe(true);
    const keys = invalidate.mock.calls.map(([filters]) => filters?.queryKey);
    expect(keys).toEqual(
      expect.arrayContaining([
        ['projects', 'listProjects'],
        ['organizations', 'listOrganizationProjects', { id: 'org' }],
        ['organizations', 'listOrganizations'],
        ['organizations', 'getOrganization', { id: 'org' }],
      ]),
    );
  });

  it('appoints, renews and removes a maintainer', async () => {
    const { transport } = mount('/manage/projects/project/maintainers', 'admin');
    fireEvent.change(await screen.findByRole('combobox', { name: 'TUM ID' }), {
      target: { value: 'student' },
    });
    fireEvent.change(screen.getByLabelText(/Appointment ends on/), {
      target: { value: '2027-03-01' },
    });
    fireEvent.click(screen.getByRole('button', { name: 'Appoint maintainer' }));
    fireEvent.click(await screen.findByRole('button', { name: 'Renew' }));
    const renew = within(await screen.findByRole('dialog'));
    fireEvent.change(renew.getByLabelText(/New end date/), { target: { value: '2027-04-01' } });
    fireEvent.click(renew.getByRole('button', { name: 'Save end date' }));
    await waitFor(() => {
      expect(screen.queryByRole('dialog')).toBeNull();
    });
    await screen.findByRole('button', { name: 'Remove' });
    fireEvent.click(screen.getByRole('button', { name: 'Remove' }));
    const remove = within(await screen.findByRole('dialog', { name: /remove/i }));
    fireEvent.click(remove.getByRole('button', { name: 'Remove maintainer' }));
    await waitFor(() => {
      expect(transport.mock.calls.map(([, init]) => init?.method)).toContain('DELETE');
    });
  });

  it('keeps the repository confirmation after the mapping refetch returns new IDs (B9)', async () => {
    const other = { githubRepoId: 42, fullName: 'sandbox/docs', mappedIn: [] };
    let mapped = [repo];
    const resources = () => ({
      body: {
        setupState: 'READY',
        teams: [],
        repositories: mapped.map((item) => ({ ...item, rolesSet: true })),
      },
    });
    const { transport } = mount('/manage/projects/project/settings', 'admin', {
      'GET /api/organizations/org/repositories': () => ({ body: [repo, other] }),
      'GET /api/projects/project/resources': resources,
      'PUT /api/projects/project/repositories?preview=true': () => ({
        body: { added: [other.fullName], removed: [], peopleLosingAccess: 0, applied: false },
      }),
      'PUT /api/projects/project/repositories?preview=false': () => {
        mapped = [repo, other];
        return {
          body: { added: [other.fullName], removed: [], peopleLosingAccess: 0, applied: true },
        };
      },
    });
    fireEvent.click(await screen.findByRole('checkbox', { name: 'sandbox/docs' }));
    fireEvent.click(screen.getByRole('button', { name: 'Preview changes' }));
    fireEvent.click(await screen.findByRole('button', { name: 'Apply changes' }));
    expect(await screen.findByText('Repository changes queued.')).toBeTruthy();
    await waitFor(() => {
      expect(rowsWithRolesSet('sandbox/docs')).toHaveLength(1);
    });
    expect(
      transport.mock.calls.filter(([url]) => url === '/api/projects/project/resources').length,
    ).toBeGreaterThan(1);
    expect(screen.getByText('Repository changes queued.')).toBeTruthy();
    expect(screen.getByRole<HTMLInputElement>('checkbox', { name: 'sandbox/docs' }).checked).toBe(
      true,
    );
  });

  it('keeps an unsaved repository selection when the mapping changes elsewhere (B9)', async () => {
    const other = { githubRepoId: 42, fullName: 'sandbox/docs', mappedIn: [] };
    let mapped = [repo];
    const { cache } = mount('/manage/projects/project/settings', 'admin', {
      'GET /api/organizations/org/repositories': () => ({ body: [repo, other] }),
      'GET /api/projects/project/resources': () => ({
        body: {
          setupState: 'READY',
          teams: [],
          repositories: mapped.map((item) => ({ ...item, rolesSet: true })),
        },
      }),
    });
    const code = await screen.findByRole('checkbox', { name: 'sandbox/code' });
    fireEvent.click(code);
    mapped = [other];
    await cache.invalidateQueries({ queryKey: ['projects'] });
    await waitFor(() => {
      expect(rowsWithRolesSet('sandbox/docs')).toHaveLength(1);
    });
    expect(screen.getByRole<HTMLInputElement>('checkbox', { name: 'sandbox/code' }).checked).toBe(
      false,
    );
    expect(screen.getByRole<HTMLInputElement>('checkbox', { name: 'sandbox/docs' }).checked).toBe(
      false,
    );
  });

  it('navigates from the Manage and account menus without reloading the page (B10)', async () => {
    const { router, transport } = mount('/access', 'maintainer');
    fireEvent.click(await screen.findByRole('button', { name: 'Manage' }));
    const item = await screen.findByRole('menuitem', { name: /Hyperion requests/ });
    expect(item.getAttribute('href')).toBe('/manage/projects/project/review');
    expect(fireEvent.click(item)).toBe(false);
    await waitFor(() => {
      expect(router.state.location.pathname).toBe('/manage/projects/project/review');
    });
    fireEvent.click(screen.getByRole('button', { name: 'maintainer tester' }));
    expect(fireEvent.click(await screen.findByRole('menuitem', { name: 'Account setup' }))).toBe(
      false,
    );
    await waitFor(() => {
      expect(router.state.location.pathname).toBe('/setup');
    });
    expect(transport.mock.calls.filter(([url]) => url === '/api/me')).toHaveLength(1);
  });

  it('steps back from an emptied page and clears the notice on filter change (B11)', async () => {
    let decided = false;
    const pending = (id: string, name: string) => ({
      ...request,
      id,
      status: 'PENDING',
      requester: { ...requester, userId: id, name },
      conductAcceptedAt: at,
    });
    const { cache } = mount('/manage/projects/project/review', 'maintainer', {
      'GET /api/projects/project/requests?status=PENDING&page=0&size=20': () => ({
        body: { items: [pending('first', 'First Tester')], total: decided ? 20 : 21 },
      }),
      'GET /api/projects/project/requests?status=PENDING&page=1&size=20': () => ({
        body: { items: decided ? [] : [pending('request', 'Student Tester')], total: 21 },
      }),
      'POST /api/requests/request/approve': () => {
        decided = true;
        return { body: { ...pending('request', 'Student Tester'), status: 'APPROVED' } };
      },
    });
    fireEvent.click(await screen.findByRole('button', { name: 'Next page' }));
    await screen.findByRole('heading', { name: 'Student Tester' });
    const invalidate = vi.spyOn(cache, 'invalidateQueries');
    fireEvent.click(screen.getByRole('checkbox', { name: /shows the requester’s face/i }));
    fireEvent.click(screen.getByRole('button', { name: 'Approve' }));
    expect(await screen.findByText('Request approved. Lanyard queued GitHub access.')).toBeTruthy();
    expect(await screen.findByRole('heading', { name: 'First Tester' })).toBeTruthy();
    expect(screen.queryByText('Page 2')).toBeNull();
    expect(invalidate.mock.calls.map(([filters]) => filters?.queryKey)).toEqual([
      ['requests', 'listProjectRequests', { id: 'project' }],
    ]);
    fireEvent.click(screen.getByRole('button', { name: 'Approved' }));
    await waitFor(() => {
      expect(screen.queryByText('Request approved. Lanyard queued GitHub access.')).toBeNull();
    });
  });
});

describe('after the MVP', () => {
  it('requests more time on an active developer membership (spec 008)', async () => {
    const endsAt = new Date(Date.now() + 30 * 86_400_000).toISOString();
    let sent: unknown;
    mount('/access', 'student', {
      'GET /api/me/memberships': () => ({
        body: [
          {
            id: 'm',
            projectId: 'project',
            projectName: 'Hyperion',
            role: 'DEVELOPER',
            status: 'ACTIVE',
            startsAt: at,
            endsAt,
            github: { state: 'IN_TEAM', orgLogin: 'sandbox', teamSlug: 'developers' },
          },
        ],
      }),
      'POST /api/memberships/m/extension-requests': (init) => {
        sent = jsonBody(init);
        return { status: 201, body: { ...request, kind: 'RENEW', status: 'PENDING' } };
      },
    });
    fireEvent.click(await screen.findByRole('button', { name: 'Request more time' }));
    const dialog = await screen.findByRole('dialog');
    fireEvent.click(await within(dialog).findByRole('radio', { name: '4 months more' }));
    expect(within(dialog).queryByRole('radio', { name: '12 months more' })).toBeNull();
    fireEvent.click(within(dialog).getByRole('checkbox', { name: /code of conduct/i }));
    fireEvent.click(within(dialog).getByRole('button', { name: 'Send extension request' }));
    await waitFor(() => {
      expect(sent).toEqual({ conductSha256: hash, duration: 'P4M' });
    });
  });

  it('lists the people a TUM ID matches while appointing a maintainer (spec 019)', async () => {
    let sent: unknown;
    mount('/manage/projects/project/maintainers', 'admin', {
      'GET /api/projects/project/maintainer-candidates?q=ge28': () => ({
        body: {
          directory: 'SEARCHED',
          people: [
            {
              tumId: 'maintainer',
              name: 'Maintainer Tester',
              inLanyard: true,
              notAppointable: 'ALREADY_MAINTAINER',
            },
            {
              tumId: 'ge28dih',
              name: 'Benjamin Sebastian Schmitz',
              email: 'benjamin.schmitz@tum.de',
              inLanyard: false,
            },
          ],
        },
      }),
      'GET /api/projects/project/maintainer-candidates?q=zz99': () => ({
        body: { directory: 'UNAVAILABLE', people: [] },
      }),
      'POST /api/projects/project/maintainers': (init) => {
        sent = jsonBody(init);
        return { status: 201, body: member };
      },
    });
    const field = await screen.findByRole('combobox', { name: 'TUM ID' });
    fireEvent.focus(field);
    fireEvent.change(field, { target: { value: 'ge28' } });
    const option = await screen.findByRole('option', { name: /Benjamin Sebastian Schmitz/ });
    expect(option.textContent).toContain('ge28dih · benjamin.schmitz@tum.de');
    expect(
      screen.getByRole('option', { name: /Already a maintainer/ }).getAttribute('aria-disabled'),
    ).toBe('true');
    expect(field.getAttribute('aria-expanded')).toBe('true');
    // The arrow keys skip the maintainer who cannot be chosen; Enter picks without sending the form.
    fireEvent.keyDown(field, { key: 'ArrowDown' });
    expect(field.getAttribute('aria-activedescendant')).toBe(option.id);
    fireEvent.keyDown(field, { key: 'Enter' });
    expect((field as HTMLInputElement).value).toBe('ge28dih');
    expect(field.getAttribute('aria-expanded')).toBe('false');
    expect(
      screen.getByText(/Chosen: Benjamin Sebastian Schmitz · benjamin.schmitz@tum.de/),
    ).toBeTruthy();
    expect(sent).toBeUndefined();

    fireEvent.change(field, { target: { value: 'zz99' } });
    // Shown in the list and announced by the live region.
    expect(
      await screen.findAllByText(/Nobody found for “zz99”. You can still appoint/),
    ).toHaveLength(2);
    expect(screen.getByText(/The TUM directory did not answer/)).toBeTruthy();

    fireEvent.change(field, { target: { value: 'ge28' } });
    fireEvent.click(await screen.findByRole('option', { name: /Benjamin Sebastian Schmitz/ }));
    fireEvent.change(screen.getByLabelText(/Appointment ends on/), {
      target: { value: '2027-03-01' },
    });
    fireEvent.click(screen.getByRole('button', { name: 'Appoint maintainer' }));
    await waitFor(() => {
      expect(sent).toEqual({ tumId: 'ge28dih', endsAt: '2027-03-01' });
    });
  });

  it('lets an org admin appoint maintainers in a project of their org (spec 007)', async () => {
    mount('/manage/projects/project/maintainers', 'student', {}, true);
    expect(await screen.findByRole('heading', { name: 'Appoint a maintainer' })).toBeTruthy();
    expect(await screen.findByRole('button', { name: 'Renew' })).toBeTruthy();
    expect(screen.getByRole('link', { name: 'Members' })).toBeTruthy();
  });

  it('keeps the member filters in the page address (spec 009)', async () => {
    const { transport } = mount('/manage/members?q=ga12&role=DEVELOPER', 'admin', {
      'GET /api/memberships': () => ({ body: { items: [], total: 0, page: 0, size: 50 } }),
    });
    expect(await screen.findByText('No members match these filters')).toBeTruthy();
    const urls = transport.mock.calls.map(([input]) =>
      typeof input === 'string' ? input : input instanceof URL ? input.href : input.url,
    );
    expect(urls.some((url) => url.includes('q=ga12') && url.includes('role=DEVELOPER'))).toBe(true);
    // Spec 009 US3.2: platform admins narrow the list to an organization and one of its projects.
    fireEvent.change(await screen.findByLabelText('Organization'), { target: { value: 'org' } });
    fireEvent.change(await screen.findByLabelText('Project'), { target: { value: 'project' } });
    await waitFor(() => {
      const next = transport.mock.calls.map(([input]) =>
        typeof input === 'string' ? input : input instanceof URL ? input.href : input.url,
      );
      expect(
        next.some((url) => url.includes('organization=org') && url.includes('project=project')),
      ).toBe(true);
    });
  });

  it('switches enforcement on after a preview (spec 010)', async () => {
    const bodies: unknown[] = [];
    mount(
      '/manage/orgs/org/enforcement',
      'student',
      {
        'GET /api/organizations/org/enforcement': () => ({
          body: { mode: 'DRY_RUN', cleanupMode: 'AUTOMATIC', orgAdmin: true },
        }),
        'GET /api/organizations/org/reconciliation-runs': () => ({ body: [] }),
        'GET /api/organizations/org/legacy-exemptions': () => ({ body: [] }),
        'PUT /api/organizations/org/enforcement': (init) => {
          const body = jsonBody(init) as { preview: boolean };
          bodies.push(body);
          return {
            body: {
              mode: 'ENFORCING',
              applied: !body.preview,
              dryRunAt: at,
              teamsToDelete: 2,
              peopleToRemove: 1,
              invitationsToCancel: 0,
              accessToRemove: 0,
            },
          };
        },
      },
      true,
    );
    fireEvent.click(await screen.findByRole('button', { name: 'Switch enforcement on' }));
    const dialog = await screen.findByRole('dialog');
    expect(within(dialog).getByText(/2 teams deleted/)).toBeTruthy();
    fireEvent.click(within(dialog).getByRole('button', { name: 'Switch enforcement on' }));
    await waitFor(() => {
      expect(bodies).toEqual([
        { mode: 'ENFORCING', preview: true },
        { mode: 'ENFORCING', preview: false },
      ]);
    });
  });

  it('sends a test mail to the platform admin', async () => {
    mount('/manage/platform/orgs', 'admin', {
      'POST /api/platform/test-mail': () => ({
        body: { sentTo: 'admin@example.test', sentAt: at },
      }),
    });
    fireEvent.click(await screen.findByRole('button', { name: 'Send test mail' }));
    expect(await screen.findByText(/Test mail sent to admin@example.test/)).toBeTruthy();
  });

  it('shows why a test mail failed', async () => {
    mount('/manage/platform/orgs', 'admin', {
      'POST /api/platform/test-mail': () => ({ status: 503, body: { code: 'mail_unavailable' } }),
    });
    fireEvent.click(await screen.findByRole('button', { name: 'Send test mail' }));
    expect(await screen.findByText(/mail relay did not accept/)).toBeTruthy();
  });
});

describe('phase two (specs 011 to 016)', () => {
  const row = {
    membershipId: 'membership',
    userId: 'student',
    tumId: 'student',
    name: 'Student Tester',
    githubLogin: 'student',
    projectId: 'project',
    projectName: 'Hyperion',
    organizationId: 'org',
    organizationLogin: 'sandbox',
    role: 'DEVELOPER',
    status: 'ACTIVE',
    resourceState: 'IN_TEAM',
    startsAt: at,
    endsAt: '2027-03-29T22:00:00Z',
    extensionPending: false,
  };
  const memberPage = { items: [row], total: 1, page: 0, size: 50 };

  it('switches to manual cleanup and removes chosen people (spec 011)', async () => {
    const bodies: unknown[] = [];
    let mode = 'AUTOMATIC';
    mount(
      '/manage/orgs/org/enforcement',
      'student',
      {
        'GET /api/organizations/org/enforcement': () => ({
          body: { mode: 'DRY_RUN', cleanupMode: mode, orgAdmin: true },
        }),
        'GET /api/organizations/org/reconciliation-runs': () => ({ body: [] }),
        'GET /api/organizations/org/legacy-exemptions': () => ({ body: [] }),
        'GET /api/organizations/org/cleanup-list': () => ({
          body: {
            mode,
            runAt: at,
            runId: 'run',
            people: [
              { githubId: 8, login: 'former', managedBefore: true, action: 'REPORTED' },
              { githubId: 9, login: 'stranger', managedBefore: false, action: 'REPORTED' },
            ],
          },
        }),
        'PUT /api/organizations/org/cleanup-mode': (init) => {
          const body = jsonBody(init) as { mode: string; preview: boolean };
          bodies.push(body);
          if (!body.preview) mode = body.mode;
          return { body: { mode: body.mode, applied: !body.preview, peopleToRemove: 1 } };
        },
        'POST /api/organizations/org/cleanup-list/removals': (init) => {
          bodies.push(jsonBody(init));
          return { body: jsonBody(init) };
        },
      },
      true,
    );
    fireEvent.click(await screen.findByRole('button', { name: 'Switch to manual cleanup' }));
    expect(await screen.findByRole('button', { name: 'Switch to automatic cleanup' })).toBeTruthy();
    expect(screen.getByText('Managed before')).toBeTruthy();
    fireEvent.click(screen.getByRole('checkbox', { name: 'Select @former' }));
    fireEvent.click(screen.getByRole('button', { name: 'Remove from organization' }));
    expect(await screen.findByText(/queued the removal of 1 person/)).toBeTruthy();
    expect(bodies).toEqual([{ mode: 'MANUAL', preview: false }, { githubIds: [8] }]);
  });

  it('previews and applies an offboarding (spec 012)', async () => {
    const calls: string[] = [];
    mount('/manage/people', 'admin', {
      'GET /api/users?q=stud': () => ({
        body: [
          {
            userId: 'student',
            tumId: 'student',
            name: 'Student Tester',
            openMemberships: 1,
            offboarded: false,
            lastSignInAt: at,
          },
        ],
      }),
      'POST /api/users/student/offboard?preview=true': () => {
        calls.push('preview');
        return {
          body: {
            applied: false,
            grantsCancelled: 1,
            memberships: [
              {
                membershipId: 'm',
                projectId: 'project',
                projectName: 'Hyperion',
                role: 'DEVELOPER',
              },
            ],
          },
        };
      },
      'POST /api/users/student/offboard?preview=false': () => {
        calls.push('apply');
        return { body: { applied: true, grantsCancelled: 1, memberships: [] } };
      },
    });
    fireEvent.change(await screen.findByRole('searchbox'), { target: { value: 'stud' } });
    fireEvent.click(screen.getByRole('button', { name: 'Search' }));
    fireEvent.click(await screen.findByRole('button', { name: 'Offboard' }));
    const dialog = await screen.findByRole('dialog');
    expect(within(dialog).getByText(/Hyperion · Developer/)).toBeTruthy();
    expect(within(dialog).getByText(/1 open request or grant/)).toBeTruthy();
    fireEvent.click(within(dialog).getByRole('button', { name: 'Offboard' }));
    expect(await screen.findByText(/Student Tester is offboarded/)).toBeTruthy();
    expect(calls).toEqual(['preview', 'apply']);
  });

  it('revokes a developer membership with a comment (spec 013)', async () => {
    let sent: unknown;
    mount('/manage/projects/project/members', 'maintainer', {
      'GET /api/projects/project/memberships': () => ({ body: memberPage }),
      'POST /api/memberships/membership/revoke': (init) => {
        sent = jsonBody(init);
        return { status: 204, body: undefined };
      },
    });
    fireEvent.click(await screen.findByRole('button', { name: 'Revoke' }));
    const dialog = await screen.findByRole('dialog');
    fireEvent.change(within(dialog).getByRole('textbox'), { target: { value: 'Course ended' } });
    fireEvent.click(within(dialog).getByRole('button', { name: 'Revoke access' }));
    expect(await screen.findByText(/Access of Student Tester revoked/)).toBeTruthy();
    expect(sent).toEqual({ comment: 'Course ended' });
  });

  it('sends a justification and withdraws the request (spec 013)', async () => {
    let sent: unknown;
    let status = 'PENDING';
    mount('/projects/project/request', 'student', {
      'POST /api/projects/project/requests': (init) => {
        sent = jsonBody(init);
        return { status: 201, body: { ...request, status, justification: 'Thesis' } };
      },
      'GET /api/requests/request': () => ({
        body: { ...request, status, justification: 'Thesis' },
      }),
      'POST /api/requests/request/withdraw': () => {
        status = 'WITHDRAWN';
        return { body: { ...request, status, justification: 'Thesis' } };
      },
    });
    fireEvent.click(await screen.findByRole('radio', { name: /4 months/ }));
    fireEvent.change(screen.getByRole('textbox', { name: /Justification/ }), {
      target: { value: ' Thesis ' },
    });
    fireEvent.click(screen.getByRole('checkbox'));
    fireEvent.click(screen.getByRole('button', { name: 'Send request' }));
    expect(await screen.findByText('Thesis')).toBeTruthy();
    expect(sent).toEqual({ conductSha256: hash, duration: 'P4M', justification: 'Thesis' });
    fireEvent.click(screen.getByRole('button', { name: 'Withdraw request' }));
    expect(await screen.findByText('Withdrawn')).toBeTruthy();
  });

  it('shows justification, offboarding and other memberships on the review (specs 012, 013, 015)', async () => {
    mount('/manage/projects/project/review', 'maintainer', {
      'GET /api/projects/project/requests': () => ({
        body: {
          items: [
            {
              ...request,
              status: 'PENDING',
              conductAcceptedAt: at,
              justification: 'Master thesis',
              requester: { ...requester, offboardedAt: at },
              otherMemberships: [
                {
                  projectId: 'other',
                  projectName: 'Athena',
                  organizationLogin: 'sandbox',
                  role: 'DEVELOPER',
                  status: 'ENDED',
                  endedAt: at,
                  endReason: 'OFFBOARDED',
                  sameProject: false,
                },
              ],
            },
          ],
          total: 1,
        },
      }),
    });
    expect(await screen.findByText('Master thesis')).toBeTruthy();
    expect(screen.getByText(/offboarded this person/)).toBeTruthy();
    expect(screen.getByText('1 other membership')).toBeTruthy();
    expect(screen.getByText(/Athena/)).toBeTruthy();
  });

  it('grants access directly to a returning person (spec 014)', async () => {
    let sent: unknown;
    mount('/manage/projects/project/members', 'maintainer', {
      'GET /api/projects/project/memberships': () => ({ body: memberPage }),
      'GET /api/projects/project/grant-candidates?q=ret': () => ({
        body: [{ userId: 'back', tumId: 'back', name: 'Returning Tester', githubLogin: 'back' }],
      }),
      'POST /api/projects/project/direct-grants': (init) => {
        sent = jsonBody(init);
        return { status: 201, body: {} };
      },
    });
    fireEvent.click(await screen.findByRole('button', { name: 'Grant access' }));
    const dialog = await screen.findByRole('dialog');
    fireEvent.change(within(dialog).getByRole('combobox', { name: 'Person' }), {
      target: { value: 'ret' },
    });
    fireEvent.click(await within(dialog).findByRole('option', { name: /Returning Tester/ }));
    expect(within(dialog).getByText('Returning Tester')).toBeTruthy();
    fireEvent.click(within(dialog).getByRole('radio', { name: /4 months/ }));
    fireEvent.change(within(dialog).getByRole('textbox', { name: /Reason/ }), {
      target: { value: 'Back for the lab' },
    });
    fireEvent.click(within(dialog).getByRole('button', { name: 'Grant access' }));
    expect(await screen.findByText(/Access granted to Returning Tester/)).toBeTruthy();
    expect(sent).toEqual({ userId: 'back', duration: 'P4M', reason: 'Back for the lab' });
  });

  it('accepts a waiting grant with the code of conduct (spec 014)', async () => {
    let sent: unknown;
    const grant = {
      id: 'grant',
      projectId: 'project',
      projectName: 'Hyperion',
      userId: 'student',
      tumId: 'student',
      period: '4 months',
      reason: 'Back for the lab',
      grantedAt: at,
      expiresAt: '2026-12-28T23:00:00Z',
    };
    const { router } = mount('/access', 'student', {
      'GET /api/me/grants': () => ({ body: sent ? [] : [grant] }),
      'POST /api/grants/grant/acceptance': (init) => {
        sent = jsonBody(init);
        return { body: {} };
      },
    });
    fireEvent.click(await screen.findByRole('link', { name: 'Review and accept' }));
    expect(await screen.findByText('Back for the lab')).toBeTruthy();
    fireEvent.click(await screen.findByRole('checkbox'));
    fireEvent.click(screen.getByRole('button', { name: 'Accept access' }));
    await waitFor(() => {
      expect(router.state.location.pathname).toBe('/access');
    });
    expect(sent).toEqual({ conductSha256: hash });
  });

  it('filters the audit log and offers exports with the same filters (spec 015)', async () => {
    const { transport } = mount('/manage/audit?action=MEMBERSHIP_REVOKED', 'maintainer', {
      'GET /api/audit-events': () => ({
        body: {
          items: [
            {
              id: 1,
              occurredAt: at,
              actorType: 'USER',
              actorName: 'Maintainer Tester',
              action: 'MEMBERSHIP_REVOKED',
              affectedUserName: 'Student Tester',
              affectedUserTumId: 'student',
              affectedUserId: 'student-id',
              projectName: 'Hyperion',
              organizationLogin: 'sandbox',
              details: 'Course ended',
            },
          ],
          total: 1,
          page: 0,
          size: 50,
        },
      }),
    });
    expect(await screen.findByText('Membership revoked')).toBeTruthy();
    expect(screen.getByText('Student Tester (student)')).toBeTruthy();
    const urls = transport.mock.calls.map(([input]) =>
      typeof input === 'string' ? input : input instanceof URL ? input.href : input.url,
    );
    expect(urls.some((url) => url.includes('action=MEMBERSHIP_REVOKED'))).toBe(true);
    expect(screen.getByRole('link', { name: 'Export CSV' }).getAttribute('href')).toBe(
      '/api/audit-events?action=MEMBERSHIP_REVOKED&format=csv',
    );
    // US2.2: a name narrows the log to that person; organization and project filters combine with it.
    fireEvent.click(screen.getByRole('button', { name: 'Student Tester (student)' }));
    expect(
      await screen.findByRole('button', { name: /About Student Tester \(student\): remove/ }),
    ).toBeTruthy();
    fireEvent.change(await screen.findByLabelText('Organization'), { target: { value: 'org' } });
    fireEvent.change(screen.getByLabelText('Project'), { target: { value: 'project' } });
    await waitFor(() => {
      const next = transport.mock.calls.map(([input]) =>
        typeof input === 'string' ? input : input instanceof URL ? input.href : input.url,
      );
      expect(
        next.some(
          (url) =>
            url.includes('affectedUser=student-id') &&
            url.includes('organization=org') &&
            url.includes('project=project') &&
            !url.includes('affectedUserName'),
        ),
      ).toBe(true);
    });
  });

  it('saves email settings without the error mails (spec 016)', async () => {
    let sent: unknown;
    mount('/settings/email', 'student', {
      'GET /api/me/email-settings': () => ({
        body: {
          NEW_REQUEST: true,
          REQUEST_DECIDED: true,
          ACCESS_ENDING: true,
          EXPIRING_MEMBERS_DIGEST: true,
          APPOINTMENT_ENDING: true,
          INVITATION_PENDING: true,
          NO_MAINTAINER: true,
          ERROR: true,
        },
      }),
      'PUT /api/me/email-settings': (init) => {
        sent = jsonBody(init);
        return { body: { ...(sent as object), ERROR: true } };
      },
    });
    expect(await screen.findByText('14 days and 3 days before a membership ends.')).toBeTruthy();
    fireEvent.click(await screen.findByRole('checkbox', { name: /Your access ends soon/ }));
    expect(screen.queryByRole('checkbox', { name: /New requests/ })).toBeNull();
    fireEvent.click(screen.getByRole('button', { name: 'Save email settings' }));
    expect(await screen.findByText('Your email settings are saved.')).toBeTruthy();
    expect(sent).toEqual({
      REQUEST_DECIDED: true,
      ACCESS_ENDING: false,
      INVITATION_PENDING: true,
    });
  });
});

describe('management screens', () => {
  const run = {
    id: 'run',
    organizationId: 'org',
    dryRun: true,
    status: 'COMPLETED',
    trigger: 'MANUAL',
    startedAt: at,
    finishedAt: at,
    counts: {},
  };
  const exemption = {
    id: 'exemption',
    organizationId: 'org',
    subjectType: 'TEAM',
    githubId: 77,
    name: 'legacy-team',
    reason: 'Old course',
    endsOn: '2027-01-31',
    endsAt: '2027-01-31T23:00:00Z',
    endingSoon: true,
    active: true,
    createdAt: at,
    createdBy: 'owner',
  };

  it('lists findings, starts runs, and adds and ends exemptions (spec 010)', async () => {
    const calls: unknown[] = [];
    let exemptions = [exemption];
    mount(
      '/manage/orgs/org/enforcement',
      'student',
      {
        'GET /api/organizations/org/enforcement': () => ({
          body: { mode: 'ENFORCING', cleanupMode: 'AUTOMATIC', orgAdmin: true },
        }),
        'GET /api/organizations/org/reconciliation-runs': () => ({
          body: [
            run,
            { ...run, id: 'failed', dryRun: false, status: 'FAILED', error: 'GitHub down' },
          ],
        }),
        'GET /api/reconciliation-runs/run/findings': () => ({
          body: [
            {
              id: 'f1',
              runId: 'run',
              kind: 'UNKNOWN_TEAM',
              subjectType: 'TEAM',
              subjectName: 'old-team',
              plannedAction: 'DELETE_TEAM',
              action: 'REPORTED',
            },
            {
              id: 'f2',
              runId: 'run',
              kind: 'ORG_OWNER',
              subjectType: 'USER',
              subjectName: 'owner',
              repository: 'sandbox/code',
              found: 'admin',
              plannedAction: 'NONE',
              action: 'REPORTED',
            },
          ],
        }),
        'GET /api/organizations/org/legacy-exemptions': () => ({ body: exemptions }),
        'POST /api/organizations/org/reconciliation-runs': (init) => {
          calls.push(jsonBody(init));
          return { status: 202, body: run };
        },
        'POST /api/organizations/org/legacy-exemptions': (init) => {
          calls.push(jsonBody(init));
          const added = { ...exemption, id: 'second', subjectType: 'USER', name: 'student' };
          exemptions = [...exemptions, added];
          return { status: 201, body: added };
        },
        'DELETE /api/legacy-exemptions/exemption': () => {
          calls.push('end');
          exemptions = exemptions.filter((item) => item.id !== 'exemption');
          return { status: 204, body: undefined };
        },
        'PUT /api/organizations/org/enforcement': (init) => {
          calls.push(jsonBody(init));
          return {
            body: {
              mode: 'DRY_RUN',
              applied: true,
              teamsToDelete: 0,
              peopleToRemove: 0,
              invitationsToCancel: 0,
              accessToRemove: 0,
            },
          };
        },
      },
      true,
    );
    expect(await screen.findByText('Would delete team')).toBeTruthy();
    expect(screen.getByText('Report only')).toBeTruthy();
    expect(screen.getByText('Whole organization')).toBeTruthy();
    fireEvent.click(screen.getByRole('button', { name: /Enforcing · Failed/ }));
    expect(await screen.findByText(/GitHub down/)).toBeTruthy();
    fireEvent.click(screen.getByRole('button', { name: 'Start dry run' }));
    fireEvent.click(screen.getByRole('button', { name: 'Run now' }));
    fireEvent.click(screen.getByRole('button', { name: 'End now' }));
    await waitFor(() => {
      expect(screen.queryByText('legacy-team')).toBeNull();
    });
    fireEvent.click(screen.getByRole('button', { name: 'Add exemption' }));
    const dialog = await screen.findByRole('dialog');
    fireEvent.change(within(dialog).getByRole('combobox'), { target: { value: 'USER' } });
    fireEvent.change(within(dialog).getByRole('textbox', { name: /GitHub login/ }), {
      target: { value: 'student' },
    });
    fireEvent.change(within(dialog).getByRole('textbox', { name: /GitHub user ID/ }), {
      target: { value: '8' },
    });
    fireEvent.change(within(dialog).getByLabelText(/Last day/), {
      target: { value: '2027-01-31' },
    });
    fireEvent.change(within(dialog).getByRole('textbox', { name: /Reason/ }), {
      target: { value: 'Tutor' },
    });
    fireEvent.click(within(dialog).getByRole('button', { name: 'Add exemption' }));
    expect(await screen.findByText(/User student/)).toBeTruthy();
    fireEvent.click(screen.getByRole('button', { name: 'Switch back to dry run' }));
    await waitFor(() => {
      expect(calls).toEqual([
        { dryRun: true },
        { dryRun: false },
        'end',
        {
          subjectType: 'USER',
          githubId: 8,
          name: 'student',
          endsOn: '2027-01-31',
          reason: 'Tutor',
        },
        { mode: 'DRY_RUN', preview: false },
      ]);
    });
  });

  it('filters and pages the organization members and shows its org admins (spec 009)', async () => {
    const { transport } = mount(
      '/manage/orgs/org/members',
      'student',
      {
        'GET /api/organizations/org/admins': () => ({
          body: {
            owners: [
              { githubId: 5, login: 'owner', name: 'Owner Tester', tumId: 'owner' },
              { githubId: 6, login: 'outsider' },
            ],
            current: true,
          },
        }),
        'POST /api/organizations/org/admins/refresh': () => ({
          body: {
            owners: [{ githubId: 5, login: 'owner', name: 'Owner Tester', tumId: 'owner' }],
            current: true,
          },
        }),
        'GET /api/organizations/org/memberships': () => ({
          body: {
            items: [
              {
                membershipId: 'm1',
                userId: 'student',
                tumId: 'student',
                name: 'Student Tester',
                githubLogin: 'student',
                avatarUrl: github.avatarUrl,
                projectId: 'project',
                projectName: 'Hyperion',
                organizationId: 'org',
                organizationLogin: 'sandbox',
                role: 'DEVELOPER',
                status: 'ENDED',
                endReason: 'REVOKED',
                resourceState: 'REMOVED',
                startsAt: at,
                endedAt: at,
                extensionPending: false,
              },
              {
                membershipId: 'm2',
                userId: 'pending',
                tumId: 'pending',
                projectId: 'project',
                projectName: 'Hyperion',
                organizationId: 'org',
                organizationLogin: 'sandbox',
                role: 'DEVELOPER',
                status: 'PROVISIONING',
                resourceState: 'PROBLEM',
                problem: 'INVITATION_FAILED',
                extensionPending: true,
              },
            ],
            total: 120,
            page: 0,
            size: 50,
          },
        }),
      },
      true,
    );
    expect(await screen.findByText('Owner Tester')).toBeTruthy();
    expect(screen.getByText(/Not in Lanyard/)).toBeTruthy();
    // OD-703: the org's own org admins may read the owners again.
    fireEvent.click(screen.getByRole('button', { name: 'Read owners now' }));
    await waitFor(() => {
      expect(
        transport.mock.calls.some(
          ([input, init]) =>
            (typeof input === 'string'
              ? input
              : input instanceof URL
                ? input.href
                : input.url
            ).includes('/api/organizations/org/admins/refresh') && init?.method === 'POST',
        ),
      ).toBe(true);
    });
    expect(await screen.findByText('Ended · Revoked')).toBeTruthy();
    expect(screen.getByText('GitHub not linked')).toBeTruthy();
    expect(screen.getByText('Extension open')).toBeTruthy();
    fireEvent.change(screen.getByLabelText('Role'), { target: { value: 'MAINTAINER' } });
    fireEvent.change(screen.getByLabelText('State'), { target: { value: 'ENDED' } });
    fireEvent.change(screen.getByLabelText('Ends on or before'), {
      target: { value: '2027-01-31' },
    });
    fireEvent.change(screen.getByLabelText('Sort by'), { target: { value: 'project' } });
    expect(screen.queryByLabelText('Organization')).toBeNull();
    await screen.findByRole('option', { name: 'Hyperion' });
    fireEvent.change(screen.getByLabelText('Project'), { target: { value: 'project' } });
    fireEvent.change(screen.getByRole('searchbox'), { target: { value: 'stud' } });
    fireEvent.click(screen.getByRole('button', { name: 'Search' }));
    fireEvent.click(await screen.findByRole('button', { name: 'Next page' }));
    expect(await screen.findByText('Page 2 of 3')).toBeTruthy();
    fireEvent.click(screen.getByRole('button', { name: 'Previous page' }));
    await waitFor(() => {
      const urls = transport.mock.calls.map(([input]) =>
        typeof input === 'string' ? input : input instanceof URL ? input.href : input.url,
      );
      expect(
        urls.some(
          (url) =>
            url.includes('role=MAINTAINER') &&
            url.includes('status=ENDED') &&
            url.includes('endsBefore=2027-01-31') &&
            url.includes('sort=project') &&
            url.includes('project=project') &&
            url.includes('q=stud'),
        ),
      ).toBe(true);
    });
  });

  it('extends a membership directly and cancels a waiting grant (spec 014)', async () => {
    const calls: unknown[] = [];
    mount('/manage/projects/project/members', 'maintainer', {
      'GET /api/projects/project/memberships': () => ({
        body: {
          items: [
            {
              membershipId: 'membership',
              userId: 'student',
              tumId: 'student',
              projectId: 'project',
              projectName: 'Hyperion',
              organizationId: 'org',
              organizationLogin: 'sandbox',
              role: 'DEVELOPER',
              status: 'ACTIVE',
              resourceState: 'IN_TEAM',
              startsAt: at,
              endsAt: '2027-03-29T22:00:00Z',
              extensionPending: false,
            },
          ],
          total: 1,
          page: 0,
          size: 50,
        },
      }),
      'GET /api/projects/project/direct-grants': () => ({
        body: calls.includes('cancel')
          ? []
          : [
              {
                id: 'grant',
                projectId: 'project',
                projectName: 'Hyperion',
                userId: 'back',
                tumId: 'back',
                name: 'Returning Tester',
                period: '4 months',
                grantedAt: at,
                expiresAt: '2026-12-28T23:00:00Z',
              },
            ],
      }),
      'POST /api/memberships/membership/extend': (init) => {
        calls.push(jsonBody(init));
        return { status: 204, body: undefined };
      },
      'POST /api/grants/grant/cancel': () => {
        calls.push('cancel');
        return { status: 204, body: undefined };
      },
    });
    fireEvent.click(await screen.findByRole('button', { name: 'Extend' }));
    const dialog = await screen.findByRole('dialog');
    expect(within(dialog).getByText(/currently ends on 29 March 2027/)).toBeTruthy();
    fireEvent.change(within(dialog).getByLabelText(/New last day/), {
      target: { value: '2027-06-30' },
    });
    fireEvent.change(within(dialog).getByRole('textbox', { name: /Reason/ }), {
      target: { value: 'Thesis' },
    });
    fireEvent.click(within(dialog).getByRole('button', { name: 'Extend access' }));
    expect(await screen.findByText('Access of student extended.')).toBeTruthy();
    fireEvent.click(await screen.findByRole('button', { name: 'Cancel grant' }));
    expect(await screen.findByText('Grant cancelled.')).toBeTruthy();
    expect(await screen.findByText('No grants wait for acceptance')).toBeTruthy();
    expect(calls).toEqual([{ endDate: '2027-06-30', reason: 'Thesis' }, 'cancel']);
  });

  it('filters, orders and pages the audit log (spec 015)', async () => {
    const { transport } = mount('/manage/audit', 'admin', {
      'GET /api/audit-events': () => ({
        body: {
          items: [
            {
              id: 2,
              occurredAt: at,
              actorType: 'SYSTEM',
              action: 'MEMBERSHIP_ENDED',
              organizationLogin: 'sandbox',
              oldValue: 'ACTIVE',
              newValue: 'ENDED',
            },
            { id: 3, occurredAt: at, actorType: 'USER', action: 'CLEANUP_MODE_CHANGED' },
          ],
          total: 120,
          page: 0,
          size: 50,
        },
      }),
    });
    expect(await screen.findByText('ACTIVE → ENDED')).toBeTruthy();
    expect(within(screen.getByRole('table')).getByText('Lanyard')).toBeTruthy();
    expect(screen.getByText('Someone')).toBeTruthy();
    fireEvent.change(screen.getByRole('searchbox'), { target: { value: 'revoked' } });
    fireEvent.change(screen.getByLabelText('Action'), { target: { value: 'MEMBERSHIP_REVOKED' } });
    fireEvent.click(screen.getByRole('button', { name: 'Search' }));
    fireEvent.change(screen.getByLabelText('From'), { target: { value: '2026-07-01' } });
    fireEvent.change(screen.getByLabelText('To'), { target: { value: '2026-12-31' } });
    fireEvent.change(screen.getByLabelText('Order'), { target: { value: 'oldest' } });
    fireEvent.click(await screen.findByRole('button', { name: 'Next page' }));
    expect(await screen.findByText('Page 2 of 3')).toBeTruthy();
    fireEvent.click(screen.getByRole('button', { name: 'Previous page' }));
    await waitFor(() => {
      const urls = transport.mock.calls.map(([input]) =>
        decodeURIComponent(
          typeof input === 'string' ? input : input instanceof URL ? input.href : input.url,
        ),
      );
      // Summer days start at 22:00 UTC, winter days at 23:00 UTC (Europe/Berlin).
      expect(
        urls.some(
          (url) =>
            url.includes('q=revoked') &&
            url.includes('action=MEMBERSHIP_REVOKED') &&
            url.includes('from=2026-06-30T22:00:00.000Z') &&
            url.includes('to=2026-12-31T23:00:00.000Z') &&
            url.includes('sort=oldest'),
        ),
      ).toBe(true);
    });
  });

  it('lists the organizations of an org admin with their projects (spec 007)', async () => {
    mount('/manage/orgs', 'student', {}, true);
    expect(await screen.findByRole('heading', { name: 'sandbox' })).toBeTruthy();
    expect(await screen.findByRole('link', { name: 'Hyperion' })).toBeTruthy();
  });

  it('tells a person without an owned organization (spec 007)', async () => {
    mount('/manage/orgs', 'student');
    expect(await screen.findByText('You are not an owner of a linked organization')).toBeTruthy();
  });
});

describe('deleting projects and organizations (PRJ-9, spec 017)', () => {
  it('previews a project deletion and deletes it with its teams', async () => {
    const calls: string[] = [];
    const { router } = mount('/manage/projects/project/settings', 'admin', {
      'DELETE /api/projects/project?preview=true&deleteTeams=true': () => {
        calls.push('preview');
        return {
          body: {
            applied: false,
            peopleLosingAccess: 3,
            openRequests: 1,
            teamsToDelete: ['hyperion-developers', 'hyperion-maintainers'],
          },
        };
      },
      'DELETE /api/projects/project?deleteTeams=true': () => {
        calls.push('delete with teams');
        return {
          body: { applied: true, peopleLosingAccess: 3, openRequests: 1, teamsToDelete: [] },
        };
      },
    });
    fireEvent.click(await screen.findByRole('button', { name: 'Delete project' }));
    const dialog = await screen.findByRole('dialog');
    expect(
      within(dialog).getByText(/3 people lose access\. 1 open request is cancelled\./),
    ).toBeTruthy();
    fireEvent.click(
      within(dialog).getByRole('checkbox', {
        name: /Also delete the GitHub teams hyperion-developers and hyperion-maintainers/,
      }),
    );
    fireEvent.click(within(dialog).getByRole('button', { name: 'Delete project' }));
    await waitFor(() => {
      expect(router.state.location.pathname).toBe('/manage/platform/orgs/org');
    });
    expect(calls).toEqual(['preview', 'delete with teams']);
  });

  it('shows project deletion to platform admins only', async () => {
    mount('/manage/projects/project/settings', 'maintainer');
    await screen.findByRole('heading', { name: 'Access requests' });
    expect(screen.queryByRole('button', { name: 'Delete project' })).toBeNull();
  });

  it('removes an organization from Lanyard after a preview', async () => {
    const calls: string[] = [];
    const { router } = mount('/manage/platform/orgs/org', 'admin', {
      'GET /api/organizations/org/admins': () => ({ body: { owners: [], current: true } }),
      'DELETE /api/organizations/org?preview=true': () => {
        calls.push('preview');
        return { body: { applied: false, projects: 1, peopleWithAccess: 4, cancelledTasks: 0 } };
      },
      'DELETE /api/organizations/org': () => {
        calls.push('remove');
        return { body: { applied: true, projects: 1, peopleWithAccess: 4, cancelledTasks: 2 } };
      },
    });
    fireEvent.click(await screen.findByRole('button', { name: 'Remove organization' }));
    const dialog = await screen.findByRole('dialog');
    expect(within(dialog).getByText(/1 project and the records of 4 people/)).toBeTruthy();
    expect(within(dialog).getByText(/Their access on GitHub stays/)).toBeTruthy();
    fireEvent.click(within(dialog).getByRole('button', { name: 'Remove organization' }));
    await waitFor(() => {
      expect(router.state.location.pathname).toBe('/manage/platform/orgs');
    });
    expect(calls).toEqual(['preview', 'remove']);
  });
});

describe('unlinking a GitHub account (spec 018)', () => {
  it('tells the admin to offboard first, then unlinks', async () => {
    let open = true;
    mount('/manage/people', 'admin', {
      'GET /api/users?q=stud': () => ({
        body: [
          {
            userId: 'student',
            tumId: 'student',
            name: 'Student Tester',
            githubLogin: 'wrong-account',
            openMemberships: open ? 1 : 0,
            offboarded: !open,
            lastSignInAt: at,
          },
        ],
      }),
      'DELETE /api/users/student/github': () =>
        open ? { status: 409, body: { code: 'open_access' } } : { status: 204, body: undefined },
    });
    fireEvent.change(await screen.findByRole('searchbox'), { target: { value: 'stud' } });
    fireEvent.click(screen.getByRole('button', { name: 'Search' }));
    fireEvent.click(await screen.findByRole('button', { name: 'Unlink GitHub' }));
    let dialog = await screen.findByRole('dialog');
    fireEvent.click(within(dialog).getByRole('button', { name: 'Unlink GitHub' }));
    expect(await within(dialog).findByText(/Offboard them first, then unlink/)).toBeTruthy();
    fireEvent.click(within(dialog).getByRole('button', { name: 'Cancel' }));
    open = false;
    fireEvent.click(screen.getByRole('button', { name: 'Unlink GitHub' }));
    dialog = await screen.findByRole('dialog');
    fireEvent.click(within(dialog).getByRole('button', { name: 'Unlink GitHub' }));
    expect(await screen.findByText(/@wrong-account is unlinked from Student Tester/)).toBeTruthy();
  });
});
