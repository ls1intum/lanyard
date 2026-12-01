import { cleanup, render, screen } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import packageJson from '../../package.json';
import { BuildVersion } from './BuildVersion';

describe('BuildVersion', () => {
  afterEach(() => {
    cleanup();
    vi.unstubAllGlobals();
  });

  it('shows the package version and links the commit', () => {
    const commit = 'a'.repeat(40);
    vi.stubGlobal('__LANYARD_COMMIT__', commit);
    render(<BuildVersion />);

    expect(screen.getByText(`Version ${packageJson.version}`, { exact: false })).toBeTruthy();
    const link = screen.getByRole('link', { name: 'aaaaaaa' });
    expect(link.getAttribute('href')).toBe(`https://github.com/ls1intum/lanyard/commit/${commit}`);
    expect(link.getAttribute('title')).toBe(`Commit ${commit}`);
  });

  it('shows no commit link when the build has no commit', () => {
    vi.stubGlobal('__LANYARD_COMMIT__', 'unknown');
    render(<BuildVersion />);

    expect(screen.getByText(`Version ${packageJson.version}`)).toBeTruthy();
    expect(screen.queryByRole('link')).toBeNull();
  });
});
