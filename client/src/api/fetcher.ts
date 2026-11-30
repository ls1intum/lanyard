import { ApiError, configureApi } from './generated/api/client';

const safeMethods = new Set(['GET', 'HEAD', 'OPTIONS']);
const refreshPath = '/api/session/refresh';

function csrfCookie() {
  return document.cookie
    .split(';')
    .map((cookie) => cookie.trim())
    .find((cookie) => cookie.startsWith('__Host-lanyard_csrf='))
    ?.slice('__Host-lanyard_csrf='.length);
}

function problemCode(body: unknown): string | undefined {
  if (body && typeof body === 'object' && 'code' in body && typeof body.code === 'string') {
    return body.code;
  }
  return undefined;
}

export function errorCode(error: unknown) {
  return error instanceof ApiError ? problemCode(error.body) : undefined;
}

export function createApiFetch(send: typeof fetch, csrf = csrfCookie): typeof fetch {
  // Resolves to undefined after a successful refresh, otherwise to the refresh response.
  let refreshing: Promise<Response | undefined> | undefined;
  let refreshGeneration = 0;

  function withCsrf(init: RequestInit | undefined): RequestInit {
    const headers = new Headers(init?.headers);
    if (!safeMethods.has(init?.method?.toUpperCase() ?? 'GET')) {
      const token = csrf();
      if (token) headers.set('X-CSRF-TOKEN', token);
    }
    return { ...init, headers, credentials: 'same-origin' };
  }

  function refresh() {
    refreshing ??= send(refreshPath, withCsrf({ method: 'POST' }))
      .then((response) => {
        if (!response.ok) return response;
        refreshGeneration++;
        return undefined;
      })
      .catch(() => new Response(null, { status: 503 }))
      .finally(() => {
        refreshing = undefined;
      });
    return refreshing;
  }

  return async (input, init) => {
    const generation = refreshGeneration;
    const response = await send(input, withCsrf(init));
    if (response.status !== 401 || input === refreshPath) return response;
    const body: unknown = await response
      .clone()
      .json()
      .catch(() => undefined);
    if (problemCode(body) !== 'token_expired') return response;
    if (generation !== refreshGeneration) return send(input, withCsrf(init));
    const failed = await refresh();
    if (!failed) return send(input, withCsrf(init));
    // Keycloak was unreachable: the session may still be valid, so report the outage instead of signing out.
    return failed.status === 503 ? failed.clone() : response;
  };
}

export function configureLanyardApi() {
  // Paths in the generated operations already start with /api.
  configureApi({ basePath: '', credentials: 'same-origin', fetch: createApiFetch(fetch) });
}
