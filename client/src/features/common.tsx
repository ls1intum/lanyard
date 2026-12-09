import { useEffect } from 'react';
import type { ReactNode } from 'react';
import { EmptyState, Message, buttonAttributes } from '@tumaet/ui-react';
import { Link, useLocation } from 'react-router';
import { Icon } from '../icons/Icon';
import { LanyardLoader } from '../layout/LanyardLoader';
import { useGetMe } from '../api/generated/api/me-hooks';
import { errorCode } from '../api/fetcher';
import type { Me } from '../api/generated/models/me';

const errors: Record<string, string> = {
  already_has_access:
    'As an owner of the GitHub organization you already have access to this project.',
  already_maintainer: 'This person already maintains the project.',
  already_member: 'You already have access to this project or have a GitHub invitation.',
  comment_required: 'Enter a comment between 1 and 500 characters.',
  conduct_changed: 'The code of conduct changed. Read the updated version and confirm it again.',
  conduct_unavailable: 'The code of conduct is temporarily unavailable. Try again later.',
  csrf: 'Your session needs a fresh security token. Reload the page and try again.',
  base_permission:
    'Set the organization’s base permission on GitHub to No permission, run a dry run, then try again.',
  dry_run_mode: 'Switch enforcement on before starting an enforcing check.',
  dry_run_required:
    'Run a dry run first. Enforcement needs a completed dry run from the last 24 hours.',
  end_date_out_of_range: 'Choose an end date after today and within the next 12 months.',
  end_date_passed: 'The requested end date has passed. Choose a new end date.',
  forbidden: 'You do not have permission to do this.',
  github_not_linked: 'Link your GitHub account first.',
  github_org_not_found: 'GitHub could not find that organization.',
  github_unavailable: 'GitHub is temporarily unavailable. Try again later.',
  installation_not_verified: 'Check the GitHub App installation first.',
  internal_error: 'Something went wrong on the server. Please try again later.',
  invalid_input: 'Check the entered values and try again.',
  exemption_exists: 'This team or person already has an exemption.',
  keycloak_unavailable: 'TUM sign-in is temporarily unavailable. Try again in a moment.',
  mail_unavailable:
    'The mail relay did not accept the mail. Check the mail settings and the relay.',
  membership_not_active: 'You can request more time only for active access.',
  no_email: 'Your account has no email address. Check the email claim of your TUM sign-in.',
  not_found: 'This item could not be found.',
  not_open: 'Nobody can decide requests in this project right now.',
  not_pending: 'Someone has already decided this request.',
  org_already_linked: 'This GitHub organization is already linked.',
  own_appointment: 'Ask another platform admin to appoint you or renew your appointment.',
  own_request: 'Another maintainer must decide your request.',
  picture_not_confirmed: 'Confirm that the GitHub picture shows the person’s face.',
  project_name_taken: 'A project already uses that name.',
  project_not_open: 'This project is closed for requests.',
  project_not_ready: 'The project’s GitHub setup is incomplete.',
  repository_not_in_org: 'Choose repositories from this organization.',
  request_open: 'You already have a request in review.',
  run_in_progress: 'A check of this organization is already running.',
  team_exists: 'A GitHub team already uses that name.',
  comment_too_long: 'Shorten the comment to at most 500 characters.',
  duration_or_end_date: 'Choose a preset or an end date.',
  error_mails_required: 'Error mails cannot be switched off.',
  grant_lapsed: 'This grant lapsed. Ask a maintainer to grant access again.',
  invalid_format: 'Choose CSV or JSON for the export.',
  invalid_page: 'Check the page and page size and try again.',
  justification_too_long: 'Shorten the justification to at most 1,000 characters.',
  membership_ended: 'This membership has already ended.',
  not_a_candidate:
    'This person cannot be granted access directly. They need an earlier membership, a linked GitHub account and nothing open in this project.',
  not_developer:
    'Only developer access can be revoked or extended here. Maintainers are managed on the Maintainers page.',
  not_on_cleanup_list: 'This person is no longer on the cleanup list. Run a dry run to refresh it.',
  not_waiting: 'This grant is no longer waiting for acceptance.',
  own_offboarding: 'Ask another platform admin to offboard you.',
  own_unlink: 'Ask another platform admin to unlink your GitHub account.',
  open_access:
    'This person still has open memberships, requests or grants. Offboard them first, then unlink.',
  not_linked: 'This person has no linked GitHub account.',
  reason_required: 'Enter a reason between 1 and 500 characters.',
};

