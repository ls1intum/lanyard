import { cleanup, render, screen, within } from '@testing-library/react';
import { afterEach, describe, expect, it } from 'vitest';
import { Loading } from '../features/common';

describe('Loading', () => {
  afterEach(cleanup);

  it('names the loading state in text and hides the lanyard artwork from assistive technology', () => {
    const { container } = render(<Loading />);

    expect(within(screen.getByRole('status')).getByText('Loading…')).toBeTruthy();
    const artwork = container.querySelector('svg.lanyard-loader');
    expect(artwork?.getAttribute('aria-hidden')).toBe('true');
    expect(container.querySelectorAll('.lanyard')).toHaveLength(3);
    expect(
      [...container.querySelectorAll('.lanyard-card-letter')].map((n) => n.textContent),
    ).toEqual(['A', 'E', 'T']);
  });

  it('keeps the small spinner inside forms', () => {
    const { container } = render(<Loading compact />);

    expect(screen.getByRole('status').textContent).toBe('Loading…');
    expect(container.querySelector('.spinner')).not.toBeNull();
    expect(container.querySelector('.lanyard-loader')).toBeNull();
  });
});
