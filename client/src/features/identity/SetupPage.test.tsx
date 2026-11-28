import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { cleanup, fireEvent, render, screen } from '@testing-library/react';
import { MemoryRouter } from 'react-router';
import { afterEach, expect, it, vi } from 'vitest';
import { configureApi } from '../../api/generated/api/client';
import type { Me } from '../../api/generated/models/me';
import SetupPage from './SetupPage';

afterEach(cleanup);

it('requires picture confirmation and updates the account when saved', async () => {
  const user: Me = {
    id: 'student',
    tumId: 'student',
    name: 'Student Tester',
    roles: { platformAdmin: false, maintainerOf: [], orgAdminOf: [] },
    openSteps: ['CONFIRM_PICTURE'],
    github: {
      id: '19',
      login: 'student',
      avatarUrl: 'https://avatars.githubusercontent.com/u/19',
      linkedAt: '2026-11-28T12:00:00Z',
    },
  };
  const transport = vi
    .fn<typeof fetch>()
    .mockImplementation((url) =>
      Promise.resolve(
        Response.json(
          typeof url === 'string' && url.endsWith('picture-confirmation')
            ? { ...user, pictureConfirmedAt: '2026-11-28T13:00:00Z', openSteps: [] }
            : user,
        ),
      ),
    );
  configureApi({ basePath: '', fetch: transport });
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  render(
    <QueryClientProvider client={client}>
      <MemoryRouter initialEntries={['/setup']}>
        <SetupPage />
      </MemoryRouter>
    </QueryClientProvider>,
  );
  const button = await screen.findByRole('button', { name: 'Confirm picture' });
  expect(button.hasAttribute('disabled')).toBe(true);
  fireEvent.click(screen.getByRole('checkbox', { name: /picture shows my face/i }));
  expect(button.hasAttribute('disabled')).toBe(false);
  fireEvent.click(button);
  expect(await screen.findByText('Your account is ready')).toBeTruthy();
  expect(
    transport.mock.calls.some(
      ([url, options]) => url === '/api/me/picture-confirmation' && options?.method === 'PUT',
    ),
  ).toBe(true);
});
