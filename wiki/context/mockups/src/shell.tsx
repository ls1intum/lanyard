import { useEffect, useState, type ReactNode } from 'react';
import { Menu, MenuItem } from '@tumaet/ui-react';
import { Icon } from './icons';
import { ISSUES, MANAGE_HREF, PEOPLE, SHA, VERSION, type Role } from './data';

export interface SideItem { href: string; icon: string; text: string; count?: number }
export type SideKind = 'project' | 'org' | 'platform';
export interface Frame { role: Role; current?: string; side?: SideKind; sideActive?: string }

function ThemeToggle() {
  const [dark, setDark] = useState(false);
  useEffect(() => setDark(document.documentElement.dataset.theme === 'dark'), []);
  const toggle = () => {
    const next = !dark;
    setDark(next);
    document.documentElement.dataset.theme = next ? 'dark' : 'light';
    try { localStorage.setItem('lanyard-theme', next ? 'dark' : 'light'); } catch { /* storage can be blocked */ }
  };
  const label = dark ? 'Switch to light mode' : 'Switch to dark mode';
  return (
    <button className="header-icon-btn theme-toggle" type="button" aria-pressed={dark} aria-label={label} title={label} onClick={toggle}>
      <Icon name="moon" className="icon-moon" />
      <Icon name="sun" className="icon-sun" />
    </button>
  );
}

function Header({ role, current, burger, onBurger, menuOpen }: { role: Role; current?: string; burger: boolean; onBurger: () => void; menuOpen: boolean }) {
  const items: Array<[string, string, string]> =
    role === 'guest'
      ? [['projects.html', 'Projects', 'projects']]
      : [['home.html', 'Your access', 'home'], ['projects-signed-in.html', 'Projects', 'projects'], ...(MANAGE_HREF[role] ? [[MANAGE_HREF[role]!, 'Manage', 'manage'] as [string, string, string]] : [])];
  const person = role === 'guest' ? null : PEOPLE[role];
  return (
    <header className="app-header">
      {burger && (
        <button className="header-icon-btn burger" type="button" aria-label="Open navigation" aria-expanded={menuOpen} onClick={onBurger}>
          <Icon name="menu-2" />
        </button>
      )}
      <a className="brand" href={role === 'guest' ? 'index.html' : 'home.html'}>
        <Icon name="id-badge-2" size="lg" />
        <span className="brand__name">Lanyard<span className="brand__version">v{VERSION}</span></span>
      </a>
      <nav className="nav" aria-label="Main">
        {items.map(([href, label, key]) => (
          <a key={key} className="nav__link" href={href} aria-current={key === current ? 'page' : undefined}>{label}</a>
        ))}
      </nav>
      <span className="spacer" />
      <ThemeToggle />
      {person ? (
        <Menu
          placement="bottom-end"
          trigger={
            <button type="button" className="user-menu__button">
              <span className="avatar" aria-hidden="true">{person.initials}</span>
              <span className="btn-text small">{person.name.split(' ')[0]}</span>
              <Icon name="chevron-down" size="sm" />
            </button>
          }
        >
          <div className="user-menu__who">
            <strong>{person.name}</strong>
            <div className="small muted">{person.label}</div>
            <div className="small muted">TUM ID {person.tumId}</div>
          </div>
          <MenuItem href="home.html" icon={<Icon name="id-badge-2" />}>Your access</MenuItem>
          <MenuItem href="settings.html" icon={<Icon name="settings" />}>Account settings</MenuItem>
          <MenuItem href="index.html" icon={<Icon name="logout" />}>Sign out</MenuItem>
        </Menu>
      ) : (
        <a className="header-btn header-btn--primary" href="home-new.html" aria-label="Sign in"><Icon name="login-2" /><span className="btn-text">Sign in</span></a>
      )}
    </header>
  );
}

function Footer() {
  return (
    <footer className="app-footer">
      <div className="container footer__bar">
        <span>Built by AET at TUM</span>
        <nav className="footer__links" aria-label="Footer">
          <a href="about.html">About</a>
          <a href="about.html#legal">Imprint</a>
          <a href="about.html#legal">Privacy</a>
          <a href={ISSUES}>Report a bug <Icon name="external-link" size="sm" /></a>
        </nav>
        <span>Version {VERSION}, commit <code>{SHA}</code></span>
      </div>
    </footer>
  );
}

