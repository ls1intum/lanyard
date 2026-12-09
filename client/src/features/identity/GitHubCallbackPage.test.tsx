import { cleanup, render, screen } from '@testing-library/react';
import { matchRoutes } from 'react-router';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { appRoutes } from '../../routes';
import { GitHubCallbackPage, resumeUrl } from './GitHubCallbackPage';

describe('GitHub link callback', () => {
  afterEach(() => {
    cleanup();
    window.history.replaceState(null, '', '/');
  });

  it('shows the lanyards and reloads the callback with resume=true', () => {
    window.history.replaceState(null, '', '/github/callback?code=good&state=abc');
    const go = vi.fn();
    render(<GitHubCallbackPage go={go} />);

    expect(screen.getByRole('status').textContent).toContain('Loading…');
    expect(go).toHaveBeenCalledWith(
      `${window.location.origin}/github/callback?code=good&state=abc&resume=true`,
    );
  });

  it('adds resume=true to a callback without a query', () => {
    expect(resumeUrl('https://lanyard.example/github/callback')).toBe(
      'https://lanyard.example/github/callback?resume=true',
    );
  });

  it('sits outside the app shell, so no API call runs before the cookies are back', () => {
    const matches = matchRoutes(appRoutes, '/github/callback');
    expect(matches?.map(({ route }) => route.path)).toEqual(['github/callback']);
  });
});
