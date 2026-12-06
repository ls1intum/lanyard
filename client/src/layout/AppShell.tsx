import { useState, type ReactNode } from 'react';
import { useQueries } from '@tanstack/react-query';
import { Button, Menu, MenuItem } from '@tumaet/ui-react';
import { Link, NavLink, Outlet, useHref, useLocation, useNavigate } from 'react-router';
import { useGetMe } from '../api/generated/api/me-hooks';
import { listProjectRequestsQueryOptions } from '../api/generated/api/requests-hooks';
import { useSignOut } from '../api/generated/api/session-hooks';
import type { Me } from '../api/generated/models/me';
import { ErrorMessage, signInPath } from '../features/common';
import { Icon } from '../icons/Icon';
import { BuildVersion } from './BuildVersion';

/** The first letters of the first and last name, or the first two characters of a TUM ID. */
function initials(name: string) {
  const parts = name.trim().split(/\s+/);
  const first = parts[0] ?? '';
  const last = parts.length > 1 ? (parts.at(-1) ?? '') : '';
  return (last ? first.charAt(0) + last.charAt(0) : first.slice(0, 2)).toUpperCase();
}

function ThemeSwitch() {
  const [dark, setDark] = useState(document.documentElement.dataset.theme === 'dark');
  const name = dark ? 'Switch to light mode' : 'Switch to dark mode';
  return (
    <button
      className="header-action icon-button"
      type="button"
      aria-label={name}
      aria-pressed={dark}
      title={name}
      onClick={() => {
        const theme = dark ? 'light' : 'dark';
        setDark(!dark);
        document.documentElement.dataset.theme = theme;
        try {
          localStorage.setItem('lanyard-theme', theme);
        } catch {
          // The selected theme still applies when storage is unavailable.
        }
      }}
    >
      <Icon name={dark ? 'sun' : 'moon'} />
    </button>
  );
}

/**
 * A `MenuItem` link that navigates inside the web client, so the query cache survives. It keeps the native `<a>` for
 * screen readers, Enter, and modified clicks that open a new tab or window.
 */
function RouteMenuItem({ to, children }: { to: string; children: ReactNode }) {
  const navigate = useNavigate();
  const href = useHref(to);
  return (
    <MenuItem
      href={href}
      onClick={(event) => {
        if (
          event.defaultPrevented ||
          event.button !== 0 ||
          event.metaKey ||
          event.altKey ||
          event.ctrlKey ||
          event.shiftKey
        )
          return;
        event.preventDefault();
        void navigate(to);
      }}
    >
      {children}
    </MenuItem>
  );
}

function ManageMenu({ me }: { me: Me }) {
  const projects = me.roles.maintainerOf.filter((membership) => membership.status === 'ACTIVE');
  const counts = useQueries({
    queries: projects.map((project) =>
      listProjectRequestsQueryOptions({ id: project.projectId, status: 'PENDING', size: 1 }),
    ),
  });
  if (!me.roles.platformAdmin && projects.length === 0) return null;
  return (
    <Menu
      trigger={
        <button type="button" className="header-action">
          Manage
        </button>
      }
    >
      {me.roles.platformAdmin && (
        <RouteMenuItem to="/manage/platform/orgs">Organizations</RouteMenuItem>
      )}
      {projects.map((project, index) => (
        <RouteMenuItem key={project.projectId} to={`/manage/projects/${project.projectId}/review`}>
          {project.projectName} requests
          {counts[index]?.data ? ` (${String(counts[index].data.total)})` : ''}
        </RouteMenuItem>
      ))}
    </Menu>
  );
}

export function AppShell() {
  const me = useGetMe();
  const signOut = useSignOut({
    onSuccess: ({ endSessionUrl }) => {
      window.location.assign(endSessionUrl);
    },
  });
  const location = useLocation();
  const [navigationOpen, setNavigationOpen] = useState(false);
  const returnTo = location.pathname === '/' ? '' : location.pathname + location.search;
  return (
    <>
      <a href="#main" className="skip-link">
        Skip to content
      </a>
      <header className="app-header">
        <div className="header-inner">
          <Link className="brand" to={me.data ? '/access' : '/'}>
            <Icon name="lanyard" /> Lanyard
          </Link>
          <button
            className="header-action mobile-menu"
            type="button"
            aria-label="Toggle navigation"
            aria-expanded={navigationOpen}
            aria-controls="main-navigation"
            onClick={() => {
              setNavigationOpen(!navigationOpen);
            }}
          >
            <Icon name="menu-2" />
          </button>
          <nav
            id="main-navigation"
            className="main-navigation"
            aria-label="Main"
            data-expanded={navigationOpen}
          >
            {me.data && (
              <NavLink
                to="/access"
                onClick={() => {
                  setNavigationOpen(false);
                }}
              >
                Your access
              </NavLink>
            )}
            <NavLink
              to="/projects"
              onClick={() => {
                setNavigationOpen(false);
              }}
            >
              Projects
            </NavLink>
            {me.data && <ManageMenu me={me.data} />}
          </nav>
          <div className="header-end">
            <ThemeSwitch />
            {me.data ? (
              <Menu
                placement="bottom-end"
                trigger={
                  <button className="header-action user-button" type="button">
                    <span className="avatar" aria-hidden="true">
                      {initials(me.data.name ?? me.data.tumId)}
                    </span>
                    <span className="user-name">{me.data.name ?? me.data.tumId}</span>
                  </button>
                }
              >
                <RouteMenuItem to="/setup">Account setup</RouteMenuItem>
                <MenuItem
                  onClick={() => {
                    signOut.mutate();
                  }}
                >
                  Sign out
                </MenuItem>
              </Menu>
            ) : me.isPending ? null : (
              <a className="header-action" href={returnTo ? signInPath(returnTo) : '/login'}>
                <Icon name="login-2" /> Sign in
              </a>
            )}
          </div>
        </div>
      </header>
      <main id="main" tabIndex={-1}>
        <ErrorMessage error={signOut.error} />
        <Outlet />
      </main>
      <footer className="app-footer">
        <div className="container footer-inner">
          <span>
            Built by AET at TUM · <BuildVersion />
          </span>
          <nav aria-label="Footer">
            <Link to="/about">About</Link>
            <Link to="/legal-notice">Legal notice</Link>
            <Link to="/privacy">Privacy policy</Link>
            <a href="https://github.com/ls1intum/lanyard/issues">Report a bug</a>
          </nav>
        </div>
      </footer>
    </>
  );
}

export function RouteError() {
  return (
    <main className="container page">
      <h1>This page could not be loaded</h1>
      <Button
        onClick={() => {
          window.location.reload();
        }}
      >
        Reload page
      </Button>
    </main>
  );
}