/** Sidebar definitions. Pages pick one with `side` and mark the current entry with `sideActive` (the key). */
export const SIDE: Record<SideKind, { label: string; name: string; mark: string; items: Array<SideItem & { key: string }>; bottom?: Array<SideItem & { key: string }> }> = {
  project: {
    label: 'Project', name: 'Hyperion', mark: 'H',
    items: [{ key: 'review', href: 'review.html', icon: 'list-check', text: 'Requests', count: 4 }, { key: 'members', href: 'members.html', icon: 'users', text: 'Members' }],
    bottom: [{ key: 'settings', href: 'project-settings.html', icon: 'settings', text: 'Project settings' }],
  },
  org: {
    label: 'Organization', name: 'ls1intum', mark: 'L',
    items: [{ key: 'org', href: 'org.html', icon: 'folders', text: 'Projects' }, { key: 'enforcement', href: 'enforcement.html', icon: 'shield-check', text: 'Access checks' }, { key: 'audit', href: 'audit.html', icon: 'history', text: 'Audit log' }],
    bottom: [{ key: 'settings', href: 'org-settings.html', icon: 'settings', text: 'Organization settings' }],
  },
  platform: {
    label: 'Platform', name: 'All organizations', mark: 'P',
    items: [{ key: 'orgs', href: 'platform-orgs.html', icon: 'building-community', text: 'Organizations' }, { key: 'org-admins', href: 'org-admins.html', icon: 'user-check', text: 'Organization admins' }, { key: 'users', href: 'users.html', icon: 'users', text: 'Users' }, { key: 'admins', href: 'platform-admins.html', icon: 'shield-lock', text: 'Platform admins' }, { key: 'audit', href: 'audit-platform.html', icon: 'history', text: 'Audit log' }],
  },
};

function Sidebar({ kind, active, collapsed, onToggle }: { kind: SideKind; active?: string; collapsed: boolean; onToggle: () => void }) {
  const s = SIDE[kind];
  const li = (it: SideItem & { key: string }) => (
    <li key={it.key}>
      <a className="side-nav__link" href={it.href} aria-current={it.key === active ? 'page' : undefined}>
        <Icon name={it.icon} />
        <span className="sidebar__text">{it.text}</span>
        {it.count ? <span className="side-nav__count">{it.count}</span> : null}
      </a>
    </li>
  );
  return (
    <aside className="sidebar" aria-label={s.label}>
      <button className="sidebar__toggle" type="button" aria-expanded={!collapsed} aria-label={collapsed ? 'Expand sidebar' : 'Collapse sidebar'} onClick={onToggle}>
        <Icon name="chevron-left" size="sm" />
      </button>
      <button className="context-switch" type="button" aria-haspopup="listbox">
        <span className="context-switch__mark" aria-hidden="true">{s.mark}</span>
        <span className="context-switch__text grow"><span className="context-switch__label">{s.label}</span><span className="context-switch__name">{s.name}</span></span>
        <Icon name="chevron-down" size="sm" />
      </button>
      <nav aria-label={s.label}><ul className="side-nav">{s.items.map(li)}</ul></nav>
      {s.bottom && <div className="sidebar__bottom"><ul className="side-nav">{s.bottom.map(li)}</ul></div>}
    </aside>
  );
}

/** Header, optional sidebar, main area and footer around a page. */
export function PageFrame({ frame, children }: { frame: Frame; children: ReactNode }) {
  const [open, setOpen] = useState(false);
  const [collapsed, setCollapsed] = useState(false);
  const cls = ['shell', open && 'is-open', collapsed && 'is-collapsed'].filter(Boolean).join(' ');
  return (
    <>
      <a className="skip-link" href="#main">Skip to main content</a>
      <Header role={frame.role} current={frame.current} burger={!!frame.side} onBurger={() => setOpen(!open)} menuOpen={open} />
      {frame.side ? (
        <div className={cls}>
          <Sidebar kind={frame.side} active={frame.sideActive} collapsed={collapsed} onToggle={() => setCollapsed(!collapsed)} />
          <main className="main" id="main">{children}</main>
        </div>
      ) : (
        <main className="main" id="main">{children}</main>
      )}
      <Footer />
    </>
  );
}