export function ErrorMessage({ error }: { error: unknown }) {
  if (!error) return null;
  return (
    <Message severity="error" role="alert">
      {errors[errorCode(error) ?? ''] ?? 'Something went wrong. Please try again.'}
    </Message>
  );
}

export function Page({
  title,
  description,
  children,
  action,
  narrow = false,
}: {
  title: string;
  description?: string | undefined;
  children?: ReactNode;
  action?: ReactNode;
  narrow?: boolean;
}) {
  return (
    <div className={narrow ? 'container page narrow' : 'container page'}>
      <header className="page-heading">
        <div className="page-title">
          <h1>{title}</h1>
          {action}
        </div>
        {description && <p>{description}</p>}
      </header>
      {children}
    </div>
  );
}

/**
 * The loading state of a page or page section: the AET lanyards with a text label. `compact` keeps a small spinner
 * for loading inside a form, where the lanyards would push the fields apart.
 */
export function Loading({ compact = false }: { compact?: boolean }) {
  if (compact) {
    return (
      <p role="status" className="loading">
        <span className="spinner" aria-hidden="true" />
        Loading…
      </p>
    );
  }
  return (
    <div role="status" className="loading-page">
      <LanyardLoader />
      <span>Loading…</span>
    </div>
  );
}

export function Blank({ title, description }: { title: string; description?: string }) {
  return <EmptyState className="blank" headingLevel={3} title={title} description={description} />;
}

/**
 * The horizontal scroll area of a wide table. It is a focusable, named region, so keyboard users can scroll it on
 * narrow screens (WCAG 2.1.1).
 */
export function TableScroll({ label, children }: { label: string; children: ReactNode }) {
  return (
    <div className="table-scroll" role="region" aria-label={label} tabIndex={0}>
      {children}
    </div>
  );
}

/** A quiet link back to the parent page, shown above the page heading's content. */
export function BackLink({ to, children }: { to: string; children: ReactNode }) {
  return (
    <Link className="back-link" to={to}>
      <span className="back-icon">
        <Icon name="arrow-right" />
      </span>
      {children}
    </Link>
  );
}

/** A secondary text button that cancels a form and goes back. */
export function CancelLink({ to }: { to: string }) {
  return (
    <Link {...buttonAttributes({ variant: 'text', severity: 'secondary' })} to={to}>
      Cancel
    </Link>
  );
}

export function signInPath(returnTo: string) {
  return `/login?returnTo=${encodeURIComponent(returnTo)}`;
}

function RedirectToSignIn({ path }: { path: string }) {
  const url = signInPath(path);
  useEffect(() => {
    window.location.assign(url);
  }, [url]);
  return (
    <Page title="Sign in to continue" narrow>
      <a {...buttonAttributes()} href={url}>
        Sign in with TUM
      </a>
    </Page>
  );
}

/** Whether the account still needs setup; a waiting direct grant is not a setup step for this purpose. */
export function needsSetup(me: Me) {
  return me.openSteps.some((step) => step !== 'ACCEPT_GRANT');
}

export function RequireAccount({
  children,
  admin = false,
}: {
  admin?: boolean;
  children: (me: Me) => ReactNode;
}) {
  const location = useLocation();
  const me = useGetMe();
  if (me.isPending)
    return (
      <div className="container page">
        <Loading />
      </div>
    );
  if (me.error && ![401, 403].includes(me.error.status)) {
    return (
      <Page title="Lanyard">
        <ErrorMessage error={me.error} />
      </Page>
    );
  }
  if (!me.data) {
    return <RedirectToSignIn path={location.pathname + location.search} />;
  }
  if (admin && !me.data.roles.platformAdmin) {
    return (
      <Page title="Platform admin access required" narrow>
        <Link to="/projects">Browse projects</Link>
      </Page>
    );
  }
  return children(me.data);
}

const dateFormat = new Intl.DateTimeFormat('en-GB', {
  dateStyle: 'long',
  timeZone: 'Europe/Berlin',
});

export function date(value: string, exclusiveEnd = false) {
  const instant = new Date(value);
  return dateFormat.format(exclusiveEnd ? new Date(instant.getTime() - 1) : instant);
}

export function label(value: string) {
  const text = value.toLowerCase().replaceAll('_', ' ');
  return text.charAt(0).toUpperCase() + text.slice(1);
}
