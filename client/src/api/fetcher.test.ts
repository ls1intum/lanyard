import { describe, expect, it, vi } from 'vitest';
import { createApiFetch } from './fetcher';

const expired = () => Response.json({ code: 'token_expired' }, { status: 401 });

describe('the generated client transport', () => {
  it('adds the CSRF header only to state-changing requests', async () => {
    const network = vi
      .fn<typeof fetch>()
      .mockImplementation(() => Promise.resolve(new Response(null)));
    const send = createApiFetch(network, () => 'csrf-token');
    await send('/api/me');
    await send('/api/projects/demo', { method: 'PUT', headers: { Accept: 'application/json' } });
    const headers = network.mock.calls.map(([, options]) => new Headers(options?.headers));
    expect(headers[0]?.has('X-CSRF-TOKEN')).toBe(false);
    expect(headers[1]?.get('X-CSRF-TOKEN')).toBe('csrf-token');
    expect(headers[1]?.get('Accept')).toBe('application/json');
  });

  it('shares a refresh across concurrent calls, including late expired responses', async () => {
    let resolveLate: ((value: Response) => void) | undefined;
    const late = new Promise<Response>((resolve) => {
      resolveLate = resolve;
    });
    const requests = new Map<string, number>();
    const network = vi.fn<typeof fetch>().mockImplementation((input) => {
      const path =
        typeof input === 'string' ? input : input instanceof URL ? input.href : input.url;
      const count = (requests.get(path) ?? 0) + 1;
      requests.set(path, count);
      if (path === '/api/session/refresh')
        return Promise.resolve(new Response(null, { status: 204 }));
      if (path === '/api/slow' && count === 1) return late;
      if (count === 1) return Promise.resolve(expired());
      return Promise.resolve(new Response('ok'));
    });
    const send = createApiFetch(network, () => 'csrf-token');
    const first = send('/api/me');
    const second = send('/api/projects');
    const slow = send('/api/slow');
    const responses = await Promise.all([first, second]);
    resolveLate?.(expired());
    expect(responses.map((response) => response.status)).toEqual([200, 200]);
    expect((await slow).status).toBe(200);
    expect(requests.get('/api/session/refresh')).toBe(1);
    const refresh = network.mock.calls.find(([url]) => url === '/api/session/refresh');
    expect(new Headers(refresh?.[1]?.headers).get('X-CSRF-TOKEN')).toBe('csrf-token');
  });

  it('does not refresh signed-out responses or retry a failed refresh', async () => {
    const network = vi
      .fn<typeof fetch>()
      .mockImplementation((input) =>
        Promise.resolve(
          input === '/api/me'
            ? Response.json({ code: 'not_signed_in' }, { status: 401 })
            : input === '/api/session/refresh'
              ? Response.json({ code: 'session_expired' }, { status: 401 })
              : expired(),
        ),
      );
    const send = createApiFetch(network, () => undefined);
    expect((await send('/api/me')).status).toBe(401);
    expect(network).toHaveBeenCalledTimes(1);
    expect((await send('/api/access')).status).toBe(401);
    expect(network).toHaveBeenCalledTimes(3);
  });

  it('reports a Keycloak outage during refresh instead of signing out', async () => {
    const network = vi
      .fn<typeof fetch>()
      .mockImplementation((input) =>
        Promise.resolve(
          input === '/api/session/refresh'
            ? Response.json({ code: 'keycloak_unavailable' }, { status: 503 })
            : expired(),
        ),
      );
    const send = createApiFetch(network, () => 'csrf-token');
    const [first, second] = await Promise.all([send('/api/me'), send('/api/projects')]);
    expect(first.status).toBe(503);
    expect(await second.json()).toEqual({ code: 'keycloak_unavailable' });
    expect(network).toHaveBeenCalledTimes(3);
  });
});
